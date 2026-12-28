package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;

/** Optional, streamed alongside the encoder. Never delay publication of a valid movie on CSV failure. */
final class ReplayMetadata implements AutoCloseable {
    static final String HEADER="frame,time_s,lens,gate,focal_mm,f_number,focus_m,shutter_s,iso,gain_ev,wb_kelvin,tint,shift_x_mm,shift_y_mm,tilt_x_deg,tilt_y_deg,tilt_rotation_deg";
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("OneMcooInTime");
    private Path temp;
    private BufferedWriter out;

    void append(Path movie,int frame,double rate,McooCameraState s,ReplayExposure.Reading exposure){
        try{
            if(frame==0){
                temp=Files.createTempFile(movie.getParent(),".omt-camera-",".csv");
                out=Files.newBufferedWriter(temp);
                out.write(HEADER+"\n");
            }
            if(out==null)return;
            if(s==null){
                out.write(frame+","+frame/rate+",Flashback"+",".repeat(14)+"\n");
                return;
            }
            var wb=s.whiteBalance();var m=s.movements();
            out.write(frame+","+frame/rate+","+s.lensId()+","+s.gate()+","+s.focalLength()+","+
                    exposure.aperture()+","+s.focusDistance()+","+exposure.seconds()+","+exposure.iso()+","+
                    exposure.gainEv()+","+wb.kelvin()+","+wb.tint()+","+m.shiftX()+","+m.shiftY()+","+
                    m.tiltX()+","+m.tiltY()+","+m.rotation()+"\n");
        }catch(IOException e){
            LOG.warn("Cannot record Log camera settings",e);
            close();
        }
    }
    static Path sidecar(Path movie){
        return movie.resolveSibling(movie.getFileName()+".camera.csv");
    }
    void publish(Path movie){
        if(out==null)return;
        try{
            out.close();
            out=null;
            Files.move(temp,sidecar(movie));
            temp=null;
        }catch(IOException e){LOG.warn("Cannot publish Log camera settings",e);}
    }
    @Override public void close(){
        try{if(out!=null)out.close();}
        catch(IOException e){LOG.warn("Cannot close camera metadata",e);}
        out=null;
        try{if(temp!=null)Files.deleteIfExists(temp);}
        catch(IOException e){LOG.warn("Cannot clean temporary camera metadata",e);}
    }
}
