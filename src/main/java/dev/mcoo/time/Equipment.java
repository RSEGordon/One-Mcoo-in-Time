package dev.mcoo.time;

import java.awt.*;
import static dev.mcoo.time.CameraKit.*;
import static org.lwjgl.glfw.GLFW.*;

/** Camera bag: the preview follows the selected kit; changes are saved on exit. */
final class Equipment {
    private static final String[] TABS={"机身","镜头","胶卷","测光","输出","相纸"};
    private static final int[] DIGITAL={0,1,3,4}, FILM={0,1,2,3}, INSTANT={0,5};
    private int[] tabs() {return switch(kit.body){case DIGITAL -> DIGITAL; case FILM -> FILM; case INSTANT -> INSTANT;};}
    private static final String[] METERS={"平均测光","中央重点","点测光","光影原生"};
    private static final String[] DETAIL={"取整个画幅的亮度","提高画面中心权重","取对焦框附近的亮度","不做自动亮度补偿"};
    private static final Color INK=new Color(17,20,24), GOLD=new Color(255,187,65), WHITE=new Color(244,246,248), DIM=new Color(165,176,188);
    private final CameraKit kit=CameraKit.INSTANCE;
    boolean open;
    private int tab;
    private int row;
    private int dropdown=-1;
    void show(int page) {open=true;tab=page;dropdown=-1;}
    void styles() {show(0);dropdown=kit.layout.ordinal();}
    private int count() {
        return switch(tab) {
            case 0 -> Body.values().length;
            case 1 -> Lens.values().length;
            case 2 -> 4;
            case 4 -> 5;
            case 5 -> 2;
            default -> METERS.length;
        };
    }
    private int current() {
        return switch(tab) {
            case 0 -> kit.body.ordinal();
            case 1 -> kit.lens.ordinal();
            case 2 -> kit.film.ordinal();
            case 4 -> row;
            case 5 -> kit.instant.ordinal()-4;
            default -> kit.meter;
        };
    }
    int hit(int x,int y) {
        if(dropdown>=0) return x>=508 && x<720 && y>=92 && y<252 ? 30+(y-92)/40 : 22;
        if(kit.digital() && x>=508 && x<720 && y>=52 && y<91) return 22;
        if(x>=16 && x<16+tabs().length*102 && y>=52 && y<91) return 10+tabs()[(x-16)/102];
        if(x>=390 && x<720 && y>=105 && y<105+count()*49) return (y-105)/49;
        if(x>=523 && x<720 && y>=417 && y<459) return 20;
        if((tab==2||tab==5) && kit.remaining()==0 && x>=390 && x<516 && y>=417 && y<459) return 21;
        return -1;
    }
    void key(Viewfinder v,int key) {
        if(dropdown>=0) {
            switch(key) {
                case GLFW_KEY_UP,GLFW_KEY_DOWN -> dropdown=Math.floorMod(dropdown+(key==GLFW_KEY_UP?-1:1),Layout.values().length);
                case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> choose(v,30+dropdown);
                case GLFW_KEY_ESCAPE,GLFW_KEY_B -> dropdown=-1;
            }
            v.overlay.invalidate();return;
        }
        switch(key) {
            case GLFW_KEY_ESCAPE, GLFW_KEY_B -> choose(v,20);
            case GLFW_KEY_ENTER -> choose(v,tab==4?row:20);
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT,GLFW_KEY_TAB -> {
                int[] pages=tabs();
                int idx=java.util.Arrays.binarySearch(pages,tab);
                choose(v,10+pages[Math.floorMod(idx+(key==GLFW_KEY_LEFT?-1:1),pages.length)]);
            }
            case GLFW_KEY_U -> {if(kit.digital()) choose(v,22);}
            case GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                if (tab==4) { row=Math.floorMod(row+(key==GLFW_KEY_UP?-1:1),count()); v.overlay.invalidate(); }
                else if (count()>0) choose(v,Math.floorMod(current()+(key==GLFW_KEY_UP?-1:1),count()));
            }
            case GLFW_KEY_R -> choose(v,21);
        }
    }
    void choose(Viewfinder v,int hit) {
        if(hit==20) { open=false; kit.save(); }
        if(hit==21 && (tab==2 || tab==5) && kit.remaining()==0) kit.reload();
        if(kit.digital() && hit==22) dropdown=dropdown<0?kit.layout.ordinal():-1;
        if(kit.digital() && hit>=30 && hit<30+Layout.values().length) {kit.layout=Layout.values()[hit-30];dropdown=-1;kit.save();}
        if(hit>=10 && java.util.Arrays.binarySearch(tabs(),hit-10)>=0) tab=hit-10;
        if(hit>=0 && hit<count()) {
            switch(tab) {
                case 0 -> v.changeBody(Body.values()[hit]);
                case 1 -> { kit.lens=Lens.values()[hit]; v.fitLens(); }
                case 2 -> kit.film=Stock.values()[hit];
                case 5 -> kit.instant=Stock.values()[hit+4];
                case 3 -> kit.meter=hit;
                case 4 -> {
                    row=hit;
                    switch(hit) {
                        case 0 -> kit.cycleFormat(1);
                        case 1 -> { if (kit.stock()==null) kit.log=!kit.log; }
                        case 2 -> {
                            int i=java.util.Arrays.binarySearch(RATES,kit.fps);
                            kit.fps=RATES[(i+1)%RATES.length];
                        }
                        case 3 -> kit.softness=(kit.softness+1)%3;
                        case 4 -> { kit.defaultOutput(); kit.softness=1; }
                    }
                }
            }
        }
        v.overlay.invalidate();
    }
    private void label(Graphics2D g,String s,int x,int y,int size,Color color) {
        g.setColor(color); g.setFont(new Font("SansSerif",Font.BOLD,size)); g.drawString(s,x,y);
    }
    void paint(Graphics2D g,int hover) {
        g.setColor(new Color(13,16,20,248));g.fillRoundRect(0,0,740,470,16,16);
        label(g,"ONE MCOO   /   器材库",22,33,19,WHITE);
        label(g,"CAMERA BAG",601,32,15,DIM);
        for(int i=0;i<tabs().length;i++) {
            int page=tabs()[i];
            g.setColor(page==tab?GOLD:hover==10+page?Color.GRAY:INK);
            g.fillRoundRect(16+i*102,52,98,38,5,5);
            label(g,TABS[page],46+i*102,78,17,page==tab?INK:WHITE);
        }
        g.setPaint(new GradientPaint(0,105,new Color(64,71,79),0,345,INK));
        g.fillRoundRect(18,105,356,235,9,9);
        camera(g);
        label(g,kit.body.label,26,366,20,WHITE);
        label(g,kit.body.specs,26,390,14,DIM);
        label(g,kit.body==Body.INSTANT?"固定镜头   65mm  F8":kit.lens.name+"    "+kit.lens.label(),26,418,15,WHITE);
        label(g,kit.stock()==null?kit.meterName():kit.stock().name+"    ISO "+kit.stock().iso+"    剩余 "+kit.remaining()+" 张",26,446,15,GOLD);
        for(int i=0;i<count();i++) {
            int y=105+i*49;
            boolean active=i==current();
            g.setColor(active?GOLD:hover==i?new Color(67,75,84):new Color(38,43,50));
            g.fillRoundRect(390,y,330,45,6,6);
            String title,sub;
            if(tab==0) {
                var b=Body.values()[i]; title=b.label;sub=b.specs;
            } else if(tab==1) {
                var l=Lens.values()[i];title=l.name+"   "+l.label();sub=l.blades==0?"自定义光圈":l.blades+" 片光圈叶片";
            } else if(tab==2 || tab==5) {
                var s=Stock.values()[i+(kit.body==Body.FILM?0:4)];title=s.name;sub="ISO "+s.iso+"    "+kit.left(s)+" / "+s.capacity+" EXP";
            } else if(tab==4) {
                title=switch(i) {
                    case 0 -> "照片    "+kit.selected().label;
                    case 1 -> "录像    "+(kit.stock()!=null?"仅数码机身":kit.log?"S-Log3 · MOV":"标准 · MP4");
                    case 2 -> "帧率    "+kit.fps+" fps";
                    case 3 -> "焦外质感    "+kit.softnessName();
                    default -> "恢复输出默认值";
                };
                sub=switch(i) {
                    case 0 -> kit.stock()!=null?"胶卷固定 PNG":Capture.supportsHdr()?"点击切换直出、原片或组合":"当前光影仅支持 PNG / JPEG";
                    case 1 -> kit.log?"ProRes 422 HQ · S-Gamut3.Cine":"H.264 · 保留机内风格";
                    case 2 -> "24 / 25 / 30 / 50 / 60";
                    case 3 -> "自然 / 柔化 / 奶油";
                    default -> "PNG · MP4 · 30 fps · 柔化";
                };
            } else {title=METERS[i];sub=DETAIL[i];}
            label(g,title,405,y+19,16,active?INK:WHITE);label(g,sub,405,y+37,12,active?INK:DIM);
            if(active) label(g,"✓",687,y+29,18,INK);
        }
        if((tab==2 || tab==5) && kit.remaining()==0) label(g,tab==2?"R   装新卷":"R   换相纸",395,444,17,GOLD);
        g.setColor(WHITE);g.fillRoundRect(523,417,197,42,6,6);
        label(g,"完成   /   返回取景",549,444,17,INK);
        if(kit.digital()) {
            g.setColor(hover==22?new Color(70,75,80):new Color(43,48,55));g.fillRoundRect(508,52,212,38,6,6);
            label(g,"菜单样式",523,77,15,DIM);label(g,kit.layout.title,621,78,17,WHITE);label(g,dropdown<0?"▾":"▴",689,78,18,GOLD);
            if(dropdown>=0) for(var style:Layout.values()) {
                int i=style.ordinal(),y=92+i*40;
                g.setColor((hover>=30?hover-30:dropdown)==i?new Color(74,80,90):new Color(26,30,36));g.fillRect(508,y,212,40);
                label(g,style.title,526,y+26,17,WHITE);
                if(style==kit.layout) label(g,"✓",686,y+26,17,GOLD);
            }
        }
    }
    private void camera(Graphics2D g) {
        boolean instant=kit.body==Body.INSTANT, silver=kit.body==Body.FILM;
        Color shell=instant?new Color(239,224,190):silver?new Color(185,190,193):new Color(46,49,54);
        g.setColor(new Color(0,0,0,110));g.fillOval(62,287,271,26);
        g.setColor(INK);g.fillRoundRect(81,145,51,20,4,4);g.fillRoundRect(247,145,46,22,4,4);
        if(!instant && !silver) g.fillPolygon(new int[]{144,164,223,242},new int[]{165,130,130,165},4);
        g.setColor(shell);g.fillRoundRect(67,157,257,139,instant?42:12,instant?42:12);
        g.setColor(INK);g.fillRoundRect(69,192,253,instant?33:92,6,6);
        g.fillRoundRect(256,166,48,19,3,3);
        g.setColor(new Color(128,153,161));g.fillRect(261,170,20,10);
        g.setColor(new Color(211,72,47));g.fillOval(89,204,21,21);
        label(g,"MCOO",81,181,13,instant||silver?INK:WHITE);
        int r=instant?43:kit.lens.max>=200?73:60;
        for(int i=0;i<6;i++) {
            int radius=r-i*4;
            g.setColor(i==2?GOLD:i%2==0?new Color(54,57,61):Color.BLACK);
            g.fillOval(197-radius,233-radius,radius*2,radius*2);
        }
        r-=21;
        g.setPaint(new GradientPaint(190,233-r,new Color(72,147,149),199,233+r,new Color(44,24,74)));
        g.fillOval(197-r,233-r,r*2,r*2);
        g.setColor(new Color(12,16,27));g.fillOval(197-r/2,233-r/2,r,r);
        g.setColor(new Color(255,255,255,108));g.fillOval(197-r/2,233-r*2/3,r/3,r/3);
    }
}
