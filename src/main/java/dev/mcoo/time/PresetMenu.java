package dev.mcoo.time;

import java.awt.*;
import java.util.List;
import static dev.mcoo.time.CameraKit.Layout.*;
import static dev.mcoo.time.CameraMenu.Item;
import static dev.mcoo.time.Viewfinder.Setting.*;
import static org.lwjgl.glfw.GLFW.*;

/** Alternate control surfaces share CameraMenu's live settings and commit callbacks. */
final class PresetMenu {
    enum Result { REDRAW, CHANGED, CLOSE }
    private static final Color WHITE=new Color(245,246,249),GRAY=new Color(165,175,186),BLACK=new Color(12,14,17);
    private static final Color YELLOW=new Color(255,216,43),CYAN=new Color(63,207,235),BLUE=new Color(68,165,255);
    private static final Result DRAW=Result.REDRAW;
    private List<Item> groups;
    private Viewfinder view;
    private CameraKit.Layout layout;
    private Color accent;
    private int group,position,draft;
    private final int[] path=new int[4];
    private int depth;
    private boolean sidebar,shortcut;
    private Item edit;

    void open(Viewfinder v,List<Item> entries,boolean quick,int page) {
        view=v; layout=v.kit.layout; groups=entries;
        accent=layout==NIKON?YELLOW:layout==DJI?CYAN:BLUE;
        group=switch(layout) {
            case NIKON -> quick?4:v.session.dial==CameraMenu.Dial.PHOTO?0:1;
            case DJI -> page>=0?page:quick?2:0;
            case ARRI -> quick?0:1;
            default -> throw new IllegalStateException();
        };
        shortcut=quick && layout!=DJI;
        sidebar=!quick && layout!=DJI;
        depth=position=0;edit=null;
    }
    void refresh(List<Item> entries) {
        groups=entries;
        position=Math.min(position,current().children().size()-1);
    }
    private Item current() {
        Item node=groups.get(group);
        for(int i=0;i<depth;i++) node=node.children().get(path[i]);
        return node;
    }
    private boolean grid() { return depth==0 && (shortcut || layout==DJI); }
    private int columns(){return !grid()?1:layout==NIKON?6:layout==DJI?4:3;}
    private int firstGroup(){return layout==ARRI?1:0;}
    private int countGroups(){return layout==NIKON?4:groups.size()-firstGroup();}
    private void selectGroup(int n) {group=n;depth=position=0;}
    private Result back() {
        if(edit!=null) edit=null;
        else if(depth>0) position=path[--depth];
        else if(!sidebar && !grid()) sidebar=true;
        else return Result.CLOSE;
        return DRAW;
    }
    private Result enter() {
        if(edit!=null) {
            var item=edit; edit=null;item.commit().accept(draft);return Result.CHANGED;
        }
        if(sidebar) {sidebar=false; return DRAW;}
        Item item=current().children().get(position);
        if (!item.enabled()) return DRAW;
        if (!item.children().isEmpty()) { path[depth++]=position;position=0; }
        else if (item.option()!=null) {edit=item;draft=item.current();}
        else {item.commit().accept(0);return Result.CHANGED;}
        return DRAW;
    }
    private void step(int delta) {
        if(edit!=null) draft=Math.clamp(draft+delta,edit.min(),edit.max());
        else if(sidebar) selectGroup(firstGroup()+Math.floorMod(group-firstGroup()+delta,countGroups()));
        else position=Math.floorMod(position+delta,current().children().size());
    }
    Result key(int key) {
        switch(key) {
            case GLFW_KEY_TAB -> {if(edit!=null) return back();return Result.CLOSE;}
            case GLFW_KEY_ESCAPE, GLFW_KEY_BACKSPACE -> {return back();}
            case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> {return enter();}
            case GLFW_KEY_X -> {
                if(edit!=null) return back();
                if(shortcut || layout==DJI && group==2) return Result.CLOSE;
                open(view,groups,true,-1);
            }
            case GLFW_KEY_LEFT, GLFW_KEY_RIGHT -> {
                boolean right=key==GLFW_KEY_RIGHT;
                if(edit!=null || grid()) step(right?1:-1);
                else return right?enter():back();
            }
            case GLFW_KEY_UP, GLFW_KEY_DOWN -> {
                int direction=key==GLFW_KEY_UP?-1:1;
                if(edit!=null || !grid())step(direction);
                else {
                    int cols=columns(),count=current().children().size();
                    int row=Math.floorMod(position/cols+direction,Math.ceilDiv(count,cols));
                    position=Math.min(count-1,row*cols+position%cols);
                }
            }
            case GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> {
                int d=key==GLFW_KEY_PAGE_UP?-1:1;
                if(layout==DJI && edit==null) selectGroup(Math.floorMod(group+d,3));
                else step(d*(edit==null?1:10));
            }
            case GLFW_KEY_HOME, GLFW_KEY_END -> {
                boolean end=key==GLFW_KEY_END;
                if(edit!=null)draft=end?edit.max():edit.min();
                else if(sidebar)selectGroup(firstGroup()+(end?countGroups()-1:0));
                else position=end?current().children().size()-1:0;
            }
        }
        return DRAW;
    }
    Result scroll(int d) { step(d);return DRAW; }

