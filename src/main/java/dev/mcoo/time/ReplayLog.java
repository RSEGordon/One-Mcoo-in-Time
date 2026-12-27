package dev.mcoo.time;

import dev.mcoo.time.render.VideoReadback;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import static org.lwjgl.opengl.GL33C.*;

/** Render-thread job. Only the real output frames are armed, never preview or warm-up draws. */
public final class ReplayLog {
    public static final List<String> CURVES=CameraCurve.ALL.stream().map(CameraCurve::label).toList();
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("OneMcooInTime");
    private static ReplayLog job;
    private static String status="";
    private final CameraCurve curve;
    private final VideoFrame frame;
    private final VideoLogPass pass=new VideoLogPass();
    private final VideoReadback transfer=new VideoReadback();
    private final ReplayMovie movie;
    private final byte[] bytes;
    private boolean armed,received;
    private int width,height,sensor;
    private Exception failure;

    public static boolean available(){return IrisReplay.supportsHdr();}
    public static String status(){return status;}
    public static void clearStatus(){status="";}
    public static void unavailable(String reason){report(new IOException(reason));}
    public static void start(Path output,int index,int w,int h,double fps){
        clearStatus();
        try{
            if(!available())throw new IOException("需要支持线性采集的 Iris 光影");
            if(w<2 || h<2 || (long)w*h>34_000_000 || !(fps>0 && Double.isFinite(fps)))throw new IOException("尺寸或帧率无效");
            job=new ReplayLog(output,CameraCurve.ALL.get(index),w,h,fps);
        }catch(Exception e){report(e);}
    }
    private ReplayLog(Path output,CameraCurve curve,int w,int h,double fps)throws IOException{
        this.curve=curve;frame=VideoFrame.of(w,h,0);
        bytes=new byte[Math.multiplyExact(frame.evenWidth()*frame.evenHeight(),4)];
        movie=new ReplayMovie(output,curve,frame,fps);
    }
    public static void arm(){
        if(job==null || job.failure!=null)return;
        job.received=false;job.armed=true;
    }
    static ReplayLog active(){return job!=null && job.armed && job.failure==null?job:null;}
    int sensor(int w,int h){
        if(width!=0 && (width!=w || height!=h))throw new IllegalStateException("渲染尺寸变化");
        width=w;height=h;
        if(sensor==0){
            glActiveTexture(GL_TEXTURE9);sensor=glGenTextures();glBindTexture(GL_TEXTURE_2D,sensor);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_FLOAT,0L);
        }
        return sensor;
    }
    // With no lens track, read the lit scene directly. Never attach the
    // integer packing target to Minecraft's display framebuffer.
    private int nativeFbo,nativeVao;
    void packNative(int source,int w,int h){
        if(source==0)throw new IllegalStateException("未收到本帧 Iris 线性画面");
        try(var ignored=new dev.mcoo.time.render.RenderState()){
            if(nativeFbo==0){nativeFbo=glGenFramebuffers();nativeVao=glGenVertexArrays();}
            glBindFramebuffer(GL_FRAMEBUFFER,nativeFbo);
            glBindVertexArray(nativeVao);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            glDisablei(GL_BLEND,0);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
            glActiveTexture(GL_TEXTURE0);glBindSampler(0,0);glBindTexture(GL_TEXTURE_2D,source);
            int min=glGetTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER);
            try{pack(null,null,source,w,h);}
            finally{
                glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,source);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,min);
            }
        }
    }
    private McooCameraState camera;
    private ReplayExposure.Reading exposure;
    void pack(McooCameraState camera,ReplayExposure.Reading exposure){
        pack(camera,exposure,sensor,width,height);
    }
    private void pack(McooCameraState camera,ReplayExposure.Reading exposure,int source,int width,int height){
        this.camera=camera;
        this.exposure=exposure;
        boolean ssaa=width==frame.width()*2 && height==frame.height()*2;
        if(!ssaa && (width!=frame.width() || height!=frame.height()))throw new IllegalStateException("输出尺寸与线性画面不符");
        pass.draw(curve,source,width,height,frame,ssaa);
        int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        try{
            for(int k:keys)glPixelStorei(k,k==GL_PACK_ALIGNMENT?1:0);
            transfer.enqueue(frame.evenWidth(),frame.evenHeight(),true,0,0,0,false);
            transfer.pop(bytes);received=true;
        }finally{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
        }
    }
    void fail(Exception e){failure=e;}
    public static void commit(){
        var j=active();if(j==null)return;
        j.armed=false;
        try{
            if(!j.received)throw new IOException("缺少线性画面，请检查 Iris 光影是否支持线性采集");
            j.movie.write(j.bytes,j.camera,j.exposure);
        }catch(IOException e){j.failure=e;}
    }
    public static void finish(boolean completed,int expected,Path audio){
        var j=job;job=null;if(j==null)return;
        try(var movie=j.movie){
            if(j.failure!=null)throw j.failure;
            if(!completed){status="Log 导出已中止";return;}
            var path=movie.finish(expected,audio);
            status="Log 已保存："+path.getFileName()+LogVideo.exportHint(j.frame.evenHeight());LOG.info("Replay Log: {} frames -> {}",expected,path);
        }catch(Exception e){report(e);}finally{
            j.pass.close();j.transfer.close();glDeleteTextures(j.sensor);glDeleteFramebuffers(j.nativeFbo);glDeleteVertexArrays(j.nativeVao);
            if(!McooReplayState.film().enabled())McooReplayState.releaseLight();
        }
    }
    private static void report(Exception e){status="Log 未保存："+e.getMessage();LOG.error("Replay Log export failed",e);}
}
