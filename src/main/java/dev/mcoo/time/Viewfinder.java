package dev.mcoo.time;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;

public final class Viewfinder extends Screen {
    enum Setting {
        MODE("曝光模式"), SHUTTER("快门"), APERTURE("光圈"), ISO("感光度"), EV("曝光补偿"),
        WB("白平衡"), LOOK("风格"), DRIVE("拍摄模式"), FORMAT("影像格式"), GRID("构图线");
        final String title;
        Setting(String title) { this.title = title; }
    }
    private static final float[] OLD_STOPS = {0,1.2f,1.8f,2.8f,4,5.6f,8,11,16,22};
    private static final float[] STOPS = {0,.95f,1.2f,1.25f,1.4f,1.8f,2,2.5f,2.8f,3.5f,4,4.5f,5,5.6f,6.3f,7.1f,8,11,16,22};
    private static final int F4=java.util.Arrays.binarySearch(STOPS,4f),F8=java.util.Arrays.binarySearch(STOPS,8f);
    private static final float[] FIXED=java.util.Arrays.copyOf(STOPS,F8+1);
    private static final float[] PIPE_STOPS={0,36};
    private static final float[] TO16=java.util.Arrays.copyOf(STOPS,STOPS.length-1);
    private static final float[] VENUS_STOPS=TO16.clone();
    static {VENUS_STOPS[VENUS_STOPS.length-1]=16*2.8f/2.9f;}
    // Nominal third-stop shutter dial. The zero sentinel is BULB (M only).
    private static final double[] SPEEDS = {0,1./30,1./25,1./20,1./15,1./13,1./10,1./8,1./6,1./5,1./4,1./3.2,1./2.5,1./2,1./1.6,1./1.3,
            1,1.25,1/.6,2,2.5,1/.3,4,5,6,8,10,13,15,20,25,30,40,50,60,80,
            100,125,160,200,250,320,400,500,640,800,1000,1250,1600,2000,2500,3200,4000,5000,6400,8000};
    private static final int DEFAULT_SPEED=java.util.Arrays.binarySearch(SPEEDS,250);
    // Keep the original eight positions stable in existing camera memories.
    static final int[] TEMPS = {5600,6500,7500,3200,4000,4800,0,-1,5500,2850,3600,4300,5000,0};
    static final String[] WB_NAMES={"日光","阴天","阴影","钨丝灯","白色荧光灯","清晨","自动 · 标准","自定义","闪光灯","白炽灯","暖白荧光灯","冷白荧光灯","日光荧光灯","自动 · 保留暖色"};
    private static final int[] WB_BIAS={0,0,0,0,3,0,0,0,0,0,2,4,2,0};
    static final int CUSTOM=7;
    static final String[] LOOKS = {"标准", "浓彩", "电影", "黑白", "人像", "风光", "鲜艳", "中性", "清透", "柔和", "怀旧", "硬调黑白"};
    private float focal=18,zoomTarget=18;
    private long lastZoom;
    private int stop = F4, speed = DEFAULT_SPEED;
    int sensitivity=Exposure.BASE, white;
    CameraMenu.Dial dial=CameraMenu.Dial.PHOTO;
    final CameraMenu settings=new CameraMenu();
    final Album album=new Album();
    private record BodyState(float focal,int stop,int speed,int white,int look,int thirds,int drive,Exposure exposure,
                             CameraMenu.Dial dial,Optics optics,Focus focus,TimedDrive timing,Recipe recipe,boolean grid) {}
    private final java.util.EnumMap<CameraKit.Body,BodyState> bodies=new java.util.EnumMap<>(CameraKit.Body.class);
    boolean grid, menu, help,hub;
    CameraMenu.Item picker;
    int draft;
    private int rolling;
    private long rollTime;
    private void roll(float delta){
        playing=0;
        rig=new Pose(rig.pan,rig.tilt,rig.roll+delta,rig.x,rig.y,rig.z);
    }
    void aspect(int index){
        timing.aspect=index;
        if(index>=6)timing.portrait=index;else timing.landscape=index;
        if(!inFrame(af.x,af.y))af.center();
        overlay.invalidate();
    }
    Exposure ae=new Exposure();
    Recipe recipe=Recipe.PRESETS[0];
    private String lastProfile="";
    private int offset;
    int calibration(){
        if(!kit.digital())return 0;
        String profile=Capture.profileId();
        if(!profile.equals(lastProfile)) {
            lastProfile=profile;offset=new CameraMemory(kit.memory,"profile").get(profile,0,-12,12);
        }
        return offset;
    }
    void calibrate(int value){
        calibration();if(lastProfile.isEmpty())return;
        new CameraMemory(kit.memory,"profile").put(lastProfile,value);offset=value;
        histogram.correction=0;
    }
    void recipeFile(boolean export){
        try {
            if(export)recipe.exportFile();else recipe=Recipe.importFile();
            notify(export?"配方已导出 · recipe.properties":"配方已载入");
        } catch(java.io.IOException|IllegalArgumentException e){notify("无法读写配方 · recipe.properties");}
    }
    int page;
    Optics optics = new Optics();
    final CameraKit kit = CameraKit.INSTANCE;
    final Controls controls=new Controls(kit);
    final Equipment equipment = new Equipment();
    final ActionInput action=new ActionInput();
    final ActionRig actionRig=new ActionRig();
    final Mechanism mechanism=new Mechanism();
    final HandMeter handMeter=new HandMeter();
    final FilterTray filters=new FilterTray();
    final Flash flash=new Flash();
    final MediaFolders folders=new MediaFolders();
    final ColorPanel colorPanel=new ColorPanel();
    final QuickGuide guide=new QuickGuide();
    int starLevel(){return kit.ui.get("stars."+kit.body,2,0,Optics.STARS.length-1);}
    void starLevel(int level){kit.ui.put("stars."+kit.body,level);overlay.invalidate();}
    boolean focusBand;
    boolean film(){return kit.body==CameraKit.Body.FILM;}
    void autoMeter(boolean enabled){
        kit.filmAutoMeter=enabled;
        ae.locked=false;
        mode(enabled?Exposure.Mode.A:Exposure.Mode.M);
        histogram.sampled=0;
        if(!enabled)histogram.correction=0;
        kit.save();overlay.invalidate();
    }
    void showMeter(){
        if(!film() || Capture.busy() || countdown!=0)return;
        rolling=0;touching=middle=false;playing=0;
        handMeter.show(this);overlay.invalidate();
    }
    String signing;
    void editSignature(){signing=kit.signature;overlay.invalidate();}
    private boolean actionLive(){return kit.action() && !menu && !settings.open && !album.open && !help && !equipment.open && !filters.open && !colorPanel.open && !folders.open;}
    public boolean actionMove(double x,double y){return actionLive() && action.move(x,y);}
    public boolean actionClick(int button,int state){
        if(!actionLive() || !action.captured)return false;
        if(button==GLFW_MOUSE_BUTTON_LEFT){
            if(state==GLFW_PRESS)shutterButton();
            else if(Capture.drive()!=null && (Capture.drive().duration<0 || Capture.drive().mode==TimedDrive.Mode.BURST))Capture.stopDrive(true);
        }else if(state==GLFW_PRESS && button==GLFW_MOUSE_BUTTON_RIGHT)af.touch(.5f,.5f);
        return true;
    }
    final LightLayers layers=new LightLayers();
    TimedDrive timing=new TimedDrive();
    private boolean delayedMovie;
    private int pressedTrigger=-1;
    private boolean middle;
    int thirds, look, display, selected, drive;
    float bank;
    Focus af=new Focus();
    private boolean touching;
    private float touchLeft,touchBottom;
    long countdown, flashUntil, noticeUntil;
    String notice, previousStatus;
    final PhotoPass pass = new PhotoPass();
    final Histogram histogram = new Histogram();
    final FinderDisplay overlay = new FinderDisplay();
    private record Pose(float pan, float tilt, float roll, float x, float y, float z) {}
    private static final Pose ZERO = new Pose(0,0,0,0,0,0);
    private Pose rig = ZERO, start, end;
    long playing;

