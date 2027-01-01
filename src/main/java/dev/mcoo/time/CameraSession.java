package dev.mcoo.time;

/** Per-viewfinder shooting state. UI panels and GPU objects never enter a saved bank. */
final class CameraSession {
    static final float INSTANT_FOCUS=65f*65/(8*.10f)/1000+.065f;
    static final float[] OLD_STOPS = {0,1.2f,1.8f,2.8f,4,5.6f,8,11,16,22};
    static final float[] STOPS = {0,.95f,1.2f,1.25f,1.4f,1.8f,2,2.5f,2.8f,3.5f,4,4.5f,5,5.6f,6.3f,7.1f,8,11,16,22};
    static final int F4=java.util.Arrays.binarySearch(STOPS,4f),F8=java.util.Arrays.binarySearch(STOPS,8f);
    static final float[] FIXED=java.util.Arrays.copyOf(STOPS,F8+1);
    static final float[] PIPE_STOPS={0,36};
    static final float[] TO16=java.util.Arrays.copyOf(STOPS,STOPS.length-1);
    static final float[] VENUS_STOPS=TO16.clone();
    static {VENUS_STOPS[VENUS_STOPS.length-1]=16*2.8f/2.9f;}
    // Nominal third-stop shutter dial. The zero sentinel is BULB (M only).
    static final double[] SPEEDS = {0,1./30,1./25,1./20,1./15,1./13,1./10,1./8,1./6,1./5,1./4,1./3.2,1./2.5,1./2,1./1.6,1./1.3,
            1,1.25,1/.6,2,2.5,1/.3,4,5,6,8,10,13,15,20,25,30,40,50,60,80,
            100,125,160,200,250,320,400,500,640,800,1000,1250,1600,2000,2500,3200,4000,5000,6400,8000};
    static final int ONE_SECOND=java.util.Arrays.binarySearch(SPEEDS,1.0);
    static final int DEFAULT_SPEED=java.util.Arrays.binarySearch(SPEEDS,250);
    // Keep the original eight positions stable in existing camera memories.
    static final int[] TEMPS = {5600,6500,7500,3200,4000,4800,0,-1,5500,2850,3600,4300,5000,0};
    static final String[] WB_NAMES={"日光","阴天","阴影","钨丝灯","白色荧光灯","清晨","自动 · 标准","自定义","闪光灯","白炽灯","暖白荧光灯","冷白荧光灯","日光荧光灯","自动 · 保留暖色"};
    static final int[] WB_BIAS={0,0,0,0,3,0,0,0,0,0,2,4,2,0};
    static final int CUSTOM=7;
    static final String[] LOOKS = {"标准", "浓彩", "电影", "黑白", "人像", "风光", "鲜艳", "中性", "清透", "柔和", "怀旧", "硬调黑白"};
    float focal=18,zoomTarget=18;
    long lastZoom;
    int stop = F4, speed = DEFAULT_SPEED;
    int sensitivity=Exposure.BASE, white;
    CameraMenu.Dial dial=CameraMenu.Dial.PHOTO;
    private record BodyState(float focal,int stop,int speed,int white,int look,int thirds,int drive,Exposure exposure,
                             CameraMenu.Dial dial,Optics optics,Focus focus,TimedDrive timing,Recipe recipe,boolean grid) {}
    private final java.util.EnumMap<CameraKit.Body,BodyState> bodies=new java.util.EnumMap<>(CameraKit.Body.class);
    boolean grid;
    Exposure ae=new Exposure();
    Recipe recipe=Recipe.PRESETS[0];
    Optics optics = new Optics();
    final CameraKit kit;
    CameraSession(CameraKit kit){
        this.kit=kit;
        if(kit.phone){
            focal=zoomTarget=PhoneLayout.NORMAL;
            ae.mode=Exposure.Mode.AUTO;
            ae.autoIso=true;
            white=6; // Auto white balance also in portrait, fast shutter and night modes.
        }
    }
    final ActionRig actionRig=new ActionRig();
    TimedDrive timing=new TimedDrive();
    int thirds,look,drive;
    Focus af=new Focus();
    String bank(){return (kit.action()?"ACTION.":"")+dial.name();}
    void store(String slot) {
        var m=new CameraMemory(kit.memory,slot);
        m.put("isoScale",2);
        ae.store(m);
        if(kit.action())actionRig.store(m);
        recipe.store(kit.memory,"memory."+slot+".recipe.");
        m.put("mode",ae.mode);m.put("f100",Math.round(STOPS[stop]*100));m.put("speed",speed);m.put("iso",sensitivity);
        m.put("lensCorrections",(optics.correctWarp?1:0)|(optics.correctShade?2:0)|(optics.correctColor?4:0)|(optics.correctBreath?8:0));
        m.put("auto",ae.autoIso);m.put("low",ae.minIso);m.put("high",ae.maxIso);m.put("floor",ae.minSpeed);
        m.put("ev",thirds);m.put("wb",white);m.put("look",look);m.put("zebra",ae.zebra);m.put("signal",ae.signal);
        m.put("meter",kit.meter);m.put("grid",grid);m.put("focus",af.mode);m.put("area",af.area);
        m.put("target",af.target);m.put("peak",af.peaking);m.put("steady",timing.stabilization);m.put("timer",drive);
        m.put("still",dial==CameraMenu.Dial.PHOTO);
        if(dial==CameraMenu.Dial.PHOTO) {
            m.put("aspect",timing.aspect);m.put("size",timing.size);m.put("noise",timing.noise);m.put("burst",timing.burst);
            m.put("landscape",timing.landscape);m.put("portrait",timing.portrait);
            m.put("stack",timing.stack);m.put("step",timing.step);m.put("planes",timing.planes);m.put("span",timing.span);
        }
    }
    boolean restore(String slot) {
        var m=new CameraMemory(kit.memory,slot);
        if(!m.has("mode"))return false;
        try {recipe=Recipe.read(kit.memory,"memory."+slot+".recipe.");}catch(NumberFormatException e){recipe=Recipe.PRESETS[0];}
        int corrections=m.get("lensCorrections",7,0,15);
        optics.correctWarp=(corrections&1)!=0;optics.correctShade=(corrections&2)!=0;
        optics.correctColor=(corrections&4)!=0;optics.correctBreath=(corrections&8)!=0;
        ae=new Exposure();ae.mode=m.option("mode",Exposure.Mode.A);
        ae.restore(m);
        if(kit.action())actionRig.restore(m);
        float legacy=OLD_STOPS[m.get("stop",4,1,OLD_STOPS.length-1)];
        stop=java.util.Arrays.binarySearch(STOPS,m.get("f100",Math.round(100*legacy),95,2200)/100f);
        if(stop<0)stop=F4;
        speed=m.get("speed",DEFAULT_SPEED,0,SPEEDS.length-1);
        int shift=m.has("isoScale")?0:Exposure.BASE, last=Exposure.ISOS.length-1-shift;
        sensitivity=m.get("iso",Exposure.BASE-shift,0,last)+shift;
        ae.autoIso=m.flag("auto");ae.minIso=m.get("low",Exposure.BASE-shift,0,last)+shift;
        ae.maxIso=m.get("high",Math.max(ae.minIso,Exposure.AUTO_MAX)-shift,ae.minIso-shift,last)+shift;
        ae.minSpeed=m.get("floor",0,0,Exposure.MINIMUM.length-1);
        thirds=m.get("ev",0,-12,12);white=m.get("wb",0,0,TEMPS.length-1);
        look=m.get("look",0,0,LOOKS.length-1);ae.zebra=m.get("zebra",0,0,Exposure.ZEBRA.length-1);
        ae.signal=m.get("signal",0,0,2);kit.meter=m.get("meter",3,0,3);grid=m.flag("grid");
        af.area=m.option("area",Focus.Area.WIDE);af.target=m.option("target",Focus.Target.AUTO);
        af.select(m.option("focus",Focus.Mode.CONTINUOUS));af.peaking=m.flag("peak");
        timing.stabilization=m.get("steady",0,0,2);drive=m.get("timer",0,0,2);
        if(dial==CameraMenu.Dial.PHOTO && m.flag("still")) {
            timing.aspect=m.get("aspect",0,0,TimedDrive.RATIOS.length-1);timing.size=m.get("size",0,0,TimedDrive.EDGES.length-1);
            timing.landscape=m.get("landscape",timing.aspect<6?timing.aspect:0,0,5);
            timing.portrait=m.get("portrait",timing.aspect>=6?timing.aspect:6,6,TimedDrive.RATIOS.length-1);
            timing.noise=m.get("noise",0,0,TimedDrive.SAMPLES.length-1);timing.burst=m.get("burst",0,0,2);
            timing.stack=timing.burst!=0 || timing.noise!=0?TimedDrive.Stack.OFF:m.option("stack",TimedDrive.Stack.OFF);
            timing.step=m.get("step",2,1,3);timing.planes=m.get("planes",5,3,15);timing.span=m.get("span",2,1,4);
            if(timing.burst!=0 || drive!=0 || timing.stack!=TimedDrive.Stack.OFF)timing.intervalPhotos=false;
        }
        if(kit.action())panFocus();
        return true;
    }
    private void panFocus(){
        af.select(Focus.Mode.MANUAL);af.manualDistance(2.5f);af.center();
        af.peaking=false;af.zoom=0;af.target=Focus.Target.OFF;
        if(timing.stack.focus())timing.stack=TimedDrive.Stack.OFF;
        timing.continuous=false;
    }
    void resetShooting() {
        optics=new Optics();af=new Focus();timing=new TimedDrive();ae=new Exposure();
        if(kit.digital())recipe=Recipe.PRESETS[0];
        if(kit.body==CameraKit.Body.FILM){
            kit.filmManual=!kit.filmAutoMeter;
            if(kit.filmManual)ae.mode=Exposure.Mode.M;
        }
        thirds=look=white=drive=0;
        sensitivity=Exposure.BASE;stop=F4;speed=DEFAULT_SPEED;focal=18;
        fitLens();
    }
    void switchBody(CameraKit.Body next) {
        if(kit.digital())store(bank());
        bodies.put(kit.body,new BodyState(focal,stop,speed,white,look,thirds,drive,ae,dial,optics,af,timing,recipe,grid));
        grid=false;
        actionRig.reset();
        kit.switchBody(next);
        var state=bodies.get(next);
        if(state==null) {
            zoomTarget=focal=next==CameraKit.Body.FILM?50:18;stop=F4;speed=DEFAULT_SPEED;white=look=thirds=drive=0;
            recipe=Recipe.PRESETS[0];ae=new Exposure();dial=CameraMenu.Dial.PHOTO;optics=new Optics();af=new Focus();timing=new TimedDrive();
            fitLens();
            if(kit.digital())restore(bank());
            else if(next==CameraKit.Body.FILM && kit.filmManual)ae.mode=Exposure.Mode.M;
        } else {
            focal=zoomTarget=state.focal;stop=state.stop;speed=state.speed;white=state.white;look=state.look;thirds=state.thirds;drive=state.drive;
            ae=state.exposure;dial=state.dial;optics=state.optics;af=state.focus;timing=state.timing;
            recipe=state.recipe;grid=state.grid;
        }
    }
    void fitLens() {
        kit.fitMount();
        focal=zoomTarget=Math.clamp(focal,kit.lens.min,kit.lens.max);
        optics.blades=kit.body==CameraKit.Body.INSTANT || kit.lens==LensSpec.FREE?6:kit.lens.blades;
        optics.profile(kit.lens,kit.body==CameraKit.Body.INSTANT);
        af.minimum=optics.minimum();
        if(kit.action())panFocus();
        if(!kit.digital()){
            af.area=Focus.Area.CENTER;af.target=Focus.Target.OFF;af.peaking=false;af.zoom=0;
            af.select(Focus.Mode.MANUAL);
            // 65 mm at f/8, 0.10 mm acceptable circle on the instant print.
            if(kit.body!=CameraKit.Body.FILM)af.manualDistance(INSTANT_FOCUS);
        }
        if(af.manual())af.manualDistance(af.plane);
        af.center();
    }
}
