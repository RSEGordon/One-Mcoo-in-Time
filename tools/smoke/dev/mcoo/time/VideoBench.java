package dev.mcoo.time;

import net.minecraft.client.Minecraft;

final class VideoBench {
    private static int t,frames;
    private static long start;
    private static Viewfinder v;
    private static void pan(){
        v.mount.reset();v.mount.rotate(-12,0,1,0);v.mount.saveStart();
        v.mount.rotate(24,0,1,0);v.mount.saveEnd();v.mount.playing=System.nanoTime();
    }
    private static void mark(){frames=v.sampleSeed;start=System.nanoTime();}
    private static void print(String mode){System.out.println("STABLE "+mode+" render FPS "+(v.sampleSeed-frames)*1e9/(System.nanoTime()-start));}
    private static void checkSaved(int width,int height){
        if(LogRecorder.finishing){t--;return;}
        if(LogRecorder.lastSaved==null)throw new AssertionError("video missing: "+Capture.status);
        try{
            var d=new MediaEdit(LogRecorder.lastSaved,0,0,0,0,0,0,null).probe();
            if(d.width()!=width || d.height()!=height || Math.abs(d.seconds()-5)>.65)throw new AssertionError(d);
            System.out.println("STABLE saved "+d);LogRecorder.lastSaved=null;
        }catch(Exception e){throw new AssertionError(e);}
    }
    private static int w,h;
    static void tick(Minecraft mc){
        switch(++t){
            case 40 -> {
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);
                var target=mc.gameRenderer.mainRenderTarget();
                w=target.width;h=target.height;
                System.out.println("STABLE window "+target.width+" x "+target.height);
                v.kit.fps=60;v.kit.log=false;v.kit.recordAudio=true;v.kit.curve=CameraCurve.SONY;
                v.kit.lens=LensSpec.SWIRL;v.fitLens();v.kit.videoSize(0);v.kit.videoAspect(0);LogRecorder.lastSaved=null;
                v.session.af.manualDistance(5);v.session.timing=new TimedDrive();v.session.ae.mode=Exposure.Mode.A;
                mc.options.framerateLimit().set(240);mc.options.enableVsync().set(false);
            }
            case 74 -> mark();
            case 134 -> {print("idle");pan();v.capture.toggleRecording();mark();}
            case 234 -> {print("MP4");v.capture.toggleRecording();}
            case 260 -> checkSaved(w,h);
            case 268 -> {v.kit.log=true;v.kit.fps=30;pan();v.capture.toggleRecording();mark();}
            case 368 -> {print("Log30");v.capture.toggleRecording();}
            case 400 -> checkSaved(w,h);
            case 410 -> {v.kit.fps=60;v.kit.recordAudio=false;pan();v.capture.toggleRecording();mark();}
            case 510 -> {print("Log60");v.capture.toggleRecording();}
            case 542 -> checkSaved(w,h);
            case 550 -> {v.kit.videoSize(2);v.kit.fps=30;v.kit.recordAudio=true;pan();v.capture.toggleRecording();mark();}
            case 610 -> net.minecraft.client.Screenshot.grab(mc.gameDirectory,"record113.png",mc.gameRenderer.mainRenderTarget(),1,c->{});
            case 650 -> {print("1920 Log30");v.capture.toggleRecording();}
            case 680 -> checkSaved(Math.min(1920,w),w<=1920?h:2*(int)Math.round(960.*h/w));
            case 690 -> {v.kit.videoSize(4);v.kit.fps=60;pan();v.capture.toggleRecording();mark();}
            case 790 -> {print("1280 Log60");v.capture.toggleRecording();}
            case 820 -> checkSaved(Math.min(1280,w),w<=1280?h:2*(int)Math.round(640.*h/w));
            case 830 -> {
                if(mc.gameRenderer.mainRenderTarget().width!=w)throw new AssertionError("restore original size");
                System.out.println("STABLE done");mc.stop();
            }
        }
    }
}
