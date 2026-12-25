package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Vector3 1.4.1 r2 and 1.5.0 r1 can retain a nonzero model count after
 * consuming the submit queue. A later depth capture then has no entity pass.
 * AlbedoCapture already handles a null PreparedFrame for block-only captures. */
@Pseudo
@Mixin(targets="ml.mypals.vectorthree.mc.light.AlbedoCapture", remap=false)
abstract class Vector3AlbedoMixin {
    @Unique private static boolean omt$reportedEmptyQueue;
    @Unique private static boolean omt$reportedBusyFrame;

    @WrapOperation(method="render(Lcom/mojang/blaze3d/pipeline/RenderTarget;)V", require=0,
            at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private static FeatureRenderDispatcher.PreparedFrame omt$prepareEntities(
            FeatureRenderDispatcher dispatcher, SubmitNodeStorage frame,
            Operation<FeatureRenderDispatcher.PreparedFrame> original) {
        // During Clair's early HDR capture, the level renderer can still own
        // the dispatcher's one reusable PreparedFrame. Never close or reuse it.
        if (frame != null) {
            var prepared = ((Vector3DispatcherAccessor) dispatcher).omt$preparedFrame();
            if (((Vector3FrameAccessor) prepared).omt$frameContext() == null)
                return original.call(dispatcher, frame);
            if (!omt$reportedBusyFrame) {
                omt$reportedBusyFrame = true;
                org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info(
                        "Skipped Vector3 entity albedo pass with an active level frame");
            }
            return null;
        }
        if (!omt$reportedEmptyQueue) {
            omt$reportedEmptyQueue = true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info(
                    "Skipped Vector3 entity albedo pass without a submit queue");
        }
        return null;
    }
}
