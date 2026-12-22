package dev.mcoo.time;

import java.awt.*;
import static org.lwjgl.glfw.GLFW.*;

/** A live, reversible preview. The original selection is restored on cancel. */
final class ColorPanel {
    private static final String[] NOTES={"自然对比 · 日常记录","高饱和与硬朗反差","冷暗部 · 暖高光","中性灰阶","柔和肤色 · 低反差","深绿与蓝天","明快饱和","低饱和 · 保留层次","提亮中间调 · 清凉","低反差 · 柔和高光","暖色褪黑 · 旧相纸","深黑与亮白"};
    private static final Color GOLD=new Color(255,187,67),INK=new Color(16,20,25),DIM=new Color(186,196,205);
    boolean open;
    private boolean white;
    private int savedLook,savedWhite;
    void show(Viewfinder v,boolean wb){
        if(Capture.recordingLabel()!=null){v.notify("请先停止录制");return;}
        savedLook=v.session.look;savedWhite=v.session.white;open=true;white=wb;v.overlay.invalidate();
    }
    void cancel(Viewfinder v){if(open){v.session.look=savedLook;v.session.white=savedWhite;open=false;}}
    private int current(Viewfinder v){return white?v.session.white:v.session.look;}
    private int count(){return white?CameraSession.TEMPS.length:CameraSession.LOOKS.length;}
    private int first(Viewfinder v){return Math.clamp(current(v)-3,0,count()-7);}
    void step(Viewfinder v,int d){
        int i=Math.clamp(current(v)+d,0,count()-1);
        if(!white)v.session.look=i;else if(v.session.ae.mode!=Exposure.Mode.AUTO)v.session.white=i;
        v.overlay.invalidate();
    }
    void key(Viewfinder v,int k){
        switch(k){
            case GLFW_KEY_ESCAPE,GLFW_KEY_BACKSPACE -> cancel(v);
            case GLFW_KEY_ENTER,GLFW_KEY_SPACE,GLFW_KEY_F5 -> open=false;
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT,GLFW_KEY_TAB -> white=!white;
            case GLFW_KEY_C -> white=false;
            case GLFW_KEY_W -> white=true;
            case GLFW_KEY_UP -> step(v,-1);
            case GLFW_KEY_DOWN -> step(v,1);
            case GLFW_KEY_HOME -> step(v,-count());
            case GLFW_KEY_END -> step(v,count());
        }
        v.overlay.invalidate();
    }
    void click(Viewfinder v,int x,int y,boolean back){
        if(back || x<0 || y<0 || x>=342 || y>=462){cancel(v);return;}
        if(y<53)white=x>=171;
        else if(y>=60 && y<354)step(v,first(v)+(y-60)/42-current(v));
        else if(y>=402){if(x<171)cancel(v);else open=false;}
    }
    void paint(Graphics2D target,Viewfinder v,int h){
        var g=(Graphics2D)target.create();
        try{
            g.translate(16,h/2-231);g.setColor(new Color(13,17,22,245));g.fillRoundRect(0,0,342,462,16,16);
            g.setFont(new Font("SansSerif",Font.BOLD,17));
            g.setColor(white?DIM:GOLD);g.drawString("C    创意外观",26,34);
            g.setColor(white?GOLD:DIM);g.drawString("W    白平衡",198,34);
            g.setColor(GOLD);g.fillRect(white?179:10,49,152,3);
            int first=first(v);
            for(int n=0;n<7;n++){
                int i=first+n,y=60+42*n;boolean active=i==current(v);
                g.setColor(active?GOLD:new Color(37,42,48));g.fillRoundRect(11,y,320,38,6,6);
                g.setColor(active?INK:Color.WHITE);g.drawString(white?v.whiteName(i):CameraSession.LOOKS[i],26,y+25);
                if(i==(white?savedWhite:savedLook))g.drawString("✓",294,y+25);
            }
            g.setFont(new Font("SansSerif",Font.PLAIN,14));g.setColor(DIM);
            String detail=white?(v.session.ae.mode==Exposure.Mode.AUTO?"AUTO 档锁定自动白平衡":"当前 "+v.kelvin()+" K    ·    取景时 Shift + W 灰卡"):NOTES[v.session.look];
            g.drawString(detail,15,374);g.drawString((current(v)+1)+" / "+count()+"    滚轮预览    ← → 切页",15,396);
            g.setColor(Color.WHITE);g.drawString("Esc   取消",43,434);g.setColor(GOLD);g.drawString("空格 / Enter 确定",196,434);
        }finally{g.dispose();}
    }
}
