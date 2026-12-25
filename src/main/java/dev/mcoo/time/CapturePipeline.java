package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL33C.*;
import dev.mcoo.time.Capture.Format;
import static dev.mcoo.time.Capture.status;
import static dev.mcoo.time.PhotoWriter.writing;
import static dev.mcoo.time.IrisReplay.supportsHdr;

/** Exclusive capture job, recording and transient GPU/CPU frame buffers for one finder. */
final class CapturePipeline implements AutoCloseable {
    private final Viewfinder owner;
    final ClairConnection clair=new ClairConnection();
    private final IrisReplay iris=new IrisReplay();
    CapturePipeline(Viewfinder owner){this.owner=owner;}
    boolean busy(){return pending || run!=null;}
    private int baseTexture;
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("OneMcooInTime");
    private Format format;
    private boolean pending;
    private long deadline;
    private float[] hdr;
    private int w, h;
    private boolean lightAdded;
    private int afterBeams;
    private final VideoCapture video=new VideoCapture();
    private TimedDrive.Run run;
    private boolean movieFrame;
    private enum Layer { BASE, LIGHT, PNG }

    @Override public void close(){
        if(run!=null) stopDrive(false);
        if (video.active()) toggleRecording();
        cancelPending();
        clair.close();
        releaseBase();
        iris.close();
    }
    boolean wantsLight(int width, int height) {
        return pending && format.hdr && hdr != null && !lightAdded && width == w && height == h;
    }

