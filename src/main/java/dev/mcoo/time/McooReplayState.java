package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** The optional adapter supplies a snapshot for one world render. Null leaves gameplay untouched. */
public final class McooReplayState {
    private static McooCameraState current;
    private static ReplayFilter filter=ReplayFilter.NONE;
    private static ReplayFilm film=ReplayFilm.OFF;
    private static ReplayLight light;
    private static ReplayMonitor monitor=ReplayMonitor.OFF;
    public static void monitor(ReplayMonitor preview){monitor=preview;}
    static ReplayMonitor monitor(){return monitor;}
    private static int frameNumber;
    private static ReplayOptics optics;
    private static ReplayProjection projection;
    private static java.util.function.BooleanSupplier lateLights=()->false;
    private static FrameInput afterLights;
    public static void lateLights(java.util.function.BooleanSupplier active){lateLights=active;}

    // Iris keeps the opaque depth texture alive through Vector3's lighting pass.
    // The HDR bridge also requests delivery here so the editor does not have
    // to replay geometry and capture depth from inside Iris's final draw.
    public static boolean needsFrame(){return current!=null || ReplayLog.active()!=null;}
    static boolean afterEditorLights(){return needsFrame() && lateLights.getAsBoolean();}
    public static void finishIris(FrameInput frame){
        if(afterEditorLights()){
            afterLights=frame;
        }else render(frame);
    }
    public static void finishLights(){
        var frame=afterLights;
        afterLights=null;
        if(frame!=null)render(frame);
        if(projection!=null)optics.finishOverlay(projection);
    }
    static boolean needsOverlay(){
        // A pending HDR/film pass may replace the display image entirely.
        // Hold that layer aside too, then composite once with the resolved focus.
        return !failed && current!=null && (afterLights!=null || projection!=null && projection.warped());
    }
    public static org.joml.Vector4f pickRay(org.joml.Vector4f ndc,float shiftY){
        return projection==null?ndc:projection.pick(ndc,current.canShift()?shiftY:0);
    }
    private static double fps=60;
    private static ReplayExposure.Reading reading;
    private static int kelvin=5600;
    private static ReplayExposure.Reading beforeTone;
    private static ReplayLinearMeter linear;
    private static boolean linearFailed,linearApplied;
    private static double distance=Double.NaN;
    private static boolean failed;
    private static Pick pick;
    private record Pick(ReplayFocus focus,java.util.function.DoubleConsumer result){}
    private McooReplayState(){}
    public static McooCameraState current(){return current;}
    public static ReplayFilter filter(){return filter;}
    public static ReplayFilm film(){return film;}
    static int frameNumber(){return frameNumber;}
    static void releaseLight(){if(light!=null)light.close();light=null;}
    public static void apply(McooCameraState value){
        current=value;monitor=ReplayMonitor.OFF;beforeTone=null;afterLights=null;filter=ReplayFilter.NONE;film=ReplayFilm.OFF;
        projection=null;ReplayOverlay.discard();
    }
    public static void apply(McooCameraState value,double rate){apply(value);fps=ReplayExposure.fps(rate);}
    public static void apply(McooCameraState value,double rate,ReplayFilter glass){apply(value,rate);filter=glass;}
    public static void apply(McooCameraState value,double rate,ReplayFilter glass,ReplayFilm stock,int frame){
        apply(value,rate,glass);film=stock;frameNumber=frame;
    }
    public static double aperture(){return beforeTone!=null?beforeTone.aperture():current.aperture();}
    public static boolean sceneLinear(){return current!=null && linearApplied;}
    public static ReplayExposure.Reading reading(){return current==null?null:reading;}
    public static int kelvin(){return kelvin;}
    public static double distance(){return current==null?Double.NaN:distance;}
    public static void requestFocus(ReplayFocus focus,java.util.function.DoubleConsumer result){pick=new Pick(focus,result);}
    public static void cancelFocus(){pick=null;}
    public static void reset(){
        apply(null);pick=null;reading=null;distance=Double.NaN;failed=linearApplied=linearFailed=false;
        ReplayOverlay.reset();
        if(optics!=null)optics.close();optics=null;
        if(linear!=null)linear.close();linear=null;
        releaseLight();
    }
    static void beforeToneMap(int mode,int count,int type,long offset){
        if(!IrisReplay.compatiblePack())return;
        int program=glGetInteger(GL_CURRENT_PROGRAM);
        int gain=glGetUniformLocation(program,"mcooReplayEv");
        if(gain<0)return;
        // Program uniforms persist across draws, track disable, and leaving the replay.
        glUniform3f(gain,0,0,0);
        beforeTone=null;
        var log=ReplayLog.active();
        if(log==null && (current==null || failed || !film.enabled()))releaseLight();
        if(current==null ? log==null : failed)return;
        if(film.enabled() || log!=null){
            try{
                if(light==null)light=new ReplayLight();
                light.capture(program,mode,count,type,offset);
            }catch(RuntimeException e){
                releaseLight();if(log!=null)log.fail(e);
                org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Linear replay input unavailable",e);
            }
        }
        if(current==null || linearFailed || current.exposure().mode()==ReplayExposure.Mode.LEGACY)return;
        try{
            double correction=0;
            if(current.exposure().metered() || current.whiteBalance().automatic()){
                int capture=glGetUniformLocation(program,"mcooCapture");
                if(capture<0)return;
                if(linear==null)linear=new ReplayLinearMeter();
                correction=linear.sample(capture,mode,count,type,offset);
            }
            beforeTone=current.exposure().solve(current,fps,correction);
            // The original Iris draw does not execute the capture branch used by metering and Log.
            var profile=IrisReplay.profile();
            float ev=(float)beforeTone.gainEv();
            if(profile==null)glUniform3f(gain,ev,ev,ev);
            else glUniform3f(gain,ev+profile.ev(0),ev+profile.ev(1),ev+profile.ev(2));
        }catch(RuntimeException e){
            linearFailed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Using display metering for this replay",e);
        }
    }
    public static void render(FrameInput frame){
        if(current==null){
            var log=ReplayLog.active();
            if(log==null)return;
            try{
                var target=net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget();
                int source=light==null?0:light.input(target.width,target.height);
                log.packNative(source,target.width,target.height);
            }catch(RuntimeException ex){log.fail(ex);}
            finally{if(light!=null)light.clear();}
            return;
        }
        if(failed)return;
        try{
            if(optics==null)optics=new ReplayOptics();
            var p=pick;pick=null;
            linearApplied=beforeTone!=null;
            double autoK=beforeTone!=null && current.whiteBalance().automatic()?linear.awbKelvin():Double.NaN;
            var result=optics.draw(current,frame,fps,p==null?null:p.focus,beforeTone,filter,autoK,film,light);
            beforeTone=null;
            reading=result.exposure();distance=result.focus();kelvin=result.kelvin();projection=result.projection();
            if(p!=null)p.result.accept(distance);
        }catch(RuntimeException ex){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").error("Replay optics disabled for this session",ex);
        }finally{if(light!=null)light.clear();}
    }
}
