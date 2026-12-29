package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.state.*;
import com.moulberry.flashback.state.EditorSceneHistoryAction.*;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayFocus;
import dev.mcoo.time.ReplayExposure;
import dev.mcoo.time.ReplayFilter;
import dev.mcoo.time.ReplayFilm;
import dev.mcoo.time.ReplayLog;
import dev.mcoo.time.ReplayMonitor;
import imgui.moulberry90.ImGui;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import static dev.mcoo.time.flashback.McooFlashbackKeyframeType.INSTANCE;

/** Timeline edits from the dockable lens window. Each drag creates a single undo entry. */
public final class LensPanel {
    private static EditorState owner;
    private static int sceneIndex,at;
    private static McooCameraState draft;
    private static McooCameraState candidate=McooCameraState.defaults();
    private static boolean focusEdit;
    private static ExposureKeyframe.Field field;
    static ReplayMonitor monitor=ReplayMonitor.OFF;
    private LensPanel(){}
    private static void monitoring(){
        ImGui.separatorText("监看辅助 · 仅预览");
        boolean peak=monitor.peaking(),band=monitor.focusBand();
        if(ImGui.checkbox("峰值显示",peak)){peak=!peak;if(peak)band=false;}
        ImGui.sameLine();
        if(ImGui.checkbox("焦平面显示",band)){band=!band;if(band)peak=false;}
        if(ImGui.isItemHovered())ImGui.setTooltip("绿色标出可接受景深，与游戏内 Shift + K 一致");
        int zebra=monitor.zebra();
        if(ImGui.beginCombo("斑马线",ReplayMonitor.label(zebra))){
            for(int i=0;i<ReplayMonitor.levels();i++)
                if(ImGui.selectable(ReplayMonitor.label(i),zebra==i))zebra=i;
            ImGui.endCombo();
        }
        if(peak!=monitor.peaking() || band!=monitor.focusBand() || zebra!=monitor.zebra())
            monitor=new ReplayMonitor(peak,band,zebra);
        ImGui.separator();
    }
    static void reset(){clear();monitor=ReplayMonitor.OFF;candidate=McooCameraState.defaults();}
    static void clear(){draft=null;owner=null;FocusPicker.cancel();}
    static void collapse(){draft=null;owner=null;FocusPicker.collapse();}
    static McooCameraState preview(EditorState state,double tick,McooCameraState original){
        return owner==state && sceneIndex==state.getSceneIndex() && Math.abs(tick-at)<.001 && draft!=null?draft:original;
    }
    private static int find(EditorScene scene,KeyframeType<?> type){
        for(int i=0;i<scene.keyframeTracks.size();i++)if(scene.keyframeTracks.get(i).keyframeType==type)return i;
        return -1;
    }
    public static void put(EditorState state,int tick,McooCameraState value){
        var sample=LensSampler.sample(state,tick);
        putKey(state,tick,new McooFlashbackKeyframe(value,InterpolationType.getDefault(),true,sample.lensFilm,sample.lensFilter));
    }
    static void enable(EditorState state,int tick,McooCameraState value,boolean enabled){
        var sample=LensSampler.sample(state,tick);
        putKey(state,tick,new McooFlashbackKeyframe(value,InterpolationType.getDefault(),enabled,sample.lensFilm,sample.lensFilter),Set.of("enabled"));
    }
    private static boolean hasTrack(EditorState state,KeyframeType<?> type){
        long stamp=state.acquireRead();
        try{return find(state.getCurrentScene(stamp),type)>=0;}
        finally{state.release(stamp);}
    }
    static boolean saveFocus(EditorState state,int tick,double metres,boolean lock){
        if(hasTrack(state,FocusKeyframe.TYPE))return lock?lockFocus(state,tick,metres):focus(state,tick,metres);
        var base=LensSampler.sample(state,tick).value;
        return base!=null && editLens(state,tick,base,base.focused(metres),"focus");
    }
    static boolean saveExposure(EditorState state,int tick,ExposureKeyframe.Field field,McooCameraState next){
        if(hasTrack(state,field.type))return exposure(state,tick,field,next);
        var sample=LensSampler.sample(state,tick);
        String id=switch(field){case TIME->"time";case EV->"ev";case ISO->"iso";case IRIS->"iris";case ND->"nd";};
        return editLens(state,tick,sample.value,baseEdit(sample,next),id);
    }
    static boolean saveLook(EditorState state,int tick,ReplayFilm film,ReplayFilter filter){
        if(film!=null && hasTrack(state,FilmKeyframe.TYPE))return film(state,tick,film);
        if(filter!=null && hasTrack(state,FilterKeyframe.TYPE))return filter(state,tick,filter);
        var sample=LensSampler.sample(state,tick);
        var key=new McooFlashbackKeyframe(sample.value,InterpolationType.getDefault(),sample.enabled,
                film!=null?film:sample.lensFilm,filter!=null?filter:sample.lensFilter);
        var before=new McooFlashbackChange(sample.value,sample.enabled,sample.lensFilm,sample.lensFilter);
        var change=key.createChange();
        var changed=new LinkedHashSet<String>();
        for(String id:(film!=null?PhotoChannels.FILM:PhotoChannels.FILTER).fields)
            if(!PhotoChannels.same(before,change,id))changed.add(id);
        return putKey(state,tick,key,changed);
    }
    static boolean focus(EditorState state,int tick,double metres){
        return putKey(state,tick,new FocusKeyframe(metres,InterpolationType.getDefault()));
    }
    static boolean lockFocus(EditorState state,int tick,double metres){
        return putKey(state,tick,new FocusKeyframe(metres,InterpolationType.HOLD));
    }
    static boolean exposure(EditorState state,int tick,ExposureKeyframe.Field field,McooCameraState value){
        return putKey(state,tick,field.key(value));
    }
    static boolean filter(EditorState state,int tick,ReplayFilter value){
        return putKey(state,tick,new FilterKeyframe(value));
    }
    static boolean film(EditorState state,int tick,ReplayFilm value){
        return putKey(state,tick,new FilmKeyframe(value));
    }
    static boolean balance(EditorState state,int tick,dev.mcoo.time.ReplayWhiteBalance wb){
        return putKey(state,tick,new WhiteBalanceKeyframe(wb));
    }
    static void setPoint(EditorState state,int tick,ReplayFocus af){
        var base=LensSampler.sample(state,tick).value;
        if(base!=null)editLens(state,tick,base,base.withAf(af),"af");
    }
    // Keep the original lens key's fallback values when the visible value came from a separate track.
    private static McooCameraState baseEdit(LensSampler sample,McooCameraState edited){
        var base=sample.value;var e=edited.exposure();var overrides=sample.overrides;
        boolean time=overrides.containsKey(ExposureKeyframe.Field.TIME);
        e=new ReplayExposure(e.mode(),e.autoIso(),overrides.containsKey(ExposureKeyframe.Field.ISO)?base.exposure().iso():e.iso(),
                overrides.containsKey(ExposureKeyframe.Field.ND)?base.exposure().nd():e.nd(),time?base.exposure().angle():e.angle());
        return new McooCameraState(edited.lensId(),edited.focalLength(),
                overrides.containsKey(ExposureKeyframe.Field.IRIS)?base.aperture():edited.aperture(),base.focusDistance(),
                time?base.shutterSpeed():edited.shutterSpeed(),overrides.containsKey(ExposureKeyframe.Field.EV)?base.exposureCompensation():edited.exposureCompensation(),
                e,edited.af(),base.whiteBalance(),edited.gate(),edited.movements()).sanitized();
    }
    private static boolean putKey(EditorState state,int tick,PhotoKey next){
        return putKey(state,tick,next,null);
    }
    private static boolean putKey(EditorState state,int tick,PhotoKey next,Set<String> changed){
        var type=next.keyframeType();
        long stamp=state.acquireWrite();
        try{
            var scene=state.getCurrentScene(stamp);int i=find(scene,type);
            if(i<0){
                i=scene.keyframeTracks.size();
                scene.push(new EditorSceneHistoryEntry(List.of(new RemoveTrack(type,i)),
                        List.of(new AddTrack(type,i),new SetKeyframe(type,i,tick,next)),"添加 "+type.name()));
            }else{
                var track=scene.keyframeTracks.get(i);if(!track.enabled || PhotoKey.locked(track))return false;
                var old=track.keyframesByTick.get(tick);
                if(old instanceof PhotoKey prior){
                    next.interpolationType(old.interpolationType());
                    prior.copyMetadata(next);
                    if(changed==null)next.markEdited(prior.createChange());
                    else if(prior.selected()!=null){
                        var union=new LinkedHashSet<>(prior.selected());
                        union.addAll(changed);
                        next.select(union);
                    }
                }else if(changed!=null && PhotoKey.channels(track))next.select(changed);
                scene.setKeyframe(i,tick,next);
            }
            state.markDirty();return true;
        }finally{state.release(stamp);}
    }
    static boolean editLens(EditorState state,int tick,McooCameraState base,McooCameraState next,String explicit){
        var sample=LensSampler.sample(state,tick);
        var before=new McooFlashbackChange(base,sample.enabled,sample.lensFilm,sample.lensFilter);
        var after=new McooFlashbackKeyframe(next,InterpolationType.getDefault(),sample.enabled,sample.lensFilm,sample.lensFilter);
        var change=after.createChange();
        var changed=new LinkedHashSet<String>();
        if(explicit!=null)changed.add(explicit);
        for(String id:PhotoChannels.LENS.fields)if(!PhotoChannels.same(before,change,id))changed.add(id);
        return putKey(state,tick,after,changed.isEmpty()?null:changed);
    }
    private static void browse(EditorState state,int tick,boolean hasTrack){
        clear();
        String choice=LensPicker.select(candidate);
        if(!choice.equals(candidate.lensId()))candidate=McooCameraState.defaults().withLens(choice);
        LensGuide.draw(candidate,false);
        if(ImGui.button(hasTrack?"在这里添加镜头":"添加镜头轨道",-1,0))put(state,tick,candidate);
        ImGui.textWrapped("选好镜头后再添加。浏览不会改变回放画面。");
    }
    static void drawControls(){
        var state=EditorStateManager.getCurrent();var replay=Flashback.getReplayServer();
        if(state==null || replay==null || Flashback.isExporting())return;
        int tick=TimelineWindow.getCursorTick();boolean channels=false,enabled=true,keyed=false,hasTrack,focusEnabled=true,focusKey=false;
        long stamp=state.acquireRead();
        try{
            var scene=state.getCurrentScene(stamp);int i=find(scene,INSTANCE);hasTrack=i>=0;
            if(hasTrack){var track=scene.keyframeTracks.get(i);channels=PhotoKey.channels(track);enabled=track.enabled && !PhotoKey.locked(track);keyed=track.keyframesByTick.containsKey(tick);}
            int f=find(scene,FocusKeyframe.TYPE);
            if(f>=0){var track=scene.keyframeTracks.get(f);focusEnabled=track.enabled;focusKey=track.keyframesByTick.containsKey(tick);}
        }finally{state.release(stamp);}
        if(!ReplayLog.status().isEmpty()){
            ImGui.textUnformatted(ReplayLog.status());
            if(ImGui.smallButton("知道了##omtExport"))ReplayLog.clearStatus();
        }
        if(hasTrack)monitoring();
        if(!enabled || !replay.replayPaused){
            clear();var applied=McooReplayState.current();
            if(enabled && applied!=null){ImGui.textWrapped(McooCameraState.label(applied.lensId()));LensGuide.draw(applied,true);}
            if(enabled && applied!=null && McooReplayState.film().enabled())ImGui.textDisabled(McooReplayState.film().label());
            if(enabled && applied!=null)LensControls.summary(McooReplayState.reading(),applied.af().continuous());
            ImGui.textDisabled(enabled?"暂停回放后编辑镜头":"请先启用并解锁镜头轨道");return;
        }
        if(owner!=null && (state!=owner || sceneIndex!=state.getSceneIndex() || tick!=at))clear();
        if(!hasTrack){browse(state,tick,false);return;}
        var sample=LensSampler.sample(state,tick);
        var base=sample.value;
        if(base==null){browse(state,tick,true);return;}
        ImGui.pushID("omtProperties");
        try{
            if(PhotoKey.editor!=null && ImGui.checkbox("Vector3 · 按属性打关键帧",channels)){
                clear();
                long write=state.acquireWrite();
                try{
                    var scene=state.getCurrentScene(write);
                    int index=find(scene,INSTANCE);
                    if(index>=0){
                        var track=scene.keyframeTracks.get(index);
                        if(!PhotoKey.locked(track)){PhotoKey.editor.enable(track,!channels);state.markDirty();}
                    }
                }finally{state.release(write);}
                return;
            }
            if(channels){
                ImGui.textDisabled("仅记录改动的属性 · 已有独立轨道优先");
                if(PhotoKey.editor!=null && ImGui.isItemHovered())ImGui.setTooltip("选中镜头关键帧，在 Vector3 属性面板点菱形添加或移除该属性。");
            }
            if(LensControls.toggle(sample.enabled)){
                clear();
                enable(state,tick,base,!sample.enabled);
                return;
            }
            if(!sample.enabled){clear();ImGui.textWrapped(McooCameraState.label(base.lensId()));LensGuide.draw(base,false);return;}
            var current=draft!=null?draft:sample.composed();
            var shown=current;
            boolean pickerEnabled=focusEnabled || shown.af().continuous();
            var edited=LensControls.edit(current,()->{
                if(pickerEnabled)FocusPicker.draw(state,tick,shown);
                else {FocusPicker.cancel();ImGui.textDisabled("对焦轨道已禁用");}
            });
            if(edited.value()!=current){
                FocusPicker.cancel();owner=state;at=tick;sceneIndex=state.getSceneIndex();draft=edited.value();focusEdit=edited.focusOnly();field=edited.field();
            }
            if(draft!=null && !ImGui.isAnyItemActive()){
                boolean refocus=false;
                if(focusEdit){
                    if(!saveFocus(state,tick,draft.focusDistance(),false))com.moulberry.flashback.editor.ui.ReplayUI.setInfoOverlayShort("请先启用对焦轨道");
                }else if(!draft.whiteBalance().equals(sample.composed().whiteBalance())){
                    if(!balance(state,tick,draft.whiteBalance()))com.moulberry.flashback.editor.ui.ReplayUI.setInfoOverlayShort("请先启用白平衡轨道");
                }else if(field!=null){
                    if(!saveExposure(state,tick,field,draft))com.moulberry.flashback.editor.ui.ReplayUI.setInfoOverlayShort("请先启用并解锁对应的曝光轨道");
                }else{
                    refocus=focusEnabled && draft.af().single() && !draft.af().equals(base.af());
                    editLens(state,tick,base,baseEdit(sample,draft),null);
                }
                clear();
                current=LensSampler.at(state,tick);
                if(refocus && current!=null)FocusPicker.acquire(state,tick,current,current.af());
            }
            ImGui.separator();
            var film=LensControls.film(sample.film);
            if(!film.equals(sample.film) && !saveLook(state,tick,film,null))
                com.moulberry.flashback.editor.ui.ReplayUI.setInfoOverlayShort("请先启用胶片轨道");
            var glass=LensControls.filter(sample.filter,film.enabled());
            if(!glass.equals(sample.filter) && !saveLook(state,tick,null,glass))
                com.moulberry.flashback.editor.ui.ReplayUI.setInfoOverlayShort("请先启用滤镜轨道");
            if(keyed)ImGui.textDisabled((focusKey && focusEnabled?"镜头 + 对焦":"镜头关键帧")+" · "+tick);
            else if(ImGui.button("添加镜头关键帧  ·  "+tick))put(state,tick,base);
        }finally{ImGui.popID();}
    }
}