    void addLight(int texture) {
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glBindTexture(GL_TEXTURE_2D, texture);
            read(Layer.LIGHT);
            // Clair v1 delivers its float layer AFTER beams and BEFORE point lights/Bloom.
            // This is the reference for late display-only light, not the raw image source.
            var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            if (main.width == w && main.height == h && main.getColorTexture() instanceof GlTexture gl) {
                int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
                int fbo = glGenFramebuffers();
                try {
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,fbo);
                    glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,gl.glId(),0);
                    if (glCheckFramebufferStatus(GL_READ_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return;
                    afterBeams = glGenTextures();
                    glBindTexture(GL_TEXTURE_2D,afterBeams);
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                    glCopyTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,0,0,w,h,0);
                } finally {
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
                    glDeleteFramebuffers(fbo);
                }
            }
        } finally { glBindTexture(GL_TEXTURE_2D, bound); }
    }

    int base(int width,int height) { return w==width && h==height ? baseTexture : 0; }
    /** Whether the current private HDR base texture carries the shader pack foliage mask in alpha. */
    boolean nirProxy() { return baseTexture!=0 && IrisReplay.nirProxyAvailable(); }
    // Only our own replay allocation is reused. Its contents are valid for a single frame.
    public void releaseBase() { baseTexture=0; }

    String recordingLabel(){return video.label();}
    int videoEdge(){return video.renderEdge();}
    boolean filming(){return video.active();}
    int videoAspect(){return video.active()?video.aspect():owner.kit.videoAspect();}
    VideoFrame videoFrame(int w,int h){return video.frame(w,h);}
    TimedDrive.Run drive() { return run; }
    TileFrame tiles() {return run==null?null:run.tiles;}
    boolean stacking() { return run!=null && pending && run.stacking(); }
    boolean stillSample() {return pending && !movieFrame;}
    boolean bayer(){return stillSample() && format.bayer();}
    boolean exposing(){return pending && !movieFrame && run==null;}

    boolean startDrive(boolean lapse) {
        var view=owner;
        if(run!=null || video.active() || pending || writing() || LogRecorder.finishing) {
            status="相机忙，请稍后再试"; return false;
        }
        var kit=owner.kit;
        if(kit.needsWind()){status="按 V 过片上弦";return false;}
        var job=new TimedDrive.Run(view,lapse,System.nanoTime());
        if(job.output.bayer() && (job.stack==TimedDrive.Stack.HDR || job.stack==TimedDrive.Stack.DEPTH || job.frames>1)){
            status="Bayer RAW 需要单次曝光 · 请关闭合成与多帧降噪，或选择 Linear DNG";return false;
        }
        if(job.stack!=TimedDrive.Stack.OFF) {
            if(job.tiles!=null || job.duration!=0 || view.mount.playing!=0) {status="包围与合成需要固定机位、普通快门和 4K 以内分辨率";return false;}
            if(job.stack.focus() && job.lockedPlane<=0) {status="请先对焦确定中心距离";return false;}
        }
        if(job.tiles!=null) {
            if(kit.lens==LensSpec.FISH){status="鱼眼需要完整画面，请选择 4K 或窗口原生";return false;}
            long pixels=(long)job.tiles.width*job.tiles.height;
            if(pixels>34_000_000L) {status="8K 请使用 16:9 或更宽的窗口";return false;}
            if(job.duration!=0 || view.mount.playing!=0) {status="8K 需要固定机位和快于 1/60 秒的快门";return false;}
            long needed=pixels*(job.output.hdr?28:12)+(384L<<20);
            var rt=Runtime.getRuntime();
            if(rt.maxMemory()-rt.totalMemory()+rt.freeMemory()<needed) {status="8K 可用堆内存不足";return false;}
        }
        if(job.mode!=TimedDrive.Mode.LONG && (job.bulb || job.duration>=job.interval)) {
            status="间隔必须长于快门，且不能使用 B 门";return false;
        }
        if(job.video() && kit.stock()!=null) { status="延时视频需要数码机身"; return false; }
        if(job.output.hdr && !supportsHdr()) { status="当前光影不支持 HDR"; return false; }
        if(kit.remaining()==0) { status="胶卷已用完，请换卷"; return false; }
        if(job.video()) video.start(owner,true,clair.gpuBase());
        run=job;
        status="正在定时拍摄…";
        return true;
    }

    void stopDrive(boolean saveBulb) {
        if(run==null) return;
        if(saveBulb && run.bulb) { run.endBulb=true; return; }
        if(saveBulb && run.mode==TimedDrive.Mode.BURST && (run.completed==0 || pending)) {run.released=true;return;}
        var job=run;
        run=null;
        if(job.tiles!=null)job.tiles.close();
        cancelPending();
        if(job.video()) {
            video.stop();
        } else if(!writing()) status=job.tiles!=null || job.completed==0?"拍摄已取消":job.mode.label+"结束 · "+job.completed+" 张";
    }

    void beginFrame() {
        if(video.asynchronous()){
            try{video.beginFrame();}catch(RuntimeException e){fail(e);return;}
        }
        if(run==null) return;
        long now=System.nanoTime();
        run.lastFrame=now;
        if(run.writeFailed || run.video() && video.stopped()) {
            String reason=status; stopDrive(false); status=reason; return;
        }
        if(run.output.hdr && !supportsHdr()) {
            stopDrive(false);status="光影已切换，定时拍摄结束";return;
        }
        var target=Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if(run.tiles!=null)run.tiles.drain(run.warmup==0);
        if(run.warmup>0) {run.warmup--;return;}
        if(run.tiles!=null ? target.width!=run.tiles.renderW() || target.height!=run.tiles.renderH() : run.edge!=0 && Math.max(target.width,target.height)!=run.edge) {
            stopDrive(false);status="无法切换静帧分辨率";return;
        }
        if(run.width==0) {run.width=target.width;run.height=target.height;}
        if(run.width!=target.width || run.height!=target.height) {
            stopDrive(false);status="分辨率改变，定时拍摄结束";return;
        }
        int capacity=1;
        if(run.mode==TimedDrive.Mode.BURST) {
            long bytes=(long)run.width*run.height*(run.output.hdr?16:4);
            capacity=(int)Math.clamp((96L<<20)/Math.max(1,bytes),1,6);
        }
        if(PhotoWriter.backlog()>=capacity || pending || now<run.next || run.video()&&!video.ready()) return;
        if(owner.kit.remaining()==0) {stopDrive(false);status="胶卷已用完";return;}
        format=run.output;
        movieFrame=run.video();
        pending=true;
        deadline=now+5_000_000_000L;
        owner.mechanism.digitalRelease(owner.kit,run);
    }

    void toggleRecording() {
        if(run!=null) {stopDrive(true);return;}
        if (video.active()) {
            video.stop();
            if (movieFrame) cancelPending();
        } else if (owner.kit.stock()!=null) status = "请切换到数码机身录像";
        else if (owner.kit.log && !supportsHdr()) status = "Log 录像需要兼容 HDR 光影 · 可切换 MP4";
        else if (!pending && !writing() && !LogRecorder.finishing) {
            video.start(owner,false,clair.gpuBase());
        }
    }

    boolean request(Format requested) {
        if(owner.kit.needsWind()){status="按 V 过片上弦";return false;}
        if(run!=null) {status="定时拍摄中";return false;}
        if (video.active() || LogRecorder.finishing) { status = "请先完成录制"; return false; }
        if (pending || writing()) return false;
        if (owner.kit.remaining()==0) { status=owner.kit.body==CameraKit.Body.INSTANT?"相纸已用完，按 X 后 R 换相纸":"胶卷已用完，按 X 后 R 换卷"; return false; }
        if (owner.kit.stock()!=null && requested!=Format.PNG) { status="胶片机仅支持 PNG 直出"; return false; }
        if (requested.hdr && !supportsHdr()) { status = "此光影暂无 HDR 配置，请选择 PNG"; return false; }
        format = requested;
        pending = true;
        deadline = System.nanoTime() + 5_000_000_000L;
        status = "正在采集…";
        owner.mechanism.digitalRelease(owner.kit,null);
        return true;
    }

    private void cancelPending() {
        owner.mechanism.digitalReturn();
        if (pending) status = "拍摄已取消";
        pending = false;
        movieFrame = false;
        hdr = null;
        lightAdded = false;
        if (afterBeams!=0) glDeleteTextures(afterBeams);
        afterBeams = 0;
    }

    void expire() {
        if(run!=null) {
            if(System.nanoTime()-run.lastFrame>5_000_000_000L) {stopDrive(false);status="未收到画面，定时拍摄结束";}
            return;
        }
        if(video.failed())toggleRecording();
        if(video.expired(System.nanoTime())) {
            toggleRecording();
            status = "未收到视频帧，已停止录制";
        }
        if (pending && System.nanoTime() > deadline) {
            cancelPending();
            status = "未收到游戏画面，请检查渲染环境";
        }
    }

    public void beforeToneMap(int mode, int count, int type, long offset) {
        if(run==null && !pending && video.due(true)) {
            movieFrame = pending = true;
            format = Format.EXR;
            deadline = System.nanoTime() + 5_000_000_000L;
        }
        boolean shutter=pending && format.hdr;
        if (!shutter && !clair.gpuBase()) return;
        if (!IrisReplay.compatiblePack()) return;
        try {
            int program = glGetInteger(GL_CURRENT_PROGRAM);
            int capture = glGetUniformLocation(program, "mcooCapture");
            if (capture < 0) {
                if (shutter) throw new IllegalStateException("Missing capture branch");
                return;
            }
            glUniform1f(glGetUniformLocation(program,"mcooScatter"),owner.session.optics.packScatter());
            iris.replay(this::acceptBase,capture,mode,count,type,offset);
        } catch (RuntimeException e) { fail(e); }
    }

    private void acceptBase(int replayTexture,int width,int height){
        if (clair.gpuBase()) {
            baseTexture=replayTexture;
            w=width; h=height;
            lightAdded=false;
        } else {
            glBindTexture(GL_TEXTURE_2D, replayTexture);
            read(Layer.BASE);
        }
    }
    void expose(FrameInput targets) {
        var view=owner;
        if (!pending || !format.hdr) return;
        if(hdr==null && baseTexture==0) {
            if(stacking()) {stopDrive(false);status="未收到 HDR 底图，长曝光已停止";}
            return;
        }
        try {
            if (clair.gpuBase()) {
                if(!stacking() && tiles()==null && !asyncLog()) hdr=linearBuffer();
                lightAdded=view.layers.combined!=0;
            }
            view.pass.expose(view,targets,hdr,w,h,afterBeams,movieFrame);
        } catch (RuntimeException e) { fail(e); }
    }

    public void finish() {
        if(run==null && !pending && video.due(false)) {
            pending=movieFrame=true;
            format=Format.PNG;
        }
        if (!pending) return;
        if(stacking()) {
            if(!run.ready) {
                if(run.samples==0) {stopDrive(false);status="未能开始长曝光";return;}
                hdr=null; lightAdded=false;
                if(afterBeams!=0) glDeleteTextures(afterBeams);
                afterBeams=0;
                return;
            }
            LOG.info("Capture: {} samples, {}",run.samples,run.stack!=TimedDrive.Stack.OFF?run.stack.title:run.trails?"lighten":"mean");
        }
        owner.mechanism.digitalReturn();
        var job=run;
        try { finishFrame(); }
        finally {
            if(job!=null && job==run) {
                job.complete(System.nanoTime());
                if(job.done()) {
                    run=null;
                    if(job.video())video.stop();
                }
            }
        }
    }

    float[] stackOutput(int width,int height) {
        if(!format.hdr) return null;
        if(hdr==null && tiles()==null) hdr=new float[width*height*3];
        return hdr;
    }

    boolean asyncLog(){return movieFrame && video.asynchronous() && video.log() && clair.gpuBase();}
    CameraCurve recordingCurve(){return video.curve();}
    void enqueueLog(int width,int height){video.enqueue(width,height);}
    private void finishFrame() {
        pending = false;
        if(asyncLog()){cancelPending();return;}
        if (format.hdr && hdr == null && (tiles()==null || baseTexture==0)) { if(run!=null) stopDrive(false); cancelPending(); status = "未找到 composite5 输入，已取消"; return; }
        if (movieFrame && video.log()) {
            try {
                video.submit(w, h, hdr);
            }
            catch (Exception e) { fail(e); }
            finally { cancelPending(); }
            return;
        }
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            if (!format.print) {
                try{save(w,h,null,w,h,hdr,lightAdded);}finally{cancelPending();}
                return;
            }
            var texture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
            if (!(texture instanceof GlTexture gl)) throw new IllegalStateException("OpenGL required");
            var view=owner;
            int textureId=gl.glId();
            if(!view.kit.digital() && !movieFrame){
                textureId=view.pass.analogImage;
                if(textureId==0)throw new IllegalStateException("No film exposure target");
            }
            glBindTexture(GL_TEXTURE_2D,textureId);read(Layer.PNG);
        } catch (RuntimeException e) { fail(e); }
        finally { glBindTexture(GL_TEXTURE_2D, bound); cancelPending(); }
    }

    private float[] linearBuffer(){return movieFrame?video.linearBuffer(w*h*3):new float[w*h*3];}

    private void read(Layer layer) {
        int width = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH);
        int height = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
        if (width <= 0 || height <= 0 || (long) width * height > 34_000_000L)
            throw new IllegalStateException("Invalid capture size: " + width + "x" + height);
        int pbo = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys = {GL_PACK_ALIGNMENT, GL_PACK_ROW_LENGTH, GL_PACK_SKIP_ROWS, GL_PACK_SKIP_PIXELS, GL_PACK_SWAP_BYTES};
        int[] saved = java.util.Arrays.stream(keys).map(k -> glGetInteger(k)).toArray();
        try {
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
            for (int k : keys) glPixelStorei(k, k == GL_PACK_ALIGNMENT ? 1 : 0);
            if (layer == Layer.LIGHT) {
                if (!wantsLight(width, height)) return;
                float[] light = new float[hdr.length];
                glGetTexImage(GL_TEXTURE_2D, 0, GL_RGB, GL_FLOAT, light);
                for (int i = 0; i < hdr.length; i++) hdr[i] += light[i];
                lightAdded = true;
            } else if (layer == Layer.BASE) {
                lightAdded = false;
                w = width; h = height;
                hdr = linearBuffer();
                glGetTexImage(GL_TEXTURE_2D, 0, GL_RGB, GL_FLOAT, hdr);
            } else {
                if(tiles()!=null) {
                    tiles().readPrint();save(width,height,null,w,h,null,lightAdded);return;
                }
                if(movieFrame && video.asynchronous()){video.enqueue(width,height);return;}
                if(owner.kit.body==CameraKit.Body.FILM && !movieFrame){
                    short[] layers=new short[width*height*4];
                    glGetTexImage(GL_TEXTURE_2D,0,GL_RGBA,GL_HALF_FLOAT,layers);
                    var latent=new LatentFrame(width,height,owner.sensorWidth(),owner.kit.remaining(),layers);
                    PhotoWriter.submit(owner,run,format,width,height,null,w,h,hdr,lightAdded,latent);
                    return;
                }
                int[] pixels = movieFrame?video.displayBuffer(width*height):new int[width*height];
                glGetTexImage(GL_TEXTURE_2D, 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
                if (movieFrame) {
                    video.submit(width,height,pixels);
                } else save(width, height, pixels, w, h, hdr, lightAdded);
            }
        } finally {
            for (int i = 0; i < keys.length; i++) glPixelStorei(keys[i], saved[i]);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo);
        }
    }

    private void save(int width, int height, int[] pixels, int exrW, int exrH, float[] data, boolean clair) {
        var tiles=tiles();
        if(tiles!=null) {
            if(!tiles.submit())return;
            PhotoWriter.submit(owner,run,format,tiles.width,tiles.height,tiles.print,tiles.width,tiles.height,tiles.raw,clair,null);
        } else PhotoWriter.submit(owner,run,format,width,height,pixels,exrW,exrH,data,clair,null);
    }
    void fail(Exception e) {
        if(run!=null) stopDrive(false);
        if (video.active()) toggleRecording();
        cancelPending();
        status = "拍摄失败，请查看 latest.log";
        LOG.error("Photo capture failed", e);
    }
}
