package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.Executor;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import static dev.mcoo.time.share.MediaPacket.*;
import static org.lwjgl.glfw.GLFW.*;

/** Shared browsing is independent of the local catalog, its selection and RAW edits. */
final class SharedAlbum {
    private static final int PAGE=9;
    private static final Color GOLD=new Color(MediaTheme.ACCENT),DIM=new Color(MediaTheme.MUTED);
    boolean active;
    private int index;
    private UUID pending,remove;
    private BufferedImage image;
    private String author="";
    private long deadline;
    private int generation;
    private Object dirty=new Object();

    void open(){active=true;index=0;refresh();}
    void close(){active=false;remove=pending=null;image=null;deadline=0;generation++;}
    private void refresh(){
        remove=null;
        if(!GalleryClient.online()){GalleryClient.status="本服未安装共享组件";return;}
        if(!GalleryClient.sharing()){GalleryClient.send(FLAGS,NONE);return;}
        if(pending==null)GalleryClient.status="";
        deadline=System.nanoTime()+10_000_000_000L;
        GalleryClient.send(LIST,NONE);
    }
    void changed(){
        deadline=0;remove=null;dirty=new Object();
        if(!GalleryClient.sharing()){image=null;pending=null;}
        select(index);
    }
    private void select(int i){index=Math.clamp(i,0,Math.max(0,GalleryClient.works.size()-1));remove=null;}
    Object state(){
        if(deadline!=0 && System.nanoTime()>deadline){deadline=0;GalleryClient.status="列表请求超时 · R 重试";}
        return GalleryClient.status.isEmpty()?dirty:GalleryClient.status;
    }
    void downloaded(Path file,Executor reader){
        UUID id=pending;int ticket=++generation;
        if(id==null || !file.getFileName().toString().startsWith(id+"."))return;
        var mc=Minecraft.getInstance();
        if(file.toString().endsWith(".mp4")){
            pending=null;var view=Viewfinder.active();
            if(view!=null)mc.setScreenAndShow(new MediaConsole(view,file,true));
            return;
        }
        reader.execute(()->{
            BufferedImage result=null;
            try(var stream=ImageIO.createImageInputStream(file.toFile())){
                var decoder=ImageIO.getImageReadersByFormatName("jpeg").next();
                try{
                    decoder.setInput(stream,true,true);
                    if(decoder.getWidth(0)<=1280 && decoder.getHeight(0)<=1280)result=decoder.read(0);
                }finally{decoder.dispose();}
            }catch(Exception ignored){}
            var photo=result;
            mc.execute(()->{
                if(!active || ticket!=generation || !id.equals(pending))return;
                pending=null;image=photo;dirty=new Object();
                if(photo==null)GalleryClient.status="图片无法解码 · 请重新下载";
                var v=Viewfinder.active();if(v!=null)v.overlay.invalidate();
            });
        });
    }
    void key(int k){
        if(k==GLFW_KEY_TAB){close();return;}
        if(k==GLFW_KEY_ESCAPE || k==GLFW_KEY_BACKSPACE){
            if(image!=null)image=null;else if(remove!=null)remove=null;else close();
            return;
        }
        if(image!=null)return;
        if(k==GLFW_KEY_R){refresh();return;}
        if(!GalleryClient.sharing())return;
        var list=GalleryClient.works;
        if(index>=list.size())return;
        var work=list.get(index);
        switch(k){
            case GLFW_KEY_UP,GLFW_KEY_LEFT -> select(index-1);
            case GLFW_KEY_DOWN,GLFW_KEY_RIGHT -> select(index+1);
            case GLFW_KEY_PAGE_UP -> select(index-PAGE);
            case GLFW_KEY_PAGE_DOWN -> select(index+PAGE);
            case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER -> {
                remove=null;
                if(GalleryClient.request(work.id())){generation++;pending=work.id();author=work.author();}
            }
            case GLFW_KEY_DELETE -> {
                if(!work.mine()){GalleryClient.status="只能移除自己的发布";return;}
                if(work.id().equals(remove)){GalleryClient.send(DELETE,remove);remove=null;}
                else remove=work.id();
            }
        }
    }
    private static Rectangle action(int i,int w,int h){return new Rectangle(w/2-344+i*139,h-52,132,38);}
    private static Rectangle row(int i,int w,int h){int pitch=(h-172)/PAGE;return new Rectangle(20,72+i*pitch,w-40,pitch-5);}
    private static final int[] KEYS={GLFW_KEY_PAGE_UP,GLFW_KEY_PAGE_DOWN,GLFW_KEY_R,GLFW_KEY_ENTER,GLFW_KEY_DELETE};
    void click(int x,int y,int w,int h,boolean twice){
        if(Album.localTab().contains(x,y)){close();return;}
        if(new Rectangle(w-98,10,85,34).contains(x,y)){key(GLFW_KEY_ESCAPE);return;}
        if(image!=null)return;
        for(int i=0;i<actionCount();i++)if(action(i,w,h).contains(x,y)){key(KEYS[i]);return;}
        for(int i=0;i<PAGE;i++)if(row(i,w,h).contains(x,y)){
            int at=index/PAGE*PAGE+i;
            if(at<GalleryClient.works.size()){
                boolean same=at==index;select(at);if(twice && same)key(GLFW_KEY_ENTER);
            }
            return;
        }
    }
    private int actionCount(){var list=GalleryClient.works;return index>=list.size()?3:list.get(index).mine()?5:4;}
    void paint(Graphics2D g,int w,int h){
        var list=GalleryClient.works;
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,16));g.drawString("回放相册",16,33);
        Album.chip(g,Album.localTab(),"本地素材",false);Album.chip(g,Album.sharedTab(),"本服共享",true);
        g.setColor(DIM);g.drawString(image==null?"共 "+list.size()+" 件    /    第 "+(index/PAGE+1)+" 页":"照片    /    "+author,322,32);
        Album.chip(g,new Rectangle(w-98,10,85,34),"Esc 返回",false);
        if(image!=null){
            double scale=Math.min((w-40.)/image.getWidth(),(h-122.)/image.getHeight());
            int iw=(int)(image.getWidth()*scale),ih=(int)(image.getHeight()*scale);
            g.drawImage(image,(w-iw)/2,(h-ih)/2,iw,ih,null);
            g.setColor(DIM);g.drawString("已保存至 Inbox    ·    Esc 返回列表    ·    Tab 本地素材",20,h-24);return;
        }
        String hint=GalleryClient.status;
        if(!GalleryClient.online())hint="本服未安装共享组件";
        else if(!GalleryClient.sharing())hint="本服未启用共享 · /omt 查看";
        else if(deadline!=0)hint="正在读取共享相册…";
        else if(remove!=null)hint="再次按 Delete 或点击确认移除 · 仅移除本服发布，Esc 取消";
        else if(hint.isEmpty())hint=list.isEmpty()?"暂无作品 · 回到本地按 U 分享照片":"↑↓ 或滚轮选择    ·    双击 / 空格下载到 Inbox    ·    Tab 本地素材";
        for(int at=index/PAGE*PAGE;at<Math.min(list.size(),index/PAGE*PAGE+PAGE);at++){
            var work=list.get(at);var r=row(at%PAGE,w,h);boolean selected=at==index;
            g.setColor(new Color(selected?MediaTheme.SELECTED:MediaTheme.PANEL));g.fillRoundRect(r.x,r.y,r.width,r.height,8,8);
            int y=r.y+r.height/2+5;g.setFont(new Font("SansSerif",Font.BOLD,15));g.setColor(selected?GOLD:Color.WHITE);
            g.drawString((at+1)+"    "+(work.kind()==PHOTO?"照片":"视频"),36,y);g.drawString(work.author(),154,y);
            g.setColor(DIM);g.drawString(work.id().toString().substring(0,8),w-255,y);
            if(work.mine()){g.setColor(GOLD);g.drawString("我的作品",w-120,y);}
        }
        g.setColor(remove==null?DIM:new Color(MediaTheme.DANGER));g.setFont(new Font("SansSerif",Font.PLAIN,15));g.drawString(hint,20,h-74);
        String[] labels={"‹ 上一页","下一页 ›","R 刷新","下载并查看",remove==null?"Del 移除发布":"确认移除"};
        int count=actionCount();
        for(int i=0;i<count;i++)Album.chip(g,action(i,w,h),labels[i],remove==null?i==3:i==4);
    }
}
