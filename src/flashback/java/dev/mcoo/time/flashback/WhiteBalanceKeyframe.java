package dev.mcoo.time.flashback;

import com.google.gson.annotations.JsonAdapter;
import com.moulberry.flashback.keyframe.*;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayWhiteBalance;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

@JsonAdapter(McooFlashbackKeyframe.HistoryWriter.class)
public final class WhiteBalanceKeyframe extends PhotoKey {
    public static final String ID="one_mcoo_wb";
    public static final KeyframeType<WhiteBalanceKeyframe> TYPE=new KeyframeType<>(){
        public String name(){return "One Mcoo 白平衡";}
        public String id(){return ID;}
        public WhiteBalanceKeyframe createDirect(){
            var s=McooReplayState.current();return new WhiteBalanceKeyframe(s==null?ReplayWhiteBalance.DEFAULT:s.whiteBalance());
        }
        public KeyframeCreatePopup<WhiteBalanceKeyframe> createPopup(){return null;}
        public boolean supportsHandler(KeyframeHandler h){return h instanceof LensSampler;}
        public Class<? extends KeyframeChange> keyframeChangeType(){return Change.class;}
    };
    private ReplayWhiteBalance value;
    public WhiteBalanceKeyframe(ReplayWhiteBalance wb){value=wb==null?ReplayWhiteBalance.DEFAULT:wb;interpolationType(InterpolationType.LINEAR);}
    public ReplayWhiteBalance value(){return value;}
    public KeyframeType<?> keyframeType(){return TYPE;}
    public WhiteBalanceKeyframe copy(){var copy=new WhiteBalanceKeyframe(value);copy.interpolationType(interpolationType());return copyMetadata(copy);}
    public KeyframeChange createChange(){return new Change(value);}
    public KeyframeChange createSmoothInterpolatedChange(Keyframe a,Keyframe b,Keyframe right,float t0,float t1,float t2,float t3,float amount){
        return a.createChange().interpolate(b.createChange(),amount*amount*(3-2*amount));
    }
    public KeyframeChange createHermiteInterpolatedChange(Map<Float,Keyframe> keys,float tick){
        var sorted=new TreeMap<>(keys);var a=sorted.floorEntry(tick);var b=sorted.higherEntry(tick);
        if(a==null)return sorted.firstEntry().getValue().createChange();
        if(b==null)return a.getValue().createChange();
        double t=(tick-a.getKey())/(b.getKey()-a.getKey());
        return a.getValue().createChange().interpolate(b.getValue().createChange(),t*t*(3-2*t));
    }
    public void edit(Consumer<Consumer<Keyframe>> update){
        var next=LensControls.whiteBalance(value,false);
        if(!next.equals(value))update.accept(k->((WhiteBalanceKeyframe)k).value=next);
    }
    record Change(ReplayWhiteBalance wb) implements KeyframeChange {
        public void apply(KeyframeHandler h){if(h instanceof LensSampler s)s.wb=wb;}
        public KeyframeChange interpolate(KeyframeChange other,double t){return new Change(wb.interpolate(((Change)other).wb,t));}
    }
}
