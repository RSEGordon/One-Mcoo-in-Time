package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import dev.mcoo.time.McooCameraState;

final class McooFlashbackChange implements KeyframeChange {
    final McooCameraState value;
    final boolean enabled;
    McooFlashbackChange(McooCameraState value){this(value,true);}
    McooFlashbackChange(McooCameraState value,boolean enabled){this.value=value.sanitized();this.enabled=enabled;}
    @Override public void apply(KeyframeHandler handler){if(handler instanceof LensSampler sample){sample.value=value;sample.enabled=enabled;}}
    @Override public KeyframeChange interpolate(KeyframeChange other,double amount){
        if(!(other instanceof McooFlashbackChange next))return this;
        if(!enabled || !next.enabled)return amount>=1?next:this;
        return new McooFlashbackChange(value.lerp(next.value,amount));
    }
}
