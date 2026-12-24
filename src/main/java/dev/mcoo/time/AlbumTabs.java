package dev.mcoo.time;

import java.awt.Graphics2D;
import java.awt.Rectangle;

/** One layout for drawing and hit-testing every album header. */
enum AlbumTabs {
    LOCAL("当前相册",92), SHARED("服务器共享相册",126), FILM("胶卷暗盒",92), INSTANT("拍立得",76);

    private final String label;
    private final int width;
    AlbumTabs(String label,int width){this.label=label;this.width=width;}

    static int end(int w){return Math.clamp(w-450,300,418);}
    Rectangle bounds(int w){
        int x=0;
        for(var tab:values()){if(tab==this)break;x+=tab.width+5;}
        float scale=(end(w)-12)/406f;
        return new Rectangle(12+Math.round(x*scale),10,Math.round(width*scale),34);
    }
    static AlbumTabs hit(int x,int y,int w){
        for(var tab:values())if(tab.bounds(w).contains(x,y))return tab;
        return null;
    }
    static void paint(Graphics2D g,int w,AlbumTabs selected){
        for(var tab:values())Album.chip(g,tab.bounds(w),tab.label,tab==selected);
    }
}
