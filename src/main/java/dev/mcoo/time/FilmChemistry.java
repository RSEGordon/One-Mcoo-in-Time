package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import static org.lwjgl.opengl.GL33C.*;

/** Empirical controls. Age is a simulated storage condition, not a stock data sheet. */
record FilmChemistry(float years,float days,int deltaC,float leak,float scratch){
    static final FilmChemistry DEFAULT=new FilmChemistry(0,0,0,0,0);
    static volatile int expiry,storage,temperature;
    static volatile boolean scratched;
    static volatile Path repeat;
    static void start(Path dir)throws IOException{
        String settings=expiry+" "+storage+" "+(scratched?.2+Math.random()*.6:0);
        Files.writeString(dir.resolve("condition"),settings);
    }
    static FilmChemistry load(Path source,int temp,long time)throws IOException{
        Path dir=source.getParent(),settings=dir.resolve("condition"),back=dir.resolve("opened");
        String[] parts=(Files.exists(settings)?Files.readString(settings):"0 0 0").split(" ");
        if(parts.length!=3)throw new IOException("Invalid film condition");
        float days=Float.parseFloat(parts[1])+Math.max(0,time-Files.getLastModifiedTime(source).toMillis())/86400000f;
        float leak=0;
        if(Files.exists(back)){
            int offset=Integer.parseInt(Files.readString(back))-Integer.parseInt(source.getFileName().toString().substring(0,3));
            if(offset>=0)leak=(float)Math.exp(-offset*.86);
        }
        return new FilmChemistry(Float.parseFloat(parts[0]),Math.min(days,3650),temp,leak,Float.parseFloat(parts[2]));
    }
    void bind(int program){
        glUniform4f(glGetUniformLocation(program,"chemistry"),years,days,deltaC,leak);
        glUniform1f(glGetUniformLocation(program,"scratchX"),scratch);
    }
}
