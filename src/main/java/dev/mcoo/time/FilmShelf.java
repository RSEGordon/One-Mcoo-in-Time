package dev.mcoo.time;

import java.awt.*;
import static dev.mcoo.time.CameraKit.*;

/** Cartridge art is generated from the selected film; 120 uses a paper-backed spool. */
final class FilmShelf {
    private static final Color GOLD=new Color(255,190,75),WHITE=new Color(248,245,238),INK=new Color(19,20,24);
    private static final int[] COLORS={0xffbb43,0xe48e45,0x73a7b8,0xf5d586,0xffc23f,0x72c986,
            0xbfcada,0xefece2,0xe4e7dc,0xcfd5d5,0xcbdfc6,0xabb5d4,
            0x61c87a,0x9cce91,0x74b8e8,0xffc34c,0xcaabd7,0xc2c6cc,0xe36a4c,0xd6d9e1,0xd9863a,0xf0c468,0xbf3f5c};
    private static final int[] BANDS={0xb04c26,0x68392c,0xb64136,0x783548,0xd3352b,0x285959,
            0x444f63,0x131615,0x397b4e,0x33577c,0x1d352d,0x43325b,
            0xa52d6b,0x164e85,0x15569f,0xb32729,0x7b355c,0x2a303c,0x7d332a,0x5b626b,0x28534a,0xe7a34f,0x8f1f38};
    private static int pitch(int count){return count>6?87:131;}
    static int hit(int x,int y,int count){
        if(x>=18 && x<474 && y>=104 && y<138)return 80+(x-18)/152;
        if(x>=18 && x<726 && y>=147 && y<409){
            int u=x-18,v=y-147,row=pitch(count);
            int index=u/236+3*(v/row);
            if(u%236<228 && v%row<row-7 && index<count)return index;
        }
        if(x>=495 && x<720 && y>=104 && y<138)return 83;
        return -1;
    }
    private static void text(Graphics2D g,String s,int x,int y,int size,Color color){
        g.setFont(new Font("SansSerif",Font.BOLD,size));g.setColor(color);g.drawString(s,x,y);
    }
    static void draw(Graphics2D g,CameraKit k,Medium medium,Stock[] rolls,int hover){
        for(int i=0;i<3;i++){
            int x=18+i*152;boolean active=i==medium.ordinal();
            g.setColor(active?GOLD:hover==80+i?new Color(68,72,82):new Color(41,44,52));g.fillRoundRect(x,104,146,34,7,7);
            text(g,Medium.values()[i].label,x+41,127,16,active?INK:WHITE);
        }
        g.setColor(hover==83?new Color(80,76,64):new Color(41,44,52));g.fillRoundRect(495,104,225,34,7,7);
        text(g,k.gate.title+"    /    "+k.capacity()+" EXP    "+(k.locked()?"锁定":"›"),508,126,14,GOLD);
        boolean spool=k.gate.roll120();
        for(int i=0;i<rolls.length;i++) {
            Stock film=rolls[i];boolean chosen=film==k.film;
            int row=pitch(rolls.length),x=18+i%3*236,y=147+i/3*row;
            g.setPaint(new GradientPaint(x,y,chosen?new Color(73,59,40):hover==i?new Color(72,79,88):new Color(46,51,58),x,y+row-7,INK));
            g.fillRoundRect(x,y,228,row-7,10,10);
            if(chosen){g.setColor(GOLD);g.setStroke(new BasicStroke(2));g.drawRoundRect(x+1,y+1,226,row-9,10,10);}
            if(row<131){
                var icon=(Graphics2D)g.create();
                icon.translate(x+8,y+5);icon.scale(.68,.68);
                cartridge(icon,0,0,film,spool);icon.dispose();
                text(g,film.name,x+67,y+27,13,chosen?GOLD:WHITE);
                text(g,"ISO "+film.iso+"    "+k.left(film)+" / "+k.capacity(),x+67,y+51,13,WHITE);
                g.setColor(k.left(film)==0?Color.RED:GOLD);
                g.fillRect(x+67,y+64,Math.round(140*k.fraction(film)),3);
                continue;
            }
            cartridge(g,x+12,y+12,film,spool);
            String name=film.name;int cut=name.indexOf(' ');
            text(g,name.substring(0,cut).toUpperCase(java.util.Locale.ROOT),x+100,y+28,12,new Color(178,186,195));
            String type=name.substring(cut+1);
            text(g,type,x+100,y+51,type.length()>10?14:16,WHITE);
            text(g,"ISO "+film.iso,x+100,y+76,15,chosen?GOLD:WHITE);
            text(g,k.left(film)+" / "+k.capacity()+" 张",x+100,y+102,13,chosen?GOLD:new Color(167,180,194));
            g.setColor(new Color(77,81,89));g.fillRect(x+100,y+110,110,3);
            g.setColor(k.left(film)==0?Color.RED:GOLD);g.fillRect(x+100,y+110,Math.round(110*k.fraction(film)),3);
            if(chosen)text(g,"✓",x+201,y+103,16,GOLD);
        }
        boolean change=!k.locked() && FilmProcess.cross(k.film)!=FilmProcess.NORMAL;
        g.setColor(change && hover==85?new Color(76,74,66):new Color(41,44,52));
        g.fillRoundRect(18,417,332,42,6,6);
        String hint=k.locked()?"已锁定":change?"点击切换":"固定";
        text(g,k.film.name+" · "+k.process().label+"  "+hint,26,443,13,change?GOLD:WHITE);
    }
    static void cartridge(Graphics2D target,int x,int y,Stock film,boolean spool){
        var g=(Graphics2D)target.create();
        try {
            g.translate(x+39,y+53);g.rotate(spool?-.075:-.115);g.translate(-39,-53);
            int left=spool?16:7,w=spool?44:55;
            Color label=new Color(COLORS[film.ordinal()%COLORS.length]),band=new Color(BANDS[film.ordinal()%BANDS.length]);
            g.setColor(new Color(0,0,0,140));g.fillOval(2,91,76,10);
            if(!spool){
                g.setColor(new Color(116,69,41));g.fillRoundRect(51,24,30,62,6,6);
                g.setColor(INK);for(int i=0;i<3;i++){g.fillRect(60+7*i,27,4,5);g.fillRect(60+7*i,78,4,5);}
                g.setColor(new Color(20,20,22));g.fillRect(left+15,4,24,12);g.fillOval(left+15,0,24,7);
                g.setColor(new Color(86,88,90));g.drawOval(left+15,0,24,7);
            }
            g.setColor(Color.BLACK);g.fillRoundRect(left-3,spool?4:12,w+6,spool?95:84,5,5);
            g.setColor(label);g.fillRect(left,spool?10:18,w,spool?82:72);
            g.setColor(band);g.fillRect(left,30,w,19);g.fillRect(left,72,w,6);
            text(g,spool?"120":"135",left+7,44,13,WHITE);
            text(g,""+film.iso,left+5,68,film.iso>999?14:17,INK);
            g.setColor(INK);for(int i=0;i<11;i++)g.fillRect(left+5+3*i,81,i%3==0?2:1,6);
            g.setPaint(new LinearGradientPaint(left,0,left+w,0,new float[]{0,.26f,.52f,1},new Color[]{new Color(0,0,0,95),new Color(255,255,255,55),new Color(255,255,255,0),new Color(0,0,0,153)}));g.fillRect(left,spool?10:18,w,spool?82:72);
            g.setColor(new Color(89,92,96));g.drawLine(left-2,spool?5:13,left+w,spool?5:13);
            if(spool){g.setColor(new Color(188,157,107));g.fillRect(left,12,w,12);text(g,"ROLL",left+7,22,9,INK);}
        }finally{g.dispose();}
    }
}
