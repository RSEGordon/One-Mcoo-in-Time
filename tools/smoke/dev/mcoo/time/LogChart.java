package dev.mcoo.time;

import dev.mcoo.time.render.RenderState;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.opengl.GL33C.*;

/** Synthetic scene-linear D65 samples at the actual ReplayLog sensor input. No display transform. */
public final class LogChart {
    private static final float[] STEPS={0,.005625f,.01125f,.0225f,.045f,.09f,.18f,.36f,.72f,.90f,1.44f,2.88f,5.76f,11.52f,20,32};
    private static final float[][] COLORS={{1,0,0},{0,1,0},{0,0,1},{0,1,1},{1,0,1},{1,1,0},{.18f,.09f,.045f},{.04f,.5f,2},
            {4,0,0},{0,4,0},{0,0,4},{0,4,4},{4,0,4},{4,4,0},{32,8,1},{1,8,32}};
    public static void run(Path root)throws Exception{
        if(!ReplayLog.available())return;
        Path dir=Files.createTempDirectory(root,"log-calibration-");
        int w=512,h=128;
        float[] rgb=new float[w*h*4];
        for(int p=0;p<w*h;p++){
            float v=STEPS[(p%w)/32];
            rgb[p*4]=rgb[p*4+1]=rgb[p*4+2]=v;
            rgb[p*4+3]=1;
        }
        float[] chart=rgb.clone();
        for(int p=0;p<w*h;p++)System.arraycopy(COLORS[(p%w)/32],0,chart,p*4,3);
        int[] unpack={GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SWAP_BYTES};
        int[] old=Arrays.stream(unpack).map(k->glGetInteger(k)).toArray();
        try(var scope=new RenderState()){
            int vao=glGenVertexArrays(),fbo=glGenFramebuffers();
            try{
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                for(int id:unpack)glPixelStorei(id,0);
                glBindVertexArray(vao);glBindFramebuffer(GL_FRAMEBUFFER,fbo);
                glDisablei(GL_BLEND,0);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
                glBindSampler(0,0);
                ReplayLog.start(dir.resolve("steps"),0,w,h,24);
                boolean ok=false;
                try{
                    for(int n=0;n<4;n++){
                        ReplayLog.arm();var job=ReplayLog.active();
                        if(job==null)throw new AssertionError(ReplayLog.status());
                        int sensor=job.sensor(w,h);
                        glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,sensor);
                        glTexSubImage2D(GL_TEXTURE_2D,0,0,0,w,h,GL_RGBA,GL_FLOAT,n<2?rgb:chart);
                        var camera=McooCameraState.defaults();
                        job.pack(camera,camera.exposure().solve(camera,24,0));ReplayLog.commit();
                    }
                    ok=true;
                }finally{ReplayLog.finish(ok,4,null);}
                if(!Files.isRegularFile(dir.resolve("steps_SLog3_SGamut3Cine.mov")))throw new AssertionError(ReplayLog.status());
                System.out.println("STABLE GPU Log chart "+dir.getFileName());
                ReplayLog.clearStatus();
            }finally{
                for(int i=0;i<unpack.length;i++)glPixelStorei(unpack[i],old[i]);
                glDeleteFramebuffers(fbo);glDeleteVertexArrays(vao);
            }
        }
        // Cover both the packet-repeat mux used for recording and the audio remux used for replays.
        var recorder=new LogRecorder(CameraCurve.SONY,24,true,false,"synthetic",false);
        var frame=VideoFrame.of(w,h,0);
        var cpu=new byte[w*h*4];
        var audio=dir.resolve("silence.wav");
        try(var stream=new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(new byte[32000]),
                new javax.sound.sampled.AudioFormat(48000,16,2,true,false),8000)){
            javax.sound.sampled.AudioSystem.write(stream,javax.sound.sampled.AudioFileFormat.Type.WAVE,audio.toFile());
        }
        LogRecorder.lastSaved=null;
        var oldCsv=dir.resolve("audio_"+CameraCurve.SONY.id+".mov.camera.csv");
        Files.writeString(oldCsv,"previous take",java.nio.file.StandardOpenOption.CREATE_NEW);
        try(var movie=new ReplayMovie(dir.resolve("audio"),CameraCurve.SONY,frame,24)){
            for(int i=0;i<4;i++){
                float[] linear=new float[3*w*h];
                for(int p=0;p<w*h;p++)System.arraycopy(i<2?rgb:chart,p*4,linear,p*3,3);
                if(i==0)LogTiff.write(dir.resolve("renamed.tif"),w,h,linear,CameraCurve.SONY,0,0,"synthetic");
                LogVideo.pack(CameraCurve.SONY,linear,w,h,frame,cpu);
                var camera=McooCameraState.defaults();
                movie.write(cpu,camera,camera.exposure().solve(camera,24,0));
                recorder.submit(recorder.reserve(w,h,frame),linear,null,null,true);
            }
            recorder.stop(System.nanoTime());
            Path saved=movie.finish(4,audio);
            if(!saved.getFileName().toString().endsWith("_2.mov") || !Files.readString(oldCsv).equals("previous take")
                    || Files.readAllLines(ReplayMetadata.sidecar(saved)).size()!=5)
                throw new AssertionError("Log metadata collision");
            System.out.println("STABLE preserved previous camera CSV and paired new take");
        }
        for(int i=0;i<300 && LogRecorder.finishing;i++)Thread.sleep(50);
        if(LogRecorder.lastSaved==null)throw new AssertionError(Capture.status);
        var renamed=Files.copy(LogRecorder.lastSaved,dir.resolve("renamed.mov"));
        for(Path source:List.of(renamed,dir.resolve("renamed.tif"))){
            var edit=new MediaEdit(source,0,4./24,0,0,0,0,null);
            try(var input=edit.preview(0,false).getInputStream()){
                byte[] rgba=input.readAllBytes();
                if(rgba.length!=512*288*4 || Math.abs((rgba[4*(144*512+208)]&255)-117)>4)
                    throw new AssertionError("Log preview "+source);
            }
            edit.export(dir,false);
        }
        System.out.println("STABLE Log chart CPU, audio, renamed MOV/TIFF preview and export "+dir.getFileName());
    }
}
