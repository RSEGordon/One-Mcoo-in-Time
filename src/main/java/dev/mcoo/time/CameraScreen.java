package dev.mcoo.time;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.adapter262.HiOreModHubScreen;
import dev.hiore.adapter262.OreFonts;
import dev.hiore.api.FitPolicy;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.OreModSwitcherDrawer;
import dev.hiore.components.scene.SceneModel;
import dev.hiore.theme.SizeToken;
import dev.hiore.theme.Space;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

import static org.lwjgl.glfw.GLFW.*;

public class CameraScreen extends Screen {
    public static final KeyMapping OPEN = new KeyMapping("key.one_mcoo_in_time.camera",
            InputConstants.Type.KEYSYM, GLFW_KEY_F8,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("one_mcoo_in_time", "camera")));
    public static final KeyMapping RECORD=new KeyMapping("key.one_mcoo_in_time.ride",InputConstants.Type.KEYSYM,GLFW_KEY_F6,OPEN.getCategory());
    public static final KeyMapping MONITOR=new KeyMapping("key.one_mcoo_in_time.monitor",InputConstants.Type.KEYSYM,GLFW_KEY_F7,OPEN.getCategory());

    final Viewfinder finder;
    Capture.Format output = Capture.Format.PNG;
    private HiOreHost host;
    private OreFonts.Snapshot previousFont;
    private CameraPanel panel;
    private boolean rotating;
    private long focusUntil;
    private boolean hdr;

    CameraScreen(Viewfinder finder) {
        super(Component.literal("One Mcoo in Time"));
        this.finder = finder;
    }

    @Override protected void init() {
        if (!finder.kit.phone) PhotoWriter.recoverRolls();
        finder.capture.clair.connect(finder.capture);
        // A hub launch can reach this screen before the finder has ever been displayed.
        finder.width = width;
        finder.height = height;
        if (previousFont == null) previousFont = OreFonts.snapshot();
        if (!OreFonts.isHdFontActive()) OreFonts.setBodyFamily(OreFonts.Family.HARMONY);
        mount();
    }

    private void mount() {
        if (host != null) host.unmount();
        hdr = finder.kit.digital() && Capture.supportsHdr();
        if (!hdr && output.hdr) output = Capture.Format.PNG;
        var canvas = width >= height * 2.05 ? SizeToken.HUB_ULTRAWIDE_WIDTH : SizeToken.HUB_DRAWER_WIDTH;
        host = HiOreHost.mount(this, scene(canvas, hdr).withTransparentRoot().withFit(FitPolicy.CONTAIN, Space.NONE));
        refresh();
    }

    SceneModel scene(SizeToken canvas, boolean hdr) {
        panel = new CameraPanel(this, canvas.value(), hdr);
        return new SceneModel(canvas, SizeToken.HUB_DRAWER_HEIGHT,
                CameraPanel.THEME, Space.MD, Space.SM, List.of(panel::header, panel::workspace));
    }

    private void refresh() { if (panel != null) panel.refresh(); }

    @Override public boolean isPauseScreen() { return false; }

    // The world is the preview. Avoid a blurred copy or a second camera render.
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (System.nanoTime() >= focusUntil) return;
        var af = finder.session.af;
        int x = Math.round(width * af.screen(af.x)), y = Math.round(height * (1 - af.screen(af.y)));
        int r = Math.max(6, height / 30);
        int color = switch (af.state) {
            case LOCK -> 0xff6fe4b3;
            case LOST -> 0xffffb443;
            default -> 0xfff9fafd;
        };
        g.outline(x-r-1, y-r-1, 2*r+2, 2*r+2, 0x80000000);
        g.outline(x-r, y-r, 2*r, 2*r, color);
    }

    @Override public void tick() {
        if (minecraft.player == null || minecraft.level == null) { onClose(); return; }
        finder.mechanism.tick();
        finder.capture.expire();
        if (hdr != (finder.kit.digital() && Capture.supportsHdr())) mount();
        refresh();
    }

    boolean busy() {
        long now = System.nanoTime();
        return Capture.busy() || LogRecorder.finishing || finder.mechanism.winding(now) || finder.mechanism.black(now);
    }

    boolean developing() {
        return finder.kit.body == CameraKit.Body.INSTANT &&
                (InstantPrint.waiting() || finder.flash.charging() && finder.flash.fires(finder));
    }

    void shoot() {
        if (busy() || developing()) return;
        if (finder.kit.remaining() == 0) { equipment(); return; }
        if (finder.kit.needsWind()) {
            finder.kit.wind();
            finder.mechanism.wind();
            Capture.status = "已过片上弦";
        } else if (finder.capture.request(output) && finder.film()) {
            finder.mechanism.release(finder.kit, finder.shutter());
        }
        refresh();
    }

    void switchMod() {
        if (busy()) return;
        rotating = false;
        host.openModSwitcher(CameraHub.ID);
    }

    void modHub() {
        if (!busy()) HiOreModHubScreen.open(null);
    }

    void enter() { if (!finder.capture.busy()) minecraft.gui.setScreen(finder); }
    void equipment() { if (!busy()) { finder.bag(); enter(); } }
    void album() { if (!busy()) { finder.playback(); enter(); } }
    void folders() { if (!busy()) { finder.folders.show(finder); enter(); } }
    void monitor() { if (!busy()) minecraft.gui.setScreen(new MediaConsole(null)); }

    boolean switching() {
        return host.scene().tree().overlayManager().top() instanceof OreModSwitcherDrawer drawer && drawer.isOpen();
    }

    @Override public boolean keyPressed(KeyEvent key) {
        // The camera's Keyboard mixin asks us first, before HiOre can consume modal keys.
        if (switching()) {
            if (key.key() == GLFW_KEY_ESCAPE) host.scene().tree().overlayManager().closeTop();
            return true;
        }
        if (key.key() == GLFW_KEY_ESCAPE) return super.keyPressed(key);
        if (OPEN.matches(key)) enter();
        else if (MONITOR.matches(key)) monitor();
        else if (key.key() == GLFW_KEY_O && (key.modifiers() & GLFW_MOD_CONTROL) != 0) folders();
        else if (key.key() == GLFW_KEY_BACKSPACE) album();
        else if (key.key() == GLFW_KEY_B) equipment();
        else if (key.key() == GLFW_KEY_V && finder.kit.needsWind()) shoot();
        else if (key.key() == GLFW_KEY_SPACE || key.key() == GLFW_KEY_ENTER) {
            // Keyboard navigation activates its focused control. A mouse click leaves Space on the shutter.
            if (host.scene().tree().focused() instanceof OreInteractive button && button.isFocusRingVisible())
                button.keyPressed(key.key(), key.modifiers());
            else shoot();
        } else return super.keyPressed(key);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (!panel.overPreview(event.x(), event.y())) return false;
        if (event.button() == GLFW_MOUSE_BUTTON_RIGHT && !finder.kit.action()) {
            rotating = true;
            return true;
        }
        if (event.button() != GLFW_MOUSE_BUTTON_LEFT || finder.kit.body != CameraKit.Body.DIGITAL) return false;
        var af = finder.session.af;
        finder.touchLeft = af.origin(af.x);
        finder.touchBottom = af.origin(af.y);
        finder.touch(event.x(), event.y());
        focusUntil = System.nanoTime() + 1_200_000_000L;
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!rotating || event.button() != GLFW_MOUSE_BUTTON_RIGHT) return false;
        return finder.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() != GLFW_MOUSE_BUTTON_RIGHT) return false;
        rotating = false;
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!panel.overPreview(x, y)) return false;
        finder.zoom(dy);
        return true;
    }

    @Override public void removed() {
        if (host != null) host.unmount();
        if (previousFont != null) {
            OreFonts.restore(previousFont);
            previousFont = null;
        }
        if (!finder.kit.phone && finder.kit.digital()) finder.session.store(finder.session.bank());
        finder.kit.save();
        finder.layers.close();
        finder.histogram.close();
        finder.pass.close();
        finder.capture.close();
        super.removed();
    }
}
