package dev.mcoo.time.flashback;

import com.google.gson.annotations.JsonAdapter;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayFilm;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Stock changes take effect on the cut and never insert keys in lens or filter curves. */
@JsonAdapter(McooFlashbackKeyframe.HistoryWriter.class)
public final class FilmKeyframe extends PhotoKey {
    public static final String ID="one_mcoo_film";
    public static final KeyframeType<FilmKeyframe> TYPE=new KeyframeType<>(){
        public String name(){return "One Mcoo 胶片";}
        public String id(){return ID;}
        public FilmKeyframe createDirect(){return new FilmKeyframe(McooReplayState.film());}
        public KeyframeCreatePopup<FilmKeyframe> createPopup(){return null;}
        public boolean supportsHandler(KeyframeHandler h){return h instanceof LensSampler;}
        public Class<? extends KeyframeChange> keyframeChangeType(){return Change.class;}
    };
    private ReplayFilm film;
    public FilmKeyframe(ReplayFilm value){film=value==null?ReplayFilm.OFF:value;interpolationType(InterpolationType.HOLD);}
    public ReplayFilm value(){return film;}
    public KeyframeType<?> keyframeType(){return TYPE;}
    public FilmKeyframe copy(){var copy=new FilmKeyframe(film);copy.interpolationType(interpolationType());return copyMetadata(copy);}
    public KeyframeChange createChange(){return new Change(film);}
    public KeyframeChange createSmoothInterpolatedChange(Keyframe a,Keyframe b,Keyframe right,float t0,float t1,float t2,float t3,float amount){
        return (amount>=1?b:a).createChange();
    }
    public KeyframeChange createHermiteInterpolatedChange(Map<Float,Keyframe> keys,float tick){
        var sorted=new TreeMap<>(keys);var left=sorted.floorEntry(tick);
        return (left==null?sorted.firstEntry():left).getValue().createChange();
    }
    public void edit(Consumer<Consumer<Keyframe>> update){
        var next=LensControls.film(film);
        if(!next.equals(film))update.accept(key->((FilmKeyframe)key).film=next);
    }
    record Change(ReplayFilm value) implements KeyframeChange {
        public void apply(KeyframeHandler handler){if(handler instanceof LensSampler sample)sample.film=value;}
        public KeyframeChange interpolate(KeyframeChange other,double amount){return amount>=1?other:this;}
    }
}
