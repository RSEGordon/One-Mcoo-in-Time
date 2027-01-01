package dev.mcoo.time;

import java.awt.*;
import java.io.IOException;
import java.util.Arrays;
import static org.lwjgl.glfw.GLFW.*;

/** Direct controls: the photographer can see the effect without closing a modal dialog. */
final class FilterTray {
    private static final Color AMBER=new Color(255,188,79),INK=new Color(20,23,27),DIM=new Color(184,193,203);
    enum Control {
        GLASS("镜前滤镜"), GRADE("滤镜规格"), ND("减光镜"), STARS("星芒强度"),
        RECIPE("摄影配方"), LUT("调色 LUT"), MIX("LUT 强度");
        final String label;
        Control(String label){this.label=label;}
    }
    private static final Control[] ROWS=Control.values();
    boolean open;
    private int row;
    private String message="";
    private int count(Viewfinder v){return v.film()?4:7;}
    void stars(Viewfinder v){show(v);row=3;}
    void show(Viewfinder v){
        open=true;row=0;message="";
        if(v.kit.digital())try{v.session.optics.scan();}catch(IOException e){message="无法读取 LUT 目录";}
        v.overlay.invalidate();
    }
    void key(Viewfinder v,int key){
        switch(key){
            case GLFW_KEY_ESCAPE,GLFW_KEY_F10,GLFW_KEY_ENTER,GLFW_KEY_SPACE,GLFW_KEY_TAB -> open=false;
            case GLFW_KEY_UP,GLFW_KEY_DOWN -> row=Math.floorMod(row+(key==GLFW_KEY_UP?-1:1),count(v));
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT -> step(v,key==GLFW_KEY_LEFT?-1:1);
            case GLFW_KEY_R -> reset(v);
        }
        v.overlay.invalidate();
    }
    void click(Viewfinder v,int x,int y,int wheel,boolean back){
        if(back){open=false;return;}
        int i=Math.floorDiv(y-58,46);
        if(x>=10 && x<372 && i>=0 && i<count(v)){
            row=i;step(v,wheel!=0?wheel:x<162?-1:1);
        }else if(wheel!=0)step(v,wheel);
        else if(y>=height(v)-56 && y<height(v) && x>0 && x<380)key(v,x<180?GLFW_KEY_R:GLFW_KEY_ENTER);
        else if(x<0 || x>380 || y<0 || y>=height(v))open=false;
    }
    void reset(Viewfinder v) {
        v.session.optics.diffuser=v.session.timing.nd=0;v.session.optics.grade=1;
        if(v.kit.digital()){v.session.recipe=Recipe.PRESETS[0];v.session.optics.removeLut();}
        message="已卸下滤镜";
    }
    private void step(Viewfinder v,int delta){adjust(v,ROWS[row],delta);}
    String adjust(Viewfinder v,Control control,int delta){
        Optics o=v.session.optics;message="";
        switch(control){
            case GLASS -> {o.diffuser=Math.floorMod(o.diffuser+delta,4);if(o.diffuser==3)o.grade=Math.min(o.grade,2);}
            case GRADE -> {if(o.diffuser==0)message="先选择黑柔、白柔或星光镜";else o.grade=Math.clamp(o.grade+delta,0,o.diffuser==3?2:3);}
            case ND -> v.session.timing.nd=Math.clamp(v.session.timing.nd+delta,0,v.film()?16:TimedDrive.AUTO_ND);
            case STARS -> v.starLevel(Math.clamp(v.starLevel()+delta,0,Optics.STARS.length-1));
            case RECIPE -> v.session.recipe=nextRecipe(v,delta);
            case LUT -> {try{o.adjust(Optics.Control.FILTER.ordinal(),delta);}catch(IOException e){message=e.getMessage();}}
            case MIX -> o.mix=Math.clamp(o.mix+delta,0,10);
        }
        return message;
    }
    static Recipe nextRecipe(Viewfinder v,int delta){
        int current=Arrays.asList(Recipe.PRESETS).indexOf(v.session.recipe);
        return Recipe.PRESETS[Math.floorMod(current+delta,Recipe.PRESETS.length)];
    }
    private int height(Viewfinder v){return 172+46*count(v);}
    private static void label(Graphics2D g,String s,int x,int y,int size,Color color){
        g.setColor(color);g.setFont(new Font("SansSerif",Font.BOLD,size));g.drawString(s,x,y);
    }
    void paint(Graphics2D target,Viewfinder v,int w,int h){
        var g=(Graphics2D)target.create();
        try{
            g.translate(16,h/2-247);int total=height(v);Optics o=v.session.optics;
            g.setColor(new Color(15,18,22,242));g.fillRoundRect(0,0,380,total,17,17);
            label(g,"滤镜   /   FILTERS",18,34,18,AMBER);label(g,"F10    右键返回",251,34,14,DIM);
            for(int i=0;i<count(v);i++){
                String value=switch(ROWS[i]){
                    case GLASS -> o.filterName();case GRADE -> o.filterSpec();case ND -> TimedDrive.ndLabel(v.session.timing.nd);
                    case STARS -> Optics.STARS[v.starLevel()]+"   /   "+o.spikes()+" 芒";
                    case RECIPE -> v.session.recipe.name();case LUT -> o.hasLuts()?o.value(Optics.Control.FILTER.ordinal(),v):"未导入";
                    case MIX -> o.mix*10+"%";
                };
                int y=58+i*46;Color fg=i==row?INK:Color.WHITE;
                g.setColor(i==row?AMBER:new Color(44,48,55));g.fillRoundRect(12,y,356,42,7,7);
                label(g,ROWS[i].label,24,y+27,15,fg);label(g,"‹",140,y+28,21,fg);label(g,"›",344,y+28,21,fg);
                label(g,value.length()>16?value.substring(0,15)+"…":value,171,y+27,15,fg);
            }
            String hint=row==3?"Shift + O   星芒   ·   对准点光源，试试 F11–F16":v.film()?"镜前效果作用于底片，光学窗不预览曝光":row>=5?"config/one_mcoo_in_time/luts/*.cube":"镜前滤镜和 ND 参与成像 · 配方与 LUT 用于直出";
            if(row<2 && !v.film())hint=switch(o.diffuser){
                case 1 -> "黑柔 · 扩散高光，保留暗部反差";
                case 2 -> "白柔 · 扩散范围更广，阴影更柔和";
                case 3 -> "星光镜 · 改变光芒方向，不增加柔光";
                default -> o.glassValue(Optics.Glass.COATING.ordinal())+"镀膜 · 光晕随镜头镀膜和柔光镜变化";
            };
            label(g,message.isEmpty()?hint:message,16,total-86,13,DIM);
            label(g,"悬停滚轮调值    ↑ ↓ 换项    ← → 调整",16,total-64,13,DIM);
            label(g,"R   全部卸下",28,total-22,16,Color.WHITE);label(g,"空格 / Enter 完成",212,total-22,16,AMBER);
        }finally{g.dispose();}
    }
}
