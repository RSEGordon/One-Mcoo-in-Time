package dev.mcoo.time;

import com.moulberry.flashback.Flashback;
import static org.lwjgl.opengl.GL33C.*;

/** Inspect the actual pre-tonemap source once per mode, without changing normal display. */
public final class LinearProbe {
    private static int seen;
    private static double near=Double.POSITIVE_INFINITY,far;
    public static void verifyExport(){
        if(!IrisReplay.supportsHdr())return;
        if((seen&4)==0 || far-near<1)throw new AssertionError("Export gain or focus missing: "+near+".."+far);
        System.out.println("STABLE export AF-C range "+near+".."+far);
    }
    public static void verifyGain(){
        if(!IrisReplay.supportsHdr())return;
        int program=glGetInteger(GL_CURRENT_PROGRAM),location=glGetUniformLocation(program,"mcooReplayEv");
        if(location<0)return;
        float gain=glGetUniformf(program,location);
        var state=McooReplayState.current();
        if((state==null || state.exposure().mode()==ReplayExposure.Mode.LEGACY) && gain!=0)throw new AssertionError("Leaked gain");
        if(!Flashback.isExporting() || state==null)return;
        var last=McooReplayState.reading();double z=McooReplayState.distance();
        if(last!=null && last.fps()==Flashback.EXPORT_JOB.getSettings().framerate() && z>0 && z<100){
            if(!McooReplayState.sceneLinear() || Math.abs(last.seconds()*last.fps()-.5)>1e-5)throw new AssertionError("export shutter or linear exposure");
            near=Math.min(near,z);far=Math.max(far,z);
        }
        if((seen&4)!=0)return;
        if(Math.abs(gain)>.001){
            seen|=4;System.out.println("STABLE linear export gain="+gain+" fps="+Flashback.EXPORT_JOB.getSettings().framerate());
        }
    }
    public static void check(int mode,int count,int type,long offset){
        int bit=Flashback.isExporting()?2:1;
        if((seen&bit)!=0 || McooReplayState.current()==null || !IrisReplay.supportsHdr())return;
        int capture=glGetUniformLocation(glGetInteger(GL_CURRENT_PROGRAM),"mcooCapture");
        if(capture<0)return;
        try(var replay=new IrisReplay()){
            replay.replay((texture,w,h)->{
                int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
                int skipRows=glGetInteger(GL_PACK_SKIP_ROWS),skip=glGetInteger(GL_PACK_SKIP_PIXELS),stride=glGetInteger(GL_PACK_ROW_LENGTH);
                try{
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
                    glBindBuffer(GL_PIXEL_PACK_BUFFER,0);glPixelStorei(GL_PACK_SKIP_ROWS,0);glPixelStorei(GL_PACK_SKIP_PIXELS,0);glPixelStorei(GL_PACK_ROW_LENGTH,0);
                    var pixel=new float[4];float max=0;
                    for(int x=1;x<16;x++)for(int y=1;y<10;y++){
                        glReadPixels(w*x/16,h*y/10,1,1,GL_RGBA,GL_FLOAT,pixel);
                        for(int c=0;c<3;c++)max=Math.max(max,pixel[c]);
                    }
                    if(!Float.isFinite(max) || max<=0)return;
                    seen|=bit;System.out.println("STABLE linear "+(bit==1?"preview":"export")+" "+w+"x"+h+" sampled peak "+max);
                }finally{
                    glPixelStorei(GL_PACK_SKIP_ROWS,skipRows);glPixelStorei(GL_PACK_SKIP_PIXELS,skip);glPixelStorei(GL_PACK_ROW_LENGTH,stride);
                    glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
                }
            },capture,mode,count,type,offset);
        }
    }
}
