package dev.mcoo.time;

import java.nio.file.*;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.ImageIO;

final class FilmRegression {
    private static void require(boolean condition,String label){
        if(!condition)throw new AssertionError(label);
    }
    static void run()throws Exception{
        Path root=Files.createTempDirectory("omt-darkroom-");
        try{
            Path base=root.resolve("test"),preview=root.resolve("test.png"),source=root.resolve("test.frame");
            short[] layer=new short[4*3*2];
            Arrays.fill(layer,Float.floatToFloat16(.25f));
            var frame=new LatentFrame(3,2,36,1,layer);
            frame.store(source,new byte[]{1,2});
            var old=LatentFrame.read(source).latent();
            old.add(frame);
            require(Float.float16ToFloat(old.layers()[0])==.5f && old.layers()[3]==layer[3],"Multiple exposure");
            FilmLab.write(preview,3,2,true,false,new byte[]{1,2},(y,rows)->{
                short[] data=new short[24];
                for(int i=0;i<6;i++){
                    Arrays.fill(data,i*4,i*4+3,(short)(32768+i));
                    data[4*i+3]=(short)(i==0?0:-1);
                }
                return data;
            });
            var deep=FilmLab.read(base,FilmLab.Scan.STANDARD,false,true);
            var hot=FilmLab.read(base,new FilmLab.Scan(3,0,0),false,true);
            require(deep.getRaster().getSample(0,1,0)<deep.getRaster().getSample(1,1,0),"Density precision");
            require(hot.getRaster().getSample(0,0,0)>deep.getRaster().getSample(0,0,0),"Scanner exposure");
            require(ImageIO.read(Path.of(preview+".holes").toFile()).getRaster().getSample(0,1,0)==255,"Hole orientation");
            Path scan=root.resolve("scan.png");
            ImageIO.write(deep,"png",scan.toFile());
            require(ImageIO.read(scan.toFile()).getColorModel().getComponentSize(0)==16,"16-bit scan");
            Path receipt=root.resolve("receipt");
            FilmCheckpoint.commit(receipt,source,preview);
            require(FilmCheckpoint.valid(receipt,source,preview),"Recovery receipt");
            Files.write(FilmLab.master(base),new byte[]{1,2});
            require(!FilmCheckpoint.valid(receipt,source,preview),"Bad master rejected");
            var bytes=Files.readAllBytes(source);
            Files.write(source,Arrays.copyOf(bytes,bytes.length-2));
            try{LatentFrame.read(source);throw new AssertionError("Truncated latent accepted");}catch(IOException expected){}
            var scope=FilmLab.image(256,128,false);
            int[] pixels=new int[128*72];
            for(int rgb:new int[]{0,255,65280,16711680,16777215}){
                Arrays.fill(pixels,rgb);
                for(int mode=4;mode<=6;mode++)VideoScopes.draw(scope,pixels,mode,16./9,2.35);
            }
            System.out.println("Darkroom density, 16-bit scan, damage, recovery and scopes passed");
        }finally{
            try(var files=Files.list(root)){for(Path p:files.toList())Files.delete(p);}
            Files.delete(root);
        }
    }
}
