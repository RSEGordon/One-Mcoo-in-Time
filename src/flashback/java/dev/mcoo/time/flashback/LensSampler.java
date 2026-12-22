package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.combo_options.Sizing;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Minecraft;

/** Sample only our change type, leaving Flashback's transforms and saved FOV untouched. */
public final class LensSampler implements KeyframeHandler {
    McooCameraState value;
    double focus=Double.NaN;
    @Override public boolean supportsKeyframeChange(Class<? extends KeyframeChange> type){return type==McooFlashbackChange.class || type==FocusKeyframe.Change.class;}
    @Override public boolean alwaysApplyLastKeyframe(){return true;}
    static LensSampler sample(EditorState state,float tick){
        var sample=new LensSampler();state.applyKeyframes(sample,tick);return sample;
    }
    public static McooCameraState at(EditorState state,float tick){
        var sample=sample(state,tick);
        return sample.value==null || !Double.isFinite(sample.focus)?sample.value:sample.value.focused(sample.focus);
    }
    public static float fov(float original){
        McooReplayState.apply(null);
        if(!Flashback.isInReplay() || Viewfinder.active()!=null){FocusPicker.cancel();return original;}
        var state=EditorStateManager.getCurrent();var server=Flashback.getReplayServer();
        if(state==null || server==null)return original;
        double aspect,tick;
        if(Flashback.isExporting()){
            FocusPicker.cancel();
            var job=Flashback.EXPORT_JOB;var settings=job.getSettings();
            if(settings.projection()!=ExportProjection.PERSPECTIVE)return original;
            tick=settings.startTick()+job.getCurrentTickDouble();aspect=(double)settings.resolutionX()/settings.resolutionY();
        }else{
            tick=server.getPartialReplayTick();
            var window=Minecraft.getInstance().getWindow();
            aspect=(double)window.getWidth()/Math.max(1,window.getHeight());
            var visuals=state.replayVisuals;
            if(visuals.sizing==Sizing.CHANGE_ASPECT_RATIO && visuals.changeAspectRatio!=null)aspect=visuals.changeAspectRatio.aspectRatio();
            else if(visuals.sizing==Sizing.FILL && ReplayUI.viewportSizeY>0)aspect=(double)ReplayUI.viewportSizeX/ReplayUI.viewportSizeY;
        }
        if(!Double.isFinite(aspect) || aspect<=0)return original;
        var value=at(state,(float)tick);
        if(!Flashback.isExporting())value=LensPanel.preview(state,tick,value);
        if(value==null)FocusPicker.cancel();
        else FocusPicker.validate(state,tick,value);
        if(value==null)return original;
        McooReplayState.apply(value);return value.verticalFov(aspect);
    }
}
