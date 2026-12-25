package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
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
    static void validate(int w,int h)throws IOException{
        if(w<1 || h<1 || (long)w*h>34_000_000L)throw new IOException("Invalid frame dimensions");
    }
    void store(Path file,Shot shot)throws IOException{store(file,Dng.metadata(shot));}
    void store(Path file,byte[] meta)throws IOException{
        validate(width,height);
        FilmLab.space(file.getParent(),(long)layers.length*2+1048576);
        try(var header=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))){
            header.writeInt(MAGIC);header.writeInt(width);header.writeInt(height);
            header.writeFloat(sensorWidth);header.writeInt(frame);
            header.writeInt(meta.length);header.write(meta);
            try(var out=FilmLab.compressed(header)){
                var buffer=java.nio.ByteBuffer.allocate(65536);
                for(int offset=0;offset<layers.length;offset+=32768)
                    FilmLab.writeBlock(out,layers,offset,Math.min(32768,layers.length-offset),buffer);
            }
        }
    }
    record Exposure(LatentFrame latent,byte[] meta){}
    void add(LatentFrame next){
        if(next.width!=width || next.height!=height || next.sensorWidth!=sensorWidth)
            throw new IllegalArgumentException("Mismatched film gates");
        for(int i=0;i<layers.length;i++){
            float a=Float.float16ToFloat(layers[i]),b=Float.float16ToFloat(next.layers[i]);
            // Separate shutter releases cool between exposures. Damage already received persists.
            layers[i]=Float.floatToFloat16(Math.min(65000,i%4==3?Math.max(a,b):a+b));
        }
    }
    private record Header(int width,int height,float sensor,int seed,byte[] meta) {
        static Header read(DataInputStream in)throws IOException{
            if(in.readInt()!=MAGIC)throw new IOException("Unsupported exposure");
            int w=in.readInt(),h=in.readInt();
            validate(w,h);
            float sensor=in.readFloat();int seed=in.readInt(),size=in.readInt();
            if(size<0 || size>1048576 || !(sensor>0 && Float.isFinite(sensor)))throw new IOException("Invalid header");
            byte[] meta=new byte[size];in.readFully(meta);
            return new Header(w,h,sensor,seed,meta);
        }
    }
    static Exposure read(Path file)throws IOException{
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
            Header header=Header.read(in);
            short[] data=new short[header.width*header.height*4];
            try(var raw=new DataInputStream(new BufferedInputStream(new InflaterInputStream(in),65536))){
                for(int i=0;i<data.length;i++)data[i]=raw.readShort();
                if(raw.read()!=-1)throw new IOException("Trailing exposure data");
            }
            return new Exposure(new LatentFrame(header.width,header.height,header.sensor,header.seed,data),header.meta);
        }
    }
    void print(Path file,Stock stock,Gate gate,FilmProcess process,byte[] meta)throws IOException{
        print(file,stock,gate,process,meta,FilmChemistry.DEFAULT,0,Minecraft.getInstance());
    }
    void print(Path file,Stock stock,Gate gate,FilmProcess process,byte[] meta,FilmChemistry chemistry,int upload,java.util.concurrent.Executor mc)throws IOException{
        int[] size=crop(width,height,gate);
        int w=size[0],h=size[1];
        boolean negative=(stock.medium==Medium.NEGATIVE || stock.medium==Medium.SILVER)!=process.crossed();
        FilmLab.space(file.getParent(),(long)w*h*13);
        try{
            int pbo=CompletableFuture.supplyAsync(()->scan(stock,process,chemistry,w,h,upload),mc).join();
            try{
                FilmLab.write(file,w,h,negative,stock.curve.mono(),meta,(y,rows)->{
                    short[] block=new short[w*rows*4];
                    CompletableFuture.runAsync(()->{
                        int saved=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
                        try{
                            glBindBuffer(GL_PIXEL_PACK_BUFFER,pbo);
                            glGetBufferSubData(GL_PIXEL_PACK_BUFFER,8L*w*y,block);
                            if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Density transfer failed");
                        }finally{glBindBuffer(GL_PIXEL_PACK_BUFFER,saved);}
                    },mc).join();
                    return block;
                });
            }finally{mc.execute(()->glDeleteBuffers(pbo));}
        }catch(RuntimeException e){throw new IOException("Film scanner failed",e);}
    }

    static void develop(Path file,Path out,Stock stock,Gate gate,FilmProcess process)throws IOException{
        develop(file,out,stock,gate,process,FilmChemistry.DEFAULT);
    }
    static void develop(Path file,Path out,Stock stock,Gate gate,FilmProcess process,FilmChemistry chemistry)throws IOException{
        develop(file,out,stock,gate,process,chemistry,Minecraft.getInstance());
    }
    static void develop(Path file,Path out,Stock stock,Gate gate,FilmProcess process,FilmChemistry chemistry,
                        java.util.concurrent.Executor mc)throws IOException{
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
            Header header=Header.read(in);
            int upload=CompletableFuture.supplyAsync(()->allocateUpload(8L*header.width*header.height),mc).join();
            try{
                try(var raw=new InflaterInputStream(in)){
                    byte[] bytes=new byte[8*header.width*Math.min(128,header.height)];
                    var block=java.nio.ByteBuffer.allocateDirect(bytes.length);
                    long remaining=8L*header.width*header.height;
                    for(long offset=0;remaining>0;){
                        int size=(int)Math.min(bytes.length,remaining);
                        if(raw.readNBytes(bytes,0,size)!=size)throw new EOFException("Incomplete film");
                        block.clear().put(bytes,0,size).flip();
                        long at=offset;
                        CompletableFuture.runAsync(()->uploadBlock(upload,at,block),mc).join();
                        offset+=size;remaining-=size;
                    }
                    if(raw.read()!=-1)throw new IOException("Trailing exposure data");
                }
                var frame=new LatentFrame(header.width,header.height,header.sensor,header.seed,null);
                frame.print(out,stock,gate,process,header.meta,chemistry,upload,mc);
            }finally{mc.execute(()->glDeleteBuffers(upload));}
        }
    }
    private static int allocateUpload(long size){
        int old=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING),buffer=glGenBuffers();
        try{
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,buffer);
            glBufferData(GL_PIXEL_UNPACK_BUFFER,size,GL_STREAM_DRAW);
            if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Film upload allocation failed");
            return buffer;
        }catch(RuntimeException e){glDeleteBuffers(buffer);throw e;}
        finally{glBindBuffer(GL_PIXEL_UNPACK_BUFFER,old);}
    }
    private static void uploadBlock(int buffer,long offset,java.nio.ByteBuffer block){
        int old=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        try{
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,buffer);
            glBufferSubData(GL_PIXEL_UNPACK_BUFFER,offset,block);
            if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Film upload failed");
        }finally{glBindBuffer(GL_PIXEL_UNPACK_BUFFER,old);}

    }
    int scan(Stock stock,FilmProcess process,FilmChemistry chemistry,int w,int h,int upload){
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
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16,width,height,0,GL_RGBA,GL_UNSIGNED_SHORT,0L);
                glBindTexture(GL_TEXTURE_2D,scene);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
                if(upload==0)glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_HALF_FLOAT,layers);
                else{
                    glBindBuffer(GL_PIXEL_UNPACK_BUFFER,upload);
                    glPixelStorei(GL_UNPACK_SWAP_BYTES,java.nio.ByteOrder.nativeOrder()==java.nio.ByteOrder.LITTLE_ENDIAN?1:0);
                    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_HALF_FLOAT,0L);
                    glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                }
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
                glUniform1i(glGetUniformLocation(program,"archiveDensity"),1);
                chemistry.bind(program);
                glDrawArrays(GL_TRIANGLES,0,3);
                int download=glGenBuffers();
                try{
                    glBindBuffer(GL_PIXEL_PACK_BUFFER,download);
                    glBufferData(GL_PIXEL_PACK_BUFFER,8L*w*h,GL_STREAM_READ);
                    glReadPixels((width-w)/2,(height-h)/2,w,h,GL_RGBA,GL_UNSIGNED_SHORT,0L);
                    if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Film scan GL error");
                    glFlush();
                    return download;
                }catch(RuntimeException e){glDeleteBuffers(download);throw e;}
            }finally{
                for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
                glDeleteTextures(new int[]{scene,out});glDeleteFramebuffers(fbo);
                glDeleteVertexArrays(vao);glDeleteProgram(program);
            }
        }
    }
}
