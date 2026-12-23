package dev.mcoo.time;

import java.awt.image.BufferedImage;
import net.minecraft.world.level.material.MapColor;
import static dev.mcoo.time.PrintMount.Layout.*;

final class MountRegression {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void run(){
        var mat=new PrintMount(1,4,"夏日");
        check(mat.layout(114,100)==CENTER && mat.layout(100,114)==CENTER,"near-square");
        check(mat.layout(115,100)==BOTTOM && mat.layout(100,115)==LEFT,"1.15 threshold");
        check(PrintMount.clean("a\rb\nc").equals("abc"),"one line");
        var longName=PrintMount.clean("📷".repeat(20));
        check(longName.codePointCount(0,longName.length())==18,"signature limit");
        for(int size:new int[]{128,256})for(int pad:new int[]{0,2,16}){
            int edge=size*pad/128;
            var m=new PrintMount(0,pad,"One Mcoo");
            var a=m.placement(16,9,size);var b=m.placement(9,16,size);
            check(a.x==edge && a.y==edge && size-a.width-a.x==edge,"horizontal borders");
            check(b.y==edge && size-b.height-b.y==edge && size-b.width-b.x==edge,"vertical borders");
            for(int[] dims:new int[][]{{1,1},{110,100},{100,110}}){
                var c=m.placement(dims[0],dims[1],size);
                check(Math.abs(c.x*2+c.width-size)<=1 && Math.abs(c.y*2+c.height-size)<=1,"centre");
            }
        }
        for(int[] dims:new int[][]{{320,180},{180,320},{200,200},{180,200}}){
            var source=new BufferedImage(dims[0],dims[1],BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<dims[1];y++)for(int x=0;x<dims[0];x++)source.setRGB(x,y,0xc73523);
            for(int style=0;style<5;style++){
                var signed=new PrintMount(style,10,dims[1]>dims[0]?"夏日影像":"RSEGordon");
                var blank=new PrintMount(style,10,"");
                var photo=signed.placement(dims[0],dims[1],256);
                var print=signed.render(source,256);var plain=blank.render(source,256);
                int ink=0;
                for(int y=0;y<256;y++)for(int x=0;x<256;x++){
                    if(print.getRGB(x,y)==plain.getRGB(x,y))continue;
                    ink++;
                    check(signed.layout(dims[0],dims[1])==LEFT?x<photo.x:y>=photo.y+photo.height,"signature on image");
                }
                check(style==4?ink==0:ink>20,"visible signature or unsigned full bleed");
                var proof=MapPalette.proof(source,signed);
                check(proof.pixels().length==128*128,"map dimensions");
                if(style<3)for(int i=1;i<128;i++)check(proof.pixels()[i]==proof.pixels()[0],"flat paper");
                for(int i=0;i<proof.pixels().length;i++){
                    int rgb=MapColor.getColorFromPackedId(proof.pixels()[i]);
                    check(rgb!=0 && proof.preview().getRGB(i%128,i/128)==rgb,"map proof differs");
                }
            }
            check(source.getRGB(0,0)==0xffc73523,"source untouched");
        }
        System.out.println("Print borders, signature placement and 20 map proofs passed");
    }
}
