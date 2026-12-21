package dev.mcoo.time.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcoo.time.WallPrint;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemFrameRenderer.class)
abstract class Gallery {
    @Unique private final java.util.Map<ItemFrameRenderState,Identifier> time$prints=new java.util.WeakHashMap<>();
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",at=@At("RETURN"))
    private void time$extract(ItemFrame frame,ItemFrameRenderState state,float t,CallbackInfo ci){
        var id=WallPrint.lookup(frame);
        if(id==null)time$prints.remove(state);else time$prints.put(state,id);
    }
    @Inject(method="submit(Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;mapId:Lnet/minecraft/world/level/saveddata/maps/MapId;",ordinal=0))
    private void time$draw(ItemFrameRenderState state,PoseStack stack,SubmitNodeCollector collector,CameraRenderState camera,CallbackInfo ci){
        var id=time$prints.get(state);if(id==null)return;
        int light=state.lightCoords;
        collector.submitCustomGeometry(stack,RenderTypes.entityCutout(id),(pose,out)->{
            for(int i=0;i<4;i++){
                int u=i==1 || i==2?1:0,v=i<2?1:0;
                out.addVertex(pose,(u-.5f)*.74f,(.5f-v)*.74f,.01f).setColor(-1).setUv(u,v)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,1);
            }
        });
    }
}
