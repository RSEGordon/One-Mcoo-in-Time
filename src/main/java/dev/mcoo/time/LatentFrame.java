package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.*;
import net.minecraft.client.Minecraft;
import static org.lwjgl.opengl.GL33C.*;

/** One exposure, RGB emulsion layers and relative laser dose in half floats. */
record LatentFrame(int width,int height,float sensorWidth,int frame,short[] layers){
    private static final int MAGIC=0x4f4d5401;
    static boolean stored(Path file)throws IOException{
        try(var in=new DataInputStream(Files.newInputStream(file))){return in.readInt()==MAGIC;}
    }
    private static int[] crop(int width,int height,Gate gate){
        return new int[]{Math.min(width,(int)Math.round(height*gate.ratio())),
                Math.min(height,(int)Math.round(width/gate.ratio()))};
    }
    static int[] dimensions(Path file,Gate gate)throws IOException{
        try(var in=new DataInputStream(Files.newInputStream(file))){
            if(in.readInt()!=MAGIC)throw new IOException("Invalid frame");
            int w=in.readInt(),h=in.readInt();
            validate(w,h);
            return crop(w,h,gate);
        }
    }
    private static void validate(int w,int h)throws IOException{
        if(w<1 || h<1 || (long)w*h>34_000_000L)throw new IOException("Invalid frame dimensions");
    }
    void store(Path file,Shot shot)throws IOException{
        byte[] meta=Dng.metadata(shot);
        try(var header=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))){
            header.writeInt(MAGIC);header.writeInt(width);header.writeInt(height);
            header.writeFloat(sensorWidth);header.writeInt(frame);
            header.writeInt(meta.length);header.write(meta);
            try(var out=new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(header),65536))){
                for(short s:layers)out.writeShort(s);
            }
        }
    }
    static void develop(Path file,Path out,Stock stock,Gate gate,FilmProcess process)throws IOException{
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
            if(in.readInt()!=MAGIC)throw new IOException("Unsupported exposure");
            int w=in.readInt(),h=in.readInt();
            validate(w,h);
            float sensor=in.readFloat();int seed=in.readInt(),size=in.readInt();
            if(size<0 || size>1048576 || !(sensor>0 && Float.isFinite(sensor)))throw new IOException("Invalid header");
            byte[] meta=new byte[size];in.readFully(meta);
            short[] data=new short[w*h*4];
            try(var raw=new DataInputStream(new BufferedInputStream(new InflaterInputStream(in),65536))){
                for(int i=0;i<data.length;i++)data[i]=raw.readShort();
                if(raw.read()!=-1)throw new IOException("Trailing exposure data");
            }
            new LatentFrame(w,h,sensor,seed,data).print(out,stock,gate,process,meta);
        }
    }
    void print(Path file,Stock stock,Gate gate,FilmProcess process,byte[] meta)throws IOException{
        int[] pixels;
        try{
            pixels=CompletableFuture.supplyAsync(()->scan(stock,process),Minecraft.getInstance()).join();
        }catch(RuntimeException e){throw new IOException("Film scanner failed",e);}
        int[] size=crop(width,height,gate);
        int w=size[0],h=size[1];
        var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,w,h,pixels,((height-h)/2+h-1)*width+(width-w)/2,-width);
        // Keep scan PNGs opaque. Only the film-cut exporter applies this sparse mask.
        BufferedImage coverage=null;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int alpha=pixels[((height-h)/2+h-1-y)*width+(width-w)/2+x]>>>24;
            if(alpha==255)continue;
            if(coverage==null)coverage=new BufferedImage(w,h,BufferedImage.TYPE_BYTE_GRAY);
            coverage.getRaster().setSample(x,y,0,255-alpha);
        }
        if(coverage!=null && !javax.imageio.ImageIO.write(coverage,"png",Path.of(file+".holes").toFile()))
            throw new IOException("Cannot store perforation mask");
        try(var stream=Files.newOutputStream(file)){Shot.encode(image,"png",stream,meta);}
    }

    private int[] scan(Stock stock,FilmProcess process){
        try(var state=new RenderState()){
            int[] keys={GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SWAP_BYTES,
                    GL_PACK_ROW_LENGTH,GL_PACK_SKIP_ROWS,GL_PACK_SKIP_PIXELS,GL_PACK_SWAP_BYTES,
                    GL_UNPACK_ALIGNMENT,GL_PACK_ALIGNMENT};
            int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
            int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
            int program=GpuPrograms.screenProgram(ShaderSource.FRAGMENT);
            int vao=glGenVertexArrays(),fbo=glGenFramebuffers();
            int scene=glGenTextures(),out=glGenTextures();
            try{
                for(int k:keys)glPixelStorei(k,k==GL_UNPACK_ALIGNMENT || k==GL_PACK_ALIGNMENT?1:0);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,0);glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                glActiveTexture(GL_TEXTURE0);glBindSampler(0,0);
                glBindTexture(GL_TEXTURE_2D,out);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,width,height,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
                glBindTexture(GL_TEXTURE_2D,scene);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_HALF_FLOAT,layers);
                glBindFramebuffer(GL_FRAMEBUFFER,fbo);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,out,0);
                if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("Invalid scan framebuffer");
                glViewport(0,0,width,height);
                glDisablei(GL_BLEND,0);glDisable(GL_DEPTH_TEST);glDisable(GL_SCISSOR_TEST);glDisable(GL_CULL_FACE);
                glBindVertexArray(vao);glUseProgram(program);
                glUniform4f(glGetUniformLocation(program,"tile"),1,1,0,0);
                glUniform1i(glGetUniformLocation(program,"grade"),3);
                glUniform1i(glGetUniformLocation(program,"latentInput"),1);
                glUniform1f(glGetUniformLocation(program,"sensorWidth"),sensorWidth);
                FilmResponse.bind(program,stock,1,frame,1,0,process);
                glDrawArrays(GL_TRIANGLES,0,3);
                int[] result=new int[width*height];
                glReadPixels(0,0,width,height,GL_BGRA,GL_UNSIGNED_INT_8_8_8_8_REV,result);
                if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Film scan GL error");
                return result;
            }finally{
                for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
                glDeleteTextures(new int[]{scene,out});glDeleteFramebuffers(fbo);
                glDeleteVertexArrays(vao);glDeleteProgram(program);
            }
        }
    }
}
