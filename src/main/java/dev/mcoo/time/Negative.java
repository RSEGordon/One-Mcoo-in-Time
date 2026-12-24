package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Reader for this mod's own uncompressed RGGB, LinearRaw and planar RGB FLOAT files. */
final class Negative {
    private final ByteBuffer file;
    private int width,height,offset;
    private double unit;
    private BayerImage bayer;
    private RawBalance balance=RawBalance.DEFAULT;
    String caption="";

    record Preview(BufferedImage image,String caption,int asShot) {}
    static Preview read(Path path,int ev,int kelvin,int edge,Recipe recipe) throws IOException {
        // Explicitly unmap on completion so Windows can move a just-developed RAW.
        try(var channel=FileChannel.open(path);var arena=java.lang.foreign.Arena.ofConfined()) {
            check(channel.size()>8 && channel.size()<420_000_000);
            var raw=new Negative(channel.map(FileChannel.MapMode.READ_ONLY,0,channel.size(),arena).asByteBuffer());
            return new Preview(raw.develop(ev,kelvin,edge,recipe),raw.caption,raw.balance.kelvin());
        }catch(IndexOutOfBoundsException | IllegalArgumentException | BufferUnderflowException malformed){
            throw new IOException("原片数据不完整",malformed);
        }
    }
    private Negative(ByteBuffer data) throws IOException {
        file=data.order(ByteOrder.LITTLE_ENDIAN);
        if(file.getInt(0)==0x002a4949) {
            int root=file.getInt(4),raw=tag(file,root,330);
            caption=caption(file,root);
            int marker=caption.indexOf(" | OMT ");
            if(marker>=0)caption=caption.substring(0,marker);
            width=tag(file,raw,256);height=tag(file,raw,257);offset=tag(file,raw,273);
            int gain=tag(file,root,50730);
            check(tag(file,raw,259)==1 && gain>0 && offset>0 && width>0 && height>0 && (long)width*height<=34_000_000);
            if(tag(file,raw,262)==32803){
                check(tag(file,raw,277)==1 && tag(file,raw,258)==16 && tag(file,raw,33421)==0x00020002
                        && tag(file,raw,33422)==0x02010100 && tag(file,raw,50714)==BayerSensor.BLACK
                        && tag(file,raw,50717)==BayerSensor.WHITE && tag(file,raw,279)==2L*width*height
                        && offset+2L*width*height==file.limit());
                int model=tag(file,root,50708);
                check(model>0 && BayerSensor.MODEL.equals(text(file,model,BayerSensor.MODEL.length()+1)));
                double range=Math.pow(2,(double)file.getInt(gain)/file.getInt(gain+4));
                check(range>=3.99 && range<=8.01);
                bayer=new BayerImage(file.slice(offset,file.limit()-offset).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(),width,height,range);
            }else{
                int bits=tag(file,raw,258),white=tag(file,raw,50717),black=tag(file,raw,50714);
                check(tag(file,raw,262)==34892 && tag(file,raw,277)==3 && tag(file,raw,284)==1
                        && tag(file,raw,279)==6L*width*height && file.getInt(gain+4)==1
                        && bits>0 && white>0 && black>0 && file.getInt(gain)>=0 && file.getInt(gain)<=128);
                for(int i=0;i<3;i++)check(file.getShort(bits+2*i)==16 && file.getShort(black+2*i)==0 && file.getInt(white+4*i)==65535);
                unit=Math.scalb(1.,file.getInt(gain))/65535;
                check(offset+6L*width*height==file.limit());
            }
            int neutral=tag(file,root,50728);
            check(neutral>0);
            double[] n=new double[3];
            for(int i=0;i<3;i++){
                int p=neutral+8*i;
                check(file.getInt(p)>0 && file.getInt(p+4)>0);
                n[i]=(double)file.getInt(p)/file.getInt(p+4);
            }
            balance=RawBalance.fromNeutral(n,bayer!=null);
        } else {
            check(file.getInt()==20000630 && file.getInt()==2);
            boolean plain=false,rgb=false,ascending=false;
            while(true) {
                String name=string();if(name.isEmpty())break;
                String type=string();int length=file.getInt(),p=file.position();
                check(length>=0 && length<=file.remaining());
                switch(name) {
                    case "comments" -> caption=text(file,p,length);
                    case "compression" -> plain=type.equals("compression") && length==1 && file.get(p)==0;
                    case "lineOrder" -> ascending=type.equals("lineOrder") && length==1 && file.get(p)==0;
                    case "omtWhiteBalance" -> {
                        check(type.equals("v2f") && length==8);
                        float k=file.getFloat(p),t=file.getFloat(p+4);
                        check(k>=2000 && k<=12000 && k==Math.round(k) && Math.abs(t)<=.300001);
                        balance=new RawBalance((int)k,t);
                    }
                    case "channels" -> {
                        check(type.equals("chlist") && length==55 && file.get(p+54)==0);
                        for(int c=0;c<3;c++){
                            int q=p+18*c;
                            check(file.get(q)=="BGR".charAt(c) && file.get(q+1)==0 && file.getInt(q+2)==2
                                    && file.getInt(q+10)==1 && file.getInt(q+14)==1);
                        }
                        rgb=true;
                    }
                    case "dataWindow" -> {
                        check(type.equals("box2i") && length==16 && file.getLong(p)==0);
                        width=file.getInt(p+8)+1;height=file.getInt(p+12)+1;
                    }
                }
                file.position(p+length);
            }
            check(plain && rgb && ascending && width>0 && height>0 && (long)width*height<=34_000_000);
            offset=file.position()+8*height;
            check(offset+(8L+12L*width)*height==file.limit());
            for(int y=0;y<height;y++){
                int row=offset+y*(8+12*width);
                check(file.getLong(file.position()+8*y)==row && file.getInt(row)==y && file.getInt(row+4)==12*width);
            }
        }
        check(width>0 && height>0 && (long)width*height<=34_000_000);
    }
    private static void check(boolean ok) throws IOException {if(!ok)throw new IOException("不支持的原片格式");}
    private String string() throws IOException {
        int p=file.position();while(file.get()!=0)check(file.position()-p<=128);
        return text(file,p,file.position()-p-1);
    }
    private static String text(ByteBuffer b,int p,int n) {
        byte[] a=new byte[Math.min(160,n)];b.get(p,a);return new String(a,StandardCharsets.US_ASCII).trim();
    }
    private static int tag(ByteBuffer b,int dir,int id) {
        int n=b.getShort(dir)&65535;
        for(int i=0;i<n;i++) {
            int p=dir+2+12*i;
            if((b.getShort(p)&65535)==id)return b.getInt(p+8);
        }
        return 0;
    }
    private static String caption(ByteBuffer b,int root) {
        int p=tag(b,root,270);if(p==0)return "";
        int n=0;while(n<128 && b.get(p+n)!=0)n++;
        return text(b,p,n);
    }
    static String caption(Path image) throws IOException {
        try(var in=Files.newInputStream(image)) {
            byte[] header=in.readNBytes(1024);
            int p=image.toString().endsWith(".png")?41:12;
            if(header.length<p+8)return "";
            ByteBuffer b=ByteBuffer.wrap(header,p,header.length-p).slice().order(ByteOrder.LITTLE_ENDIAN);
            return b.getInt(0)==0x002a4949?caption(b,b.getInt(4)):"";
        } catch(IndexOutOfBoundsException malformed) {return "";}
    }
    private BufferedImage develop(int thirds,int kelvin,int edge,Recipe recipe) {
        int step=Math.max(1,Math.max(width,height)/edge);
        int w=Math.max(1,width/step),h=Math.max(1,height/step);
        var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        int[] pixels=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        double[] gains=(kelvin==0?balance:new RawBalance(kelvin,balance.tint())).gains();
        double gain=Math.pow(2,thirds/3.);
        for(int c=0;c<3;c++)gains[c]*=gain;
        double[] color=new double[3];
        for(int y=0;y<h;y++) {
            int row=offset+y*step*(unit==0?8+12*width:6*width);
            for(int x=0;x<w;x++) {
                if(bayer!=null)bayer.pixel(x*step,y*step,color);
                for(int c=0;c<3;c++) {
                    double v=bayer!=null?color[c]:unit==0?file.getFloat(row+8+4*((2-c)*width+x*step)):(file.getShort(row+6*x*step+2*c)&65535)*unit;
                    v=Double.isFinite(v)?Math.max(0,v*gains[c]):0;
                    color[c]=v/(1+v);
                }
                pixels[y*w+x]=recipe.pixel(color[0],color[1],color[2]);
            }
        }
        return image;
    }
}
