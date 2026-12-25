package dev.mcoo.time;

/** Relative to the pack's reference exposure: f/4, 1/250, ISO 100. */
final class Exposure {
    enum Mode { A, M, S, P, AUTO }
    static final String[] NAMES={"A  光圈优先","M  手动曝光","S  快门优先","P  程序自动","AUTO  全自动"};
    static final int[] MINIMUM={0,15,30,60,125,250,500,1000,2000,4000};
    static final int[] ISOS={50,64,80,100,125,160,200,250,320,400,500,640,800,1000,1250,1600,2000,2500,3200,4000,5000,6400,8000,10000,12800,16000,20000,25600,32000,40000,51200,64000,80000,102400,128000,160000,204800};
    static final int BASE=3, AUTO_MAX=21;
    static String isoName(int i) {int n=ISOS[i];return (n<100?"L ":n>51200?"H ":"ISO ")+n;}
    static final int[] ZEBRA={0,70,75,80,85,90,95,100};
    Mode mode=Mode.A;
    int minIso=BASE, maxIso=AUTO_MAX, minSpeed, zebra;
    float zebraLevel() {return ZEBRA[zebra]/100f;}
    boolean autoIso, locked;
    int signal;
    static final String[] MONITORS={"标准","伪色 · 显示信号 %","RAW 溢出","暗部警告","波形图","RGB Parade","矢量示波器","分通道溢出"};
    static final String[] GUIDES={"三分线","黄金分割","对角线","中心十字","安全框 90%"};
    static final String[] SENSORS={"全画幅 36 mm","APS-C 23.5 mm","M4/3 17.3 mm"};
    static final float[] WIDTHS={36,23.5f,17.3f};
    int monitor,guide,sensor,tint,customK=5600;
    boolean rgb,monitorLut;
    int ei;
    void store(CameraMemory m){
        m.put("ei",ei);m.put("monitorLut",monitorLut);
        m.put("monitor",monitor);m.put("guide",guide);m.put("sensor",sensor);m.put("tint",tint);m.put("customK",customK);m.put("rgb",rgb);
    }
    void restore(CameraMemory m){
        ei=m.get("ei",0,-9,9);monitorLut=m.flag("monitorLut");
        monitor=m.get("monitor",0,0,MONITORS.length-1);guide=m.get("guide",0,0,GUIDES.length-1);
        sensor=m.get("sensor",0,0,WIDTHS.length-1);tint=m.get("tint",0,-15,15);customK=m.get("customK",5600,2000,12000);rgb=m.flag("rgb");
    }
    float lockedMeter;
    boolean fixedTime() { return mode==Mode.M || mode==Mode.S; }
    boolean fixedIris() { return mode==Mode.M || mode==Mode.A; }
    boolean automatic() { return mode==Mode.AUTO || autoIso; }
    void lock(float meter) { lockedMeter=meter; locked=!locked; }
    record Reading(int stop,int speed,int iso) {}
    static Reading instant(int iso,float target){
        double speed=4000.*iso/(100*64*Math.pow(2,target));
        double[] speeds=CameraSession.SPEEDS;
        return new Reading(CameraSession.F8,nearest(speeds,speed,java.util.Arrays.binarySearch(speeds,1.)),iso);
    }
    // Slight screen brightness cue for stopped-down viewing, never a shutter/ISO simulation.
    static float finderEv(float aperture,float maximum,boolean waist){
        double stops=2*Math.log(Math.max(1,aperture/maximum))/Math.log(2);
        return (float)(-Math.min(1,stops/6)*(waist?.10:.32));
    }
    private record Inputs(float[] stops,double[] speeds,int first,int stop,int speed,int mm,int fixedIso,float target,
                          Mode mode,boolean autoIso,int minIso,int maxIso,int minSpeed,int slowest) {}
    private Inputs previous;
    private Reading result;

    static int nearest(double[] dial,double value,int first) {
        for(int i=first+1;i<dial.length;i++) if(value*value<dial[i-1]*dial[i]) return i-1;
        return dial.length-1;
    }
    private static int nearestStop(float[] stops,double f,int first) {
        for(int i=first+1;i<stops.length;i++) if(f*f<stops[i-1]*stops[i]) return i-1;
        return stops.length-1;
    }
    private int nearestIso(double iso) {
        for(int i=minIso+1;i<=maxIso;i++) if(iso*iso<(double)ISOS[i-1]*ISOS[i]) return ISOS[i-1];
        return ISOS[maxIso];
    }
    Reading solve(float[] stops,double[] speeds,int first,int stop,int speed,int mm,int fixedIso,float target) {
        return solve(stops,speeds,first,stop,speed,mm,fixedIso,target,java.util.Arrays.binarySearch(speeds,1.0));
    }
    Reading solve(float[] stops,double[] speeds,int first,int stop,int speed,int mm,int fixedIso,float target,int slowest) {
        var last=previous;
        if(last!=null && last.stops==stops && last.speeds==speeds && last.first==first && last.stop==stop
                && last.speed==speed && last.mm==mm && last.fixedIso==fixedIso && last.target==target
                && last.mode==mode && last.autoIso==autoIso && last.minIso==minIso && last.maxIso==maxIso
                && last.minSpeed==minSpeed && last.slowest==slowest)return result;
        var input=new Inputs(stops,speeds,first,stop,speed,mm,fixedIso,target,mode,autoIso,minIso,maxIso,minSpeed,slowest);
        double light=4000/Math.pow(2,target);
        int iso=automatic()?ISOS[minIso]:fixedIso;
        double floor=MINIMUM[minSpeed]==0?Math.max(30,mm):MINIMUM[minSpeed];
        if(!fixedIris()) {
            // Program line: share exposure changes between shutter and aperture until
            // the hand-held floor or the lens limit is reached.
            double desired=mode==Mode.S?Math.max(.001,speeds[speed]):Math.max(floor,Math.sqrt(light*iso/100*250/16));
            stop=nearestStop(stops,Math.sqrt(light*iso/100/desired),first);
        }
        double base=light/(stops[stop]*stops[stop]);
        if(automatic()) {
            double wanted=fixedTime()?speeds[speed]:floor;
            iso=nearestIso(100*wanted/base);
        }
        if(!fixedTime()) speed=nearest(speeds,base*iso/100,slowest);
        previous=input;
        return result=new Reading(stop,speed,iso);
    }
}
