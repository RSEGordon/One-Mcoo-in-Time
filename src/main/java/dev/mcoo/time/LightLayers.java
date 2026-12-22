package dev.mcoo.time;

import static dev.mcoo.time.render.ShaderSource.*;
import static dev.mcoo.time.render.GpuPrograms.*;
import static org.lwjgl.opengl.GL33C.*;

/** Owned GPU copies: accumulated HDR and a quarter-resolution nearest-visible-emitter depth map. */
final class LightLayers {
    private int fbo, vao, buffer, combine, locate, image, map, density, width, height;
    private float[] points=new float[0];
    int combined, depth;
    boolean mipsReady;
    private boolean failed;

    float[] points(int count) {
        if(points.length<count*4) points=new float[count*4];
        return points;
    }
    void reset() { combined=depth=0; mipsReady=false; }

    private static int texture(int w,int h,int format) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,format==GL_R32F?GL_NEAREST:GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,format==GL_R32F?GL_NEAREST:GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,format,w,h,0,format==GL_R32F?GL_RED:GL_RGBA,GL_FLOAT,0L);
        return id;
    }
    private static void target(int id,int w,int h) {
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,id,0);
        if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete HDR v2 framebuffer");
        glViewport(0,0,w,h);
    }
    private static void input(int program,String name,int unit,int texture) {
        glActiveTexture(GL_TEXTURE0+unit);
        glBindSampler(unit,0);
        glBindTexture(GL_TEXTURE_2D,texture);
        glUniform1i(glGetUniformLocation(program,name),unit);
    }

    void consume(int w,int h,int base,int scene,int bloom,int stars,int visibility,int count,Optics o,boolean diffraction) {
        if(failed) return;
        boolean mask=diffraction && count>1 && base!=0;
        int prev=glGetInteger(GL_CURRENT_PROGRAM), draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int active=glGetInteger(GL_ACTIVE_TEXTURE), unpack=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int array=glGetInteger(GL_VERTEX_ARRAY_BINDING), vbo=glGetInteger(GL_ARRAY_BUFFER_BINDING);
        int eq=glGetInteger(GL_BLEND_EQUATION_RGB),eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
        boolean blend=glIsEnabledi(GL_BLEND,0), z=glIsEnabled(GL_DEPTH_TEST), scissor=glIsEnabled(GL_SCISSOR_TEST);
        boolean cull=glIsEnabled(GL_CULL_FACE), pointSize=glIsEnabled(GL_PROGRAM_POINT_SIZE);
        int[] viewport=new int[4], tex=new int[5], sampler=new int[5];
        int src=glGetInteger(GL_BLEND_SRC_RGB),dst=glGetInteger(GL_BLEND_DST_RGB);
        int srcA=glGetInteger(GL_BLEND_SRC_ALPHA),dstA=glGetInteger(GL_BLEND_DST_ALPHA);
        glGetIntegerv(GL_VIEWPORT,viewport);
        for(int i=0;i<5;i++) {
            glActiveTexture(GL_TEXTURE0+i);
            tex[i]=glGetInteger(GL_TEXTURE_BINDING_2D); sampler[i]=glGetInteger(GL_SAMPLER_BINDING);
        }
        try {
            if (fbo==0) { fbo=glGenFramebuffers(); vao=glGenVertexArrays(); buffer=glGenBuffers(); }
            if(width!=w || height!=h) { releaseTextures(); width=w; height=h; }
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo);
            glBindVertexArray(vao);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glDisable(GL_SCISSOR_TEST); glDisablei(GL_BLEND,0);
            if(count>0) {
                int mw=(w+3)/4,mh=(h+3)/4;
                if(locate==0) locate=link(SOURCES,null,DISTANCE);
                if(map==0) map=texture(mw,mh,GL_R32F);
                target(map,mw,mh);
                glClearBufferfv(GL_COLOR,0,new float[4]);
                glUseProgram(locate);
                input(locate,"visibility",0,visibility);
                glBindBuffer(GL_ARRAY_BUFFER,buffer);
                glBufferData(GL_ARRAY_BUFFER,points,GL_STREAM_DRAW);
                glVertexAttribPointer(0,4,GL_FLOAT,false,0,0L);
                glEnableVertexAttribArray(0);
                glEnable(GL_PROGRAM_POINT_SIZE);
                glEnablei(GL_BLEND,0);
                int radius=glGetUniformLocation(locate,"densityDiameter");
                glUniform1f(radius,0);
                glBlendEquation(GL_MAX);
                glDrawArrays(GL_POINTS,0,count);
                if(mask){
                    glActiveTexture(GL_TEXTURE4);
                    if(density==0)density=texture(mw,mh,GL_R32F);
                    target(density,mw,mh);
                    glClearBufferfv(GL_COLOR,0,new float[4]);
                    glUniform1f(radius,Math.max(16,mh*.26f));
                    glBlendEquation(GL_FUNC_ADD);glBlendFunc(GL_ONE,GL_ONE);
                    glDrawArrays(GL_POINTS,0,count);
                }
                // Both the depth-only and density paths blend. The camera image must
                // overwrite every pixel, including when the previous frame had stars.
                glDisablei(GL_BLEND,0);
                glDisableVertexAttribArray(0);
                depth=map;
            }
            if(base!=0) {
                if(combine==0) combine=screenProgram(SUM);
                if(image==0) image=texture(w,h,GL_RGBA32F);
                target(image,w,h);
                glUseProgram(combine);
                input(combine,"base",0,base);
                input(combine,"sceneLight",1,scene);
                input(combine,"bloomLight",2,bloom);
                input(combine,"starLight",3,stars);
                glUniform1i(glGetUniformLocation(combine,"useStars"),diffraction?1:0);
                input(combine,"density",4,mask?density:base);
                glUniform1i(glGetUniformLocation(combine,"checkDensity"),mask?1:0);
                glUniform1f(glGetUniformLocation(combine,"bloomGain"),o.bloomGain());
                glDrawArrays(GL_TRIANGLES,0,3);
                combined=image;
            }
        } catch (RuntimeException error) {
            failed=true;
            reset();
            throw error;
        } finally {
            glUseProgram(prev);glBindVertexArray(array);glBindBuffer(GL_ARRAY_BUFFER,vbo);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            if(count>0){glBlendEquationSeparate(eq,eqA);glBlendFuncSeparate(src,dst,srcA,dstA);}
            if(blend) glEnablei(GL_BLEND,0); else glDisablei(GL_BLEND,0);
            if(!pointSize) glDisable(GL_PROGRAM_POINT_SIZE);
            if(z) glEnable(GL_DEPTH_TEST);
            if(cull) glEnable(GL_CULL_FACE);
            if(scissor) glEnable(GL_SCISSOR_TEST);
            for(int i=0;i<5;i++) {
                glActiveTexture(GL_TEXTURE0+i);glBindTexture(GL_TEXTURE_2D,tex[i]);glBindSampler(i,sampler[i]);
            }
            glActiveTexture(active);
        }
    }
    private void releaseTextures() {
        if(image!=0) glDeleteTextures(image);
        if(map!=0) glDeleteTextures(map);
        if(density!=0)glDeleteTextures(density);
        density=image=map=0;
        reset();
    }
    void close() {
        releaseTextures();
        if(combine!=0) glDeleteProgram(combine);
        if(locate!=0) glDeleteProgram(locate);
        if(fbo!=0) glDeleteFramebuffers(fbo);
        if(vao!=0) glDeleteVertexArrays(vao);
        if(buffer!=0) glDeleteBuffers(buffer);
        combine=locate=fbo=vao=buffer=0;
        failed=false;
    }
}
