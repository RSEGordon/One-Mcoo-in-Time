package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;

/** Client-only print mat. Padding is measured in 1/128 of the side. */
record PrintMount(int style,int padding) {
    static final String[] NAMES={"纯白","暖象牙","炭黑","照片虚化","满版裁切"};
    static PrintMount current(){var m=CameraKit.INSTANCE.ui;return new PrintMount(m.get("mat",0,0,4),m.get("border",2,0,16));}
    void save(){var k=CameraKit.INSTANCE;k.ui.put("mat",style);k.ui.put("border",padding);k.save();}
    private static void image(Graphics2D g,BufferedImage original,int size,int pad,boolean fill){
        int w=original.getWidth(),h=original.getHeight();
        if(fill){int edge=Math.min(w,h);original=original.getSubimage((w-edge)/2,(h-edge)/2,edge,edge);w=h=edge;}
        double scale=(size-2.*pad)/Math.max(w,h);
        int iw=Math.max(1,(int)Math.round(w*scale)),ih=Math.max(1,(int)Math.round(h*scale));
        g.drawImage(original.getScaledInstance(iw,ih,Image.SCALE_AREA_AVERAGING),(size-iw)/2,(size-ih)/2,null);
    }
    BufferedImage render(BufferedImage source,int size){
        var paper=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);var g=paper.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            if(style==3){
                var bg=new BufferedImage(48,48,BufferedImage.TYPE_INT_RGB);var b=bg.createGraphics();
                try{image(b,source,48,0,true);}finally{b.dispose();}
                float[] k={.04f,.12f,.2f,.28f,.2f,.12f,.04f};
                for(int i=0;i<4;i++)bg=new ConvolveOp(new Kernel(i%2==0?7:1,i%2==0?1:7,k),ConvolveOp.EDGE_NO_OP,null).filter(bg,null);
                g.drawImage(bg,0,0,size,size,6,6,42,42,null);g.setColor(new Color(0,0,0,80));
            }else g.setColor(style==1?new Color(242,231,209):style==2?new Color(26,26,28):Color.WHITE);
            g.fillRect(0,0,size,size);
            image(g,source,size,style==4?0:padding*size/128,style==4);
        }finally{g.dispose();}
        return paper;
    }
}
