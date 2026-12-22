package dev.mcoo.time;

import dev.mcoo.time.render.*;
import static org.lwjgl.opengl.GL33C.*;

/** Render normalized log codes on the GPU. Unit 9 is free outside still-image stacking. */
final class VideoLogPass {
    private int program,table,target;
    private CameraCurve current;
    void draw(CameraCurve curve,int sensor,int w,int h){
        if(program==0)program=GpuPrograms.screenProgram(ShaderSource.VIDEO_LOG);
        glUseProgram(program);
        glActiveTexture(GL_TEXTURE9);glBindSampler(9,0);
        if(target==0){
            target=glGenTextures();glBindTexture(GL_TEXTURE_2D,target);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16,w,h,0,GL_RGBA,GL_UNSIGNED_SHORT,0L);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,target,0);
        if(table==0)table=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,table);
        if(current!=curve){
            glUniform1i(glGetUniformLocation(program,"sensor"),0);
            glUniform1i(glGetUniformLocation(program,"curve"),9);
            glUniform1i(glGetUniformLocation(program,"sony"),curve==CameraCurve.SONY?1:0);
            glUniformMatrix3fv(glGetUniformLocation(program,"primaries"),true,curve.primaries());
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,256,33,0,GL_RED,GL_FLOAT,java.util.Arrays.copyOf(curve.samples(),256*33));
            current=curve;
        }
        glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,sensor);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glDrawArrays(GL_TRIANGLES,0,3);
    }
    void resize(){if(target!=0)glDeleteTextures(target);target=0;}
    void close(){resize();if(program!=0)glDeleteProgram(program);if(table!=0)glDeleteTextures(table);program=table=0;current=null;}
}
