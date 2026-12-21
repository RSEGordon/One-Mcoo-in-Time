package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import static org.lwjgl.opengl.GL33C.*;

public final class Capture {
    private static final String PACK = "ComplementaryUnbound_r5.10.1 + EuphoriaPatches_1.11.6";
    private static final java.util.Map<String,String> PROFILES=java.util.Map.of(
            PACK,"EUPHORIA 1.11.6","ComplementaryUnbound_r5.10.1.zip","UNBOUND 5.10.1",
            "ComplementaryUnbound_r5.10.zip","UNBOUND 5.10","ComplementaryUnbound_r5.9.3.zip","UNBOUND 5.9.3");
    private static final boolean IRIS=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris");
    public static boolean shaders(){return IRIS && IrisApi.getInstance().isShaderPackInUse();}
    // Iris selects the pack before constructing the pipeline. isShaderPackInUse is still false then.
    static String profileId(){return IRIS?PROFILES.getOrDefault(String.valueOf(Iris.getCurrentPackName()),""):"";}
    private static boolean compatiblePack() {return !profileId().isEmpty();}
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("OneMcooInTime");
    static volatile String status = "照片保存至 screenshots/OneMcooInTime";
    private static final java.util.concurrent.atomic.AtomicInteger queued=new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.ExecutorService writer=new java.util.concurrent.ThreadPoolExecutor(
            0,1,1,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.LinkedBlockingQueue<>(),
            Thread.ofPlatform().name("One Mcoo photo writer").factory());
    private static boolean writing() {return queued.get()>0;}
    static boolean busy(){return writing() || pending || run!=null;}
    static java.nio.file.Path albumRoot(){return Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots/OneMcooInTime");}
    private static volatile boolean recovered;
    static void rewind(){
        var kit=CameraKit.INSTANCE;
        if(busy() || kit.body!=CameraKit.Body.FILM || !kit.locked() || kit.remaining()==0)return;
        var stock=kit.film;var gate=kit.gate;var root=albumRoot();
        queued.incrementAndGet();status="正在收卷…";
        writer.execute(()->{
            try{status=FilmRoll.rewind(root,kit,stock,gate);}
            catch(Exception e){recovered=false;status="收卷失败，检查磁盘后重开相机";LOG.error("Rewind failed",e);}
            finally{queued.decrementAndGet();}
        });
    }
    static void recoverRolls(){
        if(recovered || writing())return;
        try {FilmRoll.recover(albumRoot(),CameraKit.INSTANCE);recovered=true;}
        catch(java.io.IOException|IllegalArgumentException e){LOG.error("Film recovery failed",e);status="胶卷恢复失败，请检查存储空间";}
    }
    enum Format {
        PNG("PNG",false,true), JPEG("JPEG",false,true), DNG("DNG+PNG",true,true),
        EXR("EXR+PNG",true,true), BOTH("DNG+EXR+PNG",true,true),
        DNG_ONLY("DNG",true,false), EXR_ONLY("EXR",true,false);
        final String label;
        final boolean hdr, print;
        Format(String label,boolean hdr,boolean print) { this.label=label;this.hdr=hdr;this.print=print; }
    }
    private static Format format;
    private static boolean pending;
    private static long deadline;
    private static float[] hdr;
    private static int w, h;
    private static Runnable disconnect;
    private static boolean layered;
    private static int baseTexture, replayTexture, replayFbo, replayWidth, replayHeight;
    private static boolean lightAdded;
    private static int afterBeams;
    private static LogRecorder recorder;
    private static TimedDrive.Run run;
    private static boolean movieFrame;
    private static long lastMovieFrame;
    private enum Layer { BASE, LIGHT, PNG }

    static void connectClair() {
        if (disconnect != null) return;
        try {
            Class.forName("dev.mcoo.irisaddon.ClairHdrApiV2");
            disconnect = ClairBridgeV2.connect();
            if (disconnect!=null) {
                layered=true;
                LOG.info("Clair HDR v2: native light layers");
                return;
            }
        } catch (ClassNotFoundException absent) {
            // Try the 3.2 interface below. Never register both consumers.
        } catch (LinkageError | RuntimeException e) {
            LOG.warn("Clair v2 unavailable; checking v1",e);
        }
        try {
            Class.forName("dev.mcoo.irisaddon.ClairHdrApi");
            disconnect = ClairBridge.connect();
        } catch (ClassNotFoundException absent) {
            // Older Clair and installations without Clair can still capture the Iris base.
        } catch (LinkageError | RuntimeException e) {
            LOG.warn("Clair HDR unavailable; using Iris base", e);
        }
    }

    static void closeCamera() {
        if(run!=null) stopDrive(false);
        if (recorder != null) toggleRecording();
        cancelPending();
        if (disconnect != null) disconnect.run();
        disconnect = null;
        layered=false;
        releaseBase();
        if(replayTexture!=0) glDeleteTextures(replayTexture);
        if(replayFbo!=0) glDeleteFramebuffers(replayFbo);
        replayTexture=replayFbo=replayWidth=replayHeight=0;
    }

    static boolean wantsLight(int width, int height) {
        return pending && format.hdr && hdr != null && !lightAdded && width == w && height == h;
    }

    static void addLight(int texture) {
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

    static String profile() {
        if (!shaders()) return "OPENGL  /  PNG · JPEG · MP4";
        if (!compatiblePack()) return "IRIS  /  PNG · JPEG · MP4";
        return "IRIS  /  "+profileId() + (disconnect == null ? "  /  PRE-TONEMAP" : layered ? "  +  CLAIR HDR v2" : "  +  CLAIR HDR v1");
    }

    static boolean supportsHdr() {
        return shaders() && compatiblePack();
    }

    static boolean hasClair() { return disconnect != null; }
    static boolean layered() { return layered; }
    static int base(int width,int height) { return w==width && h==height ? baseTexture : 0; }
    // Only our own replay allocation is reused. Its contents are valid for a single frame.
    public static void releaseBase() { baseTexture=0; }

    static String recordingLabel() { return recorder == null || recorder.lapse ? null : recorder.label(); }
    static TimedDrive.Run drive() { return run; }
    static TileFrame tiles() {return run==null?null:run.tiles;}
    public static org.joml.Matrix4f projection(org.joml.Matrix4f original) {
        var view=Viewfinder.active();
        if(view!=null && view.shiftLens()) {
            original=new org.joml.Matrix4f().translation(-2*view.shiftU(),-2*view.shiftV(),0).mul(original);
        }
        return tiles()==null?original:tiles().projection(original);
    }
    public static int renderSize(int width,int height,boolean horizontal) {
        int original=horizontal?width:height;
        if(run==null || run.edge==0 || width<=0 || height<=0) return original;
        if(run.tiles!=null)return horizontal?run.tiles.renderW():run.tiles.renderH();
        return Math.max(2,2*(int)Math.round(original*.5*run.edge/Math.max(width,height)));
    }
    static boolean stacking() { return run!=null && pending && run.stacking(); }
    static boolean stillSample() {return pending && !movieFrame;}
    static boolean exposing(){return pending && !movieFrame && run==null;}

    static boolean startDrive(Viewfinder view,boolean lapse) {
        if(run!=null || recorder!=null || pending || writing() || LogRecorder.finishing) {
            status="相机忙，请稍后再试"; return false;
        }
        var kit=CameraKit.INSTANCE;
        if(kit.needsWind()){status="按 V 过片上弦";return false;}
        var job=new TimedDrive.Run(view,lapse,System.nanoTime());
        if(job.stack!=TimedDrive.Stack.OFF) {
            if(job.tiles!=null || job.duration!=0 || view.playing!=0) {status="包围与合成需要固定机位、普通快门和 4K 以内分辨率";return false;}
            if(job.stack.focus() && job.lockedPlane<=0) {status="请先对焦确定中心距离";return false;}
        }
        if(job.tiles!=null) {
            if(kit.lens==CameraKit.Lens.FISH){status="鱼眼需要完整画面，请选择 4K 或窗口原生";return false;}
            long pixels=(long)job.tiles.width*job.tiles.height;
            if(pixels>34_000_000L) {status="8K 请使用 16:9 或更宽的窗口";return false;}
            if(job.duration!=0 || view.playing!=0) {status="8K 需要固定机位和快于 1/60 秒的快门";return false;}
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
        if(job.video()) recorder=new LogRecorder(kit.log,kit.fps,true);
        run=job;
        status="正在定时拍摄…";
        return true;
    }

    static void stopDrive(boolean saveBulb) {
        if(run==null) return;
        if(saveBulb && run.bulb) { run.endBulb=true; return; }
        if(saveBulb && run.mode==TimedDrive.Mode.BURST && (run.completed==0 || pending)) {run.released=true;return;}
        var job=run;
        run=null;
        if(job.tiles!=null)job.tiles.close();
        cancelPending();
        if(job.video()) {
            recorder.stop(); recorder=null;
        } else if(!writing()) status=job.tiles!=null || job.completed==0?"拍摄已取消":job.mode.label+"结束 · "+job.completed+" 张";
    }

    static void beginFrame() {
        if(run==null) return;
        long now=System.nanoTime();
        run.lastFrame=now;
        if(run.writeFailed || run.video() && recorder.stopped()) {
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
        if(queued.get()>=capacity || pending || now<run.next || run.video()&&!recorder.ready()) return;
        if(CameraKit.INSTANCE.remaining()==0) {stopDrive(false);status="胶卷已用完";return;}
        format=run.output;
        movieFrame=run.video();
        pending=true;
        deadline=now+5_000_000_000L;
    }

    static void toggleRecording() {
        if(run!=null) {stopDrive(true);return;}
        if (recorder != null) {
            recorder.stop();
            recorder = null;
            if (movieFrame) cancelPending();
        } else if (CameraKit.INSTANCE.stock()!=null) status = "请切换到数码机身录像";
        else if (CameraKit.INSTANCE.log && !supportsHdr()) status = "当前光影暂无 S-Log3 配置";
        else if (!pending && !writing() && !LogRecorder.finishing) {
            recorder = new LogRecorder(CameraKit.INSTANCE.log,CameraKit.INSTANCE.fps,false);
            lastMovieFrame = System.nanoTime();
            status = (recorder.log?"S-Log3 / ":"MP4 / ")+recorder.fps+" fps";
        }
    }

    static boolean request(Format requested) {
        if(CameraKit.INSTANCE.needsWind()){status="按 V 过片上弦";return false;}
        if(run!=null) {status="定时拍摄中";return false;}
        if (recorder != null || LogRecorder.finishing) { status = "请先完成录制"; return false; }
        if (pending || writing()) return false;
        if (CameraKit.INSTANCE.remaining()==0) { status=CameraKit.INSTANCE.body==CameraKit.Body.INSTANT?"相纸已用完，按 X 后 R 换相纸":"胶卷已用完，按 X 后 R 换卷"; return false; }
        if (CameraKit.INSTANCE.stock()!=null && requested!=Format.PNG) { status="胶片机仅支持 PNG 直出"; return false; }
        if (requested.hdr && !supportsHdr()) { status = "此光影暂无 HDR 配置，请选择 PNG"; return false; }
        format = requested;
        pending = true;
        deadline = System.nanoTime() + 5_000_000_000L;
        status = "正在采集…";
        return true;
    }

    private static void cancelPending() {
        if (pending) status = "拍摄已取消";
        pending = false;
        movieFrame = false;
        hdr = null;
        lightAdded = false;
        if (afterBeams!=0) glDeleteTextures(afterBeams);
        afterBeams = 0;
    }

    static void expire() {
        if(run!=null) {
            if(System.nanoTime()-run.lastFrame>5_000_000_000L) {stopDrive(false);status="未收到画面，定时拍摄结束";}
            return;
        }
        if (recorder != null && (recorder.stopped() || (recorder.log && !supportsHdr()))) toggleRecording();
        if (recorder != null && System.nanoTime() - lastMovieFrame > 5_000_000_000L) {
            toggleRecording();
            status = "未收到视频帧，已停止录制";
        }
        if (pending && System.nanoTime() > deadline) {
            cancelPending();
            status = "未收到游戏画面，请检查渲染环境";
        }
    }

    public static String prepare(String source) {
        if (!compatiblePack()) return source;
        var main = java.util.regex.Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{").matcher(source);
        // Iris has already preprocessed the pack. With Bloom Fog disabled the initial
        // colortex0 sample needs no inverse gain; never guess if the fog code changes.
        String marker = source.contains("GetBloomFog")
                ? "color\\s*/=\\s*GetBloomFog\\s*\\(\\s*lViewPos\\s*\\)\\s*;"
                : "vec3\\s+color\\s*=\\s*texture2D\\s*\\(\\s*colortex0\\s*,\\s*texCoord\\s*\\)\\s*\\.rgb\\s*;";
        var point = java.util.regex.Pattern.compile(marker).matcher(source);
        if (!main.find() || !point.find(main.end())) {
            LOG.warn("Unrecognized composite5: EXR capture unavailable");
            return source;
        }
        int end = point.end();
        var bloom = java.util.regex.Pattern.compile("DoBloom\\s*\\(\\s*color\\s*,\\s*texCoord\\s*,\\s*dither\\s*,\\s*lViewPos\\s*\\)\\s*;").matcher(source);
        String capture = "\nif (mcooCapture) { gl_FragData[0] = vec4(color, 1.0); return; }\n";
        if (bloom.find(end)) {
            // Retain the pack's attenuation of bright cores; scale only positive
            // spill, after the depth-dependent fog gain has already been removed.
            capture = "\nvec3 mcooBeforeBloom = color;\n" + source.substring(end,bloom.end()) + """

                    if (mcooCapture) {
                        vec3 spill = max(color - mcooBeforeBloom, vec3(0.0));
                        gl_FragData[0] = vec4(color - spill * (1.0 - mcooScatter), 1.0);
                        return;
                    }
                    """;
            end=bloom.end();
        }
        return source.substring(0, main.start()) + "uniform bool mcooCapture;\nuniform float mcooScatter;\n"
                + source.substring(main.start(),point.end()) + capture + source.substring(end);
    }

    public static void beforeToneMap(int mode, int count, int type, long offset) {
        if (run==null && recorder != null && recorder.log && !pending && recorder.ready() && supportsHdr()) {
            movieFrame = pending = true;
            format = Format.EXR;
            deadline = System.nanoTime() + 5_000_000_000L;
        }
        boolean shutter=pending && format.hdr;
        if (!shutter && (!layered || Viewfinder.active()==null)) return;
        if (!compatiblePack()) return;
        try {
            int program = glGetInteger(GL_CURRENT_PROGRAM);
            int capture = glGetUniformLocation(program, "mcooCapture");
            if (capture < 0) {
                if (shutter) throw new IllegalStateException("Missing capture branch");
                return;
            }
            var view=Viewfinder.active();
            if (view!=null) glUniform1f(glGetUniformLocation(program,"mcooScatter"),view.optics.packScatter());
            replay(capture, mode, count, type, offset);
        } catch (RuntimeException e) { fail(e); }
    }

    // Replay for a shutter or layered viewfinder into a private float target. Restore the sampler
    // binding before drawing, then restore the normal branch before Iris draws.
    private static void replay(int capture, int mode, int count, int type, long offset) {
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        int width = viewport[2], height = viewport[3];
        if (viewport[0] != 0 || viewport[1] != 0 || width <= 0 || height <= 0 || (long) width * height > 34_000_000L)
            throw new IllegalStateException("Unsupported composite viewport");
        int target = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        if (replayFbo==0) replayFbo=glGenFramebuffers();
        if (replayTexture==0) replayTexture=glGenTextures();
        try {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, replayFbo);
            if(width!=replayWidth || height!=replayHeight) {
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                glBindTexture(GL_TEXTURE_2D, replayTexture);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, width, height, 0, GL_RGBA, GL_FLOAT, 0L);
                glBindTexture(GL_TEXTURE_2D, bound);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, replayTexture, 0);
                if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("Incomplete capture framebuffer");
                replayWidth=width;
                replayHeight=height;
            }
            glUniform1i(capture, 1);
            glDrawElements(mode, count, type, offset);
            if (layered) {
                baseTexture=replayTexture;
                w=width; h=height;
                lightAdded=false;
            } else {
                glBindTexture(GL_TEXTURE_2D, replayTexture);
                read(Layer.BASE);
            }
        } finally {
            glUniform1i(capture, 0);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);
            glBindTexture(GL_TEXTURE_2D, bound);
        }
    }

    public static void expose(Viewfinder view, FrameInput targets) {
        if (!pending || !format.hdr) return;
        if(hdr==null && baseTexture==0) {
            if(stacking()) {stopDrive(false);status="未收到 HDR 底图，长曝光已停止";}
            return;
        }
        try {
            if (view == null) throw new IllegalStateException("Camera removed before exposure");
            if (layered) {
                if(!stacking() && tiles()==null) hdr=linearBuffer();
                lightAdded=view.layers.combined!=0;
            }
            view.pass.expose(view,targets,hdr,w,h,afterBeams,movieFrame);
        } catch (RuntimeException e) { fail(e); }
    }

    public static void finish() {
        if (run==null && recorder!=null && !recorder.log && !pending && recorder.ready()) {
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
        var job=run;
        try { finishFrame(); }
        finally {
            if(job!=null && job==run) {
                job.complete(System.nanoTime());
                if(job.done()) {
                    run=null;
                    if(job.video()) {recorder.stop();recorder=null;}
                }
            }
        }
    }

    static float[] stackOutput(int width,int height) {
        if(!format.hdr) return null;
        if(hdr==null && tiles()==null) hdr=new float[width*height*3];
        return hdr;
    }

    private static void finishFrame() {
        pending = false;
        if (format.hdr && hdr == null && (tiles()==null || baseTexture==0)) { if(run!=null) stopDrive(false); cancelPending(); status = "未找到 composite5 输入，已取消"; return; }
        if (movieFrame && recorder.log) {
            try {
                recorder.submit(w, h, hdr);
                lastMovieFrame = System.nanoTime();
            }
            catch (Exception e) { fail(e); }
            finally { cancelPending(); }
            return;
        }
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            if (!format.print) { save(w,h,null,w,h,hdr,lightAdded); return; }
            var texture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
            if (!(texture instanceof GlTexture gl)) throw new IllegalStateException("OpenGL required");
            var view=Viewfinder.active();
            int textureId=gl.glId();
            if(view!=null && view.kit.body==CameraKit.Body.FILM){
                textureId=view.pass.exposedFilm;
                if(textureId==0)throw new IllegalStateException("No film exposure target");
            }
            glBindTexture(GL_TEXTURE_2D,textureId);read(Layer.PNG);
        } catch (RuntimeException e) { fail(e); }
        finally { glBindTexture(GL_TEXTURE_2D, bound); cancelPending(); }
    }

    private static float[] linearBuffer(){return movieFrame?recorder.linearBuffer(w*h*3):new float[w*h*3];}

    private static void read(Layer layer) {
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
                int[] pixels = movieFrame?recorder.displayBuffer(width*height):new int[width*height];
                glGetTexImage(GL_TEXTURE_2D, 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
                if (movieFrame) {
                    recorder.submit(width,height,pixels);
                    lastMovieFrame=System.nanoTime();
                } else save(width, height, pixels, w, h, hdr, lightAdded);
            }
        } finally {
            for (int i = 0; i < keys.length; i++) glPixelStorei(keys[i], saved[i]);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo);
        }
    }

    private static void save(int width, int height, int[] pixels, int exrW, int exrH, float[] data, boolean clair) {
        var tiles=tiles();
        if(tiles!=null) {
            if(!tiles.submit())return;
            writeFrame(tiles.width,tiles.height,tiles.print,tiles.width,tiles.height,tiles.raw,clair);
        } else writeFrame(width,height,pixels,exrW,exrH,data,clair);
    }
    private static void writeFrame(int width, int height, int[] pixels, int exrW, int exrH, float[] data, boolean clair) {
        var root=albumRoot();
        var job=run;
        boolean series=job!=null && job.folder!=null;
        var dir=series?root.resolve(job.folder):root;
        var shot = LocalDateTime.now();
        var name = series?String.format(java.util.Locale.ROOT,"%06d",job.completed+1):shot.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        var output = format;
        var printer=series?null:PhotoMap.automatic();
        var stock = CameraKit.INSTANCE.stock();
        var gate=CameraKit.INSTANCE.loadedGate();
        var view=Viewfinder.active();
        var metadata=Shot.from(view,shot,job);
        var imprint=InstantPrint.imprint(CameraKit.INSTANCE,shot);
        double ratio=stock==null && view!=null?view.photoRatio(width,height):0;
        int scale=job==null?1:job.scale;
        queued.incrementAndGet();
        status = "正在写入…";
        writer.execute(() -> {
            try {
                Files.createDirectories(dir);
                BufferedImage mapPhoto=null;
                if (pixels!=null) {
                    var frame=StillFrame.of(width,height,ratio,scale);
                    int cw=frame.width(),ch=frame.height();
                    var image = new BufferedImage(cw,ch,BufferedImage.TYPE_INT_RGB);
                    image.setRGB(0,0,cw,ch,frame.resolve(pixels),cw*(ch-1),-cw);
                    String ext=output==Format.JPEG?"jpg":"png";
                    var print=CameraKit.print(image,stock,gate,imprint);
                    if(stock!=null && stock.medium!=CameraKit.Medium.PAPER){
                        status=FilmRoll.write(root,CameraKit.INSTANCE,stock,gate,name,metadata,print);return;
                    }
                    try (var out = Files.newOutputStream(dir.resolve(name + "."+ext), StandardOpenOption.CREATE_NEW)) {
                        metadata.print(print,ext,out);
                    }
                    if(stock!=null && stock.medium==CameraKit.Medium.PAPER){InstantPrint.present(print,stock.name);Mechanism.eject();}
                    if(printer!=null)mapPhoto=print;
                }
                CameraKit.INSTANCE.expose(stock,gate);
                if (data != null) {
                    var frame=StillFrame.of(exrW,exrH,ratio,scale);
                    float[] rgb=frame.resolve(data);
                    if (output == Format.EXR || output == Format.EXR_ONLY || output == Format.BOTH)
                        Exr.write(dir.resolve(name + ".exr"),frame.width(),frame.height(),rgb,metadata.caption());
                    if (output == Format.DNG || output == Format.DNG_ONLY || output == Format.BOTH)
                        Dng.write(dir.resolve(name + ".dng"),frame.width(),frame.height(),rgb,metadata);
                    float peak = 0;
                    for (float v : data) if (Float.isFinite(v)) peak = Math.max(peak, v);
                    LOG.info("{} {} RGB peak: {}, Clair HDR: {}", name, output, peak, clair);
                }
                status = "已保存 " + (series?job.folder+"/":"") + name + (clair ? " · Clair HDR" : "");
                if(mapPhoto!=null){
                    var image=mapPhoto;
                    Minecraft.getInstance().execute(()->{
                        if(printer==PhotoMap.automatic())PhotoMap.send(printer,image,message->status=message);
                    });
                }
            } catch (Exception e) {
                if(stock!=null)recovered=false;
                status = "写入失败，请查看 latest.log";
                if(job!=null) job.writeFailed=true;
                LOG.error("Photo write failed", e);
            }
            finally { queued.decrementAndGet(); }
        });
    }

    static void fail(Exception e) {
        if(run!=null) stopDrive(false);
        if (recorder != null) toggleRecording();
        cancelPending();
        status = "拍摄失败，请查看 latest.log";
        LOG.error("Photo capture failed", e);
    }
}
