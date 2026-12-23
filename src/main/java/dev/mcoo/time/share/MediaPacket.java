package dev.mcoo.time.share;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.*;

/** No client-supplied filenames. Frame images are fixed size RGB, not compressed media. */
public record MediaPacket(int op,UUID id,int offset,int total,byte[] bytes) implements CustomPacketPayload {
    public static final int LIST=1,GET=2,PHOTO=3,VIDEO=4,WALL=5,QUERY=6,REMOVE=7,NOTICE=8,INVALIDATE=9,DELETE=10,PRINT=11,FLAGS=12;
    public static final int DIRECT_OFFER=13,DIRECT_ACCEPT=14,DIRECT_DECLINE=15,DIRECT_CHUNK=16,DIRECT_DONE=17;
    public static final int SHARING=1,HANGING=2,PRINTING=4,DIRECTING=8;
    public static final int SIDE=256,RGB=SIDE*SIDE*3,CHUNK=24576,MAX=16*1024*1024;
    public static final UUID NONE=new UUID(0,0);
    public static final Type<MediaPacket> TYPE=new Type<>(Identifier.fromNamespaceAndPath("one_mcoo_in_time","gallery_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf,MediaPacket> CODEC=StreamCodec.ofMember(MediaPacket::write,MediaPacket::new);
    public Type<MediaPacket> type(){return TYPE;}
    public MediaPacket(int op,UUID id){this(op,id,0,0,new byte[0]);}
    private MediaPacket(RegistryFriendlyByteBuf b){this(b.readUnsignedByte(),b.readUUID(),b.readInt(),b.readInt(),b.readByteArray(CHUNK));}
    private void write(RegistryFriendlyByteBuf b){b.writeByte(op);b.writeUUID(id);b.writeInt(offset);b.writeInt(total);b.writeByteArray(bytes);}
    public static final class Transfer {
        public final int op;
        public final UUID id;
        public final byte[] data;
        private int cursor;
        public Transfer(int op,UUID id,byte[] data){this.op=op;this.id=id;this.data=data;}
        public boolean done(){return cursor==data.length;}
        public int progress(){return cursor*100/data.length;}
        public MediaPacket next(){
            int start=cursor;cursor=Math.min(data.length,start+CHUNK);
            return new MediaPacket(op,id,start,data.length,Arrays.copyOfRange(data,start,cursor));
        }
        public static Transfer receive(Transfer t,MediaPacket p){
            if(p.total<1 || p.total>MAX || p.op==WALL && p.total!=RGB || p.bytes.length==0)return null;
            if(t==null && p.offset==0)t=new Transfer(p.op,p.id,new byte[p.total]);
            if(t==null || t.op!=p.op || !t.id.equals(p.id) || t.data.length!=p.total || t.cursor!=p.offset || p.bytes.length>p.total-t.cursor)return null;
            System.arraycopy(p.bytes,0,t.data,t.cursor,p.bytes.length);t.cursor+=p.bytes.length;return t;
        }
    }
}
