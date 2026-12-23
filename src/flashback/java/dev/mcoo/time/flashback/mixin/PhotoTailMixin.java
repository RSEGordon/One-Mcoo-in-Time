package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.*;
import dev.mcoo.time.flashback.PhotoKey;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value=KeyframeTrack.class,remap=false)
abstract class PhotoTailMixin {
    @WrapMethod(method="createKeyframeChange")
    private KeyframeChange omt$holdComposed(float tick,RealTimeMapping mapping,Operation<KeyframeChange> original){
        return original.call(PhotoKey.sampleTime((KeyframeTrack)(Object)this,tick),mapping);
    }
}
