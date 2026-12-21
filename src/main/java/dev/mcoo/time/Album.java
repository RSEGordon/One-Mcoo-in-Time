package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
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
    private Library library;
    private List<Path> all=List.of();
    private List<Path> rolls=List.of();
    private int roll=-1;
    private boolean filmOnly;
    private final FilmDesk desk=new FilmDesk();
    private boolean shelf,strip,positive;
    private BufferedImage[] stripCells;
    private int loadedRoll=-1;
    private volatile int stripTicket;
    boolean animating(){return open && strip && desk.animating();}
    private boolean grid,favorites,confirm;
    private String draft;
    boolean typing(){return draft!=null;}
    void type(int codepoint){if(typing() && !Character.isISOControl(codepoint) && draft.codePointCount(0,draft.length())<36)draft+=Character.toString(codepoint);}
    private volatile BufferedImage[] cells;
    Object state() {return page;}
    void close() {open=strip=shelf=false;revision++;stripTicket++;page=null;photos=all=List.of();cells=stripCells=null;library=null;}
    private Recipe custom;
    private int style;
    private Recipe recipe(){return style==Recipe.PRESETS.length?custom:Recipe.PRESETS[style];}
    void show(Path folder,Recipe current) {show(folder,current,false);}
    void show(Path folder,Recipe current,boolean film) {
        filmOnly=film;roll=-1;rolls=List.of();
        shelf=film;strip=positive=false;loadedRoll=-1;stripCells=null;
        custom=current;
        root=folder;open=true;index=0;reset();
        grid=favorites=confirm=false;
        var catalog=new Library(folder);library=catalog;
        int ticket=++revision;
        page=new Page(null,"","正在读取照片…");
        reader.execute(()->{
            try {
                Files.createDirectories(folder);
                catalog.load();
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
                    all=list;rolls=list.stream().map(Path::getParent).filter(FilmRoll::published).distinct().toList();
                    if(filmOnly){roll=rolls.isEmpty()?-1:0;page=new Page(null,"","");return;}
                    filter();
                });
            } catch(Exception e) {if(ticket==revision)page=new Page(null,"","无法打开相册");}
        });
    }
    private void reset() {ev=style=0;kelvin=5600;zoom=1;develop=false;draft=null;}
    static Path find(Path base,String... extensions) {
        for(String ext:extensions) {
            Path p=Path.of(base+"."+ext);
            if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))return p;
        }
        return null;
    }
    private void load() {
        confirm=false;
        if(photos.isEmpty()){revision++;cells=null;page=new Page(null,"",favorites?"暂无收藏，按 F 返回全部":filmOnly?"还没有拍完的胶卷，请拍完一卷后再看":"暂无照片");return;}
        if(strip){loadStrip();return;}
        if(grid){loadGrid();return;}
        int ticket=++revision,stops=ev,temp=kelvin;
        Path base=photos.get(index);boolean raw=develop;
        var grade=recipe();
        page=new Page(null,"","读取中…");
        reader.execute(()->{
            if(ticket!=revision)return;
            Page next;
            try {
                Path print=find(base,"png","jpg");
                if(!raw && print!=null) next=new Page(ImageIO.read(print.toFile()),FilmRoll.blank(base)?"未曝光":Negative.caption(print),"");
                else {
                    Path file=find(base,"exr","dng");
                    var negative=Negative.read(file,stops,temp,1280,grade);
                    next=new Page(negative.image(),negative.caption(),"");
                }
            } catch(Exception e) {next=new Page(null,"","照片读取失败");}
            if(ticket==revision)page=next;
        });
    }
    private void openStrip(boolean first){
        shelf=grid=favorites=false;strip=true;
        if(first){index=0;positive=false;loadedRoll=-1;}
        filter();desk.move(index,first);
    }
    private void loadStrip(){
        var frames=photos;var folder=rolls.get(roll);var stock=FilmRoll.stock(folder);
        var catalog=library;boolean invert=!positive && FilmDesk.negative(stock);
        int ticket=++revision,selected=index;var base=frames.get(selected);
        page=new Page(null,"","读取中…");
        if(loadedRoll!=roll || stripCells==null || stripCells.length!=frames.size()){
            loadedRoll=roll;stripCells=new BufferedImage[frames.size()];int generation=++stripTicket;
            var images=stripCells;
            reader.execute(()->{
                for(int i=0;i<frames.size() && generation==stripTicket;i++){
                    int at=(selected+i)%frames.size();var path=frames.get(at);
                    try{
                        var thumb=catalog.thumbnail(path);
                        var result=invert?FilmDesk.emulsion(thumb,stock,FilmRoll.blank(path)):thumb;
                        net.minecraft.client.Minecraft.getInstance().execute(()->{
                            if(generation==stripTicket){images[at]=result;if(strip && open){var old=page;page=new Page(old.image,old.caption,old.status);}}
                        });
                    }catch(IOException | RuntimeException ignored){}
                }
            });
        }
        reader.execute(()->{
            if(ticket!=revision)return;
            try{
                var preview=ImageIO.read(find(base,"png").toFile());
                if(invert)preview=FilmDesk.emulsion(preview,stock,FilmRoll.blank(base));
                if(ticket==revision)page=new Page(preview,"","");
            }catch(Exception e){if(ticket==revision)page=new Page(null,"","此格无法读取");}
        });
    }
    private void exportFilm(boolean cut){
        if(saving || photos.isEmpty())return;
        int ticket=revision;var base=photos.get(index);var before=page;saving=true;
        reader.execute(()->{
            String result;
            try{var path=FilmDesk.export(base,cut);result=(cut?"已裁片 · film-cuts/":"已扫描 · scans/")+path.getFileName();}
            catch(Exception error){result="导出失败，请检查磁盘和原片";}
            if(ticket==revision)page=new Page(before.image,before.caption,result);
            saving=false;
        });
    }
    private void loadGrid() {
        int ticket=++revision,first=index/9*9;
        var batch=photos.subList(first,Math.min(photos.size(),first+9));
        var catalog=library;cells=null;page=new Page(null,"","读取缩略图…");
        reader.execute(()->{
            var result=new BufferedImage[batch.size()];
            for(int i=0;i<result.length;i++) {
                if(ticket!=revision)return;
                try {result[i]=catalog.thumbnail(batch.get(i));}catch(Exception ignored) { /* One bad file must not hide the rest. */ }
            }
            net.minecraft.client.Minecraft.getInstance().execute(()->{
                if(ticket==revision){cells=result;page=new Page(null,"","");}
            });
        });
    }
    private void filter(){
        var stream=all.stream();
        if(roll>=0)stream=stream.filter(p->p.getParent().equals(rolls.get(roll))).sorted();
        else if(filmOnly)stream=java.util.stream.Stream.empty();
        else stream=stream.filter(p->!FilmRoll.blank(p));
        photos=(favorites?stream.filter(library::favorite):stream).toList();
        index=Math.clamp(index,0,Math.max(0,photos.size()-1));reset();load();
    }
    private void select(int next){
        if(strip){index=Math.clamp(next,0,photos.size()-1);desk.move(index,false);load();return;}
        int old=index;index=Math.floorMod(next,photos.size());reset();confirm=false;
        if(!grid || old/9!=index/9)load();
    }
    private void manage(int key){
        Path base=photos.get(index);
        try {
            if(key==GLFW_KEY_DELETE){confirm=true;return;}
            if(confirm && key==GLFW_KEY_ENTER){
                confirm=false;saving=true;int ticket=++revision;var catalog=library;
                reader.execute(()->{
                    boolean moved;
                    try {catalog.archive(base);moved=true;}catch(java.io.IOException error){moved=false;}
                    boolean success=moved;
                    net.minecraft.client.Minecraft.getInstance().execute(()->{
                        saving=false;if(ticket!=revision)return;
                        if(success){all=all.stream().filter(p->!p.equals(base)).toList();filter();}
                        else page=new Page(page.image,page.caption,"无法移动文件，请关闭占用原片的程序");
                    });
                });return;
            }
            boolean fav=library.favorite(base);
            library.mark(base,key==GLFW_KEY_S?library.rating(base):key-GLFW_KEY_0,key==GLFW_KEY_S?!fav:fav);
            if(favorites && key==GLFW_KEY_S)filter();
        }catch(java.io.IOException error){confirm=false;page=new Page(page.image,page.caption,"无法保存相册变更");}
    }
    void click(double x,double y,int w,int h,boolean back){
        if(back){key(GLFW_KEY_ESCAPE);return;}
        if(confirm || typing() || saving)return;
        int px=(int)(x*w),py=(int)(y*h);
        if(shelf){
            int hit=FilmDesk.boxHit(px,py,w,h,roll,rolls.size());
            if(hit>=0){roll=hit;openStrip(true);}return;
        }
        if(strip){
            if(py<53 && px<135){key(GLFW_KEY_ESCAPE);return;}
            if(py>=h-253 && py<h-93){int i=desk.frameAt(px,w);if(i>=0 && i<photos.size())select(i);return;}
            int[] keys={GLFW_KEY_N,GLFW_KEY_P,GLFW_KEY_C,GLFW_KEY_E,GLFW_KEY_ENTER};
            for(int i=0;i<keys.length;i++)if(FilmDesk.button(i,w,h).contains(px,py)){key(keys[i]);return;}
            if(py>46 && py<h-280)key(GLFW_KEY_ENTER);return;
        }
        if(!grid){key(x<.5?GLFW_KEY_LEFT:GLFW_KEY_RIGHT);return;}
        int row=(int)Math.floor((y*h-44)*3/(h-126));
        int next=index/9*9+row*3+(int)(x*3);
        if(row>=0 && row<3 && next<photos.size()){index=next;grid=false;load();}
    }
    private void contactSheet(){
        Path folder=rolls.get(roll);
        var frames=all.stream().filter(p->p.getParent().equals(folder)).sorted().toList();
        if(frames.isEmpty())return;
        int ticket=revision;var catalog=library;var before=page;
        saving=true;
        reader.execute(()->{
            String status;
            try {
                Path result=catalog.contactSheet(folder,frames);
                status="已导出接触表 · "+result.getFileName();
            }catch(Exception e){status="接触表导出失败";}
            if(ticket==revision)page=new Page(before.image,before.caption,status);
            saving=false;
        });
    }
    private void export() {
        Path base=photos.get(index);int stops=ev,temp=kelvin,ticket=revision;
        Page before=page;saving=true;
        var grade=recipe();
        reader.execute(()->{
            String status;
            try {
                var image=Negative.read(find(base,"exr","dng"),stops,temp,Integer.MAX_VALUE,grade).image();
                Path dest=base.resolveSibling(base.getFileName()+"_EDIT_"+System.currentTimeMillis()+".png");
                try(var out=Files.newOutputStream(dest,StandardOpenOption.CREATE_NEW)) {ImageIO.write(image,"png",out);}
                status="已另存  "+dest.getFileName();
            } catch(Exception e) {status="显影失败";}
            if(ticket==revision)page=new Page(before.image,before.caption,status);
            saving=false;
        });
    }
    void key(int k) {
        if(typing()){
            if(k==GLFW_KEY_ESCAPE)draft=null;
            else if(k==GLFW_KEY_BACKSPACE && !draft.isEmpty())draft=draft.substring(0,draft.offsetByCodePoints(draft.length(),-1));
            else if(k==GLFW_KEY_ENTER){
                try{library.annotate(photos.get(index),draft);draft=null;}
                catch(java.io.IOException error){page=new Page(page.image,page.caption,"备注保存失败");}
            }
            return;
        }
        if(confirm){if(k==GLFW_KEY_ENTER)manage(k);else confirm=false;return;}
        if(shelf){
            if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE){
                if(filmOnly)close();else {shelf=false;roll=-1;index=0;filter();}return;
            }
            if(rolls.isEmpty())return;
            switch(k){
                case GLFW_KEY_LEFT,GLFW_KEY_UP,GLFW_KEY_PAGE_UP -> roll=Math.floorMod(roll-1,rolls.size());
                case GLFW_KEY_RIGHT,GLFW_KEY_DOWN,GLFW_KEY_PAGE_DOWN -> roll=(roll+1)%rolls.size();
                case GLFW_KEY_ENTER -> openStrip(true);
            }
            return;
        }
        if(strip){
            if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE){
                strip=false;stripTicket++;revision++;stripCells=null;loadedRoll=-1;
                shelf=true;page=new Page(null,"","");return;
            }
            if(saving || photos.isEmpty())return;
            switch(k){
                case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> select(index+(k==GLFW_KEY_LEFT?-1:1));
                case GLFW_KEY_HOME -> select(0);
                case GLFW_KEY_END -> select(photos.size()-1);
                case GLFW_KEY_N -> {if(FilmDesk.negative(FilmRoll.stock(rolls.get(roll)))){positive=!positive;loadedRoll=-1;load();}}
                case GLFW_KEY_ENTER -> {strip=false;load();}
                case GLFW_KEY_P -> exportFilm(false);
                case GLFW_KEY_C -> exportFilm(true);
                case GLFW_KEY_E -> contactSheet();
                case GLFW_KEY_PAGE_DOWN,GLFW_KEY_PAGE_UP -> {roll=Math.floorMod(roll+(k==GLFW_KEY_PAGE_DOWN?1:-1),rolls.size());openStrip(true);}
            }
            return;
        }
        if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE) {
            if(roll>=0 && !develop && !photos.isEmpty()){
                var base=photos.get(index);index=(int)all.stream().filter(p->p.getParent().equals(base.getParent()) && p.compareTo(base)<0).count();openStrip(false);
            }
            else if(!filmOnly && (develop || grid)){grid=false;reset();load();}else close();return;
        }
        if(k==GLFW_KEY_B && !develop && !saving && !rolls.isEmpty()){
            revision++;roll=Math.max(0,roll);shelf=true;grid=false;page=new Page(null,"","");return;
        }
        if((k==GLFW_KEY_PAGE_DOWN || k==GLFW_KEY_PAGE_UP) && !saving && !rolls.isEmpty()) {
            int d=k==GLFW_KEY_PAGE_DOWN?1:-1;
            roll=filmOnly?Math.floorMod(roll+d,rolls.size()):Math.floorMod(roll+1+d,rolls.size()+1)-1;
            if(roll>=0)openStrip(true);else{grid=true;index=0;favorites=false;filter();}return;
        }
        if(k==GLFW_KEY_F && !develop && !saving && !all.isEmpty()){favorites=!favorites;index=0;filter();return;}
        if(photos.isEmpty() || saving)return;
        if(!grid && !develop && FilmRoll.published(photos.get(index).getParent())){
            if(k==GLFW_KEY_P || k==GLFW_KEY_C){exportFilm(k==GLFW_KEY_C);return;}
            if(k==GLFW_KEY_G || k==GLFW_KEY_N){
                var base=photos.get(index);roll=rolls.indexOf(base.getParent());
                if(roll>=0){index=(int)all.stream().filter(p->p.getParent().equals(base.getParent()) && p.compareTo(base)<0).count();positive=false;loadedRoll=-1;openStrip(false);}return;
            }
        }
        if(k==GLFW_KEY_M && !grid && !develop && page.image!=null){
            int ticket=revision;var current=page;
            page=new Page(current.image,current.caption,"正在印制原版地图…");
            PhotoMap.send(net.minecraft.client.Minecraft.getInstance().getConnection(),current.image,message->{
                if(ticket==revision)page=new Page(current.image,current.caption,message);
                else Capture.status=message;
            });return;
        }
        if(k==GLFW_KEY_F6 && !grid && !develop && page.image!=null){
            page=new Page(page.image,page.caption,WallPrint.toggle(page.image));return;
        }
        if(k==GLFW_KEY_E && roll>=0 && !develop && (!grid || cells!=null)){contactSheet();return;}
        if(k==GLFW_KEY_F4 && !grid && !develop){draft=library.note(photos.get(index));return;}
        if(!develop && (k==GLFW_KEY_S || k==GLFW_KEY_DELETE || k>=GLFW_KEY_0 && k<=GLFW_KEY_5)){manage(k);return;}
        if(!develop && (k==GLFW_KEY_G || grid && k==GLFW_KEY_ENTER)){grid=!grid;reset();load();return;}
        if(grid){
            switch(k){case GLFW_KEY_UP->select(index-3);case GLFW_KEY_DOWN->select(index+3);case GLFW_KEY_LEFT->select(index-1);case GLFW_KEY_RIGHT->select(index+1);}
            return;
        }
        switch(k) {
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> select(index+(k==GLFW_KEY_LEFT?-1:1));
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
        if(shelf){FilmDesk.shelf(g,rolls,roll,w,h);return;}
        if(strip && !list.isEmpty()){desk.paint(g,w,h,list,stripCells,p.image,positive,saving?"正在导出…":p.status);return;}
        if(grid && cells!=null) {
            var batch=cells;int cw=w/3,ch=(h-126)/3;
            for(int i=0;i<batch.length;i++) {
                int x=i%3*cw,y=44+i/3*ch;
                g.setColor(i==index%9?new Color(255,182,64):new Color(32,35,40));g.fillRect(x+2,y+2,cw-4,ch-4);
                var im=batch[i];if(im==null)continue;
                double s=Math.min((cw-12.)/im.getWidth(),(ch-12.)/im.getHeight());
                int iw=(int)(s*im.getWidth()),ih=(int)(s*im.getHeight());
                g.drawImage(im,x+(cw-iw)/2,y+(ch-ih)/2,iw,ih,null);
            }
        } else if(p.image!=null) {
            double scale=zoom*Math.min((w-24.)/p.image.getWidth(),(h-126.)/p.image.getHeight());
            int iw=(int)(p.image.getWidth()*scale),ih=(int)(p.image.getHeight()*scale);
            g.setClip(0,44,w,h-126);g.drawImage(p.image,(w-iw)/2,44+(h-126-ih)/2,iw,ih,null);g.setClip(null);
        }
        g.setFont(new Font("SansSerif",Font.BOLD,16));g.setColor(Color.WHITE);
        if(!list.isEmpty())g.drawString((favorites?"收藏  ":"")+library.badge(list.get(index)),w-170,29);
        if(roll>=0)g.drawString("卷 "+(roll+1)+" / "+rolls.size()+"    "+rolls.get(roll).getFileName()+"    "+(list.isEmpty()?0:index+1)+" / "+list.size(),20,29);
        else if(!list.isEmpty())g.drawString((index+1)+" / "+list.size()+"     "+root.relativize(list.get(index))+"     ×"+zoom,20,29);
        g.drawString(grid?"方向键 选择    Enter 查看    PgUp / PgDn 换卷"+(roll>=0?"    E 导出整卷接触表":""):p.caption,20,h-56);
        if(!grid && !list.isEmpty())g.drawString((develop?"":(FilmRoll.published(list.get(index).getParent())?"P 扫描   C 裁片   G 胶片条   ":rolls.isEmpty()?"":"B 暗盒   ")+"M 印地图   F6 本地挂画   ")+"F4 备注   "+library.note(list.get(index)),20,h-36);
        g.setColor(new Color(255,190,75));
        g.drawString(saving?"正在处理…":p.status,20,h/2);
        g.drawString(develop?String.format(Locale.ROOT,"RAW  ↑↓ %+.1f EV   [ ] %d K   C %s   Enter 另存 PNG   Esc 返回",ev/3.,kelvin,recipe().name()):filmOnly?"← → 翻页   PgUp / PgDn 换卷   G 接触表   Z 放大   0–5 评级   S 收藏   Esc 返回":"← → 翻页   G 索引   Z 放大   D 显影   0–5 评级   S 收藏   F 筛选   Del 回收站   Esc 返回",20,h-20);
        if(confirm){g.setColor(Color.BLACK);g.fillRect(0,h/2-36,w,72);g.setColor(Color.WHITE);g.drawString("将本次拍摄的所有格式移到回收站？ Enter 确认，Esc 取消",w/2-220,h/2+6);}
        if(typing()){g.setColor(Color.BLACK);g.fillRect(0,h/2-44,w,88);g.setColor(Color.WHITE);g.drawString("拍摄备注   /   Enter 保存   Esc 取消",30,h/2-12);g.drawString(draft+"_",30,h/2+19);}
    }
}
