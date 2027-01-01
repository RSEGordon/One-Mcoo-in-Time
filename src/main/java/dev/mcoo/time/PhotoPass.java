package dev.mcoo.time;

import static dev.mcoo.time.render.ShaderSource.*;
import static dev.mcoo.time.render.GpuPrograms.*;
import dev.mcoo.time.render.MistPass;
import dev.mcoo.time.render.DepthLayers;
import dev.mcoo.time.render.RenderState;
import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL33C.*;

/** Shared lens model. The sensor path exits before display grading, film and the creative LUT. */
final class PhotoPass {
    private final CapturePipeline capture;
    PhotoPass(CapturePipeline capture){this.capture=capture;}
    private int program, scatter, vao, fbo, copy, glow, lutTexture, width, height;
    private int phoneFbo, copyWidth, copyHeight;
    private int merge, sensor, linear, separate;
    private final DepthLayers depthLayers=new DepthLayers();
    private CubeLut uploaded;
    private boolean failed;
    private int accumulation,instant,reference;
    boolean stackDrawn,rawGuide;
    boolean focusPending;
    private int probe, focusTexture, magnifier;
    private int flashProgram,flashLens,flashScene,flashLayer;
    private final MistPass mist=new MistPass();
    private final VideoLogPass logPass=new VideoLogPass();
    boolean flashed;
    private void init() {
        probe=screenProgram(PROBE);
        magnifier=screenProgram(ASSIST);
        focusTexture=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,focusTexture);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,1,1,0,GL_RED,GL_FLOAT,0L);
        separate=screenProgram(SEPARATE);
        merge=screenProgram(MERGE);
        program=screenProgram(FRAGMENT);
        scatter=link(PEAKS,SPRITES,LIGHTS);
        vao = glGenVertexArrays();
        glow = glGenTextures();
        lutTexture = glGenTextures();
    }

    // An optical finder can skip the lens pass. Its phone preview still needs the scratch image.
    private void ensureCopy(int w,int h) {
        if(copy!=0 && copyWidth==w && copyHeight==h)return;
        int texture=glGetInteger(GL_TEXTURE_BINDING_2D), unpack=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        try {
            if(fbo==0)fbo=glGenFramebuffers();
            if(copy==0)copy=glGenTextures();
            glBindTexture(GL_TEXTURE_2D,copy);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
            copyWidth=w;
            copyHeight=h;
        } finally {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);
            glBindTexture(GL_TEXTURE_2D,texture);
        }
    }

    private int uniform(String name) { return glGetUniformLocation(program, name); }

    private void opticalUniforms(int id, Viewfinder view, int depth, org.joml.Matrix4fc projection, boolean raw) {
        var lens = view.session.optics;
        glUseProgram(id);
        glUniform1i(glGetUniformLocation(id,"reverseDepth"),reverseDepth?1:0);
        glUniform1i(glGetUniformLocation(id,"distantMap"),10);
        glUniform3f(glGetUniformLocation(id,"distantProjection"),DistantDepth.a,DistantDepth.texture==0?0:DistantDepth.b,DistantDepth.zeroToOne?1:0);
        var tile=capture.tiles();
        if(tile==null) glUniform4f(glGetUniformLocation(id,"tile"),1,1,0,0);
        else glUniform4f(glGetUniformLocation(id,"tile"),tile.sx(),tile.sy(),tile.ox(),tile.oy());
        glUniform1i(glGetUniformLocation(id,"sensorPath"),raw?1:0);
        glUniform1i(glGetUniformLocation(id,"scene"),0);
        // Complementary's private HDR replay stores its foliage material mask in alpha.
        // The sampler is harmless for other passes and packs because it is only enabled
        // when CapturePipeline reports a compatible replay texture.
        glUniform1i(glGetUniformLocation(id,"nirScene"),14);
        glUniform1i(glGetUniformLocation(id,"nirMaskAvailable"),capture.nirProxy()?1:0);
        glUniform1i(glGetUniformLocation(id,"depthMap"),1);
        glUniform1i(glGetUniformLocation(id,"emitterDepth"),7);
        glUniform1i(glGetUniformLocation(id,"hasEmitters"),view.layers.depth!=0?1:0);
        glUniform1f(glGetUniformLocation(id,"lens"),view.mm());
        glUniform1f(glGetUniformLocation(id,"maxAperture"),view.maxAperture());
        glUniform1f(glGetUniformLocation(id,"softness"),view.kit.digital()?view.kit.softness*.5f:0);
        glUniform1f(glGetUniformLocation(id,"catEye"),lens.cat*.1f);
        boolean separateLens=opticalFinder && (view.waist() || !view.stopDown);
        float pupil=separateLens?1:lens.pupilRatio(view);
        var glass=view.kit.lens;
        float coma=switch(glass){
            case NOCTURNE,TAK50,FD35,SWIRL -> .23f;
            case STREET,WIDE,BRASS85 -> .14f;
            default -> .035f;
        };
        float rings=switch(glass){
            case LUX28,LUX35,LUX50,NOX35,NOX50,NOX75 -> .095f;
            case TRAVEL,STANDARD -> .055f;
            default -> 0;
        };
        glUniform4f(glGetUniformLocation(id,"pupilProfile"),coma*pupil*pupil,rings*pupil,
                lens.sphere*.0025f*(1-pupil)*pupil,lens.coating*.5f);
        glUniform1i(glGetUniformLocation(id,"pipeLens"),glass==LensSpec.PIPE?1:0);
        glUniform1f(glGetUniformLocation(id,"purpleEdge"),glass==LensSpec.PURPLE?pupil*pupil:0);
        glUniform1f(glGetUniformLocation(id,"glassWarmth"),glass==LensSpec.TAK50?.09f:glass==LensSpec.FD35?.05f:0);
        double tilt=Math.toRadians(lens.tiltRotation),tx=view.tiltLens()?(float)Math.tan(Math.toRadians(.5*lens.tiltX)):0,ty=view.tiltLens()?(float)Math.tan(Math.toRadians(.5*lens.tiltY)):0;
        glUniform2f(glGetUniformLocation(id,"tiltSlope"),(float)(tx*Math.cos(tilt)-ty*Math.sin(tilt)),(float)(tx*Math.sin(tilt)+ty*Math.cos(tilt)));
        float contrast=glass.contax()?.26f:glass.super35()?.14f:0;
        glUniform1f(glGetUniformLocation(id,"microContrast"),contrast);
        glUniform1f(glGetUniformLocation(id,"veiling"),glass.veiling()*pupil*pupil);
        glUniform1i(glGetUniformLocation(id,"ninja"),glass.ninja()?1:0);
        glUniform1i(glGetUniformLocation(id,"neutralStreak"),glass==LensSpec.SATURN35?1:0);
        glUniform1f(glGetUniformLocation(id,"anamorphic"),glass.squeeze);
        glUniform1f(glGetUniformLocation(id,"ringRadius"),glass==LensSpec.MIRROR?.52f:0);
        glUniform1f(glGetUniformLocation(id,"bubble"),glass.bubble()?pupil:0);
        glUniform1f(glGetUniformLocation(id,"swirl"),glass.swirl()*pupil);
        glUniform1f(glGetUniformLocation(id,"fieldCurve"),glass.curvature()*pupil);
        glUniform1i(glGetUniformLocation(id,"fisheye"),glass==LensSpec.FISH?1:0);
        glUniform1f(glGetUniformLocation(id,"irisCurve"),lens.curve());
        glUniform1f(glGetUniformLocation(id,"longitudinal"),lens.axial*.1f*pupil);
        glUniform1f(glGetUniformLocation(id,"spherical"),lens.sphere*.1f*pupil*pupil);
        glUniform1f(glGetUniformLocation(id,"distortion"),lens.warp(view));
        glUniform1f(glGetUniformLocation(id,"breathing"),lens.breath(view));
        glUniform1f(glGetUniformLocation(id,"sensorWidth"),view.sensorWidth());
        glUniform1f(glGetUniformLocation(id,"filmCurl"),analogExposure && view.film()?view.kit.ui.get("curl",0,0,5)*.02f:0);
        glUniform1f(glGetUniformLocation(id,"rowShift"),view.videoFraming() && view.cine.readout>0?view.cine.skew:0);
        var job=capture.drive();
        float focusPlane=view.kit.body==CameraKit.Body.INSTANT?CameraSession.INSTANT_FOCUS:
                job==null?view.session.af.plane:job.plane(view.session.af.plane);
        glUniform1f(glGetUniformLocation(id,"manualFocus"),focusPlane<=0?0:Math.max(lens.minimum(),focusPlane));
        glUniform1i(glGetUniformLocation(id,"blades"),lens.blades);
        glUniform2f(glGetUniformLocation(id,"focus"),view.session.af.x,view.session.af.y);
        glUniform1f(glGetUniformLocation(id,"aperture"),view.kit.action() || depth==0 || projection==null ? 0 : separateLens?view.maxAperture():view.aperture());
        if (projection != null) glUniform2f(glGetUniformLocation(id,"projection"),projection.m22(),projection.m32());
    }

    private void bindLut(CubeLut lut) {
        glActiveTexture(GL_TEXTURE3);
        glBindSampler(3,0);
        glBindTexture(GL_TEXTURE_3D,lutTexture);
        if (lut == null || lut == uploaded) return;
        int size = lut.size();
        int side = lut.volume() ? size : 1;
        if (size > glGetInteger(GL_MAX_3D_TEXTURE_SIZE) && lut.volume()) throw new IllegalArgumentException("3D LUT too large");
        // Long 1D curves are packed into rows to fit the GL 3D texture size limit.
        int row = lut.volume() ? size : Math.min(size,1024);
        int rows = lut.volume() ? side : (size+row-1)/row;
        float[] data = lut.data();
        if (!lut.volume() && row*rows!=size) data = java.util.Arrays.copyOf(data,row*rows*3);
        int[] keys={GL_UNPACK_ALIGNMENT,GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SKIP_ROWS,
                GL_UNPACK_SKIP_IMAGES,GL_UNPACK_IMAGE_HEIGHT,GL_UNPACK_SWAP_BYTES};
        int[] old = java.util.Arrays.stream(keys).map(k -> glGetInteger(k)).toArray();
        try {
            for (int k : keys) glPixelStorei(k,k==GL_UNPACK_ALIGNMENT ? 1 : 0);
            glTexImage3D(GL_TEXTURE_3D,0,GL_RGB16F,row,rows,side,0,GL_RGB,GL_FLOAT,data);
        } finally { for (int i=0;i<keys.length;i++) glPixelStorei(keys[i],old[i]); }
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_R,GL_CLAMP_TO_EDGE);
        uploaded = lut;
    }

    private record RawExposure(float[] rgb, int before, boolean movie) {}

    void expose(Viewfinder v, FrameInput targets, float[] rgb, int w, int h, int before, boolean movie) {
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (w!=main.width || h!=main.height) throw new IllegalStateException("HDR and main resolution mismatch");
        render(v,targets,new RawExposure(rgb,before,movie),false);
    }

    private boolean analogExposure,opticalFinder;
    int analogImage;
    private final FilmHeat filmHeat=new FilmHeat();
    private final BeamTrack beamTrack=new BeamTrack();
    private boolean illuminated;
    private void filmLaser(Viewfinder view,boolean stack){
        var beams=view.laserDamage.traceAll(view);
        var job=capture.drive();
        float seconds=stack && job.duration!=0?(job.previous-job.opened)*1e-9f:(float)(1/Math.max(1e-6,view.shutter()));
        float transmission=(float)Math.pow(2.8/Math.max(.7,view.aperture()),2);
        if(view.session.timing.nd!=TimedDrive.AUTO_ND)transmission*=(float)Math.pow(2,-view.session.timing.fixedNd());
        glUniform1f(uniform("filmSeconds"),seconds);
        glUniform1f(uniform("beamTime"),stack && job.duration!=0?(job.bulbGain?1:job.duration>0?job.duration*1e-9f:seconds):seconds);
        glUniform1f(uniform("reciprocity"),(float)Math.pow(Math.max(1,seconds),-view.kit.stock().loss));
        illuminated=!beams.isEmpty();
        boolean timed=stack && job.duration!=0;
        if(!timed || job.samples==1)beamTrack.clear();
        glUniform1i(uniform("beamCount"),beams.size());
        for(int i=0;i<beams.size();i++){
            var hit=beams.get(i);
            var segment=beamTrack.sample(hit,timed?job.previous:0);
            var start=segment.start();
            var end=segment.end();
            int rgb=hit.rgb();
            glUniform3f(uniform("beamRGB["+i+"]"),(rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f);
            glUniform1f(uniform("beamPower["+i+"]"),hit.power()*transmission);
            // Clip the last segment to the shutter closing time within this render interval.
            float fraction=stack && job.duration!=0 && job.samples>1?job.shutterFraction:1;
            glUniform4f(uniform("beamPath["+i+"]"),start.u(),start.v(),
                    start.u()+fraction*(end.u()-start.u()),start.v()+fraction*(end.v()-start.v()));
        }
        beamTrack.retain(beams);
    }
    void render(Viewfinder v, FrameInput targets) {
        if(v.kit.digital()){render(v,targets,null,false);return;}
        analogImage=0;
        try {
            if(capture.stillSample()) {
                analogExposure=true;
                render(v,targets,null,false);
                analogExposure=false;
                if(!failed)analogImage=sensor;
            }
            // Direct finders see the original scene. Only the separate exposure target
            // receives photographic exposure, depth of field and emulsion response.
            if(!v.film() || v.kit.rangefinder())return;
            opticalFinder=true;
            render(v,targets,null,false);
        } finally {analogExposure=opticalFinder=false;}
    }
    void assist(Viewfinder v, FrameInput targets) { render(v,targets,null,true); }

    /** Reframe the display only, after photo/video readback. The main target can be smaller than the window. */
    void phonePreview(Viewfinder v,java.awt.Rectangle frame) {
        var mc=Minecraft.getInstance();
        var main=mc.gameRenderer.mainRenderTarget();
        var window=mc.getWindow();
        int w=main.width,h=main.height,ww=window.getWidth(),wh=window.getHeight();
        if(w<=0 || h<=0 || ww<=0 || wh<=0 || frame.isEmpty() || !(main.getColorTexture() instanceof GlTexture color))return;
        int left=(int)Math.round(frame.x*(double)w/ww), right=(int)Math.round((frame.x+frame.width)*(double)w/ww);
        int top=h-(int)Math.round(frame.y*(double)h/wh), bottom=h-(int)Math.round((frame.y+frame.height)*(double)h/wh);
        int dw=right-left,dh=top-bottom;
        if(dw<=0 || dh<=0 || dw>w || dh>h)return;
        int x,y,cw,ch;
        if(capture.filming()){
            var video=capture.videoFrame(w,h);
            x=video.x(); y=h-video.y()-video.height(); cw=video.width(); ch=video.height();
        } else {
            var crop=StillFrame.of(w,h,v.cropRatio(),1);
            cw=crop.width(); ch=crop.height(); x=(w-cw)/2; y=(h-ch)/2;
        }
        if(x==left && y==bottom && cw==dw && ch==dh)return;
        ensureCopy(w,h);
        if(phoneFbo==0)phoneFbo=glGenFramebuffers();
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor=glIsEnabled(GL_SCISSOR_TEST),srgb=glIsEnabled(GL_FRAMEBUFFER_SRGB);
        try {
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_FRAMEBUFFER_SRGB);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,fbo);
            glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,color.glId(),0);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,phoneFbo);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,copy,0);
            // The source and destination usually overlap. Scale into scratch first, then copy back 1:1.
            glBlitFramebuffer(x,y,x+cw,y+ch,0,0,dw,dh,GL_COLOR_BUFFER_BIT,GL_LINEAR);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,phoneFbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo);
            glBlitFramebuffer(0,0,dw,dh,left,bottom,right,top,GL_COLOR_BUFFER_BIT,GL_NEAREST);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            if(scissor)glEnable(GL_SCISSOR_TEST);
            if(srgb)glEnable(GL_FRAMEBUFFER_SRGB);
        }
    }

    private void measure(Viewfinder v,int depth,org.joml.Matrix4fc projection,int restore) {
        int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        try {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
            for(int k:keys) glPixelStorei(k,k==GL_PACK_ALIGNMENT?1:0);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,focusTexture,0);
            glViewport(0,0,1,1);
            opticalUniforms(probe,v,depth,projection,false);
            glUniform4f(glGetUniformLocation(probe,"subjectBox"),v.session.af.frameW,v.session.af.frameH,v.session.af.expected,v.session.af.tolerance);
            glDrawArrays(GL_TRIANGLES,0,3);
            float[] result=new float[1];
            glReadPixels(0,0,1,1,GL_RED,GL_FLOAT,result);
            v.session.af.measured(result[0]);
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<keys.length;i++) glPixelStorei(keys[i],saved[i]);
            glViewport(0,0,width,height);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,restore,0);
        }
    }

    private boolean reverseDepth;
    private void illuminate(Viewfinder v,int depth,org.joml.Matrix4fc projection,boolean linearInput,int output){
        glActiveTexture(GL_TEXTURE0);
        int original=glGetInteger(GL_TEXTURE_BINDING_2D);
        if(flashProgram==0)flashProgram=screenProgram(FLASH);
        if(flashLens==0)flashLens=screenProgram(FLASH_LENS);
        if(flashScene==0)flashScene=allocateTexture(GL_RGBA16F);
        if(flashLayer==0){flashLayer=allocateTexture(GL_RGBA16F);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);}
        glBindTexture(GL_TEXTURE_2D,original);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,flashScene,0);
        opticalUniforms(flashProgram,v,depth,projection,linearInput);
        var lamp=v.flash;float energy=lamp.strength(v);
        glUniform3f(glGetUniformLocation(flashProgram,"energyRGB"),energy*lamp.red(),energy*lamp.green(),energy*lamp.blue());
        glUniform1f(glGetUniformLocation(flashProgram,"head"),lamp.head());
        glUniform4f(glGetUniformLocation(flashProgram,"cameraRay"),2/projection.m00(),2/projection.m11(),
                projection.m20()/projection.m00(),projection.m21()/projection.m11());
        glDrawArrays(GL_TRIANGLES,0,3);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,flashLayer,0);
        glBindTexture(GL_TEXTURE_2D,flashScene);glGenerateMipmap(GL_TEXTURE_2D);
        opticalUniforms(flashLens,v,depth,projection,true);
        glUniform1f(glGetUniformLocation(flashLens,"shade"),v.session.optics.shade(v));
        glUniform1f(glGetUniformLocation(flashLens,"softFilter"),v.session.optics.diffusion());
        glUniform1f(glGetUniformLocation(flashLens,"circle"),v.film() && v.kit.imageCircle?v.kit.lens.circle():0);
        glDrawArrays(GL_TRIANGLES,0,3);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
        glBindTexture(GL_TEXTURE_2D,original);
    }
    private void render(Viewfinder v, FrameInput targets, RawExposure exposure,boolean aid) {
        boolean raw = exposure != null;
        boolean stacking=!aid && !opticalFinder && capture.stacking();
        if (failed) {
            if (raw) throw new IllegalStateException("Lens unavailable");
            return;
        }
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getColorTexture() instanceof GlTexture color)) throw new IllegalStateException("OpenGL required");
        int nativeInput=aid?0:v.layers.combined!=0?v.layers.combined:capture.base(main.width,main.height);
        boolean linearInput=raw || nativeInput!=0;
        var projection=targets.projection();
        int depth=targets.depth();
        reverseDepth=targets.vanilla() && projection!=null && projection.m32()>0;
        try(var state=new RenderState()) {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            if (program == 0) init();
            ensureCopy(main.width,main.height);
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color.glId(), 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Invalid viewfinder target");
            glBindSampler(0, 0);
            glBindTexture(GL_TEXTURE_2D, copy);
            // The assist pass copies only level zero. HDR preview may never generate mips on copy.
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,aid?GL_LINEAR:GL_LINEAR_MIPMAP_LINEAR);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            if (main.width != width || main.height != height) {
                releaseSensor();
                depthLayers.close();
                width = main.width;
                height = main.height;
                glBindTexture(GL_TEXTURE_2D,glow);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_FLOAT,0L);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
                glBindTexture(GL_TEXTURE_2D,copy);
            }
            glViewport(0,0,width,height);
            glDisablei(GL_BLEND,0);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_CULL_FACE);
            glBindVertexArray(vao);
            if(nativeInput!=0) {
                if(raw) {
                    if(sensor==0) sensor=allocateTexture(GL_RGBA32F);
                    glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
                }
                glBindTexture(GL_TEXTURE_2D,nativeInput);
            } else if (raw) prepareSensor(exposure,color.glId());
            else glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            if(analogExposure){
                if(sensor==0){
                    int input=glGetInteger(GL_TEXTURE_BINDING_2D);
                    sensor=allocateTexture(GL_RGBA32F);glBindTexture(GL_TEXTURE_2D,input);
                }
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
            }
            int output=raw || analogExposure?sensor:color.glId();
            if(!aid && (nativeInput==0 || raw || !v.layers.mipsReady)) {
                glGenerateMipmap(GL_TEXTURE_2D);
                if(nativeInput!=0) v.layers.mipsReady=true;
            }
            glActiveTexture(GL_TEXTURE10);
            glBindSampler(10,0);glBindTexture(GL_TEXTURE_2D,DistantDepth.texture);
            glActiveTexture(GL_TEXTURE14);
            glBindSampler(14,0);
            // Clair may replace the visible scene with its combined layer. The NIR
            // alpha always belongs to OMT's private Iris replay base instead.
            glBindTexture(GL_TEXTURE_2D,capture.nirProxy()?capture.base(width,height):0);
            glActiveTexture(GL_TEXTURE15);
            glBindSampler(15,0);
            glBindTexture(GL_TEXTURE_2D,targets.material());
            glActiveTexture(GL_TEXTURE7);
            glBindSampler(7,0);
            glBindTexture(GL_TEXTURE_2D,v.layers.depth);
            glActiveTexture(GL_TEXTURE1);
            glBindSampler(1, 0);
            glBindTexture(GL_TEXTURE_2D, depth);
            if(aid) {
                opticalUniforms(magnifier,v,depth,projection,false);
                glUniform1i(glGetUniformLocation(magnifier,"peaking"),v.session.af.peaking && depth!=0 && projection!=null?1:0);
                glUniform1i(glGetUniformLocation(magnifier,"focusBand"),v.focusBand && v.kit.digital() && depth!=0 && projection!=null?1:0);
                double ratio=v.cropRatio()*height/width;
                glUniform2f(glGetUniformLocation(magnifier,"cropExtent"),.5f*(float)Math.min(1,ratio),.5f*(float)Math.min(1,1/ratio));
                glUniform1i(glGetUniformLocation(magnifier,"waist"),v.waist()?1:0);
                glUniform1i(glGetUniformLocation(magnifier,"focusingScreen"),v.display==3 || v.menu?0:v.focusScreen());
                glUniform1f(glGetUniformLocation(magnifier,"zoom"),v.film()?v.finderPower():v.display==3 || v.menu?1:v.session.af.magnification());
                glUniform1f(glGetUniformLocation(magnifier,"zebra"),v.session.ae.zebraLevel());
                glUniform1i(glGetUniformLocation(magnifier,"monitor"),v.kit.digital()?v.session.ae.monitor:0);
                glDrawArrays(GL_TRIANGLES,0,3);
                return;
            }
            if(focusPending) {
                focusPending=false;
                var run=capture.drive();
                if(run!=null && !run.continuous && run.lockedPlane>0) v.session.af.plane=run.lockedPlane;
                else if(v.session.af.update(v,System.nanoTime())) {
                    if(depth!=0 && projection!=null) measure(v,depth,projection,output);
                    else v.session.af.measured(0);
                }
                if(run!=null && run.lockedPlane<=0) run.lockedPlane=v.session.af.plane;
            }
            boolean pulse=!opticalFinder && capture.stillSample() && v.flash.fires(v) && depth!=0 && projection!=null;
            if(pulse){
                if(!stacking || capture.drive().samples==0)illuminate(v,depth,projection,linearInput,output);
                flashed=true;
            }
            glActiveTexture(GL_TEXTURE11);glBindSampler(11,0);glBindTexture(GL_TEXTURE_2D,pulse?flashLayer:0);
            if (!v.kit.action() && v.aperture()>0 && depth!=0 && projection!=null) {
                opticalUniforms(separate,v,depth,projection,linearInput);
                depthLayers.draw(width,height,output,v.session.optics.near*.1f);
            }
            Optics o = v.session.optics;
            if(o.halo()>0)mist.diffuse(width,height,linearInput,output);
            // Never fill gaps in Clair's layer: area and occluded lamps are deliberately dark.
            float stars = capture.clair.hasClair() || opticalFinder && (v.waist() || !v.stopDown) ? 0f : v.diffraction();
            boolean lights = v.kit.lens.squeeze>1 || o.arc>0 || stars>0 || (o.bokeh>0 && v.aperture()>0);
            if (lights) {
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,glow,0);
                glClearBufferfv(GL_COLOR,0,new float[4]);
                opticalUniforms(scatter,v,depth,projection,linearInput);
                glUniform1f(glGetUniformLocation(scatter,"bokeh"),o.bokeh*.1f);
                glUniform1f(glGetUniformLocation(scatter,"arc"),o.arc*.1f*(.75f+o.coating*.25f));
                glUniform1f(glGetUniformLocation(scatter,"stars"),stars);
                glUniform1i(glGetUniformLocation(scatter,"spikes"),o.spikes());
                glEnablei(GL_BLEND,0);
                glBlendEquation(GL_FUNC_ADD);
                glBlendFunc(GL_ONE,GL_ONE);
                glDrawArrays(GL_POINTS,0,((width+3)/4)*((height+3)/4));
                glDisablei(GL_BLEND,0);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
            }
            glActiveTexture(GL_TEXTURE2);
            glBindSampler(2,0);
            glBindTexture(GL_TEXTURE_2D,glow);
            bindLut(raw&&!stacking&&!capture.asyncLog()?null:o.lut);
            opticalUniforms(program,v,depth,projection,linearInput);
            glUniform1i(uniform("resolveStack"),0);
            v.laserDamage.bind(v.kit,uniform("laserCount"),uniform("laserDefects[0]"));
            glUniform1i(uniform("pulse"),11);
            glUniform1i(uniform("usePulse"),pulse?1:0);
            glUniform1i(uniform("pulseStack"),stacking?1:0);
            glUniform1i(uniform("integrateCharge"),stacking && capture.drive().duration!=0 && v.kit.digital() && capture.stillSample()?1:0);
            glUniform1i(uniform("alignment"),0);
            glUniform1i(uniform("anchorFrame"),9);
            glUniform1f(uniform("imageCircle"),v.kit.body==CameraKit.Body.FILM && v.kit.imageCircle?v.kit.lens.circle():0);
            glUniform1i(uniform("sweep"),0);
            var fusion=stacking?capture.drive().stack:TimedDrive.Stack.OFF;
            glUniform1i(uniform("fusion"),fusion==TimedDrive.Stack.HDR?1:fusion==TimedDrive.Stack.DEPTH?2:0);
            glUniform1f(uniform("bracketGain"),fusion==TimedDrive.Stack.HDR?Math.scalb(1f,capture.drive().offsetEV()):1);
            glUniform1i(uniform("rawOutput"),raw?1:0);
            glUniform1i(uniform("highlights"),2);
            depthLayers.uniforms(program);
            glUniform1i(uniform("diffuser"),o.diffuser);
            glUniform1f(uniform("diffusion"),o.diffusion());
            glUniform1f(uniform("halo"),o.halo());
            glUniform1i(uniform("mistWide"),12);
            glUniform1i(uniform("mistNear"),13);
            glUniform1i(uniform("scatterOn"),lights?1:0);
            glUniform1i(uniform("grade"),3);
            glUniform1f(uniform("vignette"),o.shade(v));
            glUniform1f(uniform("fringe"),o.lateral(v));
            boolean preview=v.kit.digital() && !raw && !stacking && !capture.stillSample()
                    && capture.drive()==null && (!capture.filming() || capture.recordingCurve()!=null);
            glUniform1f(uniform("lutMix"),v.session.ae.monitorLut && !preview?0:o.mix*.1f);
            glUniform1f(uniform("monitorGain"),preview?v.session.ae.ei/3f:0);
            glUniform1i(uniform("lutSize"),o.lut==null ? 0 : (o.lut.volume()?1:-1)*o.lut.size());
            if (o.lut!=null) {
                glUniform3fv(uniform("low"),o.lut.min());
                glUniform3fv(uniform("high"),o.lut.max());
            }
            float gain;
            if(!opticalFinder)gain=v.exposure()+(linearInput?v.calibration()/3f:0);
            else if(v.stopDown && v.slr())gain=(float)(2*Math.log(v.maxAperture()/v.aperture())/Math.log(2));
            else gain=Exposure.finderEv(v.aperture(),v.maxAperture(),v.waist());
            glUniform1f(uniform("ev"),gain);
            Recipe recipe=v.kit.digital()?v.session.recipe:Recipe.PRESETS[0];
            glUniform4f(uniform("recipe"),recipe.contrast(),recipe.saturation(),recipe.shadows(),recipe.highlights());
            glUniform1f(uniform("tintShift"),recipe.tint()*.025f);
            // The Bayer sensor performs its own charge collection, read noise and ADC after
            // integration and tile assembly. Keep the RGB exposure unclipped until then.
            glUniform1f(uniform("isoGain"),v.kit.digital() && capture.stillSample() && !(raw && capture.bayer())?v.iso()/100f:0f);
            glUniform1ui(uniform("sampleSeed"),v.sampleSeed);
            glUniform1f(uniform("warmth"), raw && !exposure.movie ? 0 : (v.kelvin() - 5600) / 3200f);
            glUniform1f(uniform("wbTint"),v.kit.digital() && (!raw || exposure.movie)?v.tint():0);
            boolean clipping=v.kit.digital() && (v.session.ae.monitor==2 || v.session.ae.monitor==7) && v.display!=3 && !raw && linearInput && !stacking
                    && !capture.stillSample() && capture.drive()==null && capture.recordingLabel()==null && !v.settings.open && !v.menu;
            glUniform1f(uniform("clipLevel"),clipping?8*Math.min(1f,v.iso()/100f):0);
            glUniform1i(uniform("channelClip"),v.session.ae.monitor==7?1:0);
            if(!raw)rawGuide=clipping;
            glUniform1i(uniform("look"), v.session.look);
            var stock=opticalFinder?null:v.kit.stock();
            FilmResponse.bind(program,stock,stock==null || v.shutter()==0?1:1/v.shutter(),stock==null?0:v.kit.remaining(),1,1,FilmProcess.NORMAL);
            glUniform1i(uniform("thermalHistory"),0);
            glUniform1i(uniform("latentOutput"),analogExposure && v.film()?1:0);
            boolean paperExposure=analogExposure && !v.film();
            glUniform1i(uniform("paperExposure"),paperExposure?1:0);
            if(analogExposure && !stacking)filmLaser(v,false);
            glUniform1i(uniform("nirMaskAvailable"),stock!=null && capture.nirProxy()?1:0);
            glUniform1i(uniform("foliageMaterial"),15);
            // colortex6 is only a foliage contract for the compatible pack that
            // IrisReplay inspected. Other packs may also expose a target 6 with
            // unrelated data, so do not interpret it as a spectral mask.
            glUniform1i(uniform("foliageMaterialAvailable"),stock!=null && targets.material()!=0 && IrisReplay.nirProxyAvailable()?1:0);
            if(stacking) {
                integrate(v,analogExposure?sensor:color.glId(),analogExposure,raw,exposure!=null && exposure.movie,depth!=0 && projection!=null);
                stackDrawn=true;
            } else {
                glDrawArrays(GL_TRIANGLES, 0, 3);
                if(raw && capture.asyncLog())logPass.draw(capture.recordingCurve(),sensor,width,height,capture.videoFrame(width,height));
                if (raw) transfer(exposure.rgb,false);
                if(raw && capture.asyncLog()){
                    // This frame already has optics, exposure and WB. Reuse the linear
                    // sensor image for display instead of repeating the lens pipeline.
                    glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,color.glId(),0);
                    glUseProgram(program);
                    glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,sensor);
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                    glUniform1i(uniform("resolveStack"),1);
                    glUniform1f(uniform("elapsedGain"),1);
                    glUniform1i(uniform("rawOutput"),0);
                    glUniform1f(uniform("warmth"),0);glUniform1f(uniform("wbTint"),0);
                    glDrawArrays(GL_TRIANGLES,0,3);
                    rawGuide=false;stackDrawn=true;
                }
            }
        } catch (RuntimeException e) {
            failed = true;
            if (raw) throw e;
            if (stacking) capture.fail(e);
            Capture.status = "取景效果不可用，查看 latest.log";
            LoggerFactory.getLogger("OneMcooInTime").error("Viewfinder pass failed", e);
        }
    }

    // Integrate after optics but before white balance, display mapping, stock and LUT.
    // The first frame overwrites the target; subsequent frames use a running mean or max.
    private void integrate(Viewfinder view,int display,boolean photosensitive,boolean raw,boolean log,boolean hasDepth) {
        var job=capture.drive();
        boolean fusion=job.stack==TimedDrive.Stack.HDR || job.stack==TimedDrive.Stack.DEPTH;
        long last=job.previous;
        float weight=job.sampleWeight(System.nanoTime());
        if(photosensitive)filmLaser(view,true);
        if(accumulation==0) {
            glActiveTexture(GL_TEXTURE0);
            int scene=glGetInteger(GL_TEXTURE_BINDING_2D);
            accumulation=allocateTexture(GL_RGBA32F);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glBindTexture(GL_TEXTURE_2D,scene);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,accumulation,0);
        if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Exposure target incomplete");
        glUniform1i(uniform("rawOutput"),1);
        float warmth=(view.kelvin()-5600)/3200f;
        glUniform1f(uniform("warmth"),log?warmth:0);
        glUniform1f(uniform("wbTint"),log?view.tint():0);
        boolean align=hasDepth && job.frames>1 && job.tiles==null && job.stack!=TimedDrive.Stack.DEPTH && !log;
        int previousTexture=0,previousSampler=0;
        if(align){
            glActiveTexture(GL_TEXTURE9);
            previousTexture=glGetInteger(GL_TEXTURE_BINDING_2D);previousSampler=glGetInteger(GL_SAMPLER_BINDING);
            glBindSampler(9,0);
            if(reference==0){reference=allocateTexture(GL_RGBA32F);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);}
            glUniform1f(uniform("frameGain"),fusion?Math.scalb(1f,(job.samples-2)*job.step):1);
            if(job.samples==1){
                glBindTexture(GL_TEXTURE_2D,0);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,reference,0);
                glUniform1i(uniform("alignment"),1);glDrawArrays(GL_TRIANGLES,0,3);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,accumulation,0);
                glUniform1i(uniform("alignment"),0);
            }else glUniform1i(uniform("alignment"),2);
            job.motion.align(program,view,job.samples==1);
            glBindTexture(GL_TEXTURE_2D,reference);
        }
        boolean sweep=hasDepth && job.duration!=0 && !job.trails && view.kit.digital()
                && job.motion.upload(program,view,job.samples==1);
        if(sweep) {
            glActiveTexture(GL_TEXTURE0);
            int input=glGetInteger(GL_TEXTURE_BINDING_2D);
            if(instant==0) {
                instant=allocateTexture(GL_RGBA16F);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glBindTexture(GL_TEXTURE_2D,input);
            }
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,instant,0);
            glDrawArrays(GL_TRIANGLES,0,3);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,accumulation,0);
            glBindTexture(GL_TEXTURE_2D,instant);
            glUniform1i(uniform("sweep"),1);
            glUniform1f(uniform("covered"),job.shutterFraction);
            weight*=1f+job.initialStep/(float)Math.max(1,job.previous-job.opened);
        }
        float[] blendColor=new float[4];
        glGetFloatv(GL_BLEND_COLOR,blendColor);
        try {
            if(job.samples>1) {
                glEnablei(GL_BLEND,0);
                glBlendEquation(job.trails?GL_MAX:GL_FUNC_ADD);
                if(photosensitive && job.duration!=0){
                    // RGB integrates light; alpha carries only the current interval to FilmHeat.
                    glBlendColor(weight,weight,weight,1);
                    glBlendEquationSeparate(job.trails?GL_MAX:GL_FUNC_ADD,GL_FUNC_ADD);
                    glBlendFuncSeparate(GL_CONSTANT_COLOR,GL_ONE_MINUS_CONSTANT_COLOR,GL_CONSTANT_ALPHA,GL_ONE_MINUS_CONSTANT_ALPHA);
                }else glBlendColor(0,0,0,weight);
                if(fusion)glBlendFunc(GL_ONE,GL_ONE);
                else if(!photosensitive || job.duration==0)glBlendFunc(GL_CONSTANT_ALPHA,GL_ONE_MINUS_CONSTANT_ALPHA);
            }
            glDrawArrays(GL_TRIANGLES,0,3);
        } finally {
            glDisablei(GL_BLEND,0);
            if(align){
                glUniform1i(uniform("alignment"),0);
                glActiveTexture(GL_TEXTURE9);glBindTexture(GL_TEXTURE_2D,previousTexture);glBindSampler(9,previousSampler);
            }
            glBlendColor(blendColor[0],blendColor[1],blendColor[2],blendColor[3]);
        }
        glUniform1i(uniform("sweep"),0);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D,accumulation);
        if(photosensitive && job.duration!=0){
            if(job.samples==1)filmHeat.reset();
            int heat=job.samples==1?0:filmHeat.advance(accumulation,width,height,view.sensorWidth()/width,
                    (job.previous-last)*1e-9f,illuminated);
            if(heat!=0){
                glActiveTexture(GL_TEXTURE9);
                glBindTexture(GL_TEXTURE_2D,heat);
                glActiveTexture(GL_TEXTURE0);
                glUniform1i(uniform("thermalHistory"),1);
            }
        }
        glUniform1i(uniform("resolveStack"),1);
        glUniform1f(uniform("elapsedGain"),job.elapsedGain());
        if(raw && job.ready) {
            boolean resolve=fusion || job.duration!=0 && view.kit.digital() && capture.stillSample();
            if(resolve) {
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
                glDrawArrays(GL_TRIANGLES,0,3);
            }
            float[] result=capture.stackOutput(width,height);
            transfer(result,false);
            float gain=job.elapsedGain();
            if(!resolve && gain!=1) for(int i=0;i<result.length;i++) result[i]*=gain;
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,display,0);
        glUniform1i(uniform("rawOutput"),0);
        glUniform1f(uniform("warmth"),log?0:warmth);
        glUniform1f(uniform("wbTint"),log?0:view.tint());
        glDrawArrays(GL_TRIANGLES,0,3);
        if(photosensitive && job.ready)filmHeat.resize();
    }

    private int allocateTexture(int format) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,format,width,height,0,format==GL_R16F?GL_RED:GL_RGBA,GL_FLOAT,0L);
        return id;
    }

    private void prepareSensor(RawExposure exposure,int finalScene) {
        if (sensor==0) sensor=allocateTexture(GL_RGBA32F);
        if (linear==0) linear=allocateTexture(GL_RGBA32F);
        glBindTexture(GL_TEXTURE_2D,linear);
        transfer(exposure.rgb,true);
        if (exposure.before!=0) {
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glActiveTexture(GL_TEXTURE1); glBindSampler(1,0); glBindTexture(GL_TEXTURE_2D,exposure.before);
            glActiveTexture(GL_TEXTURE2); glBindSampler(2,0); glBindTexture(GL_TEXTURE_2D,finalScene);
            glUseProgram(merge);
            glUniform1i(glGetUniformLocation(merge,"base"),0);
            glUniform1i(glGetUniformLocation(merge,"reference"),1);
            glUniform1i(glGetUniformLocation(merge,"finalScene"),2);
            glDrawArrays(GL_TRIANGLES,0,3);
            glActiveTexture(GL_TEXTURE0);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
            int swap=linear; linear=sensor; sensor=swap;
            glBindTexture(GL_TEXTURE_2D,linear);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Float sensor FBO incomplete");
    }

    private void transfer(float[] rgb, boolean upload) {
        int[] keys=upload ? new int[]{GL_UNPACK_ALIGNMENT,GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SWAP_BYTES}
                : new int[]{GL_PACK_ALIGNMENT,GL_PACK_ROW_LENGTH,GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_SWAP_BYTES};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        try {
            for (int i=0;i<keys.length;i++) glPixelStorei(keys[i],i==0?1:0);
            if (upload) glTexSubImage2D(GL_TEXTURE_2D,0,0,0,width,height,GL_RGB,GL_FLOAT,rgb);
            else {
                if(capture.tiles()!=null)capture.tiles().readRaw();
                else if(capture.asyncLog())capture.enqueueLog(width,height);
                else {
                    glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
                    glReadPixels(0,0,width,height,GL_RGB,GL_FLOAT,rgb);
                }
            }
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for (int i=0;i<keys.length;i++) glPixelStorei(keys[i],saved[i]);
        }
    }

    private void releaseSensor() {
        filmHeat.resize();
        logPass.resize();
        mist.resize();
        if(flashScene!=0)glDeleteTextures(flashScene);
        if(flashLayer!=0)glDeleteTextures(flashLayer);
        flashScene=flashLayer=0;
        if(reference!=0)glDeleteTextures(reference);
        reference=0;
        if(instant!=0)glDeleteTextures(instant);
        instant=0;
        if(accumulation!=0) glDeleteTextures(accumulation);
        accumulation=0;
        if (sensor!=0) glDeleteTextures(sensor);
        if (linear!=0) glDeleteTextures(linear);
        sensor=linear=0;
    }

    void close() {
        filmHeat.close();
        logPass.close();
        mist.close();
        if(flashProgram!=0)glDeleteProgram(flashProgram);
        if(flashLens!=0)glDeleteProgram(flashLens);
        flashProgram=flashLens=0;
        if(probe!=0) glDeleteProgram(probe);
        if(magnifier!=0) glDeleteProgram(magnifier);
        if(focusTexture!=0) glDeleteTextures(focusTexture);
        probe=magnifier=focusTexture=0;
        releaseSensor();
        if (separate!=0) glDeleteProgram(separate);
        depthLayers.close();
        separate=0;
        if (merge!=0) glDeleteProgram(merge);
        merge=0;
        if (program != 0) glDeleteProgram(program);
        if (scatter != 0) glDeleteProgram(scatter);
        if (glow != 0) glDeleteTextures(glow);
        if (lutTexture != 0) glDeleteTextures(lutTexture);
        scatter = glow = lutTexture = 0;
        uploaded = null;
        if (vao != 0) glDeleteVertexArrays(vao);
        if (phoneFbo != 0) glDeleteFramebuffers(phoneFbo);
        phoneFbo = copyWidth = copyHeight = 0;
        if (copy != 0) glDeleteTextures(copy);
        if (fbo != 0) glDeleteFramebuffers(fbo);
        program = vao = copy = fbo = width = height = 0;
    }
}
