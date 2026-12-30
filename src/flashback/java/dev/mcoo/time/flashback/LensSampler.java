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
import dev.mcoo.time.ReplayExposure;
import dev.mcoo.time.ReplayFilter;
import dev.mcoo.time.ReplayFilm;
import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Minecraft;

/** Sample only our change type, leaving Flashback's transforms and saved FOV untouched. */
public final class LensSampler implements KeyframeHandler {
    McooCameraState value;
    boolean enabled=true;
    double focus=Double.NaN;
    ReplayFilter filter,lensFilter=ReplayFilter.NONE;
    ReplayFilm film,lensFilm=ReplayFilm.OFF;
    private static int exportFrame;
    public static void startExport(){exportFrame=0;}
    public static void nextFrame(){exportFrame++;}
    dev.mcoo.time.ReplayWhiteBalance wb;
    final java.util.EnumMap<ExposureKeyframe.Field,ExposureKeyframe.Change> overrides=new java.util.EnumMap<>(ExposureKeyframe.Field.class);
    @Override public boolean supportsKeyframeChange(Class<? extends KeyframeChange> type){
        return type==McooFlashbackChange.class || type==FocusKeyframe.Change.class || type==FilterKeyframe.Change.class
                || type==FilmKeyframe.Change.class || type==WhiteBalanceKeyframe.Change.class || ExposureKeyframe.Change.class.isAssignableFrom(type);
    }
    @Override public boolean alwaysApplyLastKeyframe(){return true;}
    static LensSampler sample(EditorState state,float tick){
        var sample=new LensSampler();state.applyKeyframes(sample,tick);
        // Legacy overrides can be applied before or after the lens, depending on track order.
        if(sample.filter==null)sample.filter=sample.lensFilter;
        if(sample.film==null)sample.film=sample.lensFilm;
        return sample;
    }
    public static McooCameraState at(EditorState state,float tick){
        return sample(state,tick).composed();
    }
    McooCameraState composed(){
        if(value==null || !enabled)return null;
        var result=Double.isFinite(focus)?value.focused(focus):value;
        for(var change:overrides.values())result=change.applyTo(result);
        return wb==null?result:result.withWhiteBalance(wb);
    }
    static double frameRate(){
        if(Flashback.isExporting())return ReplayExposure.fps(Flashback.EXPORT_JOB.getSettings().framerate());
        float[] rate=Flashback.getConfig().internalExport.framerate;
        return rate!=null && rate.length>0?ReplayExposure.fps(rate[0]):60;
    }
    public interface ScreenshotJob {
        void omt$setLens(Still lens);
        Still omt$lens();
    }
    // Screenshot jobs discard all tracks and use a nominal 1 fps. Freeze the
    // composed preview (including shutter angle timing) before the job starts.
    public record Still(McooCameraState camera,ReplayFilter filter,ReplayFilm film,double fps,int frame){}
    public static Still screenshot(EditorState state){
        var server=Flashback.getReplayServer();
        if(server==null || state==null)return null;
        double tick=server.getPartialReplayTick();
        var sample=sample(state,(float)tick);
        var value=sample.composed();
        if(value==null)return null;
        double fps=frameRate();
        return new Still(LensPanel.preview(state,tick,value),sample.filter,sample.film,fps,ReplayFilm.previewFrame(tick,fps));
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
            var still=((ScreenshotJob)(Object)job).omt$lens();
            if(still!=null && Double.isFinite(aspect) && aspect>0){
                McooReplayState.apply(still.camera,still.fps,still.filter,still.film,still.frame);
                return still.camera.verticalFov(aspect);
            }
        }else{
            tick=server.getPartialReplayTick();
            var window=Minecraft.getInstance().getWindow();
            aspect=(double)window.getWidth()/Math.max(1,window.getHeight());
            var visuals=state.replayVisuals;
            if(visuals.sizing==Sizing.CHANGE_ASPECT_RATIO && visuals.changeAspectRatio!=null)aspect=visuals.changeAspectRatio.aspectRatio();
            else if(visuals.sizing==Sizing.FILL && ReplayUI.viewportSizeY>0)aspect=(double)ReplayUI.viewportSizeX/ReplayUI.viewportSizeY;
        }
        if(!Double.isFinite(aspect) || aspect<=0)return original;
        var sample=sample(state,(float)tick);var value=sample.composed();
        if(value!=null && !Flashback.isExporting())value=LensPanel.preview(state,tick,value);
        if(value==null)FocusPicker.cancel();
        else FocusPicker.validate(state,tick,value);
        if(value==null)return original;
        double fps=frameRate();
        int frame=Flashback.isExporting()?ReplayFilm.previewFrame(Flashback.EXPORT_JOB.getSettings().startTick(),fps)+exportFrame:ReplayFilm.previewFrame(tick,fps);
        McooReplayState.apply(value,fps,sample.filter,sample.film,frame);
        if(!Flashback.isExporting())McooReplayState.monitor(LensPanel.monitor);
        return value.verticalFov(aspect);
    }
}
