package dev.mcoo.time.flashback;

import com.google.gson.annotations.JsonAdapter;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayFilter;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** A filter swap is discrete, even when a user selects a spline in Flashback. */
@JsonAdapter(McooFlashbackKeyframe.HistoryWriter.class)
public final class FilterKeyframe extends Keyframe {
    public static final String ID="one_mcoo_filter";
    public static final KeyframeType<FilterKeyframe> TYPE=new KeyframeType<>(){
        public String name(){return "One Mcoo 滤镜";}
        public String id(){return ID;}
        public FilterKeyframe createDirect(){return new FilterKeyframe(McooReplayState.filter());}
        public KeyframeCreatePopup<FilterKeyframe> createPopup(){return null;}
        public boolean supportsHandler(KeyframeHandler h){return h instanceof LensSampler;}
        public Class<? extends KeyframeChange> keyframeChangeType(){return Change.class;}
    };
    private ReplayFilter filter;
    public FilterKeyframe(ReplayFilter value){filter=value==null?ReplayFilter.NONE:value;interpolationType(InterpolationType.HOLD);}
    public ReplayFilter value(){return filter;}
    public KeyframeType<?> keyframeType(){return TYPE;}
    public FilterKeyframe copy(){var copy=new FilterKeyframe(filter);copy.interpolationType(interpolationType());return copy;}
    public KeyframeChange createChange(){return new Change(filter);}
    public KeyframeChange createSmoothInterpolatedChange(Keyframe a,Keyframe b,Keyframe right,float t0,float t1,float t2,float t3,float amount){
        return (amount>=1?b:a).createChange();
    }
    public KeyframeChange createHermiteInterpolatedChange(Map<Float,Keyframe> keys,float tick){
        var sorted=new TreeMap<>(keys);var left=sorted.floorEntry(tick);
        return (left==null?sorted.firstEntry():left).getValue().createChange();
    }
    public void renderEditKeyframe(Consumer<Consumer<Keyframe>> update){
        var next=LensControls.filter(filter);
        if(!next.equals(filter))update.accept(key->((FilterKeyframe)key).filter=next);
    }
    record Change(ReplayFilter value) implements KeyframeChange {
        public void apply(KeyframeHandler handler){if(handler instanceof LensSampler sample)sample.filter=value;}
        public KeyframeChange interpolate(KeyframeChange other,double amount){return amount>=1?other:this;}
    }
}
