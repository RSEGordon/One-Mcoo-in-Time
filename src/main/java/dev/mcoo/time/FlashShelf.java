package dev.mcoo.time;

import java.awt.*;
import static org.lwjgl.glfw.GLFW.*;

/** The bag selects equipment; the F4 panel edits its exposure settings. */
final class FlashShelf {
    private static final int ADJUST=90, PITCH=72;
    private static final Color GOLD=new Color(255,187,65),INK=new Color(19,22,27),DIM=new Color(177,188,201);
    static int hit(CameraKit.Body body,int x,int y){
        if(y>=417 && y<459 && x>=523 && x<720)return 20;
        if(x<390 || x>=720)return -1;
        if(y>=348 && y<394)return ADJUST;
        int i=Math.floorDiv(y-105,PITCH);
        return i>=0 && i<FlashUnit.options(body).size() && (y-105)%PITCH<65?i:-1;
    }
    static boolean key(Viewfinder v,int key){
        if(key==GLFW_KEY_F4){choose(v,ADJUST);return true;}
        if(key!=GLFW_KEY_UP && key!=GLFW_KEY_DOWN)return false;
        var list=FlashUnit.options(v.kit.body);
        choose(v,Math.floorMod(list.indexOf(v.flash.unit)+(key==GLFW_KEY_UP?-1:1),list.size()));
        return true;
    }
    static void choose(Viewfinder v,int hit){
        var list=FlashUnit.options(v.kit.body);
        if(hit>=0 && hit<list.size())v.flash.equip(v.kit,list.get(hit));
        if(hit==ADJUST && v.flash.available(v)){v.equipment.open=false;v.flash.show(v);}
        v.overlay.invalidate();
    }
    private static void text(Graphics2D g,String s,int x,int y,int size,Color color){
        g.setFont(new Font("SansSerif",Font.BOLD,size));g.setColor(color);g.drawString(s,x,y);
    }
    static void draw(Graphics2D g,Viewfinder v,int hover){
        var flash=v.flash;var unit=flash.unit;var list=FlashUnit.options(v.kit.body);
        g.setPaint(new GradientPaint(18,105,new Color(68,79,91),310,332,INK));g.fillRoundRect(18,105,356,228,12,12);
        g.setColor(new Color(0,0,0,95));g.fillOval(98,302,195,18);
        if(unit==FlashUnit.BULB){
            g.setColor(INK);g.fillRoundRect(176,246,40,62,10,10);
            g.setPaint(new RadialGradientPaint(196,205,89,new float[]{0,.42f,.83f,.95f,1},
                    new Color[]{Color.WHITE,new Color(255,228,172),new Color(130,126,122),Color.WHITE,Color.GRAY}));
            g.fillOval(107,116,178,178);g.setColor(new Color(76,61,44));g.fillRoundRect(183,215,26,27,6,6);
            g.setColor(new Color(255,251,220));g.fillOval(170,174,52,56);
            g.setColor(new Color(194,132,52));g.drawPolyline(new int[]{187,181,207,184,210,201},new int[]{216,208,202,195,190,182},6);
        }else{
            boolean zoom=unit==FlashUnit.ZOOM,instant=v.kit.body==CameraKit.Body.INSTANT;
            int w=zoom?166:132,x=196-w/2,y=zoom?128:164;
            g.setColor(Color.GRAY);g.fillRect(167,292,58,16);
            g.setColor(instant?new Color(226,215,191):INK);g.fillRoundRect(x+12,y+48,w-24,249-y,16,16);
            g.fillRoundRect(x,y,w,86,13,13);
            g.setPaint(new GradientPaint(x,y+10,Color.WHITE,x,y+73,unit==FlashUnit.SOFT?Color.WHITE:new Color(178,198,212)));
            g.fillRoundRect(x+10,y+10,w-20,60,8,8);
            g.setColor(new Color(94,103,112,75));for(int n=0;n<10;n++)g.drawLine(x+14,y+15+5*n,x+w-14,y+15+5*n);
            g.setColor(new Color(92,28,30));g.fillRoundRect(163,251,66,27,7,7);
            if(zoom)text(g,"MCOO  /  Z",150,235,15,DIM);
        }
        text(g,unit.title,25,364,20,Color.WHITE);text(g,unit.description,25,392,15,DIM);
        text(g,flash.enabled?"已开启   ·   "+flash.power()+"   "+flash.gel.label:"已关闭   ·   F4 调整开关",25,438,16,GOLD);
        for(int i=0;i<list.size();i++){
            var entry=list.get(i);int y=105+i*PITCH;boolean active=unit==entry;
            g.setColor(active?GOLD:hover==i?new Color(67,78,89):new Color(39,44,52));g.fillRoundRect(390,y,330,65,8,8);
            text(g,entry.title,406,y+26,17,active?INK:Color.WHITE);text(g,entry.spec,406,y+50,14,active?INK:DIM);
            if(active)text(g,"✓",687,y+35,19,INK);
        }
        g.setColor(hover==ADJUST?GOLD:new Color(52,61,71));g.fillRoundRect(390,348,330,46,8,8);
        text(g,flash.available(v)?"F4    闪光设置   ›":"仅静止照片可调节闪光",406,377,16,hover==ADJUST?INK:Color.WHITE);
        text(g,"↑ ↓ 装上并开启",390,443,14,DIM);
    }
}
