package dev.mcoo.time;

import dev.mcoo.time.render.*;
import java.util.Arrays;
import java.nio.file.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;
import static dev.mcoo.time.render.ShaderSource.*;

/** Opt-in driver test. No game instance, no world or user photos. */
public final class FilmGpuRegression {
    // Reproduce a final rename failure from a copied fixture without touching its source.
    private static void resumeFixture(Path source)throws Exception{
        var copy=Files.createTempDirectory(Path.of("build"),"resume-").resolve(source.getFileName());
        try(var paths=Files.walk(source)){
            for(var path:paths.toList()){
                if(Files.isSymbolicLink(path))throw new java.io.IOException("Unexpected fixture link");
                Files.copy(path,copy.resolve(source.relativize(path)),StandardCopyOption.COPY_ATTRIBUTES);
            }
        }
        var bath=FilmRoll.Bath.saved(copy);
        var roll=FilmRoll.develop(copy,bath.process(),bath.temperature(),(n,total)->{},task->{
            throw new AssertionError("A verified frame was redeveloped");
        });
        try(var files=Files.list(roll)){
            long count=files.filter(path->path.toString().endsWith(".omtneg")).count();
            if(count!=36)throw new AssertionError("Incomplete roll");
            System.out.println("Resumed 36 verified frames without redevelopment");
        }
    }
    public static void main(String[] args)throws Exception{
        if(System.getenv("OMT_ROLL_FIXTURE")!=null)resumeFixture(Path.of(System.getenv("OMT_ROLL_FIXTURE")));
        if(!glfwInit())throw new AssertionError("GLFW");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);
        long window=glfwCreateWindow(96,64,"OMT",0,0);
        if(window==0)throw new AssertionError("No GL context");
        try{
            glfwMakeContextCurrent(window);
            org.lwjgl.opengl.GL.createCapabilities();
            System.out.println(glGetString(GL_RENDERER));
            try(var stack=org.lwjgl.system.MemoryStack.stackPush()){
                var mask=stack.malloc(4);
                glColorMaski(0,true,true,true,false);
                glColorMaski(1,false,true,true,true);
                try(var state=new RenderState()){
                    for(int i=0;i<4;i++){
                        glGetBooleani_v(GL_COLOR_WRITEMASK,i,mask);
                        for(int j=0;j<4;j++)if(mask.get(j)==0)throw new AssertionError("Depth layer channel disabled");
                    }
                }
                glGetBooleani_v(GL_COLOR_WRITEMASK,0,mask);
                if(mask.get(3)!=0)throw new AssertionError("Editor alpha mask not restored");
                glGetBooleani_v(GL_COLOR_WRITEMASK,1,mask);
                if(mask.get(0)!=0 || mask.get(3)==0)throw new AssertionError("Draw buffer masks not isolated");
                glColorMask(true,true,true,true);
            }
            BeamSpeedRegression.run();
            ReplayProjectionRegression.run();
            ReplayFocusRegression.run();
            FilmHeatRegression.run();
            glDeleteProgram(GpuPrograms.link(PEAKS,SPRITES,LIGHTS));
            short[] data=new short[96*64*4];
            Arrays.fill(data,Float.floatToFloat16(.18f));
            for(int i=3;i<data.length;i+=4)data[i]=0;
            data[3]=Float.floatToFloat16(2);
            var frame=new LatentFrame(96,64,36,7,data);
            Path temp=Files.createTempDirectory("omt-gpu-");
            try{
                Path source=temp.resolve("exposed.frame");
                frame.store(source,new byte[]{1,2});
                LatentFrame.develop(source,temp.resolve("scan.png"),Stock.PORTRA,Gate.FULL,
                        FilmProcess.NORMAL,FilmChemistry.DEFAULT,Runnable::run);
                var scan=FilmLab.read(temp.resolve("scan"),FilmLab.Scan.STANDARD,false,true);
                int grey=scan.getRaster().getSample(4,4,0);
                if(grey<25000 || grey>35000 || !Files.exists(temp.resolve("scan.png.holes")))
                    throw new AssertionError("Streamed scan "+grey);
                System.out.println("PBO round trip grey "+grey);
                Path pending=Files.createDirectory(temp.resolve("WAIT_20261225_010203_123_135_Kodak_Portra_400"));
                Files.writeString(pending.resolve("process-on-open"),"layers-v1");
                Files.writeString(pending.resolve("condition"),"10 0 0");
                Path first=pending.resolve("001_001_20261225_010203_123_FULL.frame");
                Path second=pending.resolve("002_002_20261225_010204_123_FULL.frame");
                Files.copy(source,first);Files.copy(source,second);
                try{
                    FilmRoll.develop(pending,FilmProcess.NORMAL,2,(n,total)->{
                        if(n==2)throw new java.util.concurrent.CancellationException();
                    },Runnable::run);
                    throw new AssertionError("Pause ignored");
                }catch(java.util.concurrent.CancellationException expected){}
                if(!Files.exists(first) || !Files.exists(second))throw new AssertionError("Lost exposures");
                try{
                    FilmRoll.develop(pending,FilmProcess.PUSH_ONE,2,(n,total)->{},Runnable::run);
                    throw new AssertionError("Changed bath");
                }catch(java.io.IOException expected){}
                String master="001_001_20261225_010203_123_FULL.omtneg";
                Files.write(pending.resolve(".lab").resolve(master),new byte[]{0});
                Path roll=FilmRoll.develop(pending,FilmProcess.NORMAL,2,(n,total)->{},Runnable::run);
                var savedBase=FilmBase.read(roll,Stock.PORTRA);
                if(!savedBase.equals(FilmBase.estimate(Stock.PORTRA,10,FilmProcess.NORMAL,2))
                        || savedBase.red()<=Stock.PORTRA.negativeBase().red()
                        || savedBase.blue()>=FilmBase.estimate(Stock.PORTRA,10,FilmProcess.PUSH_TWO,2).blue())
                    throw new AssertionError("Published film base");
                if(Files.exists(pending) || Files.size(roll.resolve(master))<=1)
                    throw new AssertionError("Interrupted process recovery failed");
                System.out.println("Roll pause, locked recipe, corrupt master recovery and commit passed");
                if(Boolean.getBoolean("omt.largeScan")){
                    int width=3840,height=2160;
                    short[] pixels=new short[width*height*4];
                    Arrays.fill(pixels,Float.floatToFloat16(.18f));
                    for(int i=3;i<pixels.length;i+=4)pixels[i]=0;
                    long start=System.nanoTime();
                    new LatentFrame(width,height,36,8,pixels).store(source,new byte[]{1,2});
                    LatentFrame.develop(source,temp.resolve("large.png"),Stock.NIGHT,Gate.FULL,
                            FilmProcess.NORMAL,new FilmChemistry(4,60,2,.1f,.42f),Runnable::run);
                    var large=FilmLab.read(temp.resolve("large"),FilmLab.Scan.STANDARD,false,true);
                    if(large.getWidth()!=3240 || large.getHeight()!=2160)throw new AssertionError("Large scan gate");
                    System.out.println("3840x2160 exposure, develop and 16-bit scan ms "+(System.nanoTime()-start)/1000000);
                }
            }finally{
                try(var files=Files.walk(temp)){
                    for(Path file:files.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(file);
                }
            }
            int last=-1;
            for(var process:FilmProcess.options(Stock.PORTRA,true)){
                int pbo=frame.scan(Stock.PORTRA,process,FilmChemistry.DEFAULT,96,64,0);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,pbo);
                short[] result=new short[data.length];
                glGetBufferSubData(GL_PIXEL_PACK_BUFFER,0,result);
                glDeleteBuffers(pbo);
                int density=Short.toUnsignedInt(result[400]);
                if(result[3]!=0 || result[403]!=-1 || density==0 || density==last || glGetError()!=GL_NO_ERROR)
                    throw new AssertionError("GPU master "+process+" "+density);
                last=density;
                System.out.println(process+" density "+density);
            }
        }finally{glfwDestroyWindow(window);glfwTerminate();}
    }
}