    public Viewfinder() {
        super(Component.literal("One Mcoo in Time"));
        flash.load(kit);
        if(kit.digital())restore(bank());
        else if(kit.body==CameraKit.Body.FILM && kit.filmManual)ae.mode=Exposure.Mode.M;
        fitLens();
    }
    boolean waist(){return kit.body==CameraKit.Body.FILM && kit.waist && !kit.rangefinder;}
    boolean rf(){return film() && kit.rangefinder && !menu && !help && !settings.open && !equipment.open;}
    void finder(int i){
        kit.waist=i==1;kit.rangefinder=i==2;
        if(kit.rangefinder)screen(2);else if(kit.screen==2)screen(1);
        af.center();overlay.invalidate();
    }
    void filmGate(int index){
        if(!kit.canChange()){notify(kit.blockedChange());return;}
        kit.changeGate(CameraKit.Gate.values()[index]);ae.locked=false;histogram.sampled=0;fitLens();
        notify(kit.gate.title+"    "+kit.gate.specs());overlay.invalidate();
    }
    int focusScreen(){return kit.body==CameraKit.Body.FILM && af.manual()?kit.screen:0;}
    void screen(int i){
        kit.screen=i;
        kit.rangefinder=i==2;
        if(kit.rangefinder)kit.waist=false;
        af.center();
        overlay.invalidate();
    }
    private String bank(){return (kit.action()?"ACTION.":"")+dial.name();}
    private void store(String slot) {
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
    private boolean restore(String slot) {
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
        histogram.correction=0;
        return true;
    }
    void setDial(CameraMenu.Dial next) {
        if(next==dial || !kit.digital()) return;
        store(bank());dial=next;
        if(!restore(bank())) {drive=0;ae.locked=false;}
        overlay.invalidate();
    }
    void memory(int index,boolean write) {
        if(!kit.digital() || Capture.recordingLabel()!=null)return;
        String key=(kit.action()?"ACTION.":"")+"C"+index;
        if(write) {store(key);kit.save();notify(key+"  已注册拍摄设置");}
        else if(restore(key)) notify(key+"  已调用拍摄设置");
        else notify(key+"  尚未注册");
        overlay.invalidate();
    }
    void changeBody(CameraKit.Body next) {
        if(next==kit.body) return;
        handMeter.close();touching=focusBand=false;display=0;
        rolling=0;
        if(kit.digital())store(bank());
        bodies.put(kit.body,new BodyState(focal,stop,speed,white,look,thirds,drive,ae,dial,optics,af,timing,recipe,grid));
        playing=0;rig=ZERO;start=end=null;steadyPan=steadyTilt=0;actionRig.reset();grid=false;
        kit.switchBody(next);
        flash.load(kit);
        var state=bodies.get(next);
        if(state==null) {
            focal=next==CameraKit.Body.FILM?50:18;stop=F4;speed=DEFAULT_SPEED;white=look=thirds=drive=0;
            recipe=Recipe.PRESETS[0];ae=new Exposure();dial=CameraMenu.Dial.PHOTO;optics=new Optics();af=new Focus();timing=new TimedDrive();fitLens();
            if(kit.digital())restore(bank());
            else if(next==CameraKit.Body.FILM && kit.filmManual)ae.mode=Exposure.Mode.M;
        } else {
            focal=zoomTarget=state.focal;stop=state.stop;speed=state.speed;white=state.white;look=state.look;thirds=state.thirds;drive=state.drive;
            ae=state.exposure;dial=state.dial;optics=state.optics;af=state.focus;timing=state.timing;
            recipe=state.recipe;grid=state.grid;
        }
        histogram.correction=0;histogram.sampled=0;overlay.invalidate();
    }
    public boolean externalMount(){return kit.action() && actionRig.selected()!=0;}
    public static Viewfinder active() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null) return null;
        if (mc.gui.screen() instanceof CameraScreen panel) return panel.finder;
        return mc.gui.screen() instanceof Viewfinder v ? v : null;
    }
    @Override protected void init() { Capture.recoverRolls();Capture.connectClair(); previousStatus = Capture.status; overlay.invalidate();action.sync(actionLive()); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {}
    void notify(String text) { notice = text; noticeUntil = System.nanoTime() + 1_600_000_000L;overlay.invalidate(); }
    @Override public void tick() {
        mechanism.tick();
        if(!touching && af.consumeConfirmation() && kit.digital() && dial==CameraMenu.Dial.PHOTO
                && Capture.recordingLabel()==null && Capture.drive()==null && !album.open && !equipment.open
                && !settings.open && !menu && !help && !folders.open && !colorPanel.open && !filters.open && !flash.open)
            Mechanism.focus();
        action.sync(actionLive());
        Capture.expire();
        String status = Capture.status;
        if (!status.equals(previousStatus)) {
            previousStatus = status;
            if (Capture.drive()==null && !status.startsWith("S-Log3 /") && !status.startsWith("MP4 /") && !status.startsWith("正在")) notify(status.startsWith("已保存") ? "已保存" : status);
        }
        if (countdown != 0 && System.nanoTime() >= countdown) {
            if(delayedMovie && dial==CameraMenu.Dial.MOVIE) {
                countdown=0; delayedMovie=false; Capture.toggleRecording();
            } else shoot();
        }
        if (minecraft.player == null) onClose();
    }
    @Override public void removed() {
        colorPanel.cancel(this);folders.open=false;hub=help=false;
        handMeter.close();
        rolling=0;picker=null;
        action.sync(false);
        if(kit.digital())store(bank());
        kit.save();
        album.close();
        layers.close();
        Capture.closeCamera();
        countdown = playing = 0;
        middle = touching = false;
        pressedTrigger=-1;
        overlay.close(); histogram.close(); pass.close();
        super.removed();
    }
    void fitLens() {
        kit.fitMount();
        focal=zoomTarget=Math.clamp(focal,kit.lens.min,kit.lens.max);
        optics.blades=kit.body==CameraKit.Body.INSTANT || kit.lens==CameraKit.Lens.FREE?6:kit.lens.blades;
        optics.profile(kit.lens,kit.body==CameraKit.Body.INSTANT);
        af.minimum=optics.minimum();
        if(!kit.digital()){
            af.area=Focus.Area.CENTER;af.target=Focus.Target.OFF;af.peaking=false;af.zoom=0;
            af.select(Focus.Mode.MANUAL);
            // 65 mm at f/8, 0.10 mm acceptable circle on the instant print.
            if(!film())af.manualDistance(65f*65/(8*0.10f)/1000+.065f);
        }
        if(af.manual())af.manualDistance(af.plane);
        af.center();
        overlay.invalidate();
    }
    float mm() {return kit.body==CameraKit.Body.INSTANT?65:focal;}
    String focalLabel(){float rounded=Math.round(mm()*10)/10f;return rounded==(int)rounded?Integer.toString((int)rounded):Float.toString(rounded);}
    void zoom(double amount){
        if(kit.body==CameraKit.Body.INSTANT || kit.lens.min==kit.lens.max)return;
        zoomTarget=(float)Math.clamp(zoomTarget*Math.exp(amount*.085),kit.lens.min,kit.lens.max);
        if(equipment.open)focal=zoomTarget;
    }
    private void updateZoom(){
        long now=System.nanoTime();float dt=Math.clamp((now-lastZoom)*1e-9f,0f,.1f);lastZoom=now;
        if(Capture.drive()!=null || countdown!=0){zoomTarget=focal;return;}
        if(focal==zoomTarget)return;
        focal=mix(focal,zoomTarget,(float)-Math.expm1(-dt/.065));
        if(Math.abs(focal-zoomTarget)<.005f)focal=zoomTarget;
    }
    boolean shiftLens(){return kit.lens==CameraKit.Lens.SHIFT;}
    float shiftU(){return shiftLens()?optics.shiftX/sensorWidth():0;}
    float shiftV(){var win=minecraft.getWindow();return shiftLens()?optics.shiftY/sensorWidth()*win.getWidth()/Math.max(1,win.getHeight()):0;}
    float sensorWidth() {
        if(!kit.digital()) {
            var win=minecraft.getWindow();float aspect=(float)win.getWidth()/Math.max(1,win.getHeight());
            return kit.body==CameraKit.Body.INSTANT?62*Math.max(1,aspect):(float)Math.max(kit.gate.width,kit.gate.height*aspect);
        }
        if(kit.lens.super35())return 24.9f;
        return kit.action()?36:Exposure.WIDTHS[ae.sensor];
    }
    double photoRatio(int w,int h) {
        if(timing.aspect!=0)return TimedDrive.RATIOS[timing.aspect];
        return kit.lens.squeeze>1?(double)w/h*kit.lens.squeeze:0;
    }
    boolean masked(){return kit.stock()!=null || dial==CameraMenu.Dial.PHOTO && (timing.aspect!=0 || kit.lens.squeeze>1);}
    double cropRatio() {
        if(kit.body==CameraKit.Body.INSTANT)return 1;
        if(kit.body==CameraKit.Body.FILM)return kit.gate.ratio();
        var win=minecraft.getWindow();int w=win.getWidth(),h=Math.max(1,win.getHeight());
        return masked()?photoRatio(w,h):(double)w/h;
    }
    boolean inFrame(float x,float y) {
        double aspect=(double)width/height, ratio=cropRatio();
        return Math.abs(x-.5)<=.5*Math.min(1,ratio/aspect) && Math.abs(y-.5)<=.5*Math.min(1,aspect/ratio);
    }
    private void touch(double mx,double my) {
        if(!kit.digital())return;
        float x=touchLeft+(float)(mx/width)/af.magnification();
        float y=touchBottom+(1-(float)(my/height))/af.magnification();
        if(!inFrame(x,y)) return;
        af.touch(x,y);
        overlay.invalidate();
    }
    public void focusFrame() {
        if(album.open)return;
        if(film() && handMeter.open){
            if(handMeter.requested)handMeter.measure(this);
        }else if (Capture.tiles()==null && (film()?kit.filmAutoMeter:!kit.digital() || kit.meter!=3 || display==1 || awb() || measureWhite)) {
            if(measureWhite)histogram.sampled=0;
            histogram.sample(this);
            if(measureWhite){
                measureWhite=false;
                if(histogram.neutralK==0)notify("灰卡太暗或过曝，请重新取样");
                else {white=CUSTOM;ae.customK=histogram.neutralK;ae.tint=histogram.neutralTint;notify("灰卡  "+ae.customK+" K   G/M "+ae.tint);}
            }
        }
        pass.focusPending=kit.digital();
    }
    public void assist(FrameInput targets) {
        if(minecraft.gui.screen()==this && !album.open && !settings.open && !equipment.open && !help &&
                (waist() || rf() || !menu && display!=3 && (focusScreen()!=0 || focusBand || af.peaking || af.zoom!=0 || ae.zebra!=0 || ae.monitor==1 || ae.monitor==3)))
            pass.assist(this,targets);
    }
    int sampleSeed;
    public void beginOptics() {
        sampleSeed++;
        Capture.releaseBase();
        Capture.beginFrame();
        pass.stackDrawn=false;
        pass.flashed=false;
        layers.reset();
    }
    float maxAperture() { return kit.body==CameraKit.Body.INSTANT?8f:kit.lens.maximum(mm()); }
    private boolean fixedIris(){return kit.body==CameraKit.Body.INSTANT || kit.lens==CameraKit.Lens.MIRROR || kit.lens==CameraKit.Lens.PIPE;}
    float[] stops(){
        if(kit.lens==CameraKit.Lens.PIPE)return PIPE_STOPS;
        if(fixedIris())return FIXED;
        if(!kit.lens.closesAt16())return STOPS;
        return kit.lens.squeeze>1?VENUS_STOPS:TO16;
    }
    private float transmission(){return kit.body==CameraKit.Body.INSTANT?1:kit.lens.transmission;}
    String iris(float f){return kit.body==CameraKit.Body.INSTANT?"F8":kit.lens.iris(f);}
    float horizontalSpan(){return sensorWidth()*kit.lens.squeeze*(kit.action()?actionRig.span():1)/mm();}
    float diffraction() { return optics.diffraction(aperture(),maxAperture(),starLevel()); }
    Exposure.Reading reading() {
        var job=Capture.drive();
        if(job!=null && job.reading!=null)return job.reading;
        int first=java.util.Arrays.binarySearch(stops(),maxAperture());
        float loss=transmission()==1?0:(float)(2*Math.log(transmission())/Math.log(2));
        float[] dial=stops();
        return ae.solve(dial,SPEEDS,first,Math.clamp(stop,first,dial.length-1),Math.max(minSpeed(),speed),Math.round(mm()),
                kit.digital()?Exposure.ISOS[sensitivity]:kit.stock().iso,meter()+thirds/3f+loss+timing.fixedNd());
    }
    float aperture() {return stops()[reading().stop()];}
    int iso() {return reading().iso();}
    private boolean measureWhite;
    void greyCard(){
        if(ae.mode==Exposure.Mode.AUTO){notify("AUTO 使用自动白平衡，请切换曝光档");return;}
        measureWhite=true;
    }
    boolean awb() {return TEMPS[white]==0 || ae.mode==Exposure.Mode.AUTO;}
    String whiteName(int index){
        int k=index==CUSTOM?ae.customK:TEMPS[index];
        return WB_NAMES[index]+(k==0?"":"  "+k+"K");
    }
    float tint(){return Math.clamp(ae.tint+(awb()?0:WB_BIAS[white]),-15,15)*.02f;}
    int kelvin() {
        var job=Capture.drive();
        if(job!=null && job.reading!=null)return job.kelvin;
        if(awb())return Math.round(white==13 && histogram.temperature<5600?5600+(histogram.temperature-5600)*.45f:histogram.temperature);
        return white==CUSTOM?ae.customK:TEMPS[white];
    }
    float meter() {return ae.locked?ae.lockedMeter:kit.digital() && kit.meter==3 && ae.mode!=Exposure.Mode.AUTO?0:histogram.correction;}
    String recommendation(float reading,float f){
        double t=f*transmission();double s=4000.0*iso()/(100*t*t)/Math.pow(2,reading+thirds/3f+timing.fixedNd());
        return (s<1./30?">30s":s>8000?"<1/8000":shutterText(SPEEDS[Exposure.nearest(SPEEDS,s,1)]));
    }
    void meterMode(int mode){kit.meter=mode;ae.locked=false;histogram.sampled=0;overlay.invalidate();}
    private double referenceSpeed() {double t=aperture()*transmission();return 4000.0*iso()/(100*t*t);}
    double shutter() {return SPEEDS[reading().speed()];}
    void mode(Exposure.Mode next) {
        if(film() && !kit.filmAutoMeter && next!=Exposure.Mode.M){notify("自动测光已关闭 · J 取出测光表");return;}
        if(ae.mode==next)return;
        var old=reading();
        if(kit.body==CameraKit.Body.FILM)kit.filmManual=next==Exposure.Mode.M;
        else if(next==Exposure.Mode.M && !ae.autoIso) thirds=0;
        speed=old.speed();if(!fixedIris())stop=old.stop();ae.mode=next;
        overlay.invalidate();
    }
    CameraMenu.Item shutterItem() {
        return CameraMenu.choice("快门",reading().speed(),minSpeed(),SPEEDS.length-1,
                i->shutterText(SPEEDS[i]),i->{if(!ae.fixedTime())mode(Exposure.Mode.M);speed=i;});
    }
    private static String shutterText(double s) {
        return s==0?"BULB":s<4?String.format(Locale.ROOT,"%.1f\"",1/s):"1/"+(int)s;
    }
    CameraMenu.Item apertureItem() {
        int first=java.util.Arrays.binarySearch(stops(),maxAperture());
        boolean fixed=fixedIris();
        float[] dial=stops();
        return CameraMenu.choice("光圈",reading().stop(),first,dial.length-1,
                i->iris(dial[i]),i->{if(!fixed){if(!ae.fixedIris())mode(Exposure.Mode.A);stop=i;}});
    }
    private int minSpeed() { return !kit.digital() || timing.intervalPhotos || dial!=CameraMenu.Dial.PHOTO || ae.mode==Exposure.Mode.S ? 1 : 0; }
    long durationNs() {
        if((!ae.fixedTime() && kit.body!=CameraKit.Body.FILM) || shutter()>(dial==CameraMenu.Dial.PHOTO?60:4)) return 0;
        return shutter()==0 ? -1 : Math.round(1e9/shutter());
    }
    float exposure() {
        var run=Capture.drive();
        if(run!=null && !run.autoMeter) return run.lockedEv+run.offsetEV();
        // The time-weighted stack is a mean, so apply the shutter's full duration exactly once.
        // Bulb starts at one second; Run.elapsedGain supplies the measured time on resolve.
        double speed=shutter();
        float ev=(float)(Math.log(referenceSpeed()/(speed==0?1:speed))/Math.log(2));
        if(timing.nd==TimedDrive.AUTO_ND)return Math.min(ev,meter()+thirds/3f);
        return ev-timing.fixedNd();
    }
    public void preview(FrameInput targets) {
        if(pass.stackDrawn || album.open) return;
        pass.render(this, targets);
    }
    public float verticalFov() {
        var window = minecraft.getWindow();
        double aspect = (double) Math.max(1, window.getWidth()) / Math.max(1, window.getHeight());
        return (float) Math.toDegrees(2 * Math.atan(horizontalSpan()/(2*aspect)));
    }

    private static float mix(float a, float b, float t) { return a + (b-a)*t; }
    private float steadyPan,steadyTilt;
    private long steadyTime;
    public Vec3 applyRig(Camera cam) {
        updateZoom();
        if(kit.action())return actionRig.apply(cam,this);
        if (playing != 0) {
            float t = Math.clamp((System.nanoTime()-playing)/5_000_000_000f, 0, 1);
            if (t >= 1) playing = 0;
            t = t*t*(3-2*t);
            rig = new Pose(mix(start.pan,end.pan,t), mix(start.tilt,end.tilt,t), mix(start.roll,end.roll,t),
                    mix(start.x,end.x,t), mix(start.y,end.y,t), mix(start.z,end.z,t));
        }
        var q = cam.rotation();
        var offset = q.transform(new Vector3f(rig.x, rig.y, rig.z));
        if(waist())offset.y-=.58f;
        float rad = (float) (Math.PI / 180);
        long now=System.nanoTime();
        float dt=(now-steadyTime)*1e-9f;
        if(rolling!=0){
            if(menu || settings.open || equipment.open || album.open || help || folders.open || colorPanel.open || signing!=null || !minecraft.isWindowActive() || Capture.drive()!=null)rolling=0;
            else if(now>rollTime){
                roll(rolling*Math.min(.06f,(now-rollTime)*1e-9f)*(minecraft.hasShiftDown()?5:32));
                rollTime=now;
            }
        }
        steadyTime=now;
        float response=timing.stabilization==0 || dt>.25f || playing!=0?1:(float)-Math.expm1(-dt/.075);
        steadyPan=mix(steadyPan,rig.pan,timing.stabilization==2?1:response);
        steadyTilt=mix(steadyTilt,rig.tilt,response);
        // Pan about world up, not a pitched camera's local Y. Keep vehicle attitude intact.
        if(minecraft.player!=null && minecraft.player.isPassenger())q.rotateYXZ(-steadyPan*rad,-steadyTilt*rad,rig.roll*rad);
        else if(steadyPan!=0 || steadyTilt!=0 || rig.roll!=0){
            float pitch=(float)Math.asin(Math.clamp(q.transform(new Vector3f(0,0,-1)).y,-1,1));
            float target=Math.clamp(pitch-steadyTilt*rad,-89.95f*rad,89.95f*rad);
            q.rotateLocalY(-steadyPan*rad).rotateX(target-pitch).rotateZ(rig.roll*rad);
        }
        var up = q.transformInverse(new Vector3f(0,1,0));
        bank = (float) Math.toDegrees(Math.atan2(up.x, up.y));
        var pos = cam.position();
        if (offset.lengthSquared() == 0 || minecraft.level == null || minecraft.player == null) return pos;
        Vec3 to = pos.add(offset.x, offset.y, offset.z);
        var hit = minecraft.level.clip(new ClipContext(pos, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
        if (hit.getType() == HitResult.Type.MISS) return to;
        return pos.add(to.subtract(pos).normalize().scale(Math.max(0, pos.distanceTo(hit.getLocation()) - .15)));
    }

    String value(Setting s) {
        return switch (s) {
            case MODE -> ae.mode.name();
            case SHUTTER -> shutterText(shutter());
            case APERTURE -> iris(aperture());
            case ISO -> (ae.automatic()?"A ":"")+iso();
            case EV -> String.format(Locale.ROOT, "%+.1f", thirds / 3f);
            case WB -> awb()?"AWB":kelvin()+"K";
            case LOOK -> LOOKS[look];
            case DRIVE -> {
                if(dial==CameraMenu.Dial.PHOTO) {
                    if(timing.intervalPhotos)yield "INT";
                    if(timing.burst!=0)yield "C"+TimedDrive.BURST_FPS[timing.burst];
                    if(timing.stack!=TimedDrive.Stack.OFF)yield switch(timing.stack) {
                        case HDR -> "HDR";case DEPTH -> "DOF";case FOCUS -> "FB";default -> "BKT";
                    };
                }
                yield drive==0?"S":drive==1?"2s":"10s";
            }
            case FORMAT -> kit.stock()==null?kit.selected().label:kit.stock().name+"  "+kit.remaining();
            case GRID -> grid ? Exposure.GUIDES[ae.guide] : "OFF";
        };
    }
    void adjust(Setting s, int delta) {
        if(menu && page==3) {
            switch(s.ordinal()) {
                case 0 -> af.cycle(delta);
                case 1 -> af.cycleArea(delta);
                case 2 -> af.cycleTarget(delta);
                case 3 -> af.sensitivity=Math.clamp(af.sensitivity+delta,0,4);
                case 4 -> af.motor=Math.floorMod(af.motor+delta,3);
                case 5 -> af.ring(delta);
                case 6 -> af.peaking=!af.peaking;
                case 7 -> af.zoom=Math.floorMod(af.zoom+delta,3);
                case 8 -> af.center();
                case 9 -> { af.refocus(); menu=false; }
            }
            overlay.invalidate();
            return;
        }
        if (menu && page==2) {
            optics.adjustGlass(s.ordinal(),delta,kit);
            overlay.invalidate();
            return;
        }
        if (menu && page==1) {
            try {
                var control=Optics.Control.values()[s.ordinal()];
                if (control==Optics.Control.FOCUS) af.cycle(delta);
                else if (control==Optics.Control.APERTURE) adjustStop(delta);
                else if (control==Optics.Control.BLADES && (kit.lens!=CameraKit.Lens.FREE || kit.body==CameraKit.Body.INSTANT))
                    notify("叶片由镜头决定，切换自由变焦可自定义");
                else optics.adjust(s.ordinal(),delta);
            } catch (java.io.IOException e) { notify(e.getMessage()); }
            overlay.invalidate();
            return;
        }
        switch (s) {
            case MODE -> {
                int n=kit.digital()?Exposure.Mode.values().length:2;
                mode(Exposure.Mode.values()[Math.floorMod(ae.mode.ordinal()+delta,n)]);
            }
            case SHUTTER -> {
                if (!ae.fixedTime()) mode(Exposure.Mode.M);
                speed = Math.clamp(Math.max(minSpeed(),speed) + delta, minSpeed(), SPEEDS.length-1);
            }
            case APERTURE -> adjustStop(delta);
            case ISO -> { if (kit.digital()) {
                int n=Math.floorMod((ae.autoIso?0:sensitivity+1)+delta,Exposure.ISOS.length+1);
                ae.autoIso=n==0;if(n>0)sensitivity=n-1;
            } else notify("ISO 由胶卷决定"); }
            case EV -> thirds = Math.clamp(thirds+delta, -12, 12);
            case WB -> {if(ae.mode==Exposure.Mode.AUTO)notify("AUTO 锁定自动白平衡 · M 切换模式");else{white=Math.floorMod(white+delta,TEMPS.length);notify(whiteName(white));}}
            case LOOK -> {look=Math.floorMod(look+delta,LOOKS.length);notify("创意外观 · "+LOOKS[look]);}
            case DRIVE -> { if(!timing.intervalPhotos) setDrive(Math.floorMod(driveIndex()+delta,kit.digital() && dial==CameraMenu.Dial.PHOTO?5:3)); else notify("请先在 MENU 关闭间隔拍摄"); }
            case FORMAT -> { if (kit.stock()==null) { kit.cycleFormat(delta); kit.save(); } else notify("按 B 更换胶卷"); }
            case GRID -> grid = !grid;
        }
        overlay.invalidate();
    }
    private void adjustStop(int delta) {
        if (fixedIris()) { notify("固定光圈 "+iris(maxAperture())); return; }
        if(!ae.fixedIris()) mode(Exposure.Mode.A);
        int first=java.util.Arrays.binarySearch(STOPS,maxAperture());
        int length=stops().length;
        stop=Math.clamp(Math.clamp(stop,first,length-1)+delta,first,length-1);
    }
    void openMenu(int next) {
        if(film() && next==3){showMeter();return;}
        if(!kit.digital() && next!=3) {
            if(next==0) {bag();equipment.show(kit.body==CameraKit.Body.FILM?2:5);}
            else if(next==1 && kit.body==CameraKit.Body.FILM) {bag();equipment.show(1);}
            else settings.show(this);
            return;
        }
        if(next==0 && kit.layout!=CameraKit.Layout.SONY) {
            if(Capture.recordingLabel()==null) settings.quick(this,-1);
            else notify("请先停止录制");
            return;
        }
        menu = true; page = next; selected = 0; touching=false;picker=null;
        if (page==1) try { optics.scan(); }
        catch (java.io.IOException e) { notify("滤镜目录不可用"); }
        overlay.invalidate();
    }
    int driveIndex() {return timing.burst!=0 && dial==CameraMenu.Dial.PHOTO?timing.burst+2:drive;}
    void setDrive(int index) {
        drive=index<3?index:0;
        if(dial==CameraMenu.Dial.PHOTO) {
            timing.burst=Math.max(0,index-2);
            if(timing.burst!=0)timing.stack=TimedDrive.Stack.OFF;
            timing.intervalPhotos=false;
        }
    }
    private void shoot() {
        countdown = 0;
        String blocked=mechanism.blocked(kit);
        if(blocked!=null){notify(blocked);return;}
        if (delayedMovie || timing.intervalPhotos || timing.burst!=0 || durationNs()!=0 || timing.processed()) {
            boolean lapse=delayedMovie;
            delayedMovie=false;
            if(!Capture.startDrive(this,lapse)) notify(Capture.status);else mechanism.release(kit,shutter());
            return;
        }
        if (Capture.request(kit.selected())) {
            if(film())mechanism.release(kit,shutter());
            else flashUntil = System.nanoTime()+100_000_000L;
        }
        else notify(Capture.status);
    }
    private void shutterButton() {
        if(kit.needsWind()){notify("按 V 过片上弦");return;}
        if(kit.body==CameraKit.Body.INSTANT && InstantPrint.waiting()){notify("相纸显影中…");return;}
        menu = false;
        if(Capture.drive()!=null) {Capture.stopDrive(true);return;}
        if(dial!=CameraMenu.Dial.PHOTO) {videoButton();return;}
        delayedMovie=false;
        if (countdown != 0) countdown = 0;
        else if(timing.intervalPhotos) countdown=System.nanoTime()+timing.delay*1_000_000_000L;
        else if(shutter()==0 && !timing.bulbTimer) shoot();
        else if (drive == 0 || Capture.recordingLabel() != null) shoot();
        else countdown = System.nanoTime() + (drive == 1 ? 2L : 10L)*1_000_000_000L;
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if(signing!=null || folders.open || dy==0)return true;
        if(colorPanel.open){colorPanel.step(this,dy>0?-1:1);return true;}
        if(flash.open){overlay.flashClick(this,x,y,dy>0?1:-1,false);return true;}
        if(filters.open){overlay.filterClick(this,x,y,dy>0?1:-1,false);return true;}
        if(handMeter.open){handMeter.step(dy>0?1:-1);overlay.invalidate();return true;}
        if(picker!=null){pickStep(dy>0?-1:1);return true;}
        if(Capture.drive()!=null || countdown!=0) return true;
        if(actionLive()){zoom(dy);return true;}
        if(album.open) {album.key(dy>0?GLFW_KEY_LEFT:GLFW_KEY_RIGHT);overlay.invalidate();return true;}
        if(settings.open) {overlay.scrollMenu(this,x,y,dy>0?-1:1);return true;}
        if (equipment.open) {if(dy!=0)equipment.scroll(this,overlay.hit(this,x,y),dy);return true;}
        if (help) return true;
        int hit = overlay.hit(this, x, y);
        int d = (int) Math.signum(dy);
        if(hit==FinderDisplay.DIAL) cycleDial(d);
        else if (hit==FinderDisplay.AF) af.cycle(d);
        else if (menu || hit >= 0) {
            if(hit<0)return true;
            selected = hit;
            if(!menu && hit==Setting.ISO.ordinal()){
                int i=Math.clamp((ae.autoIso?0:sensitivity+1)+d,0,Exposure.ISOS.length);
                ae.autoIso=i==0;if(i>0)sensitivity=i-1;overlay.invalidate();return true;
            }
            quickAdjust(d);
        } else if (middle) {
            playing = 0;
            rig = new Pose(rig.pan,rig.tilt,rig.roll,rig.x,rig.y,Math.clamp(rig.z-d*.25f,-6,6));
        } else if (kit.body==CameraKit.Body.INSTANT)return true;
        else if ((af.manual() || af.mode==Focus.Mode.DMF) && !minecraft.hasControlDown()) af.ring(dy*(minecraft.hasShiftDown()?.15:1));
        else zoom(dy*(minecraft.hasShiftDown()?.12:1));
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if(signing!=null || Capture.exposing())return true;
        if(folders.open || colorPanel.open){overlay.panelClick(this,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(flash.open){overlay.flashClick(this,e.x(),e.y(),0,e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(filters.open){overlay.filterClick(this,e.x(),e.y(),0,e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(handMeter.open){overlay.meterClick(this,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(picker!=null){
            int index=overlay.pickHit(this,e.x(),e.y());
            if(e.button()==GLFW_MOUSE_BUTTON_LEFT && index>=picker.min() && index<=picker.max()) {draft=index;acceptPick();}
            else picker=null;
            overlay.invalidate();return true;
        }
        if(album.open) {overlay.albumClick(this,e.x(),e.y(),e.button()==1);return true;}
        if(Capture.drive()!=null || countdown!=0) return true;
        if(settings.open) {overlay.clickMenu(this,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if (help) {overlay.hubClick(this,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        int hit = overlay.hit(this, e.x(), e.y());
        if (equipment.open) { equipment.choose(this,hit); return true; }
        if(hit==FinderDisplay.PLAY){playback();return true;}
        if(hit==FinderDisplay.FILTER){filters.show(this);return true;}
        if(hit==FinderDisplay.FLASH){flash.show(this);return true;}
        if(hit==FinderDisplay.SHORTCUTS){guide.show(this);return true;}
        if(menu && e.button()==GLFW_MOUSE_BUTTON_RIGHT){menu=false;overlay.invalidate();return true;}
        if (hit >= 0) {
            selected = hit;
            if(menu && page==0){openPick();return true;}
            if(!menu && kit.digital() && (hit==Setting.LOOK.ordinal() || hit==Setting.WB.ordinal())){
                colorPanel.show(this,hit==Setting.WB.ordinal());return true;
            }
            int delta=e.button()==GLFW_MOUSE_BUTTON_RIGHT?-1:1;
            quickAdjust(delta);
        } else if(hit==FinderDisplay.MENU) {
            if(Capture.recordingLabel()==null) settings.show(this);
        } else if(hit==FinderDisplay.METER) {
            showMeter();
        } else if(hit==FinderDisplay.DIAL) {
            cycleDial(e.button()==GLFW_MOUSE_BUTTON_RIGHT?-1:1);
        } else if (hit == FinderDisplay.AF) openMenu(3);
        else if(hit==FinderDisplay.WIND){if(kit.remaining()==0)openMenu(0);else if(kit.needsWind() && !Capture.busy() && !mechanism.black(System.nanoTime())){kit.wind();mechanism.wind();}}
        else if(hit==FinderDisplay.FINDER)finder(kit.rangefinder?0:waist()?2:1);
        else if(hit==FinderDisplay.PORTRAIT && Capture.recordingLabel()==null)aspect(timing.aspect>=6?timing.landscape:timing.portrait);
        else if (hit == FinderDisplay.BAG) bag();
        else if (hit == FinderDisplay.LENS) openMenu(1);
        else if (hit == FinderDisplay.GLASS) openMenu(2);
        else if (hit == FinderDisplay.FN) openMenu(0);
        else if (hit == FinderDisplay.DISP) display = (display+1)%4;
        else if (hit == FinderDisplay.HELP) help = true;
        else if (menu) menu = false;
        else if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE) middle = true;
        else if (e.button() == GLFW_MOUSE_BUTTON_LEFT && kit.digital()) {
            touching=true;
            touchLeft=af.origin(af.x);
            touchBottom=af.origin(af.y);
            touch(e.x(),e.y());
        }
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        equipment.rotating=false;
        if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE) middle = false;
        if (e.button() == GLFW_MOUSE_BUTTON_LEFT) touching=false;
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if(signing!=null || folders.open || colorPanel.open)return true;
        if(equipment.open && equipment.rotating){equipment.rotate(dx/width);overlay.invalidate();return true;}
        if(Capture.drive()!=null && (Capture.tiles()!=null || Capture.drive().stack!=TimedDrive.Stack.OFF))return true;
        if (menu || help || equipment.open || settings.open || album.open || handMeter.open || filters.open || flash.open) return true;
        if (e.button() == GLFW_MOUSE_BUTTON_LEFT) { if(touching) touch(e.x(),e.y()); return true; }
        playing = 0;
        float scale = verticalFov()/height;
        if (e.button() == GLFW_MOUSE_BUTTON_RIGHT){
            float base=minecraft.gameRenderer.mainCamera().xRot();
            rig = new Pose(rig.pan+(float)dx*scale,Math.clamp(rig.tilt+(float)dy*scale,-89.95f-base,89.95f-base),rig.roll,rig.x,rig.y,rig.z);
        }
        if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE && middle)
            rig = new Pose(rig.pan,rig.tilt,rig.roll,Math.clamp(rig.x+(float)dx*.02f,-6,6),Math.clamp(rig.y-(float)dy*.02f,-6,6),rig.z);
        return true;
    }
    void bag() {
        if (Capture.recordingLabel()!=null) { notify("请先停止录制"); return; }
        menu=false;
        countdown=0;
        equipment.show(0);
        overlay.invalidate();
    }
    void hiore() { minecraft.setScreenAndShow(new CameraScreen(this)); }
    void playback() {
        if(Capture.recordingLabel()!=null)return;
        touching=middle=false;
        album.show(Capture.albumRoot(),recipe,kit.body);
    }
    private void cycleDial(int d) {
        if(Capture.recordingLabel()!=null) return;
        if(kit.stock()!=null) {notify("当前机身仅支持静止影像");return;}
        setDial(CameraMenu.Dial.values()[Math.floorMod(dial.ordinal()+d,3)]);
        notify(dial==CameraMenu.Dial.SQ?(timing.slowQuick?"S&Q · 慢和快动作":"S&Q · 缩时摄影"):dial.title);
        overlay.invalidate();
    }
    private void openPick(){
        picker=settings.fnItem(this,controls.item(this,selected));draft=picker.current();overlay.invalidate();
    }
    private void pickStep(int d){draft=Math.clamp(draft+d,picker.min(),picker.max());overlay.invalidate();}
    private void acceptPick(){picker.commit().accept(draft);picker=null;overlay.invalidate();}
    private void quickAdjust(int d) {
        if(menu && page==0){
            var item=settings.fnItem(this,controls.item(this,selected));
            int next=Math.clamp(item.current()+d,item.min(),item.max());
            if(next!=item.current())item.commit().accept(next);
        }else adjust(Setting.values()[selected],d);
        overlay.invalidate();
    }
    @Override public boolean keyReleased(KeyEvent event) {
        if(event.key()==GLFW_KEY_Q && rolling>0 || event.key()==GLFW_KEY_E && rolling<0){rolling=0;return true;}
        action.release(event.key());
        if(event.key()==pressedTrigger) {
            pressedTrigger=-1;
            if(Capture.drive()!=null && (Capture.drive().duration<0 || Capture.drive().mode==TimedDrive.Mode.BURST)) Capture.stopDrive(true);
            return true;
        }
        return super.keyReleased(event);
    }
    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event){
        if(folders.open){if(!Character.isISOControl(event.codepoint()))folders.type(event.codepointAsString());overlay.invalidate();return true;}
        if(signing!=null){
            if(!Character.isISOControl(event.codepoint()) && signing.codePointCount(0,signing.length())<18)signing+=event.codepointAsString();
            overlay.invalidate();return true;
        }
        if(album.open && album.typing()){album.type(event.codepoint());overlay.invalidate();return true;}
        return super.charTyped(event);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        try {return handleKey(event);}finally{if(minecraft.gui.screen()==this)action.sync(actionLive());}
    }
    private boolean handleKey(KeyEvent event) {
        if(folders.open){folders.key(event.key(),(event.modifiers()&GLFW_MOD_CONTROL)!=0);overlay.invalidate();return true;}
        if(colorPanel.open){colorPanel.key(this,event.key());return true;}
        if(!album.typing() && signing==null && (event.modifiers()&GLFW_MOD_CONTROL)!=0){
            switch(event.key()){
                case GLFW_KEY_EQUAL,GLFW_KEY_KP_ADD -> {scaleUi(1);return true;}
                case GLFW_KEY_MINUS,GLFW_KEY_KP_SUBTRACT -> {scaleUi(-1);return true;}
                case GLFW_KEY_0,GLFW_KEY_KP_0 -> {scaleUi(0);return true;}
            }
        }
        if(flash.open){flash.key(event.key());overlay.invalidate();return true;}
        if(filters.open){filters.key(this,event.key());return true;}
        if(handMeter.open){handMeter.key(event.key());overlay.invalidate();return true;}
        if(picker!=null){
            switch(event.key()){
                case GLFW_KEY_UP,GLFW_KEY_LEFT -> pickStep(-1);
                case GLFW_KEY_DOWN,GLFW_KEY_RIGHT -> pickStep(1);
                case GLFW_KEY_PAGE_UP -> pickStep(-10);
                case GLFW_KEY_PAGE_DOWN -> pickStep(10);
                case GLFW_KEY_HOME -> draft=picker.min();
                case GLFW_KEY_END -> draft=picker.max();
                case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> acceptPick();
                case GLFW_KEY_ESCAPE,GLFW_KEY_BACKSPACE,GLFW_KEY_X -> picker=null;
            }
            overlay.invalidate();return true;
        }
        if(signing!=null){
            if(event.key()==GLFW_KEY_ESCAPE)signing=null;
            else if(event.key()==GLFW_KEY_ENTER){kit.signature=signing.strip();signing=null;kit.save();}
            else if(event.key()==GLFW_KEY_BACKSPACE && !signing.isEmpty())signing=signing.substring(0,signing.offsetByCodePoints(signing.length(),-1));
            overlay.invalidate();return true;
        }
        if(Capture.exposing() && event.key()!=GLFW_KEY_ESCAPE)return true;
        if(actionLive() && action.press(event))return true;
        if(album.open) {album.key(event.key());overlay.invalidate();return true;}
        if(settings.open) {settings.key(kit.digital() && kit.layout==CameraKit.Layout.NIKON && event.key()==GLFW_KEY_I?GLFW_KEY_X:event.key());return true;}
        if(hub && guide.handle(this,event.key()))return true;
        if(hub && (event.key()==GLFW_KEY_LEFT_SHIFT || event.key()==GLFW_KEY_RIGHT_SHIFT || event.key()==GLFW_KEY_LEFT_CONTROL || event.key()==GLFW_KEY_RIGHT_CONTROL))return true;
        if(event.key()==GLFW_KEY_SPACE || event.key()==GLFW_KEY_V || event.key()==GLFW_KEY_ENTER && !menu) {
            if(pressedTrigger==event.key()) return true;
            pressedTrigger=event.key();
        }
        if(Capture.drive()!=null || countdown!=0) {
            switch(event.key()) {
                case GLFW_KEY_ESCAPE, GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_V -> {
                    countdown=0;delayedMovie=false;
                    if(Capture.drive()!=null) Capture.stopDrive(event.key()!=GLFW_KEY_ESCAPE);
                }
                case GLFW_KEY_H -> display=display==3?0:3;
                case GLFW_KEY_P -> { if(start!=null && end!=null && Capture.tiles()==null && (Capture.drive()==null || Capture.drive().stack==TimedDrive.Stack.OFF)) playing=playing==0?System.nanoTime():0; }
            }
            return true;
        }
        if (equipment.open) { equipment.key(this,event.key()); return true; }
        if (help) {boolean directory=hub;help=hub=false;if(!directory || event.key()==GLFW_KEY_ESCAPE || event.key()==GLFW_KEY_SLASH)return true;}
        if((event.modifiers()&GLFW_MOD_CONTROL)!=0 && event.key()==GLFW_KEY_O){menu=false;folders.show(this);return true;}
        if((event.modifiers()&GLFW_MOD_SHIFT)!=0 && event.key()==GLFW_KEY_O && kit.body!=CameraKit.Body.INSTANT){menu=false;filters.stars(this);return true;}
        if(event.key()==GLFW_KEY_F5 && kit.digital()){menu=false;colorPanel.show(this,false);return true;}
        if(event.key()==GLFW_KEY_F10 && kit.body!=CameraKit.Body.INSTANT){menu=false;filters.show(this);return true;}
        if(event.key()==GLFW_KEY_F4){flash.show(this);return true;}
        if(!kit.digital()){
            switch(event.key()){
                case GLFW_KEY_D,GLFW_KEY_H -> {display=display==0?2:0;overlay.invalidate();return true;}
                case GLFW_KEY_J -> {showMeter();return true;}
                case GLFW_KEY_U -> {if(film() && kit.filmAutoMeter)ae.lock(meter());else showMeter();overlay.invalidate();return true;}
                case GLFW_KEY_N,GLFW_KEY_K,GLFW_KEY_Z,GLFW_KEY_G -> {return true;}
                case GLFW_KEY_COMMA,GLFW_KEY_PERIOD,GLFW_KEY_O,GLFW_KEY_L -> {if(!film())return true;}
                case GLFW_KEY_R -> {rig=ZERO;playing=0;rolling=0;af.center();overlay.invalidate();return true;}
                case GLFW_KEY_1,GLFW_KEY_2,GLFW_KEY_P,GLFW_KEY_F9 -> {return true;}
            }
            switch(event.key()) {
                case GLFW_KEY_I -> {if(kit.body==CameraKit.Body.FILM){screen((kit.screen+1)%CameraKit.SCREENS.length);notify(CameraKit.SCREENS[kit.screen]);}return true;}
                case GLFW_KEY_W -> {if(kit.body==CameraKit.Body.FILM){finder(kit.rangefinder?0:waist()?2:1);notify(kit.rangefinder?"旁轴 · 黄斑":waist()?"单反腰平 · 左右反像":"单反眼平");}return true;}
                case GLFW_KEY_MINUS,GLFW_KEY_EQUAL -> {if(kit.body==CameraKit.Body.FILM && !menu)adjust(Setting.SHUTTER,event.key()==GLFW_KEY_MINUS?-1:1);return true;}
                case GLFW_KEY_X, GLFW_KEY_F -> {bag();equipment.show(kit.body==CameraKit.Body.FILM?2:5);return true;}
                case GLFW_KEY_Y -> {if(kit.body==CameraKit.Body.FILM)filmGate(Math.floorMod(kit.gate.ordinal()+((event.modifiers()&GLFW_MOD_SHIFT)!=0?-1:1),CameraKit.Gate.values().length));return true;}
                case GLFW_KEY_V -> {
                    if(kit.needsWind() && !Capture.busy() && !mechanism.black(System.nanoTime())){
                        kit.wind();mechanism.wind();notify("已上弦");
                    } else if(kit.body==CameraKit.Body.FILM)notify(kit.remaining()==0?"请换卷":Capture.busy()?"正在曝光或写入":"无需过片");
                    return true;
                }
                case GLFW_KEY_C -> {return true;}
                case GLFW_KEY_M,GLFW_KEY_A -> {if(kit.body==CameraKit.Body.INSTANT)return true;}
            }
        }
        if (menu) {
            int cells=page==0?12:10, columns=cells/2;
            if(page==0 && (event.modifiers()&GLFW_MOD_SHIFT)!=0) {
                if(event.key()==GLFW_KEY_LEFT || event.key()==GLFW_KEY_RIGHT){controls.edit(this,event.key()==GLFW_KEY_LEFT?-1:1);return true;}
                if(event.key()==GLFW_KEY_R){controls.reset(this);return true;}
            }
            switch (event.key()) {
                case GLFW_KEY_LEFT -> selected = Math.floorMod(selected-1,cells);
                case GLFW_KEY_RIGHT -> selected = (selected+1)%cells;
                case GLFW_KEY_UP, GLFW_KEY_DOWN -> selected = (selected+columns)%cells;
                case GLFW_KEY_ENTER, GLFW_KEY_RIGHT_BRACKET, GLFW_KEY_LEFT_BRACKET -> {
                    if(page==0 && event.key()==GLFW_KEY_ENTER){openPick();return true;}
                    int d=event.key()==GLFW_KEY_LEFT_BRACKET?-1:1;
                    quickAdjust(d);
                }
                case GLFW_KEY_SPACE -> shutterButton();
                case GLFW_KEY_V -> {menu=false; videoButton();}
                case GLFW_KEY_TAB -> {if(Capture.recordingLabel()==null) settings.show(this);}
                case GLFW_KEY_L, GLFW_KEY_X, GLFW_KEY_O, GLFW_KEY_J -> {
                    int next=event.key()==GLFW_KEY_L?1:event.key()==GLFW_KEY_O?2:event.key()==GLFW_KEY_J?3:0;
                    if(page==next) menu=false; else openMenu(next);
                }
                case GLFW_KEY_R -> {
                    if(page==1) { optics=new Optics(); fitLens(); openMenu(1); }
                    if(page==2) { optics.automatic=true; optics.profile(kit.lens,kit.body==CameraKit.Body.INSTANT); overlay.invalidate(); }
                    if(page==3) { af=new Focus();af.minimum=optics.minimum(); overlay.invalidate(); }
                }
                case GLFW_KEY_ESCAPE -> menu = false;
            }
            return true;
        }
        int key=kit.digital()?controls.mapped(event.key()):event.key();
        if(kit.action()){
            switch(key){
                case GLFW_KEY_L,GLFW_KEY_O -> {filters.show(this);return true;}
                case GLFW_KEY_H -> {actionRig.horizon=!actionRig.horizon;notify(actionRig.horizon?"地平线锁定":"地平线自由");return true;}
                case GLFW_KEY_G -> {actionRig.field=(actionRig.field+1)%3;notify(ActionRig.FIELD[actionRig.field]);return true;}
                case GLFW_KEY_K -> {timing.stabilization=(timing.stabilization+1)%3;notify("防抖 · "+ActionRig.STEADY[timing.stabilization]);return true;}
                case GLFW_KEY_P -> {actionRig.cycle((event.modifiers()&GLFW_MOD_SHIFT)!=0?-1:1);notify(actionRig.label());return true;}
                case GLFW_KEY_R -> {actionRig.horizon=false;actionRig.field=0;actionRig.select(0);actionRig.reset();}
            }
        }
        if(shiftLens() && key>=GLFW_KEY_RIGHT && key<=GLFW_KEY_UP) {
            optics.move(key==GLFW_KEY_RIGHT?1:key==GLFW_KEY_LEFT?-1:0,key==GLFW_KEY_UP?1:key==GLFW_KEY_DOWN?-1:0,(event.modifiers()&GLFW_MOD_SHIFT)!=0);
            notify(optics.movements());overlay.invalidate();return true;
        }
        switch (key) {
            case GLFW_KEY_ESCAPE -> { if (countdown != 0) countdown = 0; else onClose(); }
            case GLFW_KEY_B -> bag();
            case GLFW_KEY_3,GLFW_KEY_4,GLFW_KEY_5 -> memory(event.key()-GLFW_KEY_3+1,(event.modifiers()&GLFW_MOD_CONTROL)!=0);
            case GLFW_KEY_BACKSPACE -> playback();
            case GLFW_KEY_Y -> cycleDial(1);
            case GLFW_KEY_J -> openMenu(3);
            case GLFW_KEY_N -> af.cycle(1);
            case GLFW_KEY_K -> {
                if((event.modifiers()&GLFW_MOD_SHIFT)!=0){focusBand=!focusBand;notify(focusBand?"绿色 · 可接受景深":"景深预览关闭");}
                else {focusBand=false;af.peaking=!af.peaking;}
            }
            case GLFW_KEY_Z -> af.zoom=(af.zoom+1)%3;
            case GLFW_KEY_HOME -> {
                if((event.modifiers()&GLFW_MOD_SHIFT)!=0){rolling=0;roll(-rig.roll);notify("横滚已归零");}
                else {af.center();if(shiftLens())optics.shiftX=optics.shiftY=optics.tiltX=optics.tiltY=0;}
            }
            case GLFW_KEY_COMMA, GLFW_KEY_PERIOD -> af.ring((event.key()==GLFW_KEY_COMMA?-1:1)*.15);
            case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> shutterButton();
            case GLFW_KEY_D -> { display = (display+1)%4; if(display==3) af.zoom=0; }
            case GLFW_KEY_X -> openMenu(0);
            case GLFW_KEY_L -> openMenu(1);
            case GLFW_KEY_O -> openMenu(2);
            case GLFW_KEY_SLASH -> {if(Capture.recordingLabel()==null)guide.show(this);}
            case GLFW_KEY_M -> adjust(Setting.MODE, 1);
            case GLFW_KEY_U -> {if(kit.digital()){ae.lock(meter());overlay.invalidate();}}
            case GLFW_KEY_GRAVE_ACCENT -> {if(kit.digital()){ae.zebra=ae.zebra==0?6:0;overlay.invalidate();}}
            case GLFW_KEY_I -> {if(kit.layout==CameraKit.Layout.NIKON && event.key()==GLFW_KEY_I) openMenu(0); else adjust(Setting.ISO,1);}
            case GLFW_KEY_W -> {if((event.modifiers()&GLFW_MOD_SHIFT)!=0)greyCard();else adjust(Setting.WB,1);}
            case GLFW_KEY_F7 -> {if(kit.digital()){ae.monitor=(ae.monitor+1)%Exposure.MONITORS.length;notify(Exposure.MONITORS[ae.monitor]);}}
            case GLFW_KEY_T -> adjust(Setting.DRIVE, 1);
            case GLFW_KEY_Q, GLFW_KEY_E -> {
                rolling=event.key()==GLFW_KEY_Q?1:-1;
                roll(rolling*((event.modifiers()&GLFW_MOD_SHIFT)!=0?.1f:1f));rollTime=System.nanoTime()+230_000_000L;
            }
            case GLFW_KEY_F9 -> {
                if(!kit.digital() || dial!=CameraMenu.Dial.PHOTO || Capture.recordingLabel()!=null)notify("竖幅适用于数码静帧");
                else {aspect(timing.aspect>=6?timing.landscape:timing.portrait);notify("构图 · "+TimedDrive.ASPECTS[timing.aspect]);}
            }
            case GLFW_KEY_1 -> { start = rig; notify("A   已保存起始机位"); }
            case GLFW_KEY_2 -> { end = rig; notify("B   已保存结束机位"); }
            case GLFW_KEY_P -> {
                if (start == null || end == null) notify("先用 1 和 2 保存两个机位");
                else playing = playing == 0 ? System.nanoTime() : 0;
            }
            case GLFW_KEY_LEFT_BRACKET -> adjust(Setting.EV,-1);
            case GLFW_KEY_RIGHT_BRACKET -> adjust(Setting.EV,1);
            case GLFW_KEY_A -> adjust(Setting.APERTURE,(event.modifiers()&GLFW_MOD_SHIFT)!=0?-1:1);
            case GLFW_KEY_F -> adjust(Setting.FORMAT,1);
            case GLFW_KEY_C -> adjust(Setting.LOOK,1);
            case GLFW_KEY_V -> videoButton();
            case GLFW_KEY_G -> grid = !grid;
            case GLFW_KEY_H -> { display = display == 3 ? 0 : 3; af.zoom=0; }
            case GLFW_KEY_R -> { rig = ZERO; optics = new Optics(); af=new Focus(); focusBand=false;timing=new TimedDrive(); if(kit.digital())recipe=Recipe.PRESETS[0];if(kit.body==CameraKit.Body.FILM)kit.filmManual=false;thirds = look = white = drive = 0; sensitivity=Exposure.BASE;stop=F4;speed=DEFAULT_SPEED;focal=18;ae=new Exposure();fitLens();countdown=playing=0; }
            case GLFW_KEY_TAB -> {if(Capture.recordingLabel()==null) settings.show(this);}
            default -> { return super.keyPressed(event); }
        }
        return true;
    }
    void scaleUi(int direction){
        var win=minecraft.getWindow();int value=kit.effectiveScale(win.getWidth(),win.getHeight());
        int i=0;
        if(direction>0){i=1;while(i<CameraKit.SCALES.length-1 && CameraKit.SCALES[i]<=value)i++;}
        if(direction<0){i=CameraKit.SCALES.length-1;while(i>1 && CameraKit.SCALES[i]>=value)i--;}
        kit.scale(i);overlay.invalidate();notify("界面大小 · "+CameraKit.scaleName(i));
    }
    private void videoButton() {
        if(dial!=CameraMenu.Dial.PHOTO && kit.stock()==null && Capture.recordingLabel()==null && (dial==CameraMenu.Dial.SQ || drive!=0)) {
            delayedMovie=true;
            if(drive==0) shoot();
            else countdown=System.nanoTime()+(drive==1?2L:10L)*1_000_000_000L;
        } else Capture.toggleRecording();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        overlay.draw(this, g, mx, my);
    }
}
