package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import static org.lwjgl.glfw.GLFW.*;

/** One entry per shutter release. Decode away from the render thread. */
final class Album {
    private static final ExecutorService reader=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Mcoo playback").factory());
    private record Page(BufferedImage image,String caption,String status) {}
    private volatile Page page;
    private volatile int revision;
    private volatile List<Path> photos=List.of();
    private volatile boolean saving;
    private int index,ev,kelvin=5600,zoom=1;
    boolean open;
    private boolean develop;
    private Path root;
    Object state() {return page;}
    void close() {open=false;revision++;page=null;photos=List.of();}
    private Recipe custom;
    private int style;
    private Recipe recipe(){return style==Recipe.PRESETS.length?custom:Recipe.PRESETS[style];}
    void show(Path folder,Recipe current) {
        custom=current;
        root=folder;open=true;index=0;reset();
        int ticket=++revision;
        page=new Page(null,"","正在读取照片…");
        reader.execute(()->{
            try {
                Files.createDirectories(folder);
                Map<Path,Long> shots=new HashMap<>();
                try(var paths=Files.walk(folder,2)) {
                    paths.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).forEach(p->{
                        String n=p.getFileName().toString();
                        if(n.matches(".+\\.(png|jpg|dng|exr)"))shots.merge(p.resolveSibling(n.substring(0,n.length()-4)),p.toFile().lastModified(),Math::max);
                    });
                }
                var list=shots.keySet().stream().sorted(Comparator.<Path>comparingLong(shots::get).reversed()).toList();
                net.minecraft.client.Minecraft.getInstance().execute(()->{
                    if(ticket!=revision)return;
                    photos=list;
                    if(list.isEmpty())page=new Page(null,"","暂无照片");else load();
                });
            } catch(Exception e) {if(ticket==revision)page=new Page(null,"","无法打开相册");}
        });
    }
    private void reset() {ev=style=0;kelvin=5600;zoom=1;develop=false;}
    private static Path find(Path base,String... extensions) {
        for(String ext:extensions) {
            Path p=Path.of(base+"."+ext);
            if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))return p;
        }
        return null;
    }
    private void load() {
        int ticket=++revision,stops=ev,temp=kelvin;
        Path base=photos.get(index);boolean raw=develop;
        var grade=recipe();
        page=new Page(null,"","读取中…");
        reader.execute(()->{
            if(ticket!=revision)return;
            Page next;
            try {
                Path print=find(base,"png","jpg");
                if(!raw && print!=null) next=new Page(ImageIO.read(print.toFile()),Negative.caption(print),"");
                else {
                    Path file=find(base,"exr","dng");
                    var negative=new Negative(file);
                    next=new Page(negative.develop(stops,temp,false,grade),negative.caption,"");
                }
            } catch(Exception e) {next=new Page(null,"","照片读取失败");}
            if(ticket==revision)page=next;
        });
    }
    private void export() {
        Path base=photos.get(index);int stops=ev,temp=kelvin,ticket=revision;
        Page before=page;saving=true;
        var grade=recipe();
        reader.execute(()->{
            String status;
            try {
                var image=new Negative(find(base,"exr","dng")).develop(stops,temp,true,grade);
                Path dest=base.resolveSibling(base.getFileName()+"_EDIT_"+System.currentTimeMillis()+".png");
                try(var out=Files.newOutputStream(dest,StandardOpenOption.CREATE_NEW)) {ImageIO.write(image,"png",out);}
                status="已另存  "+dest.getFileName();
            } catch(Exception e) {status="显影失败";}
            if(ticket==revision)page=new Page(before.image,before.caption,status);
            saving=false;
        });
    }
    void key(int k) {
        if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE) {
            if(develop){reset();load();}else close();return;
        }
        if(photos.isEmpty() || saving)return;
        switch(k) {
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> {index=Math.floorMod(index+(k==GLFW_KEY_LEFT?-1:1),photos.size());reset();load();}
            case GLFW_KEY_Z -> zoom=zoom==4?1:zoom*2;
            case GLFW_KEY_C -> {if(develop){style=(style+1)%(Recipe.PRESETS.length+1);load();}}
            case GLFW_KEY_D -> {
                if(find(photos.get(index),"dng","exr")==null) {page=new Page(page.image,page.caption,"这张照片没有 RAW");return;}
                develop=!develop;load();
            }
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> {if(develop){ev=Math.clamp(ev+(k==GLFW_KEY_UP?1:-1),-12,12);load();}}
            case GLFW_KEY_LEFT_BRACKET,GLFW_KEY_RIGHT_BRACKET -> {if(develop){kelvin=Math.clamp(kelvin+(k==GLFW_KEY_RIGHT_BRACKET?200:-200),2400,9000);load();}}
            case GLFW_KEY_ENTER -> {if(develop && page.image!=null)export();}
        }
    }
    void paint(Graphics2D g,int w,int h) {
        Page p=page;var list=photos;
        g.setColor(new Color(13,15,18));g.fillRect(0,0,w,h);
        if(p==null)return;
        if(p.image!=null) {
            double scale=zoom*Math.min((w-24.)/p.image.getWidth(),(h-126.)/p.image.getHeight());
            int iw=(int)(p.image.getWidth()*scale),ih=(int)(p.image.getHeight()*scale);
            g.setClip(0,44,w,h-126);g.drawImage(p.image,(w-iw)/2,44+(h-126-ih)/2,iw,ih,null);g.setClip(null);
        }
        g.setFont(new Font("SansSerif",Font.BOLD,16));g.setColor(Color.WHITE);
        if(!list.isEmpty())g.drawString((index+1)+" / "+list.size()+"     "+root.relativize(list.get(index))+"     ×"+zoom,20,29);
        g.drawString(p.caption,20,h-56);
        g.setColor(new Color(255,190,75));
        g.drawString(saving?"正在显影…":p.status,20,h/2);
        g.drawString(develop?String.format(Locale.ROOT,"RAW  ↑↓ %+.1f EV   [ ] %d K   C %s   Enter 另存 PNG   Esc 返回",ev/3.,kelvin,recipe().name()):"← → 翻页      Z 放大      D RAW 显影      Esc 返回取景",20,h-20);
    }
}
