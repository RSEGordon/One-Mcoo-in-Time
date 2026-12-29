package dev.mcoo.time.flashback;

import dev.mcoo.time.*;
import imgui.moulberry90.ImGui;
import java.util.Locale;
import java.util.function.Function;
import static dev.mcoo.time.flashback.ExposureKeyframe.Field;
import static dev.mcoo.time.ReplayExposure.Mode;

/** Shared widgets for the lens window and Flashback's native key editor. */
final class LensControls {
    record Edit(McooCameraState value,boolean focusOnly,Field field){}
    static boolean toggle(boolean enabled){
        boolean changed=ImGui.checkbox("启用",enabled);
        PhotoKey.mark("enabled");
        if(ImGui.isItemHovered())ImGui.setTooltip("从此处切换镜头。关闭时恢复 Flashback 视角和画面，保留所有参数。");
        if(!enabled){ImGui.sameLine();ImGui.textDisabled("Flashback 原生画面");}
        return changed;
    }
    private static <T extends Enum<T>> T combo(String label,T selected,T[] values,Function<T,String> text){
        if(ImGui.beginCombo(label,text.apply(selected))){
            for(var option:values)if(ImGui.selectable(text.apply(option),option==selected))selected=option;
            ImGui.endCombo();
        }
        return selected;
    }
    private static boolean key(boolean window,Field field){
        if(!window)return false;
        ImGui.sameLine();boolean add=ImGui.smallButton("+##"+field.id);
        if(ImGui.isItemHovered())ImGui.setTooltip("在当前时间添加"+field.title+"关键帧");
        return add;
    }
    static boolean dial(String label,float[] value,double[] marks,String format){
        int[] step={ReplayDials.nearest(marks,value[0])};
        String display=String.format(Locale.ROOT,format,value[0]).replace(".00 "," ").replace(".00","").replace(".0 s"," s");
        boolean changed=ImGui.dragInt(label,step,.12f,0,marks.length-1,display,imgui.moulberry90.flag.ImGuiSliderFlags.NoInput);
        if(changed)value[0]=(float)marks[Math.clamp(step[0],0,marks.length-1)];
        if(ImGui.isItemHovered())ImGui.setTooltip("拖动按 1/3 档调节 · 右键输入精确值");
        if(ImGui.beginPopupContextItem("exact##"+label)){
            var n=new imgui.moulberry90.type.ImFloat(value[0]);
            if(ImGui.inputFloat(label+"##value",n,0,0,"%.3f") && Float.isFinite(n.get())){
                value[0]=(float)Math.clamp(n.get(),marks[0],marks[marks.length-1]);
                changed=true;
            }
            ImGui.endPopup();
        }
        return changed;
    }
    private static int amount(String label,int current){
        if(ImGui.beginCombo(label,current==0?"关闭":current+"%")){
            for(int i=0;i<=200;i+=25)if(ImGui.selectable(i==0?"关闭":i+"%",i==current))current=i;
            ImGui.endCombo();
        }
        return current;
    }
    static ReplayFilm film(ReplayFilm current){
        var next=current;
        if(ImGui.beginCombo("胶片模拟",current.label())){
            if(ImGui.selectable(ReplayFilm.OFF.label(),!current.enabled()))next=ReplayFilm.OFF;
            String group="";
            for(String id:ReplayFilm.STOCKS){
                if(!group.equals(ReplayFilm.group(id))){group=ReplayFilm.group(id);ImGui.separator();ImGui.textDisabled(group);}
                if(ImGui.selectable(ReplayFilm.name(id),id.equals(current.stockId())))next=new ReplayFilm(id,current.grain(),current.halo());
            }
            ImGui.endCombo();
        }
        PhotoKey.mark("stock");
        if(ImGui.isItemHovered())ImGui.setTooltip("预览与普通导出生效。另存 Log 跳过胶片显影，曝光 ISO 仍由曝光轨道控制。");
        if(!next.enabled())return next;
        ImGui.textWrapped(next.description());
        if(ImGui.isItemHovered())ImGui.setTooltip("胶卷标称感光度，仅供参考。两项默认值沿用胶卷原有的颗粒和光晕强度。");
        int grain=amount("颗粒",next.grain());PhotoKey.mark("grain");
        int halo=amount("光晕",next.halo());PhotoKey.mark("halo");
        return new ReplayFilm(next.stockId(),grain,halo);
    }
    static ReplayFilter filter(ReplayFilter current){return filter(current,false);}
    static ReplayFilter filter(ReplayFilter current,boolean film){
        var kind=combo("镜前滤镜",current.kind(),ReplayFilter.Kind.values(),v->v.label);
        PhotoKey.mark("kind");
        if(ImGui.isItemHovered())ImGui.setTooltip("选择「无」卸下镜前滤镜，ND 单独保留");
        var next=new ReplayFilter(kind,current.grade(),current.strength(),current.preset());
        if(kind!=ReplayFilter.Kind.NONE && ImGui.beginCombo("规格",next.spec())){
            for(int i=0;i<(kind==ReplayFilter.Kind.STAR?3:4);i++){
                var option=new ReplayFilter(kind,i,next.strength(),next.preset());
                if(ImGui.selectable(option.spec(),i==next.grade()))next=option;
            }
            ImGui.endCombo();
        }
        if(kind!=ReplayFilter.Kind.NONE)PhotoKey.mark("grade");
        if(kind==ReplayFilter.Kind.STAR && ImGui.beginCombo("星芒强度",next.intensityLabel())){
            for(int i=0;i<4;i++){
                var option=new ReplayFilter(kind,next.grade(),i,next.preset());
                if(ImGui.selectable(option.intensityLabel(),i==next.strength()))next=option;
            }
            ImGui.endCombo();
        }
        if(kind==ReplayFilter.Kind.STAR)PhotoKey.mark("strength");
        if(film){ImGui.textDisabled("胶片显影 · 直出配方暂停");return next;}
        if(ImGui.beginCombo("摄影配方",next.presetName())){
            for(int i=0;i<ReplayFilter.presetCount();i++){
                var option=next.withPreset(i);
                if(ImGui.selectable(option.presetName(),i==next.preset()))next=option;
            }
            ImGui.endCombo();
        }
        PhotoKey.mark("preset");
        if(ImGui.isItemHovered())ImGui.setTooltip("配方会写入导出画面。留给后期调色时选择「中性」。");
        return next;
    }
    static String speed(double seconds){return String.format(Locale.ROOT,"1/%.1f s",1/seconds).replace(".0 s"," s");}
    static void summary(ReplayExposure.Reading r,boolean continuous){
        if(r==null)return;
        ImGui.textWrapped(String.format(Locale.ROOT,"F%.2f   %s   ISO %.0f",r.aperture(),speed(r.seconds()),r.iso()));
        if(continuous)ImGui.textDisabled(focusLabel());
        if(r.limited())ImGui.textColored(1f,.67f,.2f,1f,String.format(Locale.ROOT,"曝光到限  %+.2f EV",r.errorEv()));
    }
    private static String focusLabel(){
        double z=McooReplayState.distance();
        if(!Double.isFinite(z) || z<=0)return "无深度 · 使用手动距离";
        return z>=9999?"AF-C · 无限远":String.format(Locale.ROOT,"AF-C · %.2f m",McooReplayState.current().focused(z).focusDistance());
    }
    static ReplayWhiteBalance whiteBalance(ReplayWhiteBalance wb,boolean window){
        var balance=combo("白平衡",wb.mode(),ReplayWhiteBalance.Mode.values(),v->v.label);
        PhotoKey.mark("balance");
        int[] temp={wb.kelvin()},tint={wb.tint()};
        if(balance==ReplayWhiteBalance.Mode.CUSTOM && ImGui.dragInt("色温",temp,50,2000,12000,"%d K"))temp[0]=Math.round(temp[0]/50f)*50;
        if(balance==ReplayWhiteBalance.Mode.CUSTOM)PhotoKey.mark("kelvin");
        ImGui.dragInt("色偏 G/M",tint,1,-15,15,"%+d");
        PhotoKey.mark("tint");
        var next=new ReplayWhiteBalance(balance,temp[0],tint[0]);
        if(next.automatic() && window)ImGui.textDisabled("AWB · "+McooReplayState.kelvin()+" K");
        return next;
    }
    private static double axis(String label,String id,double value,float step,float range,String unit){
        float[] data={(float)value};
        boolean changed=ImGui.dragFloat(label,data,step,-range,range,"%+.2f "+unit);
        PhotoKey.mark(id);
        return changed?data[0]:value;
    }
    private static ReplayMovements movements(McooCameraState s){
        ImGui.separatorText(s.canShift()?"移轴与倾斜":"倾斜焦平面");
        var m=s.movements();
        double x=s.canShift()?axis("水平移轴","shiftX",m.shiftX(),.05f,12,"mm"):0;
        double y=s.canShift()?axis("垂直移轴","shiftY",m.shiftY(),.05f,12,"mm"):0;
        double tx=axis("水平倾斜","tiltX",m.tiltX(),.01f,8.5f,"°");
        double ty=axis("垂直倾斜","tiltY",m.tiltY(),.01f,8.5f,"°");
        double rot=axis("倾斜轴旋转","tiltRotation",m.rotation(),.5f,180,"°");
        if(ImGui.smallButton("镜头归零"))return ReplayMovements.ZERO;
        ImGui.separatorText("对焦");
        return new ReplayMovements(x,y,tx,ty,rot);
    }
    static Edit edit(McooCameraState s,Runnable picker){
        boolean window=picker!=null;
        if(PhotoKey.marking())ImGui.separatorText("镜头与传感器");
        var picked=s.withLens(LensPicker.select(s));
        if(window)LensGuide.draw(picked,picked==s);
        else ImGui.textWrapped(picked.description());
        if(picked!=s)return new Edit(picked,false,null);
        var gate=combo("传感器",s.gate(),McooCameraState.Gate.values(),g->g.label);
        PhotoKey.mark("gate");
        if(gate!=s.gate())return new Edit(s.withGate(gate),false,null);
        boolean changed=false;Field field=null;
        float[] mm={(float)s.focalLength()},iris={(float)s.aperture()},focus={(float)s.focusDistance()},ev={(float)s.exposureCompensation()};
        if(s.minMm()!=s.maxMm())changed|=ImGui.dragFloat("焦距",mm,.1f,s.minMm(),s.maxMm(),"%.1f mm");
        if(s.minMm()!=s.maxMm())PhotoKey.mark("mm");
        if(s.canTilt()){
            var next=movements(s);
            if(!next.equals(s.movements()))return new Edit(s.withMovements(next),false,null);
        }
        var af=s.af();var wb=s.whiteBalance();
        var mode=combo("对焦模式",af.mode(),ReplayFocus.Mode.values(),v->v.label);
        PhotoKey.mark("af");
        var area=mode==ReplayFocus.Mode.MF?af.area():combo("区域",af.area(),ReplayFocus.Area.values(),v->v.label);
        var nextAf=new ReplayFocus(mode,area,af.x(),af.y());
        changed|=!af.equals(nextAf);
        boolean focusChanged=false;
        if(mode==ReplayFocus.Mode.CONTINUOUS && window)ImGui.textDisabled(focusLabel());
        else if(mode==ReplayFocus.Mode.SINGLE && window)ImGui.textDisabled(String.format(Locale.ROOT,"锁焦 · %.2f m",s.focusDistance()));
        else focusChanged=ImGui.dragFloat(mode==ReplayFocus.Mode.DMF?"微调":"对焦",focus,Math.max(.01f,focus[0]*.008f),s.minimumFocus(),10000,"%.2f m");
        PhotoKey.mark("focus");
        if(window)picker.run();
        var nextWb=window?whiteBalance(wb,true):wb;
        if(!wb.equals(nextWb))return new Edit(s.withWhiteBalance(nextWb),false,null);
        if(PhotoKey.marking())ImGui.separatorText("曝光");
        var e=s.exposure();var exp=combo("曝光模式",e.mode(),Mode.values(),v->v.label);
        PhotoKey.mark("mode");
        changed|=exp!=e.mode();
        boolean auto=e.autoIso();double angle=e.angle(),time=s.shutterSpeed();
        float[] iso={(float)e.iso()},nd={(float)e.nd()};
        boolean legacy=exp==Mode.LEGACY;
        if(!legacy && e.mode()==Mode.LEGACY){auto=true;angle=180;}
        if(!legacy && exp!=Mode.AUTO){
            if(ImGui.checkbox("Auto ISO",auto)){auto=!auto;changed=true;}
            PhotoKey.mark("auto");
            if(auto){ImGui.sameLine();ImGui.textDisabled("100 - 6400");}
        }
        if(exp.manualIris() && s.minAperture()!=s.maxAperture()){
            if(dial("光圈",iris,ReplayDials.iris(s.minAperture(),s.maxAperture()),"F%.2f") | key(window,Field.IRIS))field=Field.IRIS;
            PhotoKey.mark("iris");
        }
        double fps=LensSampler.frameRate();
        if(exp.manualTime()){
            if(!legacy && ImGui.smallButton(angle>0?"角度##time":"速度##time")){
                if(angle>0){time=angle/(360*fps);angle=0;}else angle=Math.clamp(time*360*fps,1,360);
                field=Field.TIME;
            }
            if(!legacy){
                if(ImGui.isItemHovered())ImGui.setTooltip("切换快门角度 / 快门速度");
                ImGui.sameLine();ImGui.textDisabled(String.format(Locale.ROOT,"%.2f fps",fps));
            }
            boolean degrees=!legacy && angle>0;
            float[] shutter={(float)(degrees?angle:1/time)};
            if((degrees?ImGui.dragFloat("快门",shutter,1,1,360,"%.1f°"):dial("快门",shutter,ReplayDials.SPEED,"1/%.1f s")) | key(window,Field.TIME)){
                if(degrees)angle=Math.clamp(shutter[0],1,360);else time=1./Math.max(1,shutter[0]);
                field=Field.TIME;
            }
            PhotoKey.mark("time");
        }
        if(!legacy && exp!=Mode.AUTO && !auto && (dial("ISO",iso,ReplayDials.ISO,"%.0f") | key(window,Field.ISO)))field=Field.ISO;
        if(!legacy && exp!=Mode.AUTO && !auto)PhotoKey.mark("iso");
        if(ImGui.dragFloat("曝光",ev,.02f,-12,12,"%+.2f EV") | key(window,Field.EV))field=Field.EV;
        PhotoKey.mark("ev");
        if(!legacy && (ImGui.dragFloat("ND",nd,.05f,0,12,"%.2f stops") | key(window,Field.ND)))field=Field.ND;
        if(!legacy)PhotoKey.mark("nd");
        if(legacy)ImGui.textDisabled("旧版 · 仅 EV 控制亮度");
        else if(window)summary(McooReplayState.reading(),false);
        if(focusChanged)return new Edit(s.focused(focus[0]),true,null);
        if(!changed && field==null)return new Edit(s,false,null);
        var settings=legacy?ReplayExposure.LEGACY:new ReplayExposure(exp,auto,iso[0],nd[0],angle);
        var next=new McooCameraState(s.lensId(),mm[0],iris[0],s.focusDistance(),time,ev[0],settings,nextAf,nextWb,s.gate(),s.movements()).sanitized();
        return new Edit(next,false,field);
    }
}
