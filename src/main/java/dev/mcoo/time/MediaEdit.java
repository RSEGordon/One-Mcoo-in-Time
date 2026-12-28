package dev.mcoo.time;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

/** Immutable edit decision. Preview, local export and the sharing proxy use the same filters. */
record MediaEdit(Path source,double start,double end,int exposure,int contrast,int saturation,int warmth,CropSelection.Box crop,Info info) {
    MediaEdit(Path source,double start,double end,int exposure,int contrast,int saturation,int warmth,CropSelection.Box crop){
        this(source,start,end,exposure,contrast,saturation,warmth,crop,null);
    }
    static final int W=512,H=288;
    boolean video(){return source.toString().matches("(?i).*\\.(mov|mp4)$");}
    boolean simpleStill(){return source.toString().matches("(?i).*\\.(jpg|png)$");}
    private String format(){
        if(video())return "mov";
        return switch(source.toString().toLowerCase(Locale.ROOT).substring(source.toString().lastIndexOf('.')+1)){
            case "png"->"png_pipe";case "tif"->"tiff_pipe";case "jpg"->"jpeg_pipe";default->throw new IllegalArgumentException();
        };
    }
    record Info(int width,int height,double seconds,double fps,String profile){
        // Only snap constant-rate files. An average alone is not a VFR timebase.
        double boundary(double time){return fps>0?Math.round(time*fps)/fps:time;}
        double position(double time){
            double last=fps>0?seconds-1/fps:seconds-.05;
            return Math.clamp(boundary(time),0,Math.max(0,last));
        }
        double previewTime(double from,int index){
            // fps=12:round=up holds the last source frame at or before the preview timestamp.
            double t=from+index/12.;
            return position(fps>0?Math.floor(t*fps+1e-6)/fps:t);
        }
        private static double rate(String text){
            if(text==null)return 0;
            String[] parts=text.split("/",-1);
            if(parts.length>2)return 0;
            try{
                double rate=Double.parseDouble(parts[0])/(parts.length==2?Double.parseDouble(parts[1]):1);
                return Double.isFinite(rate) && rate>0?rate:0;
            }catch(NumberFormatException e){return 0;}
        }
        static double constantRate(Properties fields){
            double nominal=rate(fields.getProperty("r_frame_rate"));
            double average=rate(fields.getProperty("avg_frame_rate"));
            return nominal>0 && Math.abs(nominal-average)<1e-6*nominal?average:0;
        }
    }
    Info probe()throws Exception{
        if(info!=null)return info;
        if(simpleStill()){
            try(var in=ImageIO.createImageInputStream(source.toFile())){
                var decoder=ImageIO.getImageReaders(in).next();
                try{decoder.setInput(in,true,true);return new Info(decoder.getWidth(0),decoder.getHeight(0),0,0,"");}
                finally{decoder.dispose();}
            }
        }
        var p=new ProcessBuilder("ffprobe","-v","error","-f",format(),"-protocol_whitelist","file","-select_streams","v:0","-show_entries","stream=width,height,nb_frames,r_frame_rate,avg_frame_rate:format=duration:format_tags=omt_profile","-of","default=noprint_wrappers=1",source.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        await(p,15);
        var fields=new Properties();
        // ffprobe prefixes container tags with "TAG:". Preserve the colon, which
        // Properties.load would interpret as the end of the key.
        try(var input=p.inputReader(java.nio.charset.StandardCharsets.UTF_8)){
            for(String line;(line=input.readLine())!=null;){
                int cut=line.indexOf('=');
                if(cut>0)fields.setProperty(line.substring(0,cut),line.substring(cut+1));
            }
        }
        double d=video()?Double.parseDouble(fields.getProperty("duration")):0;
        int w=Integer.parseInt(fields.getProperty("width")),h=Integer.parseInt(fields.getProperty("height"));
        if(w<=0 || h<=0 || !Double.isFinite(d) || video() && d<=0)throw new IOException("无法识别素材");
        double fps=video()?Info.constantRate(fields):0;
        // The container can run longer than the picture (e.g. a padded audio packet).
        if(fps>0){
            try{
                long count=Long.parseLong(fields.getProperty("nb_frames",""));
                if(count>0)d=count/fps;
            }catch(NumberFormatException ignored){}
        }
        return new Info(w,h,d,fps,fields.getProperty("TAG:omt_profile","").trim());
    }
    private static void await(Process p,int seconds)throws Exception{
        try{if(!p.waitFor(seconds,TimeUnit.SECONDS) || p.exitValue()!=0)throw new IOException("FFmpeg 处理失败");}
        finally{if(p.isAlive())p.destroyForcibly();}
    }
    private ProcessBuilder command(double time,String extra,boolean singleFrame)throws IOException{
        var filters=new ArrayList<String>();
        var cmd=new ArrayList<>(List.of("ffmpeg","-nostdin","-v","error","-n","-protocol_whitelist","file","-threads","2","-f",format()));
        double stop=end;
        String profile="";
        if(video()){
            try{
                var clock=probe();
                profile=clock.profile();
                time=clock.position(time);
                stop=clock.boundary(end);
            }catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
            catch(Exception e){throw new IOException("无法读取视频帧率",e);}
            cmd.addAll(List.of("-ss",Double.toString(time)));
        }
        cmd.addAll(List.of("-i",source.toAbsolutePath().toString(),"-map","0:v:0","-map_metadata","-1"));
        if(video() && !singleFrame){
            if(stop<=time)throw new IOException("选段不足一帧");
            cmd.addAll(List.of("-t",Double.toString(stop-time)));
        }
        if(format().equals("tiff_pipe"))profile=LogTiff.profile(source);
        Path lutDir=null;
        for(var c:CameraCurve.ALL){
            boolean tagged=!profile.isEmpty();
            if(tagged?!profile.equals(c.id):!source.getFileName().toString().matches(".*_"+c.id+"(_[0-9]+)?[.](mov|tif)"))continue;
            lutDir=source.toAbsolutePath().getParent().resolve("LUTs");
            String table=c.monitor(lutDir,tagged || video());
            if(video()){
                // Map signal S to (64+876*S)/1023 before RGB conversion. Ordinary TV expansion would clip superwhites.
                filters.add("format=yuv422p16le,lutyuv=y=4096+val*876/1023:u=32768+(val-32768)*876/1023:v=32768+(val-32768)*876/1023");
                filters.add("scale=in_color_matrix=bt709:in_range=tv:out_range=full,format=gbrp16le");
            }
            filters.add("lut3d=file="+table);
            break;
        }
        if(crop!=null)filters.add("crop="+crop.width()+":"+crop.height()+":"+crop.x()+":"+crop.y()+":exact=1");
        if(exposure!=0)filters.add("exposure=exposure="+(exposure/3.));
        if(warmth!=0)filters.add("colorbalance=rm="+(warmth*.025)+":bm="+(-warmth*.025));
        if(contrast!=0 || saturation!=0)filters.add("eq=contrast="+(1+contrast*.05)+":saturation="+(1+saturation*.1));
        filters.add(extra);cmd.addAll(List.of("-vf",String.join(",",filters)));
        var pb=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD);
        if(lutDir!=null)pb.directory(lutDir.toFile());
        return pb;
    }
    Process preview(double time,boolean play)throws IOException{
        var pb=command(time,(play?"fps=12:round=up,":"")+"scale=512:288:force_original_aspect_ratio=decrease,pad=512:288:(ow-iw)/2:(oh-ih)/2",!play);
        if(!play)pb.command().addAll(List.of("-frames:v","1"));
        pb.command().addAll(List.of("-an","-f","rawvideo","-pix_fmt","rgba","pipe:1"));return pb.start();
    }
    Path export(Path dir,boolean proxy)throws Exception{
        Files.createDirectories(dir);
        String ext=video()?".mp4":proxy?".jpg":".png";
        var dest=dir.resolve("EDIT_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,5)+ext);
        String filter=proxy?"scale='min(1280,iw)':'min(1280,ih)':force_original_aspect_ratio=decrease,":"";
        // The Log monitor LUT produces full-range RGB. Convert the pixels as well as tagging the encode.
        var pb=command(start,filter+(video()?"pad=ceil(iw/2)*2:ceil(ih/2)*2,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p":"null"),false);
        if(video())pb.command().addAll(List.of("-map","0:a:0?","-c:a","aac","-c:v","libx264","-preset","veryfast","-crf",proxy?"25":"17","-pix_fmt","yuv420p","-colorspace","bt709","-color_range","tv","-movflags","+faststart"));
        else pb.command().addAll(List.of("-frames:v","1","-q:v","2"));
        if(proxy)pb.command().addAll(List.of("-fs","18000000"));
        pb.command().add(dest.toAbsolutePath().toString());
        try{await(pb.start(),600);if(!Files.isRegularFile(dest)||Files.size(dest)==0)throw new IOException();return dest;}
        catch(Exception e){Files.deleteIfExists(dest);throw e;}
    }
}
