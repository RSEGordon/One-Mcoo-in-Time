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
import static dev.mcoo.time.share.MediaPacket.*;
import static org.lwjgl.glfw.GLFW.*;

/** Review and trim one recorded viewpoint at a time. Sources are never overwritten. */
final class MediaConsole extends Screen {
    private static final Identifier PREVIEW=Identifier.fromNamespaceAndPath("one_mcoo_in_time","monitor");
    private static final int GOLD=0xffffbc4b,WHITE=0xfff7f8fc,DIM=0xffbbc8d7;
    private static final String[] ROWS={"曝光 EV","对比度","饱和度","冷暖","中心裁切","载具机位","飞机机位"};
    private static final String[] TIPS={"每格 1/3 档 · 仅修改导出副本","向右增强明暗反差，向左减弱","向左降低饱和度，−10 为黑白","向左偏冷，向右偏暖","中心裁切 · 竖屏选 9:16","仅用于下次载具录像，P 可在录制时切换","垂尾向前看机身，机尾朝后看航迹"};
    private final int[] values=new int[5];
    private final CameraMemory rig=new CameraMemory(CameraKit.INSTANCE.memory,"ACTION.MOVIE");
    private final List<Path> files=new ArrayList<>();
    private final Path initial;
    private Path file;
    private int row,remote,confirm;
    private UUID deleteId;
    private double start,end,time,duration;
    private boolean shared,playing,busy,closed,loaded,help;
    private volatile int revision;
    private volatile Process preview;
    private DynamicTexture texture;
    private String note="";
    private final Minecraft mc=Minecraft.getInstance();
    MediaConsole(Path initial){super(Component.literal("影像监控台"));this.initial=initial;}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        if(loaded)return;loaded=true;
        var root=MediaFolders.root();note="扫描素材…";
        Thread.startVirtualThread(()->scan(root));
    }
    private void scan(Path root){
        var found=new ArrayList<Path>();
        var times=new HashMap<Path,Long>();
        for(String dir:List.of("Videos","Photos","Action","Instant","Film","Edits","Inbox")){
            Path path=root.resolve(dir);if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))continue;
            try(var paths=Files.walk(path,3)){
                paths.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) && !p.toString().contains(".pending") && !p.toString().contains(".trash") && p.toString().matches("(?i).*\\.(mp4|mov|png|jpg|tif)$")).forEach(found::add);
            }catch(java.io.IOException ignored){}
        }
        for(Path p:found)times.put(p,p.toFile().lastModified());
        found.sort(Comparator.comparingLong((Path p)->times.get(p)).reversed());
        mc.execute(()->{
            if(closed)return;
            files.addAll(found);
            if(!shared && file==null)select(initial!=null?initial:files.isEmpty()?null:files.getFirst());
        });
    }
    private MediaEdit edit(){return new MediaEdit(file,start,end,values[0],values[1],values[2],values[3],values[4]);}
    void select(Path next){
        cancel();file=next;shared=false;confirm=0;time=start=end=duration=0;Arrays.fill(values,0);
        if(texture!=null){mc.getTextureManager().release(PREVIEW);texture=null;}
        if(next==null && !files.isEmpty()){select(files.getFirst());return;}
        if(next==null){note="暂无素材 · 可先设置机位，Esc 返回后上车录像";return;}
        if(!files.contains(next))files.addFirst(next);
        int ticket=revision;note="读取素材…";var item=edit();
        Thread.startVirtualThread(()->{
            try{double d=item.duration();mc.execute(()->{if(ticket==revision){duration=end=d;refresh(false);}});}
            catch(Exception ex){mc.execute(()->{if(ticket==revision)note="无法读取时长 · 检查 ffprobe 和文件";});}
        });
    }
    private void cancel(){revision++;playing=false;var p=preview;if(p!=null)p.destroyForcibly();}
    @Override public void removed(){closed=true;cancel();if(texture!=null)mc.getTextureManager().release(PREVIEW);}
    private void refresh(boolean play){
        cancel();confirm=0;if(file==null || shared || edit().video() && duration==0)return;
        playing=play && duration>0;if(playing && (time>=end-.02 || time<start))time=start;
        var item=edit();double pos=time;int ticket=revision;boolean loop=playing;
        note="";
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
                        double stamp=pos+frame++/12.;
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
    private void export(boolean publish){
        if(busy || file==null || shared || edit().video() && end<=start)return;
        if(publish && !GalleryClient.online()){note="服务器未安装共享组件";return;}
        if(publish && confirm!=1){confirm=1;note="再次按 S 确认：向本服所有玩家发布当前剪辑（含音轨）";return;}
        confirm=0;cancel();busy=true;note=publish?"生成共享副本…":"导出中 · 原件保留";
        var item=edit();var root=MediaFolders.root();var connection=mc.getConnection();
        Thread.startVirtualThread(()->{
            try{
                var dest=item.export(root.resolve(publish?".proxy":"Edits"),publish);
                if(publish){
                    try{
                        if(Files.size(dest)>MAX)throw new java.io.IOException("超过 16 MiB，请缩短片段");
                        var data=Files.readAllBytes(dest);
                        mc.execute(()->{if(!closed && connection==mc.getConnection())note=GalleryClient.upload(item.video()?VIDEO:PHOTO,NONE,data);});
                    }finally{Files.deleteIfExists(dest);}
                }else mc.execute(()->{files.addFirst(dest);note="已另存 Edits / "+dest.getFileName();});
            }catch(Exception ex){mc.execute(()->note="导出失败 · "+(ex.getMessage()!=null && ex.getMessage().startsWith("超过")?ex.getMessage():"检查 FFmpeg 与磁盘"));}
            finally{mc.execute(()->busy=false);}
        });
    }
    private void next(int delta){
        confirm=0;
        if(shared){int n=GalleryClient.works.size();if(n>0)remote=Math.floorMod(remote+delta,n);}
        else if(!files.isEmpty())select(files.get(Math.floorMod(files.indexOf(file)+delta,files.size())));
    }
    private String value(int i){return switch(i){
        case 0->String.format(Locale.ROOT,"%+.1f",values[0]/3.);
        case 4->MediaEdit.CROPS[values[4]];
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
        if(shared)return;
        values[row]=row==4?Math.floorMod(values[row]+d,MediaEdit.CROPS.length):Math.clamp(values[row]+d,-10,10);refresh(false);note=TIPS[row];
    }
    private void seek(double pos){if(!shared && duration>0){time=Math.clamp(pos,0,Math.max(0,duration-.05));refresh(false);}}
    private void action(int key){
        if(help){help=false;return;}
        if(key!=GLFW_KEY_S && key!=GLFW_KEY_DELETE)confirm=0;
        switch(key){
            case GLFW_KEY_SLASH -> {cancel();help=true;}
            case GLFW_KEY_ESCAPE -> onClose();
            case GLFW_KEY_TAB -> {
                if(shared){select(file);return;}
                if(!GalleryClient.online()){note="本服未安装共享组件";return;}
                cancel();shared=true;remote=0;GalleryClient.status="";GalleryClient.send(LIST,NONE);
            }
            case GLFW_KEY_PAGE_UP -> next(-1);
            case GLFW_KEY_PAGE_DOWN -> next(1);
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> {int d=key==GLFW_KEY_UP?-1:1;if(shared)next(d);else{row=Math.floorMod(row+d,7);note=TIPS[row];}}
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> change(key==GLFW_KEY_LEFT?-1:1);
            case GLFW_KEY_SPACE -> {if(playing)cancel();else refresh(true);}
            case GLFW_KEY_I -> {if(!shared && time<end-.05){cancel();start=time;note="已设置入点 · 定位后按 O 设置出点";}}
            case GLFW_KEY_O -> {if(!shared && time>start+.05){cancel();end=time;note="已设置出点 · 空格预览选段，Enter 另存";}}
            case GLFW_KEY_R -> {if(!shared)select(file);}
            case GLFW_KEY_S -> export(true);
            case GLFW_KEY_ENTER,GLFW_KEY_DELETE -> {
                if(!shared){if(key==GLFW_KEY_ENTER)export(false);return;}
                if(remote>=GalleryClient.works.size())return;
                var work=GalleryClient.works.get(remote);
                if(key==GLFW_KEY_ENTER)GalleryClient.send(GET,work.id());
                else if(work.mine()){
                    if(confirm==2 && work.id().equals(deleteId)){GalleryClient.send(DELETE,work.id());confirm=0;}
                    else{confirm=2;deleteId=work.id();GalleryClient.status="再次按 Delete 删除自己的共享作品";}
                }
            }
        }
    }
    @Override public boolean keyPressed(KeyEvent e){action(e.key());return true;}
    private float scale(){return Math.min(width/480f,height/288f);}
    private int x(double mx){return (int)((mx-width*.5)/scale()+240);}
    private int y(double my){return (int)((my-height*.5)/scale()+144);}
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        int d=dy>0?1:-1;if(shared)next(-d);else if(x(mx)<314)seek(time+d*.1);else{row=Math.clamp((y(my)-42)/24,0,6);change(d);}return true;
    }
    private static final int[] KEYS={GLFW_KEY_PAGE_UP,GLFW_KEY_PAGE_DOWN,GLFW_KEY_SPACE,GLFW_KEY_I,GLFW_KEY_O,GLFW_KEY_R,GLFW_KEY_ENTER,GLFW_KEY_S};
    private static final String[] LABELS={"上一项","下一项","播放","I 入点","O 出点","R 重置","另存","S 分享"};
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        int x=x(e.x()),y=y(e.y());
        if(help){help=false;return true;}
        if(e.button()==1 || x>444 && y<32)onClose();
        else if(x>=310 && y<32)action(GLFW_KEY_TAB);
        else if(x>=190 && x<310 && y<32)action(GLFW_KEY_SLASH);
        else if(shared && y>=226 && y<248)action(x<350?GLFW_KEY_ENTER:GLFW_KEY_DELETE);
        else if(!shared && y>=226 && y<248 && x>=12 && x<468)action(KEYS[(x-12)/57]);
        else if(shared && y>=38 && y<218){int i=remote/9*9+(y-38)/20;if(i<GalleryClient.works.size()){remote=i;confirm=0;if(twice)action(GLFW_KEY_ENTER);}}
        else if(!shared && x>=314 && x<466 && y>=42 && y<210){row=(y-42)/24;change(x<421?-1:1);}
        else if(y>=197 && y<=221)seek((x-14)/284.*duration);
        else if(x<310 && y>=40)action(GLFW_KEY_SPACE);
        return true;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        g.fill(0,0,width,height,0xbb06090e);g.pose().pushMatrix();
        g.pose().translate(width*.5f,height*.5f).scale(scale()).translate(-240,-144);
        g.fill(2,2,478,286,0xff101721);
        g.text(font,shared?"本服共享相册":"影像监控台",14,13,GOLD);
        g.text(font,"/ 操作指南",207,13,DIM);
        g.text(font,shared?"Tab 本地素材":"Tab 本服共享",339,13,WHITE);g.text(font,"×",454,13,DIM);
        if(shared){
            var list=GalleryClient.works;remote=Math.min(remote,Math.max(0,list.size()-1));
            if(list.isEmpty())g.centeredText(font,"暂无作品 · 在本地素材中按 S 分享",240,105,DIM);
            for(int i=remote/9*9;i<Math.min(list.size(),remote/9*9+9);i++){
                int top=38+i%9*20;var w=list.get(i);g.fill(13,top,467,top+18,i==remote?0xff34536c:0xff1b2632);
                g.text(font,(w.kind()==PHOTO?"照片":"视频")+"    "+w.author()+"    "+w.id().toString().substring(0,8)+(w.mine()?"   · 我的作品":""),21,top+5,WHITE);
            }
            g.text(font,"↑ ↓ 选择   双击或 Enter 下载到 Inbox   Tab 返回",14,231,DIM);
            g.text(font,"Delete 移除我的作品",353,231,GOLD);
            g.text(font,GalleryClient.status,14,255,GOLD);
        }else{
            if(file!=null)g.text(font,font.plainSubstrByWidth((files.indexOf(file)+1)+"/"+files.size()+"  "+file.getFileName(),285),14,29,DIM);
            g.fill(14,42,298,202,0xff04070b);
            if(texture!=null)g.blit(RenderPipelines.GUI_TEXTURED,PREVIEW,14,42,0,0,284,160,284,160);
            if(duration>0){
                g.fill(14,206,298,211,0xff333e4b);g.fill(14+(int)(284*start/duration),206,14+(int)(284*end/duration),211,0xff4cc1b4);
                int pos=14+(int)(284*time/duration);g.fill(pos,203,pos+2,214,GOLD);
                g.text(font,String.format(Locale.ROOT,"%.1f / %.1fs   [ %.1f – %.1f ]",time,duration,start,end),14,215,DIM);
            }
            for(int i=0;i<7;i++){
                int top=42+i*24;g.fill(313,top,466,top+21,i==row?0xff36546d:0xff1c2836);
                g.text(font,ROWS[i],319,top+6,DIM);g.centeredText(font,"‹  "+value(i)+"  ›",421,top+6,i==row?GOLD:WHITE);
            }
            g.text(font,"机位仅影响下次录像",316,213,DIM);
            for(int i=0;i<KEYS.length;i++){
                int x=12+i*57;g.fill(x,226,x+54,248,i==6?0xff247f76:0xff293a4c);
                g.centeredText(font,i==2 && playing?"暂停":LABELS[i],x+27,233,WHITE);
            }
            String message=busy?"处理中 · 请等待导出完成":note.startsWith("正在上传")?GalleryClient.status:note;
            g.text(font,font.plainSubstrByWidth(message.isEmpty()?"PgUp / PgDn 换片 · 空格预览 · 点击时间轴定位 · 滚轮微调 · Enter 另存":message,450),14,254,GOLD);
            g.text(font,"↑↓ 选项   ←→ 调节   Esc 退出    上车后 "+RideRecorder.recordKey()+" 录像 / 停止    P 换机位",14,271,DIM);
        }
        if(help){
            g.fill(12,12,468,276,0xfc131e2b);g.text(font,"操作指南   /   点击或按任意键返回",32,29,GOLD);
            String[] lines={"01   上车前选好机位","在右侧选载具或飞机机位。Esc 退出，上车按 "+RideRecorder.recordKey()+" 开录。",
                    "录制中按 P 切换，重按录制键或下车停止。只能剪辑已录下的角度。",
                    "02   预览与裁切","PgUp / PgDn 换素材，空格静音预览。点击时间轴，滚轮微调 0.1 秒。",
                    "I 定起点，O 定终点。右侧选画幅和色调，R 重置，Enter 保存副本。",
                    "03   与本服玩家分享","S 两次发布当前选段或照片。Tab 看本服相册，双击下载，最大 16 MiB。",
                    "挂画：F8 → Backspace → 单张 → B 装裱，F6 仅本地，F9 共享。"};
            for(int i=0;i<lines.length;i++)g.text(font,lines[i],32,58+i*22,i%3==0?GOLD:WHITE);
        }
        g.pose().popMatrix();
    }
}
