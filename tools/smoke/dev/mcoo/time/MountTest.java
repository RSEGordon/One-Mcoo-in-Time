package dev.mcoo.time;

import java.nio.file.*;
import java.util.Arrays;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import static org.lwjgl.glfw.GLFW.*;

/** Only run in the disposable stableLab world with the three mount fixtures. */
final class MountTest {
    private static int tick,waited;
    private static boolean respawning;
    private static Viewfinder view;
    private static volatile boolean verified;
    private static byte[] proof;
    private static void command(Minecraft mc,String... lines){
        var s=mc.getSingleplayerServer();s.execute(()->{
            var player=s.getPlayerList().getPlayers().getFirst();
            for(var line:lines)s.getCommands().performPrefixedCommand(player.createCommandSourceStack(),line);
        });
    }
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason+" / "+GalleryClient.status);}
    private static void key(int k){var e=new KeyEvent(k,0,0);view.keyPressed(e);view.keyReleased(e);}
    private static void snap(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,"mount-"+name+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});}
    private static void sign(String text){
        key(GLFW_KEY_F4);check(view.album.signing(),"signature field");key(GLFW_KEY_DELETE);
        text.codePoints().forEach(c->view.charTyped(new CharacterEvent(c)));key(GLFW_KEY_ENTER);
    }
    private static Object field(Object obj,String name)throws ReflectiveOperationException{
        var f=obj.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(obj);
    }
    private static boolean ready()throws ReflectiveOperationException{
        if(tick<53)return true;
        return switch(tick){
            case 53 -> !(boolean)field(view.album,"loading");
            case 67,112,193 -> field(field(view.album,"page"),"image")!=null;
            case 80,125,208 -> view.album.state() instanceof java.awt.image.BufferedImage;
            case 95,139,177 -> view.album.state() instanceof MapPalette.Proof;
            default -> true;
        };
    }
    private static void mapCheck(Minecraft mc){
        var s=mc.getSingleplayerServer();s.execute(()->{
            var p=s.getPlayerList().getPlayers().getFirst();var inv=p.getInventory();
            int maps=0,empty=0;boolean matches=false;
            for(int i=0;i<36;i++){
                var item=inv.getItem(i);
                if(item.is(Items.MAP))empty+=item.getCount();
                if(item.is(Items.FILLED_MAP)){
                    maps++;var data=p.level().getMapData(item.get(DataComponents.MAP_ID));
                    matches=data!=null && data.locked && Arrays.equals(data.colors,proof);
                }
            }
            System.out.println("STABLE mount maps="+maps+" blanks="+empty+" matches="+matches);
            verified=matches && maps==1 && empty==1;
        });
    }
    static void tick(Minecraft mc){
        try{
            if(tick==0 && mc.player.isDeadOrDying()){
                if(!respawning){mc.player.respawn();respawning=true;}
                if(++waited>160)throw new AssertionError("Sandbox player failed to respawn");
                return;
            }
            if(!ready()){
                if(++waited>120)throw new AssertionError("Waiting at "+tick+" grid="+field(view.album,"grid")+" page="+field(view.album,"page"));
                return;
            }
            waited=0;
            switch(++tick){
            case 8 -> command(mc,"gamemode creative @s","fill 1703 249 213 1705 249 215 stone","fill 1703 250 213 1705 254 215 air","tp @s 1704.5 250 214.5 0 0","omt print true","omt wall false");
            case 22 -> command(mc,"gamemode survival @s","clear @s minecraft:filled_map","clear @s minecraft:map","give @s minecraft:map 2");
            case 35 -> {
                check(mc.player.isAlive() && !mc.player.isSpectator(),"sandbox player");
                check(!GalleryClient.hanging() && GalleryClient.printing(),"map-only permission");
                mc.setScreenAndShow(view=new Viewfinder());view.changeBody(CameraKit.Body.DIGITAL);
                view.kit.memory.setProperty("memory.media.folder","MountTest");view.kit.memory.remove("memory.media.history");view.kit.signature="Instant";
                new PrintMount(1,5,"").save();key(GLFW_KEY_BACKSPACE);
            }
            case 54 -> {check(view.album.open,"no album");key(GLFW_KEY_ENTER);}
            case 68 -> {key(GLFW_KEY_B);check(field(view.album,"mount")!=null,"B failed");sign("RSE Gordon");key(GLFW_KEY_F9);}
            case 81 -> {snap(mc,"horizontal");key(GLFW_KEY_M);}
            case 96 -> {snap(mc,"horizontal-map");key(GLFW_KEY_ESCAPE);key(GLFW_KEY_ENTER);check(PrintMount.current().signature().equals("RSE Gordon"),"saved name");key(GLFW_KEY_RIGHT);}
            case 113 -> {key(GLFW_KEY_B);key(GLFW_KEY_RIGHT);sign("冬日留影");key(GLFW_KEY_F4);key(GLFW_KEY_DELETE);key(GLFW_KEY_ESCAPE);}
            case 126 -> {snap(mc,"portrait");key(GLFW_KEY_M);}
            case 140 -> {
                snap(mc,"portrait-map");var prepared=(MapPalette.Proof)view.album.state();proof=prepared.pixels().clone();
                var photo=ImageIO.read(Capture.albumRoot().resolve("02_DIGITAL.png").toFile());
                check(Arrays.equals(proof,MapPalette.proof(photo,new PrintMount(2,5,"冬日留影")).pixels()),"wrong photo or draft");
                key(GLFW_KEY_ENTER);check(view.kit.signature.equals("Instant"),"instant signature changed");
            }
            case 163 -> {mapCheck(mc);key(GLFW_KEY_M);}
            case 178 -> {
                check(verified,"server map mismatch");check(Arrays.equals(proof,((MapPalette.Proof)view.album.state()).pixels()),"saved style not used by M");
                key(GLFW_KEY_ESCAPE);key(GLFW_KEY_RIGHT);command(mc,"omt wall true");
            }
            case 194 -> {check(GalleryClient.hanging(),"both permissions");key(GLFW_KEY_B);key(GLFW_KEY_LEFT);sign("冬日留影");}
            case 209 -> {snap(mc,"square");key(GLFW_KEY_M);command(mc,"omt print false");}
            case 227 -> {check(!GalleryClient.printing() && GalleryClient.hanging(),"wall only");key(GLFW_KEY_M);sign("Only wall");snap(mc,"wall-only");command(mc,"omt wall false");}
            case 244 -> {check(!GalleryClient.printing() && !GalleryClient.hanging(),"both disabled");key(GLFW_KEY_B);check(field(view.album,"mount")==null,"mount without permission");command(mc,"gamemode creative @s");}
            case 257 -> {System.out.println("STABLE mount permission switches, signature, map proof, server and cost OK");System.out.println("STABLE done");mc.stop();}
        }}catch(Exception ex){throw new AssertionError(ex);}
    }
}
