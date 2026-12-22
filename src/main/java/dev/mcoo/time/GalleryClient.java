package dev.mcoo.time;

import dev.mcoo.time.share.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ItemFrame;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static dev.mcoo.time.share.MediaPacket.*;

public final class GalleryClient implements ClientModInitializer {
    record Work(UUID id,int kind,String author,boolean mine){}
    static final List<Work> works=new ArrayList<>();
    static String status="";
    private static final Map<UUID,Long> queried=new HashMap<>();
    private static Transfer upload,download;
    private static UUID requested;
    private static long lastQuery,lastChunk;
    static boolean online(){return Minecraft.getInstance().getConnection()!=null && ClientPlayNetworking.canSend(TYPE);}
    public void onInitializeClient(){
        ClientPlayNetworking.registerGlobalReceiver(TYPE,(packet,c)->receive(packet));
        ClientPlayConnectionEvents.DISCONNECT.register((connection,mc)->mc.execute(()->{
            upload=download=null;requested=null;works.clear();queried.clear();status="";WallPrint.clear();
        }));
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            RideRecorder.tick(mc);
            if(upload!=null && online()){
                for(int i=0;i<2 && !upload.done();i++)ClientPlayNetworking.send(upload.next());
                if(upload.done())upload=null;
                else status="上传中  "+upload.progress()+"%";
            }
            if((download!=null || requested!=null) && System.nanoTime()-lastChunk>10_000_000_000L){download=null;requested=null;status="下载超时，请重试";}
        });
    }
    static void send(int op,UUID id){
        if(!online()){status="本服未启用共享";return;}
        if(op==GET){if(download!=null || requested!=null)return;requested=id;lastChunk=System.nanoTime();status="正在请求作品…";}
        ClientPlayNetworking.send(new MediaPacket(op,id));
    }
    static String upload(int op,UUID id,byte[] data){
        if(!online())return "本服未启用共享";
        if(upload!=null)return "请等待上次上传完成";
        if(data.length>MAX)return "超过 16 MiB，请缩短片段";
        upload=new Transfer(op,id,data);return status="正在上传到本服…";
    }
    static void query(ItemFrame frame){
        var mc=Minecraft.getInstance();if(mc.player==null || requested!=null || download!=null || frame.distanceToSqr(mc.player)>95*95)return;
        long now=System.nanoTime();if(now<lastQuery || now<queried.getOrDefault(frame.getUUID(),0L) || !online())return;
        lastQuery=now+80_000_000L;
        if(queried.size()>1024)queried.clear();
        queried.put(frame.getUUID(),now+5_000_000_000L);send(QUERY,frame.getUUID());
    }
    private static void receive(MediaPacket p){
        switch(p.op()){
            case INVALIDATE -> {queried.remove(p.id());WallPrint.removeShared(p.id());}
            case NOTICE -> {
                status=new String(p.bytes(),StandardCharsets.UTF_8);RideRecorder.hint(status);
                if(Minecraft.getInstance().gui.screen() instanceof MediaConsole)send(LIST,NONE);
            }
            case LIST -> {
                works.clear();
                for(String line:new String(p.bytes(),StandardCharsets.UTF_8).split("\n")){
                    var a=line.split("\\|");if(a.length!=4)continue;
                    try{works.addFirst(new Work(UUID.fromString(a[0]),Integer.parseInt(a[1]),a[2],Boolean.parseBoolean(a[3])));}catch(IllegalArgumentException ignored){}
                }
            }
            case PHOTO,VIDEO,WALL -> {
                if(p.op()==WALL?!queried.containsKey(p.id()):!p.id().equals(requested))return;
                lastChunk=System.nanoTime();download=Transfer.receive(download,p);
                if(download==null)return;
                if(!download.done()){if(p.op()!=WALL)status="下载中  "+download.progress()+"%";return;}
                var file=download;download=null;
                if(file.op==WALL){WallPrint.receive(file.id,file.data);return;}
                requested=null;
                if(!GalleryServer.signature(file.data,file.op))return;
                var dir=MediaFolders.root().resolve("Inbox");
                var dest=dir.resolve(file.id+(file.op==PHOTO?".jpg":".mp4"));
                var connection=Minecraft.getInstance().getConnection();
                Thread.startVirtualThread(()->{
                    try{
                        Files.createDirectories(dir);
                        if(!Files.exists(dest))Files.write(dest,file.data,StandardOpenOption.CREATE_NEW);
                        Minecraft.getInstance().execute(()->{
                            var mc=Minecraft.getInstance();if(mc.getConnection()!=connection)return;
                            status="已保存至 Inbox";
                            if(mc.gui.screen() instanceof MediaConsole desk)desk.select(dest);
                        });
                    }catch(java.io.IOException e){Minecraft.getInstance().execute(()->status="无法保存收到的文件");}
                });
            }
        }
    }
}
