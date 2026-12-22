package dev.mcoo.time;

/** Per-session recording lifecycle. LogRecorder owns the asynchronous encoder and audio queue. */
final class VideoCapture {
    private LogRecorder recorder;
    private long lastFrame;
    private boolean started;

    boolean active(){return recorder!=null;}
    boolean log(){return recorder.log;}
    boolean ready(){return recorder.ready();}
    boolean stopped(){return recorder.stopped();}
    boolean due(boolean linear){return active() && log()==linear && ready() && (!linear || Capture.supportsHdr());}
    boolean failed(){return active() && (stopped() || log() && !Capture.supportsHdr());}
    boolean expired(long now){return active() && now-lastFrame>5_000_000_000L;}
    String label(){return !active() || recorder.lapse?null:recorder.label();}

    void start(CameraKit kit,boolean lapse){
        if(active())throw new IllegalStateException("Already recording");
        recorder=new LogRecorder(kit.log?kit.curve:null,kit.fps,lapse);
        lastFrame=System.nanoTime();
        if(!lapse)Capture.status=(kit.log?kit.curve.name+" / ":"MP4 / ")+kit.fps+" fps";
    }
    void stop(){
        if(!active())return;
        recorder.stop();
        recorder=null;
        if(started)Mechanism.recording(false);
        started=false;
    }
    float[] linearBuffer(int n){return recorder.linearBuffer(n);}
    int[] displayBuffer(int n){return recorder.displayBuffer(n);}
    private void submitted(){
        if(!started && !stopped()){started=true;Mechanism.recording(true);}
        lastFrame=System.nanoTime();
    }
    void submit(int width,int height,float[] linear){recorder.submit(width,height,linear);submitted();}
    void submit(int width,int height,int[] pixels){recorder.submit(width,height,pixels);submitted();}
}
