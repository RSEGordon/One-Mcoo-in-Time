package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import static org.lwjgl.glfw.GLFW.*;
import dev.mcoo.time.Viewfinder.Setting;
import static dev.mcoo.time.CameraSession.*;

/** Input priority: modal editing, active capture, body-specific controls, then shared bindings. */
final class CameraInput {
    private final Viewfinder v;
    private final Minecraft minecraft=Minecraft.getInstance();
    private int pressedTrigger=-1;
    private int heldConfirm=-1;
    private final java.util.BitSet heldPanels=new java.util.BitSet();
    CameraInput(Viewfinder view){v=view;}
    void reset(){pressedTrigger=heldConfirm=-1;heldPanels.clear();}
    private void finishSignature(boolean save){
        if(save){v.kit.signature=v.signing.strip();v.kit.save();}
        v.signing=null;v.overlay.invalidate();
    }
    boolean mouseScrolled(double x, double y, double dx, double dy) {
        if(v.signing!=null || v.folders.open || dy==0)return true;
        if(v.colorPanel.open){v.colorPanel.step(v,dy>0?-1:1);return true;}
        if(v.flash.open){v.overlay.flashClick(v,x,y,dy>0?1:-1,false);return true;}
        if(v.filters.open){v.overlay.filterClick(v,x,y,dy>0?1:-1,false);return true;}
        if(v.handMeter.open){v.handMeter.step(dy>0?1:-1);v.overlay.invalidate();return true;}
        if(v.picker!=null){v.pickStep(dy>0?-1:1);return true;}
        if(v.capture.drive()!=null || v.countdown!=0) return true;
        if(v.actionLive()){v.zoom(dy);return true;}
        if(v.album.open) {v.album.key(dy>0?GLFW_KEY_LEFT:GLFW_KEY_RIGHT);v.overlay.invalidate();return true;}
        if(v.settings.open) {v.overlay.scrollMenu(v,x,y,dy>0?-1:1);return true;}
        if (v.equipment.open) {if(dy!=0)v.equipment.scroll(v,v.overlay.hit(v,x,y),dy);return true;}
        if (v.help) return true;
        int hit = v.overlay.hit(v, x, y);
        int d = (int) Math.signum(dy);
        if(hit==FinderDisplay.DIAL) v.cycleDial(d);
        else if (hit==FinderDisplay.AF) v.session.af.cycle(d);
        else if (v.menu || hit >= 0) {
            if(hit<0)return true;
            v.selected = hit;
            if(!v.menu && hit==Setting.ISO.ordinal()){
                int i=Math.clamp((v.session.ae.autoIso?0:v.session.sensitivity+1)+d,0,Exposure.ISOS.length);
                v.session.ae.autoIso=i==0;if(i>0)v.session.sensitivity=i-1;v.overlay.invalidate();return true;
            }
            v.quickAdjust(d);
        } else if (v.middle) {
            v.mount.playing = 0;
            v.mount.dolly(d);
        } else if (v.kit.body==CameraKit.Body.INSTANT)return true;
        else if ((v.session.af.manual() || v.session.af.mode==Focus.Mode.DMF) && !minecraft.hasControlDown()){
            v.cine.cancel();
            v.session.af.ring(dy*(minecraft.hasShiftDown()?.15:1));
        }
        else v.zoom(dy*(minecraft.hasShiftDown()?.12:1));
        return true;
    }
    boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if(v.signing!=null){
            if(e.button()==GLFW_MOUSE_BUTTON_LEFT || e.button()==GLFW_MOUSE_BUTTON_RIGHT)finishSignature(e.button()==GLFW_MOUSE_BUTTON_LEFT);
            return true;
        }
        if(v.capture.exposing())return true;
        if(v.folders.open || v.colorPanel.open){v.overlay.panelClick(v,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(v.flash.open){v.overlay.flashClick(v,e.x(),e.y(),0,e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(v.filters.open){v.overlay.filterClick(v,e.x(),e.y(),0,e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(v.handMeter.open){v.overlay.meterClick(v,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if(v.picker!=null){
            int index=v.overlay.pickHit(v,e.x(),e.y());
            if(e.button()==GLFW_MOUSE_BUTTON_LEFT && index>=v.picker.min() && index<=v.picker.max()) {v.draft=index;v.acceptPick();}
            else v.picker=null;
            v.overlay.invalidate();return true;
        }
        if(v.album.open) {if(e.button()==0 || e.button()==1)v.overlay.albumClick(v,e.x(),e.y(),e.button()==1,twice);return true;}
        if(v.capture.drive()!=null || v.countdown!=0) return true;
        if(v.settings.open) {v.overlay.clickMenu(v,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        if (v.help) {v.overlay.hubClick(v,e.x(),e.y(),e.button()==GLFW_MOUSE_BUTTON_RIGHT);return true;}
        int hit = v.overlay.hit(v, e.x(), e.y());
        if (v.equipment.open) { v.equipment.choose(v,hit); return true; }
        if(hit==FinderDisplay.PLAY){v.playback();return true;}
        if(hit==FinderDisplay.FILTER){v.filters.show(v);return true;}
        if(hit==FinderDisplay.FLASH){v.flash.show(v);return true;}
        if(hit==FinderDisplay.SHORTCUTS){v.guide.show(v);return true;}
        if(v.menu && e.button()==GLFW_MOUSE_BUTTON_RIGHT){v.menu=false;v.overlay.invalidate();return true;}
        if (hit >= 0) {
            v.selected = hit;
            if(v.menu && v.page==0){v.openPick();return true;}
            if(!v.menu && v.kit.digital() && (hit==Setting.LOOK.ordinal() || hit==Setting.WB.ordinal())){
                v.colorPanel.show(v,hit==Setting.WB.ordinal());return true;
            }
            int delta=e.button()==GLFW_MOUSE_BUTTON_RIGHT?-1:1;
            v.quickAdjust(delta);
        } else if(hit==FinderDisplay.MENU) {
            if(v.capture.recordingLabel()==null) v.settings.show(v);
        } else if(hit==FinderDisplay.METER) {
            v.showMeter();
        } else if(hit==FinderDisplay.DIAL) {
            v.cycleDial(e.button()==GLFW_MOUSE_BUTTON_RIGHT?-1:1);
        } else if (hit == FinderDisplay.AF) v.openMenu(3);
        else if(hit==FinderDisplay.WIND){if(v.kit.remaining()==0)v.openMenu(0);else wind();}
        else if(hit==FinderDisplay.LOUPE)v.toggleLoupe();
        else if(hit==FinderDisplay.FINDER)v.cycleScreen(1);
        else if(hit==FinderDisplay.PORTRAIT)v.flipFraming();
        else if (hit == FinderDisplay.BAG) v.bag();
        else if (hit == FinderDisplay.LENS) v.openMenu(1);
        else if (hit == FinderDisplay.GLASS) v.openMenu(2);
        else if (hit == FinderDisplay.FN) v.openMenu(0);
        else if (hit == FinderDisplay.DISP) v.display = (v.display+1)%4;
        else if (hit == FinderDisplay.HELP) v.help = true;
        else if (v.menu) v.menu = false;
        else if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE) v.middle = true;
        else if (e.button() == GLFW_MOUSE_BUTTON_LEFT && v.kit.body==CameraKit.Body.DIGITAL) {
            v.touching=true;
            v.touchLeft=v.session.af.origin(v.session.af.x);
            v.touchBottom=v.session.af.origin(v.session.af.y);
            v.touch(e.x(),e.y());
        }
        return true;
    }
    boolean mouseReleased(MouseButtonEvent e) {
        if(v.album.open)v.album.release();
        v.equipment.rotating=false;
        if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE) v.middle = false;
        if (e.button() == GLFW_MOUSE_BUTTON_LEFT) v.touching=false;
        return true;
    }
    boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if(v.album.open){if(e.button()==GLFW_MOUSE_BUTTON_LEFT)v.overlay.albumDrag(v,dx,dy);return true;}
        if(v.signing!=null || v.folders.open || v.colorPanel.open)return true;
        if(v.equipment.open && v.equipment.rotating){v.equipment.rotate(dx/v.width);v.overlay.invalidate();return true;}
        if(v.capture.drive()!=null && (v.capture.tiles()!=null || v.capture.drive().stack!=TimedDrive.Stack.OFF))return true;
        if (v.menu || v.help || v.equipment.open || v.settings.open || v.album.open || v.handMeter.open || v.filters.open || v.flash.open) return true;
        if (e.button() == GLFW_MOUSE_BUTTON_LEFT) { if(v.touching) v.touch(e.x(),e.y()); return true; }
        v.mount.playing = 0;
        float scale = v.verticalFov()/v.height;
        if (e.button() == GLFW_MOUSE_BUTTON_RIGHT){
            float base=minecraft.gameRenderer.mainCamera().xRot();
            v.mount.rotate(dx,dy,scale,base);
        }
        if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE && v.middle)
            v.mount.translate(dx,dy);
        return true;
    }
    boolean keyReleased(KeyEvent event) {
        if(event.key()>=0)heldPanels.clear(event.key());
        if(event.key()==heldConfirm)heldConfirm=-1;
        if(event.key()==GLFW_KEY_Q && v.mount.rolling>0 || event.key()==GLFW_KEY_E && v.mount.rolling<0){v.mount.rolling=0;return true;}
        v.action.release(event.key());
        if(event.key()==pressedTrigger) {
            pressedTrigger=-1;
            if(v.capture.drive()!=null && (v.capture.drive().duration<0 || v.capture.drive().mode==TimedDrive.Mode.BURST)) v.capture.stopDrive(true);
            return true;
        }
        return false;
    }
    boolean charTyped(net.minecraft.client.input.CharacterEvent event){
        if(v.folders.open){if(!Character.isISOControl(event.codepoint()))v.folders.type(event.codepointAsString());v.overlay.invalidate();return true;}
        if(v.signing!=null){
            if(!Character.isISOControl(event.codepoint()) && v.signing.codePointCount(0,v.signing.length())<18)v.signing+=event.codepointAsString();
            v.overlay.invalidate();return true;
        }
        if(v.album.open && v.album.typing()){v.album.type(event.codepoint());v.overlay.invalidate();return true;}
        return false;
    }
    boolean handleKey(KeyEvent event) {
        int code=event.key();
        if(code==GLFW_KEY_TAB || v.film() && (code==GLFW_KEY_J || code==GLFW_KEY_U)){
            if(heldPanels.get(code))return true;
            heldPanels.set(code);
        }
        // A repeat after closing a panel must not reach the shutter or movement controls.
        boolean confirm=event.key()==GLFW_KEY_SPACE || event.key()==GLFW_KEY_ENTER ||
                v.album.open && (event.key()==GLFW_KEY_DELETE || event.key()==GLFW_KEY_TAB);
        if(confirm && heldConfirm==event.key())return true;
        if(handleModal(event)){
            if(confirm)heldConfirm=event.key();
            return true;
        }
        if(handleCapture(event))return true;
        if (v.equipment.open) { v.equipment.key(v,event.key()); return true; }
        if (v.help) {boolean directory=v.hub;v.help=v.hub=false;if(!directory || event.key()==GLFW_KEY_ESCAPE || event.key()==GLFW_KEY_SLASH)return true;}
        if((event.modifiers()&GLFW_MOD_CONTROL)!=0 && event.key()==GLFW_KEY_O){v.menu=false;v.folders.show(v);return true;}
        if((event.modifiers()&GLFW_MOD_SHIFT)!=0 && event.key()==GLFW_KEY_O && v.kit.body!=CameraKit.Body.INSTANT){v.menu=false;v.filters.stars(v);return true;}
        if(event.key()==GLFW_KEY_F5 && v.kit.digital()){v.menu=false;v.colorPanel.show(v,false);return true;}
        if(event.key()==GLFW_KEY_F10 && v.kit.body!=CameraKit.Body.INSTANT){v.menu=false;v.filters.show(v);return true;}
        if(event.key()==GLFW_KEY_F4){v.flash.show(v);return true;}
        if(!v.kit.digital() && handleAnalog(event))return true;
        if(v.menu)return handleQuickPage(event);
        int key=v.kit.digital()?v.controls.mapped(event.key()):event.key();
        if(v.kit.action() && handleAction(event,key))return true;
        return handleShooting(event,key);
    }

    private boolean handleModal(KeyEvent event){
        if(v.album.signing() && event.key()==GLFW_KEY_V && (event.modifiers()&GLFW_MOD_CONTROL)!=0){
            v.album.pasteSignature(minecraft.keyboardHandler.getClipboard());v.overlay.invalidate();return true;
        }
        if(v.folders.open){v.folders.key(event.key(),(event.modifiers()&GLFW_MOD_CONTROL)!=0);v.overlay.invalidate();return true;}
        if(v.colorPanel.open){v.colorPanel.key(v,event.key());return true;}
        if(!v.album.typing() && v.signing==null && (event.modifiers()&GLFW_MOD_CONTROL)!=0){
            switch(event.key()){
                case GLFW_KEY_EQUAL,GLFW_KEY_KP_ADD -> {v.scaleUi(1);return true;}
                case GLFW_KEY_MINUS,GLFW_KEY_KP_SUBTRACT -> {v.scaleUi(-1);return true;}
                case GLFW_KEY_0,GLFW_KEY_KP_0 -> {v.scaleUi(0);return true;}
            }
        }
        if(v.flash.open){
            if(event.key()==GLFW_KEY_B){v.flash.open=false;v.equipment.show(Equipment.FLASH);}
            else v.flash.key(event.key());
            v.overlay.invalidate();return true;
        }
        if(v.filters.open){v.filters.key(v,event.key());return true;}
        if(v.handMeter.open){v.handMeter.key(event.key());v.overlay.invalidate();return true;}
        if(v.picker!=null){
            switch(event.key()){
                case GLFW_KEY_UP,GLFW_KEY_LEFT -> v.pickStep(-1);
                case GLFW_KEY_DOWN,GLFW_KEY_RIGHT -> v.pickStep(1);
                case GLFW_KEY_PAGE_UP -> v.pickStep(-10);
                case GLFW_KEY_PAGE_DOWN -> v.pickStep(10);
                case GLFW_KEY_HOME -> v.draft=v.picker.min();
                case GLFW_KEY_END -> v.draft=v.picker.max();
                case GLFW_KEY_ENTER,GLFW_KEY_SPACE -> v.acceptPick();
                case GLFW_KEY_ESCAPE,GLFW_KEY_BACKSPACE,GLFW_KEY_X -> v.picker=null;
            }
            v.overlay.invalidate();return true;
        }
        if(v.signing!=null){
            if(event.key()==GLFW_KEY_ESCAPE || event.key()==GLFW_KEY_ENTER){finishSignature(event.key()==GLFW_KEY_ENTER);return true;}
            else if(event.key()==GLFW_KEY_BACKSPACE && !v.signing.isEmpty())v.signing=v.signing.substring(0,v.signing.offsetByCodePoints(v.signing.length(),-1));
            v.overlay.invalidate();return true;
        }
        if(v.capture.exposing() && event.key()!=GLFW_KEY_ESCAPE)return true;
        if(v.actionLive() && v.action.press(event))return true;
        if(v.album.open) {v.album.key(event.key());v.overlay.invalidate();return true;}
        if(v.settings.open) {v.settings.key(v.kit.digital() && v.kit.layout==CameraKit.Layout.NIKON && event.key()==GLFW_KEY_I?GLFW_KEY_X:event.key());return true;}
        if(v.hub && v.guide.handle(v,event.key()))return true;
        if(v.hub && (event.key()==GLFW_KEY_LEFT_SHIFT || event.key()==GLFW_KEY_RIGHT_SHIFT || event.key()==GLFW_KEY_LEFT_CONTROL || event.key()==GLFW_KEY_RIGHT_CONTROL))return true;
        return false;
    }

    private boolean handleCapture(KeyEvent event){
        if(event.key()==GLFW_KEY_SPACE || event.key()==GLFW_KEY_V || event.key()==GLFW_KEY_ENTER && !v.menu) {
            if(pressedTrigger==event.key()) return true;
            pressedTrigger=event.key();
        }
        if(v.capture.drive()!=null || v.countdown!=0) {
            switch(event.key()) {
                case GLFW_KEY_ESCAPE, GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_V -> {
                    v.countdown=0;v.mechanism.cancelLift();v.delayedMovie=false;
                    if(v.capture.drive()!=null) v.capture.stopDrive(event.key()!=GLFW_KEY_ESCAPE);
                }
                case GLFW_KEY_H -> v.display=v.display==3?0:3;
                case GLFW_KEY_P -> { if(v.mount.ready() && v.capture.tiles()==null && (v.capture.drive()==null || v.capture.drive().stack==TimedDrive.Stack.OFF)) v.mount.playing=v.mount.playing==0?System.nanoTime():0; }
            }
            return true;
        }
        return false;
    }

    private boolean handleAnalog(KeyEvent event){
        switch(event.key()){
            case GLFW_KEY_D,GLFW_KEY_H -> {v.display=v.display==0?2:0;v.overlay.invalidate();return true;}
            case GLFW_KEY_J -> {v.showMeter();return true;}
            case GLFW_KEY_U -> {if(v.film() && v.kit.filmAutoMeter)v.session.ae.lock(v.meter());else v.showMeter();v.overlay.invalidate();return true;}
            case GLFW_KEY_Z -> {v.toggleLoupe();return true;}
            case GLFW_KEY_K -> {if(v.slr()){v.stopDown=!v.stopDown;v.overlay.invalidate();}return true;}
            case GLFW_KEY_N,GLFW_KEY_G -> {return true;}
            case GLFW_KEY_COMMA,GLFW_KEY_PERIOD,GLFW_KEY_O,GLFW_KEY_L -> {if(!v.film())return true;}
            case GLFW_KEY_R -> {v.mount.resetPosition();v.session.af.center();v.overlay.invalidate();return true;}
            case GLFW_KEY_1,GLFW_KEY_2,GLFW_KEY_P,GLFW_KEY_F9 -> {return true;}
        }
        switch(event.key()) {
            case GLFW_KEY_I,GLFW_KEY_W -> {if(v.film())v.cycleScreen(event.key()==GLFW_KEY_I?1:-1);return true;}
            case GLFW_KEY_MINUS,GLFW_KEY_EQUAL -> {if(v.kit.body==CameraKit.Body.FILM && !v.menu)v.adjust(Setting.SHUTTER,event.key()==GLFW_KEY_MINUS?-1:1);return true;}
            case GLFW_KEY_X, GLFW_KEY_F -> {v.bag();v.equipment.show(v.kit.body==CameraKit.Body.FILM?2:5);return true;}
            case GLFW_KEY_Y -> {if(v.kit.body==CameraKit.Body.FILM)v.filmGate(Math.floorMod(v.kit.gate.ordinal()+((event.modifiers()&GLFW_MOD_SHIFT)!=0?-1:1),Gate.values().length));return true;}
            case GLFW_KEY_V -> {
                if(wind()){
                    v.notify("已上弦");
                } else if(v.kit.body==CameraKit.Body.FILM)v.notify(v.kit.remaining()==0?"请换卷":Capture.busy()?"正在曝光或写入":"无需过片");
                return true;
            }
            case GLFW_KEY_C -> {return true;}
            case GLFW_KEY_M,GLFW_KEY_A -> {if(v.kit.body==CameraKit.Body.INSTANT)return true;}
        }
        return false;
    }

    private boolean handleQuickPage(KeyEvent event){
        int cells=v.page==0?12:10, columns=cells/2;
        if(v.page==0 && (event.modifiers()&GLFW_MOD_SHIFT)!=0) {
            if(event.key()==GLFW_KEY_LEFT || event.key()==GLFW_KEY_RIGHT){v.controls.edit(v,event.key()==GLFW_KEY_LEFT?-1:1);return true;}
            if(event.key()==GLFW_KEY_R){v.controls.reset(v);return true;}
        }
        switch (event.key()) {
            case GLFW_KEY_LEFT -> v.selected = Math.floorMod(v.selected-1,cells);
            case GLFW_KEY_RIGHT -> v.selected = (v.selected+1)%cells;
            case GLFW_KEY_UP, GLFW_KEY_DOWN -> v.selected = (v.selected+columns)%cells;
            case GLFW_KEY_ENTER, GLFW_KEY_RIGHT_BRACKET, GLFW_KEY_LEFT_BRACKET -> {
                if(v.page==0 && event.key()==GLFW_KEY_ENTER){v.openPick();return true;}
                int d=event.key()==GLFW_KEY_LEFT_BRACKET?-1:1;
                v.quickAdjust(d);
            }
            case GLFW_KEY_SPACE -> v.shutterButton();
            case GLFW_KEY_V -> {v.menu=false; v.videoButton();}
            case GLFW_KEY_TAB -> {if(v.capture.recordingLabel()==null) v.settings.show(v);}
            case GLFW_KEY_L, GLFW_KEY_X, GLFW_KEY_O, GLFW_KEY_J -> {
                int next=event.key()==GLFW_KEY_L?1:event.key()==GLFW_KEY_O?2:event.key()==GLFW_KEY_J?3:0;
                if(v.page==next) v.menu=false; else v.openMenu(next);
            }
            case GLFW_KEY_R -> {
                if(v.page==1) { v.session.optics=new Optics(); v.fitLens(); v.openMenu(1); }
                if(v.page==2) { v.session.optics.automatic=true; v.session.optics.profile(v.kit.lens,v.kit.body==CameraKit.Body.INSTANT); v.overlay.invalidate(); }
                if(v.page==3) { v.session.af=new Focus();v.session.af.minimum=v.session.optics.minimum(); v.overlay.invalidate(); }
            }
            case GLFW_KEY_ESCAPE -> v.menu = false;
        }
        return true;
    }

    private boolean handleAction(KeyEvent event,int key){
        switch(key){
            case GLFW_KEY_J,GLFW_KEY_N,GLFW_KEY_COMMA,GLFW_KEY_PERIOD,GLFW_KEY_Z -> {v.notify("运动相机固定泛焦 · 滚轮变焦 · P 切机位");return true;}
            case GLFW_KEY_L,GLFW_KEY_O -> {v.filters.show(v);return true;}
            case GLFW_KEY_H -> {v.actionRig.horizon=!v.actionRig.horizon;v.notify(v.actionRig.horizon?"地平线锁定":"地平线自由");return true;}
            case GLFW_KEY_G -> {v.actionRig.field=(v.actionRig.field+1)%3;v.notify(ActionRig.FIELD[v.actionRig.field]);return true;}
            case GLFW_KEY_K -> {v.session.timing.stabilization=(v.session.timing.stabilization+1)%3;v.notify("防抖 · "+ActionRig.STEADY[v.session.timing.stabilization]);return true;}
            case GLFW_KEY_P -> {v.actionRig.cycle((event.modifiers()&GLFW_MOD_SHIFT)!=0?-1:1);v.notify(v.actionRig.label());return true;}
            case GLFW_KEY_R -> {v.actionRig.horizon=false;v.actionRig.field=0;v.actionRig.select(0);v.actionRig.reset();}
        }
        return false;
    }

    private boolean handleShooting(KeyEvent event,int key){
        if(v.tiltLens() && key>=GLFW_KEY_RIGHT && key<=GLFW_KEY_UP) {
            int dx=key==GLFW_KEY_RIGHT?1:key==GLFW_KEY_LEFT?-1:0,dy=key==GLFW_KEY_UP?1:key==GLFW_KEY_DOWN?-1:0;
            boolean shift=(event.modifiers()&GLFW_MOD_SHIFT)!=0,ctrl=(event.modifiers()&GLFW_MOD_CONTROL)!=0;
            if(v.kit.lens==LensSpec.TILT50 && ctrl && dx!=0)v.session.optics.rotateTilt(dx);
            else if(v.kit.lens==LensSpec.TILT50 && !shift){}
            else v.session.optics.move(dx,dy,shift);
            v.notify(v.kit.lens==LensSpec.TILT50?v.session.optics.tiltOnlyMovements():v.session.optics.movements());v.overlay.invalidate();return true;
        }
        switch (key) {
            case GLFW_KEY_ESCAPE -> { if (v.countdown != 0) v.countdown = 0; else v.onClose(); }
            case GLFW_KEY_B -> v.bag();
            case GLFW_KEY_3,GLFW_KEY_4,GLFW_KEY_5 -> v.memory(event.key()-GLFW_KEY_3+1,(event.modifiers()&GLFW_MOD_CONTROL)!=0);
            case GLFW_KEY_BACKSPACE -> v.playback();
            case GLFW_KEY_Y -> v.cycleDial(1);
            case GLFW_KEY_J -> v.openMenu(3);
            case GLFW_KEY_N -> v.session.af.cycle(1);
            case GLFW_KEY_K -> {
                if((event.modifiers()&GLFW_MOD_SHIFT)!=0){v.focusBand=!v.focusBand;v.notify(v.focusBand?"绿色 · 可接受景深":"景深预览关闭");}
                else {v.focusBand=false;v.session.af.peaking=!v.session.af.peaking;}
            }
            case GLFW_KEY_Z -> v.session.af.zoom=(v.session.af.zoom+1)%3;
            case GLFW_KEY_HOME -> {
                if((event.modifiers()&GLFW_MOD_SHIFT)!=0){v.mount.zeroRoll();v.notify("横滚已归零");}
                else {v.session.af.center();if(v.tiltLens())v.session.optics.shiftX=v.session.optics.shiftY=v.session.optics.tiltX=v.session.optics.tiltY=v.session.optics.tiltRotation=0;}
            }
            case GLFW_KEY_COMMA, GLFW_KEY_PERIOD -> v.session.af.ring((event.key()==GLFW_KEY_COMMA?-1:1)*.15);
            case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> v.shutterButton();
            case GLFW_KEY_D -> { v.display = (v.display+1)%4; if(v.display==3) v.session.af.zoom=0; }
            case GLFW_KEY_X -> v.openMenu(0);
            case GLFW_KEY_L -> v.openMenu(1);
            case GLFW_KEY_O -> v.openMenu(2);
            case GLFW_KEY_SLASH -> {if(v.capture.recordingLabel()==null)v.guide.show(v);}
            case GLFW_KEY_M -> v.adjust(Setting.MODE, 1);
            case GLFW_KEY_U -> {if(v.kit.digital()){v.session.ae.lock(v.meter());v.overlay.invalidate();}}
            case GLFW_KEY_GRAVE_ACCENT -> {if(v.kit.digital()){v.session.ae.zebra=v.session.ae.zebra==0?6:0;v.overlay.invalidate();}}
            case GLFW_KEY_I -> {if(v.kit.layout==CameraKit.Layout.NIKON && event.key()==GLFW_KEY_I) v.openMenu(0); else v.adjust(Setting.ISO,1);}
            case GLFW_KEY_W -> {if((event.modifiers()&GLFW_MOD_SHIFT)!=0)v.greyCard();else v.adjust(Setting.WB,1);}
            case GLFW_KEY_F7 -> {if(v.kit.digital()){v.session.ae.monitor=(v.session.ae.monitor+1)%Exposure.MONITORS.length;v.notify(Exposure.MONITORS[v.session.ae.monitor]);}}
            case GLFW_KEY_T -> v.adjust(Setting.DRIVE, 1);
            case GLFW_KEY_Q, GLFW_KEY_E -> {
                v.mount.rolling=event.key()==GLFW_KEY_Q?1:-1;
                v.mount.roll(v.mount.rolling*((event.modifiers()&GLFW_MOD_SHIFT)!=0?.1f:1f));v.mount.rollTime=System.nanoTime()+230_000_000L;
            }
            case GLFW_KEY_F9 -> v.flipFraming();
            case GLFW_KEY_1 -> { v.mount.saveStart(); v.notify("A   已保存起始机位"); }
            case GLFW_KEY_2 -> { v.mount.saveEnd(); v.notify("B   已保存结束机位"); }
            case GLFW_KEY_P -> {
                if (!v.mount.ready()) v.notify("先用 1 和 2 保存两个机位");
                else v.mount.playing = v.mount.playing == 0 ? System.nanoTime() : 0;
            }
            case GLFW_KEY_LEFT_BRACKET -> v.adjust(Setting.EV,-1);
            case GLFW_KEY_RIGHT_BRACKET -> v.adjust(Setting.EV,1);
            case GLFW_KEY_A -> v.adjust(Setting.APERTURE,(event.modifiers()&GLFW_MOD_SHIFT)!=0?-1:1);
            case GLFW_KEY_F -> v.adjust(Setting.FORMAT,1);
            case GLFW_KEY_C -> v.adjust(Setting.LOOK,1);
            case GLFW_KEY_V -> v.videoButton();
            case GLFW_KEY_G -> v.session.grid = !v.session.grid;
            case GLFW_KEY_H -> { v.display = v.display == 3 ? 0 : 3; v.session.af.zoom=0; }
            case GLFW_KEY_R -> {v.mount.resetPosition();v.session.resetShooting();v.focusBand=false;v.countdown=0;v.overlay.invalidate();}
            case GLFW_KEY_TAB -> {if(v.capture.recordingLabel()==null) v.settings.show(v);}
            default -> { return false; }
        }
        return true;
    }
    private boolean wind(){
        if(!v.kit.needsWind() || Capture.busy() || v.mechanism.black(System.nanoTime()))return false;
        v.kit.wind();v.mechanism.wind();return true;
    }
}
