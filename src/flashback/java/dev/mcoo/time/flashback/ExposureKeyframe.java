package dev.mcoo.time.flashback;

import com.google.gson.annotations.JsonAdapter;
import com.moulberry.flashback.keyframe.*;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.spline.CatmullRom;
import com.moulberry.flashback.spline.Hermite;
import dev.mcoo.time.*;
import imgui.moulberry90.ImGui;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Independent overrides. Separate change types let Flashback hold each track's last key. */
@JsonAdapter(McooFlashbackKeyframe.HistoryWriter.class)
public final class ExposureKeyframe extends PhotoKey {
    public enum Field {
        IRIS("iris","光圈",.95,36),TIME("shutter","快门",1./16000,60),EV("ev","曝光补偿",-12,12),
        ISO("iso","ISO",50,204800), ND("nd","ND",0,12);
        final String id,title;
        final double min,max;
        Field(String id,String title,double min,double max){this.id="one_mcoo_"+id;this.title=title;this.min=min;this.max=max;}
        Type type;
        ExposureKeyframe key(McooCameraState s){
            boolean angle=this==TIME && s.exposure().angle()>0;
            double n=switch(this){case IRIS->s.aperture();case TIME->angle?s.exposure().angle():s.shutterSpeed();
                case EV->s.exposureCompensation();case ISO->s.exposure().iso();case ND->s.exposure().nd();};
            return new ExposureKeyframe(this,n,angle,InterpolationType.getDefault());
        }
        public static Field byId(String id){for(var f:values())if(f.id.equals(id))return f;return null;}
    }
    private abstract static class Type implements KeyframeType<ExposureKeyframe> {
        private final Field field;
        private final Class<? extends Change> change;
        Type(Field f,Class<? extends Change> c){field=f;change=c;f.type=this;}
        public String name(){return "One Mcoo "+field.title;}
        public String id(){return field.id;}
        public ExposureKeyframe createDirect(){
            var s=McooReplayState.current();return field.key(s==null?McooCameraState.defaults():s);
        }
        public KeyframeCreatePopup<ExposureKeyframe> createPopup(){return null;}
        public Class<? extends KeyframeChange> keyframeChangeType(){return change;}
    }
    static void register(){
        KeyframeRegistry.register(new Type(Field.IRIS,Iris.class){});
        KeyframeRegistry.register(new Type(Field.TIME,Shutter.class){});
        KeyframeRegistry.register(new Type(Field.EV,Ev.class){});
        KeyframeRegistry.register(new Type(Field.ISO,Iso.class){});
        KeyframeRegistry.register(new Type(Field.ND,Nd.class){});
    }
    private final Field field;
    private final boolean angle;
    private double number;
    public ExposureKeyframe(Field field,double n,boolean angle,InterpolationType type){
        this.field=field;this.angle=field==Field.TIME && angle;
        number=limit(n);interpolationType(type);
    }
    private double limit(double n){return Math.clamp(Double.isFinite(n)?n:0,angle?1:field.min,angle?360:field.max);}
    public boolean angle(){return angle;}
    public double number(){return number;}
    public KeyframeType<?> keyframeType(){return field.type;}
    public Keyframe copy(){return copyMetadata(new ExposureKeyframe(field,number,angle,interpolationType()));}
    private double stops(){return field==Field.EV || field==Field.ND?number:Math.log(number)/Math.log(2);}
    private Change change(double stops){
        return switch(field){case IRIS->new Iris(stops);case TIME->new Shutter(stops,angle);case EV->new Ev(stops);
            case ISO->new Iso(stops);case ND->new Nd(stops);};
    }
    public KeyframeChange createChange(){return change(stops());}
    public KeyframeChange createSmoothInterpolatedChange(Keyframe p1,Keyframe p2,Keyframe p3,float t0,float t1,float t2,float t3,float amount){
        var a=(ExposureKeyframe)p1;var b=(ExposureKeyframe)p2;var right=(ExposureKeyframe)p3;
        if(a.angle!=b.angle)return a.createChange();
        return a.change(CatmullRom.value((float)(angle==a.angle?stops():a.stops()),(float)a.stops(),(float)b.stops(),
                (float)(right.angle==b.angle?right.stops():b.stops()),t1-t0,t2-t0,t3-t0,amount));
    }
    public KeyframeChange createHermiteInterpolatedChange(Map<Float,Keyframe> keys,float tick){
        var sorted=new TreeMap<>(keys);var lo=sorted.floorEntry(tick);
        var base=(ExposureKeyframe)(lo==null?sorted.firstEntry():lo).getValue();
        var points=new TreeMap<Float,Double>();
        for(var entry:sorted.entrySet()){
            var key=(ExposureKeyframe)entry.getValue();
            if(key.angle!=base.angle){if(entry.getKey()>tick)break;points.clear();}
            else points.put(entry.getKey(),key.stops());
        }
        return points.size()<2 || tick>=points.lastKey()?base.createChange():base.change(Hermite.value(points,tick));
    }
    public void edit(Consumer<Consumer<Keyframe>> update){
        boolean speed=field==Field.TIME && !angle;
        float[] n={(float)(speed?1/number:number)};
        String format=switch(field){case IRIS->"F%.2f";case TIME->angle?"%.1f°":"1/%.1f s";case EV->"%+.2f EV";
            case ISO->"%.0f";case ND->"%.2f stops";};
        boolean edited=switch(field){
            case IRIS -> LensControls.dial(field.title,n,ReplayDials.iris(field.min,field.max),format);
            case ISO -> LensControls.dial(field.title,n,ReplayDials.ISO,format);
            case TIME -> angle?ImGui.dragFloat(field.title,n,1,1,360,format):LensControls.dial(field.title,n,ReplayDials.SPEED,format);
            default -> ImGui.dragFloat(field.title,n,.02f,(float)field.min,(float)field.max,format);
        };
        if(edited)
            update.accept(key->((ExposureKeyframe)key).number=limit(speed?1./Math.max(1,n[0]):n[0]));
    }
    abstract static class Change implements KeyframeChange {
        final Field field;final double stops;final boolean angle;
        Change(Field field,double stops,boolean angle){this.field=field;this.stops=stops;this.angle=angle;}
        public void apply(KeyframeHandler handler){if(handler instanceof LensSampler s)s.overrides.put(field,this);}
        public KeyframeChange interpolate(KeyframeChange other,double t){
            var b=(Change)other;if(angle!=b.angle)return t<1?this:b;
            return of(stops+(b.stops-stops)*t);
        }
        abstract Change of(double n);
        McooCameraState applyTo(McooCameraState s){
            var e=s.exposure();double time=s.shutterSpeed(),iris=s.aperture(),ev=s.exposureCompensation();
            switch(field){
                case IRIS -> iris=Math.pow(2,stops);
                case EV -> ev=stops;
                case ISO -> e=new ReplayExposure(e.mode(),e.autoIso(),Math.pow(2,stops),e.nd(),e.angle());
                case ND -> e=new ReplayExposure(e.mode(),e.autoIso(),e.iso(),stops,e.angle());
                case TIME -> {
                    if(!angle)time=Math.pow(2,stops);
                    e=new ReplayExposure(e.mode(),e.autoIso(),e.iso(),e.nd(),angle?Math.max(1,Math.pow(2,stops)):0);
                }
            }
            return s.withExposure(iris,time,ev,e);
        }
    }
    static final class Iris extends Change {Iris(double n){super(Field.IRIS,n,false);}Change of(double n){return new Iris(n);}}
    static final class Ev extends Change {Ev(double n){super(Field.EV,n,false);}Change of(double n){return new Ev(n);}}
    static final class Iso extends Change {Iso(double n){super(Field.ISO,n,false);}Change of(double n){return new Iso(n);}}
    static final class Nd extends Change {Nd(double n){super(Field.ND,n,false);}Change of(double n){return new Nd(n);}}
    static final class Shutter extends Change {Shutter(double n,boolean angle){super(Field.TIME,n,angle);}Change of(double n){return new Shutter(n,angle);}}
}
