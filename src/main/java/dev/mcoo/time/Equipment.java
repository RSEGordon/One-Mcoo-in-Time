package dev.mcoo.time;

import java.awt.*;
import static dev.mcoo.time.CameraKit.*;
import static dev.mcoo.time.LensSpec.*;
import static org.lwjgl.glfw.GLFW.*;

/** Camera bag: the preview follows the selected kit; changes are saved on exit. */
final class Equipment {
    static final int FLASH=6;
    private static final int TAB_WIDTH=96;
    private static final String[] TABS={"机身","镜头","胶卷","测光","输出","相纸","闪光灯"};
    private static final int[] DIGITAL={0,1,3,4,FLASH}, FILM={0,1,2,3,FLASH}, INSTANT={0,5,FLASH};
    private static final int[] ACTION={0,3,4};
    private int[] tabs() {return switch(kit.body){case DIGITAL -> DIGITAL; case FILM -> FILM; case INSTANT -> INSTANT; case ACTION->ACTION;};}
    private static final String[] METERS={"平均测光","中央重点","点测光","光影原生"};
    private static final String[] DETAIL={"取整个画幅的亮度","提高画面中心权重","取对焦框附近的亮度","不做自动亮度补偿"};
    private static final Color INK=new Color(17,20,24), GOLD=new Color(255,187,65), WHITE=new Color(244,246,248), DIM=new Color(165,176,188);
    private final CameraKit kit;
    Equipment(CameraKit kit){this.kit=kit;}
    boolean open;
    private int tab;
    private int row;
    private int dropdown=-1;
    private static final String[] GROUPS={"常用焦段","大光圈定焦","电影 / 变形","特殊 / 旅行","Leica M","Sony PK6","Zeiss Contax","SIRUI 变宽","移轴 / 趣味","经典胶片头","120 中画幅","特色散景","★ 收藏"};
    private static final LensSpec[][] SERIES={{FREE,WIDE,STANDARD,PRIME,TELE,SUPER},{AURORA,STREET,NOCTURNE,LUMEN,VELVET,SONNET},
            {CINE25,CINE35,CINE50,CINEZOOM,SCOPE50,SCOPE75},{TRAVEL,FISH,SWIRL,BUBBLE,MIRROR,MACRO},
            {LUX28,LUX35,NOX35,LUX50,NOX50,NOX75},{PK20,PK25,PK35,PK50,PK85,PK135},
            {CY21,CY28,CY35,CY50,CY85,CY100},{SATURN35,VENUS35,VENUS50,VENUS75,VENUS100,VENUS135},{SHIFT,TILT50,PANCAKE,PIPE,PURPLE},
            {OM28,FD35,TAK50,JUP9,NIK105,HEKTOR},{MF45,MF65,MF80,MF110,MF150,MF90},
            {SWIRL,BRASS85,BUBBLE,CY50,CY85,MIRROR,MF120,MFOPAL}};
    private static final int PER_PAGE=6;
    private static final int[] DIGITAL_GROUPS={0,1,2,3,4,5,6,7,8,12},SMALL={9,11,12},PAN={9,10,11,12},MEDIUM={10,11,12};
    private int[] groups(){return kit.body!=Body.FILM?DIGITAL_GROUPS:kit.gate.roll120()?MEDIUM:kit.gate==Gate.XPAN?PAN:SMALL;}
    private int group,first;
    private LensSpec[] list=SERIES[0];
    private double angle=.65;
    boolean rotating;
    private boolean starred(LensSpec lens){return kit.memory.containsKey("memory.favorite."+lens.name());}
    private void favorite(LensSpec lens){
        String key="memory.favorite."+lens.name();
        if(starred(lens))kit.memory.remove(key);else kit.memory.setProperty(key,"true");
        if(group==SERIES.length) {int offset=first;selectGroup(group);first=Math.min(offset,Math.max(0,(list.length-1)/PER_PAGE*PER_PAGE));}
        kit.save();
    }
    private void selectGroup(int n){
        group=n;first=0;
        list=java.util.Arrays.stream(n==SERIES.length?LensSpec.values():SERIES[n]).filter(kit::fits)
                .filter(l->n!=SERIES.length || starred(l)).toArray(LensSpec[]::new);
    }
    private void locate(){for(int i:groups())if(i<SERIES.length && java.util.Arrays.asList(SERIES[i]).contains(kit.lens)){selectGroup(i);return;}selectGroup(groups()[0]);}
    private Medium medium;
    private Stock[] media;
    private void stocks(Medium type){medium=type;media=type.stocks();}
    private void loadMedia(){stocks(kit.body==Body.INSTANT?Medium.PAPER:kit.film.medium);}
    void show(int page) {open=true;tab=page;dropdown=-1;rotating=false;locate();loadMedia();}
    private int styleIndex(){return java.util.Arrays.asList(DIGITAL_LAYOUTS).indexOf(kit.layout);}
    void styles() {show(0);if(kit.body==Body.DIGITAL)dropdown=styleIndex();}
    private int count() {
        return switch(tab) {
            case 0 -> Body.values().length;
            case 1 -> Math.min(PER_PAGE,list.length-first);
            case 2,5 -> media.length;
            case 4 -> 7;
            default -> kit.body==Body.FILM?FILM_METERS.length:METERS.length;
        };
    }
    private int current() {
        return switch(tab) {
            case 0 -> kit.body.ordinal();
            case 1 -> java.util.Arrays.asList(list).indexOf(kit.lens)-first;
            case 2,5 -> java.util.Arrays.asList(media).indexOf(kit.stock());
            case 4 -> row;
            default -> kit.meter;
        };
    }
    int hit(int x,int y) {
        if(dropdown>=0) return x>=508 && x<720 && y>=92 && y<92+DIGITAL_LAYOUTS.length*40 ? 30+(y-92)/40 : 22;
        if(kit.body==Body.DIGITAL && x>=508 && x<720 && y>=52 && y<91) return 22;
        if(x>=16 && x<16+tabs().length*TAB_WIDTH && y>=52 && y<91) return 10+tabs()[(x-16)/TAB_WIDTH];
        if(tab==FLASH)return FlashShelf.hit(kit.body,x,y);
        if(tab==0 && x>=390 && x<720 && y>=315 && y<357 && LaserDamage.defect(kit)!=0)return 86;
        if(tab==4 && kit.digital() && x>=18 && x<374 && y>=347 && y<433)return y<390?23:24;
        if(tab==1 && x>=18 && x<374 && y>=288 && y<456){int n=2*((y-288)/28)+(x-18)/178;return n<groups().length?40+groups()[n]:-1;}
        if(tab==2){int item=FilmShelf.hit(x,y,media.length);if(item!=-1)return item;}
        if(tab==2 && kit.locked() && x>=361 && x<515 && y>=417 && y<459)return 84;
        if(tab==1 && x>=18 && x<374 && y>=104 && y<270)return 70;
        if(tab==1 && list.length>PER_PAGE && x>=390 && x<520 && y>=417 && y<459)return x<455?71:72;
        int top=tab==1?142:105,pitch=tab==1 || tab==4?44:49;
        if(tab!=2 && x>=390 && x<720 && y>=top && y<top+count()*pitch) return (tab==1 && x>=674?60:0)+(y-top)/pitch;
        if(x>=523 && x<720 && y>=417 && y<459) return 20;
        if((tab==2||tab==5) && kit.remaining()==0 && x>=390 && x<516 && y>=417 && y<459) return 21;
        return -1;
    }
    void scroll(Viewfinder v,int hit,double dy){
        if(tab==4 && (hit==23 || hit==24)){
            int step=dy>0?-1:1;
            if(hit==23)kit.videoSize(Math.floorMod(kit.videoSize()+step,VIDEO_EDGES.length));
            else v.videoAspect(Math.floorMod(kit.videoAspect()+step,VideoFrame.NAMES.length));
            v.overlay.invalidate();
        }
        else if(tab==FLASH && dropdown<0)key(v,dy>0?GLFW_KEY_UP:GLFW_KEY_DOWN);
        else if(tab==1 && hit==70){v.zoom(dy);v.overlay.invalidate();}
        else if(dropdown>=0 || tab==2 || tab==5 || tab==1 && (hit>=0 && hit<6 || hit>=60 && hit<66))key(v,dy>0?GLFW_KEY_UP:GLFW_KEY_DOWN);
    }
    void rotate(double dx){angle=Math.clamp(angle+dx*5,.04,1.55);}
    void key(Viewfinder v,int key) {
        if(dropdown>=0) {
            switch(key) {
                case GLFW_KEY_UP,GLFW_KEY_DOWN -> dropdown=Math.floorMod(dropdown+(key==GLFW_KEY_UP?-1:1),DIGITAL_LAYOUTS.length);
                case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> choose(v,30+dropdown);
                case GLFW_KEY_ESCAPE,GLFW_KEY_B -> dropdown=-1;
            }
            v.overlay.invalidate();return;
        }
        if(tab==FLASH && FlashShelf.key(v,key))return;
        switch(key) {
            case GLFW_KEY_ESCAPE, GLFW_KEY_B -> choose(v,20);
            case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> choose(v,tab==4?row:20);
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT,GLFW_KEY_TAB -> {
                int[] pages=tabs();
                int idx=java.util.Arrays.binarySearch(pages,tab);
                choose(v,10+pages[Math.floorMod(idx+(key==GLFW_KEY_LEFT?-1:1),pages.length)]);
            }
            case GLFW_KEY_U -> {if(kit.digital()) choose(v,22);}
            case GLFW_KEY_Y -> {if(tab==2)choose(v,83);}
            case GLFW_KEY_F -> {if(tab==1){favorite(kit.lens);v.overlay.invalidate();}}
            case GLFW_KEY_C -> {if(tab==1 && kit.body==Body.FILM){kit.imageCircle=!kit.imageCircle;v.overlay.invalidate();}}
            case GLFW_KEY_S -> {if(tab==1)choose(v,40+SERIES.length);}
            case GLFW_KEY_PAGE_UP,GLFW_KEY_PAGE_DOWN -> {
                int d=key==GLFW_KEY_PAGE_UP?-1:1;
                if(tab==1){var ids=groups();choose(v,40+ids[Math.floorMod(java.util.Arrays.binarySearch(ids,group)+d,ids.length)]);}
                if(tab==2)choose(v,80+Math.floorMod(medium.ordinal()+d,3));
            }
            case GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                if (tab==4) { row=Math.floorMod(row+(key==GLFW_KEY_UP?-1:1),count()); v.overlay.invalidate(); }
                else if(tab==1 && list.length!=0) {
                    int next=current()<0 || current()>=count()?(key==GLFW_KEY_UP?count()-1:0):current()+(key==GLFW_KEY_UP?-1:1);
                    int absolute=Math.floorMod(first+next,list.length);
                    first=absolute/PER_PAGE*PER_PAGE;choose(v,absolute%PER_PAGE);
                } else if (count()>0) choose(v,Math.floorMod(current()<0?(key==GLFW_KEY_UP?-1:0):current()+(key==GLFW_KEY_UP?-1:1),count()));
            }
            case GLFW_KEY_R -> choose(v,21);
        }
    }
    void choose(Viewfinder v,int hit) {
        if(hit==84 && tab==2 && kit.locked()){open=false;v.settings.rewind(v);return;}
        if((tab==2 || tab==5) && hit>=0 && hit<count() && media[hit]!=kit.stock() && !kit.canChange()){
            v.notify(kit.blockedChange());return;
        }
        if(tab==0 && hit==86 && LaserDamage.defect(kit)!=0){
            long window=net.minecraft.client.Minecraft.getInstance().getWindow().handle();
            LaserDamage.repair(v,org.lwjgl.glfw.GLFW.glfwGetKey(window,org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT)==1 ||
                    org.lwjgl.glfw.GLFW.glfwGetKey(window,org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT)==1);
            v.overlay.invalidate();return;
        }
        if(hit==20) { open=false; kit.save(); }
        if(hit==23 && tab==4 && kit.digital())kit.videoSize((kit.videoSize()+1)%VIDEO_EDGES.length);
        if(hit==24 && tab==4 && kit.digital())v.videoAspect((kit.videoAspect()+1)%VideoFrame.NAMES.length);
        if(hit==21 && (tab==2 || tab==5) && kit.remaining()==0)kit.reload();
        if(kit.body==Body.DIGITAL && hit==22) dropdown=dropdown<0?styleIndex():-1;
        if(kit.body==Body.DIGITAL && hit>=30 && hit<30+DIGITAL_LAYOUTS.length) {kit.layout=DIGITAL_LAYOUTS[hit-30];dropdown=-1;kit.save();}
        if(tab==2 && hit>=80 && hit<83)stocks(Medium.values()[hit-80]);
        if(tab==2 && hit==83){v.filmGate((kit.gate.ordinal()+1)%Gate.values().length);locate();}
        if(hit>=10 && java.util.Arrays.binarySearch(tabs(),hit-10)>=0) tab=hit-10;
        if(tab==1 && hit>=40 && hit<40+GROUPS.length && java.util.Arrays.binarySearch(groups(),hit-40)>=0)selectGroup(hit-40);
        if(tab==1 && hit>=60 && hit<60+count())favorite(list[first+hit-60]);
        if(tab==1 && hit==70)rotating=true;
        if(tab==1 && (hit==71 || hit==72) && list.length>PER_PAGE)
            first=PER_PAGE*Math.floorMod(first/PER_PAGE+(hit==71?-1:1),(list.length+PER_PAGE-1)/PER_PAGE);
        if(tab==FLASH){FlashShelf.choose(v,hit);v.overlay.invalidate();return;}
        if(hit>=0 && hit<count()) {
            switch(tab) {
                case 0 -> {v.changeBody(Body.values()[hit]);locate();loadMedia();}
                case 1 -> {if(kit.fits(list[first+hit])){kit.lens=list[first+hit];v.fitLens();}}
                case 2 -> {kit.film=media[hit];v.session.ae.locked=false;kit.changeGate(kit.gate);v.fitLens();locate();}
                case 5 -> {kit.instant=media[hit];kit.resumeLegacy();}
                case 3 -> v.meterMode(hit);
                case 4 -> {
                    row=hit;
                    switch(hit) {
                        case 0 -> kit.cycleFormat(1);
                        case 1 -> { if (kit.stock()==null) kit.videoIndex((kit.videoIndex()+1)%CameraCurve.MOVIES.length); }
                        case 2 -> {
                            int i=java.util.Arrays.binarySearch(RATES,kit.fps);
                            kit.fps=RATES[(i+1)%RATES.length];
                        }
                        case 3 -> kit.softness=(kit.softness+1)%3;
                        case 4 -> kit.recordAudio=!kit.recordAudio;
                        case 5 -> {open=false;v.folders.show(v);}
                        case 6 -> { kit.defaultOutput(); kit.softness=1; }
                    }
                }
            }
        }
        v.overlay.invalidate();
    }
    private void label(Graphics2D g,String s,int x,int y,int size,Color color) {
        g.setColor(color); g.setFont(new Font("SansSerif",Font.BOLD,size)); g.drawString(s,x,y);
    }
    void paint(Graphics2D g,int hover,Viewfinder view) {
        g.setColor(new Color(13,16,20,248));g.fillRoundRect(0,0,740,470,16,16);
        label(g,"ONE MCOO   /   器材库",22,33,19,WHITE);
        label(g,"CAMERA BAG",601,32,15,DIM);
        for(int i=0;i<tabs().length;i++) {
            int page=tabs()[i];
            g.setColor(page==tab?GOLD:hover==10+page?Color.GRAY:INK);
            g.fillRoundRect(16+i*TAB_WIDTH,52,TAB_WIDTH-4,38,5,5);
            label(g,TABS[page],62+i*TAB_WIDTH-TABS[page].length()*9,78,17,page==tab?INK:WHITE);
        }
        if(tab==FLASH){FlashShelf.draw(g,view,hover);done(g,hover);return;}
        if(tab==2){
            FilmShelf.draw(g,kit,medium,media,hover);
            if(kit.locked()){
                g.setColor(hover==84?WHITE:GOLD);g.fillRoundRect(361,417,154,42,6,6);
                label(g,"提前收卷",396,444,17,INK);
            }
            if(kit.remaining()==0)label(g,"R   装新卷",395,444,17,GOLD);
            done(g,hover);return;
        }
        g.setPaint(new GradientPaint(0,105,new Color(64,71,79),0,345,INK));
        g.fillRoundRect(18,105,356,tab==1?158:235,9,9);
        if(tab==1) {
            LensModel.draw(g,kit.lens,view.mm(),angle);
            label(g,"拖动旋转",28,124,12,DIM);
            if(kit.lens.max!=kit.lens.min)label(g,"滚轮变焦",312,124,12,DIM);
            label(g,kit.lens.name+"   "+view.focalLabel()+"mm  "+view.value(Viewfinder.Setting.APERTURE),23,283,15,WHITE);
            if(kit.body==Body.FILM)label(g,kit.imageCircle?"C 实际像场":"C 全幅覆盖",284,283,13,GOLD);
            for(int i=0;i<groups().length;i++) {
                int id=groups()[i];
                int x=18+i%2*178,y=288+i/2*28;
                g.setColor(group==id?GOLD:hover==40+id?new Color(75,81,88):new Color(38,43,50));g.fillRoundRect(x+3,y,172,25,6,6);
                label(g,GROUPS[id],x+16,y+18,14,group==id?INK:WHITE);
            }
            if(kit.body==Body.FILM){label(g,kit.gate.title+"    /    手动镜头",25,384,16,GOLD);label(g,"仅列出与当前片门匹配的镜头",25,413,14,DIM);}
        } else if(tab==4 && kit.digital()){
            camera(g);
            for(int i=0;i<2;i++){
                boolean hot=hover==23+i;int y=347+43*i;
                g.setColor(hot?GOLD:new Color(38,43,50));g.fillRoundRect(18,y,356,39,8,8);
                String value=i==0?"录像长边    "+CameraKit.videoSizeName(kit.videoSize()):"录像长宽比    "+VideoFrame.NAMES[kit.videoAspect()];
                label(g,value+"    ›",33,y+26,17,hot?INK:WHITE);
            }
            var frame=view.videoBounds();
            label(g,"点击或滚轮切换    ·    输出 "+frame.evenWidth()+" × "+frame.evenHeight(),26,453,14,GOLD);
        } else {
            camera(g);
            label(g,kit.body.label,26,366,20,WHITE);
            label(g,kit.body==Body.FILM?kit.gate.title+"   "+kit.gate.specs():kit.body.specs,26,390,14,DIM);
            label(g,kit.body==Body.INSTANT?"固定泛焦   65mm  F8":kit.lens.name+"    "+kit.lens.label(),26,418,15,WHITE);
            label(g,kit.stock()==null?kit.meterName():kit.stock().name+"    ISO "+kit.stock().iso+"    剩余 "+kit.remaining()+" 张"+(kit.locked()?" · 已锁定":""),26,446,15,GOLD);
        }
        if(tab==1){
            label(g,GROUPS[group]+"   /   "+list.length+" 支",397,129,16,GOLD);
            label(g,"F 收藏   S 查看",607,129,13,DIM);
            if(list.length==0)label(g,"点击镜头右侧的 ☆ 添加收藏",413,205,16,DIM);
        }
        for(int i=0;i<count();i++) {
            int y=tab==1?142+i*44:105+i*(tab==4?44:49);
            boolean active=i==current();
            g.setColor(active?GOLD:hover==i?new Color(67,75,84):new Color(38,43,50));
            g.fillRoundRect(390,y,330,tab==1 || tab==4?41:45,6,6);
            String title,sub;
            if(tab==0) {
                var b=Body.values()[i]; title=b.label;sub=b.specs;
            } else if(tab==1) {
                var l=list[first+i];title=l.name+"   "+l.label();sub=l.description+(l.blades==0?"":"    /    "+l.blades+" 叶");
                if(kit.body==Body.FILM && kit.imageCircle && l.circle()>0 && l.circle()<Math.hypot(kit.gate.width,kit.gate.height))sub="像场 Ø"+(int)l.circle()+" mm   ·   当前画幅有暗角";
            } else if(tab==5) {
                var s=media[i];title=s.name;sub="ISO "+s.iso+"    "+kit.left(s)+" / "+kit.capacity()+" EXP    "+(s.mono()?"黑白":s.contrast>1.3?"高反差":s.contrast<1?"柔和":"标准");
            } else if(tab==4) {
                title=switch(i) {
                    case 0 -> "照片    "+kit.selected().label;
                    case 1 -> "录像    "+(kit.stock()!=null?"仅数码机身":kit.log?kit.curve.name:"标准 · MP4");
                    case 2 -> "帧率    "+kit.fps+" fps";
                    case 3 -> "焦外质感    "+kit.softnessName();
                    case 4 -> "游戏声音    "+(kit.recordAudio?"开":"关");
                    case 5 -> "输出目录    Ctrl + O";
                    default -> "恢复输出默认值";
                };
                sub=switch(i) {
                    case 0 -> kit.stock()!=null?"胶卷固定 PNG":Capture.supportsHdr()?"点击切换直出、原片或组合":"当前光影仅支持 PNG / JPEG";
                    case 1 -> kit.log?"ProRes 422 HQ · "+kit.curve.gamut:"H.264 · 保留机内风格";
                    case 2 -> "24 / 25 / 30 / 50 / 60";
                    case 3 -> "自然 / 柔化 / 奶油";
                    case 4 -> "普通录像 · 48 kHz 立体声";
                    case 5 -> "游戏目录 / "+(MediaFolders.name().length()>22?MediaFolders.name().substring(0,22)+"…":MediaFolders.name());
                    default -> "PNG · MP4 · 30 fps · 柔化";
                };
            } else if(kit.body==Body.FILM){title=FILM_METERS[i];sub=i<3?DETAIL[i]:i==3?"优先保护画面亮部":"中心和四角分区平衡";}
            else {title=METERS[i];sub=DETAIL[i];}
            label(g,title,405,y+19,16,active?INK:WHITE);label(g,sub,405,y+37,12,active?INK:DIM);
            if(tab==1){boolean star=starred(list[first+i]);label(g,star?"★":"☆",686,y+28,21,active?INK:star||hover==60+i?GOLD:DIM);}
            else if(active) label(g,"✓",687,y+29,18,INK);
        }
        if(tab==5 && kit.remaining()==0) label(g,"R   换相纸",395,444,17,GOLD);
        if(tab==0 && LaserDamage.defect(kit)!=0){
            g.setColor(hover==86?GOLD:new Color(67,75,84));g.fillRoundRect(390,315,330,42,6,6);
            label(g,"映射坏点  ·  Shift 更换传感器",404,342,17,hover==86?INK:WHITE);
        }
        if(tab==1)label(g,list.length>PER_PAGE?"‹    "+(1+first/PER_PAGE)+" / "+((list.length+PER_PAGE-1)/PER_PAGE)+"    ›":"PgUp / PgDn 换组",394,444,14,DIM);
        if(tab==1 && group==8){
            label(g,kit.lens==LensSpec.TILT50?"铭匠 Tilt：Shift + 方向键倾斜，Ctrl + 左右旋转":"移轴：方向键平移，Shift + 方向键倾斜",400,350,14,WHITE);
            label(g,"Home   复位镜头与对焦点",400,379,14,DIM);
        }
        done(g,hover);
    }
    private void done(Graphics2D g,int hover){
        g.setColor(WHITE);g.fillRoundRect(523,417,197,42,6,6);
        label(g,"完成   /   返回取景",549,444,17,INK);
        if(kit.body==Body.DIGITAL) {
            g.setColor(hover==22?new Color(70,75,80):new Color(43,48,55));g.fillRoundRect(508,52,212,38,6,6);
            label(g,"菜单样式",523,77,15,DIM);label(g,kit.layout.title,621,78,17,WHITE);label(g,dropdown<0?"▾":"▴",689,78,18,GOLD);
            if(dropdown>=0) for(int i=0;i<DIGITAL_LAYOUTS.length;i++) {
                var style=DIGITAL_LAYOUTS[i];int y=92+i*40;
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
