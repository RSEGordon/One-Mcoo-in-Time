package dev.mcoo.time.render;

import static dev.mcoo.time.render.ShaderSource.MIST;
import static dev.mcoo.time.render.GpuPrograms.screenProgram;
import static org.lwjgl.opengl.GL33C.*;

/** Two separable Gaussian lobes in linear light. Only allocated for scattering glass. */
public final class MistPass implements AutoCloseable {
    private int mistProgram,mistTemp,mistNear,mistWide;
    private int mistTexture(int w,int h){
        int id=glGenTextures();glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,w,h,0,GL_RGBA,GL_FLOAT,0L);
        return id;
    }
    private void blurMist(int source,int target,int level,boolean horizontal,float sigma,boolean decode){
        glUniform1i(glGetUniformLocation(mistProgram,"source"),source);
        glUniform1i(glGetUniformLocation(mistProgram,"level"),level);
        glUniform2i(glGetUniformLocation(mistProgram,"axis"),horizontal?1:0,horizontal?0:1);
        glUniform1f(glGetUniformLocation(mistProgram,"sigma"),sigma);
        glUniform1i(glGetUniformLocation(mistProgram,"decodeInput"),decode?1:0);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,target,0);
        glDrawArrays(GL_TRIANGLES,0,3);
    }
    public void diffuse(int width,int height,boolean linearInput,int output){
        if(mistProgram==0)mistProgram=screenProgram(MIST);
        int level=0;
        while((height>>level)>540 && (width>>level)>1)level++;
        int w=width>>level,h=height>>level;
        glActiveTexture(GL_TEXTURE12);glBindSampler(12,0);
        if(mistTemp==0){mistTemp=mistTexture(w,h);mistNear=mistTexture(w,h);mistWide=mistTexture(w,h);}
        glBindTexture(GL_TEXTURE_2D,mistTemp);
        glActiveTexture(GL_TEXTURE13);glBindSampler(13,0);glBindTexture(GL_TEXTURE_2D,mistNear);
        glViewport(0,0,w,h);glUseProgram(mistProgram);
        float narrow=Math.max(.8f,h/160f),broad=Math.max(1.5f,h/45f);
        blurMist(0,mistTemp,level,true,narrow,!linearInput);
        blurMist(12,mistNear,0,false,narrow,false);
        blurMist(13,mistTemp,0,true,broad,false);
        blurMist(12,mistWide,0,false,broad,false);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
        glViewport(0,0,width,height);
        glActiveTexture(GL_TEXTURE12);glBindTexture(GL_TEXTURE_2D,mistWide);
    }
    public void resize(){
        if(mistTemp!=0)glDeleteTextures(mistTemp);
        if(mistNear!=0)glDeleteTextures(mistNear);
        if(mistWide!=0)glDeleteTextures(mistWide);
        mistTemp=mistNear=mistWide=0;
    }
    @Override public void close(){
        resize();
        if(mistProgram!=0)glDeleteProgram(mistProgram);
        mistProgram=0;
    }
}
