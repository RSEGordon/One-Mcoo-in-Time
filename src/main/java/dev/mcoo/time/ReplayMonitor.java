package dev.mcoo.time;

/** Viewfinder aids belong to the current preview, never to the saved camera or export. */
public record ReplayMonitor(boolean peaking,boolean focusBand,int zebra) {
    public static final ReplayMonitor OFF=new ReplayMonitor(false,false,0);
    public static int levels(){return Exposure.ZEBRA.length;}
    public static String label(int index){return index==0?"关":Exposure.ZEBRA[index]+"%";}
    public ReplayMonitor {zebra=Math.clamp(zebra,0,levels()-1);}
    float threshold(){return Exposure.ZEBRA[zebra]/100f;}
    boolean active(){return peaking || focusBand || zebra!=0;}
}
