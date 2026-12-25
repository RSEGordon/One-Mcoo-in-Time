package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.awt.image.*;
import java.awt.color.ColorSpace;
import java.awt.Transparency;
import java.util.zip.*;
import javax.imageio.ImageIO;

/** Developed, signed relative optical density [-4,4] and surviving coverage.
 * Stored independently of the display PNG. No latent exposure survives here. */
final class FilmLab {
    private static final int MAGIC=0x4f444e01;
    record Scan(int thirds,int warmth,int tint,int dmax) {
        Scan(int thirds,int warmth,int tint){this(thirds,warmth,tint,0);}
        Scan nextLimit(){return new Scan(thirds,warmth,tint,switch(dmax){case 0->24;case 24->32;case 32->40;default->0;});}
        static final Scan STANDARD=new Scan(0,0,0);
        String label(){return "扫描 EV "+thirds+"/3    Dmax "+(dmax==0?"∞":dmax/10.)+"    暖 "+warmth+"    色调 "+tint;}
    }
    static Path master(Path base){return Path.of(base+".omtneg");}
    static boolean exists(Path base){return Files.isRegularFile(master(base),LinkOption.NOFOLLOW_LINKS);}
    static void space(Path dir,long bytes)throws IOException{
        long free=Files.getFileStore(dir).getUsableSpace();
        if(free>0 && free<bytes+16_777_216L)throw new IOException("Insufficient disk space");
    }
    static int[][] table(boolean negative,boolean mono,boolean physical,Scan settings){
        return table(negative,mono,physical,settings,null);
    }
    static int[][] table(boolean negative,boolean mono,boolean physical,Scan settings,Stock stock){
        return densityTable(negative,physical,settings,(stock!=null?stock:mono?Stock.MONO:Stock.NEG).negativeBase());
    }
    private static int[][] densityTable(boolean negative,boolean physical,Scan settings,Stock.Base base){
        int[][] lut=new int[3][65536];
        for(int c=0;c<3;c++){
            double mask=base.transmission(c);
            double gain=Math.pow(2,settings.thirds/3.0+(c==1?-settings.tint:settings.warmth*(1-c))*.05);
            for(int n=0;n<65536;n++){
                double density=n*(8./65535)-4;
                if(!physical && settings.dmax>0){
                    // Bound the sampled transmittance before the positive scan curve.
                    double limit=settings.dmax*.1;
                    density=negative?Math.min(density,limit-.78):Math.max(density,-limit);
                }
                double value;
                if(physical && negative)value=mask*Math.pow(10,-Math.max(0,density+.78));
                else if(negative){
                    double light=gain*(.18/.82)*Math.pow(10,1.65*density);
                    value=light/(1+light);
                }else value=.18*gain*Math.pow(10,density);
                lut[c][n]=(int)Math.round(65535*Math.pow(Math.min(1,value),1/2.2));
            }
        }
        return lut;
    }
    static BufferedImage image(int w,int h,boolean deep){
        if(!deep)return new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var cm=new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_sRGB),false,false,
                Transparency.OPAQUE,DataBuffer.TYPE_USHORT);
        return new BufferedImage(cm,cm.createCompatibleWritableRaster(w,h),false,null);
    }
    static DataOutputStream compressed(OutputStream target){
        // Keep the legacy zlib wire format, but spend less time searching noisy grain.
        var zip=new DeflaterOutputStream(target){
            {def.setLevel(Deflater.BEST_SPEED);}
        };
        return new DataOutputStream(new BufferedOutputStream(zip,65536));
    }
    static void writeBlock(DataOutputStream out,short[] data,int first,int length,java.nio.ByteBuffer buffer)throws IOException{
        buffer.asShortBuffer().put(data,first,length);
        out.write(buffer.array(),0,length*2);
    }
    static BufferedImage read(Path base,Scan scan,boolean physical,boolean deep)throws IOException{
        try(var in=new DataInputStream(new BufferedInputStream(new InflaterInputStream(
                new BufferedInputStream(Files.newInputStream(master(base)))),65536))){
            if(in.readInt()!=MAGIC)throw new IOException("Unsupported density master");
            int w=in.readInt(),h=in.readInt();
            LatentFrame.validate(w,h);
            boolean negative=in.readBoolean(),mono=in.readBoolean();
            Stock stock=physical && base.getParent()!=null?FilmRoll.stock(base.getParent()):null;
            int[][] lut=densityTable(negative,physical,scan,stock==null?(mono?Stock.MONO:Stock.NEG).negativeBase():FilmBase.read(base.getParent(),stock));
            var output=image(w,h,deep);
            int[] row=new int[w*3];
            var encoded=java.nio.ByteBuffer.allocate(8*w);
            var values=encoded.asShortBuffer();
            for(int y=h-1;y>=0;y--){
                in.readFully(encoded.array());
                values.rewind();
                for(int x=0;x<w;x++){
                    for(int c=0;c<3;c++)row[3*x+c]=lut[c][(values.get()&65535)]>>(deep?0:8);
                    int coverage=(values.get()&65535);
                    if(physical && coverage<65535)for(int c=0;c<3;c++)
                        row[3*x+c]=(int)Math.round((deep?65535:255)*(1-coverage/65535.)+row[3*x+c]*(coverage/65535.));
                }
                output.getRaster().setPixels(0,y,w,1,row);
            }
            if(in.read()!=-1)throw new IOException("Invalid density payload");
            return output;
        }
    }
    static void write(Path file,int w,int h,boolean negative,boolean mono,byte[] meta,
                      DensityReader reader)throws IOException{
        Path base=file.resolveSibling(file.getFileName().toString().replaceFirst("[.]png$",""));
        BufferedImage holes=null;
        var buffer=java.nio.ByteBuffer.allocate(8*w*Math.min(h,128));
        try(var out=compressed(new BufferedOutputStream(Files.newOutputStream(master(base))))){
            out.writeInt(MAGIC);out.writeInt(w);out.writeInt(h);
            out.writeBoolean(negative);out.writeBoolean(mono);
            for(int y=0;y<h;){
                int rows=Math.min(128,h-y);
                short[] data=reader.rows(y,rows);
                if(data.length!=rows*w*4)throw new IOException("Partial density block");
                writeBlock(out,data,0,data.length,buffer);
                for(int i=3;i<data.length;i+=4){
                    if(data[i]!=-1){
                        if(holes==null)holes=new BufferedImage(w,h,BufferedImage.TYPE_BYTE_GRAY);
                        holes.getRaster().setSample(i/4%w,h-1-y-i/4/w,0,255-((data[i]&65535)>>>8));
                    }
                }
                y+=rows;
            }
        }
        if(holes!=null && !ImageIO.write(holes,"png",Path.of(file+".holes").toFile()))
            throw new IOException("Cannot store perforation mask");
        var preview=read(base,Scan.STANDARD,false,false);
        try(var stream=Files.newOutputStream(file)){Shot.encode(preview,"png",stream,meta);}
    }
    interface DensityReader {short[] rows(int first,int count)throws IOException;}
}
