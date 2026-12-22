package dev.mcoo.time;

import net.minecraft.client.Minecraft;

final class VideoBench {
    private static int t,frames;
    private static long start;
    private static Viewfinder v;
    private static void mark(){frames=v.sampleSeed;start=System.nanoTime();}
    private static void print(String mode){System.out.println("STABLE "+mode+" render FPS "+(v.sampleSeed-frames)*1e9/(System.nanoTime()-start));}
    static void tick(Minecraft mc){
        switch(++t){
            case 40 -> {
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);
                v.kit.fps=60;v.kit.log=false;v.kit.recordAudio=true;v.kit.curve=CameraCurve.SONY;
                v.session.af.manualDistance(5);v.session.timing=new TimedDrive();v.session.ae.mode=Exposure.Mode.A;
                mc.options.framerateLimit().set(240);mc.options.enableVsync().set(false);
            }
            case 74 -> mark();
            case 134 -> {print("idle");v.capture.toggleRecording();mark();}
            case 234 -> {print("MP4");v.capture.toggleRecording();}
            case 268 -> {v.kit.log=true;v.capture.toggleRecording();mark();}
            case 368 -> {print("Log");v.capture.toggleRecording();}
            case 425 -> {System.out.println("STABLE done");mc.stop();}
        }
    }
}
