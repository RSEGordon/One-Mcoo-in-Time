package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** End-to-end F7 tests. Run explicitly with mediaRegression, FFmpeg and ffprobe on PATH. */
public final class MediaRegression {
    private static final int W=128,H=72;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static byte[] run(String... command)throws Exception{
        var p=new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try{
            byte[] bytes=p.getInputStream().readAllBytes();
            check(p.waitFor(30,TimeUnit.SECONDS) && p.exitValue()==0,Arrays.toString(command));
            return bytes;
        }finally{if(p.isAlive())p.destroyForcibly();}
    }
    private static Properties probe(Path file,String stream)throws Exception{
        var p=new Properties();
        p.load(new ByteArrayInputStream(run("ffprobe","-v","error","-select_streams",stream,
                "-show_entries","stream=width,height,start_time,duration,nb_frames,color_range,color_space,avg_frame_rate",
                "-of","default=noprint_wrappers=1",file.toString())));
        return p;
    }
    private static double seconds(Properties stream,String key){return Double.parseDouble(stream.getProperty(key));}
    private static int level(int frame){return 32+(frame*27)%184;}
    private static void trim(Path dir,String rate,double fps)throws Exception{
        // A unique luma per frame makes a one-frame slip visible even when frame counts agree.
        Path raw=dir.resolve("counter.yuv"),source=dir.resolve("recording.mp4");
        int count=(int)Math.round(fps);
        try(var out=Files.newOutputStream(raw)){
            byte[] frame=new byte[W*H*3/2];Arrays.fill(frame,(byte)128);
            for(int i=0;i<count;i++){Arrays.fill(frame,0,W*H,(byte)level(i));out.write(frame);}
        }
        run("ffmpeg","-nostdin","-v","error","-s",W+"x"+H,"-pix_fmt","yuv420p","-framerate",rate,
                "-f","rawvideo","-i",raw.toString(),"-f","lavfi","-i","aevalsrc=if(eq(n\\,24000)\\,0.9\\,0):s=48000",
                "-t",Double.toString(count/fps),"-c:v","libx264","-crf","0","-colorspace","bt709",
                "-color_range","tv","-c:a","aac",source.toString());
        double in=.1,out=.8;
        int first=(int)Math.round(in*fps),limit=(int)Math.round(out*fps);
        var edit=new MediaEdit(source,in,out,0,0,0,0,null);
        var movie=edit.export(dir,false);
        var video=probe(movie,"v:0");var audio=probe(movie,"a:0");
        check(seconds(video,"start_time")==0 && seconds(audio,"start_time")==0,"Nonzero start "+rate+" "+video+" "+audio);
        check(Integer.parseInt(video.getProperty("nb_frames"))==limit-first,"Wrong frame count "+video);
        check(Math.abs(seconds(audio,"duration")-seconds(video,"duration"))<.0011,"Audio tail "+video+" "+audio);
        // A silent track cannot reveal a mux offset. Follow the impulse placed
        // at sample 24,000 through both AAC encodes and the actual in-point.
        byte[] pcm=run("ffmpeg","-nostdin","-v","error","-i",movie.toString(),"-vn","-f","s16le","pipe:1");
        int peak=0,when=-1;
        for(int i=0;i+1<pcm.length;i+=2){
            int amp=Math.abs((short)((pcm[i]&255) | pcm[i+1]<<8));
            if(amp>peak){peak=amp;when=i/2;}
        }
        long expectedPulse=24000-Math.round(first*48000/fps);
        check(peak>1000 && Math.abs(when-expectedPulse)<=2,"Audio pulse "+rate+" at "+when+" expected "+expectedPulse);
        byte[] decoded=run("ffmpeg","-nostdin","-v","error","-i",movie.toString(),"-an","-pix_fmt","yuv420p","-f","rawvideo","pipe:1");
        check(decoded.length==(limit-first)*W*H*3/2,"Unexpected decoded length");
        for(int i=first;i<limit;i++){
            int value=decoded[(i-first)*W*H*3/2+W*H/2]&255;
            check(Math.abs(value-level(i))<=2,"Expected source frame "+i+" / "+level(i)+", got "+value);
        }
        var clock=edit.probe();
        check(Math.abs(clock.fps()-fps)<1e-6,"CFR detection");
        var preview=edit.preview(in,true);
        byte[] pixels=preview.getInputStream().readAllBytes();
        check(preview.waitFor(15,TimeUnit.SECONDS) && preview.exitValue()==0,"Preview failed");
        int stride=MediaEdit.W*MediaEdit.H*4;
        check(pixels.length>=7*stride,"Short preview");
        for(int i=0;i<pixels.length/stride;i++){
            int index=(int)Math.round(clock.previewTime(clock.position(in),i)*fps);
            check(index>=first && index<limit,"Preview outside trim "+rate+" at "+index);
            int expected=(int)Math.round((level(index)-16)*255./219);
            int sample=pixels[i*stride+stride/2]&255;
            check(Math.abs(sample-expected)<=3,"Preview cursor "+rate+" at "+i+" expected "+index+" / "+expected+" got "+sample);
        }
        var last=edit.preview(clock.seconds(),false);
        byte[] still=last.getInputStream().readAllBytes();
        check(last.waitFor(15,TimeUnit.SECONDS) && last.exitValue()==0 && still.length==stride
                && Math.abs((still[stride/2]&255)-(level(count-1)-16)*255./219)<=3,"Last frame "+rate);
        var one=new MediaEdit(source,1/fps,2/fps,0,0,0,0,null,clock);
        check(probe(one.export(dir,false),"v:0").getProperty("nb_frames").equals("1"),"Single-frame cut");
        var single=one.preview(one.start(),true);
        byte[] frame=single.getInputStream().readAllBytes();
        check(single.waitFor(15,TimeUnit.SECONDS) && single.exitValue()==0 && frame.length==stride
                && Math.abs((frame[stride/2]&255)-(level(1)-16)*255./219)<=3,"Single-frame preview "+rate+" bytes="+frame.length);
        System.out.println(rate+" trim passed, frames ["+first+", "+limit+"), start=0, pulse delta "+(when-expectedPulse)+" samples");
    }
    private static void log(Path dir)throws Exception{
        Path source=dir.resolve("renamed.mov");
        run("ffmpeg","-nostdin","-v","error","-f","lavfi","-i",
                "nullsrc=s="+W+"x"+H+":r=24,format=yuv422p10le,geq=lum='if(lt(X,W/2),420,940)':cb=512:cr=512",
                "-frames:v","4","-c:v","prores_aw","-profile:v","3","-colorspace","bt709",
                "-metadata","omt_profile=SLog3_SGamut3Cine","-movflags","+use_metadata_tags",source.toString());
        var edit=new MediaEdit(source,0,4./24,0,0,0,0,null);
        Path out=edit.export(dir,false);
        var tags=probe(out,"v:0");
        check("tv".equals(tags.getProperty("color_range")) && "bt709".equals(tags.getProperty("color_space")),"SDR colour tags "+tags);
        var rgb=run("ffmpeg","-nostdin","-v","error","-i",out.toString(),"-frames:v","1","-pix_fmt","rgb24","-f","rawvideo","pipe:1");
        check(Math.abs((rgb[3*W/4]&255)-116)<=3 && Math.abs((rgb[9*W/4]&255)-249)<=3,"LUT gray or highlight changed");
        System.out.println("Renamed S-Log3 MOV: gray, highlights and BT.709 video range passed");
    }
    private static void colourChart(Path dir,CameraCurve curve)throws Exception{
        // Check all three channels through the camera, 4:2:2, the monitoring
        // LUT and an actual 4:2:0 delivery. Gray alone cannot catch a wrong matrix.
        float[][] swatches={{.18f,.18f,.18f},{.55f,.07f,.07f},{.07f,.55f,.07f},{.07f,.07f,.55f},
                {.55f,.55f,.07f},{.07f,.55f,.55f},{.55f,.07f,.55f},{.8f,.8f,.8f}};
        float[] rgb=new float[W*H*3];
        for(int i=0;i<W*H;i++)System.arraycopy(swatches[(i%W)/16],0,rgb,3*i,3);
        byte[] yuv=new byte[W*H*4];
        LogVideo.pack(curve,rgb,W,H,VideoFrame.of(W,H,0),yuv);
        Path raw=Files.write(dir.resolve("chart.yuv"),yuv),source=dir.resolve("renamed.mov");
        run("ffmpeg","-nostdin","-v","error","-s",W+"x"+H,"-pix_fmt","yuv422p10le","-framerate","24",
                "-f","rawvideo","-i",raw.toString(),"-c:v","prores_aw","-profile:v","3","-colorspace","bt709",
                "-metadata","omt_profile="+curve.id,"-movflags","+use_metadata_tags",source.toString());
        var info=new MediaEdit(source,0,0,0,0,0,0,null).probe();
        check(info.profile().equals(curve.id),"Tagged Log profile");
        var item=new MediaEdit(source,0,info.seconds(),0,0,0,0,null,info);
        var movie=item.export(dir,false);
        var display=run("ffmpeg","-nostdin","-v","error","-i",movie.toString(),"-frames:v","1","-pix_fmt","rgb24","-f","rawvideo","pipe:1");
        var preview=item.preview(0,false);
        var screen=preview.getInputStream().readAllBytes();
        check(preview.waitFor(15,TimeUnit.SECONDS) && preview.exitValue()==0 && screen.length==MediaEdit.W*MediaEdit.H*4,"Chart preview");
        int peak=0,match=0;
        for(int i=0;i<swatches.length;i++)for(int c=0;c<3;c++){
            double x=swatches[i][c];
            int target=(int)Math.round(255*Math.pow(x/(1+x),1/2.4));
            int value=display[3*(W*H/2+16*i+8)+c]&255;
            int shown=screen[4*(MediaEdit.W*MediaEdit.H/2+64*i+32)+c]&255;
            peak=Math.max(peak,Math.abs(value-target));
            match=Math.max(match,Math.abs(shown-value));
        }
        System.out.println(curve.id+" chart max display error "+peak+", preview delta "+match+" / 255");
        check(peak<=12 && match<=7,"RGB chart "+curve.id);
    }
    private static void monitorTables(Path folder)throws Exception{
        var curve=CameraCurve.SONY;
        Files.writeString(folder.resolve(curve.lut()),"existing video project");
        Files.writeString(folder.resolve(curve.codeLut()),"existing TIFF project");
        try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()){
            var still=pool.submit(()->{curve.writeLut(folder,true);return curve.monitor(folder,true);});
            var movie=pool.submit(()->{curve.writeLut(folder,false);return curve.monitor(folder,false);});
            for(var table:List.of(still.get(),movie.get())){
                try(var lines=Files.lines(folder.resolve(table))){
                    var text=lines.iterator();
                    check(text.next().startsWith("TITLE ") && text.next().equals("LUT_3D_SIZE 65"),"65 cube header");
                    int n=0;while(text.hasNext()){text.next();n++;}
                    check(n==65*65*65,"Incomplete neutral LUT");
                }
            }
        }
        check(Files.readString(folder.resolve(curve.lut())).equals("existing video project")
                && Files.readString(folder.resolve(curve.codeLut())).equals("existing TIFF project"),"Existing LUT overwritten");
        System.out.println("Concurrent LUT creation and legacy v1/v2 preservation passed");
    }
    private static void rateFallback(){
        var p=new Properties();
        p.setProperty("avg_frame_rate","30000/1001");
        p.setProperty("r_frame_rate","60/1");
        check(MediaEdit.Info.constantRate(p)==0,"VFR average treated as CFR");
        for(String s:List.of("0/0","NaN","1/0","N/A","-2","1/2/3")){
            p.setProperty("avg_frame_rate",s);p.setProperty("r_frame_rate",s);
            check(MediaEdit.Info.constantRate(p)==0,"Invalid rate "+s);
        }
    }
    public static void main(String[] args)throws Exception{
        var root=Files.createTempDirectory("omt-media-");
        try{
            for(int rate:new int[]{24,25,30,50,60})trim(Files.createDirectory(root.resolve("fps"+rate)),Integer.toString(rate),rate);
            for(int rate:new int[]{24000,30000,60000})trim(Files.createDirectory(root.resolve("fps"+rate)),rate+"/1001",rate/1001.);
            log(root);
            rateFallback();
            for(var curve:CameraCurve.ALL)colourChart(Files.createDirectory(root.resolve(curve.id)),curve);
            monitorTables(Files.createDirectory(root.resolve("LUTs-compat")));
        }finally{
            try(var paths=Files.walk(root)){
                for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);
            }
        }
    }
}
