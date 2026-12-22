package dev.mcoo.time.render;

import static org.lwjgl.opengl.GL33C.*;

/** Render-thread ring. Never wait for an unfinished transfer during live recording. */
public final class VideoReadback implements AutoCloseable {
    private static final int SIZE=3;
    private final int[] buffers=new int[SIZE];
    private final long[] fences=new long[SIZE],timestamps=new long[SIZE];
    private int first,count,readFbo;
    public boolean full(){return count==SIZE;}
    public boolean available(boolean flush){
        if(count==0)return false;
        if(flush)return true;
        int state=glClientWaitSync(fences[first],0,0);
        if(state==GL_WAIT_FAILED)throw new IllegalStateException("Video fence failed");
        return state!=GL_TIMEOUT_EXPIRED;
    }
    // Caller owns the tight GL_PACK_* scope. All slots have the same size and type.
    public void enqueue(int w,int h,boolean log,long index,int x,int y,boolean cropped){
        if(full())throw new IllegalStateException("Readback ring full");
        int i=(first+count)%SIZE;
        if(buffers[i]==0){
            buffers[i]=glGenBuffers();glBindBuffer(GL_PIXEL_PACK_BUFFER,buffers[i]);
            int bytes=Math.multiplyExact(w*h,4);
            glBufferData(GL_PIXEL_PACK_BUFFER,bytes,GL_STREAM_READ);
            if(glGetBufferParameteri(GL_PIXEL_PACK_BUFFER,GL_BUFFER_SIZE)!=bytes)throw new IllegalStateException("Video staging allocation failed");
        }else glBindBuffer(GL_PIXEL_PACK_BUFFER,buffers[i]);
        if(log)glReadPixels(0,0,w,h,GL_RG_INTEGER,GL_UNSIGNED_SHORT,0L);
        else if(cropped){
            int previous=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            if(readFbo==0)readFbo=glGenFramebuffers();
            try{
                glBindFramebuffer(GL_READ_FRAMEBUFFER,readFbo);
                glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,glGetInteger(GL_TEXTURE_BINDING_2D),0);
                if(glCheckFramebufferStatus(GL_READ_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("Video crop FBO incomplete");
                glReadPixels(x,y,w,h,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,0L);
            }finally{glBindFramebuffer(GL_READ_FRAMEBUFFER,previous);}
        }
        else glGetTexImage(GL_TEXTURE_2D,0,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,0L);
        fences[i]=glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE,0);
        if(fences[i]==0)throw new IllegalStateException("Video sync unavailable");
        timestamps[i]=index;count++;
    }
    public long pop(byte[] pixels){
        int i=first,previous=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        try{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,buffers[i]);
            var mapped=glMapBufferRange(GL_PIXEL_PACK_BUFFER,0,pixels.length,GL_MAP_READ_BIT);
            if(mapped==null)throw new IllegalStateException("Cannot map video frame");
            try{mapped.get(pixels);}finally{glUnmapBuffer(GL_PIXEL_PACK_BUFFER);}
        }finally{glBindBuffer(GL_PIXEL_PACK_BUFFER,previous);}
        glDeleteSync(fences[i]);fences[i]=0;first=(first+1)%SIZE;count--;
        return timestamps[i];
    }
    @Override public void close(){
        if(readFbo!=0)glDeleteFramebuffers(readFbo);readFbo=0;
        for(int i=0;i<SIZE;i++){
            if(fences[i]!=0)glDeleteSync(fences[i]);
            if(buffers[i]!=0)glDeleteBuffers(buffers[i]);
            fences[i]=buffers[i]=0;
        }
        first=count=0;
    }
}
