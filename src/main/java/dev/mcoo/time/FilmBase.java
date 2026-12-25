package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;

/** Roll-wide support and chemical fog. Display only, separate from image-forming densities. */
final class FilmBase {
    private static final String FILE="support-v1.properties";
    static Stock.Base estimate(Stock stock,double years,FilmProcess process,int temperature){
        var base=stock.negativeBase();
        double development=switch(process){
            case PUSH_ONE -> .022;
            case PUSH_TWO -> .055;
            case PULL_ONE -> -.009;
            default -> 0;
        };
        double fog=Math.max(-.018,Math.clamp(years,0.,20.)*.006+development+.003*temperature);
        double drift=stock.mono()?0:.16*fog;
        return new Stock.Base(base.red()+fog-drift,base.green()+fog,base.blue()+fog+drift);
    }
    static void freeze(Path dir,Stock stock,FilmProcess process,int temperature)throws IOException{
        Path target=dir.resolve(".lab").resolve(FILE);
        if(Files.exists(target))return;
        Path condition=dir.resolve("condition");
        double years=Files.exists(condition)?Double.parseDouble(Files.readString(condition).split(" ")[0]):0;
        if(!Double.isFinite(years))throw new IOException("Invalid roll age");
        var b=estimate(stock,years,process,temperature);
        Path tmp=Files.createTempFile(target.getParent(),"base-",".tmp");
        try{
            Files.writeString(tmp,"red="+b.red()+"\ngreen="+b.green()+"\nblue="+b.blue()+"\n");
            Files.move(tmp,target);
        }finally{Files.deleteIfExists(tmp);}
    }
    static Stock.Base read(Path folder,Stock stock){
        if(stock==null)return Stock.NEG.negativeBase();
        var fallback=stock.negativeBase();
        if(folder==null)return fallback;
        Path path=folder.resolve(FILE);
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))return fallback;
        try(var stream=Files.newInputStream(path)){
            if(Files.size(path)>512)return fallback;
            var p=new Properties();p.load(stream);
            return new Stock.Base(channel(p,"red"),channel(p,"green"),channel(p,"blue"));
        }catch(IOException | IllegalArgumentException invalid){return fallback;}
    }
    private static double channel(Properties p,String key){
        double v=Double.parseDouble(p.getProperty(key,"NaN"));
        if(!(v>=0 && v<=4))throw new IllegalArgumentException("Invalid base density");
        return v;
    }
}
