package dev.mcoo.time;

/** Removable optical glass and an optional display recipe. ND stays on its own exposure track. */
public record ReplayFilter(Kind kind,int grade,int strength,int preset) {
    public enum Kind {
        NONE("无"),BLACK("黑柔"),WHITE("白柔"),STAR("星光镜");
        public final String label;
        Kind(String label){this.label=label;}
    }
    public static final ReplayFilter NONE=new ReplayFilter(Kind.NONE,1,2);
    public ReplayFilter(Kind kind,int grade,int strength){this(kind,grade,strength,0);}
    public ReplayFilter {
        if(kind==null)kind=Kind.NONE;
        grade=kind==Kind.NONE?1:Math.clamp(grade,0,kind==Kind.STAR?2:3);
        strength=kind==Kind.STAR?Math.clamp(strength,0,3):2;
        if(preset<0 || preset>=Recipe.PRESETS.length)preset=0;
    }
    public static int presetCount(){return Recipe.PRESETS.length;}
    public String presetName(){return Recipe.NAMES[preset];}
    public ReplayFilter withPreset(int value){return new ReplayFilter(kind,grade,strength,value);}
    Recipe recipe(){return Recipe.PRESETS[preset];}
    public int spikes(){return 4+2*grade;}
    public String spec(){return kind==Kind.STAR?spikes()+" 线":grade==3?"1":"1/"+(8>>grade);}
    public String intensityLabel(){return Optics.STARS[strength];}
    public float diffraction(double aperture,double open){
        return kind==Kind.STAR?Optics.crossScreen((float)aperture,(float)open,strength):0;
    }
    void apply(Optics optics){
        optics.diffuser=switch(kind){case NONE->0;case BLACK->1;case WHITE->2;case STAR->3;};
        optics.grade=grade;
    }
}
