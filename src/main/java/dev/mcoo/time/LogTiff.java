package dev.mcoo.time;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.imageio.plugins.tiff.TIFFDirectory;

/** RGB code values in a 16-bit container, without a display ICC profile or a YCbCr conversion. */
final class LogTiff {
    private static final String PREFIX="OMT Code1023 ";
    static void write(Path path,int w,int h,float[] rgb,CameraCurve curve,float warmth,float tint,String input)throws IOException{
        if(w<=0 || h<=0 || 3L*w*h!=rgb.length)throw new IllegalArgumentException();
        float red=(float)Math.pow(2,warmth),green=(float)Math.pow(2,-tint);
        float[] sample=new float[3];
        var row=ByteBuffer.allocate(w*6).order(ByteOrder.LITTLE_ENDIAN);
        try(var out=new BufferedOutputStream(Files.newOutputStream(path,StandardOpenOption.CREATE_NEW))){
            out.write(Dng.logHeader(w,h,PREFIX+curve.id+" "+curve.label()+" "+input));
            for(int y=h-1;y>=0;y--){
                row.clear();
                for(int i=y*w*3;i<(y+1)*w*3;i+=3){
                    curve.transform(rgb[i]*red,rgb[i+1]*green,rgb[i+2]/red,sample,0);
                    for(float v:sample)row.putShort((short)Math.round((64+876*v)*(65535./1023)));
                }
                out.write(row.array());
            }
        }
    }
    static String profile(Path path)throws IOException{
        try(var input=ImageIO.createImageInputStream(path.toFile())){
            var reader=ImageIO.getImageReadersByFormatName("TIFF").next();
            try{
                reader.setInput(input);
                var field=TIFFDirectory.createFromMetadata(reader.getImageMetadata(0)).getTIFFField(270);
                if(field==null)return "";
                String text=field.getAsString(0);
                return text.startsWith(PREFIX)?text.substring(PREFIX.length()).split(" ",2)[0]:"";
            }finally{reader.dispose();}
        }
    }
}
