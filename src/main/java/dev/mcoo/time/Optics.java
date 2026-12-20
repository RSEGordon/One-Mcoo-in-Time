package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;

final class Optics {
    enum Control {
        FOCUS("对焦模式"), BLADES("光圈叶片"), BOKEH("焦外光斑"), APERTURE("光圈"), ARC("镜内焦散"),
        DIFFUSER("镜前滤镜"), VIGNETTE("暗角"), FRINGE("色散"), FILTER("调色 LUT"), MIX("LUT 强度");
        final String title;
        Control(String title) { this.title = title; }
    }
    enum Glass {
        NEAR("前景扩散"), CAT("猫眼散景"), AXIAL("轴向色差"), SPHERE("球面像差"), BREATH("呼吸效应"),
        WARP("畸变"), DIFFUSER("镜前滤镜"), STRENGTH("滤镜规格"), COATING("镜头镀膜"), PROFILE("镜头特性");
        final String title;
        Glass(String title) { this.title = title; }
    }
    // Percentage controls, signed tenths for spherical aberration and distortion.
    int near=8, cat=3, axial, sphere, breath, warp, diffuser, grade=1, coating;
    boolean automatic=true;
    boolean correctWarp=true,correctColor=true,correctShade=true,correctBreath;
    // Native falloff in EV at a corner, lateral shift, pupil curvature and minimum focus in metres.
    record Design(float shade,float lateral,float curve,float minimum) {}
    private Design design=new Design(0,0,.86f,.35f);
    float minimum(){return design.minimum;}
    float curve(){return design.curve;}
    float warp(Viewfinder v) {
        if(!automatic || !v.kit.digital())return warp*.009f;
        if(correctWarp)return 0;
        float t=zoom(v);
        return switch(v.kit.lens) {
            case WIDE -> -.045f+.037f*t;
            case STANDARD -> -.021f+.035f*t;
            case TELE -> .006f+.012f*t;
            default -> warp*.009f;
        };
    }
    private float zoom(Viewfinder v) {
        var lens=v.kit.lens;
        return (v.mm()-lens.min)/(float)Math.max(1,lens.max-lens.min);
    }
    float breath(Viewfinder v){return automatic && v.kit.digital() && correctBreath?0:breath*.1f;}
    float pupilRatio(Viewfinder v){return Math.min(1,v.maxAperture()/v.aperture());}
    float shade(Viewfinder v){
        if(!automatic || !v.kit.digital() || correctShade)return vignette*.1f;
        float r=pupilRatio(v);
        return vignette*.1f+design.shade*(.15f+.85f*r*r)*.1824f;
    }
    float lateral(Viewfinder v){return fringe*.1f+(automatic && v.kit.digital() && !correctColor?design.lateral:0);}
    void profile(CameraKit.Lens lens, boolean instant) {
        design=switch(lens) {
            case FREE -> new Design(0,0,.86f,.35f);
            case WIDE -> new Design(1.8f,.22f,.78f,.35f);
            case STANDARD -> new Design(1.2f,.12f,.73f,.38f);
            case PRIME -> new Design(1.5f,.07f,.55f,.8f);
            case TELE -> new Design(.95f,.09f,.65f,1.1f);
            case SUPER -> new Design(.8f,.12f,.62f,2.4f);
        };
        if(!automatic) return;
        near=8; cat=3; axial=sphere=breath=warp=coating=0;
        if(instant) { warp=-3; sphere=-3; coating=2; return; }
        switch(lens) {
            case WIDE -> { warp=-5; cat=5; axial=1; breath=2; }
            case STANDARD -> { cat=4; breath=2; }
            case PRIME -> { cat=7; axial=2; sphere=-4; breath=4; }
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
            case DIFFUSER -> filterName();
            case STRENGTH -> filterSpec();
            case COATING -> switch(coating) { case 1 -> "单层"; case 2 -> "复古"; default -> "多层"; };
            case PROFILE -> automatic?"随镜头":"自定义";
        };
    }
    void adjustGlass(int i,int d,CameraKit kit) {
        Glass control=Glass.values()[i];
        if(control==Glass.DIFFUSER) { diffuser=Math.floorMod(diffuser+d,4); return; }
        if(control==Glass.STRENGTH) { if(diffuser!=0) grade=Math.floorMod(grade+d,diffuser==3?3:4); return; }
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
            case COATING -> coating=Math.floorMod(coating+d,3);
            default -> throw new AssertionError(control);
        }
    }
    private final Path directory = FabricLoader.getInstance().getConfigDir().resolve("one_mcoo_in_time/luts");
    private List<Path> files = List.of();
    private Path file;
    CubeLut lut;
    int blades=6, bokeh = 5, arc, vignette, fringe, mix = 10;
    private String filterName() {
        return switch(diffuser) { case 1 -> "黑柔"; case 2 -> "白柔"; case 3 -> "星光镜"; default -> "无"; };
    }
    private String filterSpec() {
        if(diffuser==0) return "—";
        if(diffuser==3) return diffractionBlades()+" 线";
        return switch(grade) {case 0 -> "1/8"; case 1 -> "1/4"; case 2 -> "1/2"; default -> "1";};
    }
    float diffusion() { return diffuser==1 || diffuser==2 ? (1<<grade)/8f : 0; }
    // Separate lens scatter from source radiance. A clean multicoated lens should
    // not inherit the full game Bloom response on top of the shader pack's glow.
    float halo() { return coating*.055f + diffusion()*(diffuser==2?.18f:.12f); }
    float bloomGain() { return .075f + .16f*coating + diffusion()*(diffuser==2?.72f:.49f); }
    float packScatter() { return .18f + .19f*coating + diffusion()*.39f; }
    int diffractionBlades() { return diffuser==3 ? 4+2*(grade%3) : blades; }
    // Relative response, not a calibrated diffraction simulation. A cross screen
    // diffracts even wide open; a bare lens develops spikes as the iris stops down.
    float diffraction(float aperture,float open) {
        float stops=(float)(2*Math.log(Math.max(1,aperture/open))/Math.log(2));
        float t=Math.clamp(stops/6f,0f,1f);
        float iris=t*t*(3f-2f*t);
        if (diffuser==3) return 1.45f+.25f*iris;
        return (.012f+.72f*iris)*(1-.52f*diffusion())*(1-.09f*coating);
    }

    void scan() throws IOException {
        Files.createDirectories(directory);
        try (var paths = Files.list(directory)) {
            files = paths.filter(Files::isRegularFile).filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".cube"))
                    .sorted().toList();
        }
    }
    int spikes() { int n=diffractionBlades(); return n%2==0?n:2*n; }
    String value(int index,Viewfinder view) {
        return switch (Control.values()[index]) {
            case FOCUS -> view.af.mode.label;
            case BLADES -> blades+" 片";
            case APERTURE -> "F"+view.aperture();
            case BOKEH -> bokeh*10+"%";
            case ARC -> arc*10+"%";
            case DIFFUSER -> filterName();
            case VIGNETTE -> vignette*10+"%";
            case FRINGE -> fringe*10+"%";
            case FILTER -> file == null ? "OFF" : file.getFileName().toString().replaceFirst("(?i)\\.cube$", "");
            case MIX -> mix*10+"%";
        };
    }
    void adjust(int index, int delta) throws IOException {
        switch (Control.values()[index]) {
            case BLADES -> blades=4+Math.floorMod(blades-4+delta,6);
            case BOKEH -> bokeh = Math.floorMod(bokeh+delta,11);
            case ARC -> arc = Math.floorMod(arc+delta,11);
            case DIFFUSER -> diffuser=Math.floorMod(diffuser+delta,4);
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
