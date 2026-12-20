package dev.mcoo.time;

import net.minecraft.client.Minecraft;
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
    LogRecorder(boolean log,int fps,boolean lapse) { this.log=log; this.fps=fps; this.lapse=lapse; }
    private record Frame(long index, float[] rgb, int[] display) {}
    private final ArrayBlockingQueue<Frame> queue = new ArrayBlockingQueue<>(2);
    private final Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("videos/OneMcooInTime");
    private final String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
    private int width, height;
    private long start, next;
    private volatile boolean stopped;
    static volatile boolean finishing;

    private long index() { return (System.nanoTime() - start) * fps / 1_000_000_000L; }
    boolean ready() { return !stopped && queue.remainingCapacity() > 0 && (lapse || width == 0 || index() >= next); }
    boolean stopped() { return stopped; }

    String label() {
        long seconds = width == 0 ? 0 : index() / fps;
        return String.format(Locale.ROOT, "REC  %02d:%02d  %s", seconds / 60, seconds % 60,log?"S-Log3":"MP4");
    }

    void submit(int w,int h,float[] rgb) { submit(w,h,rgb,null); }
    void submit(int w,int h,int[] display) { submit(w,h,null,display); }
    private void submit(int w, int h, float[] rgb,int[] display) {
        if (stopped) return;
        if (width == 0) {
            width = w;
            height = h;
            start = System.nanoTime();
            Thread.ofPlatform().name("One Mcoo video").start(this::encode);
        } else if (width != w || height != h) {
            stop();
            return;
        }
        long frame = lapse ? next : index();
        if (queue.offer(new Frame(frame, rgb,display))) next = frame + 1;
    }

    void stop() {
        if (stopped) return;
        finishing = width != 0;
        Capture.status = finishing ? "正在封装视频…" : "未收到视频帧";
        stopped = true;
    }

    private void encode() {
        Process process = null;
        try {
            Files.createDirectories(dir);
            Path movie = dir.resolve((lapse?"TL_":"")+name + (log?"_SLog3_SGamut3Cine.mov":".mp4"));
            var builder = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-n",
                    "-f", "rawvideo", "-pixel_format", log?"rgb48le":"rgb24", "-video_size", width + "x" + height,
                    "-framerate", String.valueOf(fps), "-i", "pipe:0", "-an",
                    "-vf", "pad=ceil(iw/2)*2:ceil(ih/2)*2,scale=out_color_matrix=bt709:out_range=tv",
                    "-colorspace", "bt709", "-color_range", "tv");
            if(log) {
                SLog3.writePresets(dir.resolve("LUTs"));
                builder.command().addAll(java.util.List.of("-c:v","prores_ks","-profile:v","3","-pix_fmt","yuv422p10le",
                        "-metadata","comment=S-Log3 / S-Gamut3.Cine; video levels"));
            } else builder.command().addAll(java.util.List.of("-c:v","libx264","-preset","veryfast","-crf","17",
                    "-pix_fmt","yuv420p","-movflags","+faststart"));
            builder.command().add(movie.toString());
            process=builder.redirectError(dir.resolve(name+".log").toFile()).start();
            byte[] packed = new byte[width * height * (log?6:3)];
            long count = 0;
            try (var pipe = new BufferedOutputStream(process.getOutputStream())) {
                while (!stopped || !queue.isEmpty()) {
                    Frame frame = queue.poll(100, TimeUnit.MILLISECONDS);
                    if (frame == null) continue;
                    // Repeat the preceding image for missed slots, rather than speeding up the clip.
                    if (frame.index - count > 5L * fps) throw new IOException("Capture stalled for over five seconds");
                    while (count > 0 && count < frame.index) { pipe.write(packed); count++; }
                    if (log) pack(frame.rgb, packed); else packDisplay(frame.display,packed);
                    pipe.write(packed);
                    count++;
                }
            }
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("FFmpeg did not finalize " + movie);
            Capture.status = "已保存 " + movie.getFileName();
            LoggerFactory.getLogger("OneMcooInTime").info("Video: {} frames -> {}", count, movie);
        } catch (Exception e) {
            Capture.status = process == null ? "无法启动 FFmpeg，请检查 PATH 和写入权限" : "录制中断，请查看日志";
            LoggerFactory.getLogger("OneMcooInTime").error("Video recording failed", e);
        } finally {
            stopped = true;
            if (process != null && process.isAlive()) process.destroyForcibly();
            queue.clear();
            finishing = false;
        }
    }

    private void packDisplay(int[] pixels,byte[] bytes) {
        int dst=0;
        for(int y=height-1;y>=0;y--) for(int i=y*width;i<(y+1)*width;i++) {
            int p=pixels[i];
            bytes[dst++]=(byte)(p>>>16); bytes[dst++]=(byte)(p>>>8); bytes[dst++]=(byte)p;
        }
    }

    private void pack(float[] rgb, byte[] bytes) {
        int dst = 0;
        for (int y = height - 1; y >= 0; y--) {
            for (int i = y * width * 3; i < (y + 1) * width * 3; i+=3) {
                SLog3.encode(rgb[i],rgb[i+1],rgb[i+2],bytes,dst);
                dst+=6;
            }
        }
    }
}
