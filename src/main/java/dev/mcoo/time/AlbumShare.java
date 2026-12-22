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

    static Rectangle button(int w,int h,boolean yes){return new Rectangle(w/2+(yes?8:-222),h-71,214,43);}
    void reset(){revision++;confirming=transferring=false;notice="";}
    void ask(boolean map){if(!encoding){reset();confirming=true;printing=map;}}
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
    Object state(Object page){String text=status();return text.isEmpty()?page:text;}
    void publish(BufferedImage image,Executor reader){
        if(image==null || encoding)return;
        boolean map=printing;
        confirming=false;encoding=true;message(map?"正在转换地图颜色…":"正在生成分享副本…");
        var mc=Minecraft.getInstance();var connection=mc.getConnection();int ticket=revision;
        reader.execute(()->{
            byte[] encoded;
            try{encoded=map?MapPalette.convert(image):jpeg(image);}catch(IOException | RuntimeException e){encoded=null;}
            byte[] data=encoded;
            mc.execute(()->{
                encoding=false;
                if(mc.getConnection()!=connection || connection==null)return;
                String result=data==null?"生成副本失败":GalleryClient.upload(map?PRINT:PHOTO,NONE,data);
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
