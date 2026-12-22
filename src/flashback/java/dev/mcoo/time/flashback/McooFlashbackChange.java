package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import dev.mcoo.time.McooCameraState;

final class McooFlashbackChange implements KeyframeChange {
    final McooCameraState value;
    McooFlashbackChange(McooCameraState value){this.value=value.sanitized();}
    @Override public void apply(KeyframeHandler handler){if(handler instanceof LensSampler sample)sample.value=value;}
    @Override public KeyframeChange interpolate(KeyframeChange other,double amount){
        return other instanceof McooFlashbackChange next?new McooFlashbackChange(value.lerp(next.value,amount)):this;
    }
}
