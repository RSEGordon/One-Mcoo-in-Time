package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;

/** A change of body or stock parks the partly exposed roll. Only a successful print consumes a frame. */
final class CameraKit {
    enum Layout {
        SONY("索尼", "Fn"), DJI("大疆", "PRO"), NIKON("尼康", "i"), ARRI("阿莱", "HOME");
        final String title, quick;
        Layout(String title,String quick) {this.title=title;this.quick=quick;}
    }
    enum Body {
        DIGITAL("数码相机", "36 × 24 mm  /  33 MP · 8K"),
        FILM("胶片相机", "135 · XPan  /  120 · 645–6×17"),
        INSTANT("拍立得", "62 × 62 mm  /  8 张 · 1:1"),
        ACTION("运动相机", "大疆界面  /  第一人称 · 14–24 mm");
        final String label, specs;
        Body(String label,String specs) { this.label=label; this.specs=specs; }
    }
    Gate gate=Gate.FULL;
    static final int[] RATES={24,25,30,50,60};
    static final int[] VIDEO_EDGES={0,2560,1920,1600,1280};
    private CameraMemory output(){return new CameraMemory(memory,"output."+body);}
    int videoSize(){var out=output();return out.has("videoSize")?out.get("videoSize",0,0,VIDEO_EDGES.length-1):0;}
    void videoSize(int index){output().put("videoSize",index);}
    int videoAspect(){var out=output();return out.has("videoAspect")?out.get("videoAspect",0,0,VideoFrame.NAMES.length-1):0;}
    void videoAspect(int index){
        var out=output();out.put("videoAspect",index);
        out.put(index<VideoFrame.PORTRAIT?"videoWide":"videoTall",index);
    }
    int flippedVideoAspect(){
        int p=VideoFrame.PORTRAIT,last=VideoFrame.NAMES.length-1;
        return videoAspect()<p?output().get("videoTall",last,p,last):output().get("videoWide",0,0,p-1);
    }
    static String videoSizeName(int index){return index==0?"窗口原生":"上限 "+VIDEO_EDGES[index]+" px";}
    static final CameraKit INSTANCE = new CameraKit(false);
    static CameraKit phone(){return new CameraKit(true);}
    final boolean phone;
    private final Path path;
    private final int[][] used = new int[2][Stock.values().length];
    final Properties memory=new Properties();
    final CameraMemory ui=new CameraMemory(memory,"interface");
    static final int[] SCALES={0,85,100,115,130,150,175,200};
    int uiScale(){return ui.get("size",0,0,SCALES.length-1);}
    static String scaleName(int i){return i==0?"自动":SCALES[i]+"%";}
    void scale(int i){ui.put("size",i);save();}
    int effectiveScale(int width,int height){
        int i=uiScale();
        return i!=0?SCALES[i]:Math.clamp((int)Math.round(100*Math.sqrt(Math.min(height/600.,width/1080.))/5)*5,100,200);
    }
    Body body = Body.DIGITAL;
    Layout layout=Layout.SONY;
    private Layout normalLayout=Layout.SONY;
    boolean action(){return body==Body.ACTION;}
    boolean digital() {return body==Body.DIGITAL || action();}
    static final Layout[] DIGITAL_LAYOUTS={Layout.SONY,Layout.NIKON,Layout.ARRI};
    String quickLabel() {return digital()?layout.quick:body==Body.FILM?"胶卷":"相纸";}
    LensSpec lens = LensSpec.FREE;
    private LensSpec digitalLens=LensSpec.FREE,filmLens=LensSpec.TAK50,mediumLens=LensSpec.MF80,xpanLens=LensSpec.MF90;
    boolean fits(LensSpec candidate){
        return switch(body){
            case DIGITAL -> candidate.ordinal()<LensSpec.OM28.ordinal();
            case ACTION -> candidate==LensSpec.WIDE;
            case INSTANT -> candidate==LensSpec.FREE; // fixed optic, no interchangeable lens
            case FILM -> candidate.filmMount(gate);
        };
    }
    void fitMount(){
        if(fits(lens))return;
        lens=switch(body){
            case DIGITAL,INSTANT -> LensSpec.FREE;
            case ACTION -> LensSpec.WIDE;
            case FILM -> gate.roll120()?LensSpec.MF80:gate==Gate.XPAN?LensSpec.MF90:LensSpec.TAK50;
        };
    }
    private LensSpec mountedFilm(){return gate.roll120()?mediumLens:gate==Gate.XPAN?xpanLens:filmLens;}
    void changeGate(Gate next){
        Gate old=gate;remember();gate=next;resumeLegacy();
        if(old!=gate){lens=mountedFilm();fitMount();}
    }
    private final int[] meters={3,1,0,0};
    static final String[] FILM_METERS={"平均测光","中央重点","点测光","高光优先","五区测光"};
    boolean filmManual,filmAutoMeter=true;
    boolean imageCircle;
    boolean manualWind=true,sounds=true,focusSound=true,stampDate;
    int shutterSound=2;
    int border;
    String signature="";
    private boolean windRequired;
    private Gate loadedFilm;
    private final Gate[][] pendingGates=new Gate[2][Stock.values().length];
    private Stock loadedPaper;
    synchronized boolean locked(){return body==Body.FILM?loadedFilm!=null:body==Body.INSTANT && loadedPaper!=null;}
    synchronized boolean needsWind(){return body==Body.FILM && manualWind && windRequired && remaining()>0;}
    synchronized void wind(){windRequired=false;save();}
    synchronized boolean canChange(){return !locked() && !Capture.busy();}
    synchronized void resumeLegacy(){
        if(body==Body.INSTANT && left(instant)>0 && left(instant)<8)loadedPaper=instant;
        if(body==Body.FILM && loadedFilm==null){
            Gate previous=pendingGates[gate.roll120()?1:0][film.ordinal()];
            if(previous!=null)gate=loadedFilm=previous;
        }
    }
    String blockedChange(){return Capture.busy()?"正在写入，请稍候":body==Body.FILM?"已装卷 · 拍完或提前收卷后再更换":"已装盒 · 用完本盒才能换相纸";}
    synchronized boolean canExpose(Stock s,Gate g){
        if(s.medium==Medium.PAPER)return loadedPaper==null || loadedPaper==s;
        return loadedFilm==null || (s==film && loadedFilm==g);
    }
    synchronized void commitFilm(Stock s,Gate g,int units){
        roll(g)[s.ordinal()]=units;
        pendingGates[g.roll120()?1:0][s.ordinal()]=units<g.length()?g:null;
        loadedFilm=units<g.length()?g:null;
        windRequired=manualWind && loadedFilm!=null;
        save();
    }
    static final String[] SCREENS={"磨砂屏","水平裂像","黄斑叠影","微棱镜"};
    int screen;
    boolean waist(){return screen==0;}
    boolean rangefinder(){return screen==2;}
    String finderLabel(){return waist()?"腰平":rangefinder()?"旁轴":"单反";}
    int spot=1;
    void switchBody(Body next) {
        if(body==next) return;
        remember();
        body=next;
        if(digital()){
            var output=new CameraMemory(memory,"output."+body);
            photo=output.option("photo",Capture.Format.PNG);
            curve=CameraCurve.find(memory.getProperty("memory.output."+body+".curve"));
            log=output.flag("log");recordAudio=output.flag("audio");softness=output.get("softness",1,0,2);
            fps=RATES[output.get("fps",2,0,RATES.length-1)];
        }
        resumeLegacy();
        lens=action()?LensSpec.WIDE:digital()?digitalLens:body==Body.FILM?mountedFilm():LensSpec.FREE;
        fitMount();
        layout=action()?Layout.DJI:normalLayout;
        meter=meters[body.ordinal()];
    }
    private void rememberOutput(Body forBody){
        var output=new CameraMemory(memory,"output."+forBody);
        output.put("curve",curve.id);
        output.put("photo",photo);output.put("log",log);output.put("audio",recordAudio);
        output.put("fps",java.util.Arrays.binarySearch(RATES,fps));output.put("softness",softness);
    }
    private void remember() {
        if(digital())rememberOutput(body);
        if(body==Body.DIGITAL){digitalLens=lens;normalLayout=layout;}
        if(body==Body.FILM){
            if(gate.roll120())mediumLens=lens;
            else if(gate==Gate.XPAN)xpanLens=lens;
            else filmLens=lens;
        }
        meters[body.ordinal()]=meter;
    }
    private final boolean[][] crossProcess=new boolean[2][Stock.values().length];
    // Only unfinished rolls from earlier versions have a preselected process.
    synchronized FilmProcess process(Stock stock,Gate format){
        return crossProcess[format.roll120()?1:0][stock.ordinal()]?FilmProcess.cross(stock):FilmProcess.NORMAL;
    }
    Stock film = Stock.NEG, instant = Stock.COLOR;
    int meter = 3;
    Capture.Format photo=Capture.Format.PNG;
    boolean log,recordAudio;
    CameraCurve curve=CameraCurve.SONY;
    int videoIndex(){return log?CameraCurve.ALL.indexOf(curve)+1:0;}
    void videoIndex(int index){log=index!=0;if(log)curve=CameraCurve.ALL.get(index-1);}
    void curveIndex(int index){curve=CameraCurve.ALL.get(index);}
    int fps=30;
    int softness=1;
    String softnessName() { return switch(softness) { case 0 -> "自然"; case 2 -> "奶油"; default -> "柔化"; }; }
    Capture.Format selected() {
        return stock()!=null || (photo.hdr && !Capture.supportsHdr()) ? Capture.Format.PNG : photo;
    }
    void cycleFormat(int d) {
        if (stock()!=null) return;
        var choices=Capture.Format.values();
        do { photo=choices[Math.floorMod(photo.ordinal()+d,choices.length)]; }
        while(d!=0 && photo.hdr && !Capture.supportsHdr());
    }
    void defaultOutput() { photo=Capture.Format.PNG;curve=CameraCurve.SONY; log=recordAudio=false; fps=30;videoSize(0);videoAspect(0); }
    String meterName() { return body==Body.FILM?FILM_METERS[meter]:new String[]{"平均测光","中央重点","点测光","光影原生"}[meter]; }
    Stock stock() { return digital()?null:body==Body.FILM ? film : instant; }
    int remaining() { return left(stock()); }
    Gate loadedGate(){return body==Body.FILM?gate:Gate.FULL;}
    int capacity(){return body==Body.INSTANT?8:gate.frames;}
    private int[] roll(Gate g){return used[g.roll120()?1:0];}
    synchronized int length(Stock s,Gate g){return roll(g)[s.ordinal()];}
    synchronized void recoverFilm(Stock s,Gate g,int units){
        boolean done=units>=g.length();
        pendingGates[g.roll120()?1:0][s.ordinal()]=done?null:g;
        boolean changed=length(s,g)!=units;
        roll(g)[s.ordinal()]=units;
        if(film==s && gate.roll120()==g.roll120()){
            if(!done)gate=g;
            loadedFilm=done?null:g;
            if(changed)windRequired=!done && manualWind;
        }
        if(changed)save();
    }
    synchronized int left(Stock s) {
        if(s==null)return -1;
        if(s.medium==Medium.PAPER)return 8-used[0][s.ordinal()];
        return (gate.length()-roll(gate)[s.ordinal()])/gate.pitch();
    }
    synchronized float fraction(Stock s){return s.medium==Medium.PAPER?left(s)/8f:1-roll(gate)[s.ordinal()]/(float)gate.length();}
    synchronized void reload() {
        if(stock()==null || remaining()!=0 || Capture.busy())return;
        if(body==Body.FILM && FilmRoll.hasFrames(Capture.albumRoot(),film,gate)) {
            Capture.status="胶卷仍在暂存，请重新打开相机恢复归档";return;
        }
        roll(loadedGate())[stock().ordinal()]=0;
        if(body==Body.FILM){loadedFilm=null;windRequired=false;}else {loadedPaper=null;InstantPrint.ejectSlide();}
        save();
    }
    synchronized void expose(Stock s,Gate exposed) {
        if(s==null)return;
        boolean paper=s.medium==Medium.PAPER;
        int[] roll=roll(exposed);
        int cost=paper?1:exposed.pitch();
        if(roll[s.ordinal()]+cost<=(paper?8:exposed.length())){
            roll[s.ordinal()]+=cost;
            if(paper)loadedPaper=roll[s.ordinal()]<8?s:null;
            save();
        }
    }
    private CameraKit(boolean phone) {
        this.phone=phone;
        path=FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time")
                .resolve(phone?"phone.properties":"camera.properties");
        if(phone) {
            // Migrate only the phone UI preferences from 1.4.13. No professional
            // exposure bank, lens, film state or output pipeline belongs to this session.
            var prefs=new Properties();
            if(Files.isRegularFile(path))try(var in=Files.newInputStream(path)){prefs.load(in);}
            catch(IOException | IllegalArgumentException e){LoggerFactory.getLogger("OneMcooInTime").warn("Phone settings",e);}
            var saved=new CameraMemory(prefs,"interface");
            ui.put("phoneRatio",saved.get("phoneRatio",INSTANCE.ui.get("phoneRatio",0,0,3),0,3));
            ui.put("phoneGridOff",(saved.has("phoneGridOff")?saved:INSTANCE.ui).flag("phoneGridOff"));
            return;
        }
        if (!Files.isRegularFile(path)) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(path)) {
            p.load(in);
            for(String key:p.stringPropertyNames()) if(key.startsWith("memory.")) memory.setProperty(key,p.getProperty(key));
            MediaFolders.load(this);
            body=Body.valueOf(p.getProperty("body","DIGITAL"));
            lens=LensSpec.valueOf(p.getProperty("lens","FREE"));
            Stock a=Stock.valueOf(p.getProperty("film","NEG")), b=Stock.valueOf(p.getProperty("instant","COLOR"));
            if (a.capacity==36) film=a;
            if (b.capacity==8) instant=b;
            meter=Math.clamp(Integer.parseInt(p.getProperty("meter","3")),0,body==Body.FILM?4:3);
            filmManual=Boolean.parseBoolean(p.getProperty("filmManual","false"));
            filmAutoMeter=Boolean.parseBoolean(p.getProperty("filmAutoMeter","true"));
            if(!filmAutoMeter)filmManual=true;
            imageCircle=Boolean.parseBoolean(p.getProperty("imageCircle","false"));
            manualWind=Boolean.parseBoolean(p.getProperty("manualWind","true"));
            sounds=Boolean.parseBoolean(p.getProperty("sounds","true"));
            focusSound=Boolean.parseBoolean(p.getProperty("focusSound","true"));
            shutterSound=ui.get("shutterSound",2,0,2);
            stampDate=Boolean.parseBoolean(p.getProperty("stampDate","false"));
            signature=p.getProperty("signature","");border=Math.clamp(Integer.parseInt(p.getProperty("border","0")),0,4);
            screen=Math.clamp(Integer.parseInt(p.getProperty("filmScreen","0")),0,3);
            if(Boolean.parseBoolean(p.getProperty("rangefinder","false")))screen=2;
            spot=Math.clamp(Integer.parseInt(p.getProperty("spot","1")),0,2);
            digitalLens=LensSpec.valueOf(p.getProperty("digitalLens",lens.name()));
            filmLens=LensSpec.valueOf(p.getProperty("filmLens",body==Body.FILM?lens.name():"TAK50"));
            mediumLens=LensSpec.valueOf(p.getProperty("mediumLens",filmLens.mediumFormat()?filmLens.name():"MF80"));
            xpanLens=LensSpec.valueOf(p.getProperty("xpanLens","MF90"));
            for(Body type:Body.values()) meters[type.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty("meter."+type.name(),Integer.toString(meters[type.ordinal()]))),0,type==Body.FILM?4:3);
            gate=Gate.valueOf(p.getProperty("gate","FULL"));
            for(Stock s:Stock.values()){
                crossProcess[0][s.ordinal()]=Boolean.parseBoolean(p.getProperty("cross.135."+s.name()));
                crossProcess[1][s.ordinal()]=Boolean.parseBoolean(p.getProperty("cross.120."+s.name()));
                int old=Math.clamp(Integer.parseInt(p.getProperty(s.name(),"0")),0,s.capacity);
                if(s.medium==Medium.PAPER)used[0][s.ordinal()]=old;
                else {
                    used[0][s.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty("roll.135."+s.name(),Integer.toString(old*Gate.FULL.pitch()))),0,Gate.FULL.length());
                    used[1][s.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty("roll.120."+s.name(),"0")),0,Gate.M66.length());
                }
            }
            if(p.containsKey("loadedFilm")) {
                String loaded=p.getProperty("loadedFilm");
                if(!loaded.isBlank())gate=loadedFilm=Gate.valueOf(loaded);
            }
            if(left(instant)>0 && left(instant)<8)loadedPaper=instant;
            windRequired=loadedFilm!=null && Boolean.parseBoolean(p.getProperty("windRequired","false"));
            photo=Capture.Format.valueOf(p.getProperty("photo","PNG"));
            softness=Math.clamp(Integer.parseInt(p.getProperty("softness","1")),0,2);
            log=Boolean.parseBoolean(p.getProperty("log","false"));
            curve=CameraCurve.find(memory.getProperty("memory.output."+body+".curve"));
            recordAudio=Boolean.parseBoolean(p.getProperty("recordAudio","false"));
            int rate=Integer.parseInt(p.getProperty("fps","30"));
            for (int value:RATES) if(rate==value) fps=rate;
            normalLayout=Layout.valueOf(p.getProperty("layout","SONY"));
            if(normalLayout==Layout.DJI){
                normalLayout=Layout.SONY;
                if(body==Body.DIGITAL){digitalLens=lens;body=Body.ACTION;meter=meters[body.ordinal()];}
            }
            layout=action()?Layout.DJI:normalLayout;
            if(action())lens=LensSpec.WIDE;
            if(!digital() && !memory.containsKey("memory.output.DIGITAL.photo"))rememberOutput(Body.DIGITAL);
            fitMount();
            remember();
        } catch (IOException | IllegalArgumentException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Camera settings",e); }
    }
    void save(){saveChecked();}
    synchronized boolean saveChecked() {
        if(phone){
            var prefs=new Properties();
            var saved=new CameraMemory(prefs,"interface");
            saved.put("phoneRatio",ui.get("phoneRatio",0,0,3));
            saved.put("phoneGridOff",ui.flag("phoneGridOff"));
            return write(prefs);
        }
        remember();
        Properties p = new Properties();
        p.putAll(memory);
        p.setProperty("digitalLens",digitalLens.name());p.setProperty("filmLens",filmLens.name());
        p.setProperty("mediumLens",mediumLens.name());p.setProperty("xpanLens",xpanLens.name());
        for(Body b:Body.values()) p.setProperty("meter."+b.name(),Integer.toString(meters[b.ordinal()]));
        p.setProperty("body",body.name()); p.setProperty("lens",lens.name());
        p.setProperty("layout",normalLayout.name());
        p.setProperty("filmManual",Boolean.toString(filmManual));p.setProperty("spot",Integer.toString(spot));
        p.setProperty("filmAutoMeter",Boolean.toString(filmAutoMeter));
        p.setProperty("imageCircle",Boolean.toString(imageCircle));
        p.setProperty("filmScreen",Integer.toString(screen));
        p.setProperty("film",film.name()); p.setProperty("instant",instant.name());
        p.setProperty("meter",Integer.toString(meter));
        p.setProperty("photo",photo.name());
        p.setProperty("softness",Integer.toString(softness));
        p.setProperty("log",Boolean.toString(log));
        p.setProperty("recordAudio",Boolean.toString(recordAudio));
        p.setProperty("fps",Integer.toString(fps));
        p.setProperty("gate",gate.name());
        p.setProperty("loadedFilm",loadedFilm==null?"":loadedFilm.name());
        p.setProperty("manualWind",Boolean.toString(manualWind));p.setProperty("windRequired",Boolean.toString(windRequired));
        p.setProperty("sounds",Boolean.toString(sounds));p.setProperty("signature",signature);
        p.setProperty("focusSound",Boolean.toString(focusSound));
        p.setProperty("memory.interface.shutterSound",Integer.toString(shutterSound));
        p.setProperty("stampDate",Boolean.toString(stampDate));p.setProperty("border",Integer.toString(border));
        for(Stock s:Stock.values()){
            if(s.medium==Medium.PAPER)p.setProperty(s.name(),Integer.toString(used[0][s.ordinal()]));
            else {
                p.setProperty("cross.135."+s.name(),Boolean.toString(crossProcess[0][s.ordinal()]));
                p.setProperty("cross.120."+s.name(),Boolean.toString(crossProcess[1][s.ordinal()]));
                p.setProperty("roll.135."+s.name(),Integer.toString(used[0][s.ordinal()]));
                p.setProperty("roll.120."+s.name(),Integer.toString(used[1][s.ordinal()]));
            }
        }
        return write(p);
    }
    private boolean write(Properties p) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp=Files.createTempFile(path.getParent(),"kit-", ".tmp");
            try (var out=Files.newOutputStream(tmp)) { p.store(out,"One Mcoo in Time"); }
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Cannot save kit",e);return false; }
    }
}
