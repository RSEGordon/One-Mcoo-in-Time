package dev.mcoo.time;

/** Screen-space AF for replays. Points are normalized to the picture, top left origin. */
public record ReplayFocus(Mode mode,Area area,double x,double y) {
    public enum Mode {
        MF("MF · 手动"), SINGLE("AF-S · 单次"), CONTINUOUS("AF-C · 连续"), DMF("DMF · 自动后微调");
        public final String label;
        Mode(String label){this.label=label;}
    }
    public enum Area {
        CENTER("中心"), WIDE("广域"), SPOT("单点");
        public final String label;
        Area(String label){this.label=label;}
    }
    public static final ReplayFocus MANUAL=new ReplayFocus(Mode.MF,Area.CENTER,.5,.5);
    public ReplayFocus {
        if(mode==null)mode=Mode.MF;
        if(area==null)area=Area.CENTER;
        x=Double.isFinite(x)?Math.clamp(x,0,1):.5;
        y=Double.isFinite(y)?Math.clamp(y,0,1):.5;
    }
    public boolean continuous(){return mode==Mode.CONTINUOUS;}
    public boolean single(){return mode==Mode.SINGLE || mode==Mode.DMF;}
    public ReplayFocus point(double u,double v){return new ReplayFocus(mode,Area.SPOT,u,v);}
    public ReplayFocus interpolate(ReplayFocus next,double t){
        if(mode!=next.mode || area!=Area.SPOT || next.area!=Area.SPOT)return this;
        return point(x+(next.x-x)*t,y+(next.y-y)*t);
    }
}
