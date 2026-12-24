package dev.mcoo.time;

import java.nio.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.Arrays;

final class PhotometryRegression {
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static final Path ROOT=Path.of("build","raw-check");
    private static Path fresh(String name)throws Exception{
        Path path=ROOT.resolve(name);
        Files.deleteIfExists(path);
        return path;
    }
    static void run()throws Exception{
        Files.createDirectories(ROOT);
        float[] steps={0,.005625f,.01125f,.0225f,.045f,.09f,.18f,.36f,.72f,.90f,1.44f,2.88f,5.76f,11.52f,20,32,64};
        int[] ref={95,133,171,219,279,347,420,496,573,598,651,729,808,886,949,1002,1019};
        int w=steps.length,h=3;
        float[] rgb=new float[w*h*3];
        for(int i=0;i<w*h;i++)Arrays.fill(rgb,3*i,3*i+3,steps[i%w]);
        VideoFrame frame=VideoFrame.of(w,h,0);
        int pixels=frame.evenWidth()*frame.evenHeight();
        byte[] bytes=new byte[pixels*4];
        for(var curve:new CameraCurve[]{CameraCurve.SONY,CameraCurve.find("SLog3Wide")}){
            LogVideo.pack(curve,rgb,w,h,frame,bytes);
            var samples=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            for(int p=0;p<pixels;p++){
                check(samples.get(p)==ref[Math.min(w-1,p%(w+1))],"CPU Y "+p+" "+curve.id);
                check(samples.get(p+pixels)==512,"CPU neutral chroma");
            }
            for(float x:steps)if(x<=32)check(Math.abs(SLog3.decode(curve.signal(x))-x)<.0001,"Sony inverse "+x);
        }
        Path log=fresh("renamed.tif");
        LogTiff.write(log,w,h,rgb,CameraCurve.SONY,0,0,"fixture");
        check(LogTiff.profile(log).equals(CameraCurve.SONY.id),"embedded TIFF profile");

        // Bottom-up input, asymmetric colors, HDR peak requiring five stops of DNG scaling.
        w=64;h=48;rgb=new float[w*h*3];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=3*(y*w+x);
            rgb[i]=y<h/2?.09f:.72f;rgb[i+1]=.18f;rgb[i+2]=x<w/2?.36f:20f;
        }
        for(int k:new int[]{2000,3800,5600,12000}){
            Shot shot=new Shot(LocalDateTime.of(2026,12,23,12,0),50,4,1./125,400,-2,k,false,"Test","",false,"fixture");
            float tint=k==5600?0:.12f;
            Path dng=fresh("linear-"+k+".dng"),exr=fresh("float-"+k+".exr");
            Dng.write(dng,w,h,rgb,shot,tint);
            Exr.write(exr,w,h,rgb,shot,tint);
            for(Path path:new Path[]{dng,exr}){
                for(int thirds:new int[]{-3,0,3}){
                    var preview=Negative.read(path,thirds,0,4096,Recipe.PRESETS[0]);
                    check(preview.asShot()==k && preview.image().getWidth()==w && preview.image().getHeight()==h,"RAW dimensions and WB");
                    double gain=Math.pow(2,thirds/3.);
                    double[] expected={.72*gain*Math.pow(2,(k-5600)/3200.),.18*gain*Math.pow(2,-tint),.36*gain*Math.pow(2,(5600-k)/3200.)};
                    int actual=preview.image().getRGB(0,0);
                    for(int c=0;c<3;c++){
                        int value=actual>>(16-8*c)&255;
                        double v=expected[c];
                        check(Math.abs(value-255*Math.pow(v/(1+v),1/2.2))<1.1,"RAW exposure and WB "+path);
                    }
                }
            }
            if(k==5600){
                byte[] broken=Files.readAllBytes(exr);
                int start=broken.length-h*(8+12*w);
                broken[start-h*8]^=1;
                Path corrupt=Files.write(fresh("bad-offset.tmp"),broken);
                try{
                    Negative.read(corrupt,0,0,512,Recipe.PRESETS[0]);
                    throw new AssertionError("bad EXR offset accepted");
                }catch(java.io.IOException expected){}finally{Files.delete(corrupt);}
            }
        }
        System.out.println("Log codes, TIFF profile, RAW exposure, white balance and EXR offsets passed");
    }
}
