package dev.mcoo.time;

import dev.mcoo.time.render.*;
import static org.lwjgl.opengl.GL33C.*;

/** Pack video-range BT.709 YUV from the selected log signal before readback. */
final class VideoLogPass {
    private int program,table,target,targetW,targetH;
    private CameraCurve current;
    void draw(CameraCurve curve,int sensor,int w,int h,VideoFrame frame){
        draw(curve,sensor,w,h,frame,false);
    }
    void draw(CameraCurve curve,int sensor,int w,int h,VideoFrame frame,boolean ssaa){
        if(program==0)program=GpuPrograms.screenProgram(ShaderSource.VIDEO_LOG);
        glUseProgram(program);
        glActiveTexture(GL_TEXTURE9);glBindSampler(9,0);
        if(target==0 || targetW!=frame.evenWidth() || targetH!=frame.evenHeight()){
            resize();targetW=frame.evenWidth();targetH=frame.evenHeight();
            target=glGenTextures();glBindTexture(GL_TEXTURE_2D,target);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RG16UI,targetW,targetH,0,GL_RG_INTEGER,GL_UNSIGNED_SHORT,0L);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,target,0);
        if(table==0)table=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,table);
        if(current!=curve){
            glUniform1i(glGetUniformLocation(program,"sensor"),0);
            glUniform1i(glGetUniformLocation(program,"curve"),9);
            glUniform1i(glGetUniformLocation(program,"sony"),curve.sony()?1:0);
            glUniformMatrix3fv(glGetUniformLocation(program,"primaries"),true,curve.primaries());
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            uploadCurve(curve);
            current=curve;
        }
        glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,sensor);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glUniform4i(glGetUniformLocation(program,"frame"),frame.x(),frame.y(),targetW,targetH);
        glUniform1i(glGetUniformLocation(program,"ssaa"),ssaa?1:0);
        glViewport(0,0,targetW,targetH);
        glDrawArrays(GL_TRIANGLES,0,3);
        glViewport(0,0,w,h);
    }
    private static void uploadCurve(CameraCurve curve){
        // Atlas/voxel uploads can leave a row stride or offset larger than this small LUT.
        // A client-memory upload would then read past the Java array in the GL driver.
        int[] keys={GL_UNPACK_ALIGNMENT,GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SWAP_BYTES};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        int buffer=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        try{
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            for(int key:keys)glPixelStorei(key,key==GL_UNPACK_ALIGNMENT?1:0);
            glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,256,33,0,GL_RED,GL_FLOAT,java.util.Arrays.copyOf(curve.samples(),256*33));
        }finally{
            for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,buffer);
        }
    }
    void resize(){if(target!=0)glDeleteTextures(target);target=0;}
    void close(){resize();if(program!=0)glDeleteProgram(program);if(table!=0)glDeleteTextures(table);program=table=0;current=null;}
}
