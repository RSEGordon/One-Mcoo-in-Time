package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayFocus;
import imgui.moulberry90.ImGui;
import java.util.Locale;

/** One-shot picking; commit on the next editor frame, outside the rendering pass. */
public final class FocusPicker {
    private record Target(EditorState owner,int scene,int tick,McooCameraState lens){}
    private static Target armed;
    private static boolean reading;
    private static Double result;
    private static long deadline;
    private FocusPicker(){}
    static void cancel(){armed=null;reading=false;result=null;McooReplayState.cancelFocus();}
    static void collapse(){if(!reading)cancel();}
    static void validate(EditorState state,double tick,McooCameraState lens){
        if(armed!=null && (armed.owner!=state || armed.scene!=state.getSceneIndex() || Math.abs(tick-armed.tick)>.001
                || !armed.lens.equals(lens) || !Flashback.getReplayServer().replayPaused))cancel();
    }
    private static void arm(EditorState state,int tick,McooCameraState lens){
        cancel();armed=new Target(state,state.getSceneIndex(),tick,lens);
    }
    static void acquire(EditorState state,int tick,McooCameraState lens,ReplayFocus area){
        arm(state,tick,lens);reading=true;deadline=System.nanoTime()+2_000_000_000L;
        McooReplayState.requestFocus(area,value->result=value);
    }
    public static void finish(){
        if(armed==null)return;
        var state=EditorStateManager.getCurrent();int tick=TimelineWindow.getCursorTick();
        if(Flashback.isExporting() || state!=armed.owner || state.getSceneIndex()!=armed.scene || tick!=armed.tick
                || Flashback.getReplayServer()==null || !Flashback.getReplayServer().replayPaused){cancel();return;}
        if(reading && (result!=null || System.nanoTime()>deadline)){
            if(result==null || !Double.isFinite(result) || result<=0)ReplayUI.setInfoOverlayShort("未取得深度，请手动设置距离");
            else{
                var lens=armed.lens;
                double metres=lens.focused(result).focusDistance();
                boolean saved=lens.af().mode()==ReplayFocus.Mode.SINGLE?LensPanel.lockFocus(state,tick,metres):LensPanel.focus(state,tick,metres);
                if(saved)ReplayUI.setInfoOverlayShort(metres>=9999?"已对焦至无限远":
                        String.format(Locale.ROOT,"对焦 %.2f m%s",metres,result<lens.minimumFocus()?" · 最近对焦距离":""));
                else ReplayUI.setInfoOverlayShort("请先启用对焦轨道");
            }
            cancel();
        }
    }
    static void draw(EditorState state,int tick,McooCameraState lens){
        validate(state,tick,lens);
        if(lens.af().area()==ReplayFocus.Area.SPOT && lens.af().mode()!=ReplayFocus.Mode.MF)
            ImGui.textDisabled(String.format(Locale.ROOT,"单点  X %.1f%%%%   Y %.1f%%%%",100*lens.af().x(),100*lens.af().y()));
        if(lens.af().single() && ImGui.button("重新合焦"))acquire(state,tick,lens,lens.af());
        if(lens.af().single())ImGui.sameLine();
        if(ImGui.button(armed==null?(lens.af().continuous()?"选择对焦点":"画面取焦"):"取消取焦")){
            if(armed==null)arm(state,tick,lens);else cancel();
        }
        if(!lens.af().single())ImGui.sameLine();
        ImGui.textDisabled(armed==null?"Ctrl + 左键":reading?"测距中…":"左键选点 · 右键取消");
    }
    public static boolean handleClick(){
        if(Flashback.isExporting() || !ImGui.isWindowHovered())return false;
        var server=Flashback.getReplayServer();var state=EditorStateManager.getCurrent();
        if(server==null || !server.replayPaused || state==null)return false;
        var mouse=ReplayUI.getMouseViewportFraction();
        if(!(mouse.x>=0 && mouse.x<1 && mouse.y>=0 && mouse.y<1))return false;
        if(armed!=null && ImGui.isMouseClicked(1)){cancel();return true;}
        if(!ImGui.isMouseClicked(0) || armed==null && !ReplayUI.isCtrlOrCmdDown())return false;
        int tick=TimelineWindow.getCursorTick();var lens=McooReplayState.current();
        if(lens==null)return false;
        if(Math.abs(server.getPartialReplayTick()-tick)>.001){cancel();ReplayUI.setInfoOverlayShort("等待时间轴定位后再取焦");return true;}
        validate(state,tick,lens);
        if(reading)return true;
        var point=lens.af().point(mouse.x,mouse.y);
        if(lens.af().mode()!=ReplayFocus.Mode.MF){
            cancel();LensPanel.setPoint(state,tick,point);lens=LensSampler.at(state,tick);
            if(lens==null || lens.af().continuous())return true;
        }
        acquire(state,tick,lens,point);
        return true;
    }
}
