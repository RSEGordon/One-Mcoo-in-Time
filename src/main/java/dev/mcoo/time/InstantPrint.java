package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;

/** Only the presentation is delayed. A completed exposure is safe even when the finder closes. */
final class InstantPrint {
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
        int x=w/2-135,y=h/2-160+(int)(Math.pow(Math.max(0,1-t/.6),3)*h);
        var old=g.getComposite();g.setComposite(AlphaComposite.SrcOver.derive(Math.min(1,7-t)));
        g.setColor(new Color(0,0,0,155));g.fillRoundRect(x-12,y-10,294,348,14,14);
        g.drawImage(c.image,x,y,270,300,null);
        float mix=Math.clamp((t-.45f)/4,0,1);mix=mix*mix*(3-2*mix);
        g.setColor(new Color(215,213,198,Math.round(255*(1-mix))));g.fillRect(x+15,y+15,240,240);
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,14));
        g.drawString(c.paper+"     "+(mix<1?"显影中  "+Math.round(100*mix)+"%":"显影完成"),x+16,y+325);
        g.setComposite(old);
    }
}
