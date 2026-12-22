package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.*;
import java.nio.file.*;
import static org.lwjgl.glfw.GLFW.*;

final class CropTest {
    static int tick;
    static MediaConsole desk;
    static void key(int k){var e=new KeyEvent(k,0,0);desk.keyPressed(e);if(k==GLFW_KEY_SPACE)desk.keyPressed(e);desk.keyReleased(e);}
    static long editCount(){
        try(var paths=Files.list(MediaFolders.root().resolve("Edits"))){return paths.count();}
        catch(NoSuchFileException e){return 0;}
        catch(Exception e){throw new AssertionError(e);}
    }
    static long initial;
    static MouseButtonEvent mouse(int x,int y){
        float s=Math.min(desk.width/480f,desk.height/288f);
        return new MouseButtonEvent(desk.width*.5+(x-240)*s,desk.height*.5+(y-144)*s,new MouseButtonInfo(0,0));
    }
    static void click(int x,int y){var e=mouse(x,y);desk.mouseClicked(e,false);desk.mouseReleased(e);}
    static void drag(int x,int y,int tx,int ty){desk.mouseClicked(mouse(x,y),false);desk.mouseDragged(mouse(tx,ty),tx-x,ty-y);desk.mouseReleased(mouse(tx,ty));}
    static void snap(Minecraft mc,String n){net.minecraft.client.Screenshot.grab(mc.gameDirectory,"crop112-"+n+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});}
    static Path latest(String dir,String ext){
        try(var paths=Files.list(MediaFolders.root().resolve(dir))){return paths.filter(f->f.toString().endsWith(ext)).max(java.util.Comparator.comparingLong(f->f.toFile().lastModified())).orElseThrow();}
        catch(Exception e){throw new AssertionError(e);}
    }
    static void tick(Minecraft mc){
        switch(++tick){
            case 45 -> {initial=editCount();mc.setScreenAndShow(desk=new MediaConsole(latest("Photos",".png")));}
            case 80 -> {snap(mc,"before");click(346,148);click(410,84);drag(275,230,230,185);drag(120,120,204,144);}
            case 87 -> {snap(mc,"frame");key(GLFW_KEY_SPACE);}
            case 107 -> {snap(mc,"result");key(GLFW_KEY_C);}
            case 121 -> {snap(mc,"reopen");click(416,168);key(GLFW_KEY_ESCAPE);}
            case 142 -> {if(editCount()!=initial)throw new AssertionError("confirmation exported a file");snap(mc,"cancel");key(GLFW_KEY_SPACE);}
            case 171 -> {
                if(editCount()!=initial+1)throw new AssertionError("photo export");
                try{
                    var img=javax.imageio.ImageIO.read(latest("Edits",".png").toFile());
                    if(img.getWidth()!=img.getHeight() || img.getWidth()>=720)throw new AssertionError("square resize");
                }catch(Exception ex){throw new AssertionError(ex);}
                desk.select(latest("Videos",".mp4"));
            }
            case 195 -> {key(GLFW_KEY_C);click(416,168);}
            case 200 -> {snap(mc,"vertical");click(400,262);}
            case 222 -> {snap(mc,"movie");click(380,237);}
            case 287 -> {if(editCount()!=initial+2)throw new AssertionError("movie export");key(GLFW_KEY_DELETE);}
            case 293 -> {snap(mc,"delete");key(GLFW_KEY_ESCAPE);key(GLFW_KEY_TAB);}
            case 306 -> {
                snap(mc,"shared");
                var view=new Viewfinder();mc.setScreenAndShow(view);view.changeBody(CameraKit.Body.DIGITAL);
                for(int k:new int[]{GLFW_KEY_F5,GLFW_KEY_SPACE,GLFW_KEY_F10,GLFW_KEY_SPACE,GLFW_KEY_B,GLFW_KEY_SPACE}){
                    var event=new KeyEvent(k,0,0);view.keyPressed(event);if(k==GLFW_KEY_SPACE)view.keyPressed(event);view.keyReleased(event);
                }
                if(view.colorPanel.open || view.filters.open || view.equipment.open || Capture.busy())throw new AssertionError("space confirm");
                System.out.println("STABLE done");mc.stop();
            }
        }
    }
}
