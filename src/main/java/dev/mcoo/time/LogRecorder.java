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
    static final String REPORT_HEADER="fps,frames,captured,repeats,longest_gap,width,height,curve";
    final int fps;
    final boolean log;
    final boolean lapse;
    final CameraCurve curve;
    private final boolean gpu;
    private final String input;
    private final boolean recordAudio;
    LogRecorder(CameraCurve curve,int fps,boolean lapse,boolean gpu,String input,boolean recordAudio) {
        this.input=input;this.gpu=gpu;this.curve=curve;this.log=curve!=null;this.fps=fps;this.lapse=lapse;
        this.recordAudio=recordAudio;
    }
    private record Frame(long index, float[] rgb, int[] display,byte[] packed) {}
    byte[] packedBuffer(int size){var f=recycled.poll();return f==null?new byte[size]:f.packed;}
    private final ArrayBlockingQueue<Frame> queue = new ArrayBlockingQueue<>(10);
    private final ArrayBlockingQueue<Frame> recycled = new ArrayBlockingQueue<>(12);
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
    private VideoFrame area;
    private GameAudio audio;
    private long start,next,end,renderTime;
    private int capacity=2,rate,received;
    private long rateStart;
    private volatile boolean stopped;
    static volatile boolean finishing;
    static volatile Path lastSaved;

    private long index() { return (System.nanoTime() - start) * fps / 1_000_000_000L; }
    void beginFrame(){renderTime=System.nanoTime();}
    private long slot(){return ((renderTime-start)*fps+500_000_000L)/1_000_000_000L;}
    boolean ready() { return !stopped && (gpu || hasRoom()) && (lapse || width==0 || slot()>=next); }
    boolean stopped() { return stopped; }
    boolean hasRoom(){return queue.size()<capacity;}

    String label() {
        long seconds = width == 0 ? 0 : index() / fps;
        return String.format(Locale.ROOT, "REC  %02d:%02d  %s  %s/%dp", seconds / 60, seconds % 60,log?curve.name:"MP4",rate==0?"–":Integer.toString(rate),fps);
    }

    long reserve(int w,int h,VideoFrame area) {
        if(stopped)return -1;
        if (width == 0) {
            width = w;
            height = h;
            this.area=area;
            long bytes=gpu?4L*area.evenWidth()*area.evenHeight():(long)w*h*(log?12:4);
            capacity=lapse?2:Math.clamp((128L<<20)/bytes,2,10);
            if(renderTime==0)beginFrame();
            start=rateStart=renderTime;
            if(!lapse && recordAudio)audio=new GameAudio(start);
            Thread.ofPlatform().name("One Mcoo video").start(this::encode);
        } else if (width != w || height != h) {
            stop(System.nanoTime());
            return -1;
        }
        long frame = lapse ? next : slot();
        if(frame<next)return -1;
        next=frame+1;
        return frame;
    }
    void submit(long index,float[] rgb,int[] display,byte[] packed,boolean flush){
        if(index<0 || stopped)return;
        var frame=new Frame(index,rgb,display,packed);
        if(!queue.offer(frame)){
            try{if(!flush || !queue.offer(frame,250,TimeUnit.MILLISECONDS)){recycled.offer(frame);return;}}
            catch(InterruptedException e){Thread.currentThread().interrupt();return;}
        }
        long now=System.nanoTime();
        received++;
        if(now-rateStart>=1_000_000_000L){
            rate=Math.min(fps,(int)Math.round(received*1e9/(now-rateStart)));
            received=0;rateStart=now;
        }
    }

    void stop(long stopTime) {
        if (stopped) return;
        if(audio!=null)audio.detach();
        end=lapse || width==0?next:Math.clamp(((stopTime-start)*fps+500_000_000L)/1_000_000_000L,next,next+5L*fps);
        finishing = width != 0;
        Capture.status = finishing ? "正在封装视频…" : "未收到视频帧";
        stopped = true;
    }

    private void encode() {
        Process process = null;
        Path pcm=null;
        int w=log?area.evenWidth():gpu?area.width():width;
        int h=log?area.evenHeight():gpu?area.height():height;
        try {
            Files.createDirectories(dir);
            Path movie = dir.resolve((lapse?"TL_":"")+name + (log?"_"+curve.id+".mov":".mp4"));
            var builder = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-n",
                    "-f", "rawvideo", "-pixel_format", log?"yuv422p10le":"bgra", "-video_size", w + "x" + h,
                    "-framerate", String.valueOf(fps), "-i", "pipe:0", "-an", "-colorspace", "bt709", "-color_range", "tv");
            if(!log){
                String crop=(w==area.width() && h==area.height())?"":"crop="+area.width()+":"+area.height()+":"+area.x()+":"+area.y()+",";
                builder.command().addAll(java.util.List.of("-vf","vflip,"+crop+"pad=ceil(iw/2)*2:ceil(ih/2)*2,scale=out_color_matrix=bt709:out_range=tv"));
            }
            if(log) {
                builder.command().addAll(java.util.List.of("-c:v","prores_aw","-profile:v","3","-pix_fmt","yuv422p10le"));
            } else builder.command().addAll(java.util.List.of("-c:v","libx264","-preset","superfast","-crf","17",
                    "-pix_fmt","yuv420p","-movflags","+faststart"));
            Path video=log?Files.createTempFile(dir,name+"-",".mkv"):audio==null?movie:dir.resolve(name+"_video.mp4");
            if(audio!=null)pcm=Files.createTempFile(dir,"sound-",".pcm");
            if(log)builder.command().addAll(java.util.List.of("-f","image2pipe","pipe:1"));
            else {
                if(audio==null)builder.command().addAll(java.util.List.of("-timecode","00:00:00:00"));
                builder.command().add(video.toString());
            }
            process=builder.redirectError(dir.resolve(name+".log").toFile()).start();
            var track=log?new ProResTrack(process,video,w,h,fps):null;
            byte[] packed = new byte[gpu?0:w*h*4];
            Frame previous=null;
            var bgra=java.nio.ByteBuffer.wrap(packed).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            long count=0,unique=0,longest=0;
            try (var pipe = new BufferedOutputStream(process.getOutputStream());
                 var samples=pcm==null?OutputStream.nullOutputStream():new BufferedOutputStream(Files.newOutputStream(pcm))) {
                while (!stopped || !queue.isEmpty()) {
                    Frame frame = queue.poll(100, TimeUnit.MILLISECONDS);
                    if (frame == null) continue;
                    // The intraframe track repeats compressed packets, never raw pixels.
                    if (frame.index - count > 5L * fps) throw new IOException("Capture stalled for over five seconds");
                    longest=Math.max(longest,frame.index-count);
                    if(track!=null)track.submit(frame.index);
                    else while (count > 0 && count < frame.index) { pipe.write(packed); count++; }
                    if(gpu){
                        if(previous!=null)recycled.offer(previous);
                        previous=frame;packed=frame.packed;
                    }else{
                        if (log) LogVideo.pack(curve,frame.rgb,width,height,area,packed); else bgra.clear().put(frame.display);
                        recycled.offer(frame);
                    }
                    pipe.write(packed);
                    if(track!=null && previous!=null){recycled.offer(previous);previous=null;}
                    count=frame.index+1;unique++;
                    if(audio!=null)audio.writeUntil(samples,count*GameAudio.RATE/fps);
                }
                if(count==0)throw new IOException("No frames received");
                longest=Math.max(longest,end-count);
                if(track==null)while(count<end){pipe.write(packed);count++;}
                if(audio!=null)audio.writeUntil(samples,end*GameAudio.RATE/fps);
            }
            if(track!=null)count=track.finish(end);
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("FFmpeg did not finalize " + video);
            if(audio!=null || track!=null){
                var mux=new ProcessBuilder("ffmpeg","-hide_banner","-loglevel","error","-n","-i",video.toString());
                if(audio!=null)mux.command().addAll(java.util.List.of("-f","s16le","-ar","48000","-ac","2","-i",pcm.toString(),"-c:a",log?"pcm_s16le":"aac"));
                mux.command().addAll(java.util.List.of("-c:v","copy","-timecode","00:00:00:00"));
                if(track!=null){
                    mux.command().addAll(java.util.List.of("-video_track_timescale",String.valueOf(512*fps)));
                    LogVideo.mov(mux,curve,movie,input);
                }else mux.command().addAll(java.util.List.of("-movflags","+faststart",movie.toString()));
                process=mux.redirectError(dir.resolve(name+"-mux.log").toFile()).start();
                if(!process.waitFor(120,TimeUnit.SECONDS) || process.exitValue()!=0)throw new IOException("Mux failed; video retained: "+video);
                Files.deleteIfExists(video);
            }
            try {
                String info=REPORT_HEADER+"\n"
                        +fps+","+count+","+unique+","+(count-unique)+","+longest+","+area.evenWidth()+","+area.evenHeight()+","+(log?curve.id:"display")+"\n";
                Files.writeString(movie.resolveSibling(movie.getFileName()+".csv"),info,java.nio.file.StandardOpenOption.CREATE_NEW);
            } catch(IOException ex){LoggerFactory.getLogger("OneMcooInTime").warn("Clip report unavailable",ex);}
            lastSaved=movie;
            // Preparing a new look must not hold up the first frames or lose a valid recording.
            String warning="";
            if(log)try{curve.writeLut(dir.resolve("LUTs"),false);}
            catch(IOException ex){
                LoggerFactory.getLogger("OneMcooInTime").warn("Monitoring LUT unavailable",ex);
                warning=" · 监看 LUT 未写入";
            }
            Capture.status = "已保存 " + movie.getFileName()+(log?LogVideo.exportHint(area.evenHeight()):"")+warning;
            LoggerFactory.getLogger("OneMcooInTime").info("Video: {} frames, {} captured, {} repeated, longest gap {} slots -> {}",count,unique,count-unique,longest,movie);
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

}
