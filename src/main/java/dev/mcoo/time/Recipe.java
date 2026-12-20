package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Display-referred adjustments, shared by the finder and the RAW developer. */
record Recipe(int contrast,int saturation,int shadows,int highlights,int tint) {
    static final String[] NAMES={"中性","暖阳","暮色","冷调金属","柔和人像","黑白纪实"};
    static final Recipe[] PRESETS={new Recipe(0,0,0,0,0),new Recipe(1,2,1,-2,3),
            new Recipe(2,3,-1,-2,1),new Recipe(3,-3,-1,1,-3),new Recipe(-2,-1,2,-3,1),new Recipe(3,-10,-2,1,0)};
    static final String[] LABELS={"对比度","饱和度","阴影","高光","冷暖偏移"};
    private static final String[] KEYS={"contrast","saturation","shadows","highlights","tint"};
    int[] values(){return new int[]{contrast,saturation,shadows,highlights,tint};}
    Recipe with(int index,int value){int[] a=values();a[index]=Math.clamp(value,-10,10);return new Recipe(a[0],a[1],a[2],a[3],a[4]);}
    String name(){for(int i=0;i<PRESETS.length;i++)if(equals(PRESETS[i]))return NAMES[i];return "自定义";}
    void store(Properties data,String prefix){int[] a=values();for(int i=0;i<5;i++)data.setProperty(prefix+KEYS[i],Integer.toString(a[i]));}
    static Recipe read(Properties data,String prefix){
        Recipe r=PRESETS[0];
        for(int i=0;i<5;i++)r=r.with(i,Integer.parseInt(data.getProperty(prefix+KEYS[i],"0")));
        return r;
    }
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time/recipe.properties");}
    void exportFile() throws IOException {
        var p=new Properties();store(p,"");Files.createDirectories(path().getParent());
        try(var out=Files.newOutputStream(path())){p.store(out,"One Mcoo in Time / -10 to +10");}
    }
    static Recipe importFile() throws IOException {
        var p=new Properties();try(var in=Files.newInputStream(path())){p.load(in);}
        for(String key:KEYS)if(!p.containsKey(key))throw new IOException("Missing "+key);
        return read(p,"");
    }
    int pixel(double r,double g,double b) {
        double y=.2126*r+.7152*g+.0722*b;
        double shift=4*y*(1-y)*.02*(shadows*(1-y)+highlights*y);
        double k=(1+contrast*.05)*(1+saturation*.1),base=(y-.18)*(1+contrast*.05)+.18+shift;
        return encode((base+(r-y)*k)*(1+tint*.025))<<16 | encode(base+(g-y)*k)<<8 | encode((base+(b-y)*k)*(1-tint*.025));
    }
    private static int encode(double v){return (int)Math.round(255*Math.pow(Math.clamp(v,0.,1.),1/2.2));}
}
