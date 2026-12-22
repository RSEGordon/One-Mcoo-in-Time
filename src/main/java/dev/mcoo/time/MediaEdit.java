package dev.mcoo.time;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Immutable edit decision. Preview, local export and the sharing proxy use the same filters. */
record MediaEdit(Path source,double start,double end,int exposure,int contrast,int saturation,int warmth,int crop,double zoom,double anchorX,double anchorY) {
    static final String[] CROPS={"原画幅","16:9","4:3","1:1","9:16"};
    static final int W=512,H=288;
    boolean video(){return source.toString().matches("(?i).*\\.(mov|mp4)$");}
    private String format(){
        if(video())return "mov";
        return switch(source.toString().toLowerCase(Locale.ROOT).substring(source.toString().lastIndexOf('.')+1)){
            case "png"->"png_pipe";case "tif"->"tiff_pipe";case "jpg"->"jpeg_pipe";default->throw new IllegalArgumentException();
        };
    }
    double duration()throws Exception{
        if(!video())return 0;
        var p=new ProcessBuilder("ffprobe","-v","error","-f","mov","-protocol_whitelist","file","-show_entries","format=duration","-of","csv=p=0",source.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        await(p,15);
        double value=Double.parseDouble(new String(p.getInputStream().readNBytes(64)).strip());
        if(!Double.isFinite(value)||value<=0)throw new IOException("没有可用的视频时长");return value;
    }
    private static void await(Process p,int seconds)throws Exception{
        try{if(!p.waitFor(seconds,TimeUnit.SECONDS) || p.exitValue()!=0)throw new IOException("FFmpeg 处理失败");}
        finally{if(p.isAlive())p.destroyForcibly();}
    }
    private ProcessBuilder command(double time,String extra)throws IOException{
        var filters=new ArrayList<String>();
        var cmd=new ArrayList<>(List.of("ffmpeg","-nostdin","-v","error","-n","-protocol_whitelist","file","-threads","2","-f",format()));
        if(video())cmd.addAll(List.of("-ss",Double.toString(time)));
        cmd.addAll(List.of("-i",source.toAbsolutePath().toString(),"-map","0:v:0","-map_metadata","-1"));
        if(video())cmd.addAll(List.of("-t",Double.toString(Math.max(.01,end-time))));
        for(var c:CameraCurve.ALL)if(source.getFileName().toString().contains("_"+c.id+".")){
            var dir=source.getParent().resolve("LUTs");c.writeLut(dir);
            filters.add("lut3d=file="+c.lut());break;
        }
        if(crop>0 || zoom>1){
            String ratio=crop==0?"iw/ih":CROPS[crop].replace(':','/');
            String w="min(iw,ih*("+ratio+"))/"+zoom,h="min(ih,iw/("+ratio+"))/"+zoom;
            filters.add("crop='"+w+"':'"+h+"':'(iw-ow)*"+anchorX+"':'(ih-oh)*"+anchorY+"'");
        }
        if(exposure!=0)filters.add("exposure=exposure="+(exposure/3.));
        if(warmth!=0)filters.add("colorbalance=rm="+(warmth*.025)+":bm="+(-warmth*.025));
        if(contrast!=0 || saturation!=0)filters.add("eq=contrast="+(1+contrast*.05)+":saturation="+(1+saturation*.1));
        filters.add(extra);cmd.addAll(List.of("-vf",String.join(",",filters)));
        var pb=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD);
        if(filters.getFirst().startsWith("lut3d"))pb.directory(source.getParent().resolve("LUTs").toFile());
        return pb;
    }
    Process preview(double time,boolean play)throws IOException{
        var pb=command(time,(play?"fps=12,":"")+"scale=512:288:force_original_aspect_ratio=decrease,pad=512:288:(ow-iw)/2:(oh-ih)/2");
        if(!play)pb.command().addAll(List.of("-frames:v","1"));
        pb.command().addAll(List.of("-an","-f","rawvideo","-pix_fmt","rgba","pipe:1"));return pb.start();
    }
    Path export(Path dir,boolean proxy)throws Exception{
        Files.createDirectories(dir);
        String ext=video()?".mp4":proxy?".jpg":".png";
        var dest=dir.resolve("EDIT_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,5)+ext);
        String filter=proxy?"scale='min(1280,iw)':'min(1280,ih)':force_original_aspect_ratio=decrease,":"";
        var pb=command(start,filter+(video()?"pad=ceil(iw/2)*2:ceil(ih/2)*2":"null"));
        if(video())pb.command().addAll(List.of("-map","0:a:0?","-c:a","aac","-c:v","libx264","-preset","veryfast","-crf",proxy?"25":"17","-pix_fmt","yuv420p","-movflags","+faststart"));
        else pb.command().addAll(List.of("-frames:v","1","-q:v","2"));
        if(proxy)pb.command().addAll(List.of("-fs","18000000"));
        pb.command().add(dest.toAbsolutePath().toString());
        try{await(pb.start(),600);if(!Files.isRegularFile(dest)||Files.size(dest)==0)throw new IOException();return dest;}
        catch(Exception e){Files.deleteIfExists(dest);throw e;}
    }
}
