package dev.mcoo.time;

import java.awt.image.BufferedImage;
import net.minecraft.world.level.material.MapColor;
import static dev.mcoo.time.share.MapPrinter.SIDE;

final class MapPalette {
    record Proof(byte[] pixels,BufferedImage preview) {}
    // Render the mat once at map resolution. Preview the exact palette indices sent on confirmation.
    static Proof proof(BufferedImage image,PrintMount mount){
        var paper=mount.render(image,SIDE);
        var photo=mount.placement(image.getWidth(),image.getHeight(),SIDE);
        int[] palette=new int[256];
        for(int i=4;i<256;i++)palette[i]=MapColor.getColorFromPackedId(i);
        byte[] out=new byte[SIDE*SIDE];
        float[][] error=new float[3][(SIDE+2)*(SIDE+1)];
        for(int y=0;y<SIDE;y++)for(int x=0;x<SIDE;x++){
            int slot=y*(SIDE+2)+x+1,p=paper.getRGB(x,y);
            // Do not diffuse scene colour into solid paper or into fine lettering on its border.
            boolean dither=mount.style()==3 || photo.contains(x,y);
            int r=channel(p>>16,dither?error[0][slot]:0),b=channel(p,dither?error[2][slot]:0),green=channel(p>>8,dither?error[1][slot]:0);
            int best=0,distance=Integer.MAX_VALUE;
            for(int i=4;i<256;i++){
                int color=palette[i];if(color==0)continue;
                int dr=r-(color>>16&255),dg=green-(color>>8&255),db=b-(color&255);
                int d=3*dr*dr+5*dg*dg+2*db*db;
                if(d<distance){best=i;distance=d;if(d==0)break;}
            }
            out[y*SIDE+x]=(byte)best;
            int c=palette[best];
            paper.setRGB(x,y,c);
            if(!dither)continue;
            spread(error[0],slot,r-(c>>16&255));spread(error[1],slot,green-(c>>8&255));spread(error[2],slot,b-(c&255));
        }
        return new Proof(out,paper);
    }
    private static int channel(int value,float delta){return Math.clamp(Math.round((value&255)+delta),0,255);}
    private static void spread(float[] e,int i,int delta){
        e[i+1]+=delta*7/16f;e[i+SIDE+1]+=delta*3/16f;e[i+SIDE+2]+=delta*5/16f;e[i+SIDE+3]+=delta/16f;
    }
}
