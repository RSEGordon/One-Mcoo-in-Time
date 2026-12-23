package dev.mcoo.time.share;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.storage.LevelResource;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static dev.mcoo.time.share.MediaPacket.*;

public final class GalleryServer implements ModInitializer {
    private static final Map<UUID,Peer> peers=new HashMap<>();
    private static final Map<UUID,Direct> direct=new HashMap<>();
    private static final Map<UUID,Entry> library=new LinkedHashMap<>();
    private static Path root;
    private static final class Peer {
        Transfer in;
        Entry out;
        int offset;
        long last,upload,window;
        int requests;
    }
    private static final class Direct {
        final UUID id,sender,target;final int total;MediaPacket.Transfer receive;boolean accepted,complete;long expires;
        Direct(UUID id,UUID sender,UUID target,int total,long expires){this.id=id;this.sender=sender;this.target=target;this.total=total;this.expires=expires;}
    }
    private record Entry(UUID id,UUID owner,int kind,String author){
        Path path(){return root.resolve(id+"_"+owner+"_"+kind+"_"+author+".media");}
        boolean wall(){return kind==WALL;}
    }
    public void onInitialize(){
        GalleryPolicy.register();
        PayloadTypeRegistry.serverboundPlay().register(TYPE,CODEC);
        PayloadTypeRegistry.clientboundPlay().register(TYPE,CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(GalleryServer::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{peers.clear();direct.clear();library.clear();root=null;});
        ServerPlayConnectionEvents.DISCONNECT.register((listener,s)->s.execute(()->{peers.remove(listener.player.getUUID());direct.values().removeIf(d->d.sender.equals(listener.player.getUUID())||d.target.equals(listener.player.getUUID()));}));
        ServerTickEvents.END_SERVER_TICK.register(s->{
            for(var player:s.getPlayerList().getPlayers()){
                var peer=peers.get(player.getUUID());if(peer==null)continue;
                if(s.getTickCount()-peer.last>400)peer.in=null;
                if(peer.out!=null){
                    try{
                        Entry entry=peer.out;
                        if(library.get(entry.id)!=entry || !GalleryPolicy.enabled(entry.wall()?HANGING:SHARING)){peer.out=null;continue;}
                        try(var file=new RandomAccessFile(entry.path().toFile(),"r")){
                            int size=Math.toIntExact(file.length());
                            if(size>MAX || peer.offset>=size){peer.out=null;continue;}
                            file.seek(peer.offset);byte[] chunk=new byte[Math.min(CHUNK,size-peer.offset)];file.readFully(chunk);
                            ServerPlayNetworking.send(player,new MediaPacket(entry.kind,entry.id,peer.offset,size,chunk));
                            peer.offset+=chunk.length;
                            if(peer.offset==size)peer.out=null;
                        }
                    }catch(IOException | ArithmeticException ex){peer.out=null;text(player,NOTICE,"读取共享作品失败");}
                }
            }
            direct.values().removeIf(d->s.getTickCount()>d.expires || s.getPlayerList().getPlayer(d.sender)==null || s.getPlayerList().getPlayer(d.target)==null);
        });
        ServerPlayNetworking.registerGlobalReceiver(TYPE,(p,c)->handle(c.server(),c.player(),p));
    }
    private static void load(MinecraftServer server){
        library.clear();peers.clear();root=server.getWorldPath(LevelResource.ROOT).resolve("one_mcoo_gallery");
        GalleryPolicy.load(root);
        if(!Files.isDirectory(root))return;
        try(var paths=Files.list(root)){
            for(Path f:paths.filter(x->x.toString().endsWith(".media") && Files.isRegularFile(x,LinkOption.NOFOLLOW_LINKS)).sorted(Comparator.comparingLong(x->x.toFile().lastModified())).toList()){
                try{
                    String[] a=f.getFileName().toString().replaceFirst("\\.media$","").split("_",4);
                    if(a.length!=4)continue;
                    var e=new Entry(UUID.fromString(a[0]),UUID.fromString(a[1]),Integer.parseInt(a[2]),a[3]);
                    if(e.kind>=PHOTO && e.kind<=WALL && e.author.matches("[a-zA-Z0-9_]{1,32}"))library.put(e.id,e);
                }catch(IllegalArgumentException ignored){}
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static void text(ServerPlayer player,int op,String text){
        text(player,op,NONE,text);
    }
    private static void text(ServerPlayer player,int op,UUID id,String text){
        byte[] data=text.getBytes(StandardCharsets.UTF_8);
        ServerPlayNetworking.send(player,new MediaPacket(op,id,0,data.length,data));
    }
    private static boolean visible(ServerPlayer p,UUID id,boolean edit){
        if(!(p.level().getEntity(id) instanceof ItemFrame f) || !f.getItem().isEmpty())return false;
        if(!edit)return p.distanceToSqr(f)<96*96;
        return !p.isSpectator() && p.mayBuild() && p.distanceToSqr(f)<36 && p.hasLineOfSight(f) && p.mayInteract(p.level(),f.blockPosition());
    }
    private static void refresh(MinecraftServer s,UUID id){
        for(var player:s.getPlayerList().getPlayers())if(ServerPlayNetworking.canSend(player,TYPE))ServerPlayNetworking.send(player,new MediaPacket(INVALIDATE,id));
    }
    private static void flags(ServerPlayer p){
        if(ServerPlayNetworking.canSend(p,TYPE))ServerPlayNetworking.send(p,new MediaPacket(FLAGS,NONE,0,GalleryPolicy.flags,new byte[0]));
    }
    static void changed(MinecraftServer s){
        for(var p:s.getPlayerList().getPlayers())flags(p);
        for(var peer:peers.values())if(peer.in!=null && !GalleryPolicy.enabled(peer.in.op==WALL?HANGING:SHARING))peer.in=null;
        if(!GalleryPolicy.enabled(DIRECTING))direct.clear();
    }
    private static void handle(MinecraftServer s,ServerPlayer p,MediaPacket m){
        if(root==null || !ServerPlayNetworking.canSend(p,TYPE))return;
        var peer=peers.computeIfAbsent(p.getUUID(),ignored->new Peer());long now=s.getTickCount();
        if(now-peer.window>=20){peer.window=now;peer.requests=0;}
        if(++peer.requests>80)return;
        if(m.op()==FLAGS){flags(p);return;}
        int feature=switch(m.op()){
            case PRINT->PRINTING;case WALL,REMOVE,QUERY->HANGING;case GET,LIST,DELETE,PHOTO,VIDEO->SHARING;
            case DIRECT_OFFER,DIRECT_ACCEPT,DIRECT_DECLINE,DIRECT_CHUNK,DIRECT_DONE->DIRECTING;default->0;
        };
        if(!GalleryPolicy.enabled(feature)){
            if(m.op()!=QUERY && m.offset()==0)text(p,NOTICE,"服务器已关闭此功能 · /omt 查看");
            return;
        }
        var existing=library.get(m.id());
        try{
            switch(m.op()){
                case PRINT -> text(p,NOTICE,MapPrinter.message(MapPrinter.print(p,m.bytes(),s.getTickCount())));
                case LIST -> {
                    var list=new StringBuilder();
                    for(var e:library.values())if(!e.wall())list.append(e.id).append('|').append(e.kind).append('|').append(e.author).append('|').append(e.owner.equals(p.getUUID())).append('\n');
                    text(p,LIST,list.toString());
                }
                case GET,QUERY -> {
                    if(existing==null || existing.wall()!=(m.op()==QUERY) || existing.wall()&&!visible(p,m.id(),false))return;
                    if(peer.out!=null){if(m.op()==GET)text(p,NOTICE,"正在传输，请稍后重试");return;}
                    var path=existing.path();if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>MAX)return;
                    peer.out=existing;peer.offset=0;
                }
                case REMOVE,DELETE -> {
                    if(existing==null || existing.wall()!=(m.op()==REMOVE))return;
                    if(!existing.owner.equals(p.getUUID()) || existing.wall()&&!visible(p,m.id(),true)){text(p,NOTICE,existing.wall()?"仅发布者可移除，请靠近展示框":"只能删除自己发布的作品");return;}
                    Files.deleteIfExists(existing.path());library.remove(existing.id);
                    if(existing.wall())refresh(s,m.id());text(p,NOTICE,"已移除共享内容");
                }
                case PHOTO,VIDEO,WALL -> {
                    if(m.offset()==0){
                        if(peer.upload>now || peers.values().stream().filter(a->a.in!=null).count()>=6){text(p,NOTICE,"上传忙，请稍后重试");return;}
                        peer.upload=now+40;
                        if(m.op()==WALL && (!visible(p,m.id(),true)||existing!=null)){text(p,NOTICE,"请靠近未挂画的空展示框");return;}
                    }
                    peer.last=now;peer.in=Transfer.receive(peer.in,m);
                    if(peer.in==null || !peer.in.done())return;
                    var upload=peer.in;peer.in=null;
                    boolean wall=m.op()==WALL;
                    if(library.values().stream().filter(e->e.wall()==wall).count()>=GalleryPolicy.global(wall)
                            || library.values().stream().filter(e->e.wall()==wall && e.owner.equals(p.getUUID())).count()>=GalleryPolicy.perPlayer(wall)){text(p,NOTICE,"共享空间已满，请先移除旧作品");return;}
                    if(m.op()==WALL && (!visible(p,m.id(),true)||existing!=null))return;
                    if(m.op()!=WALL && !signature(upload.data,m.op())){text(p,NOTICE,"仅支持 JPEG 和 MP4");return;}
                    var entry=new Entry(m.op()==WALL?m.id():UUID.randomUUID(),p.getUUID(),m.op(),p.getGameProfile().name().replaceAll("[^a-zA-Z0-9_]","_"));
                    Files.createDirectories(root);var tmp=Files.createTempFile(root,"gallery-",".tmp");
                    try{Files.write(tmp,upload.data);Files.move(tmp,entry.path());}finally{Files.deleteIfExists(tmp);}
                    library.put(entry.id,entry);if(entry.wall())refresh(s,entry.id);
                    text(p,NOTICE,entry.wall()?"已挂画 · 本服可见":"已发布到本服共享相册");
                }
                case DIRECT_OFFER -> {
                    if(m.total()<1 || m.total()>MAX || m.bytes().length==0 || m.bytes().length>256)return;
                    String targetName=new String(m.bytes(),StandardCharsets.UTF_8).strip();
                    var target=s.getPlayerList().getPlayerByName(targetName);
                    if(target==null || target.getUUID().equals(p.getUUID())){text(p,NOTICE,m.id(),"目标玩家不在线或不能发送给自己");return;}
                    if(direct.values().stream().anyMatch(d->d.sender.equals(p.getUUID())||d.target.equals(target.getUUID()))){text(p,NOTICE,m.id(),"已有私人传输正在处理");return;}
                    var d=new Direct(m.id(),p.getUUID(),target.getUUID(),m.total(),s.getTickCount()+600);direct.put(d.id,d);
                    ServerPlayNetworking.send(target,new MediaPacket(DIRECT_OFFER,d.id,0,d.total,p.getGameProfile().name().getBytes(StandardCharsets.UTF_8)));
                    text(p,NOTICE,d.id,"已发送私人传输请求，等待对方确认");
                }
                case DIRECT_ACCEPT -> {
                    var d=direct.get(m.id());if(d==null||!d.target.equals(p.getUUID()))return;
                    d.accepted=true;d.expires=s.getTickCount()+1200;
                    var sender=s.getPlayerList().getPlayer(d.sender);if(sender!=null)text(sender,NOTICE,d.id,"DIRECT_ACCEPTED");
                }
                case DIRECT_DECLINE -> {
                    var d=direct.remove(m.id());if(d==null||!d.target.equals(p.getUUID()))return;
                    var sender=s.getPlayerList().getPlayer(d.sender);if(sender!=null)text(sender,NOTICE,d.id,"对方拒绝接收照片");
                }
                case DIRECT_CHUNK -> {
                    var d=direct.get(m.id());if(d==null||!d.accepted||d.complete||!d.sender.equals(p.getUUID())||m.total()!=d.total)return;
                    d.receive=MediaPacket.Transfer.receive(d.receive,m);if(d.receive==null)return;
                    var target=s.getPlayerList().getPlayer(d.target);if(target==null){direct.remove(d.id);return;}
                    ServerPlayNetworking.send(target,m);d.expires=s.getTickCount()+1200;
                    if(d.receive.done())d.complete=true;
                }
                case DIRECT_DONE -> {
                    var d=direct.remove(m.id());if(d==null||!d.target.equals(p.getUUID()))return;
                    var sender=s.getPlayerList().getPlayer(d.sender);if(sender!=null)text(sender,NOTICE,d.id,"对方已收到照片");
                }
            }
        }catch(IOException ex){text(p,NOTICE,"服务器无法读写作品");}
    }
    public static boolean signature(byte[] b,int kind){
        return b.length>=12 && (kind==PHOTO?b[0]==-1 && b[1]==-40 && b[2]==-1:b[4]=='f' && b[5]=='t' && b[6]=='y' && b[7]=='p');
    }
}
