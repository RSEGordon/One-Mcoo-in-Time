package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/** Offline export has no wall clock and never drops or repeats frames. Publish only complete takes. */
final class ReplayMovie implements AutoCloseable {
    private final CameraCurve curve;
    private final double rate;
    private final Path output,temporary,errors;
    private final Process encoder;
    private final OutputStream pipe;
    private int frames;

    ReplayMovie(Path base,CameraCurve curve,VideoFrame frame,double rate)throws IOException{
        this.curve=curve;this.rate=rate;
        Path dir=base.toAbsolutePath().getParent();Files.createDirectories(dir);
        output=dir.resolve(base.getFileName()+"_"+curve.id+".mov");
        temporary=Files.createTempFile(dir,".omt-",".mov");
        errors=temporary.resolveSibling(temporary.getFileName()+".log");
        try{
            encoder=new ProcessBuilder("ffmpeg","-nostdin","-hide_banner","-loglevel","error","-y",
                    "-f","rawvideo","-pixel_format","yuv422p10le","-video_size",frame.evenWidth()+"x"+frame.evenHeight(),
                    "-framerate",Double.toString(rate),"-i","pipe:0","-an","-c:v","prores_aw","-profile:v","3","-tag:v","apch",
                    "-pix_fmt","yuv422p10le","-colorspace","bt709","-color_range","tv","-metadata","comment="+curve.label()+"; video levels",
                    temporary.toString()).redirectError(errors.toFile()).start();
            pipe=encoder.getOutputStream();
        }catch(IOException e){Files.deleteIfExists(temporary);throw new IOException("无法启动 FFmpeg，请检查 PATH",e);}
    }
    void write(byte[] data)throws IOException{pipe.write(data);frames++;}
    private void await(Process process)throws Exception{
        try{
            if(!process.waitFor(120,TimeUnit.SECONDS) || process.exitValue()!=0)throw new IOException("FFmpeg 失败，见 "+errors);
        }finally{if(process.isAlive())process.destroyForcibly();}
    }
    Path finish(int expected,Path audio)throws Exception{
        if(frames==0 || expected!=frames)throw new IOException("帧数不匹配："+frames+" / "+expected);
        pipe.close();await(encoder);
        Path source=temporary;
        try{
            if(audio!=null){
                source=Files.createTempFile(output.getParent(),".omt-audio-",".mov");
                // AAC decoders can expose padding from the last packet. Match Flashback's video clock.
                String duration=Double.toString(frames/rate);
                await(new ProcessBuilder("ffmpeg","-nostdin","-hide_banner","-loglevel","error","-y","-i",temporary.toString(),
                        "-i",audio.toAbsolutePath().toString(),"-map","0:v:0","-map","1:a:0?","-c:v","copy","-c:a","pcm_s24le",
                        "-af","apad=whole_dur="+duration+",atrim=duration="+duration,
                        "-movflags","+faststart",source.toString()).redirectError(errors.toFile()).start());
            }
            Path dest=output;
            for(int i=2;Files.exists(dest,LinkOption.NOFOLLOW_LINKS);i++){
                String name=output.getFileName().toString();dest=output.resolveSibling(name.substring(0,name.length()-4)+"_"+i+".mov");
            }
            Files.move(source,dest);
            try{curve.writeLut(output.getParent().resolve("LUTs"));}
            catch(IOException e){org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Cannot write monitoring LUT",e);}
            return dest;
        }finally{if(!source.equals(temporary))Files.deleteIfExists(source);}
    }
    @Override public void close()throws IOException{
        if(encoder.isAlive())encoder.destroyForcibly();
        try{pipe.close();}finally{
            Files.deleteIfExists(temporary);
            if(Files.exists(errors) && Files.size(errors)==0)Files.deleteIfExists(errors);
        }
    }
}
