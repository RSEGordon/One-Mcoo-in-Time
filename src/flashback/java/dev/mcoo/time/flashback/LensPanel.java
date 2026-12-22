package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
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
    private LensPanel(){}
    static void clear(){draft=null;owner=null;}
    static McooCameraState preview(EditorState state,double tick,McooCameraState original){
        return owner==state && sceneIndex==state.getSceneIndex() && Math.abs(tick-at)<.001 && draft!=null?draft:original;
    }
    private static int find(EditorScene scene){
        for(int i=0;i<scene.keyframeTracks.size();i++)if(scene.keyframeTracks.get(i).keyframeType==INSTANCE)return i;
        return -1;
    }
    public static void put(EditorState state,int tick,McooCameraState value){
        long stamp=state.acquireWrite();
        try{
            var scene=state.getCurrentScene(stamp);int i=find(scene);
            if(i<0){
                i=scene.keyframeTracks.size();
                scene.push(new EditorSceneHistoryEntry(List.of(new RemoveTrack(INSTANCE,i)),
                        List.of(new AddTrack(INSTANCE,i),new SetKeyframe(INSTANCE,i,tick,new McooFlashbackKeyframe(value))),"添加 One Mcoo 镜头"));
            }else{
                var track=scene.keyframeTracks.get(i);if(!track.enabled)return;
                var old=track.keyframesByTick.get(tick);
                var next=old==null?new McooFlashbackKeyframe(value):new McooFlashbackKeyframe(value,old.interpolationType());
                scene.setKeyframe(i,tick,next);
            }
            state.markDirty();
        }finally{state.release(stamp);}
    }
    public static void draw(){
        var state=EditorStateManager.getCurrent();var replay=Flashback.getReplayServer();
        if(state==null || replay==null || Flashback.isExporting())return;
        int tick=TimelineWindow.getCursorTick();boolean enabled=true,keyed=false,hasTrack;
        long stamp=state.acquireRead();
        try{
            var scene=state.getCurrentScene(stamp);int i=find(scene);hasTrack=i>=0;
            if(hasTrack){var track=scene.keyframeTracks.get(i);enabled=track.enabled;keyed=track.keyframesByTick.containsKey(tick);}
        }finally{state.release(stamp);}
        if(!ImGui.collapsingHeader("One Mcoo 镜头",ImGuiTreeNodeFlags.DefaultOpen)){clear();return;}
        if(!enabled || !replay.replayPaused){
            clear();ImGui.textDisabled(enabled?"暂停回放后编辑镜头":"请先启用镜头轨道");return;
        }
        if(state!=owner || sceneIndex!=state.getSceneIndex() || tick!=at)clear();
        if(!hasTrack){
            clear();if(ImGui.button("添加镜头轨道"))put(state,tick,McooCameraState.defaults());return;
        }
        var current=draft==null?LensSampler.at(state,tick):draft;
        if(current==null)current=McooCameraState.defaults();
        ImGui.pushID("omtProperties");
        try{
            var edited=McooFlashbackKeyframeType.edit(current);
            if(edited!=current){owner=state;at=tick;sceneIndex=state.getSceneIndex();draft=edited;}
            if(draft!=null && !ImGui.isAnyItemActive()){put(state,tick,draft);clear();}
            if(keyed)ImGui.textDisabled("当前关键帧 · "+tick);
            else if(ImGui.button("添加关键帧  ·  "+tick))put(state,tick,edited);
        }finally{ImGui.popID();}
    }
}
