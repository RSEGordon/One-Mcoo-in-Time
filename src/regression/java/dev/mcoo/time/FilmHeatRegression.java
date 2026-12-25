package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** Repeat a pulse at the same site and inspect both residual heat and damage. */
final class FilmHeatRegression {
    private static final int SIDE=17,CENTER=SIDE*SIDE/2;
    private final FilmHeat heat=new FilmHeat();
    private final int input=glGenTextures();
    private float[] pulse(boolean on,float dt){
        float[] pixels=new float[SIDE*SIDE*4];
        if(on)pixels[4*CENTER+3]=1;
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D,input);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,SIDE,SIDE,0,GL_RGBA,GL_FLOAT,pixels);
        heat.advance(input,SIDE,SIDE,.035f,dt,on);
        float[] result=new float[SIDE*SIDE*2];
        glReadPixels(0,0,SIDE,SIDE,GL_RG,GL_FLOAT,result);
        if(glGetError()!=GL_NO_ERROR)throw new AssertionError("Heat transfer failed");
        return result;
    }
    private float repeat(int gap){
        heat.reset();
        float[] first=pulse(true,.075f);
        float[] cooled=null;
        for(int i=0;i<gap;i++)cooled=pulse(false,.025f);
        int c=2*CENTER;
        if(!(cooled[c]<first[c] && cooled[c+2]>0 && cooled[c+1]==first[c+1]))
            throw new AssertionError("Diffusion, cooling or irreversible damage");
        return pulse(true,.075f)[c+1];
    }
    static void run(){
        var test=new FilmHeatRegression();
        int vao=glGenVertexArrays(),fbo=glGenFramebuffers();
        try{
            glBindVertexArray(vao);
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);
            glViewport(0,0,SIDE,SIDE);
            float fast=test.repeat(4),slow=test.repeat(80);
            test.heat.reset();
            float fresh=test.pulse(true,.075f)[2*CENTER+1];
            if(!(fast>slow && slow>=fresh && fresh<.075f))throw new AssertionError("Heat carried across shutters");
            System.out.println("Thermal peak single="+fresh+" gap100ms="+fast+" gap2s="+slow);
        }finally{
            test.heat.close();glDeleteTextures(test.input);
            glDeleteFramebuffers(fbo);glDeleteVertexArrays(vao);
        }
    }
}
