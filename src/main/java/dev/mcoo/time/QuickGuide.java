package dev.mcoo.time;

import java.awt.*;
import java.util.function.Consumer;
import net.minecraft.client.input.KeyEvent;
import static org.lwjgl.glfw.GLFW.*;

/** One source for button labels, shortcuts, keyboard order and mouse targets. */
final class QuickGuide {
    private record Entry(String title,String hint,Consumer<Viewfinder> action) {}
    private static Entry key(String title,String hint,int key){
        return new Entry(title,hint,v->{var e=new KeyEvent(key,0,0);v.keyPressed(e);v.keyReleased(e);});
    }
    private static final Entry PLAY=key("照片回放","Backspace",GLFW_KEY_BACKSPACE),
            BODY=key("更换机身","B",GLFW_KEY_B), MENU=key("完整菜单","Tab",GLFW_KEY_TAB),
            FILES=new Entry("输出目录","Ctrl + O",v->v.folders.show(v)),
            FORMAT=new Entry("文件格式与声音","B → 输出",v->{v.bag();v.equipment.show(4);}),
            LENS=new Entry("更换镜头","B → 镜头",v->{v.bag();v.equipment.show(1);}),
            FLASH=key("机顶闪光灯","F4",GLFW_KEY_F4),FILTER=key("滤镜与 ND","F10",GLFW_KEY_F10),
            STAR=new Entry("星芒强度","Shift + O",v->v.filters.stars(v)),
            LOOK=new Entry("创意外观","F5  /  C 轮换",v->v.colorPanel.show(v,false)),
            WB=new Entry("白平衡","W  /  Shift+W 灰卡",v->v.colorPanel.show(v,true)),
            QUALITY=new Entry("格式 / 画幅 / 8K","TIFF · RAW · Log",v->v.settings.direct(v,0)),
            TIMING=new Entry("定时 / 慢门 / 延时","拍摄模式",v->v.settings.direct(v,1)),
            GRADE=new Entry("配方与色温","自定义色彩",v->v.settings.direct(v,2)),
            MONITOR=new Entry("对焦与监看","峰值 / 直方图",v->v.settings.direct(v,3)),
            MODE=key("照片 / 视频 / S&Q","Y",GLFW_KEY_Y),
            HELP=new Entry("按键速查","?",v->v.help=true),
            DESK=new Entry("影像监控台","裁切 / 调色 / 分享",v->net.minecraft.client.Minecraft.getInstance().setScreenAndShow(new MediaConsole(null)));
    private static final Entry[] DIGITAL={PLAY,BODY,LENS,FILES,
            LOOK,WB,GRADE,STAR,FILTER,FLASH,key("镜头特性","O",GLFW_KEY_O),key("对焦辅助","J",GLFW_KEY_J),
            QUALITY,TIMING,MONITOR,FORMAT,MODE,key("快捷设置","X",GLFW_KEY_X),MENU,HELP};
    private static final Entry AUTO_METER=new Entry("自动测光","切换",v->{
        v.autoMeter(!v.kit.filmAutoMeter);
        v.notify(v.kit.filmAutoMeter?"自动测光已开":"自动测光关闭 · J 取表");
    });
    private static final Entry[] FILM={key("胶卷暗盒","Backspace",GLFW_KEY_BACKSPACE),BODY,LENS,FILES,
            key("装卷 / 提前收卷","X",GLFW_KEY_X),key("切换画幅","Y",GLFW_KEY_Y),key("上一对焦屏","W",GLFW_KEY_W),key("下一对焦屏","I",GLFW_KEY_I),
            key("黄斑 / 腰平放大镜","Z",GLFW_KEY_Z),key("手持测光表","J",GLFW_KEY_J),AUTO_METER,
            key("过片上弦","V",GLFW_KEY_V),FLASH,FILTER,STAR,MENU,HELP,DESK};
    private static final Entry[] INSTANT={key("相纸相册","Backspace",GLFW_KEY_BACKSPACE),BODY,key("更换相纸","X",GLFW_KEY_X),FILES,
            new Entry("签名落款","编辑",Viewfinder::editSignature),new Entry("日期印记","切换",v->{v.kit.stampDate=!v.kit.stampDate;v.kit.save();v.notify(v.kit.stampDate?"日期印记已开":"日期印记已关");}),
            key("自拍定时","T",GLFW_KEY_T),FLASH,MENU,HELP,DESK};
    private static final Entry[] ACTION={PLAY,BODY,FORMAT,FILES,MODE,key("载具机位","P / Shift + P",GLFW_KEY_P),key("地平线锁定","H",GLFW_KEY_H),key("电子防抖","K",GLFW_KEY_K),
            key("镜头视角","G",GLFW_KEY_G),FILTER,LOOK,WB,QUALITY,TIMING,MONITOR,GRADE,key("PRO 参数","X",GLFW_KEY_X),STAR,MENU,HELP};
    private static Entry[] entries(Viewfinder v){return switch(v.kit.body){case DIGITAL->DIGITAL;case ACTION->ACTION;case FILM->FILM;case INSTANT->INSTANT;};}
    private int selected;
    private static Rectangle cell(int i){return new Rectangle(-332+168*(i%4),-197+68*(i/4),160,61);}
    private static Rectangle scale(int i){return new Rectangle(-246+72*i,185,67,34);}
    void show(Viewfinder v){selected=0;v.hub=v.help=true;v.overlay.invalidate();}
    private void activate(Viewfinder v,int index){
        v.hub=v.help=false;entries(v)[index].action.accept(v);v.overlay.invalidate();
    }
    boolean handle(Viewfinder v,int key){
        int size=entries(v).length;
        switch(key){
            case GLFW_KEY_UP -> selected=Math.floorMod(selected-4,size);
            case GLFW_KEY_DOWN -> selected=(selected+4)%size;
            case GLFW_KEY_LEFT -> selected=Math.floorMod(selected-1,size);
            case GLFW_KEY_RIGHT,GLFW_KEY_TAB -> selected=(selected+1)%size;
            case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> activate(v,selected);
            default -> {return false;}
        }
        v.overlay.invalidate();return true;
    }
    void click(Viewfinder v,int x,int y,boolean back){
        if(back || !v.hub || Math.abs(x)>350 || Math.abs(y)>245){v.hub=v.help=false;v.overlay.invalidate();return;}
        if(v.kit.digital() && x>=-332 && x< -155 && y>=142 && y<178){v.hub=v.help=false;DESK.action.accept(v);return;}
        for(int i=0;i<CameraKit.SCALES.length;i++)if(scale(i).contains(x,y)){v.kit.scale(i);v.overlay.invalidate();return;}
        for(int i=0;i<entries(v).length;i++)if(cell(i).contains(x,y)){activate(v,i);return;}
    }
    private static void text(Graphics2D g,String s,int cx,int y,int size,Color color){
        g.setFont(new Font("SansSerif",Font.BOLD,size));g.setColor(color);g.drawString(s,cx-g.getFontMetrics().stringWidth(s)/2,y);
    }
    void paint(Graphics2D target,Viewfinder v,int w,int h,int mx,int my){
        var g=(Graphics2D)target.create();g.translate(w/2,h/2);
        var amber=new Color(255,187,66);var dim=new Color(192,202,211);var normal=new Color(39,45,52);
        try{
            g.setColor(new Color(12,16,21,250));g.fillRoundRect(-350,-245,700,490,18,18);
            text(g,v.kit.body.label+"   /   常用功能",-223,-213,18,amber);text(g,"方向键选项    空格 / Enter 进入    Esc 返回",164,-214,14,dim);
            var items=entries(v);
            for(int i=0;i<items.length;i++){
                var r=cell(i);var e=items[i];boolean hot=r.contains(mx,my);
                g.setColor(hot?amber:normal);g.fillRoundRect(r.x,r.y,r.width,r.height,8,8);
                if(i==selected){g.setColor(amber);g.drawRoundRect(r.x,r.y,r.width,r.height,8,8);}
                boolean movie=v.session.dial!=CameraMenu.Dial.PHOTO;
                String title=e==QUALITY && movie?"视频录制":e==TIMING && movie?"延时与慢动作":e.title;
                String hint=e==STAR?Optics.STARS[v.starLevel()]+" · Shift+O":e==QUALITY && movie?"帧率 / 格式":e==FLASH && movie?"限静帧":e.hint;
                if(e==WB && v.kit.action())hint="F5 → 白平衡";
                if(e==MONITOR && v.kit.action()){title="运动与监看";hint="固定泛焦 · 防抖";}
                if(e==AUTO_METER)hint=v.kit.filmAutoMeter?"已开启":"已关闭";
                if(e==INSTANT[5])hint=v.kit.stampDate?"已开启":"已关闭";
                text(g,title,r.x+80,r.y+25,16,hot?Color.BLACK:Color.WHITE);
                text(g,hint,r.x+80,r.y+47,13,hot?Color.BLACK:amber);
            }
            if(v.film())text(g,"滚轮调焦    A 光圈    − / = 快门    D 纯取景",0,136,15,dim);
            else if(!v.kit.digital())text(g,"固定泛焦    [ / ] 曝光补偿    Backspace 回放",0,55,15,dim);
            if(v.kit.digital()){
                g.setColor(amber);g.fillRoundRect(-332,142,177,36,7,7);
                text(g,"影像监控台 · 剪辑 / 分享",-244,165,14,Color.BLACK);
            }
            String shortcuts="回放 V 视频"+(GalleryClient.sharing()?"   U 分享":"")+(GalleryClient.hanging()?"   F9 挂画":"")+(GalleryClient.printing()?"   M 印图":"");
            text(g,"游戏中 "+RideRecorder.monitorKey()+" 监控台   上车 "+RideRecorder.recordKey()+" 录像   ·   "+shortcuts,v.kit.digital()?87:0,164,13,dim);
            text(g,"界面大小",-293,207,14,Color.WHITE);
            for(int i=0;i<CameraKit.SCALES.length;i++){
                var r=scale(i);boolean active=v.kit.uiScale()==i;
                g.setColor(active?amber:r.contains(mx,my)?normal.brighter():normal);g.fillRoundRect(r.x,r.y,r.width,r.height,6,6);
                text(g,CameraKit.scaleName(i),r.x+33,207,14,active?Color.BLACK:Color.WHITE);
            }
        }finally{g.dispose();}
    }
}
