package dev.mcoo.time;

/** White balance authored in the replay camera track. */
public record ReplayWhiteBalance(Mode mode,int kelvin,int tint) {
    public enum Mode {
        CAMERA_DEFAULT(0), AWB(6), WARM_AWB(13), DAYLIGHT(0), CLOUDY(1), SHADE(2), DAWN(5),
        TUNGSTEN(3), INCANDESCENT(9), FLUORESCENT(4), WARM_WHITE(10), COOL_WHITE(11), DAY_WHITE(12), FLASH(8), CUSTOM(7);
        public final String label;
        final int preset,bias;
        Mode(int i){
            preset=CameraSession.TEMPS[i];bias=CameraSession.WB_BIAS[i];
            String name=switch(name()){case "CAMERA_DEFAULT"->"相机默认";case "AWB"->"AWB · 标准";case "WARM_AWB"->"AWB · 保留暖色";default->CameraSession.WB_NAMES[i];};
            label=name+(preset>0?"  "+preset+" K":"");
        }
    }
    public static final ReplayWhiteBalance DEFAULT=new ReplayWhiteBalance(Mode.CAMERA_DEFAULT,5600,0);
    public ReplayWhiteBalance {
        if(mode==null)mode=Mode.CAMERA_DEFAULT;
        kelvin=Math.clamp(kelvin,2000,12000);tint=Math.clamp(tint,-15,15);
    }
    public ReplayWhiteBalance preset(Mode next){return new ReplayWhiteBalance(next,kelvin,tint);}
    public boolean automatic(){return mode.preset==0;}
    public record Resolved(int kelvin,int tint){}
    public Resolved resolve(double autoKelvin){
        double k=Double.isFinite(autoKelvin)?Math.clamp(autoKelvin,3200,7500):5600;
        if(mode==Mode.WARM_AWB && k<5600)k=5600+(k-5600)*.45;
        return new Resolved(automatic()?(int)Math.round(k):mode.preset>0?mode.preset:kelvin,Math.clamp(tint+mode.bias,-15,15));
    }
    public ReplayWhiteBalance interpolate(ReplayWhiteBalance b,double t){
        if(t>=1)return b;
        if(mode!=b.mode || t<=0)return this;
        return new ReplayWhiteBalance(mode,(int)Math.round(kelvin+(b.kelvin-kelvin)*t),(int)Math.round(tint+(b.tint-tint)*t));
    }
}
