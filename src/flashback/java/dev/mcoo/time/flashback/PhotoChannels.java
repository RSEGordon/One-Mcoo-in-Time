package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import dev.mcoo.time.*;
import java.util.*;
import java.util.function.Function;

/** Field names are project data. Labels and the optional editor may change independently. */
final class PhotoChannels {
    static final PhotoChannels LENS=new PhotoChannels(McooFlashbackKeyframeType.INSTANCE,
        "enabled","启用","lens","镜头型号","gate","传感器","mm","焦距","af","对焦模式与区域","focus","对焦距离",
        "mode","曝光模式","auto","自动 ISO","iris","光圈","time","快门","iso","ISO","ev","曝光偏移","nd","ND",
        "shiftX","水平移轴","shiftY","垂直移轴","tiltX","水平倾斜","tiltY","垂直倾斜","tiltRotation","倾斜轴旋转",
        "stock","胶片模拟","grain","颗粒","halo","光晕","kind","镜前滤镜","grade","规格","strength","星芒强度","preset","摄影配方");
    static final PhotoChannels FILTER=new PhotoChannels(FilterKeyframe.TYPE,
        "kind","镜前滤镜","grade","规格","strength","星芒强度","preset","摄影配方");
    static final PhotoChannels FILM=new PhotoChannels(FilmKeyframe.TYPE,"stock","胶片模拟","grain","颗粒","halo","光晕");
    static final PhotoChannels WB=new PhotoChannels(WhiteBalanceKeyframe.TYPE,"balance","白平衡","kelvin","色温","tint","色偏");
    static final List<PhotoChannels> ALL=List.of(LENS,FILTER,FILM,WB);
    final KeyframeType<?> type;
    final List<String> fields;
    final Map<String,String> labels=new LinkedHashMap<>();

    private PhotoChannels(KeyframeType<?> type,String... names){
        this.type=type;
        for(int i=0;i<names.length;i+=2)labels.put(names[i],names[i+1]);
        fields=List.copyOf(labels.keySet());
    }
    static PhotoChannels of(KeyframeType<?> type){
        for(var spec:ALL)if(spec.type==type)return spec;
        return null;
    }

    // The shutter unit and its value, and AF mode and point, must never come from unrelated samples.
    private static Object property(KeyframeChange change,String id){
        if(change instanceof McooFlashbackChange c){
            var s=c.value;var e=s.exposure();
            return switch(id){
                case "stock","grain","halo" -> property(new FilmKeyframe.Change(c.film),id);
                case "kind","grade","strength","preset" -> property(new FilterKeyframe.Change(c.filter),id);
                case "enabled" -> c.enabled;
                case "lens" -> s.lensId();
                case "gate" -> s.gate();
                case "mm" -> s.focalLength();
                case "af" -> s.af();
                case "focus" -> s.focusDistance();
                case "mode" -> e.mode();
                case "auto" -> e.autoIso();
                case "iris" -> s.aperture();
                case "time" -> List.of(e.angle(),s.shutterSpeed());
                case "iso" -> e.iso();
                case "ev" -> s.exposureCompensation();
                case "nd" -> e.nd();
                case "shiftX" -> s.movements().shiftX();
                case "shiftY" -> s.movements().shiftY();
                case "tiltX" -> s.movements().tiltX();
                case "tiltY" -> s.movements().tiltY();
                case "tiltRotation" -> s.movements().rotation();
                default -> throw new IllegalArgumentException(id);
            };
        }
        if(change instanceof FilterKeyframe.Change c){
            var v=c.value();
            return switch(id){case "kind"->v.kind();case "grade"->v.grade();case "strength"->v.strength();default->v.preset();};
        }
        if(change instanceof FilmKeyframe.Change c){
            var v=c.value();
            return switch(id){case "stock"->v.stockId();case "grain"->v.grain();default->v.halo();};
        }
        var v=((WhiteBalanceKeyframe.Change)change).wb();
        return switch(id){case "balance"->v.mode();case "kelvin"->v.kelvin();default->v.tint();};
    }
    static boolean same(KeyframeChange a,KeyframeChange b,String field){
        if(a.getClass()!=b.getClass())return false;
        Object x=property(a,field),y=property(b,field);
        // ImGui drag fields round to float even when another row was edited.
        if(x instanceof Double n && y instanceof Double m)return n.floatValue()==m.floatValue();
        return x.equals(y);
    }
    static PhotoKey key(KeyframeChange change){
        if(change instanceof McooFlashbackChange c)
            return new McooFlashbackKeyframe(c.value,com.moulberry.flashback.keyframe.interpolation.InterpolationType.getDefault(),c.enabled,c.film,c.filter);
        if(change instanceof FilmKeyframe.Change c)return new FilmKeyframe(c.value());
        if(change instanceof FilterKeyframe.Change c)return new FilterKeyframe(c.value());
        return new WhiteBalanceKeyframe(((WhiteBalanceKeyframe.Change)change).wb());
    }

    static KeyframeChange compose(KeyframeChange base,Map<String,KeyframeChange> by){
        if(base instanceof McooFlashbackChange c){
            Function<String,McooFlashbackChange> field=id->(McooFlashbackChange)by.getOrDefault(id,c);
            Function<String,McooCameraState> s=id->field.apply(id).value;
            var shutter=s.apply("time");
            var exp=new ReplayExposure(s.apply("mode").exposure().mode(),s.apply("auto").exposure().autoIso(),
                    s.apply("iso").exposure().iso(),s.apply("nd").exposure().nd(),shutter.exposure().angle());
            return new McooFlashbackChange(new McooCameraState(s.apply("lens").lensId(),s.apply("mm").focalLength(),
                    s.apply("iris").aperture(),s.apply("focus").focusDistance(),shutter.shutterSpeed(),
                    s.apply("ev").exposureCompensation(),exp,s.apply("af").af(),c.value.whiteBalance(),s.apply("gate").gate(),
                    new ReplayMovements(s.apply("shiftX").movements().shiftX(),
                            s.apply("shiftY").movements().shiftY(),
                            s.apply("tiltX").movements().tiltX(),
                            s.apply("tiltY").movements().tiltY(),
                            s.apply("tiltRotation").movements().rotation())),
                    field.apply("enabled").enabled,
                    new ReplayFilm(field.apply("stock").film.stockId(),field.apply("grain").film.grain(),field.apply("halo").film.halo()),
                    new ReplayFilter(field.apply("kind").filter.kind(),field.apply("grade").filter.grade(),
                            field.apply("strength").filter.strength(),field.apply("preset").filter.preset()));
        }
        if(base instanceof FilmKeyframe.Change){
            Function<String,ReplayFilm> v=id->((FilmKeyframe.Change)by.getOrDefault(id,base)).value();
            return new FilmKeyframe.Change(new ReplayFilm(v.apply("stock").stockId(),v.apply("grain").grain(),v.apply("halo").halo()));
        }
        if(base instanceof FilterKeyframe.Change){
            Function<String,ReplayFilter> v=id->((FilterKeyframe.Change)by.getOrDefault(id,base)).value();
            return new FilterKeyframe.Change(new ReplayFilter(v.apply("kind").kind(),v.apply("grade").grade(),
                    v.apply("strength").strength(),v.apply("preset").preset()));
        }
        Function<String,ReplayWhiteBalance> v=id->((WhiteBalanceKeyframe.Change)by.getOrDefault(id,base)).wb();
        return new WhiteBalanceKeyframe.Change(new ReplayWhiteBalance(v.apply("balance").mode(),v.apply("kelvin").kelvin(),v.apply("tint").tint()));
    }
}
