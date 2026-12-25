package dev.mcoo.time;

/** Live camera controls only. Replay keyframes retain their own clock. */
final class CineControls {
    static final int[] ANGLES={0,45,90,144,172,180,216,270,360};
    int angle,seconds=3,guide,readout;
    private double yaw;
    private long previous;
    float skew;
    void scan(double heading,long now,float span,int fps){
        double dt=(now-previous)*1e-9;
        double delta=Math.IEEEremainder(heading-yaw,Math.PI*2);
        skew=readout==0 || dt<=0 || dt>.2 || Math.abs(delta)>.5?0:
                (float)Math.clamp(delta/dt*Math.min(readout*.001,1./fps)/Math.max(.01,span),-.13,.13);
        previous=now;yaw=heading;
    }
    float a,b;
    private float first,last;
    private long start;
    static double speed(int fps,int degrees){return 360.0*fps/degrees;}
    static float interpolate(float a,float b,double t){
        double f=t*t*(3-2*t);
        return (float)(1/((1-f)/a+f/b));
    }
    void cancel(){start=0;}
    void mark(Focus focus,boolean second){
        if(second)b=focus.plane;else a=focus.plane;
        start=0;
    }
    void pull(Viewfinder v,boolean reverse){
        if(!v.videoFraming()){v.notify("请切换到视频模式");return;}
        if(!(a>0 && b>0)){v.notify("请先标记 A 和 B");return;}
        first=reverse?b:a;last=reverse?a:b;
        start=System.nanoTime();
        v.session.af.manualDistance(first);
    }
    void update(Viewfinder v){
        if(start==0)return;
        if(!v.videoFraming() || !v.session.af.manual()){start=0;return;}
        double t=Math.clamp((System.nanoTime()-start)*1e-9/seconds,0.,1.);
        v.session.af.manualDistance(interpolate(first,last,t));
        if(t>=1)start=0;
    }
}
