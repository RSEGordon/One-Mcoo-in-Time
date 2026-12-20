package dev.mcoo.time;

import java.awt.*;
import java.util.List;
import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import static org.lwjgl.glfw.GLFW.*;
import static dev.mcoo.time.Viewfinder.Setting.*;

/** Camera MENU: category → group → item → optional sub-menu → value. */
final class CameraMenu {
    enum Dial {
        PHOTO("静止影像"), MOVIE("动态影像"), SQ("S&Q");
        final String title;
        Dial(String title) { this.title=title; }
    }
    private record Item(String name,String value,List<Item> children,IntFunction<String> option,
                        int min,int max,int current,IntConsumer commit) {}
    private static Item group(String name,Item... items) {
        return new Item(name,"›",List.of(items),null,0,0,0,null);
    }
    private static Item action(String name,String value,Runnable fn) {
        return new Item(name,value,List.of(),null,0,0,0,i->fn.run());
    }
    private static Item choice(String name,int current,int min,int max,IntFunction<String> label,IntConsumer commit) {
        return new Item(name,label.apply(current),List.of(),label,min,max,current,commit);
    }
    private static Item choices(String name,int current,String[] labels,IntConsumer commit) {
        return choice(name,current,0,labels.length-1,i->labels[i],commit);
    }
    private static Item toggle(String name,boolean current,IntConsumer commit) {
        return choices(name,current?1:0,new String[]{"关","开"},commit);
    }

    private static final String[] TABS={"拍摄","曝光/颜色","对焦","设置"};
    private static final Color[] COLORS={new Color(235,75,60),new Color(235,90,143),new Color(153,117,232),new Color(242,178,50)};
    private static final Color WHITE=new Color(245,245,246), DIM=new Color(170,176,182), DARK=new Color(22,23,26);
    boolean open;
    private int tab,section,row,sub,depth,draft;
    private Item edit;
    private List<Item> groups;
    private Viewfinder view;

