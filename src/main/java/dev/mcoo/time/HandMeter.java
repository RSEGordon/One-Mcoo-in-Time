package dev.mcoo.time;

import java.awt.*;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;

/** A reflected-light reading held independently of the shutter and aperture dials. */
final class HandMeter {
    boolean open,requested;
    float held=Float.NaN;
    private int index,first;
    private float[] stops;
    void show(Viewfinder v){
        open=true;requested=false;held=Float.NaN;
        stops=v.stops();first=java.util.Arrays.binarySearch(stops,v.maxAperture());index=v.reading().stop();
    }
    void close(){open=requested=false;}
    void step(int d){index=Math.clamp(index+d,first,stops.length-1);}
    void measure(Viewfinder v){
        var hist=v.histogram;float previous=hist.correction;
        hist.sampled=0;hist.sample(v);held=hist.correction;
        hist.correction=previous;requested=false;v.overlay.invalidate();
    }
    void key(int k){
        switch(k){
            case GLFW_KEY_ESCAPE,GLFW_KEY_J,GLFW_KEY_U,GLFW_KEY_TAB -> close();
            case GLFW_KEY_SPACE,GLFW_KEY_ENTER -> requested=true;
            case GLFW_KEY_LEFT,GLFW_KEY_DOWN -> step(-1);
            case GLFW_KEY_RIGHT,GLFW_KEY_UP -> step(1);
        }
    }
    void click(int x,int y,boolean right){
        if(right || Math.abs(x)>176 || Math.abs(y)>201){close();return;}
        if(y>=99 && y<145 && Math.abs(x)<162){if(x<53)requested=true;else close();}
        if(y>=-26 && y<=31 && Math.abs(x)>111)step(x>0?1:-1);
    }
    private static void text(Graphics2D g,String s,int x,int y,int size,Color color){
        g.setFont(new Font("SansSerif",Font.BOLD,size));g.setColor(color);g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,y);
    }
    void paint(Graphics2D target,Viewfinder v,int w,int h){
        var g=(Graphics2D)target.create();
        try{
            g.translate(w-189,h/2);
            var ink=new Color(30,36,30);var ivory=new Color(239,234,210);var amber=new Color(246,167,67);
            g.setColor(new Color(0,0,0,110));g.fillRoundRect(-171,-195,352,402,38,38);
            g.setColor(new Color(40,41,40));g.fillRoundRect(-176,-201,352,402,38,38);
            text(g,"REFLECTED   /   反射式测光表",0,-164,17,ivory);
            g.setColor(new Color(180,192,158));g.fillRoundRect(-166,-145,332,210,12,12);
            text(g,"ISO "+v.iso()+"     "+v.kit.meterName()+"     "+v.value(Viewfinder.Setting.EV)+" EV",0,-113,15,ink);
            boolean read=Float.isFinite(held);
            text(g,requested?"测量中":read?String.format(Locale.ROOT,"EV100  %.1f    HOLD",11.966-held):"对准场景，按下测光键",0,-75,19,ink);
            text(g,"光圈",-66,-29,13,ink);text(g,"建议快门",64,-29,13,ink);
            text(g,"‹",-137,14,26,ink);text(g,"›",137,14,26,ink);
            text(g,v.iris(stops[index]),-65,14,26,ink);
            text(g,read?v.recommendation(held,stops[index]):"—",65,14,26,ink);
            text(g,"机身    "+v.value(Viewfinder.Setting.APERTURE)+"    "+v.value(Viewfinder.Setting.SHUTTER),0,47,15,ink);
            g.setColor(amber);g.fillRoundRect(-162,99,207,46,12,12);
            text(g,"Space   测光 / 重测",-58,128,16,ink);
            g.setColor(new Color(78,80,78));g.fillRoundRect(54,99,108,46,12,12);text(g,"J  收起",108,128,16,ivory);
            text(g,"滚轮试算光圈  ·  收表后手动设置机身",0,177,14,ivory);
        }finally{g.dispose();}
    }
}
