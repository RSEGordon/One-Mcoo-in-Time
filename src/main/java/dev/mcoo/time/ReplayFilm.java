package dev.mcoo.time;

import java.util.Arrays;
import java.util.List;

/** Replay emulsion is independent of the player's loaded rolls, exposure and lens choice. */
public record ReplayFilm(String stockId,int grain,int halo) {
    public static final List<String> STOCKS=Arrays.stream(Stock.values()).filter(s->s.medium!=Medium.PAPER).map(Enum::name).toList();
    public static final ReplayFilm OFF=new ReplayFilm("",100,100);
    public ReplayFilm {
        if(stockId==null || !STOCKS.contains(stockId))stockId="";
        grain=Math.clamp(grain,0,200);halo=Math.clamp(halo,0,200);
    }
    public boolean enabled(){return !stockId.isEmpty();}
    Stock stock(){return enabled()?Stock.valueOf(stockId):null;}
    public String label(){return enabled()?stock().name:"关闭 · 数码";}
    public String description(){
        if(!enabled())return "";
        var s=stock();return s.medium.label+" · "+(s.chroma==0?"黑白":s.contrast>1.3?"高反差":s.contrast<1?"柔和":"标准")+" · ISO "+s.iso;
    }
    public static String group(String id){return Stock.valueOf(id).medium.label;}
    public static String name(String id){return Stock.valueOf(id).name;}
    public static int previewFrame(double tick,double fps){return (int)Math.floor(tick*ReplayExposure.fps(fps)/20.+.00001);}
}
