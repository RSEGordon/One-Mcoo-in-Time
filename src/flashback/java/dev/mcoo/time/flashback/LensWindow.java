package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCond;
import imgui.moulberry90.type.ImBoolean;

/** Flashback owns both the visible-window set and ImGui's docking layout. */
public final class LensWindow {
    static final String TITLE="One Mcoo 镜头";
    private static final String ID="one_mcoo_lens";
    private static final ImBoolean visible=new ImBoolean();
    private static boolean focus;
    private LensWindow(){}

    static boolean open(){return Flashback.getConfig().internal.openedWindows.contains(ID);}
    static void setOpen(boolean open){
        var windows=Flashback.getConfig().internal.openedWindows;
        if(!(open?windows.add(ID):windows.remove(ID)))return;
        focus=open;
        LensPanel.collapse();
        Flashback.getConfig().delayedSaveToDefaultFolder();
    }
    public static void menuItem(){
        boolean active=open();
        if(ImGui.menuItem(TITLE,"",active))setOpen(!active);
    }
    public static void draw(){
        if(!open() || Flashback.isExporting() || Flashback.getReplayServer()==null)return;
        var viewport=ImGui.getMainViewport();
        float em=ImGui.getFontSize();
        float width=Math.min(26*em,viewport.getWorkSizeX()*.9f);
        float height=Math.min(42*em,viewport.getWorkSizeY()*.9f);
        ImGui.setNextWindowSize(width,height,ImGuiCond.FirstUseEver);
        ImGui.setNextWindowPos(viewport.getWorkPosX()+em,viewport.getWorkPosY()+em,ImGuiCond.FirstUseEver);
        ImGui.setNextWindowBgAlpha(1f);
        if(focus){ImGui.setNextWindowFocus();focus=false;}
        visible.set(true);
        boolean expanded=ImGui.begin(TITLE+"###"+ID,visible);
        try{
            if(expanded && visible.get()){
                ImGui.pushItemWidth(Math.max(3*em,ImGui.getContentRegionAvailX()-4.8f*em));
                try{LensPanel.drawControls();}finally{ImGui.popItemWidth();}
            }
            else LensPanel.collapse();
        }finally{
            ImGui.end();
            if(!visible.get())setOpen(false);
        }
    }
}
