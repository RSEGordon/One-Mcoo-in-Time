package dev.mcoo.time.flashback;

import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.exporting.ExportSettings;
import dev.mcoo.time.ReplayLog;
import imgui.moulberry90.ImGui;
import java.util.WeakHashMap;

/** Bind the choice to the submitted settings so a queued export cannot inherit the next job's curve. */
public final class LogExport {
    private static final WeakHashMap<ExportSettings,Integer> jobs=new WeakHashMap<>();
    private static volatile int selected=-1;
    private LogExport(){}
    public static void draw(){
        var curves=ReplayLog.CURVES;
        if(ImGui.beginCombo("另存 Log MOV",selected<0?"关闭":curves.get(selected))){
            if(ImGui.selectable("关闭",selected<0))selected=-1;
            for(int i=0;i<curves.size();i++)if(ImGui.selectable(curves.get(i)+"##omtLog"+i,i==selected))selected=i;
            ImGui.endCombo();
        }
        if(selected>=0){
            ImGui.textWrapped("One Mcoo · ProRes 422 HQ 10-bit · 另存到导出目录，保留镜前滤镜，跳过胶片显影和摄影配方。");
            ImGui.textWrapped("无镜头轨道时直接录制原生相机的线性画面。需 FFmpeg、兼容的 Iris 光影、透视投影及不透明背景。");
            ImGui.textWrapped("Premiere Pro 转码低分辨率素材时，请核对输出 YCbCr 矩阵和音频位深。OMT 原片使用 BT.709 矩阵。");
            if(!ReplayLog.available())ImGui.textColored(1f,.6f,.2f,1f,"当前光影无可用线性输入，无法另存 Log");
        }
    }
    public static void remember(ExportSettings settings){bind(settings,selected);}
    public static synchronized void bind(ExportSettings settings,int index){
        if(settings!=null && index>=0)jobs.put(settings,index);
    }
    public static synchronized boolean begin(ExportSettings settings){
        Integer choice=jobs.remove(settings);if(choice==null)return false;
        var path=settings.output();String name=path.getFileName().toString();
        int extension=name.lastIndexOf('.');
        var base=settings.container().isImageSequence()?path.resolve("OneMcoo"):path.resolveSibling(extension>0?name.substring(0,extension):name);
        if(settings.projection()!=ExportProjection.PERSPECTIVE || settings.transparent()){
            ReplayLog.unavailable("仅支持不透明透视画面");return false;
        }
        ReplayLog.start(base,choice,settings.resolutionX(),settings.resolutionY(),settings.framerate());return true;
    }
}
