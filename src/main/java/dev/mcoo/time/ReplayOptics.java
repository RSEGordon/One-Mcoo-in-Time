package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.mcoo.time.render.*;
import net.minecraft.client.Minecraft;
import static org.lwjgl.opengl.GL33C.*;

/** Preview and export share the camera's depth separation and lens shaders. No camera Screen or player input. */
final class ReplayOptics implements AutoCloseable {
    private int image,separate,fbo,vao,copy,w,h;
    private final DepthLayers depthLayers=new DepthLayers();
    private final MistPass mist=new MistPass();
    private int stars,glow,assist;
    private static final boolean CLAIR=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("clair_de_mcoo");
    private int probe,focusTarget;
    private int nirTexture;
    private final ReplayMeter meter=new ReplayMeter();
    record Result(ReplayExposure.Reading exposure,double focus,int kelvin,ReplayProjection projection){}
    private final Optics model=new Optics();
    private LensSpec last;
    private ReplayProjection projection;
    private boolean logged;
    private static int uniform(int program,String name){return glGetUniformLocation(program,name);}
    private void parameters(int program,McooCameraState s,FrameInput input){
        glUseProgram(program);
        var p=input.projection();var lens=s.lens();
        projection.bind(program);
        glUniform1i(uniform(program,"depthMap"),1);
        glUniform1i(uniform(program,"nirScene"),14);
        glUniform1i(uniform(program,"nirMaskAvailable"),nirTexture!=0?1:0);
        glUniform1i(uniform(program,"foliageMaterial"),15);
        // Iris target 6 is interpreted as the foliage marker only after the
        // active pack has passed the NIR material contract check.
        glUniform1i(uniform(program,"foliageMaterialAvailable"),input.material()!=0 && IrisReplay.nirProxyAvailable()?1:0);
        glUniform1i(uniform(program,"grade"),3);
        if(p!=null)glUniform2f(uniform(program,"projection"),p.m22(),p.m32());
        glUniform1i(uniform(program,"reverseDepth"),input.vanilla() && p!=null && p.m32()>0?1:0);
        glUniform1f(uniform(program,"sensorWidth"),s.sensorWidth((double)w/h));
        var m=s.movements();
        double r=Math.toRadians(m.rotation()),tx=Math.tan(Math.toRadians(m.tiltX())),ty=Math.tan(Math.toRadians(m.tiltY()));
        glUniform2f(uniform(program,"tiltSlope"),(float)(tx*Math.cos(r)-ty*Math.sin(r)),(float)(tx*Math.sin(r)+ty*Math.cos(r)));
        boolean spot=s.af().mode()!=ReplayFocus.Mode.MF && s.af().area()==ReplayFocus.Area.SPOT;
        glUniform2f(uniform(program,"focus"),spot?(float)s.af().x():.5f,spot?1-(float)s.af().y():.5f);
        glUniform1f(uniform(program,"aperture"),input.depth()!=0 && p!=null?(float)s.aperture():0);
        glUniform1f(uniform(program,"maxAperture"),s.minAperture());
        glUniform1f(uniform(program,"ev"),(float)s.exposureCompensation());
        glUniform1f(uniform(program,"anamorphic"),lens.squeeze);
        glUniform1i(uniform(program,"blades"),s.blades());
        glUniform1f(uniform(program,"irisCurve"),model.curve());
        glUniform1f(uniform(program,"catEye"),model.cat*.1f);
        float pupil=s.minAperture()/(float)s.aperture();
        glUniform1f(uniform(program,"swirl"),lens.swirl()*pupil);
        glUniform1f(uniform(program,"fieldCurve"),lens.curvature()*pupil);
        glUniform1f(uniform(program,"ringRadius"),lens==LensSpec.MIRROR?.52f:0);
        glUniform1f(uniform(program,"bubble"),lens.bubble()?pupil:0);
        boolean vintage=McooReplayState.film().enabled() || lens.curvature()>0 || lens==LensSpec.MFOPAL;
        glUniform1f(uniform(program,"veiling"),vintage?lens.veiling()*pupil*pupil:0);
        glUniform1f(uniform(program,"glassWarmth"),!vintage?0:lens==LensSpec.TAK50?.09f:lens==LensSpec.FD35?.05f:0);
        glUniform1i(uniform(program,"ninja"),lens.ninja()?1:0);
        glUniform1i(uniform(program,"pipeLens"),lens==LensSpec.PIPE?1:0);
        glUniform1i(uniform(program,"neutralStreak"),lens==LensSpec.SATURN35?1:0);
        glUniform1f(uniform(program,"spherical"),model.sphere*.1f*pupil*pupil);
    }
    private int texture(int format){
        int tex=glGenTextures();glBindTexture(GL_TEXTURE_2D,tex);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,format,w,h,0,GL_RGBA,GL_FLOAT,0L);return tex;
    }
    private void attach(int target){
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,target,0);
        if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("Replay framebuffer incomplete");
    }
    Result draw(McooCameraState s,FrameInput input,double fps,ReplayFocus pick,ReplayExposure.Reading beforeTone,ReplayFilter filter,double autoK,ReplayFilm film,ReplayLight light){
        var target=Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if(!(target.getColorTexture() instanceof GlTexture color) || target.width<1 || target.height<1)return new Result(null,Double.NaN,5600,null);
        try(var ignored=new RenderState()){
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            if(image==0){
                image=GpuPrograms.screenProgram(ShaderSource.FRAGMENT);separate=GpuPrograms.screenProgram(ShaderSource.SEPARATE);
                fbo=glGenFramebuffers();vao=glGenVertexArrays();
            }
            if(w!=target.width || h!=target.height){
                glDeleteTextures(copy);depthLayers.close();mist.resize();glDeleteTextures(glow);glow=0;w=target.width;h=target.height;
                copy=texture(GL_RGBA16F);
            }
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);attach(color.glId());
            glBindSampler(0,0);glBindTexture(GL_TEXTURE_2D,copy);
            glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,w,h);glGenerateMipmap(GL_TEXTURE_2D);
            glActiveTexture(GL_TEXTURE1);glBindSampler(1,0);glBindTexture(GL_TEXTURE_2D,input.depth());
            glViewport(0,0,w,h);glBindVertexArray(vao);glDisablei(GL_BLEND,0);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
            if(last!=s.lens()){last=s.lens();model.profile(last,false);}
            projection=ReplayProjection.of(s,model,w,h);
            var af=pick!=null?pick:s.af().continuous()?s.af():null;
            double correction=0,distance=Double.NaN;
            boolean meterDisplay=beforeTone==null && s.exposure().metered();
            boolean awb=s.whiteBalance().automatic() && !Double.isFinite(autoK);
            if(af!=null || meterDisplay || awb){
                measure(s,input,af);
                if(meterDisplay)correction=meter.correction();
                if(af!=null)distance=meter.distance(af.area());
                attach(color.glId());glViewport(0,0,w,h);
            }
            var exposure=beforeTone!=null?beforeTone:s.exposure().solve(s,fps,correction);
            if(s.af().continuous() && Double.isFinite(distance) && distance>0){
                s=s.focused(distance);
                projection=ReplayProjection.of(s,model,w,h);
            }
            var wb=s.whiteBalance().resolve(awb?meter.awbKelvin():autoK);
            s=new McooCameraState(s.lensId(),s.focalLength(),exposure.aperture(),s.focusDistance(),exposure.seconds(),beforeTone!=null?0:exposure.gainEv(),s.exposure(),s.af(),new ReplayWhiteBalance(ReplayWhiteBalance.Mode.CUSTOM,wb.kelvin(),wb.tint()),s.gate(),s.movements());
            filter.apply(model);
            int source=input.vanilla() || light==null?0:light.input(w,h);
            nirTexture=light!=null && light.nirProxy()?light.base(w,h):0;
            glActiveTexture(GL_TEXTURE14);glBindSampler(14,0);glBindTexture(GL_TEXTURE_2D,nirTexture);
            glActiveTexture(GL_TEXTURE15);glBindSampler(15,0);glBindTexture(GL_TEXTURE_2D,input.material());
            boolean filmLinear=film.enabled() && source!=0;
            if(filmLinear)bindLinear(source);
            throughLens(s,input,filter,color.glId(),filmLinear,false,filmLinear?exposure.gainEv():s.exposureCompensation(),film);
            var log=ReplayLog.active();
            if(log!=null){
                try{
                    if(source==0)throw new IllegalStateException("未收到本帧线性画面");
                    int sensor=log.sensor(w,h);
                    if(!filmLinear)bindLinear(source);
                    attach(sensor);
                    throughLens(s,input,filter,sensor,true,true,exposure.gainEv(),ReplayFilm.OFF);
                    log.pack(s,exposure);
                }catch(RuntimeException error){log.fail(error);}
                finally{attach(color.glId());}
            }
            var monitor=McooReplayState.monitor();
            if(log==null && monitor.active())monitor(s,input,monitor,color.glId());
            if(!logged){
                logged=true;
                org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info("Replay lens: {}x{}, depth={}, Iris HDR profile={}",w,h,input.depth()!=0,IrisReplay.supportsHdr());
            }
            return new Result(exposure,distance,wb.kelvin(),projection);
        }
    }
    // Sample the finished display image, including the film response, with the resolved AF and AE.
    private void monitor(McooCameraState s,FrameInput input,ReplayMonitor aids,int output){
        boolean depth=input.depth()!=0 && input.projection()!=null;
        if(!depth && aids.zebra()==0)return;
        if(assist==0)assist=GpuPrograms.screenProgram(ShaderSource.ASSIST);
        attach(output);
        glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,copy);
        glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,w,h);
        glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,input.depth());
        parameters(assist,s,input);
        glUniform1i(uniform(assist,"peaking"),depth && aids.peaking()?1:0);
        glUniform1i(uniform(assist,"focusBand"),depth && aids.focusBand()?1:0);
        glUniform2f(uniform(assist,"cropExtent"),.5f,.5f);
        glUniform1f(uniform(assist,"zoom"),1);
        glUniform1f(uniform(assist,"zebra"),aids.threshold());
        glDrawArrays(GL_TRIANGLES,0,3);
    }
    private void bindLinear(int source){
        glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,source);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
        glGenerateMipmap(GL_TEXTURE_2D);
    }
    private void throughLens(McooCameraState s,FrameInput input,ReplayFilter filter,int output,boolean linear,boolean log,double gain,ReplayFilm film){
        if(input.depth()!=0 && input.projection()!=null){
            parameters(separate,s,input);
            depthLayers.draw(w,h,output,model.near*.1f);
        }
        boolean soft=model.diffusion()>0;
        if(soft)mist.diffuse(w,h,linear,output);
        float power=filter.diffraction(s.aperture(),s.minAperture());
        boolean localStars=power>0 && (!CLAIR || input.vanilla());
        if(localStars)drawStars(s,input,output,power,linear);
        parameters(image,s,input);depthLayers.uniforms(image);
        glUniform1i(uniform(image,"sensorPath"),linear?1:0);glUniform1i(uniform(image,"rawOutput"),log?1:0);
        FilmResponse.bind(image,log?null:film.stock(),s.shutterSpeed(),McooReplayState.frameNumber(),film.grain()*.01f,film.halo()*.01f);
        glUniform1f(uniform(image,"ev"),(float)gain);
        glUniform1i(uniform(image,"nirMaskAvailable"),nirTexture!=0 && film.enabled()?1:0);
        glUniform1f(uniform(image,"warmth"),(s.whiteBalance().kelvin()-5600)/3200f);
        glUniform1f(uniform(image,"wbTint"),s.whiteBalance().tint()*.02f);
        var recipe=filter.recipe();
        glUniform4f(uniform(image,"recipe"),recipe.contrast(),recipe.saturation(),recipe.shadows(),recipe.highlights());
        glUniform1f(uniform(image,"tintShift"),recipe.tint()*.025f);
        glUniform1i(uniform(image,"mistNear"),12);glUniform1i(uniform(image,"mistWide"),13);
        glUniform1i(uniform(image,"diffuser"),model.diffuser);
        glUniform1f(uniform(image,"diffusion"),model.diffusion());
        glUniform1f(uniform(image,"halo"),soft?model.halo():0);
        glUniform1i(uniform(image,"highlights"),2);glUniform1i(uniform(image,"scatterOn"),localStars?1:0);
        glDrawArrays(GL_TRIANGLES,0,3);
    }
    private void drawStars(McooCameraState s,FrameInput input,int output,float power,boolean linear){
        if(stars==0)stars=GpuPrograms.link(ShaderSource.PEAKS,ShaderSource.SPRITES,ShaderSource.LIGHTS);
        glActiveTexture(GL_TEXTURE2);glBindSampler(2,0);
        if(glow==0){glow=texture(GL_RGBA16F);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);}
        else glBindTexture(GL_TEXTURE_2D,glow);
        attach(glow);glClearBufferfv(GL_COLOR,0,new float[4]);parameters(stars,s,input);
        glUniform1i(uniform(stars,"displayFilter"),linear?0:1);
        glUniform1i(uniform(stars,"sensorPath"),linear?1:0);
        // The display fallback has already compressed the source, so keep rays below its core.
        glUniform1f(uniform(stars,"stars"),linear?power:power*.3f);glUniform1i(uniform(stars,"spikes"),model.spikes());
        glEnablei(GL_BLEND,0);glBlendEquation(GL_FUNC_ADD);glBlendFunc(GL_ONE,GL_ONE);
        glDrawArrays(GL_POINTS,0,((w+3)/4)*((h+3)/4));
        glDisablei(GL_BLEND,0);attach(output);
    }
    // Read a single compact grid for both AE and AF before drawing the depth layers.
    private void measure(McooCameraState s,FrameInput frame,ReplayFocus focus){
        int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        try{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
            for(int k:keys)glPixelStorei(k,k==GL_PACK_ALIGNMENT?1:0);
            if(probe==0)probe=GpuPrograms.screenProgram(ShaderSource.REPLAY_METER);
            if(focusTarget==0){
                glActiveTexture(GL_TEXTURE0);
                focusTarget=glGenTextures();glBindTexture(GL_TEXTURE_2D,focusTarget);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,ReplayMeter.W,ReplayMeter.H,0,GL_RGBA,GL_FLOAT,0L);
                glBindTexture(GL_TEXTURE_2D,copy);
            }
            attach(focusTarget);glViewport(0,0,ReplayMeter.W,ReplayMeter.H);
            parameters(probe,s,frame);
            boolean spot=focus!=null && focus.area()==ReplayFocus.Area.SPOT;
            glUniform1i(uniform(probe,"validDepth"),focus!=null && frame.depth()!=0 && frame.projection()!=null?1:0);
            glUniform1i(uniform(probe,"spot"),spot?1:0);
            boolean center=focus!=null && focus.continuous() && focus.area()==ReplayFocus.Area.CENTER;
            glUniform1i(uniform(probe,"centerContinuous"),center?1:0);
            if(spot)glUniform2f(uniform(probe,"focus"),(float)focus.x(),1-(float)focus.y());
            glDrawArrays(GL_TRIANGLES,0,3);
            glReadPixels(0,0,ReplayMeter.W,ReplayMeter.H,GL_RGBA,GL_FLOAT,meter.pixels());
        }finally{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
        }
    }
    void finishOverlay(ReplayProjection projection){ReplayOverlay.finish(projection,fbo,vao);}
    public void close(){
        if(assist!=0)glDeleteProgram(assist);
        mist.close();glDeleteTextures(glow);if(stars!=0)glDeleteProgram(stars);
        glDeleteTextures(focusTarget);if(probe!=0)glDeleteProgram(probe);
        glDeleteTextures(copy);depthLayers.close();glDeleteVertexArrays(vao);glDeleteFramebuffers(fbo);
        nirTexture=0;
        if(image!=0)glDeleteProgram(image);if(separate!=0)glDeleteProgram(separate);
    }
}
