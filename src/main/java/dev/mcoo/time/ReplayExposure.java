package dev.mcoo.time;

/** Replay settings are authored values. A reading is transient, never written back to the timeline. */
public record ReplayExposure(Mode mode,boolean autoIso,double iso,double nd,double angle) {
    public enum Mode {
        M("M · 手动"), A("A · 光圈优先"), S("S · 快门优先"), P("P · 程序自动"),
        AUTO("AUTO · 全自动"), LEGACY("独立 EV · 旧版");
        public final String label;
        Mode(String label){this.label=label;}
        public boolean manualIris(){return this==M || this==A || this==LEGACY;}
        public boolean manualTime(){return this==M || this==S || this==LEGACY;}
    }
    public static final ReplayExposure DEFAULT=new ReplayExposure(Mode.M,true,400,0,180);
    public static final ReplayExposure LEGACY=new ReplayExposure(Mode.LEGACY,false,400,0,0);
    public static final int MIN_ISO=100, MAX_ISO=6400;
    public ReplayExposure {
        if(mode==null)mode=Mode.LEGACY;
        iso=Double.isFinite(iso)?Math.clamp(iso,50,204800):400;
        nd=Double.isFinite(nd)?Math.clamp(nd,0,12):0;
        angle=Double.isFinite(angle) && angle>0?Math.clamp(angle,1,360):0;
    }
    public boolean automaticIso(){return mode==Mode.AUTO || mode!=Mode.LEGACY && autoIso;}
    public boolean metered(){return mode!=Mode.LEGACY && (mode!=Mode.M || autoIso);}
    public static double fps(double value){return Double.isFinite(value) && value>0?value:60;}
    public double seconds(double shutter,double rate){return angle>0?angle/(360*fps(rate)):shutter;}
    public record Reading(double aperture,double seconds,double iso,double gainEv,double errorEv,double fps) {
        public boolean limited(){return Math.abs(errorEv)>.05;}
    }
    // The input already has the pack's exposure. Unity here is F4, 1/60, ISO 400, no ND.
    private static final double BASE=400./(60*16);
    private static double stops(double value){return Math.log(value)/Math.log(2);}
    public Reading solve(McooCameraState key,double frameRate,double meterEv){
        double fps=fps(frameRate),ev=key.exposureCompensation();
        if(mode==Mode.LEGACY)return new Reading(key.aperture(),key.shutterSpeed(),iso,ev,0,fps);
        double meter=Double.isFinite(meterEv)?Math.clamp(meterEv,-4,4):0;
        double target=ev+(metered()?meter:0);
        double loss=key.lens().transmission;
        double demand=BASE*loss*loss*Math.pow(2,target+nd);
        double min=key.minAperture(),max=key.maxAperture();
        double iris=key.aperture(),time=seconds(key.shutterSpeed(),fps);
        double longest=1/fps,shortest=Math.min(longest,1./16000);
        double gain=automaticIso()?MIN_ISO:iso;
        if(!mode.manualTime() && !mode.manualIris()){
            // Program line favours a 180 degree shutter, then trades time for light at lens limits.
            time=.5/fps;
        }else if(mode.manualTime())time=Math.min(time,longest);
        if(!mode.manualIris())iris=Math.clamp(Math.sqrt(time*gain/demand),min,max);
        if(!mode.manualTime()){
            double desired=demand*iris*iris/gain;
            double preferred=automaticIso()?.5/fps:longest;
            time=Math.clamp(desired,Math.min(shortest,preferred),preferred);
        }
        if(automaticIso()){
            gain=Math.clamp(demand*iris*iris/time,MIN_ISO,MAX_ISO);
            if(!mode.manualTime() && gain==MAX_ISO)time=Math.min(longest,demand*iris*iris/gain);
        }
        double actual=stops(time*gain/(BASE*iris*iris*loss*loss))-nd;
        if(!metered())actual+=ev;
        return new Reading(iris,time,gain,actual,metered()?actual-target:0,fps);
    }
}
