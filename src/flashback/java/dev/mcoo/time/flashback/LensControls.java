package dev.mcoo.time.flashback;

import dev.mcoo.time.*;
import imgui.moulberry90.ImGui;
import java.util.Locale;
import java.util.function.Function;
import static dev.mcoo.time.flashback.ExposureKeyframe.Field;
import static dev.mcoo.time.ReplayExposure.Mode;

/** Shared widgets for the sidebar and Flashback's native key editor. */
final class LensControls {
    record Edit(McooCameraState value,boolean focusOnly,Field field){}
    private static <T extends Enum<T>> T combo(String label,T selected,T[] values,Function<T,String> text){
        if(ImGui.beginCombo(label,text.apply(selected))){
            for(var option:values)if(ImGui.selectable(text.apply(option),option==selected))selected=option;
            ImGui.endCombo();
        }
        return selected;
    }
    private static boolean key(boolean sidebar,Field field){
        if(!sidebar)return false;
        ImGui.sameLine();boolean add=ImGui.smallButton("+##"+field.id);
        if(ImGui.isItemHovered())ImGui.setTooltip("在当前时间添加独立的"+field.title+"关键帧");
        return add;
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
    static Edit edit(McooCameraState s,Runnable picker){
        boolean sidebar=picker!=null;
        String lens=s.lensId();boolean changed=false;Field field=null;
        ImGui.setNextItemWidth(-1);
        if(ImGui.beginCombo("##omtLens",McooCameraState.label(lens))){
            for(var id:McooCameraState.LENSES){
                if(ImGui.selectable(McooCameraState.label(id)+"##"+id,id.equals(lens))){lens=id;changed=true;}
            }
            ImGui.endCombo();
        }
        ImGui.textWrapped(s.description());
        float[] mm={(float)s.focalLength()},iris={(float)s.aperture()},focus={(float)s.focusDistance()},ev={(float)s.exposureCompensation()};
        if(s.minMm()!=s.maxMm())changed|=ImGui.dragFloat("焦距",mm,.1f,s.minMm(),s.maxMm(),"%.1f mm");
        var af=s.af();
        var mode=combo("对焦模式",af.mode(),ReplayFocus.Mode.values(),v->v.label);
        var area=mode==ReplayFocus.Mode.MF?af.area():combo("区域",af.area(),ReplayFocus.Area.values(),v->v.label);
        var nextAf=new ReplayFocus(mode,area,af.x(),af.y());
        changed|=!af.equals(nextAf);
        boolean focusChanged=false;
        if(mode==ReplayFocus.Mode.CONTINUOUS && sidebar)ImGui.textDisabled(focusLabel());
        else if(mode==ReplayFocus.Mode.SINGLE && sidebar)ImGui.textDisabled(String.format(Locale.ROOT,"锁焦 · %.2f m",s.focusDistance()));
        else focusChanged=ImGui.dragFloat(mode==ReplayFocus.Mode.DMF?"微调":"对焦",focus,Math.max(.01f,focus[0]*.008f),s.minimumFocus(),10000,"%.2f m");
        if(sidebar)picker.run();
        var e=s.exposure();var exp=combo("曝光模式",e.mode(),Mode.values(),v->v.label);
        changed|=exp!=e.mode();
        boolean auto=e.autoIso();double angle=e.angle(),time=s.shutterSpeed();
        float[] iso={(float)e.iso()},nd={(float)e.nd()};
        boolean legacy=exp==Mode.LEGACY;
        if(!legacy && e.mode()==Mode.LEGACY){auto=true;angle=180;}
        if(!legacy && exp!=Mode.AUTO){
            if(ImGui.checkbox("Auto ISO",auto)){auto=!auto;changed=true;}
            if(auto){ImGui.sameLine();ImGui.textDisabled("100 - 6400");}
        }
        if(exp.manualIris() && s.minAperture()!=s.maxAperture()){
            if(ImGui.dragFloat("光圈",iris,.05f,s.minAperture(),s.maxAperture(),"F%.2f") | key(sidebar,Field.IRIS))field=Field.IRIS;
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
            if(ImGui.dragFloat("快门",shutter,1,1,degrees?360:16000,degrees?"%.1f°":"1/%.1f s") | key(sidebar,Field.TIME)){
                if(degrees)angle=Math.clamp(shutter[0],1,360);else time=1./Math.max(1,shutter[0]);
                field=Field.TIME;
            }
        }
        if(!legacy && exp!=Mode.AUTO && !auto && (ImGui.dragFloat("ISO",iso,10,50,204800,"%.0f") | key(sidebar,Field.ISO)))field=Field.ISO;
        if(ImGui.dragFloat("曝光",ev,.02f,-12,12,"%+.2f EV") | key(sidebar,Field.EV))field=Field.EV;
        if(!legacy && (ImGui.dragFloat("ND",nd,.05f,0,12,"%.2f stops") | key(sidebar,Field.ND)))field=Field.ND;
        if(legacy)ImGui.textDisabled("旧版 · 仅 EV 控制亮度");
        else if(sidebar)summary(McooReplayState.reading(),false);
        if(focusChanged)return new Edit(s.focused(focus[0]),true,null);
        if(!changed && field==null)return new Edit(s,false,null);
        var settings=legacy?ReplayExposure.LEGACY:new ReplayExposure(exp,auto,iso[0],nd[0],angle);
        var next=new McooCameraState(lens,mm[0],iris[0],s.focusDistance(),time,ev[0],settings,nextAf).sanitized();
        return new Edit(next,false,field);
    }
}
