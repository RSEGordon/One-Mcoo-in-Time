package dev.mcoo.time;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;

/** Synthetic flat fields, chart orientation and file round trips, without an OpenGL context. */
final class BayerRegression {
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static Shot shot(int k,int iso){return new Shot(LocalDateTime.of(2026,12,23,12,0),50,4,1./125,iso,0,k,false,"Standard","",false,"");}
    static void run()throws Exception{
        int w=321,h=241;float[] light=new float[w*h*3];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int p=3*(y*w+x);
            light[p]=y>h/2?.8f:.02f;light[p+1]=.1f;light[p+2]=y>h/2?.02f:.8f;
            if(x>w/3 && x<2*w/3)Arrays.fill(light,p,p+3,.18f);
        }
        var sensor=new BayerSensor(100);
        var data=sensor.capture(w,h,light,91);
        check(data.length==w*h && Arrays.equals(data,sensor.capture(w,h,light,91)),"repeatable single plane");
        check(data[0]>data[1] && data[1]>data[w+1] && data[(h-2)*w+1]>data[(h-1)*w],"RGGB orientation");
        check(new BayerSensor(50).range==4 && sensor.range==8,"full well");
        var raw=Path.of("build","raw-check");Files.createDirectories(raw);
        for(int k:new int[]{2000,3800,5600,12000}){
            Path file=raw.resolve("chart-"+k+".dng");Files.deleteIfExists(file);
            Dng.writeBayer(file,w,h,data,sensor,shot(k,100),k==5600?0:.12f);
            var preview=Negative.read(file,0,0,4096,Recipe.PRESETS[0]);
            check(preview.asShot()==k && preview.image().getWidth()==w && preview.image().getHeight()==h,"as shot WB / dimensions");
            var image=Negative.read(file,0,5600,4096,Recipe.PRESETS[0]).image();
            int top=image.getRGB(20,10),bottom=image.getRGB(20,h-10);
            check((top>>16&255)>(top&255)+80 && (bottom&255)>(bottom>>16&255)+80,"demosaic orientation");
            if(k==5600){
                double[] means=new double[3];
                for(int y=10;y<110;y++)for(int x=125;x<195;x++)for(int c=0;c<3;c++)means[c]+=(image.getRGB(x,y)>>(c*8)&255)/7000.;
                for(double mean:means)check(Math.abs(mean-108)<2,"grey card "+mean);
            }
            check(Files.size(file)<3L*w*h,"CFA strip size");
        }
        Path legacy=raw.resolve("linear.dng");Files.deleteIfExists(legacy);
        Dng.write(legacy,w,h,light,shot(5600,100),0);
        check(Negative.read(legacy,0,0,4096,Recipe.PRESETS[0]).image().getWidth()==w,"legacy DNG");
        Arrays.fill(light,100f);
        for(short code:sensor.capture(w,h,light,11))check(code<=BayerSensor.WHITE && code>BayerSensor.WHITE-400,"saturation");
        Arrays.fill(light,0f);long sum=0;
        for(short code:sensor.capture(w,h,light,11))sum+=code;
        check(Math.abs(sum/(double)(w*h)-BayerSensor.BLACK)<.1,"black level");
        System.out.println("Bayer DNG, white balance and legacy LinearRaw passed");
    }
}
