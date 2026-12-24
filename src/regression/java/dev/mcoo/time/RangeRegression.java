package dev.mcoo.time;

import java.nio.file.*;
import java.util.*;

/** Flat-field temporal noise on unmixed virtual CFA samples, before demosaic and grading. */
final class RangeRegression {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void calibration(){
        var options=Map.of("BLOOM","true","COLOR","3");
        var id=InputProfile.key("pack",options);
        var swapped=new LinkedHashMap<String,String>();swapped.put("COLOR","3");swapped.put("BLOOM","true");
        check(id.equals(InputProfile.key("pack",swapped)),"key order");
        var memory=new Properties();
        var input=new InputProfile(memory,id);
        check(input.gain()==1 && !input.reference(),"backwards compatible sampling");
        input.reference(true);input.level(1000);
        check(new InputProfile(memory,id).gain()==2,"stored gain");
        swapped.put("COLOR","4");
        check(!new InputProfile(memory,InputProfile.key("pack",swapped)).reference(),"profile isolation");
        input.reference(false);check(input.gain()==1,"no gain on original branch");
        var patch=new GrayCard.Sample();
        double[] gain=new RawBalance(4300,-.06).gains();
        for(int i=0;i<40;i++)patch.add(.09/gain[0],.09/gain[1],.09/gain[2]);
        var card=patch.resolve();
        check(card.kelvin()==4300 && card.tint()==-3 && card.correction(0)==1000,"gray card");
        patch.add(1,1,1);check(patch.resolve()==null,"mixed patch rejected");
        float[] values=new float[100];Arrays.fill(values,.18f);values[0]=0;values[1]=.045f;values[98]=.72f;values[99]=40;
        check(Math.abs(GrayCard.span(values,100)-4)<1e-5,"percentile span");
        values[1]=0;check(Double.isNaN(GrayCard.span(values,100)),"unbounded span");
    }
    private static final int SIDE=96;
    private static final class Stats {
        int n,clipped;
        double sum,noise;
        void add(int a,int b){
            sum+=a+b;noise+=(double)(a-b)*(a-b);n+=2;
            if(a==BayerSensor.WHITE)clipped++;
            if(b==BayerSensor.WHITE)clipped++;
        }
        double mean(){return sum/n;}
        double sd(){return Math.sqrt(noise/n);}
    }
    private static Stats[] field(BayerSensor sensor,float x,long seed){
        float[] light=new float[3*SIDE*SIDE];Arrays.fill(light,x);
        short[] a=sensor.capture(SIDE,SIDE,light,seed);
        short[] b=sensor.capture(SIDE,SIDE,light,seed+1);
        var stats=new Stats[]{new Stats(),new Stats(),new Stats()};
        for(int p=0;p<a.length;p++)stats[BayerSensor.channel(p%SIDE,p/SIDE)].add(a[p],b[p]);
        return stats;
    }
    static void run()throws Exception{
        calibration();
        var root=Path.of("build","raw-check");Files.createDirectories(root);
        try(var out=Files.newBufferedWriter(root.resolve("range.csv"))){
            out.write("iso,ev,input,channel,black,signal,noise,snr,clipped,sites_per_frame\n");
            for(int iso:new int[]{50,100,400,800,1600,3200,6400}){
                var sensor=new BayerSensor(iso);
                long seed=3000000L+10000L*iso;
                var dark=field(sensor,0,seed);
                for(var c:dark)check(Math.abs(c.mean()-BayerSensor.BLACK)<.5,"dark offset");
                for(int step=-96;step<=42;step++){
                    double ev=step/6.;
                    float x=(float)(.18*Math.pow(2,ev));
                    var stats=field(sensor,x,seed+2*(step+97));
                    for(int c=0;c<3;c++){
                        var a=stats[c];
                        double signal=a.mean()-dark[c].mean();
                        double noise=a.sd(),clip=(double)a.clipped/a.n;
                        if(step==0)check(signal>0 && noise>0 && clip==0,"middle gray");
                        if(step==42)check(clip>.999,"CFA saturation");
                        out.write(iso+","+ev+","+x+","+"RGB".charAt(c)+","+dark[c].mean()+","+signal+","+noise+","
                                +(noise>0?signal/noise:0)+","+clip+","+a.n/2+"\n");
                    }
                }
            }
        }
        System.out.println("HDR profiles, gray card, scene span and paired Bayer flat fields passed");
    }
}
