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
    private static final int FEATHER=24;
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
        int x=destination%width,y=destination/width;
        int feather=Math.min(FEATHER,Math.min(tw,th)/2);
        int right=tw+(x+tw<width?feather:0),bottom=th+(y+th<height?feather:0);
        for(int row=y==0?0:-feather;row<bottom;row++) {
            int src=(row+PAD)*renderW()+PAD,dst=row*width+destination;
            for(int col=x==0?0:-feather;col<right;col++){
                float wx=x==0?1:Math.clamp(.5f+(col+.5f)/(2*feather),0,1);
                float wy=y==0?1:Math.clamp(.5f+(row+.5f)/(2*feather),0,1);
                // Row-major processing: where four guards meet, prior rows already
                // contribute (1-wy); the right neighbour has not been submitted yet.
                float weight=wx*wy;
                if(x+tw<width && col>=tw-feather){
                    float left=.5f-(col-tw+.5f)/(2*feather);
                    weight=left*wy/(1-wy+left*wy);
                }
                int to=dst+col,from=src+col;
                if(print!=null){
                    int old=print[to],pixel=printTile[from];
                    if(weight<1){
                        int mixed=0xff000000;
                        for(int c=0;c<24;c+=8)mixed|=Math.round((old>>c&255)*(1-weight)+(pixel>>c&255)*weight)<<c;
                        pixel=mixed;
                    }
                    print[to]=pixel;
                }
                if(raw!=null)for(int c=0;c<3;c++)raw[3*to+c]=raw[3*to+c]*(1-weight)+rawTile[3*from+c]*weight;
            }
        }
    }
    void close() {
        if(fence!=0)glDeleteSync(fence);
        if(printBuffer!=0)glDeleteBuffers(printBuffer);
        if(rawBuffer!=0)glDeleteBuffers(rawBuffer);
        fence=0;printBuffer=rawBuffer=0;printTile=null;rawTile=null;
    }
}
