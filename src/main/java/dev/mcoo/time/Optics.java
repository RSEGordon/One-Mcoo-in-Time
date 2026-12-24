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
    int shiftX,shiftY,tiltX,tiltY,tiltRotation;
    void move(int x,int y,boolean tilt){
        if(tilt){tiltX=Math.clamp(tiltX+x,-17,17);tiltY=Math.clamp(tiltY+y,-17,17);}
        else {shiftX=Math.clamp(shiftX+x,-12,12);shiftY=Math.clamp(shiftY+y,-12,12);}
    }
    void rotateTilt(int amount){tiltRotation=Math.floorMod(tiltRotation+amount+180,360)-180;}
    String movements(){return "SHIFT  "+shiftX+" / "+shiftY+" mm     TILT  "+tiltX*.5f+" / "+tiltY*.5f+"°     ROT  "+tiltRotation+"°";}
    String tiltOnlyMovements(){return "TILT  "+tiltX*.5f+" / "+tiltY*.5f+"°     ROT  "+tiltRotation+"°";}
    // Native falloff in EV at a corner, lateral shift, pupil curvature and minimum focus in metres.
    record Design(float shade,float lateral,float curve,float minimum) {}
    private Design design=new Design(0,0,.86f,.35f);
    float minimum(){return design.minimum;}
    float curve(){return design.curve;}
    float warp(Viewfinder v) {
        if(v.kit.action())return v.actionRig.warp();
        if(!automatic || !v.kit.digital())return warp*.009f;
        if(correctWarp)return 0;
        float t=zoom(v);
        return switch(v.kit.lens) {
            case WIDE -> -.045f+.037f*t;
            case STANDARD -> -.021f+.035f*t;
            case TELE -> .006f+.012f*t;
            case TRAVEL -> -.034f+.056f*(float)Math.sqrt(t);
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
    static Design designFor(LensSpec lens) {
        return switch(lens) {
            case FREE -> new Design(0,0,.86f,.35f);
            case WIDE -> new Design(1.8f,.22f,.78f,.35f);
            case STANDARD -> new Design(1.2f,.12f,.73f,.38f);
            case PRIME -> new Design(1.5f,.07f,.55f,.8f);
            case TELE -> new Design(.95f,.09f,.65f,1.1f);
            case SUPER -> new Design(.8f,.12f,.62f,2.4f);
            case AURORA -> new Design(2.1f,.17f,.68f,.24f);
            case STREET -> new Design(1.9f,.09f,.62f,.3f);
            case NOCTURNE -> new Design(2.6f,.14f,.5f,.5f);
            case LUMEN -> new Design(1.4f,.08f,.55f,.58f);
            case VELVET -> new Design(1.8f,.07f,.45f,.85f);
            case SONNET -> new Design(1.2f,.05f,.52f,.7f);
            case CINE25,CINE35,CINE50,CINEZOOM -> new Design(.85f,.05f,.48f,lens.min*.01f);
            case SCOPE50,SCOPE75 -> new Design(1.6f,.13f,.55f,lens.min*.016f);
            case TRAVEL -> new Design(1.65f,.2f,.74f,.35f);
            case FISH -> new Design(1.9f,.28f,.75f,.2f);
            case SWIRL -> new Design(1.8f,.18f,.9f,.5f);
            case BRASS85 -> new Design(2.4f,.23f,.78f,1f);
            case MF120 -> new Design(1.6f,.13f,.82f,1.15f);
            case MFOPAL -> new Design(1.25f,.12f,.42f,1.5f);
            case BUBBLE -> new Design(1.2f,.12f,.35f,.85f);
            case MIRROR -> new Design(1.5f,0,0,4f);
            case MACRO -> new Design(.8f,.05f,.68f,.2f);
            case SHIFT -> new Design(1.1f,.08f,.75f,.21f);
            case TILT50 -> new Design(1.5f,.08f,.55f,.5f);
            case BLOOM -> new Design(2.5f,.25f,.68f,.45f);
            case PANCAKE -> new Design(.7f,.04f,.55f,.35f);
            case PIPE -> new Design(3f,.9f,0,10f);
            case PURPLE -> new Design(1.9f,.19f,.81f,.45f);
            case OM28 -> new Design(1.9f,.2f,.92f,.3f);
            case FD35 -> new Design(1.8f,.14f,.79f,.3f);
            case TAK50 -> new Design(2.1f,.15f,.76f,.45f);
            case JUP9 -> new Design(1.7f,.21f,.4f,.8f);
            case NIK105 -> new Design(1.3f,.09f,.87f,1f);
            case HEKTOR -> new Design(1.2f,.19f,.62f,1.5f);
            case MF45 -> new Design(1.5f,.12f,.7f,.45f);
            case MF65 -> new Design(1.1f,.08f,.6f,.65f);
            case MF80 -> new Design(.9f,.05f,.7f,.8f);
            case MF110 -> new Design(1.45f,.12f,.51f,.85f);
            case MF150 -> new Design(.94f,.09f,.62f,1.4f);
            case MF90 -> new Design(1.2f,.08f,.58f,1f);
            case LUX28 -> new Design(2.4f,.13f,.76f,.7f);
            case LUX35 -> new Design(2.1f,.09f,.55f,.4f);
            case LUX50 -> new Design(1.8f,.06f,.47f,.45f);
            case NOX35 -> new Design(2.35f,.08f,.51f,.5f);
            case NOX50 -> new Design(2.9f,.14f,.59f,1f);
            case NOX75 -> new Design(2.2f,.06f,.43f,.85f);
            case PK20,PK25,PK35,PK50,PK85,PK135 -> new Design(.65f,.04f,.4f,
                    switch(lens){case PK20,PK25->.25f;case PK35->.35f;case PK50->.5f;default->.85f;});
            case CY21 -> new Design(2.1f,.18f,.55f,.229f);
            case CY28 -> new Design(1.9f,.13f,.5f,.254f);
            case CY35 -> new Design(2f,.17f,.55f,.305f);
            case CY50 -> new Design(1.8f,.11f,.94f,.381f);
            case CY85 -> new Design(1.6f,.09f,.93f,.66f);
            case CY100 -> new Design(1.2f,.08f,.48f,.61f);
            case VENUS50 -> new Design(1.45f,.13f,.58f,.75f);
            case VENUS75 -> new Design(1.3f,.11f,.57f,.85f);
            case SATURN35,VENUS35,VENUS100,VENUS135 -> new Design(1.5f,.12f,.6f,.9f);
        };
    }
    void profile(LensSpec lens, boolean instant) {
        design=designFor(lens);
        if(!automatic) return;
        near=8; cat=3; axial=sphere=breath=warp=coating=0;
        if(instant) { warp=-3; sphere=-3; coating=2; return; }
        switch(lens) {
            case WIDE -> { warp=-5; cat=5; axial=1; breath=2; }
            case STANDARD -> { cat=4; breath=2; }
            case PRIME -> { cat=7; axial=2; sphere=-4; breath=4; }
            case TELE -> { warp=2; cat=4; sphere=-2; breath=5; }
            case SUPER -> { warp=3; cat=2; axial=1; breath=6; }
            case AURORA -> {warp=-3;cat=5;axial=1;breath=2;}
            case STREET -> {warp=-1;cat=4;axial=1;breath=3;}
            case NOCTURNE -> {cat=8;axial=3;sphere=-3;breath=5;}
            case LUMEN -> {cat=5;axial=2;sphere=-5;breath=3;}
            case VELVET -> {cat=6;axial=1;sphere=-4;breath=5;}
            case SONNET -> {cat=3;axial=1;sphere=-2;breath=4;}
            case CINE25,CINE35,CINE50,CINEZOOM -> {cat=2;sphere=-1;}
            case SCOPE50,SCOPE75 -> {cat=3;sphere=-2;breath=2;}
            case TRAVEL -> {cat=5;axial=2;breath=5;}
            case FISH -> {cat=2;}
            case SWIRL -> {cat=10;axial=2;sphere=3;coating=1;breath=5;}
            case BRASS85 -> {cat=10;axial=3;sphere=4;coating=2;breath=6;}
            case MF120 -> {cat=9;axial=2;sphere=-3;coating=1;breath=4;}
            case MFOPAL -> {cat=2;axial=1;sphere=7;coating=1;breath=5;}
            case BUBBLE -> {cat=1;axial=1;sphere=6;coating=1;}
            case MIRROR -> {cat=0;breath=3;}
            case MACRO -> {cat=2;breath=8;}
            case LUX28,LUX35,LUX50 -> {cat=4;axial=1;breath=2;warp=lens==LensSpec.LUX28?-2:-1;}
            case NOX35 -> {cat=5;axial=1;sphere=-2;breath=2;}
            case NOX50 -> {cat=9;axial=3;sphere=-4;breath=5;}
            case NOX75 -> {cat=5;axial=1;sphere=-5;breath=3;}
            case PK20,PK25,PK35,PK50,PK85,PK135 -> {cat=1;}
            case CY21,CY28,CY35 -> {cat=5;axial=2;warp=-2;breath=5;sphere=-2;}
            case CY50,CY85,CY100 -> {cat=6;axial=2;breath=6;sphere=-3;}
            case SATURN35,VENUS35,VENUS50,VENUS75,VENUS100,VENUS135 -> {cat=3;breath=3;axial=1;}
            case OM28 -> {cat=5;warp=-3;axial=1;coating=1;}
            case PIPE -> {cat=7;axial=6;sphere=5;coating=2;breath=7;}
            case PURPLE -> {cat=6;axial=7;sphere=-2;breath=4;}
            case FD35 -> {cat=5;warp=-1;axial=1;sphere=-2;coating=1;}
            case TAK50 -> {cat=6;axial=2;sphere=-4;coating=1;breath=4;}
            case JUP9 -> {cat=8;axial=3;sphere=-6;coating=2;breath=5;}
            case NIK105 -> {cat=4;axial=1;sphere=-2;breath=4;}
            case HEKTOR -> {cat=3;axial=2;coating=2;breath=6;}
            case MF45,MF65 -> {cat=4;warp=-2;breath=2;}
            case MF80,MF150 -> {cat=3;sphere=-2;breath=4;}
            case MF110 -> {cat=6;sphere=-4;axial=2;breath=5;}
            case MF90 -> {cat=2;breath=1;}
            case SHIFT,TILT50,FREE,PANCAKE -> { }
            case BLOOM -> {cat=9;axial=4;sphere=6;coating=2;breath=5;}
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
    String filterName() {
        return switch(diffuser) { case 1 -> "黑柔"; case 2 -> "白柔"; case 3 -> "星光镜"; default -> "无"; };
    }
    String filterSpec() {
        if(diffuser==0) return "—";
        if(diffuser==3) return diffractionBlades()+" 线";
        return switch(grade) {case 0 -> "1/8"; case 1 -> "1/4"; case 2 -> "1/2"; default -> "1";};
    }
    float diffusion() { return diffuser==1 || diffuser==2 ? (1<<grade)/8f : 0; }
    // External bloom is an optical spill layer, not source radiance. Only admit
    // it for scattering glass. Local diffusion also works without either layer.
    float halo() { return coating*.035f + diffusion()*(diffuser==2?.12f:.08f); }
    float bloomGain() { return .09f*coating + diffusion()*(diffuser==2?.54f:.32f); }
    float packScatter() { return .08f*coating + diffusion()*(diffuser==2?.36f:.21f); }
    int diffractionBlades() { return diffuser==3 ? 4+2*(grade%3) : blades; }
    // Relative response, not a calibrated diffraction simulation. A cross screen
    // diffracts even wide open; a bare lens develops spikes as the iris stops down.
    static final String[] STARS={"关闭","自然","明显","强烈"};
    private static float irisResponse(float aperture,float open){
        float stops=(float)(2*Math.log(Math.max(1,aperture/open))/Math.log(2));
        float t=Math.clamp(stops/5.5f,0f,1f);
        return t*t*(3f-2f*t);
    }
    private static float starGain(int level){return level==0?0:level==1?.8f:level==2?1.65f:2.7f;}
    static float crossScreen(float aperture,float open,int level){return (1.25f+.4f*irisResponse(aperture,open))*starGain(level);}
    float diffraction(float aperture,float open,int level) {
        if(level==0)return 0;
        if(diffuser==3)return crossScreen(aperture,open,level);
        float iris=irisResponse(aperture,open),gain=starGain(level);
        float onset=Math.clamp((aperture-8f)/8f,0f,1f);
        return blades==0?0:gain*iris*onset*onset*(3-2*onset)*(1-.52f*diffusion())*(1-.09f*coating);
    }

    void scan() throws IOException {
        Files.createDirectories(directory);
        try (var paths = Files.list(directory)) {
            files = paths.filter(Files::isRegularFile).filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".cube"))
                    .sorted().toList();
        }
    }
    void removeLut(){file=null;lut=null;mix=10;}
    boolean hasLuts(){return !files.isEmpty();}
    int spikes() { int n=diffractionBlades(); return n%2==0?n:2*n; }
    String value(int index,Viewfinder view) {
        return switch (Control.values()[index]) {
            case FOCUS -> view.session.af.mode.label;
            case BLADES -> blades==0?(view.kit.lens==LensSpec.PIPE?"固定圆孔":"固定环形"):blades+" 片";
            case APERTURE -> view.iris(view.aperture());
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
