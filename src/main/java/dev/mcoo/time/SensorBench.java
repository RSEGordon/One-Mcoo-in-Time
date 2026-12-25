package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.lang.Math.*;

/** Paired flat fields through production RAW capture. ISO is baked into the linear input. */
final class SensorBench {
    private static final int N=96;
    record Pair(double mean,double noise,double clip){}
    record Result(int iso,double black,double darkNoise,double grayDb,double top,double dr1,double dr2,double dr10){}
    private final short[] a=new short[N*N],b=new short[N*N];
    private final float[] flat=new float[N*N*3];
    private final StringBuilder csv=new StringBuilder("iso,input_ev,input_linear,green_dn,temporal_sd_dn,clip_fraction,snr_ratio\n");

    Pair pair(BayerSensor sensor,float level,long seed){
        Arrays.fill(flat,level);
        sensor.captureInto(N,N,flat,seed,a);
        sensor.captureInto(N,N,flat,seed+1,b);
        double sum=0,diff=0,sq=0;
        int n=0,clip=0;
        for(int y=0;y<N;y++)for(int x=1-(y&1);x<N;x+=2){
            int i=y*N+x;
            double delta=a[i]-b[i];
            sum+=a[i]+b[i];diff+=delta;sq+=delta*delta;n++;
            if(a[i]==BayerSensor.WHITE)clip++;
            if(b[i]==BayerSensor.WHITE)clip++;
        }
        return new Pair(sum/(2*n),sqrt(max(0,sq-diff*diff/n)/(2*(n-1))),clip/(2.*n));
    }
    Result sweep(int iso){
        var sensor=new BayerSensor(iso);
        var dark=pair(sensor,0,41);
        csv.append(iso+",,0,"+dark.mean+","+dark.noise+","+dark.clip+",\n");
        double[] limits={1,2,10},low={Double.NaN,Double.NaN,Double.NaN};
        double top=Double.NaN,gray=Double.NaN,prevClip=0,prevSnr=0;
        for(int k=-48;k<=18;k++){
            double ev=k/3.;
            float level=(float)(.18*pow(2,ev));
            var p=pair(sensor,level,1000+2*k);
            double snr=p.noise>0?(p.mean-dark.mean)/p.noise:Double.NaN;
            csv.append(iso+","+ev+","+level+","+p.mean+","+p.noise+","+p.clip+","+(Double.isFinite(snr)?snr:"")+"\n");
            if(k==0)gray=20*log10(snr);
            if(prevClip<.5 && p.clip>=.5){
                // Saturation is much steeper than the step wedge. Refine the crossing.
                double left=ev-1./3,right=ev;
                for(int n=0;n<8;n++){
                    double mid=(left+right)*.5;
                    float light=(float)(.18*pow(2,mid));
                    var sample=pair(sensor,light,2000+n*2);
                    double ratio=sample.noise>0?(sample.mean-dark.mean)/sample.noise:Double.NaN;
                    csv.append(iso+","+mid+","+light+","+sample.mean+","+sample.noise+","+sample.clip+","+(Double.isFinite(ratio)?ratio:"")+"\n");
                    if(sample.clip<.5)left=mid;else right=mid;
                }
                top=(left+right)*.5;
                break;
            }
            for(int i=0;i<limits.length;i++){
                double t=limits[i];
                if(k>-48 && prevSnr<t && snr>=t && !Double.isFinite(low[i]))
                    low[i]=ev-(snr-t)/(snr-prevSnr)/3;
            }
            prevClip=p.clip;prevSnr=snr;
        }
        return new Result(iso,dark.mean,dark.noise,gray,top,top-low[0],top-low[1],top-low[2]);
    }
    List<Result> write(Path dir,int selected)throws IOException{
        var rows=new ArrayList<Result>();
        var table=new StringBuilder("iso,black_dn,dark_sd_dn,gray_snr_db,clip_ev,dr_snr1_ev,dr_snr2_ev,dr_snr10_ev\n");
        var speeds=new TreeSet<>(List.of(50,100,200,400,800,1600,3200,6400,12800,selected));
        for(int iso:speeds){
            var r=sweep(iso);rows.add(r);
            table.append(iso+","+r.black+","+r.darkNoise+","+r.grayDb+","+r.top+","+r.dr1+","+r.dr2+","+r.dr10+"\n");
        }
        Files.writeString(dir.resolve("sensor-sweep.csv"),csv);
        Files.writeString(dir.resolve("sensor-summary.csv"),table);
        return rows;
    }
}
