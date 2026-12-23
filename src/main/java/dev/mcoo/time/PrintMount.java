package dev.mcoo.time;

import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.util.regex.Pattern;

/** Client-only print mat. Padding is measured in 1/128 of the side. */
record PrintMount(int style,int padding,String signature) {
    static final int MAX_NAME=18;
    private static final int ASPECT_PERCENT=115;
    private static final Pattern GRAPHEME=Pattern.compile("\\X");
    enum Layout { BOTTOM, LEFT, CENTER, FILL }
    static final String[] NAMES={"纯白","暖象牙","炭黑","照片虚化","满版裁切"};
    PrintMount { signature=clean(signature).strip(); }
    static String clean(String input){
        var out=new StringBuilder();
        input.codePoints().filter(c->!Character.isISOControl(c)).limit(MAX_NAME).forEach(out::appendCodePoint);
        return out.toString();
    }
    static PrintMount current(){var m=CameraKit.INSTANCE.ui;return new PrintMount(m.get("mat",0,0,4),m.get("border",2,0,16),m.text("matSignature"));}
    void save(){var k=CameraKit.INSTANCE;k.ui.put("mat",style);k.ui.put("border",padding);k.ui.put("matSignature",signature);k.save();}
    Layout layout(int w,int h){
        if(style==4)return Layout.FILL;
        if(100L*w>=ASPECT_PERCENT*(long)h)return Layout.BOTTOM;
        if(100L*h>=ASPECT_PERCENT*(long)w)return Layout.LEFT;
        return Layout.CENTER;
    }
    Rectangle placement(int w,int h,int size){
        var mode=layout(w,h);
        if(mode==Layout.FILL)return new Rectangle(0,0,size,size);
        int pad=padding*size/128;
        double scale=(size-2.*pad)/Math.max(w,h);
        // A signed, nearly square photo stays centred even when its original border is too thin.
        if(mode==Layout.CENTER && !signature.isEmpty())scale=Math.min(scale,size*(108./128)/h);
        int iw=Math.max(1,(int)Math.round(w*scale)),ih=Math.max(1,(int)Math.round(h*scale));
        int x=mode==Layout.LEFT?size-pad-iw:(size-iw)/2;
        int y=mode==Layout.BOTTOM?pad:(size-ih)/2;
        return new Rectangle(x,y,iw,ih);
    }
    private static void image(Graphics2D g,BufferedImage original,Rectangle area,boolean fill){
        if(fill){
            int w=original.getWidth(),h=original.getHeight(),edge=Math.min(w,h);
            original=original.getSubimage((w-edge)/2,(h-edge)/2,edge,edge);
        }
        g.drawImage(original.getScaledInstance(area.width,area.height,Image.SCALE_AREA_AVERAGING),area.x,area.y,null);
    }
    private void sign(Graphics2D g,Rectangle photo,int size,boolean vertical){
        boolean upright=vertical && signature.codePoints().anyMatch(c->Character.isIdeographic(c)
                || Character.UnicodeScript.of(c)==Character.UnicodeScript.HIRAGANA
                || Character.UnicodeScript.of(c)==Character.UnicodeScript.KATAKANA
                || Character.UnicodeScript.of(c)==Character.UnicodeScript.HANGUL);
        var font=new Font(signature.chars().allMatch(c->c<128)?"Segoe Script":"KaiTi",Font.PLAIN,100);
        if(font.getFamily().equals(Font.DIALOG) || font.canDisplayUpTo(signature)>=0)
            font=new Font(Font.SERIF,upright?Font.PLAIN:Font.ITALIC,100);
        var context=g.getFontRenderContext();
        var ink=new Path2D.Double();
        if(upright){
            var chars=GRAPHEME.matcher(signature);double y=0;
            while(chars.find()){
                var glyph=new TextLayout(chars.group(),font,context);
                ink.append(glyph.getOutline(AffineTransform.getTranslateInstance(-glyph.getAdvance()/2,y)),false);
                y+=110;
            }
        }else{
            var turn=vertical?AffineTransform.getQuadrantRotateInstance(1):null;
            ink.append(new TextLayout(signature,font,context).getOutline(turn),false);
        }
        var bounds=ink.getBounds2D();if(bounds.isEmpty())return;
        double band=vertical?photo.x:size-photo.getMaxY();
        double thickness=vertical?bounds.getWidth():bounds.getHeight();
        double length=vertical?bounds.getHeight():bounds.getWidth();
        double scale=Math.min(size*.09/100,Math.min(band*.7/thickness,size*.8/length));
        double cx=vertical?band/2:size*.5,cy=vertical?size*.5:size-band/2;
        var transform=AffineTransform.getTranslateInstance(cx,cy);
        transform.scale(scale,scale);transform.translate(-bounds.getCenterX(),-bounds.getCenterY());
        var lettering=transform.createTransformedShape(ink);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        if(style==3){
            g.setColor(new Color(0,0,0,125));g.setStroke(new BasicStroke(size/180f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.draw(lettering);
        }
        g.setColor(style==2 || style==3?new Color(250,244,229):new Color(48,42,39));
        if(size<=128){
            g.setStroke(new BasicStroke(.42f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.draw(lettering);
        }
        g.fill(lettering);
    }
    BufferedImage render(BufferedImage source,int size){
        var paper=new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);var g=paper.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            if(style==3){
                var bg=new BufferedImage(48,48,BufferedImage.TYPE_INT_RGB);var b=bg.createGraphics();
                try{image(b,source,new Rectangle(0,0,48,48),true);}finally{b.dispose();}
                float[] k={.04f,.12f,.2f,.28f,.2f,.12f,.04f};
                for(int i=0;i<4;i++)bg=new ConvolveOp(new Kernel(i%2==0?7:1,i%2==0?1:7,k),ConvolveOp.EDGE_NO_OP,null).filter(bg,null);
                g.drawImage(bg,0,0,size,size,6,6,42,42,null);g.setColor(new Color(0,0,0,80));
            }else g.setColor(style==1?new Color(242,231,209):style==2?new Color(26,26,28):Color.WHITE);
            g.fillRect(0,0,size,size);
            var mode=layout(source.getWidth(),source.getHeight());
            var photo=placement(source.getWidth(),source.getHeight(),size);
            image(g,source,photo,mode==Layout.FILL);
            if(mode!=Layout.FILL && !signature.isEmpty())sign(g,photo,size,mode==Layout.LEFT);
        }finally{g.dispose();}
        return paper;
    }
}
