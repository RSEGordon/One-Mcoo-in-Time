package dev.mcoo.time;

/** Per-session recording lifecycle. LogRecorder owns the asynchronous encoder and audio queue. */
final class VideoCapture {
    private LogRecorder recorder;
    private long lastFrame;
    private boolean started;
    private final dev.mcoo.time.render.VideoReadback ring=new dev.mcoo.time.render.VideoReadback();
    private int width,height,edge,warmup,aspect;
    int renderEdge(){return active()?edge:0;}
    int aspect(){return aspect;}
    VideoFrame frame(int w,int h){return VideoFrame.of(w,h,aspect);}

    boolean active(){return recorder!=null;}
    boolean log(){return recorder.log;}
    CameraCurve curve(){return recorder.curve;}
    boolean ready(){return !ring.full() && recorder.ready();}
    void beginFrame(){recorder.beginFrame();drain(false);if(warmup>0)warmup--;}
    boolean asynchronous(){return active() && !recorder.lapse;}
    void enqueue(int w,int h){
        var area=frame(w,h);
        long index=recorder.reserve(w,h,area);if(index<0)return;
        width=log()?area.evenWidth():area.width();height=log()?area.evenHeight():area.height();
        ring.enqueue(width,height,log(),index,area.x(),h-area.height()-area.y(),width!=w || height!=h);submitted();
    }
    void drain(boolean flush){
        while(active() && !stopped() && (flush || recorder.hasRoom()) && ring.available(flush)){
            byte[] pixels=recorder.packedBuffer(width*height*4);
            recorder.submit(ring.pop(pixels),null,null,pixels,flush);
        }
    }
    boolean stopped(){return recorder.stopped();}
    boolean due(boolean linear){return active() && warmup==0 && log()==linear && ready() && (!linear || Capture.supportsHdr());}
    boolean failed(){return active() && (stopped() || log() && !Capture.supportsHdr());}
    boolean expired(long now){return active() && now-lastFrame>5_000_000_000L;}
    String label(){return !active() || recorder.lapse?null:recorder.label();}

    void start(Viewfinder view,boolean lapse,boolean gpuBase){
        var kit=view.kit;
        if(active())throw new IllegalStateException("Already recording");
        var window=net.minecraft.client.Minecraft.getInstance().getWindow();
        int limit=CameraKit.VIDEO_EDGES[kit.videoSize()];
        aspect=kit.videoAspect();
        edge=!lapse && limit<Math.max(window.getWidth(),window.getHeight())?limit:0;
        warmup=edge==0?0:3;
        recorder=new LogRecorder(kit.log?kit.curve:null,kit.fps,lapse,!lapse && (!kit.log || gpuBase),
                kit.log?IrisReplay.inputNote(view.calibration()):"",kit.recordAudio);
        lastFrame=System.nanoTime();
        if(!lapse)Capture.status=(kit.log?kit.curve.name+" / ":"MP4 / ")+kit.fps+" fps";
    }
    void stop(){
        if(!active())return;
        long stopTime=System.nanoTime();
        try{drain(true);}finally{ring.close();recorder.stop(stopTime);recorder=null;}
        if(started)Mechanism.recording(false);
        started=false;
    }
    float[] linearBuffer(int n){return recorder.linearBuffer(n);}
    int[] displayBuffer(int n){return recorder.displayBuffer(n);}
    private void submitted(){
        if(!started && !stopped()){started=true;Mechanism.recording(true);}
        lastFrame=System.nanoTime();
    }
    void submit(int width,int height,float[] linear){recorder.submit(recorder.reserve(width,height,frame(width,height)),linear,null,null,false);submitted();}
    void submit(int width,int height,int[] pixels){recorder.submit(recorder.reserve(width,height,frame(width,height)),null,pixels,null,false);submitted();}
}
