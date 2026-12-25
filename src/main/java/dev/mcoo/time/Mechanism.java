package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Mechanical feedback is display-only; film consumption belongs to the writer. */
final class Mechanism {
    private long mirrorUntil,windUntil,liftUntil,kick;
    void lift(long until){liftUntil=until;sound("mirror");}
    void cancelLift(){liftUntil=0;}
    boolean lifted(long now){return now<liftUntil;}
    float vibration(){
        float t=(System.nanoTime()-kick)*1e-9f;
        return t>=0 && t<.15f?(float)(.00031*Math.sin(185*t)*Math.exp(-28*t)):0;
    }
    private boolean delayedReturn;
    private static final String[] CLICKS={"shutter_1","shutter_2","shutter_3"};
    private int nextClick;
    private float returnVolume;

    // Called once per accepted exposure, before any render samples or tiles.
    void digitalRelease(CameraKit kit,TimedDrive.Run job){
        if(kit.body!=CameraKit.Body.DIGITAL || kit.shutterSound==0)return;
        if(job!=null && (job.video() || job.tiles!=null && job.completed>0))return;
        float volume=kit.shutterSound==1?.25f:.65f;
        if(job!=null && (job.bulb || job.duration>=250_000_000L)){
            returnVolume=volume;
            play("shutter_open",volume);
        }else{
            if(job!=null && job.mode==TimedDrive.Mode.BURST)volume*=.8f;
            play(CLICKS[nextClick],volume);
            nextClick=(nextClick+1)%CLICKS.length;
        }
    }
    void digitalReturn(){
        if(returnVolume==0)return;
        play("shutter_close",returnVolume);
        returnVolume=0;
    }
    private static void sound(String cue){
        if(CameraKit.INSTANCE.sounds)play(cue,.7f);
    }
    static void focus(){if(CameraKit.INSTANCE.focusSound)play("focus",.45f);}
    static void recording(boolean start){if(CameraKit.INSTANCE.ui.get("recSound",1,0,1)==1)play(start?"rec_start":"rec_stop",.55f);}
    private static void play(String cue,float volume){
        var id=Identifier.fromNamespaceAndPath("one_mcoo_in_time",cue);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id),1,volume));
    }
    static void eject(){Minecraft.getInstance().execute(()->sound("eject"));}
    void release(CameraKit kit,double shutter){
        if(kit.body!=CameraKit.Body.FILM)return;
        boolean raised=liftUntil>0 && System.nanoTime()-liftUntil<250_000_000L;
        liftUntil=0;
        if(kit.rangefinder() || kit.waist())sound("curtain");
        else {
            delayedReturn=shutter<=4;
            mirrorUntil=System.nanoTime()+115_000_000L;
            kick=!raised && shutter<=60?System.nanoTime():0;
            sound(raised?"curtain":delayedReturn?"slr_open":"mirror");
        }
    }
    boolean black(long now){return mirrorUntil!=0 && (now<mirrorUntil || Capture.drive()!=null || Capture.exposing());}
    boolean winding(long now){return now<windUntil;}
    float progress(long now){return Math.clamp(1-(windUntil-now)/(float)windDuration,0f,1f);}
    void tick(){if(mirrorUntil!=0 && !black(System.nanoTime())){mirrorUntil=0;if(delayedReturn)sound("slr_close");}}
    private long windDuration=545_000_000L;
    void wind(){
        windDuration=CameraKit.INSTANCE.remaining()<=3?760_000_000L:545_000_000L;
        windUntil=System.nanoTime()+windDuration;sound("wind");
    }
    static void motor(){Minecraft.getInstance().execute(()->sound("motor"));}
    String blocked(CameraKit kit){
        if(kit.body!=CameraKit.Body.FILM)return null;
        long now=System.nanoTime();
        if(black(now) || Capture.busy())return "快门忙";
        if(winding(now))return "正在过片";
        if(kit.needsWind())return "按 V 过片上弦";
        return null;
    }
}
