package dev.mcoo.time;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import static java.lang.Math.*;

/** Orthographic lathe mesh. The front half of each barrel is visible at the allowed angles. */
final class LensModel {
    private static final int SEGMENTS=96;
    private static final Color METAL=new Color(137,147,158), RUBBER=new Color(37,40,46), BLACK=new Color(50,55,62);
    private static final BufferedImage preview=new BufferedImage(712,316,BufferedImage.TYPE_INT_ARGB);
    private static LensSpec last;
    private static double lastAngle;
    private static float lastMm;
    static void draw(Graphics2D target,LensSpec lens,float mm,double angle){
        if(last!=lens || lastAngle!=angle || lastMm!=mm) {
            Graphics2D g=preview.createGraphics();
            try {
                g.setComposite(AlphaComposite.Clear);g.fillRect(0,0,712,316);g.setComposite(AlphaComposite.SrcOver);
                g.scale(2,2);g.translate(178,78);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                new LensModel(g,angle).build(lens,mm);
                last=lens;lastAngle=angle;lastMm=mm;
            }finally{g.dispose();}
        }
        target.drawImage(preview,18,105,356,158,null);
    }
    private final Graphics2D g;
    private final double side,front;
    private double z;
    private LensModel(Graphics2D g,double angle){this.g=g;side=cos(angle);front=sin(angle);}
    private void disc(double radius,Paint paint){
        g.setPaint(paint);g.fill(new Ellipse2D.Double(z*side-radius*front,-radius,2*radius*front,2*radius));
    }
    private void barrel(double length,double radius,Color material,boolean knurled){
        disc(radius,material.darker());
        for(int i=0;i<SEGMENTS;i++) {
            double a=PI*i/SEGMENTS,b=PI*(i+1)/SEGMENTS;
            double x=z*side-radius*front*sin(a),y=radius*cos(a);
            double u=z*side-radius*front*sin(b),v=radius*cos(b);
            double light=.36+.62*max(0,sin(a-.58))+.4*pow(max(0,sin(a-1.05)),18);
            if(knurled && i%2==0)light*=.49;
            g.setColor(new Color(min(255,(int)(material.getRed()*light)),min(255,(int)(material.getGreen()*light)),min(255,(int)(material.getBlue()*light))));
            Path2D face=new Path2D.Double();face.moveTo(x,y);face.lineTo(x+length*side,y);face.lineTo(u+length*side,v);face.lineTo(u,v);face.closePath();
            g.fill(face);g.draw(face);
        }
        z+=length;disc(radius,material.darker());
    }
    private void build(LensSpec lens,float mm){
        boolean cine=lens.transmission!=1,zoom=lens.min!=lens.max,white=lens==LensSpec.TELE || lens==LensSpec.SUPER;
        Color shell=white?new Color(175,173,162):BLACK;
        if(lens==LensSpec.BRASS85)shell=new Color(186,133,62);
        Color trim=lens.contax()?new Color(55,132,180):lens.super35()?new Color(156,205,166):
                lens.squeeze>1?new Color(58,165,199):cine?new Color(217,162,55):new Color(207,69,49);
        double r=clamp(33+lens.max/lens.open*.38+(cine?8:0),34.,59.);
        double length=clamp(70+sqrt(lens.max)*6+(cine?26:0)+(zoom?24:0),85.,223.);
        if(lens==LensSpec.MIRROR)length=126;
        double extension=zoom && !cine?(mm-lens.min)/(lens.max-lens.min)*39:0;
        if(lens==LensSpec.PANCAKE){r=52;length=36;extension=0;trim=new Color(238,110,40);}
        if(lens==LensSpec.PIPE){r=20;length=304;}
        if(lens==LensSpec.PURPLE){r=39;length=90;trim=new Color(121,70,189);}
        if(lens==LensSpec.BLOOM){r=43;length=92;trim=new Color(236,90,139);}
        z=-(length+extension)/2;
        g.setColor(new Color(0,0,0,95));g.fillOval(-122,(int)r-4,244,13);
        g.rotate(-.065);g.setStroke(new BasicStroke(.48f));
        if(lens==LensSpec.PIPE){
            Color tube=new Color(40,44,57);
            barrel(9,20,BLACK,false);barrel(50,16,new Color(181,188,196),false);
            int support=(int)(z*side);
            g.setColor(RUBBER);g.fillRoundRect(support,12,18,25,4,4);g.fillRoundRect(support-6,33,35,7,3,3);
            g.setColor(Color.BLACK);g.setStroke(new BasicStroke(2));
            int sight=support-23;g.drawLine(sight,-15,sight,-25);g.drawOval(sight-10,-45,20,20);
            g.drawLine(sight,-45,sight,-25);g.drawLine(sight-10,-35,sight+10,-35);g.setStroke(new BasicStroke(.48f));
            barrel(16,20,BLACK,false);
            for(int j=0;j<3;j++){barrel(60,14,tube,false);barrel(2,14.4,RUBBER,false);}
            barrel(43,20,tube,false);g.setColor(Color.BLACK);
            for(int j=0;j<3;j++)for(int k=-1;k<=1;k++)g.fillRoundRect((int)((z-39+j*12)*side-18*front),k*10-3,6,7,4,4);
        } else if(lens==LensSpec.PANCAKE){
            barrel(5,31,METAL,false);barrel(8,r,shell,false);barrel(3,r,trim,false);
            barrel(14,r,RUBBER,true);barrel(6,r,BLACK,false);
        } else {
        barrel(7,29,METAL,false);barrel(9,32,shell,false);
        if(lens==LensSpec.SHIFT || lens==LensSpec.TILT50){g.setColor(METAL);g.fillRoundRect((int)(z*side),-50,23,99,4,4);}
        barrel(length*.13,r*.86,RUBBER,true);barrel(4,r*.88,trim,false);
        barrel(length*.19,r*.87,shell,false);
        double labelX=z*side-r*.86*front;
        if(side>.5){g.setColor(white?Color.BLACK:Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,10));g.drawString(""+lens.min,(int)labelX-(int)(length*.17*side),2);}
        barrel(length*.18,r*.91,RUBBER,zoom || cine);
        barrel(3,r*.93,METAL,false);barrel(length*.18,r*.97,RUBBER,true);
        barrel(extension+length*.32-23,r*.91,shell,false);
        barrel(3,r,trim,false);barrel(5,r,BLACK,false);
        }
        disc(r*.94,Color.BLACK);disc(r*.86,RUBBER);disc(r*.81,Color.BLACK);
        double radius=r*(lens==LensSpec.FISH?.79:clamp(.79-.036*lens.open,.51,.75));
        var saved=g.getTransform();g.translate(z*side,0);g.scale(front,1);
        g.setPaint(new RadialGradientPaint(0,0,(float)radius,new float[]{0,.39f,.64f,.88f,1},
                new Color[]{new Color(5,11,17),new Color(18,30,43),new Color(36,71,84),new Color(24,19,41),new Color(5,8,12)}));
        g.fill(new Ellipse2D.Double(-radius,-radius,2*radius,2*radius));
        g.setColor(new Color(158,240,255,100));g.fill(new Ellipse2D.Double(-radius*.52,-radius*.72,radius*.48,radius*.21));
        g.setColor(new Color(206,138,240,120));g.drawArc((int)-radius+4,(int)-radius+4,(int)(2*radius)-8,(int)(2*radius)-8,210,79);
        if(lens==LensSpec.MIRROR){g.setColor(RUBBER);g.fillOval(-16,-16,32,32);}
        g.setTransform(saved);
    }
}
