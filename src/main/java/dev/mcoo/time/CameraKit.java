package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.awt.*;
import java.awt.image.BufferedImage;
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
    enum Lens {
        FREE("Free Zoom",14,600,1.2f,0,"自由变焦 · 可调叶片"), WIDE("Wide",14,24,2.8f,5,"超广角"), STANDARD("Standard",24,70,2.8f,7,"标准变焦"),
        PRIME("Portrait",85,85,1.8f,9,"轻量人像"), TELE("Tele",70,200,2.8f,8,"长焦变焦"), SUPER("Super Tele",200,600,5.6f,9,"超长焦"),
        AURORA("Aurora",24,24,1.4f,9,"星野广角"), STREET("Street",35,35,1.2f,11,"环境人像"),
        NOCTURNE("Nocturne",50,50,.95f,11,"夜景 · 极浅景深"), LUMEN("Lumen",58,58,1.4f,9,"柔和过渡"),
        VELVET("Velvet",85,85,1.2f,11,"柔润人像"), SONNET("Sonnet",135,135,1.8f,11,"远摄人像"),
        CINE25("Atlas 25",25,25,1.8f,11,"广角 · 低呼吸",2,1), CINE35("Atlas 35",35,35,1.4f,11,"标准 · 低呼吸",1.5f,1),
        CINE50("Atlas 50",50,50,1.2f,11,"高速 · 低呼吸",1.3f,1), CINEZOOM("Dolly",28,80,2.8f,11,"恒定通光量变焦",3,1),
        SCOPE50("Scope Blue",50,50,1.8f,10,"1.6× 变形 · 蓝色拉丝",2.1f,1.6f), SCOPE75("Scope Gold",75,75,2f,12,"2× 变形 · 琥珀拉丝",2.4f,2),
        TRAVEL("Voyager",28,400,4,9,"天涯头 · 14.3× 变焦"), FISH("Orbit",10,10,2.8f,7,"对角线鱼眼"),
        SWIRL("Helios 44-2",58,58,2,8,"八羽怪 · 4 组 6 片 · 旋焦"), BUBBLE("Opal",100,100,2.8f,15,"泡泡散景 · 亮边"),
        MIRROR("Eclipse",500,500,8,0,"折返 · 环形散景"), MACRO("Dew",100,100,2.8f,9,"微距 · 0.20 m"),
        LUX28("Summilux-M",28,28,1.4f,9,"ASPH. · 7 组 10 片"), LUX35("Summilux-M",35,35,1.4f,11,"ASPH. · 5 组 9 片"),
        NOX35("Noctilux-M",35,35,1.2f,11,"ASPH. · 5 组 10 片"), LUX50("Summilux-M",50,50,1.4f,11,"ASPH. · 5 组 8 片"),
        NOX50("Noctilux-M",50,50,.95f,11,"ASPH. · 5 组 8 片"), NOX75("Noctilux-M",75,75,1.25f,11,"ASPH. · 6 组 9 片"),
        PK20("CineAlta PK6",20,20,1.8f,9,"S35 · 超广角",2,1), PK25("CineAlta PK6",25,25,1.8f,9,"S35 · 广角",2,1),
        PK35("CineAlta PK6",35,35,1.8f,9,"S35 · 标准",2,1), PK50("CineAlta PK6",50,50,1.8f,9,"S35 · 中近景",2,1),
        PK85("CineAlta PK6",85,85,1.8f,9,"S35 · 特写",2,1), PK135("CineAlta PK6",135,135,1.8f,9,"S35 · 长焦",2,1),
        CY21("Distagon T*",21,21,2.8f,9,"Contax · TLS 改装",3.2f,1), CY28("Distagon T*",28,28,2,9,"Contax · Hollywood",2.2f,1),
        CY35("Distagon T*",35,35,1.4f,9,"Contax · TLS 改装",1.6f,1), CY50("Planar T* AE",50,50,1.4f,6,"Contax · 忍者星",1.6f,1),
        CY85("Planar T* AE",85,85,1.4f,8,"Contax · 忍者星",1.6f,1), CY100("Planar T*",100,100,2,9,"Contax · TLS 改装",2.1f,1),
        SATURN35("Saturn",35,35,2.8f,10,"1.6× · 13 组 18 片 · 中性",2.9f,1.6f), VENUS35("Venus",35,35,2.8f,10,"1.6× · 13 组 18 片",2.9f,1.6f),
        VENUS50("Venus",50,50,2.8f,10,"1.6× · 13 组 16 片",2.9f,1.6f), VENUS75("Venus",75,75,2.8f,10,"1.6× · 13 组 15 片",2.9f,1.6f),
        VENUS100("Venus",100,100,2.8f,13,"1.6× · 13 组 15 片",2.9f,1.6f), VENUS135("Venus",135,135,2.8f,12,"1.8× · 11 组 16 片",2.9f,1.8f),
        SHIFT("Axis TS",24,24,3.5f,8,"移轴 · ±12 mm / ±8.5°"),
        PANCAKE("SONY 饼干头",9,1200,.95f,11,"幻想镜头 · F0.95–22 · 内变焦"),
        PIPE("沧野 1250 抬镜",1250,1250,36,0,"水管头 · 固定 F36 · 低解析"),
        PURPLE("SONY 紫霞仙子",50,50,1.8f,7,"FE 50 趣味 G 版 · 5 组 6 片"),
        OM28("Zuiko Auto-W",28,28,2.8f,6,"OM · 轻巧广角"), FD35("Canon FD",35,35,2,8,"老款凹前组风格"),
        TAK50("Super-Takumar",50,50,1.4f,8,"M42 · 暖调柔光"), JUP9("Jupiter-9",85,85,2,15,"Sonnar 风格 · 柔焦人像"),
        NIK105("Nikkor AI-S",105,105,2.5f,7,"经典人像 · 层次过渡"), HEKTOR("Leitz Elmar",135,135,4,12,"旁轴远摄 · 低反差"),
        MF45("Fjord 45",45,45,3.5f,9,"120 · 645 广角"),MF65("Fjord 65",65,65,4,9,"120 · 6×7 广角"),
        MF80("Fjord 80",80,80,2.8f,8,"120 · 6×6 标准"),MF110("Fjord 110",110,110,2,9,"120 · 人像"),
        MF150("Fjord 150",150,150,4,9,"120 · 长焦"),MF90("Panorama 90",90,90,5.6f,10,"120 · 6×17 大像场");
        final String name,description;
        final int min,max,blades;
        final float open,transmission,squeeze;
        Lens(String name,int min,int max,float open,int blades,String description) {this(name,min,max,open,blades,description,open,1);}
        Lens(String name,int min,int max,float open,int blades,String description,float t,float squeeze) {
            this.name=name;this.min=min;this.max=max;this.open=open;this.blades=blades;this.description=description;
            this.transmission=t/open;this.squeeze=squeeze;
        }
        float maximum(float mm) {
            if(this!=TRAVEL)return open;
            return mm<=28?4:mm<=35?4.5f:mm<=50?5:mm<=70?5.6f:mm<=105?6.3f:mm<=200?7.1f:8;
        }
        String iris(float f) {
            if(transmission==1)return "F"+f;
            return "T"+Math.round(f*transmission*10)/10f;
        }
        String label() {return (min==max?""+min:min+"–"+max)+"mm   "+iris(open)+(this==TRAVEL?"–8":"");}
        boolean super35(){return switch(this){case PK20,PK25,PK35,PK50,PK85,PK135->true;default->false;};}
        boolean contax(){return switch(this){case CY21,CY28,CY35,CY50,CY85,CY100->true;default->false;};}
        boolean ninja(){return this==CY50 || this==CY85;}
        float circle(){return switch(this){
            case MF45->76;case MF65,MF150->105;case MF80,MF110->86;case MF90->205;
            case SHIFT->67;case FREE,PANCAKE->0;default->super35()?32:46;
        };}
        boolean closesAt16(){return switch(this){
            case SWIRL,LUX28,LUX35,LUX50,NOX35,NOX50,NOX75,SATURN35,VENUS35,VENUS50,VENUS75,VENUS100,VENUS135->true;
            default->false;
        };}
    }
    enum Gate {
        FULL("135  标准",36,24,36), XPAN("135  XPan",65,24,21),
        M645("120  645",56,41.5,16), M66("120  6×6",56,56,12), M67("120  6×7",69,56,10),
        M68("120  6×8",76,56,9), M69("120  6×9",84,56,8), M612("120  6×12",112,56,6), M617("120  6×17",168,56,4);
        final String title;
        final int width,frames;
        final double height;
        Gate(String title,int width,double height,int frames){this.title=title;this.width=width;this.height=height;this.frames=frames;}
        double ratio(){return width/height;}
        boolean roll120(){return this!=FULL && this!=XPAN;}
        // Least common multiples: exact fractional roll lengths, including mixed frame sizes.
        int length(){return roll120()?720:252;}
        int pitch(){return length()/frames;}
        String specs(){return width+" × "+(height==(int)height?Integer.toString((int)height):Double.toString(height))+" mm  /  "+frames+" 张";}
    }
    Gate gate=Gate.FULL;
    enum Medium {
        NEGATIVE("彩色负片"), SILVER("黑白负片"), SLIDE("反转片"), PAPER("一次成像");
        final String label;
        Medium(String label){this.label=label;}
        Stock[] stocks(){return java.util.Arrays.stream(Stock.values()).filter(s->s.medium==this).toArray(Stock[]::new);}
    }
    enum Stock {
        // Layer response: red/green/blue sensitivity, contrast, chroma, grain, halation, reciprocity loss.
        DAY("Sunlit 100",100,Medium.NEGATIVE,1.04f,1,.96f,1.02f,1.05f,.024f,.025f,.07f),
        NEG("Amber 400",400,Medium.NEGATIVE,1.14f,1,.87f,.94f,.98f,.045f,.04f,.1f),
        NIGHT("CineStill 800T",800,Medium.NEGATIVE,.8f,.98f,1.27f,1.05f,1.04f,.063f,.32f,.14f),
        PORTRA("Kodak Portra 400",400,Medium.NEGATIVE,1.07f,1,.95f,.87f,.87f,.036f,.03f,.09f),
        GOLD("Kodak Gold 200",200,Medium.NEGATIVE,1.17f,1.03f,.8f,1.04f,1.14f,.043f,.055f,.12f),
        SUPERIA("Fuji Superia 400",400,Medium.NEGATIVE,.95f,1.09f,1.04f,1.1f,1.07f,.049f,.035f,.12f),
        MONO("Silver 400",400,Medium.SILVER,.29f,.60f,.11f,1.16f,0,.052f,.04f,.13f),
        TRIX("Kodak Tri-X 400",400,Medium.SILVER,.32f,.52f,.16f,1.32f,0,.07f,.04f,.21f),
        HP5("Ilford HP5 Plus",400,Medium.SILVER,.27f,.54f,.19f,.96f,0,.061f,.03f,.18f),
        FP4("Ilford FP4 Plus",125,Medium.SILVER,.25f,.55f,.2f,1.14f,0,.031f,.025f,.2f),
        ACROS("Fuji Acros II",100,Medium.SILVER,.25f,.6f,.15f,1.12f,0,.016f,.015f,.02f),
        DELTA("Ilford Delta 3200",3200,Medium.SILVER,.24f,.56f,.2f,1.03f,0,.112f,.08f,.25f),
        VELVIA("Fuji Velvia 50",50,Medium.SLIDE,1.1f,1.05f,.99f,1.58f,1.39f,.018f,.012f,.14f),
        PROVIA("Fuji Provia 100F",100,Medium.SLIDE,.97f,1,1.06f,1.35f,1.07f,.016f,.016f,.04f),
        E100("Ektachrome E100",100,Medium.SLIDE,.96f,1,1.09f,1.43f,1.12f,.022f,.017f,.09f),
        K64("Kodachrome 64",64,Medium.SLIDE,1.13f,.98f,.92f,1.54f,1.11f,.029f,.018f,.18f),
        ASTIA("Fuji Astia 100F",100,Medium.SLIDE,1.04f,1,.98f,1.21f,.9f,.019f,.02f,.07f),
        SCALA("Agfa Scala 200X",200,Medium.SLIDE,.31f,.55f,.14f,1.55f,0,.039f,.03f,.17f),
        COLOR("Soft Color",800,Medium.PAPER,1.07f,1,.92f,.9f,.84f,.04f,.065f,.1f),
        BW("Soft Mono",800,Medium.PAPER,.29f,.6f,.11f,.96f,0,.053f,.04f,.12f),
        ICE("Frost Blue",800,Medium.PAPER,.81f,1.04f,1.24f,.98f,.87f,.029f,.04f,.12f),
        PEACH("Peach Milk",800,Medium.PAPER,1.24f,.98f,.88f,.8f,.77f,.045f,.08f,.1f),
        POP("Candy Pop",800,Medium.PAPER,1.05f,.95f,1.04f,1.25f,1.33f,.037f,.045f,.12f),
        SEPIA("Sepia 600",600,Medium.PAPER,1.24f,.99f,.71f,.97f,.24f,.067f,.07f,.14f);
        final String name;
        final int iso,capacity;
        final Medium medium;
        final float red,green,blue,contrast,chroma,grain,halo,loss;
        Stock(String name,int iso,Medium medium,float r,float g,float b,float contrast,float chroma,float grain,float halo,float loss){
            this.name=name;this.iso=iso;this.medium=medium;capacity=medium==Medium.PAPER?8:36;
            red=r;green=g;blue=b;this.contrast=contrast;this.chroma=chroma;this.grain=grain;this.halo=halo;this.loss=loss;
        }
        Color border(){return switch(this){case ICE->new Color(219,234,245);case PEACH->new Color(255,225,218);
            case POP->new Color(39,36,46);case SEPIA->new Color(233,214,181);default->new Color(249,247,239);};}
    }
    static final int[] RATES={24,25,30,50,60};
    static final CameraKit INSTANCE = new CameraKit();
    private final Path path = FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time/camera.properties");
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
    Lens lens = Lens.FREE;
    private Lens digitalLens=Lens.FREE,filmLens=Lens.TAK50,mediumLens=Lens.MF80,xpanLens=Lens.MF90;
    boolean fits(Lens candidate){
        return switch(body){
            case DIGITAL -> candidate.ordinal()<Lens.OM28.ordinal();
            case ACTION -> candidate==Lens.WIDE;
            case INSTANT -> candidate==Lens.FREE; // fixed optic, no interchangeable lens
            case FILM -> gate.roll120()?candidate.ordinal()>=Lens.MF45.ordinal():
                    (candidate.ordinal()>=Lens.OM28.ordinal() && candidate.ordinal()<Lens.MF45.ordinal()) || gate==Gate.XPAN && candidate==Lens.MF90;
        };
    }
    void fitMount(){
        if(fits(lens))return;
        lens=switch(body){
            case DIGITAL,INSTANT -> Lens.FREE;
            case ACTION -> Lens.WIDE;
            case FILM -> gate.roll120()?Lens.MF80:gate==Gate.XPAN?Lens.MF90:Lens.TAK50;
        };
    }
    private Lens mountedFilm(){return gate.roll120()?mediumLens:gate==Gate.XPAN?xpanLens:filmLens;}
    void changeGate(Gate next){
        Gate old=gate;remember();gate=next;resumeLegacy();
        if(old!=gate){lens=mountedFilm();fitMount();}
    }
    private final int[] meters={3,1,0,0};
    static final String[] FILM_METERS={"平均测光","中央重点","点测光","高光优先","五区测光"};
    boolean filmManual,filmAutoMeter=true;
    boolean imageCircle;
    boolean manualWind=true,sounds=true,focusSound=true,stampDate;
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
    boolean waist;
    boolean rangefinder;
    int spot=1;
    void switchBody(Body next) {
        if(body==next) return;
        remember();
        body=next;
        if(digital()){
            var output=new CameraMemory(memory,"output."+body);
            photo=output.option("photo",Capture.Format.PNG);
            log=output.flag("log");recordAudio=output.flag("audio");softness=output.get("softness",1,0,2);
            fps=RATES[output.get("fps",2,0,RATES.length-1)];
        }
        resumeLegacy();
        lens=action()?Lens.WIDE:digital()?digitalLens:body==Body.FILM?mountedFilm():Lens.FREE;
        fitMount();
        layout=action()?Layout.DJI:normalLayout;
        meter=meters[body.ordinal()];
    }
    private void rememberOutput(Body forBody){
        var output=new CameraMemory(memory,"output."+forBody);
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
    Stock film = Stock.NEG, instant = Stock.COLOR;
    int meter = 3;
    Capture.Format photo=Capture.Format.PNG;
    boolean log,recordAudio;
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
    void defaultOutput() { photo=Capture.Format.PNG; log=recordAudio=false; fps=30; }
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
        if(body==Body.FILM){loadedFilm=null;windRequired=false;}else loadedPaper=null;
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
    private CameraKit() {
        if (!Files.isRegularFile(path)) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(path)) {
            p.load(in);
            for(String key:p.stringPropertyNames()) if(key.startsWith("memory.")) memory.setProperty(key,p.getProperty(key));
            MediaFolders.load(this);
            body=Body.valueOf(p.getProperty("body","DIGITAL"));
            lens=Lens.valueOf(p.getProperty("lens","FREE"));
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
            stampDate=Boolean.parseBoolean(p.getProperty("stampDate","false"));
            signature=p.getProperty("signature","");border=Math.clamp(Integer.parseInt(p.getProperty("border","0")),0,4);
            screen=Math.clamp(Integer.parseInt(p.getProperty("filmScreen","0")),0,3);
            waist=Boolean.parseBoolean(p.getProperty("waist","false"));
            rangefinder=Boolean.parseBoolean(p.getProperty("rangefinder","false"));
            spot=Math.clamp(Integer.parseInt(p.getProperty("spot","1")),0,2);
            digitalLens=Lens.valueOf(p.getProperty("digitalLens",lens.name()));
            filmLens=Lens.valueOf(p.getProperty("filmLens",body==Body.FILM?lens.name():"TAK50"));
            mediumLens=Lens.valueOf(p.getProperty("mediumLens",filmLens.ordinal()>=Lens.MF45.ordinal()?filmLens.name():"MF80"));
            xpanLens=Lens.valueOf(p.getProperty("xpanLens","MF90"));
            for(Body type:Body.values()) meters[type.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty("meter."+type.name(),Integer.toString(meters[type.ordinal()]))),0,type==Body.FILM?4:3);
            gate=Gate.valueOf(p.getProperty("gate","FULL"));
            for(Stock s:Stock.values()){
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
            recordAudio=Boolean.parseBoolean(p.getProperty("recordAudio","false"));
            int rate=Integer.parseInt(p.getProperty("fps","30"));
            for (int value:RATES) if(rate==value) fps=rate;
            normalLayout=Layout.valueOf(p.getProperty("layout","SONY"));
            if(normalLayout==Layout.DJI){
                normalLayout=Layout.SONY;
                if(body==Body.DIGITAL){digitalLens=lens;body=Body.ACTION;meter=meters[body.ordinal()];}
            }
            layout=action()?Layout.DJI:normalLayout;
            if(action())lens=Lens.WIDE;
            if(!digital() && !memory.containsKey("memory.output.DIGITAL.photo"))rememberOutput(Body.DIGITAL);
            fitMount();
            remember();
        } catch (IOException | IllegalArgumentException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Camera settings",e); }
    }
    synchronized void save() {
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
        p.setProperty("filmScreen",Integer.toString(screen));p.setProperty("waist",Boolean.toString(waist));
        p.setProperty("rangefinder",Boolean.toString(rangefinder));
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
        p.setProperty("stampDate",Boolean.toString(stampDate));p.setProperty("border",Integer.toString(border));
        for(Stock s:Stock.values()){
            if(s.medium==Medium.PAPER)p.setProperty(s.name(),Integer.toString(used[0][s.ordinal()]));
            else {
                p.setProperty("roll.135."+s.name(),Integer.toString(used[0][s.ordinal()]));
                p.setProperty("roll.120."+s.name(),Integer.toString(used[1][s.ordinal()]));
            }
        }
        try {
            Files.createDirectories(path.getParent());
            Path tmp=Files.createTempFile(path.getParent(),"kit-", ".tmp");
            try (var out=Files.newOutputStream(tmp)) { p.store(out,"One Mcoo in Time"); }
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Cannot save kit",e); }
    }
    static BufferedImage print(BufferedImage src, Stock stock,Gate gate,InstantPrint.Imprint imprint) {
        if (stock==null) return src;
        boolean instant=stock.capacity==8;
        double ratio=instant?1:gate.ratio();
        int w=Math.min(src.getWidth(),(int)Math.round(src.getHeight()*ratio));
        int h=Math.min(src.getHeight(),(int)Math.round(src.getWidth()/ratio));
        var crop=src.getSubimage((src.getWidth()-w)/2,(src.getHeight()-h)/2,w,h);
        if (!instant) return crop;
        int edge=Math.max(1,w/16);
        var paper=new BufferedImage(w+2*edge,h+4*edge,BufferedImage.TYPE_INT_RGB);
        var g=paper.createGraphics();
        g.setColor(imprint.border());g.fillRect(0,0,paper.getWidth(),paper.getHeight());
        g.drawImage(crop,edge,edge,null);
        imprint.draw(g,edge,w);g.dispose();
        return paper;
    }
}
