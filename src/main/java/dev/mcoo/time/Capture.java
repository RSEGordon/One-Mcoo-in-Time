package dev.mcoo.time;

import java.nio.file.Path;

/** Static entry points for Minecraft mixins. Mutable frame state belongs to the open finder. */
public final class Capture {
    private Capture() {}
    static volatile String status = "Ctrl + O 查看输出目录";
    enum Format {
        PNG("PNG",false,true), JPEG("JPEG",false,true), TIFF("TIFF",false,true), DNG("Linear DNG+PNG",true,true),
        EXR("EXR+PNG",true,true), BOTH("Linear DNG+EXR+PNG",true,true),
        DNG_ONLY("Linear DNG",true,false), EXR_ONLY("EXR",true,false), LOG_TIFF("Log TIFF16+PNG",true,true),
        BAYER("Bayer RAW+PNG",true,true), BAYER_ONLY("Bayer RAW",true,false);
        boolean bayer(){return this==BAYER || this==BAYER_ONLY;}
        final String label;
        final boolean hdr, print;
        Format(String label,boolean hdr,boolean print) { this.label=label;this.hdr=hdr;this.print=print; }
    }

    private static CapturePipeline active(){
        var view=Viewfinder.active();
        return view==null?null:view.capture;
    }
    static boolean busy(){
        var capture=active();
        return PhotoWriter.writing() || capture!=null && capture.busy();
    }
    static TimedDrive.Run drive(){var capture=active();return capture==null?null:capture.drive();}
    static boolean exposing(){var capture=active();return capture!=null && capture.exposing();}
    static String recordingLabel(){var capture=active();return capture==null?null:capture.recordingLabel();}
    static TileFrame tiles(){var run=drive();return run==null?null:run.tiles;}
    static String profileId(){return IrisReplay.profileId();}
    public static boolean shaders(){return IrisReplay.shaders();}
    static boolean supportsHdr(){return IrisReplay.supportsHdr();}
    public static String prepare(String source){return IrisReplay.prepare(source);}
    public static String prepareChart(String source){
        return IrisReplay.compatiblePack()?InputProbe.prepare(source,true):source;
    }
    public static void chart(int mode,int count,int type,long offset){
        var view=Viewfinder.active();
        if(view!=null && view.probe.running())view.probe.draw(true,mode,count,type,offset);
    }
    public static void beforeToneMap(int mode,int count,int type,long offset){
        var view=Viewfinder.active();
        if(view!=null && view.probe.running())view.probe.draw(false,mode,count,type,offset);
        McooReplayState.beforeToneMap(mode,count,type,offset);
        var capture=active();
        if(capture!=null)capture.beforeToneMap(mode,count,type,offset);
    }
    public static void finish(){var capture=active();if(capture!=null)capture.finish();}
    public static void releaseBase(){var capture=active();if(capture!=null)capture.releaseBase();}
    public static void expose(Viewfinder view,FrameInput input){view.capture.expose(input);}
    static Path albumRoot(){return MediaFolders.media(CameraKit.INSTANCE.body);}
    public static org.joml.Matrix4f projection(org.joml.Matrix4f original) {
        var view=Viewfinder.active();
        if(view!=null && view.shiftLens()) {
            original=new org.joml.Matrix4f().translation(-2*view.shiftU(),-2*view.shiftV(),0).mul(original);
        }
        return tiles()==null?original:tiles().projection(original);
    }
    public static int renderSize(int width,int height,boolean horizontal) {
        var capture=active();
        int original=horizontal?width:height;
        if(capture==null || width<=0 || height<=0)return original;
        var run=capture.drive();
        if(run!=null && run.tiles!=null)return horizontal?run.tiles.renderW():run.tiles.renderH();
        if(run==null)return VideoFrame.limited(original,Math.max(width,height),capture.videoEdge());
        if(run.edge==0)return original;
        return Math.max(2,2*(int)Math.round(original*.5*run.edge/Math.max(width,height)));
    }
}
