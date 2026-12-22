package dev.mcoo.time.flashback;

import com.google.gson.annotations.JsonAdapter;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.spline.CatmullRom;
import com.moulberry.flashback.spline.Hermite;
import dev.mcoo.time.McooReplayState;
import imgui.moulberry90.ImGui;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** An independent rack focus track. Store metres; interpolate optical power (1/m). */
@JsonAdapter(McooFlashbackKeyframe.HistoryWriter.class)
public final class FocusKeyframe extends Keyframe {
    public static final String ID="one_mcoo_focus";
    public static final KeyframeType<FocusKeyframe> TYPE=new KeyframeType<>(){
        public String name(){return "One Mcoo 对焦";}
        public String id(){return ID;}
        public FocusKeyframe createDirect(){
            var s=McooReplayState.current();return new FocusKeyframe(s==null?10:s.focusDistance(),InterpolationType.getDefault());
        }
        public KeyframeCreatePopup<FocusKeyframe> createPopup(){return null;}
        public boolean supportsHandler(KeyframeHandler h){return h instanceof LensSampler;}
        public Class<? extends KeyframeChange> keyframeChangeType(){return Change.class;}
    };
    private double metres;
    public FocusKeyframe(double metres,InterpolationType mode){
        this.metres=Double.isFinite(metres)?Math.clamp(metres,.01,10000):10;
        interpolationType(mode);
    }
    public double metres(){return metres;}
    public KeyframeType<?> keyframeType(){return TYPE;}
    public FocusKeyframe copy(){return new FocusKeyframe(metres,interpolationType());}
    public KeyframeChange createChange(){return new Change(1/metres);}
    private static float power(Keyframe key){return (float)(1/((FocusKeyframe)key).metres);}
    public KeyframeChange createSmoothInterpolatedChange(Keyframe a,Keyframe b,Keyframe right,float t0,float t1,float t2,float t3,float amount){
        return new Change(CatmullRom.value(power(this),power(a),power(b),power(right),t1-t0,t2-t0,t3-t0,amount));
    }
    public KeyframeChange createHermiteInterpolatedChange(Map<Float,Keyframe> keys,float tick){
        var points=new TreeMap<Float,Double>();keys.forEach((k,v)->points.put(k,(double)power(v)));
        return new Change(Hermite.value(points,tick));
    }
    public void renderEditKeyframe(Consumer<Consumer<Keyframe>> update){
        float[] m={(float)metres};
        if(ImGui.dragFloat("对焦距离",m,Math.max(.01f,m[0]*.008f),.01f,10000,"%.2f m"))
            update.accept(key->((FocusKeyframe)key).metres=Math.clamp(m[0],.01,10000));
    }
    record Change(double power) implements KeyframeChange {
        public void apply(KeyframeHandler handler){if(handler instanceof LensSampler sample)sample.focus=1/Math.clamp(power,.0001,100);}
        public KeyframeChange interpolate(KeyframeChange other,double amount){
            return new Change(power+(((Change)other).power-power)*amount);
        }
    }
}
