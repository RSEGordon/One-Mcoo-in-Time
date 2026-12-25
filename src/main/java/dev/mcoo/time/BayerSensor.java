package dev.mcoo.time;

import java.util.SplittableRandom;

/** Virtual RGGB photosites. Input is ungraded, white-balance-free linear Rec.709/D65
 * after optical and shutter integration, with ISO already included in exposure. */
final class BayerSensor {
    static final String MODEL="One Mcoo RGGB 14";
    static final int BLACK=512,WHITE=16383;
    private static final double FULL_WELL=65536,READ_VARIANCE=8;
    // Overlapping filter sensitivities, with D65 neutral levels 0.5 : 1 : 0.625.
    private static final double[] RESPONSE={.44,.05,.01, .08,.84,.08, .015,.08,.53};
    private static final double[] INVERSE={2.29798377,-.13459021,-.02304268, -.21576329,1.22047656,-.18015187, -.03246923,-.18041372,1.91463734};
    final double range;
    private final double electrons,readVariance;
    final double analogGain,digitalGain;
    private final double duration;
    private final boolean subtract;
    BayerSensor(int iso){this(iso,0,false);}
    BayerSensor(int iso,double seconds,boolean darkFrame){
        duration=Double.isFinite(seconds)?Math.clamp(seconds,0.,86400.):0;
        subtract=darkFrame && duration>=1;
        double gain=Math.clamp(iso,50,204800)/100.;
        analogGain=Math.min(32,gain);
        digitalGain=gain/analogGain;
        electrons=8192/(analogGain*digitalGain);
        range=Math.min(8,FULL_WELL/electrons);
        // Virtual dual conversion gain switch at ISO 800. Post-ADC gain cannot lower read noise.
        readVariance=(gain>=8?.64:1.6)+(READ_VARIANCE-1.6)/Math.max(1,analogGain);
    }
    private static int pattern(int x,int y){
        int h=x*0x1f123bb5+y*0x54d12371;
        h=(h^(h>>>16))*0x7feb352d;
        return h^(h>>>15);
    }
    static int channel(int x,int y){return (x&1)+(y&1);}
    private static double transform(double[] m,int c,double r,double g,double b){
        int i=c*3;return m[i]*r+m[i+1]*g+m[i+2]*b;
    }
    static double linear(int c,double r,double g,double b){return transform(INVERSE,c,r,g,b);}
    static double response(int c,double r,double g,double b){return transform(RESPONSE,c,r,g,b);}
    private static double site(float[] light,int p,int c){
        return response(c,light[p],light[p+1],light[p+2]);
    }
    // A weak separable optical low-pass filter spreads light before colour selection.
    // Each tap sees the spectral response of the receiving site, never an adjacent CFA colour.
    private static double row(float[] light,int p,int c,int left,int right){
        return .625*site(light,p,c)+.1875*(site(light,p+left,c)+site(light,p+right,c));
    }
    static int[] matrix(){
        // DNG ColorMatrix1 is XYZ -> camera, including the filter response.
        double[] xyz={3.240454,-1.537139,-.498531, -.969266,1.876011,.041556, .055643,-.204026,1.057225};
        int[] values=new int[18];
        for(int i=0;i<9;i++){
            int j=i%3;values[2*i]=(int)Math.round(1e6*response(i/3,xyz[j],xyz[j+3],xyz[j+6]));values[2*i+1]=1000000;
        }
        return values;
    }
    short[] capture(int w,int h,float[] light,long seed){
        if(w<2 || h<2 || 3L*w*h!=light.length)throw new IllegalArgumentException("Invalid Bayer dimensions");
        var mosaic=new short[w*h];
        captureInto(w,h,light,seed,mosaic);
        return mosaic;
    }
    void captureInto(int w,int h,float[] light,long seed,short[] mosaic){
        if(w<2 || h<2 || 3L*w*h!=light.length || w*h!=mosaic.length)throw new IllegalArgumentException("Invalid Bayer buffers");
        var random=new SplittableRandom(seed);
        double scale=(WHITE-BLACK)/(range*electrons);
        // Anchor the array at the final top left, even after odd crops or a tiled capture.
        for(int y=0;y<h;y++){
            int p=3*(h-1-y)*w;
            int above=y==0?0:3*w,below=y==h-1?0:-3*w;
            for(int x=0;x<w;x++,p+=3){
                int c=channel(x,y),left=x==0?0:-3,right=x==w-1?0:3;
                double value=.625*row(light,p,c,left,right)+.1875*(row(light,p+above,c,left,right)+row(light,p+below,c,left,right));
                double mean=Double.isFinite(value)?Math.max(0,value*electrons):0;
                int hash=pattern(x+1,y+1);
                mean*=1+.003*(hash/2147483648.);
                double dark=duration*((hash&8191)==0?18:.018+.012*((hash>>>13)&255)/255.);
                double charge=mean+dark+Math.sqrt(mean+dark+readVariance)*random.nextGaussian();
                // Independent matched dark exposure removes fixed offsets but adds variance.
                if(subtract)charge=Math.min(FULL_WELL,charge)-dark-Math.sqrt(dark+readVariance)*random.nextGaussian();
                mosaic[y*w+x]=(short)Math.clamp(Math.round(BLACK+scale*charge),0,WHITE);
            }
        }
    }
}
