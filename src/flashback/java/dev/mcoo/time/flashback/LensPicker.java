package dev.mcoo.time.flashback;

import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.ReplayLensNotes;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiCol;
import imgui.moulberry90.type.ImString;
import java.util.List;

/** One picker for the lens window, the empty-track browser and the native keyframe editor. */
final class LensPicker {
    private static final ImString query=new ImString(160);
    private static List<ReplayLensNotes.Entry> results=ReplayLensNotes.CATALOG;
    private LensPicker(){}

    static String select(McooCameraState state){
        String lens=state.lensId(),label=McooCameraState.label(lens);
        float em=ImGui.getFontSize(), width=ImGui.getContentRegionAvailX();
        boolean compact=ImGui.calcTextSizeX(label)+ImGui.getFrameHeight()+12>width;
        var screen=ImGui.getMainViewport();
        float maxWidth=screen.getWorkSizeX()*.96f;
        float height=Math.min(21*em,screen.getWorkSizeY()*.68f);
        ImGui.setNextWindowSizeConstraints(Math.min(maxWidth,Math.max(width,23*em)),height,maxWidth,height);
        if(!PhotoKey.marking())ImGui.setNextItemWidth(-1);
        if(ImGui.beginCombo("##omtLens",compact?state.lensName():label)){
            try{lens=popup(lens,em);}finally{ImGui.endCombo();}
        }
        PhotoKey.mark("lens");
        if(compact)ImGui.textWrapped(state.lensSpecs());
        return lens;
    }

    private static String popup(String current,float em){
        boolean fresh=ImGui.isWindowAppearing();
        if(fresh){query.clear();results=ReplayLensNotes.CATALOG;}
        ImGui.setNextItemWidth(-4*em);
        boolean changed=ImGui.inputTextWithHint("##omtLensSearch","搜索名称、焦段或用途",query);
        if(changed)results=ReplayLensNotes.search(query.get());
        ImGui.sameLine();ImGui.textDisabled(results.size()+" / "+ReplayLensNotes.CATALOG.size());
        String choice=null;
        boolean visible=ImGui.beginChild("##omtLensResults",0f,0f);
        try{
            if(visible){
                if(fresh || changed)ImGui.setScrollY(0);
                if(results.isEmpty())ImGui.textWrapped("没有匹配的镜头。试试「旋焦」「人像」或「85」。");
                ReplayLensNotes.Group group=null;
                for(var entry:results){
                    if(group!=entry.group()){
                        group=entry.group();
                        ImGui.separatorText(group.title);
                    }
                    if(row(entry,entry.id().equals(current),em))choice=entry.id();
                }
            }
        }finally{ImGui.endChild();}
        if(choice==null)return current;
        ImGui.closeCurrentPopup();
        return choice;
    }

    private static boolean row(ReplayLensNotes.Entry entry,boolean selected,float em){
        float specs=ImGui.calcTextSizeX(entry.specs());
        boolean stack=ImGui.calcTextSizeX(entry.name())+specs+2*em>ImGui.getContentRegionAvailX();
        boolean click=ImGui.selectable("##omtPick"+entry.id(),selected,0,0f,(stack?3.75f:2.55f)*em);
        if(ImGui.isItemVisible()){
            var list=ImGui.getWindowDrawList();
            float x=ImGui.getItemRectMinX()+em*.5f,y=ImGui.getItemRectMinY()+em*.25f;
            float right=ImGui.getItemRectMaxX()-em*.5f;
            int ink=ImGui.getColorU32(ImGuiCol.Text);
            int accent=ImGui.getColorU32(1f,.81f,.49f,1f);
            if(selected)list.addRectFilled(x-.45f*em,y,x-.3f*em,ImGui.getItemRectMaxY()-.25f*em,accent);
            list.addText(x,y,ink,entry.name());
            if(stack)y+=1.2f*em;
            list.addText(stack?x:right-specs,y,accent,entry.specs());
            list.addText(x,y+1.2f*em,ImGui.getColorU32(ImGuiCol.Text,.81f),entry.hint());
            if(ImGui.isItemHovered())ImGui.setTooltip(McooCameraState.description(entry.id()));
        }
        return click;
    }
}
