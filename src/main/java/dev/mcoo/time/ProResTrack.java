package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** One encoded picture per capture. Fill missing CFR slots with compressed intra frames.
 * The temporary Matroska track is stream-copied into MOV, with optional game audio. */
final class ProResTrack {
    private final int fps;
    private final BlockingQueue<Long> slots=new LinkedBlockingQueue<>();
    private final CompletableFuture<Long> result=new CompletableFuture<>();

    ProResTrack(Process encoder,Path path,int width,int height,int fps){
        this.fps=fps;
        Thread.ofPlatform().name("One Mcoo ProRes packets").start(()->{
            try{result.complete(write(encoder.getInputStream(),path,width,height));}
            catch(Exception failure){result.completeExceptionally(failure);encoder.destroyForcibly();}
        });
    }
    void submit(long slot){slots.add(slot);}
    long finish(long end)throws Exception{
        slots.add(~end);
        return result.get(60,TimeUnit.SECONDS);
    }
    private long write(InputStream pipe,Path path,int w,int h)throws Exception{
        try(var in=new DataInputStream(new BufferedInputStream(pipe));
            var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))){
            header(out,w,h,fps);
            byte[] packet=new byte[0];int size=0;long written=0;
            while(true){
                int first=in.read();
                if(first<0)break;
                int length=(first<<24 | in.readUnsignedByte()<<16 | in.readUnsignedShort())-8;
                if(length<20 || length>0x0fffff00 || (long)length>8L*w*h+65536 || in.readInt()!=0x69637066)
                    throw new IOException("Invalid ProRes frame header");
                long slot=slots.remove();
                if(slot<written || slot-written>5L*fps || written==0 && slot!=0)throw new IOException("Invalid ProRes timeline");
                while(written<slot)block(out,packet,size,written++,fps);
                if(packet.length<length)packet=new byte[length+length/4];
                // V_PRORES stores the payload without the size and 'icpf' fields.
                in.readFully(packet,0,length);size=length;
                block(out,packet,size,written++,fps);
            }
            Long stop=slots.poll(5,TimeUnit.SECONDS);
            if(stop==null || stop>=0 || written==0 || ~stop-written>5L*fps)throw new IOException("Incomplete ProRes track");
            while(written<~stop)block(out,packet,size,written++,fps);
            return written;
        }
    }

    // Header elements are all shorter than 127 bytes, so a one-byte EBML size suffices.
    private static byte[] bytes(int value){
        int n=Math.max(1,4-Integer.numberOfLeadingZeros(value)/8);
        var b=new byte[n];
        for(int i=n-1;i>=0;i--){b[i]=(byte)value;value>>>=8;}
        return b;
    }
    private static byte[] tag(int id,byte[]... children){
        var data=new ByteArrayOutputStream();
        for(var child:children)data.writeBytes(child);
        if(data.size()>=127)throw new IllegalArgumentException("EBML header too long");
        var result=new ByteArrayOutputStream();
        result.writeBytes(bytes(id));result.write(0x80|data.size());result.writeBytes(data.toByteArray());
        return result.toByteArray();
    }
    private static byte[] tag(int id,String text){return tag(id,text.getBytes(StandardCharsets.US_ASCII));}
    private static byte[] tag(int id,int value){return tag(id,bytes(value));}
    private static void header(DataOutputStream out,int w,int h,int fps)throws IOException{
        out.write(tag(0x1a45dfa3,tag(0x4286,1),tag(0x42f7,1),tag(0x42f2,4),tag(0x42f3,8),
                tag(0x4282,"matroska"),tag(0x4287,4),tag(0x4285,2)));
        out.writeInt(0x18538067);out.writeLong(0x01ffffffffffffffL); // Segment, unknown size
        out.write(tag(0x1549a966,tag(0x4d80,"OMT"),tag(0x5741,"OMT"),tag(0x2ad7b1,1000))); // microseconds
        var video=tag(0xe0,tag(0xb0,w),tag(0xba,h));
        var entry=tag(0xae,tag(0xd7,1),tag(0x73c5,1),tag(0x83,1),tag(0x86,"V_PRORES"),
                tag(0x23e383,(1_000_000_000+fps/2)/fps),tag(0x63a2,"apch"),video);
        out.write(tag(0x1654ae6b,entry));
    }
    private static void block(DataOutputStream out,byte[] packet,int size,long index,int fps)throws IOException{
        out.writeInt(0x1f43b675);out.writeInt(0x10000000 | (size+19)); // Cluster
        out.writeShort(0xe788);out.writeLong((index*1_000_000L+fps/2)/fps);
        out.writeByte(0xa3);out.writeInt(0x10000000 | (size+4)); // SimpleBlock
        out.writeInt(0x81000080);out.write(packet,0,size);
    }
}
