package dev.mcoo.time;

/** Stateless metering: seeking to a frame must not depend on which frames played before it. */
final class ReplayMeter {
    static final int W=17,H=11;
    private final float[] samples=new float[4*W*H];
    float[] pixels(){return samples;}
    private static double weight(int i){
        double x=(i%W-W/2)/8.,y=(i/W-H/2)/5.;
        return 1/(1+3*(x*x+y*y));
    }
    double correction(){
        double sum=0,total=0;
        for(int i=0;i<W*H;i++){
            float y=samples[4*i+1];if(!Float.isFinite(y))continue;
            double weight=weight(i);sum+=weight*Math.clamp(y,0,1);total+=weight;
        }
        return total==0?0:Math.clamp(Math.log(.18/Math.max(.0001,sum/total))/Math.log(2),-4,4);
    }
    double distance(ReplayFocus.Area area){
        if(area!=ReplayFocus.Area.WIDE)return samples[(W*H/2)*4];
        // Prefer a coherent foreground cluster to isolated near pixels or distant sky.
        double best=0,depth=Double.NaN;
        for(int i=0;i<W*H;i++){
            double z=samples[4*i];if(!Double.isFinite(z) || z<=0)continue;
            if(z>=9999){if(best==0)depth=10000;continue;}
            double score=0;
            for(int j=0;j<W*H;j++){
                double other=samples[4*j];
                if(other>0 && Math.abs(other-z)<=Math.max(.12,.08*z))score+=weight(j);
            }
            score=Math.sqrt(score)*weight(i)/Math.sqrt(Math.max(1,z));
            if(score>best){depth=z;best=score;}
        }
        return depth;
    }
    double awbKelvin(){
        double sum=0,total=0;
        for(int i=0;i<W*H;i++){
            double y=samples[4*i+1],r=samples[4*i+2],b=samples[4*i+3];
            if(!(y>.008 && y<.88 && r>0 && b>0))continue;
            double g=(y-.2126*r-.0722*b)/.7152;
            double spread=(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b)))/y;
            if(!(spread<1.25))continue;
            double w=weight(i)*(1-spread/1.25);
            sum+=w*Math.log(b/r)/Math.log(2);total+=w;
        }
        return total<1?5600:Math.clamp(5600+1600*sum/total,3200,7500);
    }
}
