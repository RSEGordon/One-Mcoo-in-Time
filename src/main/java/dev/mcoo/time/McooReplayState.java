package dev.mcoo.time;

/** The optional adapter supplies a snapshot for one world render. Null leaves gameplay untouched. */
public final class McooReplayState {
    private static McooCameraState current;
    private static ReplayOptics optics;
    private static boolean failed;
    private static Pick pick;
    private record Pick(float x,float y,java.util.function.DoubleConsumer result){}
    private McooReplayState(){}
    public static McooCameraState current(){return current;}
    public static void apply(McooCameraState value){current=value;}
    public static void requestFocus(float x,float y,java.util.function.DoubleConsumer result){pick=new Pick(x,y,result);}
    public static void cancelFocus(){pick=null;}
    public static void reset(){current=null;pick=null;failed=false;if(optics!=null)optics.close();optics=null;}
    public static void render(FrameInput frame){
        if(current==null || failed)return;
        try{
            if(optics==null)optics=new ReplayOptics();
            optics.draw(current,frame);
            if(pick!=null){
                var p=pick;pick=null;
                double depth=Double.NaN;
                try{depth=optics.measure(current,frame,p.x,p.y);}
                catch(RuntimeException e){org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Replay focus read failed",e);}
                p.result.accept(depth);
            }
        }catch(RuntimeException ex){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").error("Replay optics disabled for this session",ex);
        }
    }
}