    // Keep the footer clear from y=446 down. Paint and hit testing use identical bounds.
    static Rectangle adaptiveCell(boolean tiles,int count,int i){
        int columns=tiles?4:1,rows=Math.ceilDiv(count,columns);
        int top=tiles?86:68,gap=tiles?7:3;
        int pitch=Math.min(tiles?110:47,(446-top)/rows);
        return new Rectangle(tiles?16+178*(i%columns):228,top+pitch*(i/columns),tiles?172:498,pitch-gap);
    }
    private Rectangle cell(int i) {
        if(!grid())return adaptiveCell(false,current().children().size(),i);
        return switch(layout) {
            case DJI -> adaptiveCell(true,current().children().size(),i);
            case NIKON -> new Rectangle(8+121*(i%6),257+94*(i/6),118,90);
            case ARRI -> new Rectangle(12+240*(i%3),i<3?62:329,235,96);
            default -> throw new IllegalStateException();
        };
    }
    Result click(int x,int y,boolean right) {
        if(right || x<0 || x>=740 || y<0 || y>=470) return back();
        if(edit!=null) {
            if(x<200 || x>=540 || y<80 || y>390) return back();
            int row=(y-126)/51;
            if(y<126 || row>4) return DRAW;
            int n=draft+row-2;
            if(n<edit.min() || n>edit.max())return DRAW;
            draft=n;return enter();
        }
        if(layout==DJI && y<65 && x<540) {selectGroup(x/180);return DRAW;}
        if(y<57 && x>630 || grid() && layout==NIKON && y<207) return back();
        if(!grid() && x<222) {
            if(depth!=0) return back();
            int i=(y-68)/57;
            if(y>=68 && i<countGroups()) { selectGroup(i+firstGroup());sidebar=false; }
            return DRAW;
        }
        for(int i=0;i<current().children().size();i++) if(cell(i).contains(x,y)) {
            sidebar=false;position=i;return enter();
        }
        return DRAW;
    }
    private static void text(Graphics2D g,String s,int x,int y,int size,Color color,boolean centered) {
        g.setFont(new Font("SansSerif",Font.BOLD,size));g.setColor(color);
        g.drawString(s,centered?x-g.getFontMetrics().stringWidth(s)/2:x,y);
    }
    private static void fit(Graphics2D g,String s,int x,int cy,int width,int size,Color color,boolean centered){
        g.setFont(new Font("SansSerif",Font.BOLD,size));
        int pixels=g.getFontMetrics().stringWidth(s);
        if(pixels>width)g.setFont(g.getFont().deriveFont(size*(float)width/pixels));
        var fm=g.getFontMetrics();g.setColor(color);
        g.drawString(s,centered?x-fm.stringWidth(s)/2:x,cy+(fm.getAscent()-fm.getDescent())/2);
    }
    private void paintList(Graphics2D g) {
        if(depth>0) {
            text(g,"‹   "+groups.get(group).name(),21,103,17,accent,false);
            text(g,current().name(),21,141,17,WHITE,false);
        } else for(int i=0;i<countGroups();i++) {
            int n=i+firstGroup();boolean here=n==group;
            g.setColor(here?accent:new Color(37,40,44));g.fillRect(12,68+i*57,206,53);
            text(g,groups.get(n).name(),26,101+i*57,17,here?BLACK:WHITE,false);
        }
        int i=0;
        for(var item:current().children()) {
            Rectangle r=cell(i);boolean active=!sidebar && i==position;
            g.setColor(active?accent:new Color(31,34,38));g.fill(r);
            int center=r.y+r.height/2,size=Math.min(17,r.height/2);
            fit(g,item.name(),r.x+16,center,286,size,active?BLACK:item.enabled()?WHITE:GRAY,false);
            fit(g,item.value(),r.x+398,center,182,Math.min(size,15),active?BLACK:GRAY,true);
            i++;
        }
    }
    private void paintTiles(Graphics2D g) {
        int i=0;
        for(var item:current().children()) {
            Rectangle r=cell(i);boolean active=i==position;
            int mid=r.x+r.width/2;
            g.setColor(active?accent:new Color(36,40,44,243));
            g.fillRoundRect(r.x,r.y,r.width,r.height,layout==DJI?21:3,layout==DJI?21:3);
            fit(g,item.name(),mid,r.y+r.height/4,r.width-12,layout==ARRI?18:14,active?BLACK:item.enabled()?WHITE:GRAY,true);
            String val=item.value();
            fit(g,val,mid,r.y+r.height*2/3,r.width-12,val.length()>8?13:layout==ARRI?29:val.length()>5?16:21,active?BLACK:item.enabled()?accent:GRAY,true);
            i++;
        }
    }
    void paint(Graphics2D g) {
        boolean info=layout==NIKON && grid();
        g.setColor(new Color(8,11,15,layout==DJI?210:248));g.fillRoundRect(0,info?208:0,740,info?262:470,12,12);
        if(layout==DJI) {
            for(int i=0;i<3;i++) {
                text(g,groups.get(i).name(),i*180+90,40,19,i==group?accent:WHITE,true);
                if(i==group) {g.setColor(accent);g.fillRoundRect(i*180+40,51,100,4,4,4);}
            }
        } else {
            String title=layout==ARRI?(grid()?"HOME    /    "+view.kit.body.label:"MENU    /    "+current().name()):
                    info?"i    /    "+view.session.dial.title:current().name();
            text(g,title,17,info?239:40,21,accent,false);
            g.setColor(accent);g.fillRect(12,info?248:54,714,2);
        }
        if(!info) text(g,depth>0?"‹ 返回":"× 关闭",680,38,15,GRAY,true);
        if(layout==ARRI && grid()) {
            text(g,"STBY",48,206,22,new Color(82,224,141),false);
            text(g,view.session.dial.title+"   /   "+(view.session.dial==CameraMenu.Dial.PHOTO?view.value(FORMAT):view.kit.log?"ProRes 422 HQ   "+view.kit.curve.name:"H.264   MP4"),370,207,20,WHITE,true);
            text(g,view.focalLabel()+" mm     "+view.value(APERTURE)+"     "+view.session.af.distance(),370,260,31,WHITE,true);
            text(g,"FOCUS    /    "+view.session.af.mode.label,370,301,14,GRAY,true);
        }
        if(grid()) paintTiles(g); else paintList(g);
        String hint=info?"选择项目    Enter 确认    X 返回":layout==DJI?"点选参数    PgUp / PgDn 切换    右键返回":
                layout==ARRI?"滚轮 选择     Enter 确认     X HOME / LIVE     Tab 退出":"方向键 选择     Enter 确认     X  i 菜单     Tab 退出";
        text(g,hint,370,461,13,GRAY,true);
        if(edit==null) return;
        g.setColor(new Color(0,0,0,166));g.fillRect(0,0,740,470);
        g.setColor(BLACK);g.fillRoundRect(200,71,340,323,18,18);
        text(g,edit.name(),370,107,20,WHITE,true);
        for(int n=-2;n<=2;n++) {
            int val=draft+n,y=228+51*n;
            if(val<edit.min()||val>edit.max()) continue;
            if(n==0) {g.setColor(accent);g.fillRoundRect(211,y,318,48,8,8);}
            text(g,edit.option().apply(val),370,y+31,18,n==0?BLACK:WHITE,true);
            if(val==edit.current()) text(g,"✓",503,y+31,16,n==0?BLACK:accent,true);
        }
        text(g,"滚轮调节    左键 / 空格 / Enter 确认    Esc 取消",370,425,15,WHITE,true);
    }
}
