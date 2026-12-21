package dev.mcoo.time.render;

import static org.lwjgl.opengl.GL33C.*;

/** Scope the bindings changed by the camera. Unit 3 holds the 3D LUT. */
public final class RenderState implements AutoCloseable {
    private static final int UNITS=14;
    private final int[] textures=new int[UNITS], samplers=new int[UNITS];
    private final int active = glGetInteger(GL_ACTIVE_TEXTURE), previous = glGetInteger(GL_CURRENT_PROGRAM);
    private final int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING), read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
    private final int array = glGetInteger(GL_VERTEX_ARRAY_BINDING), unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
    private final int[] viewport = new int[4];
    private final boolean blend = glIsEnabledi(GL_BLEND, 0), z = glIsEnabled(GL_DEPTH_TEST);
    private final int src=glGetInteger(GL_BLEND_SRC_RGB), dst=glGetInteger(GL_BLEND_DST_RGB);
    private final int srcA=glGetInteger(GL_BLEND_SRC_ALPHA), dstA=glGetInteger(GL_BLEND_DST_ALPHA);
    private final int eq=glGetInteger(GL_BLEND_EQUATION_RGB), eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
    private final boolean scissor = glIsEnabled(GL_SCISSOR_TEST), cull = glIsEnabled(GL_CULL_FACE);

    public RenderState(){
        glGetIntegerv(GL_VIEWPORT,viewport);
        for(int i=UNITS-1;i>=0;i--){
            glActiveTexture(GL_TEXTURE0+i);
            textures[i]=glGetInteger(i==3?GL_TEXTURE_BINDING_3D:GL_TEXTURE_BINDING_2D);
            samplers[i]=glGetInteger(GL_SAMPLER_BINDING);
        }
    }
    @Override public void close(){
        glUseProgram(previous);
        glBindVertexArray(array);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
        glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        glBlendEquationSeparate(eq,eqA);
        glBlendFuncSeparate(src,dst,srcA,dstA);
        if (blend) glEnablei(GL_BLEND, 0); else glDisablei(GL_BLEND,0);
        if (z) glEnable(GL_DEPTH_TEST);
        if (scissor) glEnable(GL_SCISSOR_TEST);
        if (cull) glEnable(GL_CULL_FACE);
        for(int i=UNITS-1;i>=0;i--){
            glActiveTexture(GL_TEXTURE0+i);
            glBindTexture(i==3?GL_TEXTURE_3D:GL_TEXTURE_2D,textures[i]);
            glBindSampler(i,samplers[i]);
        }
        glActiveTexture(active);
    }
}
