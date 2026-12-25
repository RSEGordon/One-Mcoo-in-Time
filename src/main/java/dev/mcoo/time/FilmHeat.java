package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.ShaderSource;
import static org.lwjgl.opengl.GL33C.*;

/** Per-shutter thermal history. Allocated only when a beam enters a timed exposure. */
final class FilmHeat {
    private int program,previous,next;
    private boolean active;

    void reset(){active=false;}

    private static int texture(int width,int height){
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RG32F,width,height,0,GL_RG,GL_FLOAT,0L);
        return id;
    }

    // Caller owns the FBO and screen triangle, and replaces the attachment after this pass.
    int advance(int flux,int width,int height,float pitch,float dt,boolean illuminated){
        if(!active && !illuminated)return 0;
        if(program==0)program=GpuPrograms.screenProgram(ShaderSource.FILM_HEAT);
        int before=glGetInteger(GL_CURRENT_PROGRAM);
        glActiveTexture(GL_TEXTURE0);
        if(previous==0){
            previous=texture(width,height);
            next=texture(width,height);
        }
        glBindTexture(GL_TEXTURE_2D,flux);
        glActiveTexture(GL_TEXTURE9);
        glBindSampler(9,0);
        glBindTexture(GL_TEXTURE_2D,previous);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,next,0);
        glUseProgram(program);
        glUniform1i(glGetUniformLocation(program,"fluxFrame"),0);
        glUniform1i(glGetUniformLocation(program,"history"),9);
        glUniform1i(glGetUniformLocation(program,"resetHeat"),active?0:1);
        glUniform1f(glGetUniformLocation(program,"pitch"),pitch);
        glUniform1f(glGetUniformLocation(program,"dt"),dt);
        glDrawArrays(GL_TRIANGLES,0,3);
        glUseProgram(before);
        glActiveTexture(GL_TEXTURE0);
        int swap=previous;previous=next;next=swap;
        active=true;
        return previous;
    }

    void resize(){
        if(previous!=0)glDeleteTextures(new int[]{previous,next});
        previous=next=0;reset();
    }
    void close(){
        resize();
        if(program!=0)glDeleteProgram(program);
        program=0;
    }
}
