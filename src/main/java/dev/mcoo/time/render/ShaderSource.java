package dev.mcoo.time.render;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Read only the mod's own packaged sources. The shared header is expanded once. */
public enum ShaderSource {
    VERTEX("common/fullscreen.vert"),
    MIST("optics/mist.frag"),
    MERGE("lighting/legacy_merge.frag"),
    PROBE("focus/probe.frag"),
    REPLAY_METER("focus/replay_meter.frag"),
    REPLAY_OVERLAY("optics/replay_overlay.frag"),
    ASSIST("focus/assist.frag"),
    FLASH("lighting/flash.frag"),
    FLASH_LENS("lighting/flash_lens.frag"),
    SEPARATE("optics/depth_layers.frag"),
    FRAGMENT("sensor/image.frag"),
    FILM_HEAT("sensor/film_heat.frag"),
    VIDEO_LOG("sensor/video_log.frag"),
    PEAKS("optics/peaks.vert"),
    SPRITES("optics/sprites.geom"),
    LIGHTS("optics/lights.frag"),
    SUM("lighting/clair.frag"),
    SOURCES("lighting/sources.vert"),
    DISTANCE("lighting/distance.frag");

    private final String text;
    ShaderSource(String path){
        text=read(path).replace("#include \"common/optical.glsl\"\n",Header.OPTICS)
                .replace("#include \"sensor/film.glsl\"\n",Header.FILM)
                .replace("#include \"sensor/laser.glsl\"\n",Header.LASER);
    }
    private static final class Header {
        static final String FILM=read("sensor/film.glsl");
        static final String LASER=read("sensor/laser.glsl");
        static final String OPTICS=read("common/optical.glsl");
    }
    public String text(){return text;}
    private static String read(String path){
        try(var stream=ShaderSource.class.getResourceAsStream("/assets/one_mcoo_in_time/shaders/"+path)){
            if(stream==null)throw new IllegalStateException("Missing shader: "+path);
            return new String(stream.readAllBytes(),StandardCharsets.UTF_8).replace("\r\n","\n");
        }catch(IOException e){throw new UncheckedIOException(path,e);}
    }
}
