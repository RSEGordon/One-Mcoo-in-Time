package dev.mcoo.time;

import org.joml.Matrix4f;
import static org.lwjgl.opengl.GL33C.*;

/** Off-axis sub-frusta. OpenGL rows start at the bottom; discard the optical guard band. */
final class TileFrame {
    static final int GRID=4, PAD=96, COUNT=GRID*GRID;
    final int width,height,tw,th;
    int[] print;
    float[] raw;
    int index;
    private int printBuffer,rawBuffer,destination;
    private long fence;
    private int[] printTile;
    private float[] rawTile;
    TileFrame(int windowW,int windowH) {
        double factor=1920./Math.max(1,Math.max(windowW,windowH));
        tw=Math.max(2,2*(int)Math.round(windowW*factor/2));
        th=Math.max(2,2*(int)Math.round(windowH*factor/2));
        width=tw*GRID;height=th*GRID;
    }
    int renderW(){return tw+2*PAD;}
    int renderH(){return th+2*PAD;}
    private int x(){return index%GRID*tw;}
    private int y(){return index/GRID*th;}
    float sx(){return (float)renderW()/width;}
    float sy(){return (float)renderH()/height;}
    float ox(){return (x()-PAD)/(float)width;}
    float oy(){return (y()-PAD)/(float)height;}
    Matrix4f projection(Matrix4f base) {
        return new Matrix4f().translation((1-2*ox())/sx()-1,(1-2*oy())/sy()-1,0).scale(1/sx(),1/sy(),1).mul(base);
    }
    // Called with tightly packed pixel store state. Reuse the same two PBOs across tiles.
    private int allocate(int bytes) {
        int id=glGenBuffers();
        glBindBuffer(GL_PIXEL_PACK_BUFFER,id);
        glBufferData(GL_PIXEL_PACK_BUFFER,bytes,GL_STREAM_READ);
        if(glGetBufferParameteri(GL_PIXEL_PACK_BUFFER,GL_BUFFER_SIZE)!=bytes) {
            glDeleteBuffers(id);throw new IllegalStateException("8K readback allocation failed");
        }
        return id;
    }
    void readRaw() {
        if(rawBuffer==0) {
            rawTile=new float[renderW()*renderH()*3];
            rawBuffer=allocate(rawTile.length*4);
        }
        glBindBuffer(GL_PIXEL_PACK_BUFFER,rawBuffer);
        glReadPixels(0,0,renderW(),renderH(),GL_RGB,GL_FLOAT,0L);
    }
    void readPrint() {
        if(printBuffer==0) {
            printTile=new int[renderW()*renderH()];
            printBuffer=allocate(printTile.length*4);
        }
        glBindBuffer(GL_PIXEL_PACK_BUFFER,printBuffer);
        glGetTexImage(GL_TEXTURE_2D,0,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,0L);
    }
    boolean submit() {
        destination=y()*width+x();
        fence=glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE,0);
        if(fence==0)throw new IllegalStateException("8K readback fence failed");
        if(++index!=COUNT)return false;
        drain(true);close();return true;
    }
    void drain(boolean wait) {
        if(fence==0 || !wait && glClientWaitSync(fence,0,0)==GL_TIMEOUT_EXPIRED)return;
        int previous=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        try {
            if(printBuffer!=0) {
                if(print==null)print=new int[width*height];
                glBindBuffer(GL_PIXEL_PACK_BUFFER,printBuffer);
                glGetBufferSubData(GL_PIXEL_PACK_BUFFER,0,printTile);
            }
            if(rawBuffer!=0) {
                if(raw==null)raw=new float[width*height*3];
                glBindBuffer(GL_PIXEL_PACK_BUFFER,rawBuffer);
                glGetBufferSubData(GL_PIXEL_PACK_BUFFER,0,rawTile);
            }
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,previous);
            glDeleteSync(fence);fence=0;
        }
        for(int row=0;row<th;row++) {
            int src=(row+PAD)*renderW()+PAD,dst=row*width+destination;
            if(print!=null)System.arraycopy(printTile,src,print,dst,tw);
            if(raw!=null)System.arraycopy(rawTile,3*src,raw,3*dst,3*tw);
        }
    }
    void close() {
        if(fence!=0)glDeleteSync(fence);
        if(printBuffer!=0)glDeleteBuffers(printBuffer);
        if(rawBuffer!=0)glDeleteBuffers(rawBuffer);
        fence=0;printBuffer=rawBuffer=0;printTile=null;rawTile=null;
    }
}
