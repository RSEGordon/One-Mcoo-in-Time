package dev.mcoo.time;

/** The optional adapter supplies a snapshot for one world render. Null leaves gameplay untouched. */
public final class McooReplayState {
    private static McooCameraState current;
    private static ReplayOptics optics;
    private static boolean failed;
    private McooReplayState(){}
    public static McooCameraState current(){return current;}
    public static void apply(McooCameraState value){current=value;}
    public static void reset(){current=null;failed=false;if(optics!=null)optics.close();optics=null;}
    public static void render(FrameInput frame){
        if(current==null || failed)return;
        try{
            if(optics==null)optics=new ReplayOptics();
            optics.draw(current,frame);
        }catch(RuntimeException ex){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").error("Replay optics disabled for this session",ex);
        }
    }
}
