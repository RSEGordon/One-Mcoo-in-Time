package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.buffers.GpuBuffer;
import dev.mcoo.time.flashback.StarRibbons;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.SkyRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyMeshMixin {
    @Unique private StarRibbons omt$stars;

    @ModifyExpressionValue(method="buildStars",at=@At(value="INVOKE",
            target="Lcom/mojang/blaze3d/vertex/MeshData;vertexBuffer()Ljava/nio/ByteBuffer;"))
    private ByteBuffer omt$capture(ByteBuffer original){
        if(omt$stars!=null)omt$stars.close();
        omt$stars=new StarRibbons(original);
        return original;
    }

    @ModifyArg(method="renderStars",at=@At(value="INVOKE",
            target="Lorg/joml/Matrix4fStack;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"),index=0)
    private Matrix4fc omt$starMatrix(Matrix4fc sky){
        return omt$stars==null?sky:omt$stars.prepare(sky);
    }

    @ModifyExpressionValue(method="renderStars",at=@At(value="FIELD",
            target="Lnet/minecraft/client/renderer/SkyRenderer;starBuffer:Lcom/mojang/blaze3d/buffers/GpuBuffer;"))
    private GpuBuffer omt$buffer(GpuBuffer original){
        return omt$stars==null?original:omt$stars.buffer(original);
    }

    @ModifyExpressionValue(method="renderStars",at=@At(value="FIELD",
            target="Lnet/minecraft/client/renderer/SkyRenderer;starIndexCount:I"),require=2)
    private int omt$count(int original){
        return omt$stars==null?original:omt$stars.count(original);
    }

    @Inject(method="close",at=@At("HEAD"))
    private void omt$release(CallbackInfo ci){
        if(omt$stars!=null)omt$stars.close();
    }
}
