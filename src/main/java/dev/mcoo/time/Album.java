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
    boolean processingRoll(){return choice!=null && saving;}
    private int index,ev,kelvin,zoom=1;
    private volatile int asShot=5600;
    private double panX,panY;
    private boolean dragging;
    private MediaTrash undo;
    private void center(){panX=panY=0;dragging=false;}
    void release(){dragging=false;}
    void drag(double dx,double dy,int w,int h){
        if(dragging && zoom>1 && !grid && !share.confirming && !confirm){panX+=dx*w;panY+=dy*h;}
    }
    private void undoDelete(){
        if(undo==null || saving)return;
        try{undo.restore();undo=null;show(root,custom,body);share.message("已恢复上次删除的照片");}
        catch(IOException e){share.message("无法恢复，请检查原位置是否已有同名文件");}
    }
    boolean open;
    private boolean develop;
    private Path root;
    private Library library;
    private List<Path> all=List.of();
    private final CameraKit kit;
    Album(CameraKit kit){this.kit=kit;}
    private CameraKit.Body body;
    private List<Path> legacy=List.of();
    private Set<Path> raws=Set.of();
    private int category;
    private boolean compact,loading;
    private int columns(){return compact?5:3;}
    private int rows(){return compact?4:3;}
    private int pageSize(){return rows()*columns();}
    private MountEditor mount;
    private void closeMount(){if(mount!=null)mount.close();mount=null;}
    private static boolean canMount(){return GalleryClient.hanging() || GalleryClient.printing();}
    void policyChanged(){
        if(share.printing && !GalleryClient.printing())share.reset();
        if(!canMount())closeMount();
    }
    private boolean digital(){return body==CameraKit.Body.DIGITAL || body==CameraKit.Body.ACTION;}
    private static final Color GOLD=new Color(MediaTheme.ACCENT),PANEL=new Color(MediaTheme.PANEL),FAINT=new Color(MediaTheme.MUTED);
    private List<Path> rolls=List.of();
    private int roll=-1;
    private boolean filmOnly;
    private FilmProcess choice;
    private List<FilmProcess> options=List.of();
    private final FilmDesk desk=new FilmDesk();
    private boolean shelf,strip,positive;
    private java.awt.Color support=java.awt.Color.BLACK;
    private BufferedImage[] stripCells;
    private int loadedRoll=-1;
    private volatile int stripTicket;
    boolean animating(){return open && strip && desk.animating();}
    private boolean grid,favorites,confirm;
    private final SharedAlbum shared=new SharedAlbum();
    private final AlbumShare share=new AlbumShare();
    private String draft;
    boolean signing(){return mount!=null && mount.typing();}
    boolean typing(){return draft!=null || signing();}
    void pasteSignature(String text){if(signing())mount.type(text);}
    void type(int codepoint){
        if(signing())mount.type(Character.toString(codepoint));
        else if(draft!=null && !Character.isISOControl(codepoint) && draft.codePointCount(0,draft.length())<36)draft+=Character.toString(codepoint);
    }
    private volatile BufferedImage[] cells;
    Object state() {
        if(shared.active)return shared.state();
        var current=page;
        if(share.printing && current!=null)share.prepareMap(current.image,reader);
        if(mount!=null && !share.printing)return mount.state();
        return share.state(current);
    }
    void close() {labQueue.clear();choice=null;shared.close();share.reset();closeMount();open=strip=shelf=false;revision++;stripTicket++;page=null;photos=all=legacy=List.of();cells=stripCells=null;library=null;}
    private Recipe custom;
    private int style;
    private Recipe recipe(){return style==Recipe.PRESETS.length?custom:Recipe.PRESETS[style];}
    void show(Path folder,Recipe current,CameraKit.Body camera) {
        labQueue.clear();stripTicket++;shared.close();share.reset();photos=all=legacy=List.of();cells=null;raws=Set.of();
        choice=null;body=camera;category=0;closeMount();loading=true;filmOnly=camera==CameraKit.Body.FILM;roll=-1;rolls=List.of();
        compact=kit.ui.flag("compact");
        shelf=filmOnly;strip=positive=false;loadedRoll=-1;stripCells=null;
        custom=current;
        root=folder;open=true;index=0;reset();
        grid=!filmOnly;favorites=confirm=false;
        var catalog=new Library(folder);library=catalog;
        int ticket=++revision;
        page=new Page(null,"","正在读取照片…");
        reader.execute(()->{
            try {
                var index=AlbumIndex.scan(folder,camera,catalog,()->ticket!=revision);
                if(index==null)return;
                net.minecraft.client.Minecraft.getInstance().execute(()->{
                    if(ticket!=revision)return;
                    loading=false;all=index.shots();legacy=index.legacy();raws=index.raws();rolls=index.rolls();
                    if(filmOnly){roll=rolls.isEmpty()?-1:0;page=new Page(null,"","");return;}
                    filter();
                });
            } catch(Exception e) {net.minecraft.client.Minecraft.getInstance().execute(()->{if(ticket==revision){loading=false;page=new Page(null,"","无法打开相册");}});}
        });
    }
    private void reset() {ev=style=kelvin=0;asShot=5600;zoom=1;center();develop=false;draft=null;}
    boolean showingShared(){return open && shared.active;}
    void sharedChanged(){if(showingShared())shared.changed();}
    void openShared(){if(open && choice==null && !saving){release();shared.open();}}
    void sharedDownloaded(Path path){if(showingShared())shared.downloaded(path,reader);}
    static Path find(Path base,String... extensions) {
        for(String ext:extensions) {
            Path p=Path.of(base+"."+ext);
            if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))return p;
        }
        return null;
    }
    private void load() {
        share.reset();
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
                Path print=find(base,"png","jpg","tif");
                if(!raw && print!=null) next=new Page(ImageIO.read(print.toFile()),FilmRoll.blank(base)?"未曝光":Negative.caption(print),"");
                else {
                    Path file=find(base,"exr","dng");
                    var negative=Negative.read(file,stops,temp,1280,grade);
                    if(ticket==revision)asShot=negative.asShot();
                    next=new Page(negative.image(),negative.caption(),"");
                }
            } catch(Exception e) {next=new Page(null,"","照片读取失败");}
            if(ticket==revision)page=next;
        });
    }
    private record LabJob(FilmProcess process,int temperature){}
    private final Map<Path,LabJob> labQueue=new LinkedHashMap<>();
    private boolean bathLocked;
    private volatile boolean pauseLab;
    private void selectBath(){
        Path folder=rolls.get(roll);
        var saved=FilmRoll.Bath.saved(folder);
        bathLocked=saved!=null;
        var queued=labQueue.get(folder);
        choice=bathLocked?saved.process():queued==null?FilmProcess.NORMAL:queued.process();
        options=bathLocked?List.of(choice):FilmRoll.choices(folder);
        FilmChemistry.temperature=bathLocked?saved.temperature():queued==null?0:queued.temperature();
    }
    private void enqueueRoll(){
        labQueue.put(rolls.get(roll),new LabJob(choice,FilmChemistry.temperature));
        choice=null;
        page=new Page(null,"","已排队 "+labQueue.size()+" 卷 · 选卷后 Enter 确认整批");
    }
    private FilmLab.Scan scan=FilmLab.Scan.STANDARD;
    private void commitRoll(){
        labQueue.put(rolls.get(roll),new LabJob(choice,FilmChemistry.temperature));
        runNextRoll();
    }
    private void runNextRoll(){
        Path pending=labQueue.keySet().iterator().next();
        roll=rolls.indexOf(pending);
        selectBath();
        FilmProcess selected=choice;
        int temp=FilmChemistry.temperature;pauseLab=false;
        saving=true;
        page=new Page(null,"","正在冲洗整卷…");
        int ticket=++revision;
        reader.execute(()->{
            try{
                Path result=FilmRoll.develop(pending,selected,temp,(n,total)->{
                    if(pauseLab)throw new java.util.concurrent.CancellationException();
                    if(ticket==revision)page=new Page(null,"",selected.label+"    "+n+" / "+total);
                });
                var frames=new ArrayList<Path>();
                try(var paths=Files.list(result)){
                    paths.filter(p->p.toString().endsWith(".png")).forEach(p->{
                        String name=p.getFileName().toString();
                        frames.add(result.resolve(name.substring(0,name.length()-4)));
                    });
                }
                net.minecraft.client.Minecraft.getInstance().execute(()->{
                    saving=false;
                    if(ticket!=revision)return;
                    var updated=new ArrayList<>(rolls);updated.set(roll,result);rolls=List.copyOf(updated);
                    var shots=new ArrayList<>(all);shots.addAll(frames);all=List.copyOf(shots);
                    labQueue.remove(pending);
                    if(!labQueue.isEmpty() && !pauseLab){runNextRoll();return;}
                    choice=null;openStrip(true);
                });
            }catch(Exception e){
                if(!(e instanceof java.util.concurrent.CancellationException))
                    org.slf4j.LoggerFactory.getLogger("OneMcooInTime").error("Film development failed",e);
                net.minecraft.client.Minecraft.getInstance().execute(()->{
                    saving=false;
                    if(ticket==revision)selectBath();
                    if(ticket==revision)page=new Page(null,"",pauseLab?"已暂停 · 同参数确认续冲":"冲洗失败，请检查存储空间或重新打开暗盒");
                });
            }
        });
    }
    private void openStrip(boolean first){
        if(FilmRoll.waiting(rolls.get(roll))){
            revision++;stripTicket++;strip=false;shelf=true;selectBath();
            photos=List.of();stripCells=null;loadedRoll=-1;page=new Page(null,"","");
            return;
        }
        shelf=grid=favorites=false;strip=true;
        var folder=rolls.get(roll);
        support=FilmBase.read(folder,FilmRoll.stock(folder)).color();
        if(first){scan=FilmLab.Scan.STANDARD;index=0;positive=false;loadedRoll=-1;}
        filter();desk.move(index,first);
    }
    private void loadStrip(){
        var frames=photos;var folder=rolls.get(roll);var stock=FilmRoll.stock(folder);
        var settings=scan;var backing=support;
        var catalog=library;boolean invert=!positive && FilmDesk.negative(folder);
        int ticket=++revision,selected=index;var base=frames.get(selected);
        page=new Page(null,"","读取中…");
        if(loadedRoll!=roll || stripCells==null || stripCells.length!=frames.size()){
            loadedRoll=roll;stripCells=new BufferedImage[frames.size()];int generation=++stripTicket;
            var images=stripCells;
            reader.execute(()->{
                for(int i=0;i<frames.size() && generation==stripTicket;i++){
                    int at=(selected+i)%frames.size();var path=frames.get(at);
                    try{
                        if(FilmRoll.blank(path))continue;
                        var thumb=catalog.thumbnail(path);
                        var result=invert?FilmDesk.emulsion(thumb,stock,false,backing):thumb;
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
                boolean master=FilmLab.exists(base);
                var preview=master?FilmLab.read(base,settings,invert,false):ImageIO.read(find(base,"png").toFile());
                if(invert && !master)preview=FilmDesk.emulsion(preview,stock,FilmRoll.blank(base),backing);
                if(ticket==revision)page=new Page(preview,"",master?settings.label()+"    ↑↓ EV   [ ] 暖   , . 色调   D 密度   R 复位   P 16位":"");
            }catch(Exception e){if(ticket==revision)page=new Page(null,"","此格无法读取");}
        });
    }
    private void exportFilm(boolean cut){
        if(saving || photos.isEmpty())return;
        int ticket=revision;var base=photos.get(index);var before=page;saving=true;
        reader.execute(()->{
            String result;
            try{var path=FilmDesk.export(base,cut,scan);result=(cut?"已裁片 · film-cuts/":"已扫描 · scans/")+path.getFileName();}
            catch(Exception error){result="导出失败，请检查磁盘和原片";}
            if(ticket==revision)page=new Page(before.image,before.caption,result);
            saving=false;
        });
    }
    private void loadGrid() {
        int ticket=++revision,size=pageSize(),first=index/size*size;
        var batch=photos.subList(first,Math.min(photos.size(),first+size));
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
        var stream=(category==4?legacy:all).stream();
        if(roll>=0)stream=stream.filter(p->p.getParent().equals(rolls.get(roll))).sorted();
        else if(filmOnly)stream=java.util.stream.Stream.empty();
        else if(category==1)stream=stream.filter(raws::contains);
        else if(category==2)stream=stream.filter(library::sequence);
        else if(category==3)stream=stream.filter(AlbumIndex::edited);
        photos=(favorites?stream.filter(library::favorite):stream).toList();
        index=Math.clamp(index,0,Math.max(0,photos.size()-1));reset();load();
    }
    private void select(int next){
        if(strip){index=Math.clamp(next,0,photos.size()-1);desk.move(index,false);load();return;}
        int old=index;index=Math.floorMod(next,photos.size());reset();confirm=false;
        if(!grid || old/pageSize()!=index/pageSize())load();
    }
    private void manage(int key){
        Path base=photos.get(index);
        try {
            if(key==GLFW_KEY_DELETE){confirm=true;return;}
            if(confirm && key==GLFW_KEY_ENTER){
                confirm=false;saving=true;int ticket=++revision;var catalog=library;
                reader.execute(()->{
                    MediaTrash moved;
                    try {moved=catalog.archive(base);}catch(java.io.IOException error){moved=null;}
                    var result=moved;
                    net.minecraft.client.Minecraft.getInstance().execute(()->{
                        saving=false;if(ticket!=revision)return;
                        if(result!=null){undo=result;all=all.stream().filter(p->!p.equals(base)).toList();legacy=legacy.stream().filter(p->!p.equals(base)).toList();filter();share.message("已移到回收站 · 按 Y 撤销");}
                        else page=new Page(page.image,page.caption,"无法移动文件，请关闭占用原片的程序");
                    });
                });return;
            }
            boolean fav=library.favorite(base);
            library.mark(base,key==GLFW_KEY_S?library.rating(base):key-GLFW_KEY_0,key==GLFW_KEY_S?!fav:fav);
            if(favorites && key==GLFW_KEY_S)filter();
        }catch(java.io.IOException error){confirm=false;page=new Page(page.image,page.caption,"无法保存相册变更");}
    }
    void click(double x,double y,int w,int h,boolean back){click(x,y,w,h,back,false);}
    AlbumTabs section(){
        if(shared.active)return AlbumTabs.SHARED;
        if(filmOnly)return AlbumTabs.FILM;
        return body==CameraKit.Body.INSTANT?AlbumTabs.INSTANT:AlbumTabs.LOCAL;
    }
    private void switchSection(AlbumTabs tab){
        if(tab==section())return;
        if(tab==AlbumTabs.SHARED){openShared();return;}
        var target=switch(tab){
            case FILM -> CameraKit.Body.FILM;
            case INSTANT -> CameraKit.Body.INSTANT;
            default -> kit.action()?CameraKit.Body.ACTION:CameraKit.Body.DIGITAL;
        };
        if(target==body){shared.close();return;}
        show(MediaFolders.media(target),custom,target);
    }
    void click(double x,double y,int w,int h,boolean back,boolean twice){
        release();
        if(back){key(GLFW_KEY_ESCAPE);return;}
        if(draft!=null){key(GLFW_KEY_ENTER);return;}
        int px=(int)(x*w),py=(int)(y*h);
        if(choice!=null){
            if(!saving)for(int i=0;i<options.size();i++)if(FilmDesk.option(i,w,h).contains(px,py)){
                choice=options.get(i);
                commitRoll();return;
            }
            return;
        }
        if(py<54 && !saving && (shared.active || (!strip && mount==null && !share.confirming && !share.printing && !confirm))){
            var selected=AlbumTabs.hit(px,py,w);
            if(selected!=null){switchSection(selected);return;}
        }
        if(shared.active){shared.click(px,py,w,h,twice);return;}
        if(loading || saving)return;
        if(share.confirming){
            if(AlbumShare.button(w,h,false).contains(px,py))key(GLFW_KEY_ESCAPE);
            if(AlbumShare.button(w,h,true).contains(px,py))key(GLFW_KEY_ENTER);
            return;
        }
        if(confirm){if(py>=h/2 && py<h/2+45 && Math.abs(px-w/2)<160)key(px<w/2?GLFW_KEY_ESCAPE:GLFW_KEY_ENTER);return;}
        if(mount!=null){
            int code=mount.click(px,py,w,h);if(code!=0)key(code);
            return;
        }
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
        if(py<54){
            if(px>w-98){key(GLFW_KEY_ESCAPE);return;}
            if(videoButton(w).contains(px,py)){key(GLFW_KEY_V);return;}
            if(grid)for(int i:categories())if(tab(i,w).contains(px,py)){chooseCategory(i);return;}
            return;
        }
        var actions=actions();
        for(int i=0;i<actions.size();i++)if(button(i,actions.size(),w,h).contains(px,py)){key(actions.get(i).key);return;}
        if(py>=h-98 || photos.isEmpty())return;
        if(!grid){if(zoom>1)dragging=true;else key(x<.5?GLFW_KEY_LEFT:GLFW_KEY_RIGHT);return;}
        int row=(py-54)/((h-152)/rows()),col=px/(w/columns());
        int next=index/pageSize()*pageSize()+row*columns()+col;
        if(row>=0 && row<rows() && col>=0 && col<columns() && next<photos.size()){index=next;grid=false;load();}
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
                Path dest=root.resolve(base.getFileName()+"_EDIT_"+System.currentTimeMillis()+"_"+body.name()+".png");
                try(var out=Files.newOutputStream(dest,StandardOpenOption.CREATE_NEW)) {ImageIO.write(image,"png",out);}
                status="已另存  "+dest.getFileName();
            } catch(Exception e) {status="显影失败";}
            if(ticket==revision)page=new Page(before.image,before.caption,status);
            saving=false;
        });
    }
    void key(int k) {
        if(k==GLFW_KEY_SPACE && !typing())k=GLFW_KEY_ENTER;
        if(choice!=null){
            if(saving){if(k==GLFW_KEY_P)pauseLab=true;return;}
            switch(k){
                case GLFW_KEY_ESCAPE,GLFW_KEY_BACKSPACE -> {labQueue.remove(rolls.get(roll));choice=null;}
                case GLFW_KEY_Q -> {enqueueRoll();return;}
                case GLFW_KEY_LEFT_BRACKET,GLFW_KEY_RIGHT_BRACKET -> {
                    if(!bathLocked)FilmChemistry.temperature=Math.clamp(FilmChemistry.temperature+(k==GLFW_KEY_LEFT_BRACKET?-1:1),-5,5);
                }
                case GLFW_KEY_LEFT,GLFW_KEY_RIGHT,GLFW_KEY_UP,GLFW_KEY_DOWN ->
                    choice=options.get(Math.floorMod(options.indexOf(choice)+(k==GLFW_KEY_LEFT || k==GLFW_KEY_UP?-1:1),options.size()));
                case GLFW_KEY_ENTER -> {commitRoll();return;}
            }
            page=new Page(null,"","");
            return;
        }
        if(shared.active){shared.key(k);return;}
        if(loading){if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE)close();return;}
        if(share.confirming){
            if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE)share.reset();
            else if(k==GLFW_KEY_ENTER || k==(share.printing?GLFW_KEY_M:GLFW_KEY_U)){
                if(share.printing){
                    if(!GalleryClient.printing()){policyChanged();return;}
                    if(!share.ready())return;
                    if(mount!=null){mount.selected().save();closeMount();}
                }
                share.publish(page.image,reader);
            }
            return;
        }
        if(mount!=null){
            if(mount.typing()){mount.edit(k);return;}
            switch(k){
                case GLFW_KEY_ESCAPE,GLFW_KEY_BACKSPACE -> closeMount();
                case GLFW_KEY_M -> {if(GalleryClient.printing())share.ask(mount.selected());}
                case GLFW_KEY_ENTER,GLFW_KEY_F9 -> {
                    if(k==GLFW_KEY_F9 && !GalleryClient.hanging())return;
                    mount.selected().save();closeMount();
                    if(k==GLFW_KEY_F9)key(k);else share.message("已保存装裱样式");
                }
                default -> mount.edit(k);
            }
            return;
        }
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
        if(k==GLFW_KEY_TAB && !saving && !strip){openShared();return;}
        if(k==GLFW_KEY_F7 && !saving && !strip && !shelf && !develop){
            var finder=Viewfinder.active();
            Path print=photos.isEmpty()?null:find(photos.get(index),"png","jpg","tif");
            if(print==null){share.message("请先选择直出照片，RAW 请先显影另存");return;}
            if(finder!=null)net.minecraft.client.Minecraft.getInstance().setScreenAndShow(new MediaConsole(finder,print,false));
            return;
        }
        if(k==GLFW_KEY_V && !saving){
            var finder=Viewfinder.active();
            if(finder!=null)net.minecraft.client.Minecraft.getInstance().setScreenAndShow(new MediaConsole(finder,true));
            return;
        }
        if(k==GLFW_KEY_Y && !saving && !filmOnly){undoDelete();return;}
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
                case GLFW_KEY_D,GLFW_KEY_UP,GLFW_KEY_DOWN,GLFW_KEY_LEFT_BRACKET,GLFW_KEY_RIGHT_BRACKET,GLFW_KEY_COMMA,GLFW_KEY_PERIOD,GLFW_KEY_R -> {
                    if(!FilmLab.exists(photos.get(index)))return;
                    scan=k==GLFW_KEY_D?scan.nextLimit():k==GLFW_KEY_R?FilmLab.Scan.STANDARD:new FilmLab.Scan(
                        Math.clamp(scan.thirds()+(k==GLFW_KEY_UP?1:k==GLFW_KEY_DOWN?-1:0),-12,12),
                        Math.clamp(scan.warmth()+(k==GLFW_KEY_RIGHT_BRACKET?1:k==GLFW_KEY_LEFT_BRACKET?-1:0),-20,20),
                        Math.clamp(scan.tint()+(k==GLFW_KEY_PERIOD?1:k==GLFW_KEY_COMMA?-1:0),-20,20),scan.dmax());
                    if(!positive){positive=true;loadedRoll=-1;}
                    load();
                }
                case GLFW_KEY_N -> {if(FilmDesk.negative(rolls.get(roll))){positive=!positive;loadedRoll=-1;load();}}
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
            else if(develop){reset();load();}
            else if(!filmOnly && !grid){grid=true;reset();load();}else close();return;
        }
        if((k==GLFW_KEY_PAGE_DOWN || k==GLFW_KEY_PAGE_UP) && !saving && !rolls.isEmpty()) {
            int d=k==GLFW_KEY_PAGE_DOWN?1:-1;
            roll=filmOnly?Math.floorMod(roll+d,rolls.size()):Math.floorMod(roll+1+d,rolls.size()+1)-1;
            if(roll>=0)openStrip(true);else{grid=true;index=0;favorites=false;filter();}return;
        }
        if(grid && !saving){
            if(k==GLFW_KEY_Z){compact=!compact;kit.ui.put("compact",compact);load();return;}
            if(k==GLFW_KEY_C){var choices=categories();chooseCategory(choices[(Arrays.binarySearch(choices,category)+1)%choices.length]);return;}
            if(!photos.isEmpty() && (k==GLFW_KEY_PAGE_UP || k==GLFW_KEY_PAGE_DOWN)){
                select(Math.clamp(index+(k==GLFW_KEY_PAGE_UP?-pageSize():pageSize()),0,photos.size()-1));return;
            }
        }
        if(k==GLFW_KEY_F && !develop && !saving && !filmOnly){favorites=!favorites;index=0;filter();return;}
        if(photos.isEmpty() || saving)return;
        if(k==GLFW_KEY_X || k==GLFW_KEY_Z && !grid){
            if(grid){grid=false;reset();load();}
            zoom=zoom==4?1:zoom*2;center();return;
        }
        if(!grid && zoom>1){
            switch(k){
                case GLFW_KEY_HOME -> {center();return;}
                case GLFW_KEY_LEFT -> {panX+=64;return;}
                case GLFW_KEY_RIGHT -> {panX-=64;return;}
                case GLFW_KEY_UP -> {panY+=64;return;}
                case GLFW_KEY_DOWN -> {panY-=64;return;}
            }
        }
        if(k==GLFW_KEY_U || k==GLFW_KEY_M){
            boolean map=k==GLFW_KEY_M;
            if(map?!GalleryClient.printing():!GalleryClient.sharing()){share.message("本服未启用该功能 · /omt 查看");return;}
            if(grid){grid=false;reset();load();}
            share.ask(map?PrintMount.current():null);return;
        }
        if(k==GLFW_KEY_P && !grid && !develop && !filmOnly && page.image!=null){
            net.minecraft.client.Minecraft.getInstance().setScreenAndShow(new DirectSendScreen(Viewfinder.active(),page.image));return;
        }
        if(k==GLFW_KEY_B && !grid && !develop && page.image!=null){
            if(!canMount()){share.message("本服未启用挂画或印图 · /omt status");return;}
            mount=new MountEditor(page.image,reader);return;
        }
        if(!grid && !develop && FilmRoll.published(photos.get(index).getParent())){
            if(k==GLFW_KEY_P || k==GLFW_KEY_C){exportFilm(k==GLFW_KEY_C);return;}
            if(k==GLFW_KEY_G || k==GLFW_KEY_N){
                var base=photos.get(index);roll=rolls.indexOf(base.getParent());
                if(roll>=0){index=(int)all.stream().filter(p->p.getParent().equals(base.getParent()) && p.compareTo(base)<0).count();positive=false;loadedRoll=-1;openStrip(false);}return;
            }
        }
        if(k==GLFW_KEY_F9 && !grid && !develop && page.image!=null){
            share.feedback(WallPrint.toggle(page.image));return;
        }
        if(k==GLFW_KEY_E && roll>=0 && !develop && (!grid || cells!=null)){contactSheet();return;}
        if(k==GLFW_KEY_F4 && !grid && !develop){draft=library.note(photos.get(index));return;}
        if(!develop && (k==GLFW_KEY_S || k==GLFW_KEY_DELETE && !filmOnly || k>=GLFW_KEY_0 && k<=GLFW_KEY_5)){manage(k);return;}
        if(!develop && (k==GLFW_KEY_G || grid && k==GLFW_KEY_ENTER)){grid=!grid;reset();load();return;}
        if(grid){
            switch(k){case GLFW_KEY_UP->select(index-columns());case GLFW_KEY_DOWN->select(index+columns());case GLFW_KEY_LEFT->select(index-1);case GLFW_KEY_RIGHT->select(index+1);}
            return;
        }
        switch(k) {
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> select(index+(k==GLFW_KEY_LEFT?-1:1));
            case GLFW_KEY_C -> {if(develop){style=(style+1)%(Recipe.PRESETS.length+1);load();}}
            case GLFW_KEY_D -> {
                if(!digital())return;
                if(find(photos.get(index),"dng","exr")==null) {page=new Page(page.image,page.caption,"这张照片没有 RAW");return;}
                develop=!develop;load();
            }
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> {if(develop){ev=Math.clamp(ev+(k==GLFW_KEY_UP?1:-1),-12,12);load();}}
            case GLFW_KEY_LEFT_BRACKET,GLFW_KEY_RIGHT_BRACKET -> {if(develop){kelvin=Math.clamp((kelvin==0?asShot:kelvin)+(k==GLFW_KEY_RIGHT_BRACKET?200:-200),2000,12000);load();}}
            case GLFW_KEY_ENTER -> {if(develop && page.image!=null)export();}
        }
    }
    private int[] categories(){return body==CameraKit.Body.DIGITAL?new int[]{0,1,2,3,4}:digital()?new int[]{0,1,2,3}:new int[]{0};}
    private static Rectangle tab(int id,int w){
        int start=AlbumTabs.end(w),step=Math.min(70,(w-start-248)/5);
        return new Rectangle(start+id*step,10,step-3,34);
    }
    private static Rectangle videoButton(int w){return new Rectangle(w-248,10,82,34);}
    private void chooseCategory(int i){category=i;index=0;favorites=false;filter();}
    private record Action(String name,int key){}
    private List<Action> actions(){
        var items=new ArrayList<Action>();
        if(develop){
            items.add(new Action("C 配方",GLFW_KEY_C));items.add(new Action("空格 / Enter 另存",GLFW_KEY_ENTER));items.add(new Action("Esc 返回",GLFW_KEY_ESCAPE));
        }else if(grid){
            items.add(new Action(compact?"Z  大图 9":"Z  小图 20",GLFW_KEY_Z));
            items.add(new Action("‹ 上一页",GLFW_KEY_PAGE_UP));items.add(new Action("下一页 ›",GLFW_KEY_PAGE_DOWN));
            items.add(new Action(favorites?"F 全部":"F 只看收藏",GLFW_KEY_F));
            items.add(new Action("S 收藏",GLFW_KEY_S));items.add(new Action("Enter 查看",GLFW_KEY_ENTER));
        }else{
            items.add(new Action(filmOnly?"G 胶片条":"G 索引",GLFW_KEY_G));items.add(new Action("X 放大",GLFW_KEY_X));
            if(filmOnly){items.add(new Action("P 扫描",GLFW_KEY_P));items.add(new Action("C 裁片",GLFW_KEY_C));}
            else if(!photos.isEmpty() && raws.contains(photos.get(index)))items.add(new Action("D 显影",GLFW_KEY_D));
            if(canMount())items.add(new Action("B 装裱",GLFW_KEY_B));
            if(GalleryClient.hanging())items.add(new Action("F9 挂画",GLFW_KEY_F9));
            items.add(new Action(!photos.isEmpty() && library.favorite(photos.get(index))?"S 取消收藏":"S 收藏",GLFW_KEY_S));
             if(!filmOnly)items.add(new Action("Del 删除",GLFW_KEY_DELETE));
             if(!filmOnly && GalleryClient.direct())items.add(new Action("P 私人发送",GLFW_KEY_P));
        }
        if(!develop && !photos.isEmpty())items.add(new Action("F7 编辑",GLFW_KEY_F7));
        if(grid && !photos.isEmpty() && !filmOnly)items.add(new Action("Del 删除",GLFW_KEY_DELETE));
        if(!photos.isEmpty() && GalleryClient.printing())items.add(new Action("M 印图",GLFW_KEY_M));
         if(!photos.isEmpty() && GalleryClient.sharing())items.add(new Action("U 分享",GLFW_KEY_U));
        if(!filmOnly && undo!=null)items.add(new Action("Y 撤销",GLFW_KEY_Y));
        return items;
    }
    private static Rectangle button(int i,int count,int w,int h){int step=Math.min(123,(w-24)/count);return new Rectangle((w-step*count)/2+i*step,h-49,step-5,36);}
    static void chip(Graphics2D g,Rectangle r,String text,boolean active){
        g.setColor(active?GOLD:PANEL);g.fillRoundRect(r.x,r.y,r.width,r.height,9,9);
        g.setColor(active?Color.BLACK:Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,14));
        int length=g.getFontMetrics().stringWidth(text);
        if(length>r.width-8)g.setFont(g.getFont().deriveFont(14f*(r.width-8)/length));
        g.drawString(text,r.x+(r.width-g.getFontMetrics().stringWidth(text))/2,r.y+r.height/2+5);
    }
    void paint(Graphics2D g,int w,int h) {
        Page p=page;var list=photos;
        g.setColor(new Color(MediaTheme.BACKGROUND));g.fillRect(0,0,w,h);
        if(shared.active){shared.paint(g,w,h);return;}
        if(p==null)return;
        if(share.printing){share.paintMap(g,w,h,mount!=null,p.image==null?p.status:"");return;}
        if(mount!=null){mount.paint(g,w,h);return;}
        if(shelf){
            FilmDesk.shelf(g,rolls,roll,w,h);AlbumTabs.paint(g,w,section());
            if(choice!=null)FilmDesk.chooser(g,FilmRoll.stock(rolls.get(roll)),options,choice,p.status,w,h,labQueue.size(),bathLocked);
            else if(!labQueue.isEmpty())FilmDesk.queue(g,w,h,labQueue.size());
            return;
        }
        if(strip && !list.isEmpty()){desk.paint(g,w,h,list,stripCells,p.image,positive,support,saving?"正在导出…":p.status);return;}
        if(grid && cells!=null) {
            var batch=cells;int cw=w/columns(),ch=(h-152)/rows();
            for(int i=0;i<batch.length;i++) {
                int x=i%columns()*cw,y=54+i/columns()*ch;
                boolean active=i==index%pageSize();g.setColor(PANEL);g.fillRoundRect(x+4,y+3,cw-8,ch-6,10,10);
                if(active){g.setColor(GOLD);g.setStroke(new BasicStroke(2));g.drawRoundRect(x+4,y+3,cw-8,ch-6,10,10);}
                int at=index/pageSize()*pageSize()+i;var file=list.get(at);
                g.setColor(active?GOLD:FAINT);g.setFont(new Font("SansSerif",Font.BOLD,13));
                String number=String.format(Locale.ROOT,"%03d",at+1);
                String stamp=file.getFileName().toString();
                if(cw>295 && stamp.matches("[0-9]{8}_[0-9]{6}_.*"))number+="   "+stamp.substring(4,6)+"/"+stamp.substring(6,8)+"  "+stamp.substring(9,11)+":"+stamp.substring(11,13);
                g.drawString(number+"   "+(AlbumIndex.edited(file)?"EDIT":raws.contains(file)?"RAW":body==CameraKit.Body.INSTANT?"PRINT":"IMG")+"  "+library.badge(file),x+13,y+ch-11);
                var im=batch[i];if(im==null)continue;
                double s=Math.min((cw-20.)/im.getWidth(),(ch-34.)/im.getHeight());
                int iw=(int)(s*im.getWidth()),ih=(int)(s*im.getHeight());
                g.drawImage(im,x+(cw-iw)/2,y+(ch-ih-17)/2,iw,ih,null);
            }
        } else if(p.image!=null) {
            double scale=zoom*Math.min((w-24.)/p.image.getWidth(),(h-152.)/p.image.getHeight());
            int iw=(int)(p.image.getWidth()*scale),ih=(int)(p.image.getHeight()*scale);
            double limitX=Math.max(0,(iw-w)/2.),limitY=Math.max(0,(ih-h+152)/2.);
            panX=Math.clamp(panX,-limitX,limitX);panY=Math.clamp(panY,-limitY,limitY);
            g.setClip(0,54,w,h-152);g.drawImage(p.image,(w-iw)/2+(int)panX,54+(h-152-ih)/2+(int)panY,iw,ih,null);g.setClip(null);
        }
        g.setFont(new Font("SansSerif",Font.BOLD,16));g.setColor(Color.WHITE);
        AlbumTabs.paint(g,w,section());
        if(grid){
            String[] labels={"全部","RAW","序列","编辑版","旧片"};
            for(int i:categories())chip(g,tab(i,w),labels[i],i==category);
        }else if(!list.isEmpty()){
            var clip=g.getClip();int start=AlbumTabs.end(w);g.clipRect(start,0,Math.max(0,w-start-256),54);g.setColor(FAINT);
            g.drawString("×"+zoom+"  "+list.get(index).getFileName()+"    "+library.badge(list.get(index)),start+2,33);g.setClip(clip);
        }
        chip(g,videoButton(w),"V 视频",false);
        g.setColor(FAINT);g.drawString((list.isEmpty()?0:index+1)+" / "+list.size(),w-160,32);
        chip(g,new Rectangle(w-98,10,85,34),"Esc 返回",false);
        var actions=actions();for(int i=0;i<actions.size();i++)chip(g,button(i,actions.size(),w,h),actions.get(i).name,actions.get(i).key==GLFW_KEY_U);
        g.setColor(FAINT);g.setFont(new Font("SansSerif",Font.PLAIN,14));
        g.drawString(grid?"方向键选片   ·   空格查看   ·   X 放大   ·   C 分类   ·   0–5 评级   ·   Tab 本服共享"+(GalleryClient.sharing()?"   ·   U 分享":""):p.caption,20,h-78);
        if(!grid && !list.isEmpty())g.drawString(zoom>1?"左键拖动 / 方向键平移    Home 居中    X / Z 缩放":develop?String.format(Locale.ROOT,"↑↓ 曝光 %+.1f EV    [ ] 白平衡 %d K    %s",ev/3.,kelvin==0?asShot:kelvin,recipe().name()):"← → 翻片    X / Z 放大    0–5 评级    F4 备注    "+library.note(list.get(index)),20,h-57);
        String message=saving?"正在处理…":share.status().isEmpty()?p.status:share.status();
        if(!message.isEmpty())chip(g,new Rectangle(w/2-260,h/2-20,520,40),message,true);
        if(confirm){g.setColor(new Color(MediaTheme.BACKGROUND));g.fillRoundRect(w/2-266,h/2-76,532,136,14,14);g.setColor(GOLD);g.drawString("将选中照片及同名原片移到回收站？",w/2-118,h/2-46);
            g.setColor(FAINT);g.drawString(list.get(index).getFileName().toString(),w/2-155,h/2-18);
            chip(g,new Rectangle(w/2-160,h/2+4,152,39),"Esc 取消",false);chip(g,new Rectangle(w/2+8,h/2+4,152,39),"空格 / Enter 删除",true);}
        if(typing()){g.setColor(Color.BLACK);g.fillRect(0,h/2-44,w,88);g.setColor(Color.WHITE);g.drawString("拍摄备注   /   左键或 Enter 保存   右键或 Esc 取消",30,h/2-12);g.drawString(draft+"_",30,h/2+19);}
        if(share.confirming && !share.printing){
            g.setColor(new Color(9,13,19,248));g.fillRoundRect(w/2-250,h-159,500,151,14,14);
            g.setColor(GOLD);g.setFont(new Font("SansSerif",Font.BOLD,18));
            g.drawString(develop?"分享当前显影效果？":"分享这张照片？",w/2-222,h-127);
            g.setColor(FAINT);g.setFont(new Font("SansSerif",Font.PLAIN,15));
            g.drawString("本服玩家均可下载 · 仅发送整张 JPEG，不含 RAW、备注和评分",w/2-222,h-98);
            chip(g,AlbumShare.button(w,h,false),"Esc   取消",false);
            chip(g,AlbumShare.button(w,h,true),p.image==null?"等待照片载入":"空格 / Enter 确认分享",p.image!=null);
        }
    }
}
