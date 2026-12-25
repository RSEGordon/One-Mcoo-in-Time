package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.util.zip.CRC32C;

/** A checkpoint is written only after both density and preview have closed. */
final class FilmCheckpoint {
    private static String fingerprint(Path source,Path out)throws IOException{
        var crc=new CRC32C();
        byte[] block=new byte[65536];
        StringBuilder key=new StringBuilder();
        Path original=out.resolveSibling(out.getFileName().toString().replace(".png",".omtneg"));
        for(Path file:new Path[]{source,out,original,Path.of(out+".holes")}){
            if(file.toString().endsWith(".holes") && !Files.exists(file))continue;
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Missing frame file");
            crc.reset();
            try(var in=Files.newInputStream(file)){
                int n;
                while((n=in.read(block))!=-1)crc.update(block,0,n);
            }
            key.append(Files.size(file)).append("/").append(crc.getValue()).append(" ");
        }
        return key.toString();
    }
    static boolean valid(Path receipt,Path source,Path out){
        try{
            return Files.isRegularFile(receipt,LinkOption.NOFOLLOW_LINKS) && Files.size(receipt)<256
                    && Files.readString(receipt).equals(fingerprint(source,out));
        }catch(IOException e){return false;}
    }
    static void commit(Path receipt,Path source,Path out)throws IOException{
        Files.writeString(receipt,fingerprint(source,out),StandardOpenOption.CREATE_NEW);
    }
}
