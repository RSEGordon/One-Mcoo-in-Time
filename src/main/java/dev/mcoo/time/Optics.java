package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;

final class Optics {
    enum Control {
        FOCUS("对焦距离"), BLADES("光圈叶片"), BOKEH("焦外光斑"), STARS("星芒"), ARC("镜内焦散"),
        MIST("柔光"), VIGNETTE("暗角"), FRINGE("色散"), FILTER("滤镜 LUT"), MIX("滤镜强度");
        final String title;
        Control(String title) { this.title = title; }
    }
    enum Glass {
        NEAR("前景扩散"), CAT("猫眼散景"), AXIAL("轴向色差"), SPHERE("球面像差"), BREATH("呼吸效应"),
        WARP("畸变"), DIFFUSER("柔焦滤镜"), STRENGTH("柔焦强度"), HALO("高光辉光"), PROFILE("镜头特性");
        final String title;
        Glass(String title) { this.title = title; }
    }
    // Percentage controls, signed tenths for spherical aberration and distortion.
    int near=8, cat=3, axial=0, sphere=0, breath=0, warp=0, diffuser=0, diffusion=3, halo=0;
    boolean automatic=true;
    void profile(CameraKit.Lens lens, boolean instant) {
        if(!automatic) return;
        near=8; cat=3; axial=sphere=breath=warp=diffuser=halo=0; diffusion=3;
        if(instant) { warp=-3; sphere=-3; diffuser=2; diffusion=2; halo=2; return; }
        switch(lens) {
            case WIDE -> { warp=-5; cat=5; axial=1; breath=2; }
            case STANDARD -> { cat=4; breath=2; }
            case PRIME -> { cat=7; axial=2; sphere=-4; breath=4; halo=1; }
            case TELE -> { warp=2; cat=4; sphere=-2; breath=5; }
            case SUPER -> { warp=3; cat=2; axial=1; breath=6; }
            case FREE -> { }
        }
    }
    String glassValue(int i) {
        return switch(Glass.values()[i]) {
            case NEAR -> near*10+"%";
            case CAT -> cat*10+"%";
            case AXIAL -> axial*10+"%";
            case SPHERE -> sphere==0?"中性":(sphere<0?"柔心 ":"亮边 ")+Math.abs(sphere);
            case BREATH -> breath*10+"%";
            case WARP -> warp==0?"OFF":(warp<0?"桶形 ":"枕形 ")+Math.abs(warp);
            case DIFFUSER -> switch(diffuser) {case 1 -> "黑柔"; case 2 -> "白柔"; default -> "OFF";};
            case STRENGTH -> diffusion*10+"%";
            case HALO -> halo*10+"%";
            case PROFILE -> automatic?"随镜头":"自定义";
        };
    }
    void adjustGlass(int i,int d,CameraKit kit) {
        Glass control=Glass.values()[i];
        if(control==Glass.PROFILE) {
            automatic=!automatic;
            profile(kit.lens,kit.body==CameraKit.Body.INSTANT);
            return;
        }
        automatic=false;
        switch(control) {
            case NEAR -> near=Math.clamp(near+d,0,10);
            case CAT -> cat=Math.clamp(cat+d,0,10);
            case AXIAL -> axial=Math.clamp(axial+d,0,10);
            case SPHERE -> sphere=Math.clamp(sphere+d,-10,10);
            case BREATH -> breath=Math.clamp(breath+d,0,10);
            case WARP -> warp=Math.clamp(warp+d,-10,10);
            case DIFFUSER -> diffuser=Math.floorMod(diffuser+d,3);
            case STRENGTH -> diffusion=Math.clamp(diffusion+d,0,10);
            case HALO -> halo=Math.clamp(halo+d,0,10);
            default -> throw new AssertionError(control);
        }
    }
    private static final float[] DISTANCES = {0,.35f,.5f,.75f,1,1.5f,2,3,4,5,7,10,15,20,30,50,100,200,10000};
    private final Path directory = FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time/luts");
    private List<Path> files = List.of();
    private Path file;
    CubeLut lut;
    int focus, blades, bokeh = 5, stars = -1, arc, mist, vignette, fringe, mix = 10;
    boolean linked;
    int nativeBlades = 6;

    void scan() throws IOException {
        Files.createDirectories(directory);
        try (var paths = Files.list(directory)) {
            files = paths.filter(Files::isRegularFile).filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".cube"))
                    .sorted().toList();
        }
    }
    float distance() { return DISTANCES[focus]; }
    int sides() { return blades == 0 ? nativeBlades : blades == 1 ? 0 : blades + 2; }
    int spikes() { int n = sides()==0 ? nativeBlades : sides(); return n%2 == 0 ? n : 2*n; }
    boolean active() { return arc+mist+vignette+fringe+halo > 0 || lut != null || stars>0 || warp!=0 || diffuser!=0; }
    String value(int index) {
        return switch (Control.values()[index]) {
            case FOCUS -> focus == 0 ? "AF-C" : distance() > 1000 ? "∞" : distance()+" m";
            case BLADES -> blades == 0 ? (linked ? "Clair " : "Auto ")+nativeBlades : blades == 1 ? "圆形" : sides()+" 片";
            case STARS -> stars < 0 ? (linked ? "Clair" : "自动") : stars == 0 ? "OFF" : spikes()+" 芒 · "+stars*10+"%";
            case BOKEH -> bokeh*10+"%";
            case ARC -> arc*10+"%";
            case MIST -> mist*10+"%";
            case VIGNETTE -> vignette*10+"%";
            case FRINGE -> fringe*10+"%";
            case FILTER -> file == null ? "OFF" : file.getFileName().toString().replaceFirst("(?i)\\.cube$", "");
            case MIX -> mix*10+"%";
        };
    }
    void adjust(int index, int delta) throws IOException {
        switch (Control.values()[index]) {
            case FOCUS -> focus = Math.floorMod(focus+delta,DISTANCES.length);
            case BLADES -> blades = Math.floorMod(blades+delta,8);
            case STARS -> stars = Math.floorMod(stars+1+delta,12)-1;
            case BOKEH -> bokeh = Math.floorMod(bokeh+delta,11);
            case ARC -> arc = Math.floorMod(arc+delta,11);
            case MIST -> mist = Math.floorMod(mist+delta,11);
            case VIGNETTE -> vignette = Math.floorMod(vignette+delta,11);
            case FRINGE -> fringe = Math.floorMod(fringe+delta,11);
            case MIX -> mix = Math.floorMod(mix+delta,11);
            case FILTER -> {
                if (files.isEmpty()) throw new IOException("请放入 config/one_mcoo_in_time/luts/*.cube");
                int i = Math.floorMod(files.indexOf(file)+1+delta,files.size()+1);
                file = i == 0 ? null : files.get(i-1);
                lut = null;
                if (file != null) {
                    try { lut = CubeLut.read(file); }
                    catch (IOException e) { throw new IOException("滤镜无法读取："+file.getFileName(),e); }
                }
            }
        }
    }
}
