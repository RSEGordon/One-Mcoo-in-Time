package dev.mcoo.time.flashback.mixin;

import com.google.gson.annotations.SerializedName;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.interpolation.SidedInterpolationType;
import com.moulberry.flashback.state.*;
import dev.mcoo.time.flashback.PhotoKey;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only installed without Vector3. Preserve its track flag through Flashback's reflective Gson. */
@Mixin(value=KeyframeTrack.class,remap=false)
abstract class StandalonePhotoTrackMixin implements PhotoKey.PortableTrack {
    public void omt$perChannel(boolean enabled){omt$channels=enabled;}
    public boolean omt$perChannel(){return Boolean.TRUE.equals(omt$channels);}
    @Unique @SerializedName("vector3$perChannel") private Boolean omt$channels;
    @Unique @SerializedName("vector3$prefabGroup") private String omt$group;

    @Inject(method="createKeyframeChange",at=@At("HEAD"),cancellable=true)
    private void omt$sample(float tick,RealTimeMapping mapping,CallbackInfoReturnable<KeyframeChange> cir){
        if(!Boolean.TRUE.equals(omt$channels))return;
        var result=PhotoKey.sample((KeyframeTrack)(Object)this,tick,mapping);
        if(result!=null)cir.setReturnValue(result);
    }
    @ModifyVariable(method="createKeyframeChange",at=@At("STORE"),name="leftInterpolation")
    private SidedInterpolationType omt$left(SidedInterpolationType value,@Local(name="lowerKeyframe") Keyframe key){
        return key instanceof PhotoKey p && p.curved()?SidedInterpolationType.LINEAR:value;
    }
    @ModifyVariable(method="createKeyframeChange",at=@At("STORE"),name="rightInterpolation")
    private SidedInterpolationType omt$right(SidedInterpolationType value,@Local(name="lowerKeyframe") Keyframe key){
        return key instanceof PhotoKey p && p.curved()?SidedInterpolationType.LINEAR:value;
    }
    @ModifyVariable(method="createKeyframeChange",at=@At("STORE"),name="amount")
    private float omt$curve(float amount,@Local(name="lowerKeyframe") Keyframe key){
        return key instanceof PhotoKey p?p.amount(amount):amount;
    }
}
