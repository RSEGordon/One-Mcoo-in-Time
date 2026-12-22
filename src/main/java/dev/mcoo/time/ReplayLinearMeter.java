package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** Run only composite5 at metering resolution. The normal full-size draw still uses the pack's tone curve. */
final class ReplayLinearMeter implements AutoCloseable {
    private static final int STEP=6,W=ReplayMeter.W*STEP,H=ReplayMeter.H*STEP;
    private final IrisReplay iris=new IrisReplay();
    private final ReplayMeter meter=new ReplayMeter();
    private final float[] pixels=new float[W*H*4];
    private static final int[] PACK={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
    private final int[] viewport=new int[4],saved=new int[PACK.length];

    double sample(int capture,int mode,int count,int type,long offset){
        glGetIntegerv(GL_VIEWPORT,viewport);
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        boolean scissor=glIsEnabled(GL_SCISSOR_TEST);
        for(int i=0;i<PACK.length;i++)saved[i]=glGetInteger(PACK[i]);
        try{
            glDisable(GL_SCISSOR_TEST);glViewport(0,0,W,H);
            glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
            for(int key:PACK)glPixelStorei(key,key==GL_PACK_ALIGNMENT?1:0);
            iris.replay((texture,w,h)->{
                glBindFramebuffer(GL_READ_FRAMEBUFFER,glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
                glReadPixels(0,0,w,h,GL_RGBA,GL_FLOAT,pixels);
            },capture,mode,count,type,offset);
        }finally{
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<PACK.length;i++)glPixelStorei(PACK[i],saved[i]);
            if(scissor)glEnable(GL_SCISSOR_TEST);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
        float[] cells=meter.pixels();java.util.Arrays.fill(cells,0);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int i=(y*W+x)*4;
            float luma=.2126f*pixels[i]+.7152f*pixels[i+1]+.0722f*pixels[i+2];
            int cell=4*(y/STEP*ReplayMeter.W+x/STEP);
            cells[cell+1]+=Math.clamp(luma,0,4)/(STEP*STEP);
            cells[cell+2]+=Math.max(0,pixels[i])/(STEP*STEP);
            cells[cell+3]+=Math.max(0,pixels[i+2])/(STEP*STEP);
        }
        return meter.correction();
    }
    double awbKelvin(){return meter.awbKelvin();}
    public void close(){iris.close();}
}
