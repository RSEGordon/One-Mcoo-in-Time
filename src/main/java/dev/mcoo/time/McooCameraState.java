package dev.mcoo.time;

import java.util.Locale;
import java.util.List;
import java.util.Arrays;

/** Camera parameters used by the optional Flashback adapter. Lens identity is held between keys. */
public record McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,
                              double shutterSpeed,double exposureCompensation,ReplayExposure exposure,ReplayFocus af,ReplayWhiteBalance whiteBalance,Gate gate,ReplayMovements movements) {
    /** Active sensor area in millimetres. Flashback still selects the delivery aspect ratio. */
    public enum Gate {
        AUTO("跟随镜头",0,0), FULL("全画幅 · 36 × 24",36,24),
        S35("Super 35 · 24.9 × 18.675",24.9,18.675),
        APS_C("APS-C · 23.5 × 15.6",23.5,15.6), MFT("M4/3 · 17.3 × 13",17.3,13);
        public final String label;
        final double width,height;
        Gate(String label,double width,double height){this.label=label;this.width=width;this.height=height;}
    }
    public McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,double shutterSpeed,
                            double ev,ReplayExposure exposure,ReplayFocus af,ReplayWhiteBalance wb){
        this(lensId,focalLength,aperture,focusDistance,shutterSpeed,ev,exposure,af,wb,Gate.AUTO);
    }
    public McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,double shutterSpeed,
                            double ev,ReplayExposure exposure,ReplayFocus af,ReplayWhiteBalance wb,Gate gate){
        this(lensId,focalLength,aperture,focusDistance,shutterSpeed,ev,exposure,af,wb,gate,ReplayMovements.ZERO);
    }
    public McooCameraState withMovements(ReplayMovements next){
        return new McooCameraState(lensId,focalLength,aperture,focusDistance,shutterSpeed,exposureCompensation,exposure,af,whiteBalance,gate,next);
    }
    public boolean canShift(){return "SHIFT".equals(lensId);}
    public boolean canTilt(){return canShift() || "TILT50".equals(lensId);}
    public McooCameraState withGate(Gate next){
        return new McooCameraState(lensId,focalLength,aperture,focusDistance,shutterSpeed,exposureCompensation,exposure,af,whiteBalance,next,movements);
    }
    // Older JSON has no exposure field: preserve the original independent EV and depth of field.
    public McooCameraState {
        if(gate==null)gate=Gate.AUTO;
        movements=movements==null?ReplayMovements.ZERO:movements.forLens(lensId);
        if(exposure==null)exposure=ReplayExposure.LEGACY;
        if(af==null)af=ReplayFocus.MANUAL;
        if(whiteBalance==null)whiteBalance=ReplayWhiteBalance.DEFAULT;
    }
    public McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,double shutterSpeed,double ev,ReplayExposure exposure){
        this(lensId,focalLength,aperture,focusDistance,shutterSpeed,ev,exposure,ReplayFocus.MANUAL,ReplayWhiteBalance.DEFAULT);
    }
    public McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,double shutterSpeed,double ev,ReplayExposure exposure,ReplayFocus af){
        this(lensId,focalLength,aperture,focusDistance,shutterSpeed,ev,exposure,af,ReplayWhiteBalance.DEFAULT);
    }
    public McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,double shutterSpeed,double ev){
        this(lensId,focalLength,aperture,focusDistance,shutterSpeed,ev,ReplayExposure.LEGACY);
    }
    public static McooCameraState defaults(){return new McooCameraState("STANDARD",50,4,10,1./60,0,ReplayExposure.DEFAULT);}
    public static final List<String> LENSES=Arrays.stream(LensSpec.values()).map(Enum::name).toList();
    public static final List<String> FILM_LENSES=Arrays.stream(LensSpec.values()).filter(l->l.film135() || l.mediumFormat()).map(Enum::name).toList();
    public static String label(String id){
        var lens=LensSpec.valueOf(id);
        return lens.name+" · "+specs(lens);
    }
    static String specs(LensSpec lens){return lens.label()+(lens.super35()?" · S35":lens.squeeze>1?" · "+lens.squeeze+"×":lens.mediumFormat()?" · 120":"");}
    public String lensSpecs(){return specs(lens());}
    LensSpec lens(){return LensSpec.valueOf(lensId);}
    public McooCameraState withLens(String id){
        if(lensId.equals(id))return this;
        return new McooCameraState(id,focalLength,aperture,focusDistance,shutterSpeed,exposureCompensation,exposure,af,whiteBalance,gate).sanitized();
    }
    public int blades(){return lens()==LensSpec.FREE?6:lens().blades;}
    public float squeeze(){return lens().squeeze;}
    public String lensName(){return lens().name;}
    public String transmissionAt(double f){return lens().transmission==1?"":lens().iris((float)f);}
    public int minMm(){return lens().min;}
    public int maxMm(){return lens().max;}
    public float minAperture(){return lens().maximum((float)focalLength);}
    public float maxAperture(){return switch(lens()){
        case MIRROR,PIPE -> minAperture();default -> lens().closesAt16()?16:22;
    };}
    public float minimumFocus(){return Optics.designFor(lens()).minimum();}
    public McooCameraState focused(double metres){
        return new McooCameraState(lensId,focalLength,aperture,bounded(metres,minimumFocus(),10000,focusDistance),shutterSpeed,exposureCompensation,exposure,af,whiteBalance,gate,movements);
    }
    public McooCameraState withAf(ReplayFocus settings){
        return new McooCameraState(lensId,focalLength,aperture,focusDistance,shutterSpeed,exposureCompensation,exposure,settings,whiteBalance,gate,movements);
    }
    public McooCameraState withWhiteBalance(ReplayWhiteBalance settings){return new McooCameraState(lensId,focalLength,aperture,focusDistance,shutterSpeed,exposureCompensation,exposure,af,settings,gate,movements);}
    public McooCameraState withExposure(double iris,double time,double ev,ReplayExposure settings){
        return new McooCameraState(lensId,focalLength,iris,focusDistance,time,ev,settings,af,whiteBalance,gate,movements).sanitized();
    }
    public static String description(String id){return LensSpec.valueOf(id).description;}
    public String description(){return description(lensId);}
    public float sensorWidth(double aspect){
        var active=gate==Gate.AUTO?(lens().super35()?Gate.S35:Gate.FULL):gate;
        return LensGeometry.renderWidth(active.width,active.height,lens().squeeze,aspect,1);
    }
    public float verticalFov(double aspect){
        double span=LensGeometry.span(sensorWidth(aspect),lens(),(float)focalLength,1);
        return (float)Math.toDegrees(2*Math.atan(span/(2*aspect)));
    }
    private static double bounded(double n,double lo,double hi,double fallback){return Math.clamp(Double.isFinite(n)?n:fallback,lo,hi);}
    public McooCameraState sanitized(){
        if(lensId==null || !LENSES.contains(lensId))return defaults();
        var l=lens();double mm=bounded(focalLength,l.min,l.max,50);
        return new McooCameraState(lensId,mm,bounded(aperture,l.maximum((float)mm),maxAperture(),4),
                bounded(focusDistance,minimumFocus(),10000,10),bounded(shutterSpeed,1./16000,60,1./125),bounded(exposureCompensation,-12,12,0),exposure,af,whiteBalance,gate,movements);
    }
    public McooCameraState lerp(McooCameraState to,double amount){
        var a=this;var b=to;double t=bounded(amount,0,1,0);
        if(t<=0)return a;
        if(t>=1)return b;
        if(!a.lensId.equals(b.lensId))return a;
        var e=a.exposure;var next=b.exposure;
        boolean angle=e.angle()>0 && next.angle()>0;
        var settings=new ReplayExposure(e.mode(),e.autoIso(),geometric(e.iso(),next.iso(),t),mix(e.nd(),next.nd(),t),
                angle?geometric(e.angle(),next.angle(),t):e.angle());
        return new McooCameraState(a.lensId,mix(a.focalLength,b.focalLength,t),
                geometric(a.aperture,b.aperture,t),a.af.mode()==ReplayFocus.Mode.SINGLE?a.focusDistance:mix(a.focusDistance,b.focusDistance,t),
                e.angle()==0 && next.angle()==0?geometric(a.shutterSpeed,b.shutterSpeed,t):a.shutterSpeed,mix(a.exposureCompensation,b.exposureCompensation,t),settings,af.interpolate(b.af,t),a.whiteBalance,a.gate,a.movements.lerp(b.movements,t)).sanitized();
    }
    private static double geometric(double a,double b,double t){return a*Math.pow(b/a,t);}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    public String shutterLabel(){return shutterSpeed>=1?String.format(Locale.ROOT,"%.2fs",shutterSpeed):"1/"+Math.round(1/shutterSpeed);}
}
