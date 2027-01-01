package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.io.*;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/** Immutable shutter metadata, copied before dispatch to the writer. */
record Shot(LocalDateTime time,float mm,float aperture,double seconds,int iso,int thirds,int kelvin,boolean awb,String lens,String medium,boolean flashed,String hdrInput) {
    static Shot from(Viewfinder v,LocalDateTime time,TimedDrive.Run job,boolean hdr) {
        double seconds=v.shutter()>0?1/v.shutter():job==null?0:(job.previous-job.opened)*1e-9;
        int bias=job!=null && job.stack==TimedDrive.Stack.EXPOSURE?3*job.offsetEV():0;
        return new Shot(time,v.mm(),v.aperture(),seconds,v.iso(),v.session.thirds+bias,v.kelvin(),v.awb(),
                v.kit.phone?"Phone Camera":v.kit.body==CameraKit.Body.INSTANT?"Fixed 65mm":switch(v.kit.lens){case PIPE->"CAYE 1250mm F36";case PANCAKE->"SONY 9-1200mm F0.95 Pancake";case PURPLE->"Sony FE 50mm F1.8 Purple";default->v.kit.lens.name;},
                (v.kit.stock()==null?"":"  "+v.kit.stock().name+(v.kit.body==CameraKit.Body.FILM?"  "+v.kit.gate.title.replace('×','x').replace("标准","36x24"):""))
                +(v.session.timing.nd==0?"":v.session.timing.nd==TimedDrive.AUTO_ND?"  ND AUTO":"  ND -"+v.session.timing.nd+"EV")
                +(v.pass.flashed?"  FLASH "+v.flash.unit.name()+" "+v.flash.power()+" "+v.flash.gel.name()+" "+v.flash.head()+"mm":""),v.pass.flashed,hdr?IrisReplay.inputNote(v.calibration()):"");
    }
    String caption() {
        String speed=seconds<=.25?"1/"+Math.round(1/seconds):String.format(Locale.ROOT,"%.2fs",seconds);
        return String.format(Locale.ROOT,"%.1fmm  F%s  %s  ISO %d  %+.1f EV  %dK",mm,aperture,speed,iso,thirds/3.,kelvin)+medium;
    }
    void print(BufferedImage image,String ext,OutputStream stream) throws IOException {
        if(ext.equals("tif")){
            if(!ImageIO.write(image,ext,stream))throw new IOException("TIFF encoder missing");
            return;
        }
        encode(image,ext,stream,Dng.metadata(this));
    }
    static void encode(BufferedImage image,String ext,OutputStream stream,byte[] meta)throws IOException{
        ByteArrayOutputStream encoded=new ByteArrayOutputStream();
        if(!ImageIO.write(image,ext,encoded))throw new IOException("Encoder unavailable: "+ext);
        byte[] data=encoded.toByteArray();
        var out=new DataOutputStream(stream);
        if(ext.equals("jpg")) {
            out.write(data,0,2);out.writeShort(0xffe1);out.writeShort(meta.length+8);
            out.writeBytes("Exif\0\0");out.write(meta);out.write(data,2,data.length-2);
        } else {
            // Insert eXIf after IHDR, before the first IDAT.
            out.write(data,0,33);out.writeInt(meta.length);out.writeBytes("eXIf");out.write(meta);
            CRC32 crc=new CRC32();crc.update(new byte[]{'e','X','I','f'});crc.update(meta);
            out.writeInt((int)crc.getValue());out.write(data,33,data.length-33);
        }
    }
}
