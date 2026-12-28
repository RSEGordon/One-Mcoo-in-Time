package dev.mcoo.time;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL33C.*;

/** Shader-pack adapter. Owns the replay framebuffer but never holds a borrowed Iris texture. */
final class IrisReplay implements AutoCloseable {
    private int replayTexture,replayFbo,replayWidth,replayHeight;
    private static final String PACK = "ComplementaryUnbound_r5.10.1 + EuphoriaPatches_1.11.6";
    private static final java.util.Map<String,String> PROFILES=java.util.Map.of(
            PACK,"EUPHORIA 1.11.6","ComplementaryUnbound_r5.10.1.zip","UNBOUND 5.10.1",
            "ComplementaryUnbound_r5.10.zip","UNBOUND 5.10","ComplementaryUnbound_r5.9.3.zip","UNBOUND 5.9.3");
    private static final boolean IRIS=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris");
    public static boolean shaders(){return IRIS && IrisApi.getInstance().isShaderPackInUse();}
    // Iris selects the pack before constructing the pipeline. isShaderPackInUse is still false then.
    static String profileId(){return IRIS?PROFILES.getOrDefault(String.valueOf(Iris.getCurrentPackName()),""):"";}
    // Iris replaces the ShaderPack on reload. Resolve defaults once, independently of option order and timestamps.
    private static java.lang.ref.WeakReference<Object> previous=new java.lang.ref.WeakReference<>(null);
    private static InputProfile active;
    /** Active composite packs may expose a foliage material mask in colortex6.g. */
    private static volatile boolean nirProxy;
    static InputProfile profile(){
        if(!compatiblePack())return null;
        var pack=Iris.getCurrentPack().orElse(null);
        if(pack==null)return null;
        if(previous.get()!=pack){
            var settings=pack.getShaderPackOptions();
            var values=settings.getOptionValues();
            var options=new java.util.TreeMap<String,String>();
            for(String name:settings.getOptionSet().getBooleanOptions().keySet())
                options.put(name,Boolean.toString(values.getBooleanValueOrDefault(name)));
            for(String name:settings.getOptionSet().getStringOptions().keySet())
                options.put(name,values.getStringValueOrDefault(name));
            active=new InputProfile(CameraKit.INSTANCE.memory,InputProfile.key(profileId(),options));
            previous=new java.lang.ref.WeakReference<>(pack);
            LOG.info("OMT HDR input {} / {} options / {}",active.id,options.size(),active.reference()?"reference":"original");
        }
        return active;
    }
    // Snapshot on the render thread, never query Iris from a background writer.
    static String inputNote(int trimThirds){
        var p=profile();
        return p==null?"":p.id+" / "+(p.reference()?"pre-bloom":"original")
                +(p.automatic()==null?" / inputEV="+p.level()/1000.:" / chartV1 RGBmEV="+p.automatic().encode())+" / trimEV="+trimThirds+"/3";
    }
    static boolean compatiblePack() {return !profileId().isEmpty();}
    // This is deliberately separate from PROFILES. A point-star pass does not
    // imply that we can capture calibrated linear colour from the same pack.
    static StarTrailShader.Mode starMode(){
        if(shaders() && Iris.getPipelineManager().getPipelineNullable() instanceof StarTrailShader.SkyPipeline sky)
            return sky.omt$starMode();
        return StarTrailShader.Mode.NONE;
    }
    static boolean supportsStarTrails(){
        return starMode()!=StarTrailShader.Mode.NONE;
    }
    /** The private replay texture alpha carries a material-derived NIR proxy when true. */
    static boolean nirProxyAvailable() {return nirProxy && compatiblePack();}
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("OneMcooInTime");
    static boolean supportsHdr() {
        return shaders() && compatiblePack();
    }
    public static String prepare(String source) {
        if (!compatiblePack()) return source;
        // Complementary Unbound writes leaves as material mask 253 in colortex6.g.
        // Keep this contract narrow so an arbitrary post-process pack is never
        // presented as having spectral material information.
        // The preprocessed source can remove the leaves comparison under shader
        // options. The compatible pack contract is still narrow, so the presence
        // of colortex6 is enough to enable the exact 253 test in the capture code.
        boolean hasFoliageMask = source.contains("colortex6");
        nirProxy = hasFoliageMask;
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
        String alpha = hasFoliageMask
                ? "(mcooNirProxy ? (int(texelFetch(colortex6, ivec2(gl_FragCoord.xy), 0).g * 255.1) == 253 ? 1.0 : 0.0) : 0.0)"
                : "0.0";
        String capture = "\nif (mcooCapture) { gl_FragData[0] = vec4(color, " + alpha + "); return; }\n";
        if (bloom.find(end)) {
            // Retain the pack's attenuation of bright cores; scale only positive
            // spill, after the depth-dependent fog gain has already been removed.
            capture = "\nvec3 mcooBeforeBloom = color;\n" + source.substring(end,bloom.end()) + """

                    if (mcooCapture) {
                        vec3 spill = max(color - mcooBeforeBloom, vec3(0.0));
                        gl_FragData[0] = vec4(color - spill * (1.0 - mcooScatter), ALPHA);
                        return;
                    }
                    """.replace("ALPHA", alpha);
            end=bloom.end();
        }
        // Both branches return before the shader pack's creative grade. Reference also skips spatial bloom.
        capture="\nif (mcooCapture && mcooReference) { gl_FragData[0] = vec4(color * mcooInputGain, " + alpha + "); return; }\n"+capture;
        String result=source.substring(0, main.start()) + "uniform bool mcooCapture, mcooReference, mcooNirProxy;\nuniform vec3 mcooInputGain, mcooReplayEv;\nuniform float mcooScatter;\n"
                + source.substring(main.start(),point.end()) + capture + "\ncolor *= exp2(mcooReplayEv);\n" + source.substring(end);
        return InputProbe.prepare(result,false);
    }

    @FunctionalInterface interface Receiver {void accept(int texture,int width,int height);}
    // Replay for a shutter or layered viewfinder into a private float target. Restore the sampler
    // binding before drawing, then restore the normal branch before Iris draws.
    void replay(Receiver receiver,int capture, int mode, int count, int type, long offset) {
        replay(receiver,capture,mode,count,type,offset,null);
    }
    void replay(Receiver receiver,int capture,int mode,int count,int type,long offset,InputCalibration.Gain probe) {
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
            var profile=profile();
            int program=glGetInteger(GL_CURRENT_PROGRAM);
            glUniform1i(glGetUniformLocation(program,"mcooReference"),probe!=null || profile!=null && profile.reference()?1:0);
            glUniform1i(glGetUniformLocation(program,"mcooNirProxy"),nirProxyAvailable()?1:0);
            int gain=glGetUniformLocation(program,"mcooInputGain");
            if(probe!=null)glUniform3f(gain,probe.scale(0),probe.scale(1),probe.scale(2));
            else if(profile==null)glUniform3f(gain,1,1,1);
            else glUniform3f(gain,profile.channel(0),profile.channel(1),profile.channel(2));
            glUniform1i(capture, 1);
            glDrawElements(mode, count, type, offset);
            receiver.accept(replayTexture,width,height);
        } finally {
            glUniform1i(capture, 0);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);
            glBindTexture(GL_TEXTURE_2D, bound);
        }
    }
    @Override public void close(){
        if(replayTexture!=0) glDeleteTextures(replayTexture);
        if(replayFbo!=0) glDeleteFramebuffers(replayFbo);
        replayTexture=replayFbo=replayWidth=replayHeight=0;
    }
}
