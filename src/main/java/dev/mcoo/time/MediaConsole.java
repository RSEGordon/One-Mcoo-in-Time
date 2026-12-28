package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import static dev.mcoo.time.share.MediaPacket.*;
import static org.lwjgl.glfw.GLFW.*;

/** Review and trim one recorded viewpoint at a time. Sources are never overwritten. */
final class MediaConsole extends Screen {
    private static final Identifier PREVIEW=Identifier.fromNamespaceAndPath("one_mcoo_in_time","monitor");
    private static final int GOLD=MediaTheme.ACCENT,WHITE=MediaTheme.TEXT,DIM=MediaTheme.MUTED;
    private static final String[] ROWS={"曝光 EV","对比度","饱和度","冷暖","裁切 C","载具机位","飞机机位"};
    private static final String[] TIPS={"每格 1/3 档 · 仅修改导出副本","向右增强明暗反差，向左减弱","向左降低饱和度，−10 为黑白","向左偏冷，向右偏暖","点击或按 C 开始裁切 · 拖动选框，空格确认","仅用于下次载具录像，P 可在录制时切换","垂尾向前看机身，机尾朝后看航迹"};
    private final int[] values=new int[4];
    private final CameraMemory rig=new CameraMemory(CameraKit.INSTANCE.memory,"ACTION.MOVIE");
    private final List<Path> files=new ArrayList<>();
    private final Path initial;
    private Viewfinder returnTo;
    private boolean videoList,videoOnly;
    private int videoIndex;
    private MediaEdit.Info info;
    private CropSelection.Box crop;
    private CropSelection draft;
    private long uploadUntil;
    private MediaTrash undo;
    private Path deleted;
    private final List<Path> videos=new ArrayList<>();
    private Path file;
    private int row,confirm;
    private final Set<Integer> heldKeys=new HashSet<>();
    private double start,end,time,duration;
    private boolean playing,busy,closed,loaded,help,fromShared;
    private volatile int revision;
    private volatile Process preview;
    private DynamicTexture texture;
    private String note="";
    private final Minecraft mc=Minecraft.getInstance();
    MediaConsole(Path initial){super(Component.literal("影像监控台"));this.initial=initial;}
    MediaConsole(Viewfinder previous,boolean showVideos){this((Path)null);returnTo=previous;videoList=videoOnly=showVideos;}
    MediaConsole(Viewfinder previous,Path media,boolean shared){this(media);returnTo=previous;fromShared=shared;}
    @Override public void onClose(){
        if(returnTo==null){super.onClose();return;}
        mc.setScreenAndShow(returnTo);if(fromShared)returnTo.sharedPlayback();else returnTo.playback();
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        if(loaded)return;loaded=true;
        var root=MediaFolders.root();note="扫描素材…";
        Thread.startVirtualThread(()->scan(root));
    }
    private void scan(Path root){
        var found=new LinkedHashSet<Path>();
        var times=new HashMap<Path,Long>();
        for(String dir:List.of("Videos","Photos","Action","Instant","Film","Edits","Inbox")){
            Path path=root.resolve(dir);if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))continue;
            try(var paths=Files.walk(path,3)){
                paths.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) && !p.toString().contains(".pending") && !p.toString().contains(".trash") && p.toString().matches("(?i).*\\.(mp4|mov|png|jpg|tif)$")).forEach(found::add);
            }catch(java.io.IOException ignored){}
        }
        for(var folder:MediaFolders.videoSources()){
            if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))continue;
            try(var paths=Files.list(folder)){
                paths.filter(f->Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS) && video(f)).forEach(found::add);
            }catch(java.io.IOException ignored){}
        }
        for(Path p:found)times.put(p,p.toFile().lastModified());
        var sorted=found.stream().sorted(Comparator.comparingLong((Path p)->times.get(p)).reversed()).toList();
        mc.execute(()->{
            if(closed)return;
            files.addAll(sorted);sorted.stream().filter(MediaConsole::video).forEach(videos::add);
            if(!videoList && file==null)select(initial!=null?initial:files.isEmpty()?null:files.getFirst());
            else note="";
        });
    }
    private static boolean video(Path p){return p.toString().matches("(?i).*\\.(mov|mp4)$");}
    private MediaEdit edit(){return new MediaEdit(file,start,end,values[0],values[1],values[2],values[3],draft==null?crop:null,info);}
    void select(Path next){
        cancel();file=next;videoList=false;confirm=0;time=start=end=duration=0;Arrays.fill(values,0);
        info=null;crop=null;draft=null;
        if(next!=null && !video(next))videoOnly=false;
        if(texture!=null){mc.getTextureManager().release(PREVIEW);texture=null;}
        if(next==null && !collection().isEmpty()){select(collection().getFirst());return;}
        if(next==null){note="暂无素材 · 可先设置机位，Esc 返回后上车录像";return;}
        if(!files.contains(next))files.addFirst(next);
        int ticket=revision;note="读取素材…";var item=edit();
        Thread.startVirtualThread(()->{
            try{var data=item.probe();mc.execute(()->{if(ticket==revision){info=data;duration=end=data.seconds();refresh(false);}});}
            catch(Exception ex){mc.execute(()->{if(ticket==revision)note="无法读取素材 · 检查 ffprobe 和文件";});}
        });
    }
    private void cancel(){revision++;playing=false;var p=preview;if(p!=null)p.destroyForcibly();}
    @Override public void removed(){closed=true;cancel();if(texture!=null)mc.getTextureManager().release(PREVIEW);}
    private void refresh(boolean play){
        if(file==null || info==null)return;
        cancel();confirm=0;
        playing=play && duration>0;if(playing && (time>=end || time<start))time=start;
        var item=edit();double pos=time;int ticket=revision;boolean loop=playing;
        note="";
        if(item.simpleStill() && item.crop()==null && Arrays.stream(values).allMatch(n->n==0)){previewStill(item.source(),ticket);return;}
        Thread.startVirtualThread(()->{
            Process proc=null;
            try{
                if(ticket!=revision)return;
                proc=item.preview(pos,loop);if(ticket!=revision)return;preview=proc;
                try(var in=proc.getInputStream()){
                    int frame=0;
                    while(ticket==revision){
                        byte[] pixels=in.readNBytes(MediaEdit.W*MediaEdit.H*4);
                        if(pixels.length!=MediaEdit.W*MediaEdit.H*4){if(frame==0)throw new java.io.IOException();break;}
                        double stamp=loop?item.info().previewTime(pos,frame):pos;
                        frame++;
                        var done=new CompletableFuture<Void>();
                        mc.execute(()->{
                            try{if(ticket!=revision)return;
                                if(texture==null){texture=new DynamicTexture("Media preview",MediaEdit.W,MediaEdit.H,true);mc.getTextureManager().register(PREVIEW,texture);}
                                texture.getPixels().getPixelBytes().duplicate().clear().put(pixels);texture.upload();time=stamp;
                            }finally{done.complete(null);}
                        });
                        done.get(5,TimeUnit.SECONDS);if(!loop)break;
                        Thread.sleep(83);
                    }
                }
            }catch(Exception ex){mc.execute(()->{if(ticket==revision)note="预览失败 · 检查 FFmpeg 或素材";});}
            finally{if(proc!=null)proc.destroyForcibly();mc.execute(()->{if(ticket==revision)playing=false;});}
        });
    }
    private void previewStill(Path source,int ticket){
        Thread.startVirtualThread(()->{
            try{
                var sourceImage=ImageIO.read(source.toFile());
                if(sourceImage==null)throw new java.io.IOException("无法读取图片");
                var rendered=new BufferedImage(MediaEdit.W,MediaEdit.H,BufferedImage.TYPE_INT_ARGB);
                var graphics=rendered.createGraphics();
                try{
                    graphics.setColor(java.awt.Color.BLACK);graphics.fillRect(0,0,MediaEdit.W,MediaEdit.H);
                    double scale=Math.min((double)MediaEdit.W/sourceImage.getWidth(),(double)MediaEdit.H/sourceImage.getHeight());
                    int w=Math.max(1,(int)Math.round(sourceImage.getWidth()*scale)),h=Math.max(1,(int)Math.round(sourceImage.getHeight()*scale));
                    graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    graphics.drawImage(sourceImage,(MediaEdit.W-w)/2,(MediaEdit.H-h)/2,w,h,null);
                }finally{graphics.dispose();}
                byte[] pixels=new byte[MediaEdit.W*MediaEdit.H*4];int at=0;
                for(int y=0;y<MediaEdit.H;y++)for(int x=0;x<MediaEdit.W;x++){
                    int argb=rendered.getRGB(x,y);pixels[at++]=(byte)(argb>>16);pixels[at++]=(byte)(argb>>8);pixels[at++]=(byte)argb;pixels[at++]=(byte)(argb>>24);
                }
                mc.execute(()->{
                    if(ticket!=revision)return;
                    if(texture==null){texture=new DynamicTexture("Media preview",MediaEdit.W,MediaEdit.H,true);mc.getTextureManager().register(PREVIEW,texture);}
                    texture.getPixels().getPixelBytes().duplicate().clear().put(pixels);texture.upload();
                });
            }catch(Exception ex){mc.execute(()->{if(ticket==revision)note="图片预览失败 · 检查文件";});}
        });
    }
    private void export(boolean publish){
        if(busy || file==null || info==null || edit().video() && end<=start)return;
        if(publish && !GalleryClient.sharing()){note="本服未启用共享 · /omt 查看";return;}
        if(publish && confirm!=1){confirm=1;note="再次按 S 确认：向本服所有玩家发布当前剪辑（含音轨）";return;}
        confirm=0;if(playing)cancel();busy=true;note=publish?"生成共享副本…":"导出中 · 原件保留";
        var item=edit();var root=MediaFolders.root();var connection=mc.getConnection();
        Thread.startVirtualThread(()->{
            try{
                var dest=item.export(root.resolve(publish?".proxy":"Edits"),publish);
                if(publish){
                    try{
                        if(Files.size(dest)>MAX)throw new java.io.IOException("超过 16 MiB，请缩短片段");
                        var data=Files.readAllBytes(dest);
                        mc.execute(()->{if(!closed && connection==mc.getConnection()){
                            note=GalleryClient.upload(item.video()?VIDEO:PHOTO,NONE,data);
                            uploadUntil=0;
                        }});
                    }finally{Files.deleteIfExists(dest);}
                }else mc.execute(()->{files.addFirst(dest);if(video(dest))videos.addFirst(dest);note="已另存 Edits / "+dest.getFileName();});
            }catch(Exception ex){mc.execute(()->note="导出失败 · "+(ex.getMessage()!=null && ex.getMessage().startsWith("超过")?ex.getMessage():"检查 FFmpeg 与磁盘"));}
            finally{mc.execute(()->busy=false);}
        });
    }
    private void next(int delta){
        confirm=0;
        if(videoList){if(!videos.isEmpty())videoIndex=Math.floorMod(videoIndex+delta,videos.size());}
        else if(!collection().isEmpty())select(collection().get(Math.floorMod(collection().indexOf(file)+delta,collection().size())));
    }
    private List<Path> collection(){return videoOnly?videos:files;}
    private Path selected(){return videoList?videos.isEmpty()?null:videos.get(videoIndex):file;}
    private void localDelete(){
        var target=selected();if(target==null || busy)return;
        if(!video(target) && !Set.of("Edits","Inbox").contains(target.getParent().getFileName().toString())){
            note="原始照片请从相机回放删除，保留胶卷完整性";return;
        }
        if(confirm!=3){if(playing)cancel();confirm=3;return;}
        confirm=0;
        try{
            undo=video(target)?MediaTrash.video(target):MediaTrash.move(target.getParent(),List.of(target));deleted=target;
            files.remove(target);videos.remove(target);videoIndex=Math.max(0,Math.min(videoIndex,videos.size()-1));
            if(!videoList)select(null);else if(target.equals(file))file=null;
            note="已移至回收站 · Y 撤销";
        }catch(java.io.IOException e){note="删除失败 · 请检查文件是否被占用";}
    }
    private void restore(){
        if(undo==null || busy)return;
        try{
            undo.restore();undo=null;files.addFirst(deleted);if(video(deleted))videos.addFirst(deleted);
            if(videoList){videoIndex=0;note="已恢复";}else select(deleted);
        }catch(java.io.IOException e){note="恢复失败 · 请检查是否已有同名文件";}
    }
    private void openCrop(){
        if(busy || file==null || info==null || texture==null)return;
        draft=new CropSelection(info.width(),info.height(),crop);
        if(crop!=null){mc.getTextureManager().release(PREVIEW);texture=null;refresh(false);}
        else if(playing)cancel();
        confirm=0;
    }
    private void finishCrop(boolean accept){
        if(accept)crop=draft.box();
        draft=null;refresh(false);
        note=accept?"已应用裁切 · C 继续调整，点击「另存」保存副本":"已取消本次裁切";
    }
    private void sharedPlayback(){
        if(busy)return;
        Viewfinder view=returnTo!=null?returnTo:new Viewfinder();
        mc.setScreenAndShow(view);view.sharedPlayback();
    }
    @Override public void tick(){
        long now=System.nanoTime();
        if(note.startsWith("正在上传") && !GalleryClient.status.startsWith("上传中") && !GalleryClient.status.startsWith("正在上传")){
            if(uploadUntil==0)uploadUntil=now+3_000_000_000L;
            if(now>=uploadUntil)note="";
        }
    }
    private String value(int i){return switch(i){
        case 0->String.format(Locale.ROOT,"%+.1f",values[0]/3.);
        case 4->crop==null?"打开选框":crop.width()+"×"+crop.height();
        case 5->ActionRig.MOUNTS[rig.get("mount",0,0,4)];
        case 6->ActionRig.AIR[rig.get("airMount",0,0,7)];
        default->Integer.toString(values[i]);
    };}
    private void change(int d){
        confirm=0;
        if(row>=5){
            String key=row==5?"mount":"airMount";int n=row==5?ActionRig.MOUNTS.length:ActionRig.AIR.length;
            rig.put(key,Math.floorMod(rig.get(key,0,0,n-1)+d,n));CameraKit.INSTANCE.save();
            note="下次录像："+value(row)+" · 录制中按 P 可切换";return;
        }
        if(row==4){openCrop();return;}
        values[row]=Math.clamp(values[row]+d,-10,10);refresh(false);note=TIPS[row];
    }
    private void seek(double pos){if(duration>0 && info!=null){time=info.position(pos);refresh(false);}}
    private void action(int key){
        if(draft!=null){
            switch(key){
                case GLFW_KEY_ESCAPE -> finishCrop(false);
                case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER,GLFW_KEY_SPACE -> finishCrop(true);
                case GLFW_KEY_R -> draft.reset();
                case GLFW_KEY_EQUAL,GLFW_KEY_KP_ADD -> draft.zoom(1);
                case GLFW_KEY_MINUS,GLFW_KEY_KP_SUBTRACT -> draft.zoom(-1);
                case GLFW_KEY_UP,GLFW_KEY_DOWN -> draft.preset(draft.box().preset()+(key==GLFW_KEY_UP?-1:1));
            }
            return;
        }
        if(help){help=false;return;}
        if(confirm==3){if(key==GLFW_KEY_ENTER || key==GLFW_KEY_SPACE)localDelete();else confirm=0;return;}
        if(key==GLFW_KEY_SPACE && file!=null && !video(file))key=GLFW_KEY_ENTER;
        if(key==GLFW_KEY_DELETE){localDelete();return;}
        if(key==GLFW_KEY_Y){restore();return;}
        if(key==GLFW_KEY_TAB){sharedPlayback();return;}
        if(key==GLFW_KEY_V){
            cancel();confirm=0;videoList=!videoList;videoOnly=videoList;
            if(videoList){videoIndex=Math.max(0,videos.indexOf(file));note="";}else select(file);
            return;
        }
        if(videoList){
            switch(key){
                case GLFW_KEY_ESCAPE,GLFW_KEY_BACKSPACE -> {if(returnTo!=null)onClose();else action(GLFW_KEY_V);}
                case GLFW_KEY_UP -> next(-1);
                case GLFW_KEY_DOWN -> next(1);
                case GLFW_KEY_PAGE_UP -> next(-9);
                case GLFW_KEY_PAGE_DOWN -> next(9);
                case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> {if(selected()!=null)select(selected());}
                case GLFW_KEY_SLASH -> help=true;
            }
            return;
        }
        if(key!=GLFW_KEY_S && key!=GLFW_KEY_DELETE)confirm=0;
        switch(key){
            case GLFW_KEY_SLASH -> {if(playing)cancel();help=true;}
            case GLFW_KEY_ESCAPE -> {if(videoOnly)action(GLFW_KEY_V);else onClose();}
            case GLFW_KEY_C -> openCrop();
            case GLFW_KEY_PAGE_UP -> next(-1);
            case GLFW_KEY_PAGE_DOWN -> next(1);
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> {int d=key==GLFW_KEY_UP?-1:1;row=Math.floorMod(row+d,7);note=TIPS[row];}
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> change(key==GLFW_KEY_LEFT?-1:1);
            case GLFW_KEY_SPACE -> {if(playing)cancel();else refresh(true);}
            case GLFW_KEY_COMMA,GLFW_KEY_PERIOD -> {
                if(info!=null && info.fps()>0)seek(time+(key==GLFW_KEY_COMMA?-1:1)/info.fps());
            }
            // A seek may still be decoding the target still. Cancelling it here
            // leaves the previous image under the new timecode until the next seek.
            case GLFW_KEY_I -> {if(time<end){if(playing)cancel();start=time;note="已设置入点 · 定位后按 O 设置出点";}}
            case GLFW_KEY_O -> {if(time>start){if(playing)cancel();end=time;note="已设置出点（不含当前帧） · 空格预览选段，Enter 另存";}}
            case GLFW_KEY_R -> select(file);
            case GLFW_KEY_S -> export(true);
            case GLFW_KEY_ENTER -> export(false);
        }
    }
    @Override public boolean keyPressed(KeyEvent e){
        switch(e.key()){
            case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER,GLFW_KEY_SPACE,GLFW_KEY_S,GLFW_KEY_DELETE -> {if(!heldKeys.add(e.key()))return true;}
        }
        action(e.key()==GLFW_KEY_KP_ENTER?GLFW_KEY_ENTER:e.key());return true;
    }
    @Override public boolean keyReleased(KeyEvent e){return heldKeys.remove(e.key()) || super.keyReleased(e);}
    private float scale(){return Math.min(width/480f,height/288f);}
    private int x(double mx){return (int)((mx-width*.5)/scale()+240);}
    private int y(double my){return (int)((my-height*.5)/scale()+144);}
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(help || confirm==3 || dy==0)return true;
        int d=dy>0?1:-1;
        if(draft!=null)draft.zoom(d);
        else if(videoList)next(-d);
        else if(x(mx)<314)seek(time+d*.1);
        else{row=Math.clamp((y(my)-42)/24,0,6);if(row!=4)change(d);}
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(draft!=null && e.button()==0)draft.drag(x(e.x()),y(e.y()));
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){
        if(draft!=null)draft.end();return true;
    }
    private static final int[] KEYS={GLFW_KEY_PAGE_UP,GLFW_KEY_PAGE_DOWN,GLFW_KEY_SPACE,GLFW_KEY_I,GLFW_KEY_O,GLFW_KEY_R,GLFW_KEY_ENTER,GLFW_KEY_S};
    private static final String[] LABELS={"上一项","下一项","播放","I 入点","O 出点","R 重置","另存","S 分享"};
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        if(e.button()!=0 && e.button()!=1)return true;
        int x=x(e.x()),y=y(e.y());
        if(draft!=null){
            if(e.button()==1 || y>=250 && y<277 && x>=274 && x<364)finishCrop(false);
            else if(y>=250 && y<277 && x>=369 && x<468)finishCrop(true);
            else if(x>=360 && x<468 && y>=32 && y<32+21*CropSelection.NAMES.length)draft.preset((y-32)/21);
            else if(x>=360 && x<468 && y>=223 && y<244)draft.reset();
            else draft.begin(x,y);
            return true;
        }
        if(help){help=false;return true;}
        if(confirm==3){if(e.button()==0 && y>=147 && y<172 && x>=246 && x<340)localDelete();else confirm=0;return true;}
        if(e.button()==1 || x>444 && y<32)action(GLFW_KEY_ESCAPE);
        else if(y<30 && x>=95 && x<185)action(GLFW_KEY_V);
        else if(y<30 && x>=275 && x<336)action(GLFW_KEY_DELETE);
        else if(x>=190 && x<275 && y<32)action(GLFW_KEY_SLASH);
        else if(x>=337 && y<27)action(GLFW_KEY_TAB);
        else if(videoList){
            if(y>=38 && y<218){int i=videoIndex/9*9+(y-38)/20;if(i<videos.size()){videoIndex=i;action(GLFW_KEY_ENTER);}}
            else if(y>=225 && y<250)action(x<235?GLFW_KEY_ENTER:GLFW_KEY_Y);
        }
        else if(y>=226 && y<248 && x>=12 && x<468){
            int key=KEYS[(x-12)/57];
            action(key==GLFW_KEY_SPACE && file!=null && !video(file)?GLFW_KEY_C:key);
        }
        else if(x>=314 && x<466 && y>=42 && y<210){row=(y-42)/24;change(x<421?-1:1);}
        else if(duration>0 && x>=14 && x<298 && y>=203 && y<=221)seek((x-14)/284.*duration);
        else if(x>=14 && x<298 && y>=42 && y<202 && file!=null){if(video(file))action(GLFW_KEY_SPACE);else openCrop();}
        return true;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        g.fill(0,0,width,height,0xbb06090e);g.pose().pushMatrix();
        g.pose().translate(width*.5f,height*.5f).scale(scale()).translate(-240,-144);
        g.fill(2,2,478,286,MediaTheme.BACKGROUND);
        if(draft!=null){paintCrop(g);g.pose().popMatrix();return;}
        g.text(font,videoList?"视频回放":"影像监控台",14,13,GOLD);
        g.text(font,videoList?"V 全部素材":"V 视频列表",103,13,WHITE);g.text(font,"Del 删除",280,13,MediaTheme.DANGER);
        g.text(font,"/ 操作指南",199,13,DIM);
        g.text(font,"Tab 共享相册",339,13,WHITE);g.text(font,"×",454,13,DIM);
        if(videoList){
            if(videos.isEmpty())g.centeredText(font,"没有录像 · 相机内按 V 录制，或上车后按 "+RideRecorder.recordKey(),240,110,DIM);
            for(int i=videoIndex/9*9;i<Math.min(videos.size(),videoIndex/9*9+9);i++){
                var path=videos.get(i);int top=38+i%9*20;
                g.fill(13,top,467,top+18,i==videoIndex?MediaTheme.SELECTED:MediaTheme.PANEL);
                g.text(font,font.plainSubstrByWidth((i+1)+" / "+videos.size()+"   "+(path.getParent().endsWith("Edits")?"编辑版   ":"")+path.getFileName(),438),21,top+5,i==videoIndex?GOLD:WHITE);
            }
            g.text(font,"空格 / Enter 播放与剪辑",16,232,GOLD);if(undo!=null)g.text(font,"Y 撤销删除",310,232,GOLD);
            g.text(font,note.isEmpty()?"↑↓ 选择    PgUp / PgDn 翻页    Del 删除    Esc 返回":note,16,257,DIM);
        }else{
            if(file!=null)g.text(font,font.plainSubstrByWidth((collection().indexOf(file)+1)+"/"+collection().size()+"  "+file.getFileName(),268),14,29,DIM);
            g.text(font,"C  裁切选框  ·  拖动边角调整",313,29,GOLD,false);
            g.fill(14,42,298,202,0xff04070b);
            if(texture!=null)g.blit(RenderPipelines.GUI_TEXTURED,PREVIEW,14,42,0,0,284,160,284,160);
            if(duration>0){
                g.fill(14,206,298,211,MediaTheme.PANEL);g.fill(14+(int)(284*start/duration),206,14+(int)(284*end/duration),211,GOLD);
                int pos=14+(int)(284*time/duration);g.fill(pos,203,pos+2,214,WHITE);
                String timing=String.format(Locale.ROOT,"%.3f / %.3fs   [ %.3f – %.3f ]",time,duration,start,end);
                if(font.width(timing)>284)timing=String.format(Locale.ROOT,"%.3fs   [ %.3f – %.3f ]",time,start,end);
                g.text(font,timing,14,215,DIM);
            }
            for(int i=0;i<7;i++){
                int top=42+i*24;g.fill(313,top,466,top+21,i==row?MediaTheme.SELECTED:MediaTheme.PANEL);
                g.text(font,ROWS[i],319,top+6,DIM);centered(g,i==4?value(i):"‹  "+value(i)+"  ›",421,top+6,i==row?GOLD:WHITE);
            }
            g.text(font,"机位仅影响下次录像",316,213,DIM);
            for(int i=0;i<KEYS.length;i++){
                int x=12+i*57;g.fill(x,226,x+54,248,i==6?GOLD:MediaTheme.PANEL);
                centered(g,i==2 && file!=null && !video(file)?"裁切":i==2 && playing?"暂停":LABELS[i],x+27,233,i==6?MediaTheme.BACKGROUND:WHITE);
            }
            String message=busy?"处理中 · 请等待导出完成":note.startsWith("正在上传")?GalleryClient.status:note;
            String tips=file!=null && !video(file)?"PgUp / PgDn 换片 · 点击画面或按 C 裁切 · 空格 / Enter 另存":
                    info!=null && info.fps()>0?"空格预览 · 点击时间轴定位 · 逗号 / 句号逐帧 · I / O 定起止 · Enter 另存":
                    "PgUp / PgDn 换片 · 空格预览 · 点击时间轴定位 · 滚轮微调 · Enter 另存";
            g.text(font,font.plainSubstrByWidth(message.isEmpty()?tips:message,450),14,254,GOLD,false);
            g.text(font,undo!=null?"Y 撤销上次删除    V 视频列表    Esc 返回":"↑↓ 选项   ←→ 调节   Esc 退出    上车后 "+RideRecorder.recordKey()+" 录像 / 停止    P 换机位",14,271,DIM);
        }
        if(confirm==3){
            g.fill(64,94,416,188,0xff101721);g.centeredText(font,video(selected())?"将视频及配套的 OMT 参数表移到回收站？":"将本地文件移到回收站？",240,106,GOLD);
            g.centeredText(font,font.plainSubstrByWidth(selected().getFileName().toString(),330),240,126,WHITE);
            g.fill(140,147,234,172,0xff293a4c);g.fill(246,147,340,172,GOLD);
            centered(g,"Esc 取消",187,155,WHITE);centered(g,"空格 / Enter 删除",293,155,MediaTheme.BACKGROUND);
        }
        if(help){
            g.fill(2,2,478,286,0xff131e2b);g.text(font,"操作指南   /   点击或按任意键返回",32,29,GOLD);
            String[] lines={"01   上车前选好机位","在右侧选载具或飞机机位。Esc 退出，上车按 "+RideRecorder.recordKey()+" 开录。",
                    "录制中按 P 切换，重按录制键或下车停止。只能剪辑已录下的角度。",
                    "02   预览与裁切","PgUp / PgDn 换素材，空格播放，逗号 / 句号逐帧。I 设入点，O 设出点（不含出点）。",
                    "C 打开裁切，拖动选框，空格确认。点击「另存」或按 Enter 保存副本。",
                    "03   与本服玩家分享","S 两次发布当前选段或照片。Tab 看本服相册，双击下载，最大 16 MiB。",
                    "回放：V 视频，U 分享，X 放大。/omt 查看挂画和印图权限。"};
            for(int i=0;i<lines.length;i++)g.text(font,lines[i],32,58+i*22,i%3==0?GOLD:WHITE);
        }
        g.pose().popMatrix();
    }
    private void centered(GuiGraphicsExtractor g,String text,int x,int y,int color){
        g.text(font,text,x-font.width(text)/2,y,color,false);
    }
    private void paintCrop(GuiGraphicsExtractor g){
        var b=draft.box();
        g.text(font,"裁切   /   "+b.width()+" × "+b.height()+" px",14,13,GOLD,false);
        g.text(font,"画幅比例",362,13,DIM,false);
        int x0=draft.sx(0),y0=draft.sy(0),x1=draft.sx(draft.width),y1=draft.sy(draft.height);
        int l=draft.sx(b.x()),t=draft.sy(b.y()),r=draft.sx(b.x()+b.width()),bottom=draft.sy(b.y()+b.height());
        g.fill(8,27,354,245,0xff05080c);
        if(texture!=null){
            float ratio=(float)draft.width/draft.height;
            float u=Math.max(0,(1-ratio*9/16)/2),v=Math.max(0,(1-16/(9*ratio))/2);
            g.blit(PREVIEW,x0,y0,x1,y1,u,1-u,v,1-v);
        }else centered(g,"正在读取原画面…",181,130,DIM);
        int shade=0xa8000000;
        g.fill(x0,y0,x1,t,shade);g.fill(x0,bottom,x1,y1,shade);
        g.fill(x0,t,l,bottom,shade);g.fill(r,t,x1,bottom,shade);
        for(int i=0;i<=3;i++){
            int x=l+(r-l)*i/3,y=t+(bottom-t)*i/3,c=i==0||i==3?WHITE:0x66ffffff;
            g.fill(x,t,x+1,bottom,c);g.fill(l,y,r,y+1,c);
        }
        for(int x:new int[]{l,(l+r)/2,r})for(int y:new int[]{t,(t+bottom)/2,bottom}){
            if(x!=(l+r)/2 || y!=(t+bottom)/2)g.fill(x-2,y-2,x+3,y+3,GOLD);
        }
        for(int i=0;i<CropSelection.NAMES.length;i++){
            int y=32+21*i;boolean active=i==b.preset();
            g.fill(360,y,468,y+19,active?GOLD:MediaTheme.PANEL);
            centered(g,CropSelection.NAMES[i],414,y+6,active?MediaTheme.BACKGROUND:WHITE);
        }
        g.fill(360,223,468,244,MediaTheme.PANEL);centered(g,"R 重置",414,230,DIM);
        g.text(font,"拖边角调整 · 拖框内移动 · 滚轮缩放",14,259,DIM,false);
        g.fill(274,250,364,277,MediaTheme.PANEL);g.fill(369,250,468,277,GOLD);
        centered(g,"Esc 取消",319,259,WHITE);centered(g,"空格 / Enter 确认",418,259,MediaTheme.BACKGROUND);
    }
}
