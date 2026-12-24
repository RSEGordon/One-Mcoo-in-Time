package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4fc;

/** The base pipeline does not link Iris classes.  Iris supplies the optional
 * material target when the active shader pack exposes one. */
public record FrameInput(int depth,Matrix4fc projection,boolean vanilla,int material) {
    public FrameInput(int depth,Matrix4fc projection,boolean vanilla) {
        this(depth,projection,vanilla,0);
    }
    public static FrameInput vanillaFrame(){
        var renderer=Minecraft.getInstance().gameRenderer;
        var texture=renderer.mainRenderTarget().getDepthTexture();
        return new FrameInput(texture instanceof GlTexture gl?gl.glId():0,
                renderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix,true,0);
    }
}
