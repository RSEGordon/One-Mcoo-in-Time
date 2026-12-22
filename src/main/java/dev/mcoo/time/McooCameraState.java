package dev.mcoo.time;

import java.util.Locale;
import java.util.List;
import java.util.Arrays;

/** Camera parameters used by the optional Flashback adapter. Lens identity is held between keys. */
public record McooCameraState(String lensId,double focalLength,double aperture,double focusDistance,
                              double shutterSpeed,double exposureCompensation) {
    public static McooCameraState defaults(){return new McooCameraState("STANDARD",50,4,10,1./125,0);}
    public static final List<String> LENSES=Arrays.stream(LensSpec.values()).map(Enum::name).toList();
    public static String label(String id){
        var lens=LensSpec.valueOf(id);
        return lens.name+" · "+lens.label()+(lens.super35()?" · S35":lens.squeeze>1?" · "+lens.squeeze+"×":"");
    }
    LensSpec lens(){return LensSpec.valueOf(lensId);}
    public int minMm(){return lens().min;}
    public int maxMm(){return lens().max;}
    public float minAperture(){return lens().maximum((float)focalLength);}
    public float maxAperture(){return switch(lens()){
        case MIRROR,PIPE -> minAperture();default -> lens().closesAt16()?16:22;
    };}
    public float minimumFocus(){return Optics.designFor(lens()).minimum();}
    public McooCameraState focused(double metres){
        return new McooCameraState(lensId,focalLength,aperture,bounded(metres,minimumFocus(),10000,focusDistance),shutterSpeed,exposureCompensation);
    }
    public String description(){return lens().description;}
    public float sensorWidth(double aspect){
        var l=lens();double w=l.super35()?24.9:36;
        return LensGeometry.renderWidth(w,l.super35()?18.675:24,l.squeeze,aspect,1);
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
                bounded(focusDistance,minimumFocus(),10000,10),bounded(shutterSpeed,1./16000,60,1./125),bounded(exposureCompensation,-12,12,0));
    }
    public McooCameraState lerp(McooCameraState to,double amount){
        var a=this;var b=to;double t=bounded(amount,0,1,0);
        if(t>=1)return b;
        if(!a.lensId.equals(b.lensId))return a;
        return new McooCameraState(a.lensId,mix(a.focalLength,b.focalLength,t),
                mix(a.aperture,b.aperture,t),mix(a.focusDistance,b.focusDistance,t),
                mix(a.shutterSpeed,b.shutterSpeed,t),mix(a.exposureCompensation,b.exposureCompensation,t)).sanitized();
    }
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    public String shutterLabel(){return shutterSpeed>=1?String.format(Locale.ROOT,"%.2fs",shutterSpeed):"1/"+Math.round(1/shutterSpeed);}
}
