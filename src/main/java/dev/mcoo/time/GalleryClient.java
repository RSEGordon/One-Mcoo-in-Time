package dev.mcoo.time;

import dev.mcoo.time.share.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ItemFrame;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static dev.mcoo.time.share.MediaPacket.*;

public final class GalleryClient implements ClientModInitializer {
    record Work(UUID id,int kind,String author,boolean mine){}
    static final List<Work> works=new ArrayList<>();
    static String status="";
    private static final Map<UUID,Long> queried=new HashMap<>();
    private static Transfer upload,download;
    private static UUID requested;
    private static long lastQuery,lastChunk;
    private static long receiptDeadline;
    private static int flags=-1;
    private static int retries;
    private static Transfer directUpload,directDownload;
    private static UUID directId;
    private static long directDeadline;
    static boolean hanging(){return flags>=0 && (flags&HANGING)!=0;}
    static boolean printing(){return flags>=0 && (flags&PRINTING)!=0;}
    static boolean direct(){return flags>=0 && (flags&DIRECTING)!=0;}
    static boolean sharing(){return flags>=0 && (flags&SHARING)!=0;}
    static boolean online(){return Minecraft.getInstance().getConnection()!=null && ClientPlayNetworking.canSend(TYPE);}
    public void onInitializeClient(){
        ClientPlayNetworking.registerGlobalReceiver(TYPE,(packet,c)->receive(packet));
        ClientPlayConnectionEvents.DISCONNECT.register((connection,mc)->mc.execute(()->{
            upload=download=directUpload=directDownload=null;directId=null;directDeadline=0;requested=null;works.clear();queried.clear();status="";receiptDeadline=0;flags=-1;retries=0;WallPrint.clear();
        }));
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            RideRecorder.tick(mc);
            if(mc.player!=null && flags<0 && retries<3 && mc.player.tickCount%20==1 && online()){send(FLAGS,NONE);retries++;}
            if(upload!=null && online()){
                for(int i=0;i<2 && !upload.done();i++)ClientPlayNetworking.send(upload.next());
                if(upload.done()){upload=null;receiptDeadline=System.nanoTime()+12_000_000_000L;}
                else status="上传中  "+upload.progress()+"%";
            }
            if(directUpload!=null && directId!=null && online()){
                for(int i=0;i<2 && !directUpload.done();i++)ClientPlayNetworking.send(directUpload.next());
                if(directUpload.done()){directUpload=null;status="正在发送私人照片…";}
                else status="私人传输中  "+directUpload.progress()+"%";
            }
            if(receiptDeadline!=0 && System.nanoTime()>receiptDeadline){receiptDeadline=0;status="服务器响应超时，请检查后重试";}
            if(directId!=null && directDeadline!=0 && System.nanoTime()>directDeadline){directUpload=null;directId=null;directDeadline=0;status="私人传输超时";}
            if((download!=null || requested!=null) && System.nanoTime()-lastChunk>10_000_000_000L){download=null;requested=null;status="下载超时，请重试";}
        });
    }
    static boolean request(UUID id){
        if(!sharing() || !online()){status="本服未启用共享 · /omt status";return false;}
        if(download!=null || requested!=null){status="正在传输，请稍后重试";return false;}
        send(GET,id);return true;
    }
    static void send(int op,UUID id){
        if(!online()){status="本服未启用共享 · /omt status";return;}
        if(op==GET){if(download!=null || requested!=null)return;requested=id;lastChunk=System.nanoTime();status="正在请求作品…";}
        if(op==REMOVE)status="已请求取下共享画";
        ClientPlayNetworking.send(new MediaPacket(op,id));
    }
    static String upload(int op,UUID id,byte[] data){
        if(!online())return "本服未启用共享";
        if(op==PRINT?!printing():op==WALL?!hanging():!sharing())return "服务器已关闭此功能 · /omt status";
        if(upload!=null || receiptDeadline!=0)return "请等待上次上传完成";
        if(data.length>MAX)return "超过 16 MiB，请缩短片段";
        upload=new Transfer(op,id,data);return status="正在上传到本服…";
    }
    static String directOffer(String player,byte[] data){
        if(!direct() || !online())return "本服未启用私人传输 · /omt status";
        if(directUpload!=null || directId!=null)return "已有私人传输正在处理";
        if(data.length>MAX)return "超过 16 MiB，请缩短片段";
        directId=UUID.randomUUID();directUpload=new Transfer(MediaPacket.DIRECT_CHUNK,directId,data);
        directDeadline=System.nanoTime()+45_000_000_000L;
        ClientPlayNetworking.send(new MediaPacket(DIRECT_OFFER,directId,0,data.length,player.getBytes(StandardCharsets.UTF_8)));
        return status="正在请求对方接收…";
    }
    static void acceptDirect(UUID id){if(online())ClientPlayNetworking.send(new MediaPacket(DIRECT_ACCEPT,id));}
    static void declineDirect(UUID id){if(online())ClientPlayNetworking.send(new MediaPacket(DIRECT_DECLINE,id));}
    static void query(ItemFrame frame){
        var mc=Minecraft.getInstance();if(mc.player==null || requested!=null || download!=null || frame.distanceToSqr(mc.player)>95*95)return;
        long now=System.nanoTime();if(now<lastQuery || now<queried.getOrDefault(frame.getUUID(),0L) || !online())return;
        lastQuery=now+80_000_000L;
        if(queried.size()>1024)queried.clear();
        queried.put(frame.getUUID(),now+5_000_000_000L);send(QUERY,frame.getUUID());
    }
    private static void receive(MediaPacket p){
        switch(p.op()){
            case FLAGS -> {
                boolean wasSharing=sharing();
                flags=p.total()&15;
                if(!direct() && directId!=null){directUpload=null;directId=null;directDeadline=0;status="本服已关闭私人传输";}
                if(!hanging()){queried.clear();WallPrint.clear();}
                if(!sharing()){works.clear();requested=null;}
                if(upload!=null && !(upload.op==WALL?hanging():upload.op==PRINT?printing():sharing())){upload=null;status="服务器已关闭此功能";}
                if(download!=null && !(download.op==WALL?hanging():sharing()))download=null;
                var view=Viewfinder.active();if(view!=null){view.album.policyChanged();view.overlay.invalidate();}
                if(view!=null && view.album.showingShared() && sharing()!=wasSharing){
                    view.album.sharedChanged();if(sharing())send(LIST,NONE);
                }
            }
            case INVALIDATE -> {queried.remove(p.id());WallPrint.removeShared(p.id());}
            case NOTICE -> {
                receiptDeadline=0;
                status=new String(p.bytes(),StandardCharsets.UTF_8);RideRecorder.hint(status);
                if(p.id().equals(directId)){
                    if(status.equals("DIRECT_ACCEPTED"))status="对方已接受，开始发送";
                    else if(status.startsWith("对方已收到") || status.startsWith("对方拒绝") || status.startsWith("目标玩家")){directUpload=null;directId=null;directDeadline=0;}
                }
                if(upload!=null && (status.startsWith("上传忙") || status.startsWith("请靠近") || status.startsWith("服务器已关闭")))upload=null;
                var view=Viewfinder.active();
                if(sharing() && view!=null && view.album.showingShared())send(LIST,NONE);
            }
            case DIRECT_OFFER -> {
                String sender=new String(p.bytes(),StandardCharsets.UTF_8);
                var mc=Minecraft.getInstance();mc.setScreenAndShow(new DirectOfferScreen(p.id(),sender,p.total()));
            }
            case DIRECT_CHUNK -> {
                if(directDownload==null && p.offset()==0)directDownload=new Transfer(DIRECT_CHUNK,p.id(),new byte[p.total()]);
                directDownload=Transfer.receive(directDownload,p);if(directDownload==null)return;
                status="接收私人照片  "+directDownload.progress()+"%";
                if(directDownload.done()){
                    byte[] data=directDownload.data;UUID id=directDownload.id;directDownload=null;
                    Thread.startVirtualThread(()->{
                        try{var dir=MediaFolders.root().resolve("Inbox");Files.createDirectories(dir);Files.write(dir.resolve("private-"+id+".jpg"),data,StandardOpenOption.CREATE_NEW);Minecraft.getInstance().execute(()->status="私人照片已保存到 Inbox");}
                        catch(IOException e){Minecraft.getInstance().execute(()->status="私人照片保存失败");}
                    });
                    ClientPlayNetworking.send(new MediaPacket(DIRECT_DONE,id));
                }
            }
            case LIST -> {
                if(!sharing())return;
                works.clear();
                for(String line:new String(p.bytes(),StandardCharsets.UTF_8).split("\n")){
                    var a=line.split("\\|");if(a.length!=4)continue;
                    try{works.addFirst(new Work(UUID.fromString(a[0]),Integer.parseInt(a[1]),a[2],Boolean.parseBoolean(a[3])));}catch(IllegalArgumentException ignored){}
                }
                var view=Viewfinder.active();if(view!=null && view.album.open){view.album.sharedChanged();view.overlay.invalidate();}
            }
            case PHOTO,VIDEO,WALL -> {
                if(p.op()==WALL?!queried.containsKey(p.id()):!p.id().equals(requested))return;
                lastChunk=System.nanoTime();download=Transfer.receive(download,p);
                if(download==null)return;
                if(!download.done()){if(p.op()!=WALL)status="下载中  "+download.progress()+"%";return;}
                var file=download;download=null;
                if(file.op==WALL){WallPrint.receive(file.id,file.data);return;}
                requested=null;
                if(!GalleryServer.signature(file.data,file.op)){status="共享文件格式异常，请重试";return;}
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
                            if(mc.gui.screen() instanceof Viewfinder view && view.album.showingShared()){
                                view.album.sharedDownloaded(dest);view.overlay.invalidate();
                            }
                        });
                    }catch(java.io.IOException e){Minecraft.getInstance().execute(()->status="无法保存收到的文件");}
                });
            }
        }
    }
}
