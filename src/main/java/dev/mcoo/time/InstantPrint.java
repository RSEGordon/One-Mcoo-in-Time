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
    private record Card(BufferedImage image,BufferedImage preview,long start,String paper,PaperProcess process) {
        double end(){return process.seconds()+3;}
    }
    private static volatile Card card;
    private static long slide;
    static void ejectSlide(){
        card=null;
        slide=System.nanoTime();
        Mechanism.eject();
    }
    private static boolean sliding(long now){return slide!=0 && now-slide<1_300_000_000L;}
    static void present(BufferedImage image,String paper,PaperProcess process){
        BufferedImage small=new BufferedImage(324,360,BufferedImage.TYPE_INT_RGB);
        var g=small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image,0,0,324,360,null);g.dispose();
        card=new Card(small,new BufferedImage(small.getColorModel(),small.copyData(null),false,null),System.nanoTime(),paper,process);
    }
    static boolean waiting(){if(sliding(System.nanoTime()))return true;var c=card;return c!=null && System.nanoTime()-c.start<(c.process.seconds()+.5)*1e9;}
    static int frame(long now){if(sliding(now))return (int)((now-slide)/50_000_000L);var c=card;return c==null || now-c.start>=c.end()*1e9?-1:(int)((now-c.start)/50_000_000L);}
    static void paint(Graphics2D g,int w,int h,long now){
        if(sliding(now)){
            float a=Math.clamp((now-slide)/900_000_000f,0,1);
            int left=w/2-135,slot=h/2+146,y=slot-Math.round(300*a);
            var layer=(Graphics2D)g.create();
            layer.clipRect(0,0,w,slot);
            layer.setColor(new Color(22,23,26));layer.fillRect(left,y,270,300);
            layer.setColor(new Color(235,192,92));layer.drawRect(left+10,y+10,250,280);
            layer.drawString("OMT    DARK SLIDE",left+30,y+60);
            layer.dispose();return;
        }
        var c=card;if(c==null)return;
        float t=(now-c.start)*1e-9f;
        if(t<0 || t>=c.end())return;
        int x=w/2-135,slot=h/2+146;
        float advance=Math.clamp((t-.05f)/.87f,0f,1f);
        int y=slot-Math.round(306*advance);
        var old=g.getComposite();g.setComposite(AlphaComposite.SrcOver.derive((float)Math.min(1,c.end()-t)));
        Shape clip=g.getClip();
        if(advance<1)g.clipRect(0,0,w,slot);
        g.setColor(new Color(0,0,0,155));g.fillRoundRect(x-12,y-10,294,348,14,14);
        c.process.reveal(c.image,c.preview,t);
        g.drawImage(c.preview,x,y,270,300,null);
        float mix=Math.clamp((t-.45f)/(float)c.process.seconds(),0,1);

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
