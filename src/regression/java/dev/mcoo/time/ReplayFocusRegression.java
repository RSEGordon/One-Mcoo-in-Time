package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
import java.util.Arrays;
import static org.lwjgl.opengl.GL33C.*;

/** Exercise the real replay depth shader with a particle crossing an in-focus subject. */
final class ReplayFocusRegression {
    private static final int W=ReplayMeter.W, H=ReplayMeter.H;

    static void run(){
        int program=GpuPrograms.screenProgram(ShaderSource.REPLAY_METER);
        int vao=glGenVertexArrays(),fbo=glGenFramebuffers(),input=glGenTextures(),output=glGenTextures();
        try(var ignored=new RenderState()){
            glBindVertexArray(vao);glBindFramebuffer(GL_FRAMEBUFFER,fbo);glUseProgram(program);
            glDisable(GL_DEPTH_TEST);glDisable(GL_BLEND);glDisable(GL_SCISSOR_TEST);glDisable(GL_CULL_FACE);
            glActiveTexture(GL_TEXTURE0);glBindSampler(0,0);
            glBindTexture(GL_TEXTURE_2D,output);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,W,H,0,GL_RGBA,GL_FLOAT,0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
            if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
                throw new AssertionError("Replay meter framebuffer");
            glViewport(0,0,W,H);
            glBindTexture(GL_TEXTURE_2D,input);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            glUniform4f(glGetUniformLocation(program,"tile"),1,1,0,0);
            glUniform2f(glGetUniformLocation(program,"focus"),.5f,.5f);
            for(boolean reverse:new boolean[]{false,true}){
                glUniform1i(glGetUniformLocation(program,"reverseDepth"),reverse?1:0);
                glUniform2f(glGetUniformLocation(program,"projection"),reverse?0:-1,reverse?1:2);
                check(program,reverse,640,360);
                check(program,reverse,540,960);
                check(program,reverse,3840,1646);
            }
            System.out.println("Replay AF-C foreground, particle, spot and reverse-depth checks passed");
        }finally{
            glDeleteProgram(program);glDeleteVertexArrays(vao);glDeleteFramebuffers(fbo);
            glDeleteTextures(input);glDeleteTextures(output);
        }
    }

    private static void check(int program,boolean reverse,int width,int height){
        int side=Math.min(width,height);
        float[] depth=new float[width*height];
        float near=reverse?1/1.61f:1-1/1.61f;
        float far=reverse?1/6.4f:1-1/6.4f;
        for(int shape=0;shape<5;shape++){
            Arrays.fill(depth,shape==4?(reverse?0:1):far);
            int radius=Math.round(side*.01f);
            for(int y=0;y<height;y++){
                int dy=y-height/2;
                if(shape==1 && Math.abs(dy)>radius || shape==0 || shape==4)continue;
                int end=shape==3?width:width/2+radius;
                Arrays.fill(depth,width*y+width/2-radius,width*y+end,near);
            }
            glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,width,height,0,GL_RED,GL_FLOAT,depth);
            float original=shape==4?10000:shape==0?6.4f:1.61f;
            read(program,false,false,true,original);
            read(program,false,true,true,original);
            read(program,true,false,true,shape==1?6.4f:original);
            read(program,true,false,false,0);
            read(program,true,false,true,shape==1?6.4f:original);
        }
    }

    private static void read(int program,boolean center,boolean spot,boolean valid,float expected){
        glUniform1i(glGetUniformLocation(program,"centerContinuous"),center?1:0);
        glUniform1i(glGetUniformLocation(program,"spot"),spot?1:0);
        glUniform1i(glGetUniformLocation(program,"validDepth"),valid?1:0);
        glDrawArrays(GL_TRIANGLES,0,3);
        float[] value=new float[4];
        glReadPixels(W/2,H/2,1,1,GL_RGBA,GL_FLOAT,value);
        if(glGetError()!=GL_NO_ERROR || !Float.isFinite(value[0]) || Math.abs(value[0]-expected)>.001f)
            throw new AssertionError("Replay AF depth "+value[0]+" expected "+expected);
    }
}
