package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.mcoo.time.McooReplayState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Normal picking and Vector3's out-of-frame drag fallback both unproject this NDC point. */
@Pseudo
@Mixin(targets={"com.moulberry.flashback.editor.ui.ReplayUI",
        "ml.mypals.vectorthree.fb.shape.ShapeGizmoEditor",
        "ml.mypals.vectorthree.fb.camera.EditorCameraController"},remap=false)
abstract class ReplayRayMixin {
    @ModifyExpressionValue(method={"getForwardsVectorRaw","unboundedMouseLookVector"},
            at=@At(value="NEW",target="org/joml/Vector4f"),require=0)
    private static Vector4f omt$projectRay(Vector4f ndc){
        return McooReplayState.pickRay(ndc,ReplayUI.lastProjectionMatrix.m21());
    }
}
