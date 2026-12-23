package dev.mcoo.time.flashback;

import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayLensNotes;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import java.util.Locale;

/** Read-only information about the virtual lens. Draws exclusively in Flashback's editor. */
final class LensGuide {
    private LensGuide(){}
    static void draw(McooCameraState s,boolean live){
        var reading=live?McooReplayState.reading():null;
        double f=reading==null?s.aperture():reading.aperture();
        float em=ImGui.getFontSize(), w=ImGui.getContentRegionAvailX();
        boolean compact=w<15*em;
        String focal=String.format(Locale.ROOT,compact?"%.1fmm  F%.2f":"%.1f mm   F%.2f",s.focalLength(),f);
        String stop=s.transmissionAt(f);
        String mechanism=s.blades()==0?"固定光圈":s.blades()+" 片叶片";
        String near=String.format(Locale.ROOT,compact?"最近 %.2f m":"最近对焦 %.2f m",s.minimumFocus());
        float x=ImGui.getCursorScreenPosX(),y=ImGui.getCursorScreenPosY();
        float lensSize=(compact?3.55f:5)*em, pad=.28f*em;
        float room=w-lensSize-2*pad;
        if(room>=Math.max(ImGui.calcTextSizeX(focal),ImGui.calcTextSizeX(near))){
            var dl=ImGui.getWindowDrawList();
            dl.addRectFilled(x,y,x+w,y+5*em,rgb(.075f,.09f,.115f),.35f*em);
            iris(dl,x+lensSize*.5f,y+2.5f*em,.41f*lensSize,s,f);
            float left=x+lensSize+pad;
            String full=focal+"   "+stop;
            dl.addText(left,y+.55f*em,rgb(1,.8f,.43f),ImGui.calcTextSizeX(full)<=room?full:focal);
            dl.addText(left,y+1.98f*em,rgb(.88f,.91f,.94f),mechanism);
            dl.addText(left,y+3.4f*em,rgb(.7f,.76f,.82f),near);
            ImGui.dummy(w,5*em);
            if(ImGui.isItemHovered())ImGui.setTooltip("光圈示意 · "+s.lensName()+"\n"+focal+"  "+stop);
        }else{
            ImGui.textWrapped(focal+"  "+stop+"\n"+mechanism+" · "+near);
        }
        if(ImGui.collapsingHeader("镜头介绍##omtGuide",ImGuiTreeNodeFlags.DefaultOpen)){
            ImGui.textWrapped(s.description());
            ImGui.textWrapped(ReplayLensNotes.forLens(s).replace(" mm","mm"));
        }
    }

    private static int rgb(float r,float g,float b){return ImGui.getColorU32(r,g,b,1);}
    private static void iris(ImDrawList dl,float x,float y,float r,McooCameraState s,double f){
        int black=rgb(.022f,.03f,.045f),steel=rgb(.31f,.36f,.42f),teal=rgb(.13f,.4f,.43f);
        dl.addCircleFilled(x,y,r,black,64);
        dl.addCircle(x,y,r,steel,64,1);
        dl.addCircle(x,y,r*.87f,rgb(.18f,.21f,.25f),64,r*.09f);
        dl.addCircleFilled(x,y,r*.76f,rgb(.11f,.16f,.21f),64);
        dl.addCircle(x,y,r*.75f,teal,64,1);
        int n=s.blades();
        float pupil=r*.68f*(float)Math.clamp(s.minAperture()/f,.08,1);
        float rx=pupil/s.squeeze();
        if(n>0){
            for(int i=0;i<n;i++){
                double a=2*Math.PI*i/n,b=2*Math.PI*(i+1)/n;
                float ax=x+rx*(float)Math.cos(a),ay=y+pupil*(float)Math.sin(a);
                float bx=x+rx*(float)Math.cos(b),by=y+pupil*(float)Math.sin(b);
                dl.addTriangleFilled(x,y,ax,ay,bx,by,black);
                dl.addLine(ax,ay,bx,by,teal,1);
                dl.addLine(ax,ay,x+r*.73f*(float)Math.cos(a-.48),y+r*.73f*(float)Math.sin(a-.48),steel,1);
            }
        }else{
            dl.addCircleFilled(x,y,pupil,black,48);
            if(s.lensId().equals("MIRROR"))dl.addCircleFilled(x,y,pupil*.52f,steel,32);
        }
        dl.addCircleFilled(x-r*.34f,y-r*.32f,r*.13f,ImGui.getColorU32(.57f,.85f,1,.36f),16);
        dl.addCircleFilled(x+r*.28f,y+r*.38f,r*.07f,ImGui.getColorU32(.78f,.64f,1,.45f),12);
        dl.addLine(x,y-r,x,y-r*.82f,rgb(1,.65f,.24f),r*.07f);
    }
}
