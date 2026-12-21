package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Minecraft;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fly expresses the eye offset in view space, between a pair of inverse rotations. */
@Pseudo
@Mixin(targets="dev.flymetothemcoo.adapter262.client.camera.VehicleCameraTransform",remap=false)
abstract class FlySeat {
    private static final String APPLY="apply(Lcom/mojang/blaze3d/vertex/PoseStack;FLnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;FFFFZFF)V";
    private static final String ROTATE="Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V";

    @Inject(method=APPLY,at=@At("HEAD"),cancellable=true,require=0)
    private static void time$external(CallbackInfo ci){
        var view=Viewfinder.active();
        if(view!=null && view.externalMount())ci.cancel(); // already positioned in world space
    }

    @ModifyArg(method=APPLY,at=@At(value="INVOKE",target=ROTATE,ordinal=0),require=0)
    private static Quaternionfc time$view(Quaternionfc original){
        return Viewfinder.active()==null?original:new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation()).conjugate();
    }

    @ModifyArg(method=APPLY,at=@At(value="INVOKE",target=ROTATE,ordinal=1),require=0)
    private static Quaternionfc time$inverse(Quaternionfc original){
        return Viewfinder.active()==null?original:Minecraft.getInstance().gameRenderer.mainCamera().rotation();
    }
}
