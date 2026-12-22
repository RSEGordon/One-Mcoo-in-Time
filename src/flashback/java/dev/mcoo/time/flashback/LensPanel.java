package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.state.*;
import com.moulberry.flashback.state.EditorSceneHistoryAction.*;
import dev.mcoo.time.McooCameraState;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import java.util.List;
import static dev.mcoo.time.flashback.McooFlashbackKeyframeType.INSTANCE;

/** One lens section in Flashback Visuals. Each drag creates a single undo entry. */
public final class LensPanel {
    private static EditorState owner;
    private static int sceneIndex,at;
    private static McooCameraState draft;
    private static boolean focusEdit;
    private LensPanel(){}
    static void clear(){draft=null;owner=null;FocusPicker.cancel();}
    static McooCameraState preview(EditorState state,double tick,McooCameraState original){
        return owner==state && sceneIndex==state.getSceneIndex() && Math.abs(tick-at)<.001 && draft!=null?draft:original;
    }
    private static int find(EditorScene scene,KeyframeType<?> type){
        for(int i=0;i<scene.keyframeTracks.size();i++)if(scene.keyframeTracks.get(i).keyframeType==type)return i;
        return -1;
    }
    public static void put(EditorState state,int tick,McooCameraState value){
        putKey(state,tick,new McooFlashbackKeyframe(value));
    }
    static boolean focus(EditorState state,int tick,double metres){
        return putKey(state,tick,new FocusKeyframe(metres,InterpolationType.getDefault()));
    }
    private static boolean putKey(EditorState state,int tick,Keyframe next){
        var type=next.keyframeType();
        long stamp=state.acquireWrite();
        try{
            var scene=state.getCurrentScene(stamp);int i=find(scene,type);
            if(i<0){
                i=scene.keyframeTracks.size();
                scene.push(new EditorSceneHistoryEntry(List.of(new RemoveTrack(type,i)),
                        List.of(new AddTrack(type,i),new SetKeyframe(type,i,tick,next)),"添加 "+type.name()));
            }else{
                var track=scene.keyframeTracks.get(i);if(!track.enabled)return false;
                var old=track.keyframesByTick.get(tick);
                if(old!=null)next.interpolationType(old.interpolationType());
                scene.setKeyframe(i,tick,next);
            }
            state.markDirty();return true;
        }finally{state.release(stamp);}
    }
    public static void draw(){
        var state=EditorStateManager.getCurrent();var replay=Flashback.getReplayServer();
        if(state==null || replay==null || Flashback.isExporting())return;
        int tick=TimelineWindow.getCursorTick();boolean enabled=true,keyed=false,hasTrack,focusEnabled=true,focusKey=false;
        long stamp=state.acquireRead();
        try{
            var scene=state.getCurrentScene(stamp);int i=find(scene,INSTANCE);hasTrack=i>=0;
            if(hasTrack){var track=scene.keyframeTracks.get(i);enabled=track.enabled;keyed=track.keyframesByTick.containsKey(tick);}
            int f=find(scene,FocusKeyframe.TYPE);
            if(f>=0){var track=scene.keyframeTracks.get(f);focusEnabled=track.enabled;focusKey=track.keyframesByTick.containsKey(tick);}
        }finally{state.release(stamp);}
        if(!ImGui.collapsingHeader("One Mcoo 镜头",ImGuiTreeNodeFlags.DefaultOpen)){draft=null;owner=null;FocusPicker.collapse();return;}
        if(!enabled || !replay.replayPaused){
            clear();ImGui.textDisabled(enabled?"暂停回放后编辑镜头":"请先启用镜头轨道");return;
        }
        if(owner!=null && (state!=owner || sceneIndex!=state.getSceneIndex() || tick!=at))clear();
        if(!hasTrack){
            clear();if(ImGui.button("添加镜头轨道"))put(state,tick,McooCameraState.defaults());return;
        }
        var sample=LensSampler.sample(state,tick);
        var base=sample.value;
        if(base==null){
            clear();if(ImGui.button("在这里添加镜头"))put(state,tick,McooCameraState.defaults());return;
        }
        var current=draft!=null?draft:Double.isFinite(sample.focus)?base.focused(sample.focus):base;
        ImGui.pushID("omtProperties");
        try{
            var edited=McooFlashbackKeyframeType.edit(current);
            if(edited.value()!=current){
                FocusPicker.cancel();owner=state;at=tick;sceneIndex=state.getSceneIndex();draft=edited.value();focusEdit=edited.focusOnly();
            }
            if(draft!=null && !ImGui.isAnyItemActive()){
                if(focusEdit){
                    if(!focus(state,tick,draft.focusDistance()))com.moulberry.flashback.editor.ui.ReplayUI.setInfoOverlayShort("请先启用对焦轨道");
                }else put(state,tick,draft.focused(base.focusDistance()));
                clear();
            }
            if(focusEnabled)FocusPicker.draw(state,tick,current);
            else {FocusPicker.cancel();ImGui.textDisabled("对焦轨道已禁用");}
            if(keyed)ImGui.textDisabled((focusKey && focusEnabled?"镜头 + 对焦":"镜头关键帧")+" · "+tick);
            else if(ImGui.button("添加镜头关键帧  ·  "+tick))put(state,tick,base);
        }finally{ImGui.popID();}
    }
}
