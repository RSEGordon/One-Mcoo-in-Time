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
    enum Body {
        DIGITAL("M-1", "全画幅数码", "36 × 24 mm  /  DNG · EXR · PNG"),
        FILM("F-35", "35 mm 胶片", "36 × 24 mm  /  36 EXP · 3:2"),
        INSTANT("I-8", "一次成像", "62 × 62 mm  /  8 EXP · 1:1");
        final String name, label, specs;
        Body(String name,String label,String specs) { this.name=name; this.label=label; this.specs=specs; }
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
    static final CameraKit INSTANCE = new CameraKit();
    private final Path path = FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time/camera.properties");
    private final int[] used = new int[Stock.values().length];
    Body body = Body.DIGITAL;
    Lens lens = Lens.FREE;
    Stock film = Stock.NEG, instant = Stock.COLOR;
    int meter = 3;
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
            body=Body.valueOf(p.getProperty("body","DIGITAL"));
            lens=Lens.valueOf(p.getProperty("lens","FREE"));
            Stock a=Stock.valueOf(p.getProperty("film","NEG")), b=Stock.valueOf(p.getProperty("instant","COLOR"));
            if (a.capacity==36) film=a;
            if (b.capacity==8) instant=b;
            meter=Math.clamp(Integer.parseInt(p.getProperty("meter","3")),0,3);
            for(Stock s:Stock.values()) used[s.ordinal()]=Math.clamp(Integer.parseInt(p.getProperty(s.name(),"0")),0,s.capacity);
        } catch (IOException | IllegalArgumentException e) { LoggerFactory.getLogger("OneMcooInTime").warn("Camera settings",e); }
    }
    synchronized void save() {
        Properties p = new Properties();
        p.setProperty("body",body.name()); p.setProperty("lens",lens.name());
        p.setProperty("film",film.name()); p.setProperty("instant",instant.name());
        p.setProperty("meter",Integer.toString(meter));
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
