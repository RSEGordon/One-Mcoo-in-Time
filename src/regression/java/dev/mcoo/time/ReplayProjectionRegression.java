package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
import org.joml.Vector4f;
import static org.lwjgl.opengl.GL33C.*;

/** Feed the overlay shader its own pixel coordinates and compare them to picking. */
final class ReplayProjectionRegression {
    static void run(){
        int program=GpuPrograms.screenProgram(ShaderSource.REPLAY_OVERLAY);
        int vao=glGenVertexArrays(),fbo=glGenFramebuffers(),input=glGenTextures(),output=glGenTextures();
        try(var ignored=new RenderState()){
            glBindVertexArray(vao);glBindFramebuffer(GL_FRAMEBUFFER,fbo);glUseProgram(program);
            glDisable(GL_DEPTH_TEST);glDisable(GL_BLEND);glDisable(GL_SCISSOR_TEST);glDisable(GL_CULL_FACE);
            glActiveTexture(GL_TEXTURE0);glBindSampler(0,0);
            check(program,input,output,96,54);
            check(program,input,output,54,96);
        }finally{
            glDeleteProgram(program);glDeleteVertexArrays(vao);glDeleteFramebuffers(fbo);
            glDeleteTextures(input);glDeleteTextures(output);
        }
    }
    private static void check(int program,int input,int output,int w,int h){
        float[] pixels=new float[4*w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=4*(y*w+x);
            pixels[i]=(x+.5f)/w;pixels[i+1]=(y+.5f)/h;pixels[i+3]=.5f;
        }
        glViewport(0,0,w,h);
        glBindTexture(GL_TEXTURE_2D,output);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,w,h,0,GL_RGBA,GL_FLOAT,0L);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
        glBindTexture(GL_TEXTURE_2D,input);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,w,h,0,GL_RGBA,GL_FLOAT,pixels);
        var model=new Optics();
        var ndc=new Vector4f();
        for(var lens:LensSpec.values()){
            model.profile(lens,false);
            var s=McooCameraState.defaults().withLens(lens.name()).focused(.1);
            var projection=ReplayProjection.of(s,model,w,h);
            projection.bind(program);
            glDrawArrays(GL_TRIANGLES,0,3);
            glReadPixels(0,0,w,h,GL_RGBA,GL_FLOAT,pixels);
            if(glGetError()!=GL_NO_ERROR)throw new AssertionError("Replay overlay draw "+lens);
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int i=4*(y*w+x);
                projection.pick(ndc.set((2*x+1f)/w-1,1-(2*y+1f)/h,0,1),0);
                float dx=(pixels[i]-(ndc.x+1)*.5f)*w,dy=(pixels[i+1]-(1-ndc.y)*.5f)*h;
                if(!(Math.abs(dx)<.01f && Math.abs(dy)<.01f && pixels[i+3]==.5f))
                    throw new AssertionError("Replay overlay vs. ray "+lens+" at "+x+","+y+" delta "+dx+","+dy);
            }
        }
    }
}
