package dev.mcoo.time;

import dev.mcoo.time.maps.MapServer;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.material.MapColor;
import static dev.mcoo.time.maps.MapServer.SIDE;

/** Only palette indices leave the client. Automatic printing is scoped to this connection. */
public final class PhotoMap implements ClientModInitializer {
    private static ClientPacketListener automatic;
    private static Consumer<String> pending;
    private static int sequence;
    @Override public void onInitializeClient(){
        ClientPlayNetworking.registerGlobalReceiver(MapServer.Result.TYPE,(result,ctx)->{
            if(result.sequence()==sequence)finish(result.message());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((connection,client)->{automatic=null;pending=null;});
    }
    static boolean available(){return Minecraft.getInstance().getConnection()!=null && ClientPlayNetworking.canSend(MapServer.Print.TYPE);}
    static ClientPacketListener automatic(){return automatic;}
    static void enable(boolean enabled){automatic=enabled && available()?Minecraft.getInstance().getConnection():null;}
    private static void finish(String message){
        var callback=pending;pending=null;
        if(callback!=null)callback.accept(message);
    }
    static void send(ClientPacketListener connection,BufferedImage image,Consumer<String> callback){
        var mc=Minecraft.getInstance();
        if(connection==null || connection!=mc.getConnection() || !available()){callback.accept("服务器未启用地图印相");return;}
        if(pending!=null){callback.accept("上一张地图还在印制");return;}
        pending=callback;int ticket=++sequence;
        CompletableFuture.supplyAsync(()->convert(image)).whenCompleteAsync((pixels,error)->{
            if(connection!=mc.getConnection() || ticket!=sequence || pending==null)return;
            if(error!=null || !available()){finish("印图失败，照片仍在本地");return;}
            ClientPlayNetworking.send(new MapServer.Print(ticket,pixels));
            CompletableFuture.delayedExecutor(10,TimeUnit.SECONDS,mc).execute(()->{
                if(ticket==sequence && pending!=null)finish("未收到印图结果，请检查背包");
            });
        },mc);
    }
    // Area-average the photo before dithering to avoid losing narrow details in large captures.
    static byte[] convert(BufferedImage image){
        int w=image.getWidth(),h=image.getHeight();
        double scale=(SIDE-4.)/Math.max(w,h);
        int width=Math.max(1,(int)Math.round(w*scale)),height=Math.max(1,(int)Math.round(h*scale));
        var paper=new BufferedImage(SIDE,SIDE,BufferedImage.TYPE_INT_RGB);
        var g=paper.createGraphics();
        try{
            g.setColor(Color.WHITE);g.fillRect(0,0,SIDE,SIDE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(image.getScaledInstance(width,height,java.awt.Image.SCALE_AREA_AVERAGING),
                    (SIDE-width)/2,(SIDE-height)/2,null);
        }finally{g.dispose();}
        int[] palette=new int[256];
        for(int i=4;i<256;i++)palette[i]=MapColor.getColorFromPackedId(i);
        byte[] out=new byte[SIDE*SIDE];
        float[][] error=new float[3][(SIDE+2)*(SIDE+1)];
        for(int y=0;y<SIDE;y++)for(int x=0;x<SIDE;x++){
            int slot=y*(SIDE+2)+x+1,p=paper.getRGB(x,y);
            int r=channel(p>>16,error[0][slot]),b=channel(p,error[2][slot]),green=channel(p>>8,error[1][slot]);
            int best=0,distance=Integer.MAX_VALUE;
            for(int i=4;i<256;i++){
                int color=palette[i];if(color==0)continue;
                int dr=r-(color>>16&255),dg=green-(color>>8&255),db=b-(color&255);
                int d=3*dr*dr+5*dg*dg+2*db*db;
                if(d<distance){best=i;distance=d;if(d==0)break;}
            }
            out[y*SIDE+x]=(byte)best;
            int c=palette[best];
            spread(error[0],slot,r-(c>>16&255));spread(error[1],slot,green-(c>>8&255));spread(error[2],slot,b-(c&255));
        }
        return out;
    }
    private static int channel(int value,float delta){return Math.clamp(Math.round((value&255)+delta),0,255);}
    private static void spread(float[] e,int i,int delta){
        e[i+1]+=delta*7/16f;e[i+SIDE+1]+=delta*3/16f;e[i+SIDE+2]+=delta*5/16f;e[i+SIDE+3]+=delta/16f;
    }
}
