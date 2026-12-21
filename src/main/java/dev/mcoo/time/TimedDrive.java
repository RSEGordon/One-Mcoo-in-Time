package dev.mcoo.time;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Settings for the drive dial. A running sequence takes a snapshot at shutter release. */
final class TimedDrive {
    enum Mode {
        LONG("长曝光"), INTERVAL("间隔拍摄"), LAPSE("延时摄影"), BURST("连拍"), BRACKET("包围拍摄");
        final String label;
        Mode(String label) { this.label=label; }
    }
    int interval=3, count=30, delay=1, nd, bulbSeconds=60, ae=2;
    int lapseSeconds=1, lapseFrames, captureRate=60;
    boolean intervalPhotos, trails, continuous, bulbTimer, slowQuick;
    int burst, stabilization;
    int size, aspect, noise;
    static final int[] EDGES={0,1920,2560,3840,3840,7680,7680};
    static final double[] RATIOS={0,1.5,4./3,1,16./9,2.39,2./3,3./4,9./16,4./5};
    static final String[] ASPECTS={"原生","3:2","4:3","1:1","16:9","2.39:1","竖 2:3","竖 3:4","竖 9:16","竖 4:5"};
    int landscape,portrait=6;
    static final int[] SAMPLES={1,4,8,16};
    enum Stack {
        OFF("关"), EXPOSURE("曝光包围"), HDR("HDR 合成"), FOCUS("焦点包围"), DEPTH("景深合成");
        final String title;
        Stack(String title){this.title=title;}
        boolean separate(){return this==EXPOSURE || this==FOCUS;}
        boolean focus(){return this==FOCUS || this==DEPTH;}
    }
    Stack stack=Stack.OFF;
    int step=2, planes=5, span=2;
    boolean processed() {return size!=0 || noise!=0 || stack!=Stack.OFF;}
    static final int[] BURST_FPS={0,3,8};

    private static String seconds(long ms) {
        return ms%1000==0?ms/1000+"s":ms/1000f+"s";
    }
    static final int AUTO_ND=17;
    static String ndLabel(int nd){return nd==0?"无 ND":nd==AUTO_ND?"自动 ND":"ND "+nd+" 档";}
    int fixedNd(){return nd==AUTO_ND?0:nd;}

    static final class Run {
        final Mode mode;
        final int edge,frames,scale;
        final TileFrame tiles;
        final Stack stack;
        final int step,planes,span;
        final Exposure.Reading reading;
        final int kelvin;
        int warmup;
        final long duration, interval;
        final int limit;
        final boolean trails, continuous, autoMeter, bulbGain, bulb;
        final String folder;
        final Capture.Format output;
        int completed, samples, width, height;
        long next, opened, previous, lastFrame, initialStep;
        float shutterFraction;
        final MotionSample motion=new MotionSample();
        float lockedPlane, lockedEv;
        final float minimum;
        boolean endBulb, ready, released;
        volatile boolean writeFailed;

