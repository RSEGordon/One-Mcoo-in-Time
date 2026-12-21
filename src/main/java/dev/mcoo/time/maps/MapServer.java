package dev.mcoo.time.maps;

import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Shared by the integrated server and the standalone, server-only jar. */
public final class MapServer implements ModInitializer {
    public static final int SIDE=128;
    public record Print(int sequence,byte[] colors) implements CustomPacketPayload {
        public static final Type<Print> TYPE=new Type<>(Identifier.fromNamespaceAndPath("one_mcoo_in_time","print_v1"));
        static final StreamCodec<RegistryFriendlyByteBuf,Print> CODEC=StreamCodec.of(
                (buf,p)->{buf.writeInt(p.sequence);buf.writeByteArray(p.colors);},buf->new Print(buf.readInt(),buf.readByteArray(SIDE*SIDE)));
        public Type<Print> type(){return TYPE;}
    }
    public record Result(int sequence,int code) implements CustomPacketPayload {
        public static final Type<Result> TYPE=new Type<>(Identifier.fromNamespaceAndPath("one_mcoo_in_time","printed_v1"));
        static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC=StreamCodec.of(
                (buf,p)->buf.writeInt(p.sequence).writeInt(p.code),buf->new Result(buf.readInt(),buf.readInt()));
        public Type<Result> type(){return TYPE;}
        public String message(){return switch(code){
            case -1 -> "印图需要一张空地图";
            case -2 -> "背包已满，请空出一格";
            case -3 -> "请稍后再印 · 每两秒一张";
            case -4 -> "当前不能印图";
            default -> "地图画 #"+code+" 已放入背包";
        };}
    }
    private final Map<ServerPlayer,Integer> last=new WeakHashMap<>();
    @Override public void onInitialize(){
        PayloadTypeRegistry.serverboundPlay().register(Print.TYPE,Print.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Result.TYPE,Result.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Print.TYPE,(request,ctx)->{
            var player=ctx.player();
            if(!ServerPlayNetworking.canSend(player,Result.TYPE))return;
            ServerPlayNetworking.send(player,new Result(request.sequence,print(player,request.colors,ctx.server().getTickCount())));
        });
    }
    private int print(ServerPlayer player,byte[] pixels,int now){
        if(!player.isAlive() || player.isSpectator() || pixels.length!=SIDE*SIDE)return -4;
        Integer previous=last.get(player);
        if(previous!=null && now-previous<40)return -3;
        for(byte pixel:pixels)if(MapColor.getColorFromPackedId(pixel)==0)return -4;
        var inventory=player.getInventory();
        int slot=inventory.getFreeSlot(),blank=-1;
        if(!player.isCreative()){
            for(int i=0;i<net.minecraft.world.entity.player.Inventory.INVENTORY_SIZE;i++){
                var item=inventory.getItem(i);
                if(!item.is(Items.MAP))continue;
                blank=i;
                if(item.getCount()==1){slot=i;break;}
            }
            if(blank<0)return -1;
        }
        if(slot<0)return -2;
        var level=player.level();
        var data=MapItemSavedData.createFresh(0,0,(byte)0,false,false,level.dimension()).locked();
        System.arraycopy(pixels,0,data.colors,0,pixels.length);
        var id=level.getFreeMapId();
        level.setMapData(id,data);
        data.setDirty();
        var map=new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.MAP_ID,id);
        map.set(DataComponents.CUSTOM_NAME,Component.literal("相片 #"+id.id()));
        if(blank>=0 && blank!=slot)inventory.getItem(blank).shrink(1);
        inventory.setItem(slot,map);
        inventory.setChanged();
        last.put(player,now);
        return id.id();
    }
}
