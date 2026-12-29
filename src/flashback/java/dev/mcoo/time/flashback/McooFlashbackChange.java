package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import dev.mcoo.time.*;

final class McooFlashbackChange implements KeyframeChange {
    final McooCameraState value;
    final boolean enabled;
    final ReplayFilm film;
    final ReplayFilter filter;
    McooFlashbackChange(McooCameraState value,boolean enabled,ReplayFilm film,ReplayFilter filter){
        this.value=value.sanitized();this.enabled=enabled;this.film=film;this.filter=filter;
    }
    @Override public void apply(KeyframeHandler handler){
        if(handler instanceof LensSampler sample){
            sample.value=value;sample.enabled=enabled;
            sample.lensFilm=film;sample.lensFilter=filter;
        }
    }
    @Override public KeyframeChange interpolate(KeyframeChange other,double amount){
        if(!(other instanceof McooFlashbackChange next))return this;
        if(!enabled || !next.enabled)return amount>=1?next:this;
        return amount>=1?next:new McooFlashbackChange(value.lerp(next.value,amount),true,film,filter);
    }
}
