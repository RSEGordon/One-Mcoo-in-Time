package dev.mcoo.time;

/** Per-session recording lifecycle. LogRecorder owns the asynchronous encoder and audio queue. */
final class VideoCapture {
    private LogRecorder recorder;
    private long lastFrame;
    private boolean started;
    private final dev.mcoo.time.render.VideoReadback ring=new dev.mcoo.time.render.VideoReadback();
    private int width,height;

    boolean active(){return recorder!=null;}
    boolean log(){return recorder.log;}
    CameraCurve curve(){return recorder.curve;}
    boolean ready(){return !ring.full() && recorder.ready();}
    boolean asynchronous(){return active() && !recorder.lapse;}
    void enqueue(int w,int h){
        long index=recorder.reserve(w,h);if(index<0)return;
        width=w;height=h;ring.enqueue(w,h,log(),index);submitted();
    }
    void drain(boolean flush){
        while(active() && !stopped() && (flush || recorder.hasRoom()) && ring.available(flush)){
            byte[] pixels=recorder.packedBuffer(width*height*(log()?8:4));
            recorder.submit(ring.pop(pixels),null,null,pixels,flush);
        }
    }
    boolean stopped(){return recorder.stopped();}
    boolean due(boolean linear){return active() && log()==linear && ready() && (!linear || Capture.supportsHdr());}
    boolean failed(){return active() && (stopped() || log() && !Capture.supportsHdr());}
    boolean expired(long now){return active() && now-lastFrame>5_000_000_000L;}
    String label(){return !active() || recorder.lapse?null:recorder.label();}

    void start(CameraKit kit,boolean lapse,boolean gpuBase){
        if(active())throw new IllegalStateException("Already recording");
        recorder=new LogRecorder(kit.log?kit.curve:null,kit.fps,lapse,!lapse && (!kit.log || gpuBase));
        lastFrame=System.nanoTime();
        if(!lapse)Capture.status=(kit.log?kit.curve.name+" / ":"MP4 / ")+kit.fps+" fps";
    }
    void stop(){
        if(!active())return;
        try{drain(true);}finally{ring.close();recorder.stop();recorder=null;}
        if(started)Mechanism.recording(false);
        started=false;
    }
    float[] linearBuffer(int n){return recorder.linearBuffer(n);}
    int[] displayBuffer(int n){return recorder.displayBuffer(n);}
    private void submitted(){
        if(!started && !stopped()){started=true;Mechanism.recording(true);}
        lastFrame=System.nanoTime();
    }
    void submit(int width,int height,float[] linear){recorder.submit(recorder.reserve(width,height),linear,null,null,false);submitted();}
    void submit(int width,int height,int[] pixels){recorder.submit(recorder.reserve(width,height),null,pixels,null,false);submitted();}
}
