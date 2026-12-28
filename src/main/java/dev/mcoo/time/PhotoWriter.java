package dev.mcoo.time;

import java.io.IOException;

import org.slf4j.LoggerFactory;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import static dev.mcoo.time.Capture.*;
import static dev.mcoo.time.CameraKit.*;

/** The serial writer outlives screens so closing a camera never discards exposed frames. */
final class PhotoWriter {
    private PhotoWriter() {}
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("OneMcooInTime");
    private static final java.util.concurrent.atomic.AtomicInteger queued=new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.ExecutorService writer=new java.util.concurrent.ThreadPoolExecutor(
            0,1,1,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.LinkedBlockingQueue<>(),
            Thread.ofPlatform().name("One Mcoo photo writer").factory());
    static boolean writing() {return queued.get()>0;}
    static int backlog(){return queued.get();}
    private static volatile boolean recovered;
    static void rewind(){
        var kit=CameraKit.INSTANCE;
        if(busy() || kit.body!=CameraKit.Body.FILM || !kit.locked() || kit.remaining()==0)return;
        var stock=kit.film;var gate=kit.gate;var root=albumRoot();
        queued.incrementAndGet();status="正在收卷…";
        writer.execute(()->{
            try{status=FilmRoll.rewind(root,kit,stock,gate);}
            catch(Exception e){recovered=false;status="收卷失败，检查磁盘后重开相机";LOG.error("Rewind failed",e);}
            finally{queued.decrementAndGet();}
        });
    }
    static void recoverRolls(){
        if(recovered || writing())return;
        try {FilmRoll.recover(MediaFolders.media(CameraKit.Body.FILM),CameraKit.INSTANCE);recovered=true;}
        catch(java.io.IOException|IllegalArgumentException e){LOG.error("Film recovery failed",e);status="胶卷恢复失败，请检查存储空间";}
    }
    static void submit(Viewfinder view,TimedDrive.Run job,Format output,int width, int height, int[] pixels, int exrW, int exrH, float[] data, boolean clair,LatentFrame latent) {
        var root=MediaFolders.media(view.kit.body);
        boolean series=job!=null && job.folder!=null;
        var kit=view.kit;
        var curve=kit.curve;
        float warmth=(view.kelvin()-5600)/3200f,tint=view.tint();
        var body=kit.body;
        var dir=series?root.resolve(job.folder+"_"+body.name()):root;
        var shot = LocalDateTime.now();
        var name = series?String.format(java.util.Locale.ROOT,"%06d",job.completed+1):shot.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"))+(body==CameraKit.Body.FILM?"":"_"+body.name());
        var stock = kit.stock();
        var gate=kit.loadedGate();
        var metadata=Shot.from(view,shot,job,data!=null);
        if(body==CameraKit.Body.INSTANT && metadata.flashed())view.flash.discharged();
        var imprint=InstantPrint.imprint(kit,shot);
        var process=PaperProcess.from(kit);
        boolean subtractDark=kit.ui.get("darkFrame",0,0,1)==1;
        double ratio=stock==null?view.photoRatio(width,height):0;
        int scale=job==null?1:job.scale;
        queued.incrementAndGet();
        status = "正在写入…";
        writer.execute(() -> {
            try {
                Files.createDirectories(dir);
                if(latent!=null){
                    status=FilmRoll.write(root,kit,stock,gate,name,metadata,latent);return;
                }
                if (pixels!=null) {
                    var frame=StillFrame.of(width,height,ratio,scale);
                    int cw=frame.width(),ch=frame.height();
                    var image = new BufferedImage(cw,ch,BufferedImage.TYPE_INT_RGB);
                    image.setRGB(0,0,cw,ch,frame.resolve(pixels),cw*(ch-1),-cw);
                    String ext=output==Format.JPEG?"jpg":output==Format.TIFF?"tif":"png";
                    var print=print(image,stock,gate,imprint);
                    if(stock!=null && stock.medium==Medium.PAPER){
                        int edge=Math.max(1,print.getWidth()/18);
                        process.finish(print,edge,print.getWidth()-2*edge);
                    }
                    try (var out = Files.newOutputStream(dir.resolve(name + "."+ext), StandardOpenOption.CREATE_NEW)) {
                        metadata.print(print,ext,out);
                    }
                    if(stock!=null && stock.medium==Medium.PAPER){InstantPrint.present(print,stock.name,process);Mechanism.eject();}
                }
                kit.expose(stock,gate);
                String warning="";
                if (data != null) {
                    var frame=StillFrame.of(exrW,exrH,ratio,scale);
                    float[] rgb=frame.resolve(data);
                    if(output==Format.LOG_TIFF){
                        var logDir=dir.resolve("Log");Files.createDirectories(logDir);
                        LogTiff.write(logDir.resolve(name+"_"+curve.id+".tif"),frame.width(),frame.height(),rgb,curve,warmth,tint,metadata.hdrInput());
                        try{curve.writeLut(logDir.resolve("LUTs"),true);}
                        catch(IOException ex){
                            LOG.warn("Monitoring LUT unavailable",ex);
                            warning=" · 监看 LUT 未写入";
                        }
                    }
                    if (output == Format.EXR || output == Format.EXR_ONLY || output == Format.BOTH)
                        Exr.write(dir.resolve(name + ".exr"),frame.width(),frame.height(),rgb,metadata,tint);
                    if (output == Format.DNG || output == Format.DNG_ONLY || output == Format.BOTH)
                        Dng.write(dir.resolve(name + ".dng"),frame.width(),frame.height(),rgb,metadata,tint);
                    if(output.bayer()){
                        var sensor=new BayerSensor(metadata.iso(),metadata.seconds(),subtractDark);
                        var mosaic=sensor.capture(frame.width(),frame.height(),rgb,shot.toLocalTime().toNanoOfDay());
                        Dng.writeBayer(dir.resolve(name+".dng"),frame.width(),frame.height(),mosaic,sensor,metadata,tint);
                    }
                    float peak = 0;
                    for (float v : data) if (Float.isFinite(v)) peak = Math.max(peak, v);
                    LOG.info("{} {} RGB peak: {}, Clair HDR: {}", name, output, peak, clair);
                }
                status = "已保存 " + (series?dir.getFileName()+"/":"") + name + (clair ? " · Clair HDR" : "") + warning;
            } catch (Exception e) {
                if(stock!=null)recovered=false;
                status = "写入失败，请查看 latest.log";
                if(job!=null) job.writeFailed=true;
                LOG.error("Photo write failed", e);
            }
            finally { queued.decrementAndGet(); }
        });
    }
    private static BufferedImage print(BufferedImage src, Stock stock,Gate gate,InstantPrint.Imprint imprint) {
        if (stock==null) return src;
        boolean instant=stock.capacity==8;
        double ratio=instant?1:gate.ratio();
        int w=Math.min(src.getWidth(),(int)Math.round(src.getHeight()*ratio));
        int h=Math.min(src.getHeight(),(int)Math.round(src.getWidth()/ratio));
        var crop=src.getSubimage((src.getWidth()-w)/2,(src.getHeight()-h)/2,w,h);
        if (!instant) return crop;
        int edge=Math.max(1,w/16);
        var paper=new BufferedImage(w+2*edge,h+4*edge,BufferedImage.TYPE_INT_RGB);
        var g=paper.createGraphics();
        g.setColor(imprint.border());g.fillRect(0,0,paper.getWidth(),paper.getHeight());
        g.drawImage(crop,edge,edge,null);
        imprint.draw(g,edge,w);g.dispose();
        return paper;
    }
}