        Run(Viewfinder v,boolean lapse,long now) {
            var settings=v.session.timing;
            minimum=v.session.af.minimum;
            var kit=v.kit;
            stack=kit.digital() && !lapse && !settings.intervalPhotos && settings.burst==0?settings.stack:Stack.OFF;
            step=settings.step;planes=settings.planes;span=settings.span;
            mode=lapse?Mode.LAPSE:settings.intervalPhotos?Mode.INTERVAL:settings.burst!=0?Mode.BURST:stack.separate()?Mode.BRACKET:Mode.LONG;
            boolean single=(mode==Mode.LONG || mode==Mode.BRACKET) && kit.digital();
            edge=single?EDGES[settings.size]:0;
            scale=single && (settings.size==4 || settings.size==6)?2:1;
            var window=net.minecraft.client.Minecraft.getInstance().getWindow();
            tiles=edge==7680?new TileFrame(window.getWidth(),window.getHeight()):null;
            reading=single?v.reading():null;kelvin=v.kelvin();
            warmup=edge==0?0:3;
            bulb=v.durationNs()<0;
            duration=bulb && settings.bulbTimer ? settings.bulbSeconds*1_000_000_000L : v.durationNs();
            frames=stack==Stack.HDR?3:stack==Stack.DEPTH?planes:stack.separate()?1:single && duration==0?SAMPLES[settings.noise]:1;
            bulbGain=bulb && settings.nd!=AUTO_ND && !settings.trails;
            interval=mode==Mode.BURST?1_000_000_000L/BURST_FPS[settings.burst]:lapse && settings.slowQuick ? 1_000_000_000L/settings.captureRate : (lapse?settings.lapseSeconds:settings.interval)*1_000_000_000L;
            limit=stack.separate()?(stack.focus()?planes:3):tiles!=null?TileFrame.COUNT:mode==Mode.BURST?0:mode==Mode.LONG?1:lapse?(settings.slowQuick?0:settings.lapseFrames):settings.count;
            trails=settings.trails && duration!=0 && v.shutter()<=4;
            continuous=tiles==null && stack==Stack.OFF && (mode==Mode.BURST || settings.continuous);
            autoMeter=mode==Mode.BURST || settings.ae!=0 && !single && mode!=Mode.LONG;
            lockedPlane=v.session.af.plane; lockedEv=v.exposure();
            output=mode==Mode.LAPSE?(kit.log?Capture.Format.EXR_ONLY:Capture.Format.PNG):kit.selected();
            String prefix=switch(mode){case INTERVAL->"INT_";case BURST->"BURST_";case BRACKET->stack.focus()?"FOCUS_":"EV_";default->null;};
            folder=prefix==null?null:prefix+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
            lastFrame=next=now;
        }
        int offsetEV() {return stack==Stack.EXPOSURE?(completed-1)*step:stack==Stack.HDR?(samples-1)*step:0;}
        float plane(float fallback) {
            if(!stack.focus())return fallback;
            int i=stack.separate()?completed:samples;
            return (float)Math.clamp(lockedPlane*Math.pow(2,span*(2.*i/(planes-1)-1)),minimum,10000);
        }
        boolean stacking() { return duration!=0 || frames>1; }
        boolean video() { return mode==Mode.LAPSE; }
        boolean done() { return released || limit!=0 && completed>=limit; }
        float elapsedGain() { return bulbGain ? Math.max(.001f,(previous-opened)*1e-9f) : 1; }
        void complete(long now) {
            completed++;
            samples=0; ready=false;
            if(tiles!=null){warmup=3;next=now;return;}
            if(stack.separate()){next=now;return;}
            // Keep cadence anchored to the first shot, skipping missed slots rather than bursting.
            next+=interval;
            if(next<now) next+=((now-next)/interval+1)*interval;
        }
        float sampleWeight(long now) {
            if(frames>1) {ready=++samples>=frames;return 1f/samples;}
            if(samples++==0) {opened=previous=now; return 1;}
            long until=duration>0?Math.min(now,opened+duration):now;
            ready=endBulb || (duration>0 && now-opened>=duration);
            long elapsed=Math.max(1,until-opened);
            long step=Math.max(1,until-previous);
            shutterFraction=Math.clamp((float)step/Math.max(1,now-previous),0f,1f);
            previous=until;
            if(samples==2) initialStep=step;
            return (float)step/(elapsed+initialStep);
        }
        String label(long now) {
            if(tiles!=null)return "8K   分块渲染   "+(completed+1)+" / "+limit;
            if(stack!=Stack.OFF)return stack.title+"   "+(stack.separate()?completed:samples)+" / "+(stack.separate()?limit:frames);
            if(frames>1) return "多帧降噪   "+samples+" / "+frames;
            if(edge!=0 && duration==0) return "静帧渲染   "+edge+" px";
            String progress=mode==Mode.LONG?"":("  "+completed+"/"+(limit==0?"∞":limit));
            if(samples>0 && bulb && duration>0) return String.format(Locale.ROOT,"BULB   剩余 %.1fs",Math.max(0,duration-(now-opened))/1e9);
            if(samples>0) return mode.label+progress+String.format(Locale.ROOT,"   %.1fs",(now-opened)/1e9)
                    +(duration<0?"  BULB":" / "+seconds((int)(duration/1_000_000L)));
            return mode.label+progress+String.format(Locale.ROOT,"   %.1fs",Math.max(0,next-now)/1e9);
        }
    }
}
