package dev.mcoo.time;

import java.util.Locale;
import java.util.regex.Pattern;
import static dev.mcoo.time.InputCalibration.*;
import static org.lwjgl.opengl.GL33C.*;

/** One-frame digital reference. Both draws use private targets, never the visible image or Iris history. */
final class InputProbe implements AutoCloseable {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("OneMcooInTime");
    private final Viewfinder view;
    private InputProfile pending;
    private long deadline;
    private int chart,format;
    private boolean fog,reportOnly;
    volatile java.nio.file.Path lastReport;
    private volatile boolean writing;
    void reveal(){
        var root=MediaFolders.root().resolve("PhotoLab");
        var dir=lastReport;
        if(dir==null || !root.equals(dir.getParent()) || !java.nio.file.Files.isDirectory(dir))dir=root;
        if(!java.nio.file.Files.isDirectory(dir)){view.notify("尚无报告 · 请先运行摄影实验室");return;}
        try{net.minecraft.util.Util.getPlatform().openPath(dir);}
        catch(RuntimeException e){view.notify("请手动打开 PhotoLab 文件夹");}
    }
    void report(InputProfile profile){
        if(writing || queued!=null){view.notify("摄影实验室正在生成报告");return;}
        if(running())return;
        start(profile);
        if(running()){
            reportOnly=true;
            view.notify("摄影实验室 · 光影复测中");
        }
    }
    InputProbe(Viewfinder view){this.view=view;}

