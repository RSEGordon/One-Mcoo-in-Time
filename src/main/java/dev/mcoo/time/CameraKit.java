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
        DIGITAL("数码相机", "36 × 24 mm  /  DNG · EXR · PNG"),
        FILM("胶片相机", "35 mm  /  36 EXP · 3:2"),
        INSTANT("拍立得", "62 × 62 mm  /  8 张 · 1:1");
        final String label, specs;
        Body(String label,String specs) { this.label=label; this.specs=specs; }
    }
    enum Lens {
        FREE("Free Zoom",14,600,1.2f,0), WIDE("Wide",14,24,2.8f,5), STANDARD("Standard",24,70,2.8f,7),
        PRIME("Portrait",85,85,1.8f,9), TELE("Tele",70,200,2.8f,8), SUPER("Super Tele",200,600,5.6f,9);
        final String name;
        final int min,max,blades;
        final float open;
        Lens(String name,int min,int max,float open,int blades) { this.name=name; this.min=min; this.max=max; this.open=open; this.blades=blades; }
        String label() { return (min==max?""+min:min+"–"+max)+"mm   F"+open; }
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