    private Item rate(CameraKit k) {
        return choice("记录帧速率",Arrays.binarySearch(CameraKit.RATES,k.fps),0,CameraKit.RATES.length-1,
                i->CameraKit.RATES[i]+"p",i->k.fps=CameraKit.RATES[i]);
    }
    private void rebuild() {
        var v=view; var t=v.timing; var k=v.kit;
        boolean still=v.dial==Dial.PHOTO;
        Item exposure=choices("照相模式",v.manual?1:0,new String[]{"A  光圈优先","M  手动曝光"},i->{if((i==1)!=v.manual)v.adjust(MODE,1);});
        Item follow=choices("对焦",t.continuous?1:0,new String[]{"首帧锁定","持续"},i->t.continuous=i!=0);
        Item ae=choices("AE跟踪灵敏度",t.ae,new String[]{"锁定","低","中","高"},i->t.ae=i);
        Item iso=choice("ISO",v.sensitivity,0,7,i->"ISO "+(100<<i),i->v.sensitivity=i);
        Item movie=choices("文件格式（动态影像）",k.log?1:0,new String[]{"H.264 MP4","S-Log3 MOV"},i->k.log=i==1);
        Item mode=group("照相模式",exposure);
        Item delay=choices(still?"拍摄模式":"自拍定时",v.drive,still?new String[]{"单张拍摄","自拍定时 2秒","自拍定时 10秒"}:new String[]{"关","2秒","10秒"},i->{v.drive=i;if(still)t.intervalPhotos=false;});
        Item slow=group("慢门合成",choices("合成方式",t.trails?1:0,new String[]{"时间平均","光轨 · 变亮"},i->t.trails=i!=0),
                choice("减光镜",t.nd,0,17,i->i==0?"自动 ND":i==1?"无 ND":"ND "+(i-1)+" 档",i->t.nd=i),follow);
        if(tab==0 && still) {
            Item photo=choice("文件格式（静止影像）",k.selected().ordinal(),0,Capture.supportsHdr()?Capture.Format.values().length-1:1,
                    i->Capture.Format.values()[i].label,i->k.photo=Capture.Format.values()[i]);
            Item interval=group("间隔拍摄功能",toggle("间隔拍摄",t.intervalPhotos,i->{t.intervalPhotos=i==1;v.drive=0;}),
                    choice("拍摄开始时间",t.delay,1,5999,i->i/60+"分 "+i%60+"秒",i->t.delay=i),
                    choice("拍摄间隔",t.interval,1,60,i->i+"秒",i->t.interval=i),
                    choice("拍摄次数",t.count,1,9999,i->i+"张",i->t.count=i),ae,follow);
            Item quality=k.stock()==null?group("影像质量/记录",photo,movie,group("动态影像设置",rate(k))):
                    group("影像质量/记录",action("胶卷直出","PNG",()->{}));
            groups=List.of(quality,mode,group("拍摄模式",delay,interval),group("快门/静音",slow),
                    group("拍摄显示",toggle("网格线显示",v.grid,i->v.grid=i!=0)));
        } else if(tab==0) {
            int[] rates={1,2,4,8,15,24,25,30,50,60};
            Item sq=choices("拍摄模式（S&Q/延时）",t.slowQuick?0:1,new String[]{"慢和快动作","缩时摄影"},i->t.slowQuick=i==0);
            Item lapse=group("缩时摄影设置",rate(k),choice("间隔时间",t.lapseSeconds,1,60,i->i+"秒",i->t.lapseSeconds=i),
                    choice("拍摄帧数",t.lapseFrames,0,9999,i->i==0?"不限":i+"帧",i->t.lapseFrames=i),ae,follow);
            Item speed=group("慢和快设置",rate(k),choice("帧速率",Arrays.binarySearch(rates,t.captureRate),0,rates.length-1,
                    i->rates[i]+" fps",i->t.captureRate=rates[i]));
            groups=List.of(group("影像质量/记录",movie,group("动态影像设置",rate(k)),speed,lapse),
                    v.dial==Dial.SQ?group("照相模式",exposure,sq):mode,group("拍摄选项",delay),group("快门/静音",slow));
        } else if(tab==1) {
            Item bulb=group("BULB定时器设置",toggle("BULB定时器",t.bulbTimer,i->t.bulbTimer=i==1),
                    choice("曝光时间",t.bulbSeconds,2,900,i->i+"秒",i->t.bulbSeconds=i));
            if(k.stock()!=null) iso=action("ISO（胶卷固定）",Integer.toString(v.iso()),()->{});
            groups=List.of(still?group("曝光",bulb,iso):group("曝光",iso),
                    group("曝光补偿",choice("曝光补偿",v.thirds,-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3f),i->v.thirds=i)),
                    group("测光",choices("测光模式",k.meter,new String[]{"平均","中央重点","点测光","光影原生"},i->k.meter=i)),
                    group("白平衡",choice("白平衡",v.white,0,Viewfinder.TEMPS.length-1,i->Viewfinder.TEMPS[i]+"K",i->v.white=i)),
                    group("颜色/色调",choices("创意外观",v.look,Viewfinder.LOOKS,i->v.look=i)));
        } else if(tab==2) {
            var af=v.af;
            groups=List.of(group("AF/MF",choice("对焦模式",af.mode.ordinal(),0,Focus.Mode.values().length-1,
                    i->Focus.Mode.values()[i].label,i->af.select(Focus.Mode.values()[i])),
                    choice("AF跟踪灵敏度",af.sensitivity,0,4,i->Integer.toString(i+1),i->af.sensitivity=i)),
                    group("对焦区域",choice("对焦区域",af.area.ordinal(),0,Focus.Area.values().length-1,
                            i->Focus.Area.values()[i].label,i->af.cycleArea(i-af.area.ordinal()))),
                    group("被摄体识别",choice("识别目标",af.target.ordinal(),0,Focus.Target.values().length-1,
                            i->Focus.Target.values()[i].label,i->af.cycleTarget(i-af.target.ordinal()))),
                    group("峰值显示",toggle("峰值显示",af.peaking,i->af.peaking=i!=0)));
        } else {
            groups=List.of(group("操作自定义",action("镜头与滤镜","L",()->jump(1)),action("镜头特性","O",()->jump(2)),action("对焦辅助","J",()->jump(3))),
                    group("器材",action("器材库","B",()->{close();v.bag();}),action("HiOre 快速拍摄","›",()->{close();v.hiore();})));
        }
    }
    private void jump(int page) {close();view.openMenu(page);}
    void show(Viewfinder v) {
        view=v;open=true;v.menu=false;edit=null;depth=0;section=row=sub=0;rebuild();v.overlay.invalidate();
    }
    private void close() {open=false;view.kit.save();view.overlay.invalidate();}
    private Item parent(){return groups.get(section).children.get(row);}
    private List<Item> items(){return depth==3 ? parent().children : groups.get(section).children;}
    private int index(){return depth==3?sub:row;}
    private void back() {
        if(edit!=null) edit=null;
        else if(depth>0) depth--;
        else close();
    }
    private void enter() {
        if(edit!=null) {edit.commit.accept(draft);edit=null;if(open)rebuild();return;}
        if(depth<2) {depth++;return;}
        Item item=items().get(index());
        if(!item.children.isEmpty()) {depth=3;sub=0;}
        else if(item.option!=null) {edit=item; draft=item.current;}
        else item.commit.accept(0);
    }
    private void step(int d) {
        if(edit!=null) draft=Math.clamp(draft+d,edit.min,edit.max);
        else if(depth==0) {tab=Math.floorMod(tab+d,TABS.length); section=row=sub=0;rebuild();}
        else if(depth==1) {section=Math.floorMod(section+d,groups.size());row=0;}
        else if(depth==2) row=Math.floorMod(row+d,items().size());
        else sub=Math.floorMod(sub+d,items().size());
    }
    void key(int key) {
        switch(key) {
            case GLFW_KEY_ESCAPE, GLFW_KEY_LEFT, GLFW_KEY_BACKSPACE -> back();
            case GLFW_KEY_TAB -> { if(edit!=null) back(); else close(); }
            case GLFW_KEY_ENTER, GLFW_KEY_RIGHT, GLFW_KEY_SPACE -> enter();
            case GLFW_KEY_UP -> step(-1);
            case GLFW_KEY_DOWN -> step(1);
            case GLFW_KEY_PAGE_UP -> step(edit==null?-1:-10);
            case GLFW_KEY_PAGE_DOWN -> step(edit==null?1:10);
            case GLFW_KEY_HOME -> {if(edit!=null)draft=edit.min;}
            case GLFW_KEY_END -> {if(edit!=null)draft=edit.max;}
        }
        view.overlay.invalidate();
    }
    void click(int x,int y,boolean right) {
        int i=(y-77)/48;
        if(right || y<65 || y>413 || x<0 || x>740) back();
        else if(edit!=null) {
            if(x<410) back(); else if(y<195) step(-1); else if(y>249) step(1); else enter();
        } else if(y>=77) {
            if(x<142 && i<TABS.length) {tab=i;depth=1;section=row=0;rebuild();}
            else if(x>=142 && x<347 && i<groups.size()) {section=i;depth=2;row=0;}
            else if(x>=347 && i<items().size()) {
                if(depth==3) sub=i; else {depth=2;row=i;}
                enter();
            }
        }
        view.overlay.invalidate();
    }
    private void label(Graphics2D g,String s,int x,int y,int size,Color c) {
        g.setFont(new Font("SansSerif",Font.BOLD,size)); g.setColor(c); g.drawString(s,x,y);
    }
    private void line(Graphics2D g,int column,int i,String name,String value,boolean selected) {
        int x=column==0?8:column==1?145:349, width=column==0?131:column==1?198:383, y=77+i*48;
        boolean active=selected && column==Math.min(depth,2);
        g.setColor(active?COLORS[tab]:selected?new Color(67,69,74):new Color(36,38,42));g.fillRect(x,y,width,44);
        label(g,name,x+12,y+29,16,WHITE);
        if(!value.isEmpty()) {
            g.setFont(new Font("SansSerif",Font.BOLD,15));
            label(g,value,x+width-12-g.getFontMetrics().stringWidth(value),y+28,15,active?WHITE:DIM);
        }
    }
    void paint(Graphics2D g) {
        g.setColor(DARK);g.fillRoundRect(0,0,740,470,10,10);
        label(g,"MENU   /   "+TABS[tab]+"   /   "+(depth==3?parent().name:groups.get(section).name),18,37,20,WHITE);
        label(g,view.dial.title,630,37,16,DIM);
        g.setColor(COLORS[tab]);g.fillRect(8,56,724,3);
        for(int i=0;i<TABS.length;i++) line(g,0,i,TABS[i],"",i==tab);
        for(int i=0;i<groups.size();i++) line(g,1,i,(i+1)+"   "+groups.get(i).name,"",i==section);
        var list=items();
        for(int i=0;i<list.size();i++) line(g,2,i,list.get(i).name,list.get(i).value,i==index());
        if(edit!=null) {
            g.setColor(new Color(0,0,0,180));g.fillRect(0,60,740,348);
            g.setColor(DARK);g.fillRect(410,73,320,300);
            label(g,edit.name,430,105,18,WHITE);
            for(int i=-2;i<=2;i++) {
                int n=draft+i,y=222+i*48;
                if(n<edit.min || n>edit.max) continue;
                if(i==0) {g.setColor(COLORS[tab]);g.fillRect(420,y-22,300,44);}
                label(g,edit.option.apply(n),438,y+6,17,i==0?WHITE:DIM);
                if(n==edit.current) label(g,"✓",684,y+6,18,WHITE);
            }
        }
        label(g,edit==null?"方向键 移动     Enter 确认     Esc 返回     MENU 退出":"滚轮 调节     PgUp / PgDn  快调     Enter 确认     Esc 取消",18,445,15,DIM);
    }
}