    // A 16 x 4 chart after the lighting sum. Exercise the pack's temporary fog gain and
    // inverse at the same four test distances, independently of whatever the camera sees.
    static String prepare(String source,boolean first){
        var main=Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{").matcher(source);
        if(!main.find())return source;
        int point=main.end();
        String uniforms="";
        if(first){
            var power=Pattern.compile("color\\s*=\\s*pow\\s*\\(\\s*color\\s*,\\s*vec3\\s*\\(\\s*2[.]2\\s*\\)\\s*\\)\\s*;").matcher(source);
            if(!power.find(point))return source;
            point=power.end();
            var add=Pattern.compile("color\\s*\\+=\\s*volumetricEffect\\s*[.]\\s*rgb\\s*;").matcher(source);
            if(add.find(point))point=add.end();
            uniforms="uniform bool mcooChartWrite;\nuniform vec3 mcooPatches[16];\n";
        }
        String tail=source.substring(point);
        var distance=Pattern.compile("GetBloomFog\\s*\\(\\s*lViewPos\\s*\\)").matcher(tail);
        if(distance.find()){
            uniforms+="uniform bool mcooChartFog;\n";
            tail=distance.replaceFirst("GetBloomFog(mcooChartFog ? exp2(3.0 * floor(gl_FragCoord.y)) : lViewPos)");
        }
        if(first)tail="\nif(mcooChartWrite) color=mcooPatches[clamp(int(gl_FragCoord.x),0,15)];\n"+tail;
        return source.substring(0,main.start())+uniforms+source.substring(main.start(),point)+tail;
    }

    boolean running(){return pending!=null;}
    private boolean ready(InputProfile profile){
        return view.kit.digital() && view.countdown==0 && !view.capture.filming() && !view.capture.busy()
                && !view.samplingCard() && !view.album.open && McooReplayState.current()==null
                && Capture.supportsHdr() && profile!=null && profile==IrisReplay.profile();
    }
    void start(InputProfile profile){
        if(running())return;
        if(!ready(profile)){view.notify("请结束拍摄并确认光影已加载");return;}
        pending=profile;deadline=System.nanoTime()+5_000_000_000L;
        view.notify("正在标定光影输入 · "+profile.label());
    }
    void undo(InputProfile profile){
        if(running() || !ready(profile)){view.notify("当前无法更改光影基准");return;}
        if(save(profile,null))view.notify("已撤销自动标定 · 恢复原设置");
    }
    private boolean save(InputProfile profile,Gain next){
        var previous=profile.automatic();
        profile.automatic(next);
        if(!view.kit.saveChecked()){
            profile.automatic(previous);
            view.notify("无法保存标定 · 已保留原设置");return false;
        }
        view.histogram.correction=0;view.histogram.sampled=0;
        return true;
    }
    void check(){
        if(!ready(pending) || System.nanoTime()>deadline){
            close();view.notify("标定中止 · 请检查光影或拍摄状态");
        }
    }
    void beginFrame(){
        if(chart!=0){close();view.notify("未找到光影取样点 · 未改设置");}
        else check();
    }
    @Override public void close(){
        if(chart!=0)glDeleteTextures(chart);
        chart=0;pending=null;reportOnly=false;
    }
    private static int attachment(int property){
        return glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,property);
    }
    private static int targetFormat(){
        int r=attachment(GL_FRAMEBUFFER_ATTACHMENT_RED_SIZE),g=attachment(GL_FRAMEBUFFER_ATTACHMENT_GREEN_SIZE);
        int b=attachment(GL_FRAMEBUFFER_ATTACHMENT_BLUE_SIZE);
        if(attachment(GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE)==GL_FLOAT){
            if(r==11 && g==11 && b==10)return GL_R11F_G11F_B10F;
            if(r==16 && g==16 && b==16)return GL_RGBA16F;
            if(r==32 && g==32 && b==32)return GL_RGBA32F;
        }
        throw new IllegalStateException("不支持的光影缓冲");
    }
    void draw(boolean first,int mode,int count,int type,long offset){
        check();
        if(!running())return;
        int program=glGetInteger(GL_CURRENT_PROGRAM);
        int[] viewport=new int[4];glGetIntegerv(GL_VIEWPORT,viewport);
        boolean scissor=glIsEnabled(GL_SCISSOR_TEST),blend=glIsEnabledi(GL_BLEND,0);
        int depth=glGetUniformLocation(program,"mcooChartFog");
        try{
            glDisable(GL_SCISSOR_TEST);glDisablei(GL_BLEND,0);glViewport(0,0,WIDTH,HEIGHT);
            if(depth>=0)glUniform1i(depth,1);
            if(first){
                if(chart!=0)throw new IllegalStateException("重复的光影入口");
                fog=depth>=0;
                writeChart(program,mode,count,type,offset);
            }else{
                if(chart==0 || fog!=(depth>=0))throw new IllegalStateException("光影取样阶段不匹配");
                measure(program,mode,count,type,offset);
                close();
            }
        }catch(RuntimeException error){
            LOG.warn("OMT input calibration failed",error);
            close();
            String msg=error instanceof IllegalArgumentException || error instanceof IllegalStateException?
                    error.getMessage():"光影输入异常";
            view.notify(msg+" · 未改设置");
        }finally{
            if(depth>=0)glUniform1i(depth,0);
            if(scissor)glEnable(GL_SCISSOR_TEST);
            if(blend)glEnablei(GL_BLEND,0);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }

    private void writeChart(int program,int mode,int count,int type,long offset){
        int write=glGetUniformLocation(program,"mcooChartWrite"),rgb=glGetUniformLocation(program,"mcooPatches[0]");
        if(write<0 || rgb<0)throw new IllegalStateException("不支持此光影入口");
        format=targetFormat();
        int draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING),texture=glGetInteger(GL_TEXTURE_BINDING_2D);
        int unpack=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING),fbo=glGenFramebuffers();
        try{
            chart=glGenTextures();
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            glBindTexture(GL_TEXTURE_2D,chart);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAX_LEVEL,0);
            glTexImage2D(GL_TEXTURE_2D,0,format,WIDTH,HEIGHT,0,GL_RGBA,GL_FLOAT,0L);
            glBindTexture(GL_TEXTURE_2D,texture);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,chart,0);
            if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("无法创建标定缓冲");
            glUniform3fv(rgb,targets());glUniform1i(write,1);
            glDrawElements(mode,count,type,offset);
        }finally{
            glUniform1i(write,0);
            glBindTexture(GL_TEXTURE_2D,texture);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);
            glDeleteFramebuffers(fbo);
        }
    }

    private static final int[] PACK={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
    private static float[] read(IrisReplay iris,int capture,int mode,int count,int type,long offset,Gain gain){
        float[] pixels=new float[4*WIDTH*HEIGHT];
        iris.replay((texture,w,h)->{
            glBindFramebuffer(GL_READ_FRAMEBUFFER,glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            glReadPixels(0,0,w,h,GL_RGBA,GL_FLOAT,pixels);
        },capture,mode,count,type,offset,gain);
        return pixels;
    }
    private void measure(int program,int mode,int count,int type,long offset){
        int capture=glGetUniformLocation(program,"mcooCapture"),sampler=glGetUniformLocation(program,"colortex0");
        if(capture<0 || sampler<0 || glGetUniformLocation(program,"mcooReference")<0 ||
                glGetUniformLocation(program,"mcooInputGain")<0)throw new IllegalStateException("缺少线性输入");
        int active=glGetInteger(GL_ACTIVE_TEXTURE),unit=glGetUniformi(program,sampler);
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] saved=new int[PACK.length];
        for(int i=0;i<PACK.length;i++)saved[i]=glGetInteger(PACK[i]);
        glActiveTexture(GL_TEXTURE0+unit);
        int binding=glGetInteger(GL_TEXTURE_BINDING_2D),filter=glGetInteger(GL_SAMPLER_BINDING);
        Gain gain;float[] before,after;
        double rms;
        try(var iris=new IrisReplay()){
            if(binding==0 || glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_INTERNAL_FORMAT)!=format)
                throw new IllegalStateException("光影缓冲格式不一致");
            glBindSampler(unit,0);glBindTexture(GL_TEXTURE_2D,chart);
            glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
            for(int key:PACK)glPixelStorei(key,key==GL_PACK_ALIGNMENT?1:0);
            before=read(iris,capture,mode,count,type,offset,UNITY);
            gain=solve(before);
            after=read(iris,capture,mode,count,type,offset,gain);
            rms=verify(before,after,gain);
        }finally{
            glBindTexture(GL_TEXTURE_2D,binding);glBindSampler(unit,filter);glActiveTexture(active);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<PACK.length;i++)glPixelStorei(PACK[i],saved[i]);
        }
        if(!ready(pending))throw new IllegalStateException("光影配置已改变");
        if(reportOnly){
            queued=new PhotoLab.Test(pending.id,view.kit.curve,view.iso(),gain,rms,before,after);
            return;
        }
        if(save(pending,gain)){
            LOG.info("OMT chartV1 {} RGB mEV {} check RMS {} EV, format {}, fog {}",pending.id,gain.encode(),rms,format,fog);
            view.notify(String.format(Locale.ROOT,"标定完成 · %s · Bloom 前 · 复测误差 %.3f EV",pending.label(),rms));
            view.noticeUntil=System.nanoTime()+4_000_000_000L;
        }
    }

    private PhotoLab.Test queued;
    void finishReport(){
        var test=queued;
        if(test==null)return;
        queued=null;
        var current=IrisReplay.profile();
        if(!ready(current) || !test.profile().equals(current.id)){
            view.notify("光影输入已变化，请重新测试");
            return;
        }
        try{
            var lens=LensBench.snapshot(view);
            var levels=Histogram.sceneLevels(view);
            var root=MediaFolders.root();
            var mc=net.minecraft.client.Minecraft.getInstance();
            view.notify("摄影实验室 · 正在生成报告");
            writing=true;
            java.util.concurrent.CompletableFuture.runAsync(()->{
                try{
                    var dir=PhotoLab.write(root,test,lens,levels);
                    lastReport=dir;
                    LOG.info("OMT PhotoLab report {}",dir);
                    mc.execute(()->view.notify("报告已保存 · PhotoLab/"+dir.getFileName()));
                }catch(java.io.IOException | RuntimeException e){
                    LOG.warn("OMT PhotoLab report failed",e);
                    mc.execute(()->view.notify("实验室报告写入失败"));
                }finally{writing=false;}
            });
        }catch(RuntimeException error){
            writing=false;
            LOG.warn("OMT scene sampling failed",error);
            view.notify("实验室取样失败");
        }
    }
}
