package dev.mcoo.time;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;
import static dev.mcoo.time.CameraSession.*;

public final class Viewfinder extends Screen {
    enum Setting {
        MODE("曝光模式"), SHUTTER("快门"), APERTURE("光圈"), ISO("感光度"), EV("曝光补偿"),
        WB("白平衡"), LOOK("风格"), DRIVE("拍摄模式"), FORMAT("影像格式"), GRID("构图线");
        final String title;
        Setting(String title) { this.title = title; }
    }
    final CameraSession session;
    final CameraRig mount=new CameraRig();
    private final CameraInput input=new CameraInput(this);
    final CameraKit kit;
    final ActionRig actionRig;
    boolean menu,help,hub;
    final CameraMenu settings=new CameraMenu();
    final Album album;
    CameraMenu.Item picker;
    int draft;
    void aspect(int index){
        session.timing.aspect=index;
        if(index>=6)session.timing.portrait=index;else session.timing.landscape=index;
        if(!inFrame(session.af.x,session.af.y))session.af.center();
        overlay.invalidate();
    }
    final InputProbe probe=new InputProbe(this);
    final LaserDamage laserDamage=new LaserDamage();
    private String lastProfile="";
    private int offset;
    int calibration(){
        if(!kit.digital())return 0;
        var hdr=IrisReplay.profile();
        String profile=hdr==null?"":hdr.trimKey();
        if(!profile.equals(lastProfile)) {
            var memory=new CameraMemory(kit.memory,"profile");
            int legacy=hdr==null || hdr.reference()?0:memory.get(Capture.profileId(),0,-12,12);
            lastProfile=profile;offset=memory.get(profile,legacy,-12,12);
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
            if(export)session.recipe.exportFile();else session.recipe=Recipe.importFile();
            notify(export?"配方已导出 · recipe.properties":"配方已载入");
        } catch(java.io.IOException|IllegalArgumentException e){notify("无法读写配方 · recipe.properties");}
    }
    int page;
    final Controls controls;
    final Equipment equipment;
    final ActionInput action=new ActionInput();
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
        if(!film() || kit.filmAutoMeter==enabled)return;
        // Preserve the locked exposure when handing the shutter over to the user.
        kit.filmAutoMeter=enabled;
        mode(enabled?Exposure.Mode.A:Exposure.Mode.M);
        session.ae.locked=false;
        histogram.sampled=0;
        if(!enabled)histogram.correction=0;
        kit.save();overlay.invalidate();
    }
    void showMeter(){
        if(!film())return;
        if(Capture.busy() || countdown!=0){notify("拍摄结束后可取出测光表");return;}
        menu=false;
        mount.rolling=0;touching=middle=false;mount.playing=0;
        handMeter.show(this);overlay.invalidate();
    }
    String signing;
    void editSignature(){signing=kit.signature;overlay.invalidate();}
    boolean actionLive(){return kit.action() && !menu && !settings.open && !album.open && !help && !equipment.open && !filters.open && !colorPanel.open && !folders.open;}
    public boolean actionMove(double x,double y){return actionLive() && action.move(x,y);}
    public boolean actionClick(int button,int state){
        if(!actionLive() || !action.captured)return false;
        if(button==GLFW_MOUSE_BUTTON_LEFT){
            if(state==GLFW_PRESS)shutterButton();
            else if(capture.drive()!=null && (capture.drive().duration<0 || capture.drive().mode==TimedDrive.Mode.BURST))capture.stopDrive(true);
        }
        return true;
    }
    final LightLayers layers=new LightLayers();
    boolean delayedMovie;

    boolean middle;
    int display,selected;
    boolean touching;
    float touchLeft,touchBottom;
    long countdown, flashUntil, noticeUntil;
    String notice, previousStatus;
    final CapturePipeline capture=new CapturePipeline(this);
    final PhotoPass pass=new PhotoPass(capture);
    final Histogram histogram = new Histogram();
    final FinderDisplay overlay = new FinderDisplay();
    public Viewfinder() { this(CameraKit.INSTANCE); }
    Viewfinder(CameraKit kit) {
        super(Component.literal("One Mcoo in Time"));
        this.kit=kit;
        session=new CameraSession(kit);
        actionRig=session.actionRig;
        controls=new Controls(kit);
        equipment=new Equipment(kit);
        album=new Album(kit);
        flash.load(kit);
        if(kit.digital())restore(session.bank());
        else if(kit.body==CameraKit.Body.FILM && kit.filmManual)session.ae.mode=Exposure.Mode.M;
        fitLens();
    }
    CineControls cine=new CineControls();
    boolean stopDown,mirrorLock;
    private boolean loupe;
    boolean slr(){return film() && !waist() && !kit.rangefinder();}
    boolean hasLoupe(){return film() && (kit.waist() || kit.rangefinder());}
    int finderPower(){
        if(!loupe || !hasLoupe() || menu || help || settings.open || equipment.open || display==3)return 1;
        return waist()?4:2;
    }
    void toggleLoupe(){
        if(!hasLoupe())return;
        loupe=!loupe;
        overlay.invalidate();
    }
    void cycleScreen(int step){
        screen(Math.floorMod(kit.screen+step,CameraKit.SCREENS.length));
        notify(CameraKit.SCREENS[kit.screen]+" · "+kit.finderLabel());
    }
    boolean waist(){return film() && kit.waist();}
    boolean rf(){return film() && kit.rangefinder() && !menu && !help && !settings.open && !equipment.open;}
    void filmGate(int index){
        if(!kit.canChange()){notify(kit.blockedChange());return;}
        kit.changeGate(Gate.values()[index]);session.ae.locked=false;histogram.sampled=0;fitLens();
        notify(kit.gate.title+"    "+kit.gate.specs());overlay.invalidate();
    }
    int focusScreen(){return kit.body==CameraKit.Body.FILM && session.af.manual()?kit.screen:0;}
    void screen(int i){
        stopDown=loupe=false;
        kit.screen=i;
        session.af.center();
        overlay.invalidate();
    }
    private boolean restore(String slot) {
        if(!session.restore(slot))return false;
        histogram.correction=0;
        return true;
    }
    void setDial(CameraMenu.Dial next) {
        if(next==session.dial || !kit.digital()) return;
        session.store(session.bank());session.dial=next;
        if(!restore(session.bank())) {session.drive=0;session.ae.locked=false;}
        overlay.invalidate();
    }
    void memory(int index,boolean write) {
        if(!kit.digital() || capture.recordingLabel()!=null)return;
        String key=(kit.action()?"ACTION.":"")+"C"+index;
        if(write) {session.store(key);kit.save();notify(key+"  已注册拍摄设置");}
        else if(restore(key)) notify(key+"  已调用拍摄设置");
        else notify(key+"  尚未注册");
        overlay.invalidate();
    }
    void changeBody(CameraKit.Body next) {
        if(next==kit.body) return;
        handMeter.close();cine=new CineControls();stopDown=loupe=touching=focusBand=false;display=0;
        mount.reset();
        session.switchBody(next);
        flash.load(kit);
        histogram.correction=0;histogram.sampled=0;overlay.invalidate();
    }
    public boolean externalMount(){return kit.action() && actionRig.selected()!=0;}
    public static Viewfinder active() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null) return null;
        if (mc.gui.screen() instanceof CameraScreen panel) return panel.finder;
        return mc.gui.screen() instanceof Viewfinder v ? v : RideRecorder.view();
    }
    @Override protected void init() { PhotoWriter.recoverRolls();capture.clair.connect(capture); previousStatus = Capture.status; overlay.invalidate();action.sync(actionLive()); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {}
    void notify(String text) { notice = text; noticeUntil = System.nanoTime() + 1_600_000_000L;overlay.invalidate(); }
    @Override public void tick() {
        mechanism.tick();
        laserDamage.tick(this);
        if(!touching && session.af.consumeConfirmation() && kit.body==CameraKit.Body.DIGITAL && session.dial==CameraMenu.Dial.PHOTO
                && capture.recordingLabel()==null && capture.drive()==null && !album.open && !equipment.open
                && !settings.open && !menu && !help && !folders.open && !colorPanel.open && !filters.open && !flash.open)
            Mechanism.focus();
        action.sync(actionLive());
        capture.expire();
        if(probe.running())probe.check();
        String status = Capture.status;
        if (!status.equals(previousStatus)) {
            previousStatus = status;
            if (capture.drive()==null && !status.startsWith("S-Log3 /") && !status.startsWith("MP4 /") && !status.startsWith("正在")) notify(status.startsWith("已保存") ? "已保存" : status);
        }
        if (countdown != 0 && System.nanoTime() >= countdown) {
            if(delayedMovie && session.dial==CameraMenu.Dial.MOVIE) {
                countdown=0; delayedMovie=false; capture.toggleRecording();
            } else shoot();
        }
        if (minecraft.player == null) onClose();
    }
    @Override public void removed() {
        colorPanel.cancel(this);folders.open=false;hub=help=false;
        handMeter.close();
        mount.rolling=0;picker=null;
        action.sync(false);
        if(kit.digital())session.store(session.bank());
        kit.save();
        album.close();
        layers.close();
        probe.close();
        capture.close();
        countdown = mount.playing = 0;
        middle = touching = false;
        input.reset();
        overlay.close(); histogram.close(); pass.close();
        super.removed();
    }
    void fitLens(){session.fitLens();overlay.invalidate();}
    float mm() {return kit.body==CameraKit.Body.INSTANT?65:session.focal;}
    String focalLabel(){float rounded=Math.round(mm()*10)/10f;return rounded==(int)rounded?Integer.toString((int)rounded):Float.toString(rounded);}
    void zoom(double amount){
        if(kit.body==CameraKit.Body.INSTANT || kit.lens.min==kit.lens.max)return;
        session.zoomTarget=(float)Math.clamp(session.zoomTarget*Math.exp(amount*.085),kit.lens.min,kit.lens.max);
        if(equipment.open)session.focal=session.zoomTarget;
    }
    private void updateZoom(){
        long now=System.nanoTime();float dt=Math.clamp((now-session.lastZoom)*1e-9f,0f,.1f);session.lastZoom=now;
        if(capture.drive()!=null || countdown!=0){session.zoomTarget=session.focal;return;}
        if(session.focal==session.zoomTarget)return;
        session.focal=session.focal+(session.zoomTarget-session.focal)*(float)-Math.expm1(-dt/.065);
        if(Math.abs(session.focal-session.zoomTarget)<.005f)session.focal=session.zoomTarget;
    }
    boolean shiftLens(){return kit.lens==LensSpec.SHIFT;}
    boolean tiltLens(){return kit.lens==LensSpec.SHIFT || kit.lens==LensSpec.TILT50;}
    float shiftU(){return shiftLens()?session.optics.shiftX/sensorWidth():0;}
    float shiftV(){var win=minecraft.getWindow();return shiftLens()?session.optics.shiftY/sensorWidth()*win.getWidth()/Math.max(1,win.getHeight()):0;}
    float sensorWidth() {
        var win=minecraft.getWindow();double aspect=(double)Math.max(1,win.getWidth())/Math.max(1,win.getHeight());
        if(!kit.digital()) {
            return (float)(kit.body==CameraKit.Body.INSTANT?62*Math.max(1,aspect):Math.max(kit.gate.width,kit.gate.height*aspect));
        }
        int sensor=kit.action()?0:session.ae.sensor;
        boolean s35=kit.lens.super35();
        double width=s35?24.9:Exposure.WIDTHS[sensor];
        double height=width*(s35 || sensor==2?.75:2./3);
        double ratio=aspect,visible=1;
        if(videoFraming()){
            var frame=videoBounds();
            ratio=frame.ratio();visible=(double)frame.width()/(frame.width()+2*frame.x());
        }else{
            ratio=session.timing.aspect==0?aspect*nativeSqueeze():TimedDrive.RATIOS[session.timing.aspect];
            visible=Math.min(1,ratio/aspect);
        }
        return LensGeometry.renderWidth(width,height,kit.lens.squeeze,ratio,visible);
    }
    // The phone's "full screen" follows the window even with an anamorphic lens.
    // The professional finder's native format still includes the lens squeeze.
    private double nativeSqueeze() {
        return minecraft.gui.screen() instanceof PhoneCameraScreen ? 1 : kit.lens.squeeze;
    }
    double photoRatio(int w,int h) {
        if(session.timing.aspect!=0)return TimedDrive.RATIOS[session.timing.aspect];
        double squeeze=nativeSqueeze();
        return squeeze>1?(double)w/h*squeeze:0;
    }
    boolean videoFraming(){return kit.digital() && (session.dial!=CameraMenu.Dial.PHOTO || capture.filming());}
    boolean masked(){return videoFraming()?capture.videoAspect()!=0:kit.stock()!=null || session.timing.aspect!=0 || nativeSqueeze()>1;}
    void videoAspect(int index){
        if(capture.filming()){notify("录制中画幅已锁定");return;}
        kit.videoAspect(index);
        if(videoFraming() && !inFrame(session.af.x,session.af.y))session.af.center();
        overlay.invalidate();
    }
    VideoFrame videoBounds(){
        var target=minecraft.gameRenderer.mainRenderTarget();
        int width=target.width,height=target.height;
        if(!capture.filming() && session.dial!=CameraMenu.Dial.SQ){
            int edge=CameraKit.VIDEO_EDGES[kit.videoSize()],longest=Math.max(width,height);
            width=VideoFrame.limited(width,longest,edge);height=VideoFrame.limited(height,longest,edge);
        }
        return VideoFrame.of(width,height,capture.videoAspect());
    }
    void flipFraming(){
        if(capture.filming()){notify("录制中画幅已锁定");return;}
        if(videoFraming()){
            videoAspect(kit.flippedVideoAspect());kit.save();notify("录像 · "+VideoFrame.NAMES[kit.videoAspect()]);
        }else if(kit.digital()){
            aspect(session.timing.aspect>=6?session.timing.landscape:session.timing.portrait);
            notify("构图 · "+TimedDrive.ASPECTS[session.timing.aspect]);
        }
    }
    double cropRatio() {
        if(kit.body==CameraKit.Body.INSTANT)return 1;
        if(kit.body==CameraKit.Body.FILM)return kit.gate.ratio();
        var win=minecraft.getWindow();int w=win.getWidth(),h=Math.max(1,win.getHeight());
        if(videoFraming())return videoBounds().ratio();
        return masked()?photoRatio(w,h):(double)w/h;
    }
    boolean inFrame(float x,float y) {
        double aspect=(double)width/height, ratio=cropRatio();
        return Math.abs(x-.5)<=.5*Math.min(1,ratio/aspect) && Math.abs(y-.5)<=.5*Math.min(1,aspect/ratio);
    }
    void touch(double mx,double my) {
        if(kit.body!=CameraKit.Body.DIGITAL)return;
        float x=touchLeft+(float)(mx/width)/session.af.magnification();
        float y=touchBottom+(1-(float)(my/height))/session.af.magnification();
        if(!inFrame(x,y)) return;
        session.af.touch(x,y);
        overlay.invalidate();
    }
    public void focusFrame() {
        probe.finishReport();
        if(album.open)return;
        if(film() && handMeter.open){
            if(handMeter.requested)handMeter.measure(this);
        }else if (capture.tiles()==null && (film()?kit.filmAutoMeter:!kit.digital() || kit.meter!=3 || session.ae.monitor>=4 || display==1 || awb() || measureWhite)) {
            if(measureWhite)histogram.sampled=0;
            histogram.sample(this);
            if(measureWhite){
                measureWhite=false;
                var profile=levelRequest;levelRequest=null;
                if(profile!=null){
                    var card=histogram.card;
                    if(profile!=IrisReplay.profile() || !profile.reference() || profile.automatic()!=null || card==null){
                        notify("需要均匀的线性灰卡 · 未更改基准");return;
                    }
                    int level=card.correction(profile.level());
                    if(Math.abs(level)>4000){notify("超出 ±4 EV · 未更改基准");return;}
                    profile.level(level);
                    histogram.correction=0;
                    kit.save();
                }
                if(histogram.neutralK==0)notify("灰卡过暗、偏色过大或不均匀");
                else {
                    session.white=CUSTOM;session.ae.customK=histogram.neutralK;session.ae.tint=histogram.neutralTint;
                    notify((profile==null?histogram.card==null?"显示灰卡 ":"线性灰卡 ":String.format(Locale.ROOT,"基准 %+.3f EV  ",profile.level()/1000.))
                            +session.ae.customK+" K   G/M "+session.ae.tint);
                }
            }
        }
        pass.focusPending=kit.body==CameraKit.Body.DIGITAL;
    }
    public void assist(FrameInput targets) {
        if(minecraft.gui.screen() instanceof PhoneCameraScreen phone){
            pass.phonePreview(this,phone.layout().frame());
            return;
        }
        if(minecraft.gui.screen()==this && !album.open && !settings.open && !equipment.open && !help &&
                (waist() || rf() || !menu && display!=3 && (focusScreen()!=0 || focusBand || session.af.peaking || session.af.zoom!=0 || session.ae.zebra!=0 || session.ae.monitor==1 || session.ae.monitor==3)))
            pass.assist(this,targets);
    }
    int sampleSeed;
    public void beginOptics() {
        if(probe.running())probe.beginFrame();
        sampleSeed++;
        capture.releaseBase();
        capture.beginFrame();
        pass.stackDrawn=false;
        pass.flashed=false;
        layers.reset();
    }
    float maxAperture() { return kit.body==CameraKit.Body.INSTANT?8f:kit.lens.maximum(mm()); }
    boolean fixedIris(){return kit.body==CameraKit.Body.INSTANT || kit.lens==LensSpec.MIRROR || kit.lens==LensSpec.PIPE;}
    float[] stops(){
        if(kit.lens==LensSpec.PIPE)return PIPE_STOPS;
        if(fixedIris())return FIXED;
        if(!kit.lens.closesAt16())return STOPS;
        return kit.lens.squeeze>1?VENUS_STOPS:TO16;
    }
    float transmission(){
        if(kit.body==CameraKit.Body.INSTANT || kit.action())return kit.body==CameraKit.Body.INSTANT?1:kit.lens.transmission;
        return kit.lens.transmission*LensCalibration.extension(mm(),session.af.plane);
    }
    String iris(float f){return kit.body==CameraKit.Body.INSTANT?"F8":kit.lens.iris(f);}
    float horizontalSpan(){return LensGeometry.span(sensorWidth(),kit.lens,mm(),kit.action()?actionRig.span():1);}
    float diffraction() { return session.optics.diffraction(aperture(),maxAperture(),starLevel()); }
    Exposure.Reading reading() {
        var job=capture.drive();
        if(job!=null && job.reading!=null)return job.reading;
        if(kit.body==CameraKit.Body.INSTANT)
            return Exposure.instant(kit.instant.iso,histogram.correction+session.thirds/3f);
        float[] dial=stops();
        int first=java.util.Arrays.binarySearch(dial,maxAperture());
        float factor=transmission();
        float loss=factor==1?0:(float)(2*GrayCard.stops(factor));
        return session.ae.solve(dial,SPEEDS,first,Math.clamp(session.stop,first,dial.length-1),Math.max(minSpeed(),session.speed),Math.round(mm()),
                kit.digital()?Exposure.ISOS[session.sensitivity]:kit.stock().iso,meter()+session.thirds/3f+loss+session.timing.fixedNd(),
                film()?1:ONE_SECOND);
    }
    float aperture() {return stops()[reading().stop()];}
    int iso() {return reading().iso();}
    private boolean measureWhite;
    private InputProfile levelRequest;
    boolean samplingCard(){return measureWhite;}
    boolean anchoringInput(){return levelRequest!=null;}
    void greyCard(){greyCard(null);}
    void greyCard(InputProfile profile){
        if(session.ae.mode==Exposure.Mode.AUTO){notify("AUTO 使用自动白平衡，请切换曝光档");return;}
        if(capture.filming() || capture.busy()){notify("拍摄结束后再测灰卡");return;}
        levelRequest=profile;
        measureWhite=true;
    }
    void inputMode(InputProfile profile,int mode){
        if(capture.filming() || capture.busy() || profile!=IrisReplay.profile() || profile.automatic()!=null || probe.running()){notify("当前无法更改光影基准");return;}
        if(mode==2)profile.level(0);else profile.reference(mode==1);
        kit.save();histogram.correction=0;histogram.sampled=0;
        notify(mode==2?"已复位输入增益":profile.reference()?"基准取样 · Bloom 前":"原取样 · 保留光影 Bloom");
    }
    boolean awb() {return TEMPS[session.white]==0 || session.ae.mode==Exposure.Mode.AUTO;}
    String whiteName(int index){
        int k=index==CUSTOM?session.ae.customK:TEMPS[index];
        return WB_NAMES[index]+(k==0?"":"  "+k+"K");
    }
    float tint(){return Math.clamp(session.ae.tint+(awb()?0:WB_BIAS[session.white]),-15,15)*.02f;}
    int kelvin() {
        var job=capture.drive();
        if(job!=null && job.reading!=null)return job.kelvin;
        if(awb())return Math.round(session.white==13 && histogram.temperature<5600?5600+(histogram.temperature-5600)*.45f:histogram.temperature);
        return session.white==CUSTOM?session.ae.customK:TEMPS[session.white];
    }
    float meter() {return session.ae.locked?session.ae.lockedMeter:kit.digital() && kit.meter==3 && session.ae.mode!=Exposure.Mode.AUTO?0:histogram.correction;}
    String recommendation(float reading,float f){
        double t=f*transmission();double s=4000.0*iso()/(100*t*t)/Math.pow(2,reading+session.thirds/3f+session.timing.fixedNd());
        return (s<1./30?">30s":s>8000?"<1/8000":shutterText(SPEEDS[Exposure.nearest(SPEEDS,s,1)]));
    }
    void meterMode(int mode){kit.meter=mode;session.ae.locked=false;histogram.sampled=0;overlay.invalidate();}
    private double referenceSpeed() {double t=aperture()*transmission();return 4000.0*iso()/(100*t*t);}
    boolean angleActive(){return cine.angle>0 && videoFraming() && session.ae.mode==Exposure.Mode.M;}
    double shutter() {
        if(angleActive())return CineControls.speed(kit.fps,CineControls.ANGLES[cine.angle]);
        return SPEEDS[reading().speed()];
    }
    void mode(Exposure.Mode next) {
        if(kit.body==CameraKit.Body.INSTANT)return;
        if(film() && !kit.filmAutoMeter && next!=Exposure.Mode.M){notify("自动测光已关闭 · J 取出测光表");return;}
        if(session.ae.mode==next)return;
        var old=reading();
        if(kit.body==CameraKit.Body.FILM)kit.filmManual=next==Exposure.Mode.M;
        else if(next==Exposure.Mode.M && !session.ae.autoIso) session.thirds=0;
        session.speed=old.speed();if(!fixedIris())session.stop=old.stop();session.ae.mode=next;
        overlay.invalidate();
    }
    CameraMenu.Item shutterItem() {
        if(angleActive())return CameraMenu.choice("快门角",cine.angle,0,CineControls.ANGLES.length-1,
                i->i==0?"使用快门速度":CineControls.ANGLES[i]+"° · "+shutterText(CineControls.speed(kit.fps,CineControls.ANGLES[i])),i->cine.angle=i);
        return CameraMenu.choice("快门",reading().speed(),minSpeed(),SPEEDS.length-1,
                i->shutterText(SPEEDS[i]),i->{if(!session.ae.fixedTime())mode(Exposure.Mode.M);session.speed=i;});
    }
    private static String shutterText(double s) {
        return s==0?"BULB":s<4?String.format(Locale.ROOT,"%.1f\"",1/s):"1/"+(int)s;
    }
    CameraMenu.Item apertureItem() {
        int first=java.util.Arrays.binarySearch(stops(),maxAperture());
        boolean fixed=fixedIris();
        float[] dial=stops();
        return CameraMenu.choice("光圈",reading().stop(),first,dial.length-1,
                i->iris(dial[i]),i->{if(!fixed){if(!session.ae.fixedIris())mode(Exposure.Mode.A);session.stop=i;}});
    }
    private int minSpeed() {
        if(kit.body==CameraKit.Body.INSTANT || film() && !session.ae.fixedTime())return 1;
        return session.timing.intervalPhotos || session.dial!=CameraMenu.Dial.PHOTO || session.ae.mode==Exposure.Mode.S?1:0;
    }
    long durationNs() {
        if((!session.ae.fixedTime() && kit.digital()) || shutter()>(session.dial==CameraMenu.Dial.PHOTO?60:4)) return 0;
        return shutter()==0 ? -1 : Math.round(1e9/shutter());
    }
    float exposure() {
        var run=capture.drive();
        if(run!=null && !run.autoMeter) return run.lockedEv+run.offsetEV();
        // The time-weighted stack is a mean, so apply the shutter's full duration exactly once.
        // Bulb starts at one second; Run.elapsedGain supplies the measured time on resolve.
        double speed=shutter();
        float ev=(float)(Math.log(referenceSpeed()/(speed==0?1:speed))/Math.log(2));
        if(kit.body==CameraKit.Body.INSTANT)return ev;
        if(session.timing.nd==TimedDrive.AUTO_ND)return Math.min(ev,meter()+session.thirds/3f);
        return ev-session.timing.fixedNd();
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

    public Vec3 applyRig(Camera cam) {
        updateZoom();
        cine.update(this);
        if(kit.action())return actionRig.apply(cam,this);
        boolean blocked=menu || settings.open || equipment.open || album.open || help || folders.open || colorPanel.open || signing!=null;
        var pos=mount.apply(cam,blocked,waist(),session.timing.stabilization);
        if(videoFraming() && cine.readout>0){
            var axis=cam.rotation().transform(new org.joml.Vector3f(0,0,-1));
            cine.scan(Math.atan2(axis.x,-axis.z),System.nanoTime(),horizontalSpan(),kit.fps);
        }
        if(slr())cam.rotation().rotateX(mechanism.vibration());
        return pos;
    }
    String value(Setting s) {
        return switch (s) {
            case MODE -> session.ae.mode.name();
            case SHUTTER -> angleActive()?CineControls.ANGLES[cine.angle]+"°":shutterText(shutter());
            case APERTURE -> iris(aperture());
            case ISO -> (session.ae.automatic()?"A ":"")+iso();
            case EV -> String.format(Locale.ROOT, "%+.1f", session.thirds / 3f);
            case WB -> awb()?"AWB":kelvin()+"K";
            case LOOK -> LOOKS[session.look];
            case DRIVE -> {
                if(session.dial==CameraMenu.Dial.PHOTO) {
                    if(session.timing.intervalPhotos)yield "INT";
                    if(session.timing.burst!=0)yield "C"+TimedDrive.BURST_FPS[session.timing.burst];
                    if(session.timing.stack!=TimedDrive.Stack.OFF)yield switch(session.timing.stack) {
                        case HDR -> "HDR";case DEPTH -> "DOF";case FOCUS -> "FB";default -> "BKT";
                    };
                }
                yield session.drive==0?"S":session.drive==1?"2s":"10s";
            }
            case FORMAT -> kit.stock()==null?kit.selected().label:kit.stock().name+"  "+kit.remaining();
            case GRID -> session.grid ? Exposure.GUIDES[session.ae.guide] : "OFF";
        };
    }
    void adjust(Setting s, int delta) {
        if(menu && page==3) {
            switch(s.ordinal()) {
                case 0 -> session.af.cycle(delta);
                case 1 -> session.af.cycleArea(delta);
                case 2 -> session.af.cycleTarget(delta);
                case 3 -> session.af.sensitivity=Math.clamp(session.af.sensitivity+delta,0,4);
                case 4 -> session.af.motor=Math.floorMod(session.af.motor+delta,3);
                case 5 -> session.af.ring(delta);
                case 6 -> session.af.peaking=!session.af.peaking;
                case 7 -> session.af.zoom=Math.floorMod(session.af.zoom+delta,3);
                case 8 -> session.af.center();
                case 9 -> { session.af.refocus(); menu=false; }
            }
            overlay.invalidate();
            return;
        }
        if (menu && page==2) {
            session.optics.adjustGlass(s.ordinal(),delta,kit);
            overlay.invalidate();
            return;
        }
        if (menu && page==1) {
            try {
                var control=Optics.Control.values()[s.ordinal()];
                if (control==Optics.Control.FOCUS) session.af.cycle(delta);
                else if (control==Optics.Control.APERTURE) adjustStop(delta);
                else if (control==Optics.Control.BLADES && (kit.lens!=LensSpec.FREE || kit.body==CameraKit.Body.INSTANT))
                    notify("叶片由镜头决定，切换自由变焦可自定义");
                else session.optics.adjust(s.ordinal(),delta);
            } catch (java.io.IOException e) { notify(e.getMessage()); }
            overlay.invalidate();
            return;
        }
        switch (s) {
            case MODE -> {
                int n=kit.digital()?Exposure.Mode.values().length:2;
                mode(Exposure.Mode.values()[Math.floorMod(session.ae.mode.ordinal()+delta,n)]);
            }
            case SHUTTER -> {
                if(angleActive()){cine.angle=Math.clamp(cine.angle-delta,1,CineControls.ANGLES.length-1);break;}
                if (!session.ae.fixedTime()) mode(Exposure.Mode.M);
                session.speed = Math.clamp(Math.max(minSpeed(),session.speed) + delta, minSpeed(), SPEEDS.length-1);
            }
            case APERTURE -> adjustStop(delta);
            case ISO -> { if (kit.digital()) {
                int n=Math.floorMod((session.ae.autoIso?0:session.sensitivity+1)+delta,Exposure.ISOS.length+1);
                session.ae.autoIso=n==0;if(n>0)session.sensitivity=n-1;
            } else notify("ISO 由胶卷决定"); }
            case EV -> session.thirds = Math.clamp(session.thirds+delta, -12, 12);
            case WB -> {if(session.ae.mode==Exposure.Mode.AUTO)notify("AUTO 锁定自动白平衡 · M 切换模式");else{session.white=Math.floorMod(session.white+delta,TEMPS.length);notify(whiteName(session.white));}}
            case LOOK -> {session.look=Math.floorMod(session.look+delta,LOOKS.length);notify("创意外观 · "+LOOKS[session.look]);}
            case DRIVE -> { if(!session.timing.intervalPhotos) setDrive(Math.floorMod(driveIndex()+delta,kit.digital() && session.dial==CameraMenu.Dial.PHOTO?5:3)); else notify("请先在 MENU 关闭间隔拍摄"); }
            case FORMAT -> { if (kit.stock()==null) { kit.cycleFormat(delta); kit.save(); } else notify("按 B 更换胶卷"); }
            case GRID -> session.grid = !session.grid;
        }
        overlay.invalidate();
    }
    private void adjustStop(int delta) {
        if (fixedIris()) { notify("固定光圈 "+iris(maxAperture())); return; }
        if(!session.ae.fixedIris()) mode(Exposure.Mode.A);
        int first=java.util.Arrays.binarySearch(STOPS,maxAperture());
        int length=stops().length;
        session.stop=Math.clamp(Math.clamp(session.stop,first,length-1)+delta,first,length-1);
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
            if(capture.recordingLabel()==null) settings.quick(this,-1);
            else notify("请先停止录制");
            return;
        }
        menu = true; page = next; selected = 0; touching=false;picker=null;
        if (page==1) try { session.optics.scan(); }
        catch (java.io.IOException e) { notify("滤镜目录不可用"); }
        overlay.invalidate();
    }
    int driveIndex() {return session.timing.burst!=0 && session.dial==CameraMenu.Dial.PHOTO?session.timing.burst+2:session.drive;}
    void setDrive(int index) {
        session.drive=index<3?index:0;
        if(session.dial==CameraMenu.Dial.PHOTO) {
            session.timing.burst=Math.max(0,index-2);
            if(session.timing.burst!=0)session.timing.stack=TimedDrive.Stack.OFF;
            session.timing.intervalPhotos=false;
        }
    }
    private void shoot() {
        countdown = 0;
        String blocked=mechanism.blocked(kit);
        if(blocked!=null){notify(blocked);return;}
        if (delayedMovie || session.timing.intervalPhotos || session.timing.burst!=0 || durationNs()!=0 || session.timing.processed()) {
            boolean lapse=delayedMovie;
            delayedMovie=false;
            if(!capture.startDrive(lapse)) notify(Capture.status);else mechanism.release(kit,shutter());
            return;
        }
        if (capture.request(kit.selected())) {
            if(film())mechanism.release(kit,shutter());
            else flashUntil = System.nanoTime()+100_000_000L;
        }
        else notify(Capture.status);
    }
    void shutterButton() {
        if(kit.needsWind()){notify("按 V 过片上弦");return;}
        if(kit.body==CameraKit.Body.INSTANT && flash.charging() && flash.fires(this)){notify("闪光灯充电中");return;}
        if(kit.body==CameraKit.Body.INSTANT && InstantPrint.waiting()){notify("相纸显影中…");return;}
        menu = false;
        if(capture.drive()!=null) {capture.stopDrive(true);return;}
        if(session.dial!=CameraMenu.Dial.PHOTO) {videoButton();return;}
        delayedMovie=false;
        if (countdown != 0){countdown=0;mechanism.cancelLift();}
        else if(session.timing.intervalPhotos) countdown=System.nanoTime()+session.timing.delay*1_000_000_000L;
        else if(shutter()==0 && !session.timing.bulbTimer) shoot();
        else if(slr() && mirrorLock && session.drive==0 && mechanism.blocked(kit)==null){
            countdown=System.nanoTime()+600_000_000L;
            mechanism.lift(countdown);
        }
        else if (session.drive == 0 || capture.recordingLabel() != null) shoot();
        else countdown = System.nanoTime() + (session.drive == 1 ? 2L : 10L)*1_000_000_000L;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return input.mouseScrolled(x,y,dx,dy);}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){return input.mouseClicked(e,twice);}
    @Override public boolean mouseReleased(MouseButtonEvent e){return input.mouseReleased(e);}
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){return input.mouseDragged(e,dx,dy);}
    @Override public boolean keyReleased(KeyEvent e){return input.keyReleased(e) || super.keyReleased(e);}
    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent e){return input.charTyped(e) || super.charTyped(e);}
    @Override public boolean keyPressed(KeyEvent e){
        try{return input.handleKey(e) || super.keyPressed(e);}
        finally{if(minecraft.gui.screen()==this)action.sync(actionLive());}
    }
    void bag() {
        if (capture.recordingLabel()!=null) { notify("请先停止录制"); return; }
        menu=false;
        countdown=0;
        equipment.show(0);
        overlay.invalidate();
    }
    void hiore() { minecraft.setScreenAndShow(new CameraScreen(this)); }
    void playback() {
        if(capture.recordingLabel()!=null)return;
        touching=middle=false;
        album.show(MediaFolders.media(kit.body),session.recipe,kit.body);
    }
    void sharedPlayback(){playback();album.openShared();}
    void cycleDial(int d) {
        if(capture.recordingLabel()!=null) return;
        if(kit.stock()!=null) {notify("当前机身仅支持静止影像");return;}
        setDial(CameraMenu.Dial.values()[Math.floorMod(session.dial.ordinal()+d,3)]);
        notify(session.dial==CameraMenu.Dial.SQ?(session.timing.slowQuick?"S&Q · 慢和快动作":"S&Q · 缩时摄影"):session.dial.title);
        overlay.invalidate();
    }
    void openPick(){
        picker=settings.fnItem(this,controls.item(this,selected));draft=picker.current();overlay.invalidate();
    }
    void pickStep(int d){draft=Math.clamp(draft+d,picker.min(),picker.max());overlay.invalidate();}
    void acceptPick(){picker.commit().accept(draft);picker=null;overlay.invalidate();}
    void quickAdjust(int d) {
        if(menu && page==0){
            var item=settings.fnItem(this,controls.item(this,selected));
            int next=Math.clamp(item.current()+d,item.min(),item.max());
            if(next!=item.current())item.commit().accept(next);
        }else adjust(Setting.values()[selected],d);
        overlay.invalidate();
    }
    void scaleUi(int direction){
        var win=minecraft.getWindow();int value=kit.effectiveScale(win.getWidth(),win.getHeight());
        int i=0;
        if(direction>0){i=1;while(i<CameraKit.SCALES.length-1 && CameraKit.SCALES[i]<=value)i++;}
        if(direction<0){i=CameraKit.SCALES.length-1;while(i>1 && CameraKit.SCALES[i]>=value)i--;}
        kit.scale(i);overlay.invalidate();notify("界面大小 · "+CameraKit.scaleName(i));
    }
    void videoButton() {
        if(session.dial!=CameraMenu.Dial.PHOTO && kit.stock()==null && capture.recordingLabel()==null && (session.dial==CameraMenu.Dial.SQ || session.drive!=0)) {
            delayedMovie=true;
            if(session.drive==0) shoot();
            else countdown=System.nanoTime()+(session.drive==1?2L:10L)*1_000_000_000L;
        } else capture.toggleRecording();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        overlay.draw(this, g, mx, my);
    }
}
