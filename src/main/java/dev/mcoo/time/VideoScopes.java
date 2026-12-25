package dev.mcoo.time;

import java.awt.image.BufferedImage;

/** 128x72 incoming display samples, full code range, Rec.709 luma coefficients. */
final class VideoScopes {
    static void draw(BufferedImage target,int[] samples,int mode,double aspect,double crop){
        for(int y=0;y<128;y++)for(int x=0;x<256;x++){
            boolean guide=mode==6?x==128 || y==64:y%32==0 || y==127;
            target.setRGB(x,y,guide?0x343940:0x080b10);
        }
        for(int i=0;i<samples.length;i++){
            double u=((i%128+.5)/128-.5)*Math.max(1,aspect/crop);
            double v=((i/128+.5)/72-.5)*Math.max(1,crop/aspect);
            if(Math.abs(u)>.5 || Math.abs(v)>.5)continue;
            int p=samples[i],r=p&255,g=p>>8&255,b=p>>16&255;
            double l=.2126*r+.7152*g+.0722*b;
            int x=Math.clamp((int)((u+.5)*255),0,255);
            if(mode==4)dot(target,x,127-(int)(l*.5),0x204631);
            if(mode==5){
                dot(target,x/3,127-r/2,0x500808);
                dot(target,85+x/3,127-g/2,0x085008);
                dot(target,170+x/3,127-b/2,0x102050);
            }
            if(mode==6)dot(target,128+(int)((b-l)*.26),64-(int)((r-l)*.31),0x224431);
        }
    }
    private static void dot(BufferedImage im,int x,int y,int c){
        int prev=im.getRGB(x,y);
        int rb=(prev&0xff00ff)+(c&0xff00ff);
        int red=Math.min(255,rb>>16),blue=Math.min(255,rb&65535);
        im.setRGB(x,y,red<<16|Math.min(65280,(prev&65280)+(c&65280))|blue);
    }
}
