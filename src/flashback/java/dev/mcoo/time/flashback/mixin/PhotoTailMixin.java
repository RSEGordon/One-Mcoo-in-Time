package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.*;
import dev.mcoo.time.flashback.PhotoKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=KeyframeTrack.class,remap=false)
abstract class PhotoTailMixin {
    @Inject(method="<init>",at=@At("RETURN"))
    private void omt$defaultChannels(CallbackInfo ci){
        PhotoKey.defaultChannels((KeyframeTrack)(Object)this);
    }
    @WrapMethod(method="createKeyframeChange")
    private KeyframeChange omt$holdComposed(float tick,RealTimeMapping mapping,Operation<KeyframeChange> original){
        return original.call(PhotoKey.sampleTime((KeyframeTrack)(Object)this,tick),mapping);
    }
}
