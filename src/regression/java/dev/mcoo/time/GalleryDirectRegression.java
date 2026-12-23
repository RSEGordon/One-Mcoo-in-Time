package dev.mcoo.time;

import dev.mcoo.time.share.MediaPacket;
import java.util.Arrays;
import java.util.UUID;

/** Local protocol-level verification for the server-relayed private photo channel. */
final class GalleryDirectRegression {
    static void run(){
        UUID id=UUID.randomUUID();byte[] source=new byte[MediaPacket.CHUNK*3+137];
        for(int i=0;i<source.length;i++)source[i]=(byte)(i*31+7);
        var sender=new MediaPacket.Transfer(MediaPacket.DIRECT_CHUNK,id,source);MediaPacket.Transfer receiver=null;int chunks=0;
        while(!sender.done()){receiver=MediaPacket.Transfer.receive(receiver,sender.next());check(receiver!=null,"direct ordered chunk");chunks++;}
        check(receiver.done() && Arrays.equals(source,receiver.data),"direct reconstructed bytes");
        check(chunks==4,"direct chunk count");
        check(MediaPacket.Transfer.receive(null,new MediaPacket(MediaPacket.DIRECT_CHUNK,id,1,source.length,new byte[]{1}))==null,"direct rejects offset gap");
        check(MediaPacket.Transfer.receive(new MediaPacket.Transfer(MediaPacket.DIRECT_CHUNK,id,source),new MediaPacket(MediaPacket.DIRECT_CHUNK,UUID.randomUUID(),0,source.length,new byte[]{1}))==null,"direct rejects wrong id");
        check(MediaPacket.Transfer.receive(null,new MediaPacket(MediaPacket.DIRECT_CHUNK,id,0,MediaPacket.MAX+1,new byte[]{1}))==null,"direct rejects oversize");
        check(MediaPacket.DIRECT_OFFER!=MediaPacket.DIRECT_CHUNK && MediaPacket.DIRECT_ACCEPT!=MediaPacket.DIRECT_DECLINE,"direct op ids");
        System.out.println("Private direct transfer protocol passed: "+chunks+" chunks, "+source.length+" bytes");
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
