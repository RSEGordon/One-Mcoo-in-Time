package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/** Offline export has no wall clock and never drops or repeats frames. Publish only complete takes. */
final class ReplayMovie implements AutoCloseable {
    private final CameraCurve curve;
    private final String input=IrisReplay.inputNote(0);
    private final double rate;
    private final Path output,temporary,errors;
    private final Process encoder;
    private final OutputStream pipe;
    private int frames;
    private Path retained;
    private final ReplayMetadata metadata=new ReplayMetadata();

    ReplayMovie(Path base,CameraCurve curve,VideoFrame frame,double rate)throws IOException{
        this.curve=curve;this.rate=rate;
        Path dir=base.toAbsolutePath().getParent();Files.createDirectories(dir);
        output=dir.resolve(base.getFileName()+"_"+curve.id+".mov");
        temporary=Files.createTempFile(dir,".omt-",".part");
        errors=temporary.resolveSibling(temporary.getFileName()+".log");
        try{
            encoder=LogVideo.mov(new ProcessBuilder("ffmpeg","-nostdin","-hide_banner","-loglevel","error","-y",
                    "-f","rawvideo","-pixel_format","yuv422p10le","-video_size",frame.evenWidth()+"x"+frame.evenHeight(),
                    "-framerate",Double.toString(rate),"-colorspace","bt709","-color_range","tv","-i","pipe:0","-an","-c:v","prores_aw","-profile:v","3",
                    "-pix_fmt","yuv422p10le","-f","mov"),curve,temporary,input).redirectError(errors.toFile()).start();
            pipe=encoder.getOutputStream();
        }catch(IOException e){Files.deleteIfExists(temporary);throw new IOException("无法启动 FFmpeg，请检查 PATH",e);}
    }
    void write(byte[] data,McooCameraState camera,ReplayExposure.Reading exposure)throws IOException{
        pipe.write(data);
        metadata.append(temporary,frames,rate,camera,exposure);
        frames++;
    }
    private void await(Process process)throws Exception{
        try{
            if(!process.waitFor(120,TimeUnit.SECONDS) || process.exitValue()!=0)throw new IOException("FFmpeg 失败，见 "+errors);
        }finally{stop(process);}
    }
    // destroyForcibly is asynchronous. Windows keeps the MOV and stderr handles
    // locked until the child has actually exited, including on cancellation.
    private static void stop(Process process)throws IOException{
        if(!process.isAlive())return;
        process.destroyForcibly();
        try{
            if(!process.waitFor(5,TimeUnit.SECONDS))throw new IOException("FFmpeg 未退出，保留临时文件");
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
            throw new IOException("等待 FFmpeg 退出时中断",e);
        }
    }
    Path finish(int expected,Path audio)throws Exception{
        if(frames==0 || expected!=frames)throw new IOException("帧数不匹配："+frames+" / "+expected);
        pipe.close();await(encoder);
        Path source=temporary;
        try{
            if(audio!=null){
                source=Files.createTempFile(output.getParent(),".omt-audio-",".part");
                // AAC decoders can expose padding from the last packet. Match Flashback's video clock.
                String duration=Double.toString(frames/rate);
                await(LogVideo.mov(new ProcessBuilder("ffmpeg","-nostdin","-hide_banner","-loglevel","error","-y","-i",temporary.toString(),
                        "-i",audio.toAbsolutePath().toString(),"-map","0:v:0","-map","1:a:0?","-c:v","copy","-c:a","pcm_s24le",
                        "-af","apad=whole_dur="+duration+",atrim=duration="+duration,"-f","mov"),curve,source,input).redirectError(errors.toFile()).start());
            }
            Path dest=output;
            for(int i=2;Files.exists(dest,LinkOption.NOFOLLOW_LINKS)
                    || Files.exists(ReplayMetadata.sidecar(dest),LinkOption.NOFOLLOW_LINKS);i++){
                String name=output.getFileName().toString();dest=output.resolveSibling(name.substring(0,name.length()-4)+"_"+i+".mov");
            }
            // Exclude in-progress takes from media indexers. A Windows scanner
            // may still briefly hold the file after FFmpeg exits.
            retained=source;
            publish(source,dest);
            retained=null;
            metadata.publish(dest);
            try{curve.writeLut(output.getParent().resolve("LUTs"),false);}
            catch(IOException e){org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Cannot write monitoring LUT",e);}
            return dest;
        }finally{if(!source.equals(temporary) && !source.equals(retained))Files.deleteIfExists(source);}
    }
    private static void publish(Path source,Path dest)throws IOException{
        for(int delay=40;;delay*=2){
            try{Files.move(source,dest);return;}
            catch(FileAlreadyExistsException | NoSuchFileException e){throw e;}
            catch(FileSystemException e){
                if(delay>1280)throw new IOException("无法重命名，完整 MOV 保留在 "+source,e);
                try{Thread.sleep(delay);}
                catch(InterruptedException interrupted){
                    Thread.currentThread().interrupt();
                    throw new IOException("完整 MOV 保留在 "+source,interrupted);
                }
            }
        }
    }
    @Override public void close()throws IOException{
        metadata.close();
        stop(encoder);
        try{pipe.close();}finally{
            if(!temporary.equals(retained))Files.deleteIfExists(temporary);
            if(Files.exists(errors) && Files.size(errors)==0)Files.deleteIfExists(errors);
        }
    }
}
