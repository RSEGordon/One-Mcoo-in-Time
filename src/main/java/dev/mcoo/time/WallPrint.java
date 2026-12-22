package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** Separate local and server textures, keyed by frame UUID. Never changes server items. */
public final class WallPrint {
    private static final Map<UUID,Identifier> prints=new HashMap<>();
    private static final Map<UUID,Identifier> shared=new LinkedHashMap<>();
    private static UUID confirmFrame;
    private static long confirmUntil;
    private static java.lang.ref.WeakReference<BufferedImage> confirmImage=new java.lang.ref.WeakReference<>(null);
    private static boolean confirmRemoval;
    static void clear(){
        var textures=Minecraft.getInstance().getTextureManager();
        prints.values().forEach(textures::release);shared.values().forEach(textures::release);
        prints.clear();shared.clear();
        confirmFrame=null;confirmImage.clear();
    }
    static void removeShared(UUID id){var old=shared.remove(id);if(old!=null)Minecraft.getInstance().getTextureManager().release(old);}
    static void receive(UUID id,byte[] rgb){
        int side=dev.mcoo.time.share.MediaPacket.SIDE;
        var image=new BufferedImage(side,side,BufferedImage.TYPE_INT_RGB);
        for(int i=0,j=0;i<side*side;i++,j+=3)image.setRGB(i%side,i/side,((rgb[j]&255)<<16)|((rgb[j+1]&255)<<8)|(rgb[j+2]&255));
        removeShared(id);if(shared.size()>=96)removeShared(shared.keySet().iterator().next());
        shared.put(id,register(image,"server/"+id));
    }
    public static Identifier lookup(ItemFrame frame){
        if(!frame.getItem().isEmpty())return null;
        var id=frame.getUUID();if(!shared.containsKey(id))GalleryClient.query(frame);
        return shared.getOrDefault(id,prints.get(id));
    }
    private static ItemFrame target(Minecraft mc){
        var camera=mc.gameRenderer.mainCamera();
        var eye=camera.position();
        var forward=camera.rotation().transform(new org.joml.Vector3f(0,0,-1));
        var end=eye.add(new Vec3(forward).scale(4));
        var limit=mc.level.clip(new ClipContext(eye,end,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player)).getLocation();
        ItemFrame nearest=null;
        for(var frame:mc.level.getEntitiesOfClass(ItemFrame.class,mc.player.getBoundingBox().inflate(5))){
            var hit=frame.getBoundingBox().clip(eye,limit);
            if(hit.isPresent()){nearest=frame;limit=hit.get();}
        }
        return nearest;
    }
    static String toggle(BufferedImage photo,boolean publish){
        var mc=Minecraft.getInstance();
        var frame=target(mc);
        if(frame==null || !frame.getItem().isEmpty())
            return "请对准空物品展示框";
        if(publish){
            if(!GalleryClient.online())return "本服未安装共享组件 · F6 可本地挂画";
            boolean removal=shared.containsKey(frame.getUUID());
            if(!frame.getUUID().equals(confirmFrame) || confirmImage.get()!=photo || removal!=confirmRemoval || System.nanoTime()>confirmUntil){
                confirmFrame=frame.getUUID();confirmImage=new java.lang.ref.WeakReference<>(photo);confirmRemoval=removal;confirmUntil=System.nanoTime()+5_000_000_000L;
                return removal?"再按 F9 确认从服务器取下这幅画":"再按 F9 确认挂画 · 将保存在服务器，其他玩家可见";
            }
            confirmFrame=null;confirmImage.clear();
            if(removal){
                GalleryClient.send(dev.mcoo.time.share.MediaPacket.REMOVE,frame.getUUID());return "已请求取下共享画";
            }
            int side=dev.mcoo.time.share.MediaPacket.SIDE;
            var image=PrintMount.current().render(photo,side);byte[] rgb=new byte[side*side*3];int j=0;
            for(int pixel:image.getRGB(0,0,side,side,null,0,side)){
                rgb[j++]=(byte)(pixel>>16);rgb[j++]=(byte)(pixel>>8);rgb[j++]=(byte)pixel;
            }
            return GalleryClient.upload(dev.mcoo.time.share.MediaPacket.WALL,frame.getUUID(),rgb);
        }
        if(shared.containsKey(frame.getUUID()))return "共享画 · F9 申请取下";
        var old=prints.remove(frame.getUUID());
        if(old!=null){mc.getTextureManager().release(old);return "已取下照片";}
        if(prints.size()>=32)return "本次游戏已挂满 32 张，请先取下一张";
        prints.put(frame.getUUID(),register(PrintMount.current().render(photo,512),"wall/"+frame.getUUID()));
        return "已挂上照片 · 本次游戏本地可见";
    }
    private static Identifier register(BufferedImage paper,String name){
        var mc=Minecraft.getInstance();int side=paper.getWidth();
        var id=Identifier.fromNamespaceAndPath("one_mcoo_in_time",name);
        var tex=new DynamicTexture("One Mcoo print",side,side,true);
        var dst=tex.getPixels().getPixelBytes().order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
        for(int p:paper.getRGB(0,0,side,side,null,0,side))dst.put((p&0xff00ff00)|(p&255)<<16|(p>>16&255));
        mc.getTextureManager().register(id,tex);tex.upload();return id;
    }
}
