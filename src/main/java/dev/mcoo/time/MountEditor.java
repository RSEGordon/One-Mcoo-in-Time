package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import static dev.mcoo.time.Album.chip;
import static org.lwjgl.glfw.GLFW.*;

/** A draft belongs to the open photo. Saving commits the style without editing the source. */
final class MountEditor {
    private final BufferedImage source;
    private final Executor reader;
    private PrintMount mat=PrintMount.current();
    private volatile int revision;
    private BufferedImage preview;
    private String draft;

    MountEditor(BufferedImage source,Executor reader){
        this.source=source;this.reader=reader;refresh();
    }
    void close(){revision++;}
    boolean typing(){return draft!=null;}
    PrintMount selected(){return mat;}
    Object state(){return preview==null?this:preview;}
    private PrintMount view(){return typing()?new PrintMount(mat.style(),mat.padding(),draft):mat;}
    private void refresh(){
        var selected=view();int ticket=++revision;
        reader.execute(()->{
            if(ticket!=revision)return;
            var paper=selected.render(source,dev.mcoo.time.share.MediaPacket.SIDE);
            Minecraft.getInstance().execute(()->{if(ticket==revision)preview=paper;});
        });
    }
    private void adjust(int style,int delta){
        mat=new PrintMount(style,Math.clamp(mat.padding()+delta,0,16),mat.signature());refresh();
    }
    void type(String text){
        if(typing()){
            String next=PrintMount.clean(draft+text);
            if(!next.equals(draft)){draft=next;refresh();}
        }
    }
    void edit(int key){
        if(typing()){
            switch(key){
                case GLFW_KEY_ESCAPE -> {draft=null;refresh();}
                case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER -> {mat=view();draft=null;}
                case GLFW_KEY_DELETE -> {draft="";refresh();}
                case GLFW_KEY_BACKSPACE -> {
                    if(!draft.isEmpty()){draft=draft.substring(0,draft.offsetByCodePoints(draft.length(),-1));refresh();}
                }
            }
            return;
        }
        switch(key){
            case GLFW_KEY_F4 -> {if(mat.style()!=4)draft=mat.signature();}
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> adjust(Math.floorMod(mat.style()+(key==GLFW_KEY_LEFT?-1:1),PrintMount.NAMES.length),0);
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> {if(mat.style()!=4)adjust(mat.style(),key==GLFW_KEY_UP?1:-1);}
        }
    }
    private static Rectangle style(int i,int w,int h){return new Rectangle(w/2-325+i*130,h-152,124,36);}
    private static Rectangle padding(int w,int h,boolean plus){return new Rectangle(w/2+(plus?-145:-325),h-107,40,35);}
    private static Rectangle signature(int w,int h){return new Rectangle(w/2-94,h-107,413,35);}
    private int[] actions(){
        if(typing())return new int[]{GLFW_KEY_ESCAPE,GLFW_KEY_DELETE,GLFW_KEY_ENTER};
        if(GalleryClient.hanging() && GalleryClient.printing())return new int[]{GLFW_KEY_ENTER,GLFW_KEY_M,GLFW_KEY_F9};
        return new int[]{GLFW_KEY_ENTER,GalleryClient.hanging()?GLFW_KEY_F9:GLFW_KEY_M};
    }
    private static Rectangle action(int i,int count,int w,int h){
        int step=650/count;return new Rectangle(w/2-325+i*step,h-59,step-6,39);
    }
    int click(int x,int y,int w,int h){
        if(!typing()){
            for(int i=0;i<5;i++)if(style(i,w,h).contains(x,y)){adjust(i,0);return 0;}
            if(mat.style()!=4){
                if(padding(w,h,false).contains(x,y))return GLFW_KEY_DOWN;
                if(padding(w,h,true).contains(x,y))return GLFW_KEY_UP;
                if(signature(w,h).contains(x,y))return GLFW_KEY_F4;
            }
        }
        int[] keys=actions();
        for(int i=0;i<keys.length;i++)if(action(i,keys.length,w,h).contains(x,y))return keys[i];
        return 0;
    }
    void paint(Graphics2D g,int w,int h){
        var gold=new Color(MediaTheme.ACCENT);var muted=new Color(MediaTheme.MUTED);
        var current=view();var layout=current.layout(source.getWidth(),source.getHeight());
        int size=Math.min(512,h-250),x=(w-size)/2,y=(h-132-size)/2;
        g.setColor(gold);g.setFont(new Font("SansSerif",Font.BOLD,18));
        g.drawString("照片装裱   /   "+PrintMount.NAMES[mat.style()],20,30);
        g.setColor(muted);g.setFont(new Font("SansSerif",Font.PLAIN,14));
        String hint=typing()?"最多 18 字    Ctrl+V 粘贴    Enter 确认    Esc 取消":"← → 选样式    ↑ ↓ 调边距    Esc 取消";
        g.drawString(hint,w-20-g.getFontMetrics().stringWidth(hint),30);
        String description=switch(layout){
            case BOTTOM -> "横幅   /   下方落款";
            case LEFT -> "竖幅   /   左侧竖签";
            case CENTER -> current.signature().isEmpty()?"近方形   /   居中":"近方形   /   居中，自动留出签名边距";
            case FILL -> "满版   /   居中裁切";
        };
        g.drawString(description,x,y-10);
        g.setColor(Color.BLACK);g.fillRoundRect(x-5,y-4,size+10,size+10,6,6);
        if(preview!=null){
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(preview,x,y,size,size,null);
        }
        if(layout==PrintMount.Layout.FILL){
            g.setColor(muted);g.drawString("满版裁切不显示边距和签名，切换样式后恢复",w/2-144,h-84);
        }else{
            if(!typing()){
                chip(g,padding(w,h,false),"−",false);chip(g,padding(w,h,true),"+",false);
                g.setColor(muted);g.drawString("边距  "+mat.padding()+" / 128",w/2-268,h-84);
            }
            String label=typing()?"签名   "+draft+"_":"F4   签名   /   "+(mat.signature().isEmpty()?"未设置":mat.signature());
            chip(g,signature(w,h),label,typing());
        }
        if(!typing())for(int i=0;i<5;i++)chip(g,style(i,w,h),PrintMount.NAMES[i],i==mat.style());
        int[] keys=actions();
        for(int i=0;i<keys.length;i++){
            String label=switch(keys[i]){
                case GLFW_KEY_ESCAPE -> "Esc   取消修改";
                case GLFW_KEY_DELETE -> "Del   清空签名";
                case GLFW_KEY_F9 -> "F9   挂画 / 取下";
                case GLFW_KEY_M -> "M   预览地图画";
                default -> typing()?"Enter   确认签名":"空格 / Enter   保存样式";
            };
            chip(g,action(i,keys.length,w,h),label,keys[i]==GLFW_KEY_ENTER);
        }
    }
}
