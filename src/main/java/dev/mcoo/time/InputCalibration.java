package dev.mcoo.time;

/** Digital input alignment only. Fit neutral gains, reserve the other steps and colours for validation. */
final class InputCalibration {
    private static final float[] GRAY={0,.0028125f,.01125f,.045f,.09f,.18f,.36f,.72f,.90f,2.88f,11.52f};
    private static final float[] COLOR={.72f,.09f,.045f, .045f,.72f,.09f, .09f,.045f,.72f,
                                        .05f,.32f,.48f, .55f,.24f,.105f};
    static final int WIDTH=16, HEIGHT=4, MID=5;
    static final Gain UNITY=new Gain(0,0,0);
    record Gain(int r,int g,int b) {
        Gain {
            // Refuse large corrections. They suggest a different transfer or a creative effect.
            if(r< -125 || r>125 || g< -125 || g>125 || b< -125 || b>125)
                throw new IllegalArgumentException("输入偏差超过 1/8 档");
        }
        int value(int c){return c==0?r:c==1?g:b;}
        float scale(int c){return (float)Math.pow(2,value(c)/1000.);}
        String encode(){return r+","+g+","+b;}
        static Gain parse(String text){
            String[] v=text.split(",",-1);
            if(v.length!=3)return null;
            try{return new Gain(Integer.parseInt(v[0]),Integer.parseInt(v[1]),Integer.parseInt(v[2]));}
            catch(IllegalArgumentException invalid){return null;}
        }
    }
    static float[] targets(){
        float[] rgb=new float[WIDTH*3];
        for(int i=0;i<GRAY.length;i++)java.util.Arrays.fill(rgb,3*i,3*i+3,GRAY[i]);
        System.arraycopy(COLOR,0,rgb,GRAY.length*3,COLOR.length);
        return rgb;
    }
    private static double mean(float[] rgba,int col,int c){
        double sum=0;
        for(int row=0;row<HEIGHT;row++)sum+=rgba[4*(row*WIDTH+col)+c];
        return sum/HEIGHT;
    }
    private static int fit(float[] pixels,int c){
        double level=mean(pixels,MID,c);
        if(!Double.isFinite(level) || level<=0)throw new IllegalArgumentException("无法读取中灰");
        return Math.toIntExact(Math.round(1000*GrayCard.stops(GRAY[MID]/level)));
    }
    static Gain solve(float[] pixels){return new Gain(fit(pixels,0),fit(pixels,1),fit(pixels,2));}

    // Measure errors on an actual second GPU read, without trusting the requested gain.
    static double verify(float[] before,float[] after,Gain gain){
        float[] ref=targets();
        double old=0,now=0;
        int n=0;
        for(int c=0;c<3;c++){
            if(!(Math.abs(mean(after,MID,c)-GRAY[MID])<.0001))
                throw new IllegalArgumentException("中灰复测未通过");
            for(int row=0;row<HEIGHT;row++)for(int x=0;x<WIDTH;x++){
                int i=(row*WIDTH+x)*4+c;
                double a=before[i],b=after[i],target=ref[3*x+c];
                if(!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a*gain.scale(c)-b)>1e-7+target*1e-5)
                    throw new IllegalArgumentException("输入增益复测未通过");
                if(x==0){
                    if(Math.abs(b)>1e-6)throw new IllegalArgumentException("黑位偏移");
                    continue;
                }
                double err=GrayCard.stops(b/target);
                if(!(a>0 && Math.abs(err)<.055))throw new IllegalArgumentException("灰阶或色块超出容差");
                if(x!=MID){
                    double first=GrayCard.stops(a/target);
                    old+=first*first;now+=err*err;n++;
                }
            }
        }
        double rms=Math.sqrt(now/n);
        if(rms>Math.sqrt(old/n)+.002)throw new IllegalArgumentException("独立色块误差增大");
        return rms;
    }
}
