package dev.mcoo.time;

import org.slf4j.LoggerFactory;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Only the worker writes to FFmpeg; the render thread never waits on the pipe. */
final class LogRecorder {
    final int fps;
    final boolean log;
    final boolean lapse;
    final CameraCurve curve;
    private final boolean gpu;
    LogRecorder(CameraCurve curve,int fps,boolean lapse,boolean gpu) { this.gpu=gpu;this.curve=curve;this.log=curve!=null; this.fps=fps; this.lapse=lapse; }
    private record Frame(long index, float[] rgb, int[] display,byte[] packed) {}
    byte[] packedBuffer(int size){var f=recycled.poll();return f==null?new byte[size]:f.packed;}
    private final ArrayBlockingQueue<Frame> queue = new ArrayBlockingQueue<>(2);
    private final ArrayBlockingQueue<Frame> recycled = new ArrayBlockingQueue<>(3);
    int[] displayBuffer(int size){
        var f=recycled.poll();
        return f!=null && f.display.length==size?f.display:new int[size];
    }
    float[] linearBuffer(int size){
        var f=recycled.poll();
        return f!=null && f.rgb.length==size?f.rgb:new float[size];
    }
    private final Path dir = MediaFolders.root().resolve("Videos");
    private final String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
    private int width, height;
    private GameAudio audio;
    private long start, next;
    private volatile boolean stopped;
    static volatile boolean finishing;
    static volatile Path lastSaved;

    private long index() { return (System.nanoTime() - start) * fps / 1_000_000_000L; }
    boolean ready() { return !stopped && queue.remainingCapacity() > 0 && (lapse || width == 0 || index() >= next); }
    boolean stopped() { return stopped; }
    boolean hasRoom(){return queue.remainingCapacity()>0;}

    String label() {
        long seconds = width == 0 ? 0 : index() / fps;
        return String.format(Locale.ROOT, "REC  %02d:%02d  %s", seconds / 60, seconds % 60,log?curve.name:"MP4");
    }

    long reserve(int w,int h) {
        if(stopped)return -1;
        if (width == 0) {
            width = w;
            height = h;
            start = System.nanoTime();
            if(!lapse && CameraKit.INSTANCE.recordAudio)audio=new GameAudio(start);
            Thread.ofPlatform().name("One Mcoo video").start(this::encode);
        } else if (width != w || height != h) {
            stop();
            return -1;
        }
        long frame = lapse ? next : index();
        next=frame+1;
        return frame;
    }
    void submit(long index,float[] rgb,int[] display,byte[] packed,boolean flush){
        if(index<0 || stopped)return;
        var frame=new Frame(index,rgb,display,packed);
        if(queue.offer(frame) || !flush)return;
        try{queue.offer(frame,250,TimeUnit.MILLISECONDS);}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
    }

    void stop() {
        if (stopped) return;
        if(audio!=null)audio.detach();
        finishing = width != 0;
        Capture.status = finishing ? "正在封装视频…" : "未收到视频帧";
        stopped = true;
    }

    private void encode() {
        Process process = null;
        Path pcm=null;
        try {
            Files.createDirectories(dir);
            Path movie = dir.resolve((lapse?"TL_":"")+name + (log?"_"+curve.id+".mov":".mp4"));
            var builder = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-n",
                    "-f", "rawvideo", "-pixel_format", log?gpu?"rgba64le":"rgb48le":"bgra", "-video_size", width + "x" + height,
                    "-framerate", String.valueOf(fps), "-i", "pipe:0", "-an",
                    "-vf", (log?"":"vflip,")+"pad=ceil(iw/2)*2:ceil(ih/2)*2,scale=out_color_matrix=bt709:out_range=tv",
                    "-colorspace", "bt709", "-color_range", "tv");
            if(log) {
                curve.writeLut(dir.resolve("LUTs"));
                builder.command().addAll(java.util.List.of("-c:v","prores_ks","-profile:v","3","-pix_fmt","yuv422p10le",
                         "-metadata","comment="+curve.label()+"; video levels"));
            } else builder.command().addAll(java.util.List.of("-c:v","libx264","-preset","superfast","-crf","17",
                    "-pix_fmt","yuv420p","-movflags","+faststart"));
            Path video=audio==null?movie:dir.resolve(name+"_video"+(log?".mov":".mp4"));
            if(audio!=null)pcm=Files.createTempFile(dir,"sound-",".pcm");
            builder.command().add(video.toString());
            process=builder.redirectError(dir.resolve(name+".log").toFile()).start();
            byte[] packed = new byte[gpu?0:width * height * (log?6:4)];
            Frame previous=null;
            var bgra=java.nio.ByteBuffer.wrap(packed).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            long count = 0;
            try (var pipe = new BufferedOutputStream(process.getOutputStream());
                 var samples=pcm==null?OutputStream.nullOutputStream():new BufferedOutputStream(Files.newOutputStream(pcm))) {
                while (!stopped || !queue.isEmpty()) {
                    Frame frame = queue.poll(100, TimeUnit.MILLISECONDS);
                    if (frame == null) continue;
                    // Repeat the preceding image for missed slots, rather than speeding up the clip.
                    if (frame.index - count > 5L * fps) throw new IOException("Capture stalled for over five seconds");
                    while (count > 0 && count < frame.index) { pipe.write(packed); count++; }
                    if(gpu){
                        if(previous!=null)recycled.offer(previous);
                        previous=frame;packed=frame.packed;
                    }else{
                        if (log) pack(frame.rgb, packed); else bgra.clear().put(frame.display);
                        recycled.offer(frame);
                    }
                    pipe.write(packed);
                    count++;
                    if(audio!=null)audio.writeUntil(samples,count*GameAudio.RATE/fps);
                }
            }
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("FFmpeg did not finalize " + video);
            if(audio!=null){
                process=new ProcessBuilder("ffmpeg","-hide_banner","-loglevel","error","-n","-i",video.toString(),
                        "-f","s16le","-ar","48000","-ac","2","-i",pcm.toString(),"-c:v","copy","-c:a",log?"pcm_s16le":"aac",
                        "-movflags","+faststart",movie.toString()).redirectError(dir.resolve(name+"-audio.log").toFile()).start();
                if(!process.waitFor(120,TimeUnit.SECONDS) || process.exitValue()!=0)throw new IOException("Audio mux failed; video retained: "+video);
                Files.deleteIfExists(video);
            }
            lastSaved=movie;
            Capture.status = "已保存 " + movie.getFileName();
            LoggerFactory.getLogger("OneMcooInTime").info("Video: {} frames -> {}", count, movie);
        } catch (Exception e) {
            Capture.status = process == null ? "无法启动 FFmpeg，请检查 PATH 和写入权限" : "录制中断，请查看日志";
            LoggerFactory.getLogger("OneMcooInTime").error("Video recording failed", e);
        } finally {
            stopped = true;
            if(audio!=null)audio.detach();
            if(pcm!=null)try{Files.deleteIfExists(pcm);}catch(IOException ignored){}
            if (process != null && process.isAlive()) process.destroyForcibly();
            queue.clear();
            finishing = false;
        }
    }

    private void pack(float[] rgb, byte[] bytes) {
        int dst = 0;
        for (int y = height - 1; y >= 0; y--) {
            for (int i = y * width * 3; i < (y + 1) * width * 3; i+=3) {
                curve.encode(rgb[i],rgb[i+1],rgb[i+2],bytes,dst);
                dst+=6;
            }
        }
    }
}
