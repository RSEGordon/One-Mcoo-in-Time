package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.concurrent.Executor;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import static dev.mcoo.time.share.MediaPacket.*;

/** Share the displayed rendering, without reading RAW files or copying metadata. */
final class AlbumShare {
    boolean confirming;
    boolean printing;
    private boolean encoding,transferring;
    private String notice="";
    private long until;
    private int revision;
    private PrintMount paper;
    private MapPalette.Proof proof;
    private boolean preparing;

    static Rectangle button(int w,int h,boolean yes){return new Rectangle(w/2+(yes?8:-222),h-71,214,43);}
    void reset(){revision++;confirming=printing=transferring=preparing=false;paper=null;proof=null;notice="";}
    void ask(PrintMount mat){if(!encoding){reset();confirming=true;printing=mat!=null;paper=mat;}}
    boolean ready(){return proof!=null;}
    void prepareMap(BufferedImage image,Executor reader){
        if(!printing || image==null || preparing || ready())return;
        preparing=true;int ticket=revision;var mat=paper;
        reader.execute(()->{
            MapPalette.Proof result;
            try{result=MapPalette.proof(image,mat);}catch(RuntimeException error){result=null;}
            var prepared=result;
            Minecraft.getInstance().execute(()->{
                if(ticket!=revision)return;
                if(prepared==null){reset();message("无法生成地图预览");return;}
                proof=prepared;preparing=false;
            });
        });
    }
    void paintMap(Graphics2D g,int w,int h,boolean editing,String pending){
        g.setColor(new Color(MediaTheme.BACKGROUND));g.fillRect(0,0,w,h);
        int size=Math.min(512,(h-208)/128*128),x=(w-size)/2,y=(h-110-size)/2;
        g.setColor(new Color(MediaTheme.ACCENT));g.setFont(new Font("SansSerif",Font.BOLD,18));
        g.drawString("地图印画   /   "+PrintMount.NAMES[paper.style()],22,32);
        g.setColor(new Color(MediaTheme.MUTED));g.setFont(new Font("SansSerif",Font.PLAIN,14));
        g.drawString("原版色板   ·   128 × 128   ·   锁定地图",w-283,32);
        if(ready()){
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(proof.preview(),x,y,size,size,null);
        }else g.drawString(pending.isEmpty()?"正在生成地图预览…":pending,w/2-70,h/2-50);
        g.drawString("生存模式消耗一张空地图   ·   创造模式免费",w/2-135,h-92);
        Album.chip(g,button(w,h,false),editing?"Esc 返回装裱":"Esc 取消",false);
        Album.chip(g,button(w,h,true),ready()?"M / Enter 确认印图":"等待预览",ready());
    }
    void message(String text){notice=text;until=System.nanoTime()+3_000_000_000L;}
    void feedback(String result){
        message(result);transferring=result.startsWith("正在上传") || result.startsWith("已请求取下");
        if(result.startsWith("再按 F9"))until=System.nanoTime()+5_000_000_000L;
        if(transferring)until=System.nanoTime()+15_000_000_000L;
    }
    String status(){
        if(transferring){
            String text=GalleryClient.status;
            if(System.nanoTime()>until){transferring=false;message("服务器响应超时，请检查后重试");return notice;}
            if(text.startsWith("正在上传") || text.startsWith("上传中") || text.startsWith("已请求取下"))return text;
            transferring=false;message(text);
        }
        return System.nanoTime()<until?notice:"";
    }
    Object state(Object page){if(proof!=null)return proof;String text=status();return text.isEmpty()?page:text;}
    void publish(BufferedImage image,Executor reader){
        if(image==null || encoding)return;
        if(printing){
            if(!ready())return;
            var data=proof.pixels();reset();feedback(GalleryClient.upload(PRINT,NONE,data));return;
        }
        confirming=false;encoding=true;message("正在生成分享副本…");
        var mc=Minecraft.getInstance();var connection=mc.getConnection();int ticket=revision;
        reader.execute(()->{
            byte[] encoded;
            try{encoded=jpeg(image);}catch(IOException | RuntimeException e){encoded=null;}
            byte[] data=encoded;
            mc.execute(()->{
                encoding=false;
                if(mc.getConnection()!=connection || connection==null)return;
                String result=data==null?"生成副本失败":GalleryClient.upload(PHOTO,NONE,data);
                if(revision==ticket)feedback(result);
                else RideRecorder.hint(result);
            });
        });
    }
    static byte[] jpeg(BufferedImage source)throws IOException{
        double scale=Math.min(1,1280./Math.max(source.getWidth(),source.getHeight()));
        int w=Math.max(1,(int)Math.round(scale*source.getWidth())),h=Math.max(1,(int)Math.round(scale*source.getHeight()));
        var copy=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var g=copy.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(source,0,0,w,h,null);
        }finally{g.dispose();}
        var out=new ByteArrayOutputStream();
        if(!ImageIO.write(copy,"jpg",out))throw new IOException("Missing JPEG encoder");
        return out.toByteArray();
    }
}
