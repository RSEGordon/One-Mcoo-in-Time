package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import java.awt.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;

/** Paths are always relative to this instance. Changing projects never moves existing files. */
final class MediaFolders {
    private static final Path GAME=FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
    private static final String DEFAULT="OneMcooInTime",KEY="memory.media.folder",HISTORY="memory.media.history";
    private static final List<String> RESERVED=List.of("config","mods","saves","resourcepacks","shaderpacks","versions","libraries","assets","logs","screenshots","videos","one_mcoo_in_time");
    private static final String[] ACTIONS={"打开当前目录","恢复默认名称","保存并返回"};
    boolean open;
    private String draft,message;
    private boolean replace;

    private static boolean valid(String s){
        return s.matches("[\\p{L}\\p{N}_ -]{1,40}") && s.equals(s.strip()) && !s.isBlank()
                && !RESERVED.contains(s.toLowerCase(Locale.ROOT)) && !s.matches("(?i)CON|AUX|PRN|NUL|COM[1-9]|LPT[1-9]")
                && !Files.isSymbolicLink(GAME.resolve(s)) && !Files.isRegularFile(GAME.resolve(s));
    }
    static String name(){return CameraKit.INSTANCE.memory.getProperty(KEY,DEFAULT);}
    static Path root(){return GAME.resolve(name());}
    static Path oldPhotos(){return GAME.resolve("screenshots/OneMcooInTime");}
    static Path media(CameraKit.Body body){return root().resolve(subdir(body));}
    private static String subdir(CameraKit.Body body){return switch(body){
        case DIGITAL->"Photos";case ACTION->"Action";case FILM->"Film";case INSTANT->"Instant";
    };}
    static void load(CameraKit kit){
        if(!valid(kit.memory.getProperty(KEY,DEFAULT)))kit.memory.remove(KEY);
    }
    private static LinkedHashSet<String> projects(){
        var result=new LinkedHashSet<String>();result.add(name());result.add(DEFAULT);
        for(String s:CameraKit.INSTANCE.memory.getProperty(HISTORY,"").split("/"))if(valid(s))result.add(s);
        return result;
    }
    static List<Path> sources(CameraKit.Body body){
        var result=new LinkedHashSet<Path>();
        for(String s:projects())result.add(GAME.resolve(s).resolve(subdir(body)));
        if(body==CameraKit.Body.DIGITAL || body==CameraKit.Body.ACTION)
            for(String s:projects())result.add(GAME.resolve(s).resolve("Edits"));
        result.add(oldPhotos());return List.copyOf(result);
    }
    static List<Path> videoSources(){
        var dirs=new LinkedHashSet<Path>();
        for(String s:projects())for(String sub:List.of("Videos","Edits","Inbox"))dirs.add(GAME.resolve(s).resolve(sub));
        dirs.add(GAME.resolve("videos/OneMcooInTime"));return List.copyOf(dirs);
    }
    static Path pending(Path film,String roll){
        // Resume the actual cartridge, even if its first exposure predates the output setting.
        Path current=film.resolve(".pending").resolve(roll);
        if(Files.isDirectory(current))return current;
        Path legacy=GAME.resolve("one_mcoo_in_time/pending").resolve(roll);
        if(Files.isDirectory(legacy))return legacy;
        for(String project:projects()){
            Path previous=GAME.resolve(project).resolve("Film/.pending").resolve(roll);
            if(Files.isDirectory(previous))return previous;
        }
        return current;
    }
    void show(Viewfinder v){
        if(Capture.busy() || Capture.recordingLabel()!=null || LogRecorder.finishing){v.notify("请等拍摄和写入完成");return;}
        open=true;replace=true;draft=name();message="";v.overlay.invalidate();
    }
    void type(String s){
        if(s.isEmpty())return;
        if(replace){draft="";replace=false;}
        if(draft.length()+s.length()<=40)draft+=s;else message="最多 40 个字符";
    }
    private void apply(){
        String s=draft.strip();
        if(!valid(s)){message="请用中英文、数字、空格、下划线或短横线，避开游戏系统目录";return;}
        try{
            Path dir=GAME.resolve(s);Files.createDirectories(dir);
            if(!Files.isWritable(dir) || !dir.toRealPath().getParent().equals(GAME.toRealPath())){message="目录不可写或不在当前游戏实例内";return;}
            var kit=CameraKit.INSTANCE;kit.memory.setProperty(HISTORY,String.join("/",projects()));
            kit.memory.setProperty(KEY,s);kit.save();open=false;
        }catch(IOException | SecurityException error){message="无法创建目录，请检查名称或权限";}
    }
    void key(int code,boolean ctrl){
        if(ctrl && code==GLFW_KEY_A)replace=true;
        else if(ctrl && code==GLFW_KEY_V)type(Minecraft.getInstance().keyboardHandler.getClipboard());
        else switch(code){
            case GLFW_KEY_ESCAPE -> open=false;
            case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER -> apply();
            case GLFW_KEY_BACKSPACE -> {if(!draft.isEmpty())draft=replace?"":draft.substring(0,draft.offsetByCodePoints(draft.length(),-1));replace=false;}
            case GLFW_KEY_F3 -> reveal();
        }
    }
    private void reveal(){
        try{Files.createDirectories(root());Util.getPlatform().openPath(root());}
        catch(IOException | RuntimeException e){message="请手动打开："+name();}
    }
    private static Rectangle button(int i){return new Rectangle(-305+i*208,98,194,41);}
    void click(int x,int y,boolean back){
        if(back){open=false;return;}
        if(button(0).contains(x,y))reveal();
        if(button(1).contains(x,y)){draft=DEFAULT;replace=true;message="";}
        if(button(2).contains(x,y))apply();
        if(Math.abs(x)<305 && y>=-97 && y<-51)replace=true;
    }
    void paint(Graphics2D target,int w,int h){
        var g=(Graphics2D)target.create();
        try{
            g.translate(w/2,h/2);Color gold=new Color(255,186,65);
            g.setColor(new Color(14,17,22,249));g.fillRoundRect(-330,-175,660,350,16,16);
            g.setColor(gold);g.setFont(new Font("SansSerif",Font.BOLD,20));g.drawString("输出目录    /    MEDIA",-302,-137);
            g.setFont(new Font("SansSerif",Font.PLAIN,14));g.setColor(Color.LIGHT_GRAY);g.drawString("当前游戏实例下的文件夹名称    ·    直接输入替换，Ctrl + V 粘贴",-300,-106);
            g.setColor(new Color(40,46,54));g.fillRoundRect(-305,-97,610,46,7,7);
            g.setFont(new Font("SansSerif",Font.BOLD,17));g.setColor(replace?gold:Color.WHITE);
            g.clipRect(-300,-96,600,45);g.drawString(draft+"_",Math.min(-291,292-g.getFontMetrics().stringWidth(draft)), -67);g.setClip(null);
            g.setFont(new Font("SansSerif",Font.PLAIN,15));g.setColor(Color.WHITE);
            g.drawString("Photos 数码     Film 胶卷与导出     Instant 相纸     Action 运动     Videos 录像",-299,-20);
            g.drawString("只更改之后的保存位置。旧照片和未拍完的胶卷会继续读取。",-299,12);
            g.setColor(gold);g.drawString(message.isEmpty()?"当前："+name():message,-299,52);
            for(int i=0;i<3;i++){
                var b=button(i);g.setColor(i==2?gold:new Color(54,60,69));g.fillRoundRect(b.x,b.y,b.width,b.height,7,7);
                g.setColor(i==2?Color.BLACK:Color.WHITE);g.drawString(ACTIONS[i],b.x+97-g.getFontMetrics().stringWidth(ACTIONS[i])/2,b.y+26);
            }
            g.setColor(Color.LIGHT_GRAY);g.setFont(new Font("SansSerif",Font.PLAIN,12));g.drawString("Enter 保存    ·    Esc 取消    ·    Ctrl + A 全选",-298,161);
        }finally{g.dispose();}
    }
}
