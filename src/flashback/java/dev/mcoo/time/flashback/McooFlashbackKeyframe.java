package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.ReplayExposure;
import dev.mcoo.time.ReplayFilm;
import dev.mcoo.time.ReplayFilter;
import com.moulberry.flashback.spline.CatmullRom;
import com.moulberry.flashback.spline.Hermite;
import java.util.function.ToDoubleFunction;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

@com.google.gson.annotations.JsonAdapter(McooFlashbackKeyframe.HistoryWriter.class)
public final class McooFlashbackKeyframe extends PhotoKey {
    // History serializes by concrete type; tracks use the Keyframe adapter directly.
    public static final class HistoryWriter implements com.google.gson.JsonSerializer<Keyframe> {
        @Override public com.google.gson.JsonElement serialize(Keyframe key,java.lang.reflect.Type type,com.google.gson.JsonSerializationContext context){
            return context.serialize(key,Keyframe.class);
        }
    }
    public static final String ID="one_mcoo_camera";
    McooCameraState value;
    private boolean enabled;
    private ReplayFilm film;
    private ReplayFilter filter;
    public ReplayFilm film(){return film;}
    public ReplayFilter filter(){return filter;}
    public McooFlashbackKeyframe(McooCameraState value){this(value,InterpolationType.getDefault());}
    public McooFlashbackKeyframe(McooCameraState value,InterpolationType interpolation){this(value,interpolation,true);}
    public McooFlashbackKeyframe(McooCameraState value,InterpolationType interpolation,boolean enabled){
        this(value,interpolation,enabled,ReplayFilm.OFF,ReplayFilter.NONE);
    }
    public McooFlashbackKeyframe(McooCameraState value,InterpolationType interpolation,boolean enabled,ReplayFilm film,ReplayFilter filter){
        this.film=film==null?ReplayFilm.OFF:film;
        this.filter=filter==null?ReplayFilter.NONE:filter;
        this.value=value.sanitized();this.enabled=enabled;interpolationType(interpolation);
    }
    public boolean enabled(){return enabled;}
    public McooCameraState value(){return value;}
    @Override public KeyframeType<?> keyframeType(){return McooFlashbackKeyframeType.INSTANCE;}
    @Override public Keyframe copy(){return copyMetadata(new McooFlashbackKeyframe(value,interpolationType(),enabled,film,filter));}
    @Override public KeyframeChange createChange(){return new McooFlashbackChange(value,enabled,film,filter);}
    private static boolean active(Keyframe key){return ((McooFlashbackKeyframe)key).enabled;}
    @Override public KeyframeChange createSmoothInterpolatedChange(Keyframe p1,Keyframe p2,Keyframe p3,float t0,float t1,float t2,float t3,float amount){
        if(amount<=0)return p1.createChange();
        if(amount>=1)return p2.createChange();
        if(!active(p1) || !active(p2))return p1.createChange();
        var a=state(p1);var b=state(p2);var d=state(p3);
        if(!a.lensId().equals(b.lensId()))return p1.createChange();
        var left=enabled && a.lensId().equals(value.lensId())?value:a;
        var right=active(p3) && b.lensId().equals(d.lensId())?d:b;
        return ((McooFlashbackKeyframe)p1).curve(a,b,amount,fn->CatmullRom.value((float)fn.applyAsDouble(left),(float)fn.applyAsDouble(a),
                (float)fn.applyAsDouble(b),(float)fn.applyAsDouble(right),t1-t0,t2-t0,t3-t0,amount));
    }
    @Override public KeyframeChange createHermiteInterpolatedChange(Map<Float,Keyframe> keys,float tick){
        var sorted=new TreeMap<>(keys);var before=sorted.floorEntry(tick);var after=sorted.higherEntry(tick);
        if(before==null)return sorted.firstEntry().getValue().createChange();
        var a=state(before.getValue());
        if(after==null || !active(before.getValue()) || !active(after.getValue()) || !a.lensId().equals(state(after.getValue()).lensId()))return before.getValue().createChange();
        var run=new TreeMap<Float,McooCameraState>();
        for(var e:sorted.headMap(tick,true).descendingMap().entrySet()){
            if(!active(e.getValue()))break;
            var s=state(e.getValue());if(!a.lensId().equals(s.lensId()))break;run.put(e.getKey(),s);
        }
        for(var e:sorted.tailMap(tick,false).entrySet()){
            if(!active(e.getValue()))break;
            var s=state(e.getValue());if(!a.lensId().equals(s.lensId()))break;run.put(e.getKey(),s);
        }
        double t=(tick-before.getKey())/(after.getKey()-before.getKey());
        return ((McooFlashbackKeyframe)before.getValue()).curve(a,state(after.getValue()),t,fn->{var points=new TreeMap<Float,Double>();run.forEach((k,s)->points.put(k,fn.applyAsDouble(s)));return Hermite.value(points,tick);});
    }
    private KeyframeChange curve(McooCameraState a,McooCameraState b,double t,ToDoubleFunction<ToDoubleFunction<McooCameraState>> sample){
        var e=a.exposure();
        double seconds=a.shutterSpeed();
        if(e.angle()==0 && b.exposure().angle()==0)
            seconds=Math.exp(sample.applyAsDouble(s->Math.log(s.exposure().angle()==0?s.shutterSpeed():a.shutterSpeed())));
        var settings=new ReplayExposure(e.mode(),e.autoIso(),Math.exp(sample.applyAsDouble(s->Math.log(s.exposure().iso()))),sample.applyAsDouble(s->s.exposure().nd()),
                e.angle()>0 && b.exposure().angle()>0?Math.exp(sample.applyAsDouble(s->Math.log(s.exposure().angle()>0?s.exposure().angle():e.angle()))):e.angle());
        return new McooFlashbackChange(new McooCameraState(a.lensId(),sample.applyAsDouble(McooCameraState::focalLength),
                Math.exp(sample.applyAsDouble(s->Math.log(s.aperture()))),a.af().mode()==dev.mcoo.time.ReplayFocus.Mode.SINGLE?a.focusDistance():sample.applyAsDouble(McooCameraState::focusDistance),
                seconds,sample.applyAsDouble(McooCameraState::exposureCompensation),settings,a.af().interpolate(b.af(),t),a.whiteBalance(),a.gate(),
                new dev.mcoo.time.ReplayMovements(sample.applyAsDouble(s->s.movements().shiftX()),
                        sample.applyAsDouble(s->s.movements().shiftY()),
                        sample.applyAsDouble(s->s.movements().tiltX()),
                        sample.applyAsDouble(s->s.movements().tiltY()),
                        sample.applyAsDouble(s->s.movements().rotation()))),true,film,filter);
    }
    @Override public void edit(Consumer<Consumer<Keyframe>> update){
        if(LensControls.toggle(enabled)){
            boolean next=!enabled;
            update.accept(key->((McooFlashbackKeyframe)key).enabled=next);
            return;
        }
        if(!enabled)return;
        var edited=LensControls.edit(value,null).value();
        if(edited!=value)update.accept(key->((McooFlashbackKeyframe)key).value=edited);
        imgui.moulberry90.ImGui.separatorText("胶片与滤镜");
        var stock=LensControls.film(film);
        if(!stock.equals(film))update.accept(key->((McooFlashbackKeyframe)key).film=stock);
        var glass=LensControls.filter(filter,stock.enabled());
        if(!glass.equals(filter))update.accept(key->((McooFlashbackKeyframe)key).filter=glass);
    }
    static McooCameraState state(Keyframe key){return ((McooFlashbackKeyframe)key).value;}
}
