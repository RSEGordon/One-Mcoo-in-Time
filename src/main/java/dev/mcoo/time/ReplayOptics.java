package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.mcoo.time.render.*;
import net.minecraft.client.Minecraft;
import static org.lwjgl.opengl.GL33C.*;

/** Preview and export share the camera's depth separation and lens shaders. No camera Screen or player input. */
final class ReplayOptics implements AutoCloseable {
    private int image,separate,fbo,vao,copy,far,w,h;
    private int probe,focusTarget;
    private final ReplayMeter meter=new ReplayMeter();
    record Result(ReplayExposure.Reading exposure,double focus){}
    private final Optics model=new Optics();
    private LensSpec last;
    private boolean logged;
    private static int uniform(int program,String name){return glGetUniformLocation(program,name);}
    private void parameters(int program,McooCameraState s,FrameInput input){
        glUseProgram(program);
        var p=input.projection();var lens=s.lens();
        if(last!=lens){model.profile(lens,false);last=lens;}
        glUniform1i(uniform(program,"scene"),0);glUniform1i(uniform(program,"depthMap"),1);
        glUniform1i(uniform(program,"farColor"),4);glUniform1i(uniform(program,"grade"),3);
        glUniform4f(uniform(program,"tile"),1,1,0,0);
        if(p!=null)glUniform2f(uniform(program,"projection"),p.m22(),p.m32());
        glUniform1i(uniform(program,"reverseDepth"),input.vanilla() && p!=null && p.m32()>0?1:0);
        glUniform1f(uniform(program,"sensorWidth"),s.sensorWidth((double)w/h));
        glUniform1f(uniform(program,"lens"),(float)s.focalLength());
        glUniform1f(uniform(program,"manualFocus"),(float)s.focusDistance());
        glUniform1f(uniform(program,"aperture"),input.depth()!=0 && p!=null?(float)s.aperture():0);
        glUniform1f(uniform(program,"maxAperture"),s.minAperture());
        glUniform1f(uniform(program,"ev"),(float)s.exposureCompensation());
        glUniform1f(uniform(program,"anamorphic"),lens.squeeze);
        glUniform1i(uniform(program,"blades"),lens==LensSpec.FREE?6:lens.blades);
        glUniform1f(uniform(program,"irisCurve"),model.curve());
        glUniform1f(uniform(program,"catEye"),model.cat*.1f);
        glUniform1f(uniform(program,"breathing"),model.breath*.1f);
        float pupil=s.minAperture()/(float)s.aperture();
        glUniform1f(uniform(program,"swirl"),lens==LensSpec.SWIRL?1.32f*pupil:0);
        glUniform1f(uniform(program,"ringRadius"),lens==LensSpec.MIRROR?.52f:0);
        glUniform1f(uniform(program,"bubble"),lens==LensSpec.BUBBLE?pupil:0);
        glUniform1i(uniform(program,"fisheye"),lens==LensSpec.FISH?1:0);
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
    Result draw(McooCameraState s,FrameInput input,double fps,ReplayFocus pick,ReplayExposure.Reading beforeTone){
        var target=Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if(!(target.getColorTexture() instanceof GlTexture color) || target.width<1 || target.height<1)return new Result(null,Double.NaN);
        try(var ignored=new RenderState()){
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            if(image==0){
                image=GpuPrograms.screenProgram(ShaderSource.FRAGMENT);separate=GpuPrograms.screenProgram(ShaderSource.SEPARATE);
                fbo=glGenFramebuffers();vao=glGenVertexArrays();
            }
            if(w!=target.width || h!=target.height){
                glDeleteTextures(copy);glDeleteTextures(far);w=target.width;h=target.height;
                copy=texture(GL_RGBA16F);far=texture(GL_RGBA16F);
            }
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);attach(color.glId());
            glBindSampler(0,0);glBindTexture(GL_TEXTURE_2D,copy);
            glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,w,h);glGenerateMipmap(GL_TEXTURE_2D);
            glActiveTexture(GL_TEXTURE1);glBindSampler(1,0);glBindTexture(GL_TEXTURE_2D,input.depth());
            glViewport(0,0,w,h);glBindVertexArray(vao);glDisablei(GL_BLEND,0);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
            var af=pick!=null?pick:s.af().continuous()?s.af():null;
            double correction=0,distance=Double.NaN;
            boolean meterDisplay=beforeTone==null && s.exposure().metered();
            if(af!=null || meterDisplay){
                measure(s,input,af);
                if(meterDisplay)correction=meter.correction();
                if(af!=null)distance=meter.distance(af.area());
                attach(color.glId());glViewport(0,0,w,h);
            }
            var exposure=beforeTone!=null?beforeTone:s.exposure().solve(s,fps,correction);
            if(s.af().continuous() && Double.isFinite(distance) && distance>0)s=s.focused(distance);
            s=new McooCameraState(s.lensId(),s.focalLength(),exposure.aperture(),s.focusDistance(),exposure.seconds(),beforeTone!=null?0:exposure.gainEv(),s.exposure(),s.af());
            if(input.depth()!=0 && input.projection()!=null){
                attach(far);parameters(separate,s,input);glDrawArrays(GL_TRIANGLES,0,3);
                attach(color.glId());glActiveTexture(GL_TEXTURE4);glBindSampler(4,0);glBindTexture(GL_TEXTURE_2D,far);glGenerateMipmap(GL_TEXTURE_2D);
            }
            parameters(image,s,input);glDrawArrays(GL_TRIANGLES,0,3);
            if(!logged){
                logged=true;
                org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info("Replay lens: {}x{}, depth={}, Iris HDR profile={}",w,h,input.depth()!=0,IrisReplay.supportsHdr());
            }
            return new Result(exposure,distance);
        }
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
                glTexImage2D(GL_TEXTURE_2D,0,GL_RG32F,ReplayMeter.W,ReplayMeter.H,0,GL_RG,GL_FLOAT,0L);
                glBindTexture(GL_TEXTURE_2D,copy);
            }
            attach(focusTarget);glViewport(0,0,ReplayMeter.W,ReplayMeter.H);
            parameters(probe,s,frame);
            boolean spot=focus!=null && focus.area()==ReplayFocus.Area.SPOT;
            glUniform1i(uniform(probe,"validDepth"),focus!=null && frame.depth()!=0 && frame.projection()!=null?1:0);
            glUniform1i(uniform(probe,"spot"),spot?1:0);
            if(spot)glUniform2f(uniform(probe,"focus"),(float)focus.x(),1-(float)focus.y());
            glDrawArrays(GL_TRIANGLES,0,3);
            glReadPixels(0,0,ReplayMeter.W,ReplayMeter.H,GL_RG,GL_FLOAT,meter.pixels());
        }finally{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
        }
    }
    public void close(){
        glDeleteTextures(focusTarget);if(probe!=0)glDeleteProgram(probe);
        glDeleteTextures(copy);glDeleteTextures(far);glDeleteVertexArrays(vao);glDeleteFramebuffers(fbo);
        if(image!=0)glDeleteProgram(image);if(separate!=0)glDeleteProgram(separate);
    }
}
