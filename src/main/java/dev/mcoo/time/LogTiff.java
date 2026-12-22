package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.awt.image.*;
import java.awt.color.ColorSpace;
import javax.imageio.ImageIO;

final class LogTiff {
    static void write(Path path,int w,int h,float[] rgb,CameraCurve curve,float warmth,float tint)throws IOException{
        var raster=Raster.createInterleavedRaster(DataBuffer.TYPE_USHORT,w,h,3,null);
        var data=((DataBufferUShort)raster.getDataBuffer()).getData();
        var model=new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_sRGB),false,false,java.awt.Transparency.OPAQUE,DataBuffer.TYPE_USHORT);
        float red=(float)Math.pow(2,warmth),green=(float)Math.pow(2,-tint);
        byte[] sample=new byte[6];int dst=0;
        for(int y=h-1;y>=0;y--)for(int i=y*w*3;i<(y+1)*w*3;i+=3){
            curve.encode(rgb[i]*red,rgb[i+1]*green,rgb[i+2]/red,sample,0);
            for(int c=0;c<6;c+=2)data[dst++]=(short)((sample[c]&255)|(sample[c+1]<<8));
        }
        try(var out=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW)){
            if(!ImageIO.write(new BufferedImage(model,raster,false,null),"tif",out))throw new IOException("TIFF encoder missing");
        }
    }
}
