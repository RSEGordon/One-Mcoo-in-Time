package dev.mcoo.time;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Settings for the drive dial. A running sequence takes a snapshot at shutter release. */
final class TimedDrive {
    enum Mode {
        LONG("长曝光"), INTERVAL("间隔拍摄"), LAPSE("延时摄影"), BURST("连拍");
        final String label;
        Mode(String label) { this.label=label; }
    }
    int interval=3, count=30, delay=1, nd, bulbSeconds=60, ae=2;
    int lapseSeconds=1, lapseFrames, captureRate=60;
    boolean intervalPhotos, trails, continuous, bulbTimer, slowQuick;
    int burst, stabilization;
    static final int[] BURST_FPS={0,3,8};

    private static String seconds(long ms) {
        return ms%1000==0?ms/1000+"s":ms/1000f+"s";
    }
    float slowEv(double reference,double seconds,float meter) {
        return nd==0 ? meter : (float)(Math.log(reference*seconds)/Math.log(2))-(nd-1);
    }

    static final class Run {
        final Mode mode;
        final long duration, interval;
        final int limit;
        final boolean trails, continuous, autoMeter, bulbGain, bulb;
        final String folder;
        final Capture.Format output;
        int completed, samples, width, height;
        long next, opened, previous, lastFrame, initialStep;
        float lockedPlane, lockedEv;
        boolean endBulb, ready, released;
        volatile boolean writeFailed;

        Run(Viewfinder v,boolean lapse,long now) {
            var settings=v.timing;
            var kit=v.kit;
            mode=lapse?Mode.LAPSE:settings.intervalPhotos?Mode.INTERVAL:settings.burst!=0?Mode.BURST:Mode.LONG;
            bulb=v.durationNs()<0;
            duration=bulb && settings.bulbTimer ? settings.bulbSeconds*1_000_000_000L : v.durationNs();
            bulbGain=bulb && settings.nd!=0 && !settings.trails;
            interval=mode==Mode.BURST?1_000_000_000L/BURST_FPS[settings.burst]:lapse && settings.slowQuick ? 1_000_000_000L/settings.captureRate : (lapse?settings.lapseSeconds:settings.interval)*1_000_000_000L;
            limit=mode==Mode.BURST?0:mode==Mode.LONG?1:lapse?(settings.slowQuick?0:settings.lapseFrames):settings.count;
            trails=settings.trails && v.shutter()<=4; continuous=mode==Mode.BURST || settings.continuous;autoMeter=mode==Mode.BURST || settings.ae!=0 && mode!=Mode.LONG;
            lockedPlane=v.af.plane; lockedEv=v.exposure();
            output=mode==Mode.LAPSE?(kit.log?Capture.Format.EXR_ONLY:Capture.Format.PNG):kit.selected();
            folder=mode==Mode.INTERVAL || mode==Mode.BURST?(mode==Mode.BURST?"BURST_":"INT_")+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS")):null;
            lastFrame=next=now;
        }
        boolean stacking() { return duration!=0; }
        boolean video() { return mode==Mode.LAPSE; }
        boolean done() { return released || limit!=0 && completed>=limit; }
        float elapsedGain() { return bulbGain ? Math.max(.001f,(previous-opened)*1e-9f) : 1; }
        void complete(long now) {
            completed++;
            samples=0; ready=false;
            // Keep cadence anchored to the first shot, skipping missed slots rather than bursting.
            next+=interval;
            if(next<now) next+=((now-next)/interval+1)*interval;
        }
        float sampleWeight(long now) {
            if(samples++==0) {opened=previous=now; return 1;}
            long until=duration>0?Math.min(now,opened+duration):now;
            ready=endBulb || (duration>0 && now-opened>=duration);
            long elapsed=Math.max(1,until-opened);
            long step=Math.max(1,until-previous);
            previous=until;
            if(samples==2) initialStep=step;
            return (float)step/(elapsed+initialStep);
        }
        String label(long now) {
            String progress=mode==Mode.LONG?"":("  "+completed+"/"+(limit==0?"∞":limit));
            if(samples>0 && bulb && duration>0) return String.format(Locale.ROOT,"BULB   剩余 %.1fs",Math.max(0,duration-(now-opened))/1e9);
            if(samples>0) return mode.label+progress+String.format(Locale.ROOT,"   %.1fs",(now-opened)/1e9)
                    +(duration<0?"  BULB":" / "+seconds((int)(duration/1_000_000L)));
            return mode.label+progress+String.format(Locale.ROOT,"   %.1fs",Math.max(0,next-now)/1e9);
        }
    }
}
