package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

final class AlbumTabsTest {
    private static Viewfinder view;
    private static int ticks;
    private static final AlbumTabs[] pages={AlbumTabs.LOCAL,AlbumTabs.SHARED,AlbumTabs.FILM,AlbumTabs.INSTANT,AlbumTabs.LOCAL};
    static void tick(Minecraft mc){
        if(++ticks==30){
            mc.setScreenAndShow(view=new Viewfinder());
            view.changeBody(CameraKit.Body.DIGITAL);
            view.playback();
        }
        if(ticks<45 || ticks%15!=0)return;
        int i=(ticks-45)/15;
        Album album=view.album;
        if(album.section()!=pages[i] || view.kit.body!=CameraKit.Body.DIGITAL)throw new AssertionError(pages[i]);
        var image=new BufferedImage(1000,600,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        try{
            album.paint(g,1000,600);
            ImageIO.write(image,"png",mc.gameDirectory.toPath().resolve("tabs-"+pages[i]+".png").toFile());
        }catch(java.io.IOException e){throw new AssertionError(e);}
        finally{g.dispose();}
        if(i==pages.length-1){
            System.out.println("STABLE playback tabs OK");
            album.close();view.onClose();mc.stop();return;
        }
        var r=pages[i+1].bounds(1000);
        album.click(r.getCenterX()/1000,r.getCenterY()/600,1000,600,false);
        view.overlay.invalidate();
    }
}
