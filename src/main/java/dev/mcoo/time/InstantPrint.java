package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;

/** Only the presentation is delayed. A completed exposure is safe even when the finder closes. */
final class InstantPrint {
    static final String[] BORDERS={"随相纸","象牙白","炭黑","樱花粉","雾蓝"};
    static Imprint imprint(CameraKit kit,java.time.LocalDateTime time){
        Color border=switch(kit.border){case 1->new Color(250,248,239);case 2->new Color(28,28,32);
            case 3->new Color(255,222,226);case 4->new Color(210,227,239);default->kit.instant.border();};
        return new Imprint(border,kit.signature,kit.stampDate?time.toLocalDate().toString():"");
    }
    record Imprint(Color border,String signature,String date){
        void draw(Graphics2D g,int edge,int width){
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(border.getGreen()<100?new Color(245,231,210):new Color(45,43,48));
            g.setFont(new Font("Monospaced",Font.PLAIN,Math.max(1,edge/2)));
            int right=edge+width-g.getFontMetrics().stringWidth(date);
            g.drawString(date,right,width+3*edge);
            int size=edge;
            do {g.setFont(new Font("Serif",Font.ITALIC,size--));}
            while(size>0 && g.getFontMetrics().stringWidth(signature)>right-2*edge);
            g.drawString(signature,edge,width+3*edge);
        }
    }
    private record Card(BufferedImage image,long start,String paper) {}
    private static volatile Card card;
    static void present(BufferedImage image,String paper){
        BufferedImage small=new BufferedImage(324,360,BufferedImage.TYPE_INT_RGB);
        var g=small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image,0,0,324,360,null);g.dispose();
        card=new Card(small,System.nanoTime(),paper);
    }
    static boolean waiting(){var c=card;return c!=null && System.nanoTime()-c.start<4_500_000_000L;}
    static int frame(long now){var c=card;return c==null || now-c.start>=7_000_000_000L?-1:(int)((now-c.start)/50_000_000L);}
    static void paint(Graphics2D g,int w,int h,long now){
        var c=card;if(c==null)return;
        float t=(now-c.start)*1e-9f;
        if(t<0 || t>=7)return;
        int x=w/2-135,slot=h/2+146;
        float advance=Math.clamp((t-.05f)/.87f,0f,1f);
        int y=slot-Math.round(306*advance);
        var old=g.getComposite();g.setComposite(AlphaComposite.SrcOver.derive(Math.min(1,7-t)));
        Shape clip=g.getClip();
        if(advance<1)g.clipRect(0,0,w,slot);
        g.setColor(new Color(0,0,0,155));g.fillRoundRect(x-12,y-10,294,348,14,14);
        g.drawImage(c.image,x,y,270,300,null);
        float mix=Math.clamp((t-.45f)/4,0,1);mix=mix*mix*(3-2*mix);
        g.setColor(new Color(215,213,198,Math.round(255*(1-mix))));g.fillRect(x+15,y+15,240,240);
        g.setClip(clip);
        if(advance<1){
            g.setColor(new Color(38,38,43));g.fillRoundRect(x-22,slot-4,314,28,10,10);
            g.setColor(Color.BLACK);g.fillRoundRect(x-4,slot,278,8,5,5);
            g.setComposite(old);return;
        }
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,14));
        g.drawString(c.paper+"     "+(mix<1?"显影中  "+Math.round(100*mix)+"%":"显影完成"),x+16,y+325);
        g.setComposite(old);
    }
}
