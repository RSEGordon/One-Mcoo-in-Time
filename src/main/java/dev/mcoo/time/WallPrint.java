package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** Local gallery, keyed by frame rather than position. Never changes server items. */
public final class WallPrint {
    private static final Map<UUID,Identifier> prints=new HashMap<>();
    public static Identifier lookup(ItemFrame frame){
        return frame.getItem().isEmpty()?prints.get(frame.getUUID()):null;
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
    static String toggle(BufferedImage photo){
        var mc=Minecraft.getInstance();
        var frame=target(mc);
        if(frame==null || !frame.getItem().isEmpty())
            return "请对准空物品展示框";
        var old=prints.remove(frame.getUUID());
        if(old!=null){mc.getTextureManager().release(old);return "已取下照片";}
        if(prints.size()>=32)return "本次游戏已挂满 32 张，请先取下一张";
        var id=Identifier.fromNamespaceAndPath("one_mcoo_in_time","wall/"+frame.getUUID());
        int side=512;
        var paper=new BufferedImage(side,side,BufferedImage.TYPE_INT_RGB);
        var g=paper.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,side,side);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double scale=(side-20.)/Math.max(photo.getWidth(),photo.getHeight());
        int w=Math.max(1,(int)(photo.getWidth()*scale)),h=Math.max(1,(int)(photo.getHeight()*scale));
        g.drawImage(photo,(side-w)/2,(side-h)/2,w,h,null);g.dispose();
        var tex=new DynamicTexture("One Mcoo print",side,side,true);
        var dst=tex.getPixels().getPixelBytes().order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
        for(int p:paper.getRGB(0,0,side,side,null,0,side))dst.put((p&0xff00ff00)|(p&255)<<16|(p>>16&255));
        mc.getTextureManager().register(id,tex);tex.upload();prints.put(frame.getUUID(),id);
        return "已挂上照片 · 本次游戏本地可见";
    }
}
