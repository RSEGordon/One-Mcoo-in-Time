package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
import static org.lwjgl.opengl.GL33C.*;

// Render uniform linear 18% grey through the production stack resolve and film scan.
final class GrainTest {
    private static final int W=1920,H=96;
    private static int[] sample(int program,Stock stock,int frame,float amount){
        FilmResponse.bind(program,stock,1,frame,amount,0);
        glDrawArrays(GL_TRIANGLES,0,3);
        int[] pixels=new int[W*H];
        glReadPixels(0,0,W,H,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,pixels);
        if(glGetError()!=GL_NO_ERROR)throw new AssertionError("grain readback");
        return pixels;
    }

    private static int texture(int unit){
        glActiveTexture(GL_TEXTURE0+unit);
        glBindSampler(unit,0);
        int tex=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,tex);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        return tex;
    }

    private static boolean started;
    static void run(){
        if(started)return;
        started=true;
        try(var state=new RenderState()){
            int[] keys={GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SWAP_BYTES,
                        GL_PACK_ROW_LENGTH,GL_PACK_SKIP_ROWS,GL_PACK_SKIP_PIXELS,GL_PACK_SWAP_BYTES,
                        GL_UNPACK_ALIGNMENT,GL_PACK_ALIGNMENT};
            int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
            int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
            int program=GpuPrograms.screenProgram(ShaderSource.FRAGMENT);
            int vao=glGenVertexArrays(),fbo=glGenFramebuffers();
            int scene=texture(0),out=glGenTextures();
            try{
                for(int k:keys)glPixelStorei(k,k==GL_UNPACK_ALIGNMENT || k==GL_PACK_ALIGNMENT?1:0);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                float[] grey=new float[W*H*3];
                java.util.Arrays.fill(grey,.18f);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGB32F,W,H,0,GL_RGB,GL_FLOAT,grey);
                glBindTexture(GL_TEXTURE_2D,out);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,W,H,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
                glBindTexture(GL_TEXTURE_2D,scene);
                glBindFramebuffer(GL_FRAMEBUFFER,fbo);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,out,0);
                glViewport(0,0,W,H);
                glDisablei(GL_BLEND,0);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_SCISSOR_TEST);
                glDisable(GL_CULL_FACE);
                glBindVertexArray(vao);
                glUseProgram(program);
                glUniform4f(glGetUniformLocation(program,"tile"),1,1,0,0);
                glUniform1i(glGetUniformLocation(program,"grade"),3);
                glUniform1i(glGetUniformLocation(program,"resolveStack"),1);
                glUniform1f(glGetUniformLocation(program,"elapsedGain"),1);
                glUniform1f(glGetUniformLocation(program,"sensorWidth"),36);
                for(var stock:new Stock[]{Stock.ACROS,Stock.HP5,Stock.TRIX,Stock.DELTA,Stock.CINED,Stock.PORTRA,Stock.NIGHT}){
                    int[] pixels=sample(program,stock,0,1);
                    if(!java.util.Arrays.equals(pixels,sample(program,stock,0,1))
                            ||java.util.Arrays.equals(pixels,sample(program,stock,1,1))
                            ||java.util.Arrays.stream(sample(program,stock,0,0)).distinct().count()!=1)
                        throw new AssertionError(stock);
                    if(stock.curve.mono())for(int c:pixels)
                        if((c&0xffffff)!=(c&255)*65793)throw new AssertionError("mono "+stock);
                    var image=new java.awt.image.BufferedImage(W,H,java.awt.image.BufferedImage.TYPE_INT_RGB);
                    image.setRGB(0,0,W,H,pixels,0,W);
                    javax.imageio.ImageIO.write(image,"png",new java.io.File("grain-"+stock+".png"));
                    System.out.println("STABLE grain "+stock);
                }
            }catch(java.io.IOException e){throw new AssertionError(e);}
            finally{
                for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
                glDeleteTextures(new int[]{scene,out});
                glDeleteFramebuffers(fbo);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        }
    }
}
