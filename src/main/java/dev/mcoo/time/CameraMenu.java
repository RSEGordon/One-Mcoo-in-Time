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
    record Item(String name,String value,List<Item> children,IntFunction<String> option,
                int min,int max,int current,IntConsumer commit) {
        Item named(String label) {return new Item(label,value,children,option,min,max,current,commit);}
        boolean enabled() { return !children.isEmpty() || commit!=null; }
    }
    static Item group(String name,Item... items) {
        return new Item(name,"›",List.of(items),null,0,0,0,null);
    }
    static Item action(String name,String value,Runnable fn) {
        return new Item(name,value,List.of(),null,0,0,0,fn==null?null:i->fn.run());
    }
    static Item choice(String name,int current,int min,int max,IntFunction<String> label,IntConsumer commit) {
        return new Item(name,label.apply(current),List.of(),label,min,max,current,commit);
    }
    static Item choices(String name,int current,String[] labels,IntConsumer commit) {
        return choice(name,current,0,labels.length-1,i->labels[i],commit);
    }
    static Item toggle(String name,boolean current,IntConsumer commit) {
        return choices(name,current?1:0,new String[]{"关","开"},commit);
    }

    private static final String[] TABS={"拍摄","曝光/颜色","对焦","设置"};
    private static final Color[] COLORS={new Color(235,75,60),new Color(235,90,143),new Color(153,117,232),new Color(242,178,50)};
    private static final Color WHITE=new Color(245,245,246), DIM=new Color(170,176,182), DARK=new Color(22,23,26);
    boolean open;
    private int tab,section,row,sub,depth,draft;
    private Item edit;
    private MenuCatalog catalog;
    Item fnItem(Viewfinder v,SettingId id){
        view=v;
        rebuild();
        return catalog.setting(id);
    }
    private void rebuild(){
        catalog=new MenuCatalog(view,this::close,shortcuts,alternate(),tab);
        groups=catalog.groups();
    }
    private boolean shortcuts;
    private List<Item> groups;
    private Viewfinder view;
    private final PresetMenu preset=new PresetMenu();
    private boolean alternate() {return !shortcuts && view.kit.digital() && view.kit.layout!=CameraKit.Layout.SONY;}

    void rewind(Viewfinder v){show(v);row=items().size()-1;enter();}
    void show(Viewfinder v) {
        shortcuts=false;
        view=v;open=true;v.menu=false;edit=null;depth=v.kit.digital()?0:2;section=row=sub=0;rebuild();v.overlay.invalidate();
        if (alternate()) preset.open(v,groups,false,-1);
    }
    void quick(Viewfinder v,int section) {
        show(v);
        preset.open(v,groups,true,section);
    }
    void direct(Viewfinder v,int group){
        view=v;open=true;v.menu=false;edit=null;shortcuts=true;section=group;depth=2;row=sub=0;
        rebuild();v.overlay.invalidate();
    }
    private void handle(PresetMenu.Result result) {
        if(result==PresetMenu.Result.CLOSE) close();
        if(result==PresetMenu.Result.CHANGED && open) {rebuild();preset.refresh(groups);}
        view.overlay.invalidate();
    }
    private void close() {open=shortcuts=false;view.kit.save();view.overlay.invalidate();}
    private Item parent(){return groups.get(section).children.get(row);}
    private List<Item> items(){return depth==3 ? parent().children : groups.get(section).children;}
    private int index(){return depth==3?sub:row;}
    private void back() {
        if(edit!=null) edit=null;
        else if(!view.kit.digital() && depth<=2) close();
        else if(shortcuts && depth<=2)close();
        else if(depth>0) depth--;
        else close();
    }
    private void enter() {
        if(edit!=null) {edit.commit.accept(draft);edit=null;if(open)rebuild();return;}
        if(depth<2) {depth++;return;}
        Item item=items().get(index());
        if(!item.children.isEmpty()) {depth=3;sub=0;}
        else if(item.option!=null) {edit=item; draft=item.current;}
        else if(item.enabled()) item.commit.accept(0);
    }
    private void jump(boolean end){
        if(edit!=null)draft=end?edit.max:edit.min;
        else if(depth==0){tab=end?TABS.length-1:0;section=row=sub=0;rebuild();}
        else if(depth==1){section=end?groups.size()-1:0;row=sub=0;}
        else if(depth==2)row=end?items().size()-1:0;
        else sub=end?items().size()-1:0;
    }
    private void step(int d) {
        if(edit!=null) draft=Math.clamp(draft+d,edit.min,edit.max);
        else if(depth==0) {tab=Math.floorMod(tab+d,TABS.length); section=row=sub=0;rebuild();}
        else if(depth==1) {section=Math.floorMod(section+d,groups.size());row=0;}
        else if(depth==2) row=Math.floorMod(row+d,items().size());
        else sub=Math.floorMod(sub+d,items().size());
    }
    void scroll(int d,int x,int y) {
        if(alternate()) handle(preset.scroll(d));
        else {
            if(edit==null && view.kit.digital()){
                if(y<77 || y>=413)return;
                if(x>=349 && x<732)depth=Math.max(2,depth);
                else if(x>=(shortcuts?10:145) && x<343)depth=1;
                else if(!shortcuts && x>=8 && x<139)depth=0;
                else return;
            }
            step(d);view.overlay.invalidate();
        }
    }
    void key(int key) {
        if(alternate()) {handle(preset.key(key));return;}
        if(key==GLFW_KEY_HOME || key==GLFW_KEY_END){
            jump(key==GLFW_KEY_END);view.overlay.invalidate();return;
        }
        if(!view.kit.digital() && edit==null) {
            int stride=view.kit.body==CameraKit.Body.FILM?3:1;
            switch(key) {
                case GLFW_KEY_ESCAPE, GLFW_KEY_BACKSPACE -> back();
                case GLFW_KEY_TAB -> close();
                case GLFW_KEY_UP -> step(-stride);
                case GLFW_KEY_DOWN -> step(stride);
                case GLFW_KEY_LEFT -> step(-1);
                case GLFW_KEY_RIGHT -> step(1);
                case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> enter();
            }
            view.overlay.invalidate();return;
        }
        switch(key) {
            case GLFW_KEY_LEFT -> {if(shortcuts && depth==2 && edit==null)depth=1;else back();}
            case GLFW_KEY_ESCAPE, GLFW_KEY_BACKSPACE -> back();
            case GLFW_KEY_TAB -> { if(edit!=null) back(); else close(); }
            case GLFW_KEY_ENTER, GLFW_KEY_RIGHT, GLFW_KEY_SPACE -> enter();
            case GLFW_KEY_UP -> step(-1);
            case GLFW_KEY_DOWN -> step(1);
            case GLFW_KEY_PAGE_UP -> step(edit==null?-1:-10);
            case GLFW_KEY_PAGE_DOWN -> step(edit==null?1:10);

        }
        view.overlay.invalidate();
    }
    void click(int x,int y,boolean right) {
        if(alternate()) {handle(preset.click(x,y,right));return;}
        if(!view.kit.digital() && edit==null) {
            if(right || x<0 || x>=740 || y<0 || y>=420) back();
            else {
                int i=analogHit(x,y);
                if(i>=0) {if(depth==3)sub=i;else row=i;enter();}
            }
            view.overlay.invalidate();return;
        }
        int i=(y-77)/48;
        if(right || y<0 || y>=470 || x<0 || x>=740) back();
        else if(edit!=null) {
            int delta=Math.floorDiv(y-222+24,48);
            if(x<410 || x>=730 || y<73 || y>=373)back();
            else if(Math.abs(delta)<=2 && draft+delta>=edit.min && draft+delta<=edit.max){draft+=delta;enter();}
        } else if(y<65 || y>=413) {
            if(x>630 || y>=413)back();
        } else if(y>=77) {
            if((y-77)%48>=44)return;
            if(shortcuts && x<347){if(x>=10 && x<342 && i<groups.size()){section=i;depth=2;row=0;}}
            else if(x>=8 && x<139 && i<TABS.length) {tab=i;depth=1;section=row=0;rebuild();}
            else if(x>=145 && x<343 && i+offset(section,groups.size())<groups.size()) {section=i+offset(section,groups.size());depth=2;row=0;}
            else if(x>=349 && x<732 && i+offset(index(),items().size())<items().size()) {
                i+=offset(index(),items().size());
                if(depth==3) sub=i; else {depth=2;row=i;}
                enter();
            }
        }
        view.overlay.invalidate();
    }
    private static int offset(int sel,int count){return Math.clamp(sel-3,0,Math.max(0,count-7));}
    private void label(Graphics2D g,String s,int x,int y,int size,Color c) {
        g.setFont(new Font("SansSerif",Font.BOLD,size)); g.setColor(c); g.drawString(s,x,y);
    }
    private void line(Graphics2D g,int column,int i,String name,String value,boolean selected) {
        int x=column==0?8:column==1?145:349, width=column==0?131:column==1?198:383, y=77+i*48;
        if(shortcuts && column==1){x=10;width=332;}
        boolean active=selected && column==Math.min(depth,2);
        g.setColor(active?COLORS[tab]:selected?new Color(67,69,74):new Color(36,38,42));g.fillRect(x,y,width,44);
        label(g,name,x+12,y+29,16,WHITE);
        if(!value.isEmpty()) {
            g.setFont(new Font("SansSerif",Font.BOLD,15));
            int room=width-36-(int)(g.getFontMetrics().stringWidth(name)*1.08);
            int size=Math.clamp(15*room/Math.max(1,g.getFontMetrics().stringWidth(value)),10,15);
            g.setFont(g.getFont().deriveFont((float)size));
            label(g,value,x+width-12-g.getFontMetrics().stringWidth(value),y+28,size,active?WHITE:DIM);
        }
    }
    void paint(Graphics2D g) {
        if(alternate()) {preset.paint(g);return;}
        if(!view.kit.digital()) paintAnalog(g);
        else {
        g.setColor(DARK);g.fillRoundRect(0,0,740,470,10,10);
        label(g,(shortcuts?"常用设置":"MENU   /   "+TABS[tab])+"   /   "+(depth==3?parent().name:groups.get(section).name),18,37,20,WHITE);
        label(g,view.session.dial.title,630,37,16,DIM);
        g.setColor(COLORS[tab]);g.fillRect(8,56,724,3);
        if(!shortcuts)for(int i=0;i<TABS.length;i++) line(g,0,i,TABS[i],"",i==tab);
        else {
            label(g,"← 返回分类    → 进入设置",22,294,15,DIM);
            label(g,switch(section){
                case 0 -> "Log 需 HDR 光影，录像需 FFmpeg";
                case 1 -> "Space 拍摄 / 结束    V 录制延时";
                case 2 -> "F5 预览色彩    F10 滤镜与 LUT";
                default -> view.kit.action()?"P 切机位    H 水平锁定    K 防抖":"N 对焦模式    Z 放大    K 峰值";
            },22,324,15,DIM);
            label(g,"Ctrl + O 输出目录    游戏中 "+RideRecorder.monitorKey()+" 剪辑",22,355,14,DIM);
        }
        int base=offset(section,groups.size());
        for(int i=base;i<Math.min(groups.size(),base+7);i++) line(g,1,i-base,(i+1)+"   "+groups.get(i).name,"",i==section);
        var list=items();
        base=offset(index(),list.size());
        for(int i=base;i<Math.min(list.size(),base+7);i++) line(g,2,i-base,list.get(i).name,list.get(i).value,i==index());
        if(list.size()>7)label(g,(index()+1)+" / "+list.size()+"  ↕",530,37,14,DIM);
        }
        if(edit!=null) {
            g.setColor(new Color(0,0,0,180));g.fillRect(0,60,740,348);
            g.setColor(DARK);g.fillRect(410,73,320,300);
            label(g,edit.name,430,105,18,WHITE);
            for(int i=-2;i<=2;i++) {
                int n=draft+i,y=222+i*48;
                if(n<edit.min || n>edit.max) continue;
                if(i==0) {g.setColor(view.kit.digital()?COLORS[tab]:new Color(163,87,37));g.fillRect(420,y-22,300,44);}
                String option=edit.option.apply(n);
                label(g,option,432,y+6,option.length()>21?14:17,i==0?WHITE:DIM);
                if(n==edit.current) label(g,"✓",684,y+6,18,WHITE);
            }
        }
        label(g,edit==null?"Enter 进入    滚轮选择    Home / End 首尾    右键 / Esc 返回    Tab 退出":"滚轮 调节     PgUp / PgDn 快调     左键 / 空格 / Enter 确认     Esc 取消",18,445,15,view.kit.body==CameraKit.Body.INSTANT?DARK:DIM);
    }

    private Rectangle analogCell(int i) {
        return view.kit.body==CameraKit.Body.INSTANT ? new Rectangle(324,58+i*33,386,31)
                : new Rectangle(22+i%3*234,62+i/3*51,226,48);
    }
    private int analogHit(int x,int y) {
        for(int i=0;i<items().size();i++) if(analogCell(i).contains(x,y)) return i;
        return -1;
    }
    private void paintAnalog(Graphics2D g) {
        var k=view.kit;
        boolean instant=k.body==CameraKit.Body.INSTANT;
        Color paper=new Color(245,238,219),amber=new Color(245,178,69),ink=new Color(32,30,26);
        g.setColor(instant?paper:ink);g.fillRoundRect(0,0,740,470,18,18);
        label(g,depth==3?parent().name:instant?"拍立得    /    INSTANT":"胶片相机    /    "+k.gate.title,24,43,22,instant?ink:amber);
        label(g,"ISO "+k.stock().iso+"      剩余 "+k.remaining()+" / "+k.capacity(),490,42,18,instant?ink:WHITE);
        if(instant) {
            var imprint=InstantPrint.imprint(k,java.time.LocalDateTime.now());
            g.setColor(imprint.border());g.fillRect(25,76,267,326);
            g.setColor(ink);g.fillRect(42,93,233,233);
            for(int i=0;i<5;i++) {
                int shade=65+i*40;
                g.setColor(k.stock().mono()?new Color(shade,shade,shade):new Color[]{new Color(214,77,60),new Color(242,151,54),amber,new Color(72,158,114),new Color(68,129,179)}[i]);
                g.fillRect(42+i*46,93,47,233);
            }
            var preview=(Graphics2D)g.create();preview.translate(25,76);imprint.draw(preview,17,233);preview.dispose();
            label(g,"65 mm    F8    ·    1 : 1",66,390,15,imprint.border().getGreen()<100?WHITE:ink);
        } else {
            g.setColor(amber);for(int x=24;x<720;x+=26)g.fillRoundRect(x,51,14,6,3,3);
        }
        for(int i=0;i<items().size();i++) {
            var r=analogCell(i);var item=items().get(i);
            g.setColor(i==index()?amber:instant?Color.WHITE:new Color(57,53,48));
            g.fillRoundRect(r.x,r.y,r.width,r.height,8,8);
            Color text=i==index()||instant?ink:WHITE;
            label(g,item.name,r.x+14,r.y+(instant?23:18),14,text);
            label(g,item.value,r.x+(instant?179:14),r.y+(instant?23:39),instant?16:item.value.length()>13?15:17,text);
        }
    }
}
