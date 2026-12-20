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
        FILM("胶片相机", "35 mm  /  36 EXP · 3:2"),
        INSTANT("拍立得", "62 × 62 mm  /  8 张 · 1:1");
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
        SHIFT("Axis TS",24,24,3.5f,8,"移轴 · ±12 mm / ±8.5°");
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
        boolean closesAt16(){return switch(this){
            case SWIRL,LUX28,LUX35,LUX50,NOX35,NOX50,NOX75,SATURN35,VENUS35,VENUS50,VENUS75,VENUS100,VENUS135->true;
            default->false;
        };}
    }
    enum Stock {
        DAY("Sunlit 100",100,36,1), NEG("Amber 400",400,36,2), NIGHT("Tungsten 800",800,36,3), MONO("Silver 400",400,36,4),
        COLOR("Soft Color",800,8,5), BW("Soft Mono",800,8,6);
        final String name;
        final int iso, capacity, curve;
        Stock(String name,int iso,int capacity,int curve) { this.name=name; this.iso=iso; this.capacity=capacity; this.curve=curve; }
    }
    static final int[] RATES={24,25,30,50,60};
    static final CameraKit INSTANCE = new CameraKit();
    private final Path path = FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time/camera.properties");
    private final int[] used = new int[Stock.values().length];
    final Properties memory=new Properties();
    Body body = Body.DIGITAL;
    Layout layout=Layout.SONY;
    boolean digital() {return body==Body.DIGITAL;}
    String quickLabel() {return digital()?layout.quick:body==Body.FILM?"胶卷":"相纸";}
    Lens lens = Lens.FREE;
    private Lens digitalLens=Lens.FREE,filmLens=Lens.STANDARD;
    private final int[] meters={3,1,0};
    void switchBody(Body next) {
        if(body==next) return;
        remember();
        body=next;
        lens=digital()?digitalLens:body==Body.FILM?filmLens:Lens.FREE;
        meter=meters[body.ordinal()];
    }
    private void remember() {
        if(digital()) digitalLens=lens;
        if(body==Body.FILM) filmLens=lens;
        meters[body.ordinal()]=meter;
    }
    Stock film = Stock.NEG, instant = Stock.COLOR;
    int meter = 3;
    Capture.Format photo=Capture.Format.PNG;
    boolean log;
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
    void defaultOutput() { photo=Capture.Format.PNG; log=false; fps=30; }
    String meterName() { return new String[]{"平均测光","中央重点","点测光","光影原生"}[meter]; }
    Stock stock() { return body==Body.DIGITAL ? null : body==Body.FILM ? film : instant; }
    int remaining() { return left(stock()); }
    synchronized int left(Stock s) { return s == null ? -1 : s.capacity-used[s.ordinal()]; }
    synchronized void reload() { if(stock()!=null) { used[stock().ordinal()]=0; save(); } }
    synchronized void expose(Stock s) {
        if (s!=null && left(s)>0) { used[s.ordinal()]++; save(); }
    }
    private CameraKit() {
        if (!Files.isRegularFile(path)) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(path)) {
            p.load(in);
            for(String key:p.stringPropertyNames()) if(key.startsWith("memory.")) memory.setProperty(key,p.getProperty(key));
            body=Body.valueOf(p.getProperty("body","DIGITAL"));
            lens=Lens.valueOf(p.getProperty("lens","FREE"));
            Stock a=Stock.valueOf(p.getProperty("film","NEG")), b=Stock.valueOf(p.getProperty("instant","COLOR"));
            if (a.capacity==36) film=a;
            if (b.capacity==8) instant=b;
            meter=Math.clamp(Integer.parseInt(p.getProperty("meter","3")),0,3);
            digitalLens=Lens.valueOf(p.getProperty("digitalLens",lens.name()));
            filmLens=Lens.valueOf(p.getProperty("filmLens",body==Body.FILM?lens.name():"STANDARD"));
            for(Body type:Body.values()) meters[type.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty("meter."+type.name(),Integer.toString(meters[type.ordinal()]))),0,3);
            remember();
            for(Stock s:Stock.values()) used[s.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty(s.name(),"0")),0,s.capacity);
            photo=Capture.Format.valueOf(p.getProperty("photo","PNG"));
            softness=Math.clamp(Integer.parseInt(p.getProperty("softness","1")),0,2);
            log=Boolean.parseBoolean(p.getProperty("log","false"));
            int rate=Integer.parseInt(p.getProperty("fps","30"));
            for (int value:RATES) if(rate==value) fps=rate;
            layout=Layout.valueOf(p.getProperty("layout","SONY"));
        } catch (IOException | IllegalArgumentException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Camera settings",e); }
    }
    synchronized void save() {
        remember();
        Properties p = new Properties();
        p.putAll(memory);
        p.setProperty("digitalLens",digitalLens.name());p.setProperty("filmLens",filmLens.name());
        for(Body b:Body.values()) p.setProperty("meter."+b.name(),Integer.toString(meters[b.ordinal()]));
        p.setProperty("body",body.name()); p.setProperty("lens",lens.name());
        p.setProperty("layout",layout.name());
        p.setProperty("film",film.name()); p.setProperty("instant",instant.name());
        p.setProperty("meter",Integer.toString(meter));
        p.setProperty("photo",photo.name());
        p.setProperty("softness",Integer.toString(softness));
        p.setProperty("log",Boolean.toString(log));
        p.setProperty("fps",Integer.toString(fps));
        for(Stock s:Stock.values()) p.setProperty(s.name(),Integer.toString(used[s.ordinal()]));
        try {
            Files.createDirectories(path.getParent());
            Path tmp=Files.createTempFile(path.getParent(),"kit-", ".tmp");
            try (var out=Files.newOutputStream(tmp)) { p.store(out,"One Mcoo in Time"); }
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Cannot save kit",e); }
    }
    static BufferedImage print(BufferedImage src, Stock stock) {
        if (stock==null) return src;
        boolean instant=stock.capacity==8;
        double ratio=instant?1:1.5;
        int w=Math.min(src.getWidth(),(int)(src.getHeight()*ratio));
        int h=Math.min(src.getHeight(),(int)(src.getWidth()/ratio));
        var crop=src.getSubimage((src.getWidth()-w)/2,(src.getHeight()-h)/2,w,h);
        if (!instant) return crop;
        int edge=Math.max(1,w/16);
        var paper=new BufferedImage(w+2*edge,h+4*edge,BufferedImage.TYPE_INT_RGB);
        var g=paper.createGraphics();
        g.setColor(new Color(249,247,239));g.fillRect(0,0,paper.getWidth(),paper.getHeight());
        g.drawImage(crop,edge,edge,null);g.dispose();
        return paper;
    }
}
