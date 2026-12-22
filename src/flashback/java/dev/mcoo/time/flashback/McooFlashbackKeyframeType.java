package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.McooReplayState;
import imgui.moulberry90.ImGui;

public final class McooFlashbackKeyframeType implements KeyframeType<McooFlashbackKeyframe> {
    public static final McooFlashbackKeyframeType INSTANCE=new McooFlashbackKeyframeType();
    private McooFlashbackKeyframeType(){}
    @Override public String id(){return McooFlashbackKeyframe.ID;}
    @Override public String name(){return "One Mcoo 镜头";}
    @Override public McooFlashbackKeyframe createDirect(){
        var s=McooReplayState.current();return new McooFlashbackKeyframe(s==null?McooCameraState.defaults():s);
    }
    @Override public KeyframeCreatePopup<McooFlashbackKeyframe> createPopup(){return null;}
    @Override public boolean supportsHandler(KeyframeHandler handler){return handler instanceof LensSampler;}
    @Override public Class<? extends KeyframeChange> keyframeChangeType(){return McooFlashbackChange.class;}

    record Edit(McooCameraState value,boolean focusOnly){}
    static Edit edit(McooCameraState s){
        String lens=s.lensId();boolean changed=false;
        ImGui.setNextItemWidth(-1);
        if(ImGui.beginCombo("##omtLens",McooCameraState.label(lens))){
            for(var id:McooCameraState.LENSES){
                if(ImGui.selectable(McooCameraState.label(id)+"##"+id,id.equals(lens))){lens=id;changed=true;}
            }
            ImGui.endCombo();
        }
        ImGui.textWrapped(s.description());
        float[] mm={(float)s.focalLength()},iris={(float)s.aperture()},focus={(float)s.focusDistance()},
                speed={(float)(1/s.shutterSpeed())},ev={(float)s.exposureCompensation()};
        if(s.minMm()!=s.maxMm())changed|=ImGui.dragFloat("焦距",mm,.1f,s.minMm(),s.maxMm(),"%.1f mm");
        if(s.minAperture()!=s.maxAperture())changed|=ImGui.dragFloat("光圈",iris,.05f,s.minAperture(),s.maxAperture(),"F%.2f");
        boolean focusChanged=ImGui.dragFloat("对焦",focus,Math.max(.01f,focus[0]*.008f),s.minimumFocus(),10000,"%.2f m");
        changed|=focusChanged;
        changed|=ImGui.dragFloat("快门",speed,1,1,16000,"1/%.0f s");
        changed|=ImGui.dragFloat("曝光",ev,.02f,-12,12,"%+.2f EV");
        ImGui.textDisabled("快门仅记录 · EV 控制亮度");
        if(!changed)return new Edit(s,false);
        if(focusChanged)return new Edit(s.focused(focus[0]),true);
        return new Edit(new McooCameraState(lens,mm[0],iris[0],s.focusDistance(),1./Math.max(1,speed[0]),ev[0]).sanitized(),false);
    }
}
