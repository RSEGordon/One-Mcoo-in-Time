package dev.mcoo.time.flashback;

import com.google.common.collect.MapMaker;
import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.configuration.FlashbackConfigV1;
import com.moulberry.flashback.exporting.ExportSettings;
import com.moulberry.flashback.state.EditorState;
import dev.mcoo.time.ReplayLog;
import dev.mcoo.time.ReplayStarTrails;
import dev.mcoo.time.ReplayStarTrails.Settings;
import imgui.moulberry90.ImGui;
import java.util.Map;

/** Each queued job gets its own immutable snapshot of the export controls. */
public final class LogExport {
    private record Options(int curve,Settings trails){}
    // Weak identity keys keep otherwise identical queued settings independent.
    private static final Map<ExportSettings,Options> jobs=new MapMaker().weakKeys().makeMap();
    private static volatile int selected=-1;
    private static volatile boolean trails;
    private static volatile Settings controls=Settings.DEFAULT;
    private LogExport(){}
    private static String unavailable(ExportProjection projection,boolean transparent,boolean sky){
        if(projection!=ExportProjection.PERSPECTIVE)return "请使用透视投影";
        if(transparent)return "请关闭透明背景";
        if(!sky)return "请开启天空渲染";
        if(!ReplayStarTrails.available())return "未检测到兼容的星点，请检查光影版本和星空设置";
        return null;
    }
    private static void drawTrails(EditorState state,FlashbackConfigV1 config){
        if(ImGui.checkbox("星轨延时##omtTrails",trails))trails=!trails;
        if(ImGui.isItemHovered())ImGui.setTooltip("星轨随导出进度增长。请用不透明透视画面，选择晴朗夜空。\n支持普通视频和图片序列，无需镜头轨道。另存 Log 还需要兼容的线性输入。");
        if(!trails)return;
        ImGui.sameLine();
        if(ImGui.button("星轨设置##omtOrbit"))ImGui.openPopup("omtOrbitSettings");
        var video=config.internalExport;
        var reason=unavailable(video.projection,video.transparentBackground,state.replayVisuals.renderSky);
        if(reason!=null){
            ImGui.sameLine();
            ImGui.textColored(1f,.6f,.2f,1f,reason);
        }
        if(!ImGui.beginPopup("omtOrbitSettings"))return;
        try{
            ImGui.textUnformatted("星轨延时");
            boolean world=controls.worldAxis();
            if(ImGui.radioButton("世界天轴",world))world=true;
            ImGui.sameLine();
            if(ImGui.radioButton("首帧选点",!world))world=false;
            float[] angle={controls.degrees()},x={controls.x()},y={controls.y()},soft={controls.softness()};
            float[] elevation={controls.elevation()};
            if(world){
                ImGui.textDisabled("天轴固定在正北方向，转动镜头不会改变天轴。");
                ImGui.textDisabled("正角度朝北逆时针、朝南顺时针。负角度反转。");
            }else{
                ImGui.textDisabled("每段按首帧选天轴，左上角为原点。");
                ImGui.textDisabled("选定后锁在世界中。负角度反转方向。");
            }
            ImGui.pushItemWidth(ImGui.getFontSize()*13f);
            ImGui.sliderFloat("旋转角度",angle,-90,90,"%+.1f°");
            if(world){
                ImGui.sliderFloat("北天极仰角",elevation,-90,90,"%+.1f°");
                if(ImGui.isItemHovered())ImGui.setTooltip("0° 在正北地平线上。默认 +40° 匹配 Unbound 默认日轨。\n负值让北天极落到地平线下，南天极升起。");
            }else{
                ImGui.sliderFloat("中心 X",x,0,100,"%.1f%%");
                ImGui.sliderFloat("中心 Y",y,0,100,"%.1f%%");
            }
            ImGui.sliderFloat("柔和度",soft,0,100,"%.0f%%");
            ImGui.popItemWidth();
            controls=new Settings(angle[0],x[0],y[0],soft[0],world,elevation[0]);
            if(ImGui.button("恢复默认"))controls=Settings.DEFAULT;
            ImGui.sameLine();
            if(ImGui.button("完成"))ImGui.closeCurrentPopup();
        }finally{ImGui.endPopup();}
    }
    public static void draw(EditorState state,FlashbackConfigV1 config){
        drawTrails(state,config);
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
    public static void remember(ExportSettings settings){bind(settings,selected,trails?controls:null);}
    public static void bind(ExportSettings settings,int index){bind(settings,index,null);}
    public static void bind(ExportSettings settings,int index,Settings orbit){
        if(settings==null)return;
        if(index<0 && orbit==null)jobs.remove(settings);
        else jobs.put(settings,new Options(index,orbit));
    }
    public static synchronized boolean begin(ExportSettings settings){
        var options=jobs.remove(settings);if(options==null)return false;
        if(settings.projection()!=ExportProjection.PERSPECTIVE || settings.transparent()){
            if(options.curve>=0)ReplayLog.unavailable("仅支持不透明透视画面");
            return false;
        }
        if(options.trails!=null){
            var reason=unavailable(settings.projection(),settings.transparent(),settings.editorState().replayVisuals.renderSky);
            if(reason==null)ReplayStarTrails.begin(options.trails);
            else org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("跳过星轨延时，{}",reason);
        }
        if(options.curve<0)return false;
        var path=settings.output();String name=path.getFileName().toString();
        int extension=name.lastIndexOf('.');
        var base=settings.container().isImageSequence()?path.resolve("OneMcoo"):path.resolveSibling(extension>0?name.substring(0,extension):name);
        ReplayLog.start(base,options.curve,settings.resolutionX(),settings.resolutionY(),settings.framerate());return true;
    }
}
