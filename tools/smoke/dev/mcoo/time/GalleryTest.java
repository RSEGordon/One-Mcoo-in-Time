package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ItemFrame;
import static dev.mcoo.time.share.MediaPacket.*;
import java.nio.file.*;

/** Only run on a disposable loopback LAN fixture. */
final class GalleryTest {
    static int ticks;
    static void tick(Minecraft mc){
        var server=mc.getSingleplayerServer();int t=++ticks;
        var dir=mc.gameDirectory.toPath().toAbsolutePath().normalize();
        if(server!=null){
            if(!dir.endsWith("stableLab"))throw new AssertionError();
            if(t==30)server.execute(()->{
                try{
                    var player=server.getPlayerList().getPlayers().getFirst();
                    server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"tp @s 1703 250 206 0 0");
                    server.setUsesAuthentication(false);
                    server.getConnection().startTcpServerListener(java.net.InetAddress.getByName("127.0.0.1"),27587);
                    System.out.println("STABLE LAN READY");
                }catch(Exception ex){throw new RuntimeException(ex);}
            });
            if(t%20==0)server.execute(()->{
                var players=server.getPlayerList().getPlayers();
                if(players.size()>1 && players.getLast().distanceToSqr(1700.5,250,206.5)>1)server.getCommands().performPrefixedCommand(players.getFirst().createCommandSourceStack(),"tp GalleryGuest 1700.5 250 206.5 0 0");
            });
            if(t==1500)mc.stop();return;
        }
        if(!dir.endsWith("galleryGuest"))throw new AssertionError();
        if(t==35)GalleryClient.send(LIST,NONE);
        if(t==65){
            System.out.println("STABLE LAN LIST "+GalleryClient.works.size());
                var w=GalleryClient.works.stream().filter(a->a.kind()==VIDEO).findFirst().orElseThrow();if(w.mine())throw new AssertionError("ownership");
            GalleryClient.send(GET,w.id());
        }
        if(t==100){
            var w=GalleryClient.works.stream().filter(a->a.kind()==PHOTO).findFirst().orElseThrow();
            GalleryClient.send(GET,w.id());
        }
        if(t==140){
            var frames=mc.level.getEntitiesOfClass(ItemFrame.class,mc.player.getBoundingBox().inflate(8));
            var frame=frames.stream().filter(f->WallPrint.lookup(f)!=null).findFirst();
            System.out.println("STABLE LAN wall="+frame.isPresent()+" media="+GalleryClient.status+" position="+mc.player.position());
            if(frame.isPresent())GalleryClient.send(REMOVE,frame.get().getUUID());
        }
        if(t==166){System.out.println("STABLE LAN "+GalleryClient.status);mc.stop();}
    }
}
