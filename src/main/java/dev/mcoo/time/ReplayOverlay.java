package dev.mcoo.time;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
import net.minecraft.client.Minecraft;
import org.joml.Vector4f;
import java.util.IdentityHashMap;
import static org.lwjgl.opengl.GL33C.*;

/** Collect the shader-bypass world layer after its own depth tests, before screen effects. */
public final class ReplayOverlay {
    private static final IdentityHashMap<RenderPipeline,RenderPipeline> pipelines=new IdentityHashMap<>();
    private static TextureTarget layer;
    private static int program,sampler;
    private static boolean pending,failed;
    private ReplayOverlay(){}

    // Emergency Exit normally writes just RGB over the world. Preserve its
    // premultiplied alpha on our transparent target without changing its pipelines.
    private static final class WithAlpha extends RenderPipeline {
        WithAlpha(RenderPipeline p){
            super(p.getLocation().withSuffix("_omt_overlay"),p.getVertexShader(),p.getFragmentShader(),
                    p.getShaderDefines(),p.getBindGroupLayouts(),targets(p),p.getDepthStencilState(),
                    p.getPolygonMode(),p.isCull(),p.getVertexFormatBindings(),p.getPrimitiveTopology(),p.getSortKey());
        }
        private static ColorTargetState[] targets(RenderPipeline p){
            var states=p.getColorTargetStates().clone();
            states[0]=new ColorTargetState(states[0].blendFunction(),states[0].format(),ColorTargetState.WRITE_ALL);
            return states;
        }
    }
    public static RenderPipeline pipeline(RenderPipeline original,RenderTarget output){
        return pending && output==layer?pipelines.computeIfAbsent(original,WithAlpha::new):original;
    }
    public static RenderTarget target(RenderTarget main){
        if(failed || !McooReplayState.needsOverlay() || main!=Minecraft.getInstance().gameRenderer.mainRenderTarget()
                || !(main.getColorTexture() instanceof GlTexture))return main;
        if(pending)return layer;
        try{
            if(program==0){
                program=GpuPrograms.screenProgram(ShaderSource.REPLAY_OVERLAY);
                sampler=glGenSamplers();
                glSamplerParameteri(sampler,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glSamplerParameteri(sampler,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
                glSamplerParameteri(sampler,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
                glSamplerParameteri(sampler,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            }
            if(layer==null)layer=new TextureTarget("Replay world overlay",main.width,main.height,false,GpuFormat.RGBA8_UNORM);
            else if(layer.width!=main.width || layer.height!=main.height)layer.resize(main.width,main.height);
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(layer.getColorTexture(),new Vector4f(0f));
            pending=true;
            return layer;
        }catch(RuntimeException error){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Replay overlay projection unavailable",error);
            return main;
        }
    }
    static void discard(){pending=false;}
    static void finish(ReplayProjection projection,int fbo,int vao){
        if(!pending)return;
        pending=false;
        if(layer.width!=projection.width() || layer.height!=projection.height())return;
        var main=Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try(var ignored=new RenderState()){
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,((GlTexture)main.getColorTexture()).glId(),0);
            glViewport(0,0,layer.width,layer.height);
            glDisable(GL_DEPTH_TEST);glDisable(GL_SCISSOR_TEST);glDisable(GL_CULL_FACE);
            glEnablei(GL_BLEND,0);glBlendEquation(GL_FUNC_ADD);
            glBlendFuncSeparate(GL_ONE,GL_ONE_MINUS_SRC_ALPHA,GL_ZERO,GL_ONE);
            glActiveTexture(GL_TEXTURE0);glBindSampler(0,sampler);
            glBindTexture(GL_TEXTURE_2D,((GlTexture)layer.getColorTexture()).glId());
            glUseProgram(program);projection.bind(program);
            glBindVertexArray(vao);glDrawArrays(GL_TRIANGLES,0,3);
        }
    }
    static void reset(){
        if(layer!=null)layer.destroyBuffers();
        if(program!=0)glDeleteProgram(program);
        if(sampler!=0)glDeleteSamplers(sampler);
        pipelines.clear();layer=null;program=sampler=0;pending=failed=false;
    }
}
