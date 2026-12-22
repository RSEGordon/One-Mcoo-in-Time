package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** The optional adapter supplies a snapshot for one world render. Null leaves gameplay untouched. */
public final class McooReplayState {
    private static McooCameraState current;
    private static ReplayFilter filter=ReplayFilter.NONE;
    private static ReplayOptics optics;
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
    public static void apply(McooCameraState value){current=value;beforeTone=null;filter=ReplayFilter.NONE;}
    public static void apply(McooCameraState value,double rate){apply(value);fps=ReplayExposure.fps(rate);}
    public static void apply(McooCameraState value,double rate,ReplayFilter glass){apply(value,rate);filter=glass;}
    public static double aperture(){return beforeTone!=null?beforeTone.aperture():current.aperture();}
    public static boolean sceneLinear(){return current!=null && linearApplied;}
    public static ReplayExposure.Reading reading(){return current==null?null:reading;}
    public static int kelvin(){return kelvin;}
    public static double distance(){return current==null?Double.NaN:distance;}
    public static void requestFocus(ReplayFocus focus,java.util.function.DoubleConsumer result){pick=new Pick(focus,result);}
    public static void cancelFocus(){pick=null;}
    public static void reset(){
        apply(null);pick=null;reading=null;distance=Double.NaN;failed=linearApplied=linearFailed=false;
        if(optics!=null)optics.close();optics=null;
        if(linear!=null)linear.close();linear=null;
    }
    static void beforeToneMap(int mode,int count,int type,long offset){
        if(!IrisReplay.compatiblePack())return;
        int program=glGetInteger(GL_CURRENT_PROGRAM);
        int gain=glGetUniformLocation(program,"mcooReplayEv");
        if(gain<0)return;
        // Program uniforms persist across draws, track disable, and leaving the replay.
        glUniform1f(gain,0);
        beforeTone=null;
        if(current==null || failed)return;
        ReplayLog.capture(program,mode,count,type,offset);
        if(linearFailed || current.exposure().mode()==ReplayExposure.Mode.LEGACY)return;
        try{
            double correction=0;
            if(current.exposure().metered() || current.whiteBalance().automatic()){
                int capture=glGetUniformLocation(program,"mcooCapture");
                if(capture<0)return;
                if(linear==null)linear=new ReplayLinearMeter();
                correction=linear.sample(capture,mode,count,type,offset);
            }
            beforeTone=current.exposure().solve(current,fps,correction);
            glUniform1f(gain,(float)beforeTone.gainEv());
        }catch(RuntimeException e){
            linearFailed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Using display metering for this replay",e);
        }
    }
    public static void render(FrameInput frame){
        if(current==null || failed)return;
        try{
            if(optics==null)optics=new ReplayOptics();
            var p=pick;pick=null;
            linearApplied=beforeTone!=null;
            double autoK=beforeTone!=null && current.whiteBalance().automatic()?linear.awbKelvin():Double.NaN;
            var result=optics.draw(current,frame,fps,p==null?null:p.focus,beforeTone,filter,autoK);
            beforeTone=null;
            reading=result.exposure();distance=result.focus();kelvin=result.kelvin();
            if(p!=null)p.result.accept(distance);
        }catch(RuntimeException ex){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").error("Replay optics disabled for this session",ex);
        }
    }
}
