package dev.mcoo.time;

import java.awt.*;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;

/** Guide number at ISO 100. Gel coefficients are approximate linear RGB transmittances. */
final class Flash {
    enum Gel {
        CLEAR("无色",1,1,1), HALF_CTO("半橙  ½ CTO",1,.75f,.48f), CTO("暖橙  CTO",1,.52f,.23f),
        CTB("冷蓝  CTB",.65f,.82f,1), RED("红色",1,.055f,.025f), BLUE("蓝色",.24f,.44f,.90f),
        CYAN("青色",.065f,.88f,1), GREEN("绿色",.12f,1,.18f), MAGENTA("洋红",1,.08f,.57f);
        final String label;
        final float r,g,b;
        Gel(String name,float r,float g,float b){label=name;this.r=r;this.g=g;this.b=b;}
        Color swatch(){return new Color((float)Math.sqrt(r),(float)Math.sqrt(g),(float)Math.sqrt(b));}
    }
    static final String[] BEAMS={"广角  24 mm","标准  35 mm","中焦  50 mm","长焦  85 mm"};
    static final int[] HEAD={24,35,50,85};
    boolean enabled,open;
    private long recharge;
    boolean charging(){return System.nanoTime()<recharge;}
    void discharged(){
        recharge=System.nanoTime()+(long)(600_000_000+2_600_000_000L*Math.pow(2,-steps/3.));
    }
    int steps=6,beam=1;
    Gel gel=Gel.CLEAR;
    FlashUnit unit=FlashUnit.ZOOM;
    private int row;
    private CameraMemory memory;
    void load(CameraKit kit){
        memory=new CameraMemory(kit.memory,"flash."+kit.body);
        enabled=!kit.action() && memory.flag("on");
        var options=FlashUnit.options(kit.body);
        var saved=memory.option("unit",FlashUnit.ZOOM);
        unit=options.isEmpty()?FlashUnit.ZOOM:options.contains(saved)?saved:options.getFirst();
        steps=memory.get("thirds",kit.body==CameraKit.Body.INSTANT?0:6,0,21);
        beam=memory.get("beam",1,0,3);gel=memory.option("gel",Gel.CLEAR);open=false;
    }
    private void save(){memory.put("unit",unit);memory.put("on",enabled);memory.put("thirds",steps);memory.put("beam",beam);memory.put("gel",gel);}
    /** Toggle used by the compact phone-camera overlay. */
    void quickToggle(){enabled=!enabled;save();}
    void equip(CameraKit kit,FlashUnit next){
        if(!FlashUnit.options(kit.body).contains(next))return;
        unit=next;enabled=true;save();kit.save();
    }
    int head(){return unit.head(beam);}
    float red(){return gel.r;}
    float green(){return gel.g*(unit==FlashUnit.BULB?.79f:1);}
    float blue(){return gel.b*(unit==FlashUnit.BULB?.53f:1);}
    boolean available(Viewfinder v){return !v.kit.action() && v.session.dial==CameraMenu.Dial.PHOTO && Capture.recordingLabel()==null;}
    boolean fires(Viewfinder v){
        var job=Capture.drive();
        boolean auto=v.kit.body==CameraKit.Body.INSTANT && v.kit.ui.flag("paperAutoFlash");
        return (auto?v.shutter()<60:enabled) && available(v) && (job==null || job.mode==TimedDrive.Mode.LONG && job.frames==1 && job.stack==TimedDrive.Stack.OFF);
    }
    String power(){return "1/"+(1<<(steps/3))+(steps%3==0?"":" -"+(steps%3)+"/3");}
    String summary(){return enabled?power()+"  "+gel.label:"关闭";}
    static float energy(double gn,double t,int iso,int thirds,double sync,double nd){
        return (float)(Math.pow(gn/t,2)*(iso/100.)*sync*Math.pow(2,-thirds/3.-nd));
    }
    private double sync(Viewfinder v){return v.kit.body==CameraKit.Body.INSTANT?1:Math.min(1,250./Math.max(1,v.shutter()));}
    float strength(Viewfinder v){
        double t=v.aperture()*v.transmission();
        double nd=v.session.timing.fixedNd();
        if(v.session.timing.nd==TimedDrive.AUTO_ND){
            double base=4000*v.iso()/(100*t*t*(v.shutter()==0?1:v.shutter()));
            nd=Math.max(0,Math.log(base)/Math.log(2)-v.exposure());
        }
        return energy(unit.guideNumber(beam),t,v.iso(),steps,sync(v),nd);
    }
    void show(Viewfinder v){
        if(!available(v)){v.notify("闪光灯仅适用于静止照片");return;}
        open=true;row=0;v.menu=false;v.overlay.invalidate();
    }
    private void step(int d){
        switch(row){
            case 0 -> enabled=!enabled;
            case 1 -> steps=Math.clamp(steps-d,0,21);
            case 2 -> gel=Gel.values()[Math.floorMod(gel.ordinal()+d,Gel.values().length)];
            case 3 -> {if(unit==FlashUnit.ZOOM)beam=Math.clamp(beam+d,0,HEAD.length-1);}
        }
        save();
    }
    void key(int k){
        switch(k){
            case GLFW_KEY_F4,GLFW_KEY_ESCAPE,GLFW_KEY_TAB,GLFW_KEY_ENTER -> open=false;
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> row=Math.floorMod(row+(k==GLFW_KEY_UP?-1:1),4);
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> step(k==GLFW_KEY_LEFT?-1:1);
            case GLFW_KEY_SPACE -> {enabled=!enabled;save();}
        }
    }
    void click(int x,int y,int wheel,boolean back){
        if(back){open=false;return;}
        int n=Math.floorDiv(y-60,48);
        if(x>=14 && x<366 && n>=0 && n<4){row=n;step(wheel!=0?wheel:x<157?-1:1);}
        else if(wheel!=0)step(wheel);
        else if(y>=260 && y<292 && x>=19 && x<361){gel=Gel.values()[(x-19)/38];row=2;save();}
        else if(x<0 || x>=380 || y<0 || y>=366)open=false;
    }
    private static void label(Graphics2D g,String s,int x,int y,int size,Color c){
        g.setFont(new Font("SansSerif",Font.BOLD,size));g.setColor(c);g.drawString(s,x,y);
    }
    void paint(Graphics2D target,Viewfinder v,int w,int h){
        var g=(Graphics2D)target.create();
        var gold=new Color(255,187,62);var dark=new Color(18,21,26,245);
        try{
            g.translate(16,h/2-210);g.setColor(dark);g.fillRoundRect(0,0,380,420,18,18);
            label(g,"F4   /   "+unit.title,18,36,18,gold);label(g,"GN "+unit.guideNumber(beam)+"   ISO 100",226,35,14,Color.WHITE);
            String[] fields={"闪光灯","手动功率","灯头色片","覆盖范围"};
            String[] values={enabled?"开启":"关闭",power(),gel.label,unit==FlashUnit.ZOOM?BEAMS[beam]:"固定  "+head()+" mm"};
            if(unit==FlashUnit.BULB)fields[1]="透光比例";
            for(int i=0;i<4;i++){
                int y=60+i*48;var fg=i==row?Color.BLACK:Color.WHITE;
                g.setColor(i==row?gold:new Color(47,51,58));g.fillRoundRect(14,y,352,43,7,7);
                label(g,fields[i],26,y+28,16,fg);label(g,values[i],178,y+28,16,fg);
                if(i!=3 || unit==FlashUnit.ZOOM){label(g,"‹",139,y+28,22,fg);label(g,"›",342,y+28,22,fg);}
            }
            for(var filter:Gel.values()){
                int x=19+filter.ordinal()*38;g.setColor(filter.swatch());g.fillRoundRect(x+3,264,29,22,5,5);
                if(filter==gel){g.setColor(gold);g.drawRoundRect(x,261,35,28,6,6);}
            }
            double distance=Math.sqrt(strength(v)*(.2126*red()+.7152*green()+.0722*blue()));
            label(g,String.format(Locale.ROOT,"参考距离 %.1f m    %s    ISO %d",distance,v.value(Viewfinder.Setting.APERTURE),v.iso()),20,321,15,gold);
            label(g,(sync(v)<1?"高速同步衰减":"前帘同步")+"   ·   单张拍摄    录像与多帧合成不闪",20,349,14,Color.LIGHT_GRAY);
            label(g,"B 选灯    空格 开关    ← → 调节",20,396,14,Color.WHITE);
            g.setColor(gold);g.fillRoundRect(254,373,110,34,7,7);
            label(g,"Enter  完成",271,396,14,Color.BLACK);
        }finally{g.dispose();}
    }
}
