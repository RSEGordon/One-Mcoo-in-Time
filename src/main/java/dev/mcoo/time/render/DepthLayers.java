package dev.mcoo.time.render;

import static org.lwjgl.opengl.GL33C.*;

/** One depth separation pass for photos and replay frames. Caller owns the FBO and optical uniforms. */
public final class DepthLayers implements AutoCloseable {
    // Unit 7 belongs to emitter depth. Keep the output order in sync with depth_layers.frag.
    private static final int[] UNITS={4,5,6,8};
    private static final int[] OUTPUTS={GL_COLOR_ATTACHMENT0,GL_COLOR_ATTACHMENT1,GL_COLOR_ATTACHMENT2,GL_COLOR_ATTACHMENT3};
    private static final String[] SAMPLERS={"farColor","nearColor","nearSize","underColor"};
    private final int[] textures=new int[UNITS.length];
    private int width,height;
    private float strength;

    private void bindLayer(int i){
        glActiveTexture(GL_TEXTURE0+UNITS[i]);glBindSampler(UNITS[i],0);
        if(textures[i]==0){
            textures[i]=glGenTextures();glBindTexture(GL_TEXTURE_2D,textures[i]);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            boolean radius=i==2;
            glTexImage2D(GL_TEXTURE_2D,0,radius?GL_R16F:GL_RGBA16F,width,height,0,radius?GL_RED:GL_RGBA,GL_FLOAT,0L);
        }else glBindTexture(GL_TEXTURE_2D,textures[i]);
        glFramebufferTexture2D(GL_FRAMEBUFFER,OUTPUTS[i],GL_TEXTURE_2D,textures[i],0);
    }

    public void draw(int w,int h,int output,float nearStrength){
        if(w!=width || h!=height){close();width=w;height=h;}
        strength=nearStrength;
        int count=strength>0?OUTPUTS.length:1;
        int blend=0;
        try{
            for(int i=0;i<count;i++){
                bindLayer(i);
                if(glIsEnabledi(GL_BLEND,i)){blend|=1<<i;glDisablei(GL_BLEND,i);}
            }
            if(count>1)glDrawBuffers(OUTPUTS);
            if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("Depth layers incomplete");
            glDrawArrays(GL_TRIANGLES,0,3);
        }finally{
            glDrawBuffer(GL_COLOR_ATTACHMENT0);
            for(int i=0;i<count;i++){
                glFramebufferTexture2D(GL_FRAMEBUFFER,OUTPUTS[i],GL_TEXTURE_2D,i==0?output:0,0);
                if((blend&(1<<i))!=0)glEnablei(GL_BLEND,i);
            }
        }
        for(int i=0;i<count;i++){
            glActiveTexture(GL_TEXTURE0+UNITS[i]);glGenerateMipmap(GL_TEXTURE_2D);
        }
    }

    public void uniforms(int image){
        for(int i=0;i<UNITS.length;i++)glUniform1i(glGetUniformLocation(image,SAMPLERS[i]),UNITS[i]);
        glUniform1f(glGetUniformLocation(image,"nearStrength"),strength);
    }

    @Override public void close(){
        for(int i=0;i<textures.length;i++){
            if(textures[i]!=0)glDeleteTextures(textures[i]);
            textures[i]=0;
        }
        width=height=0;strength=0;
    }
}
