package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;

public final class Viewfinder extends Screen {
    private static final int GOLD = 0xffffd283, WHITE = 0xfff5f5f5;
    private static final int[] LENSES = {14, 18, 24, 28, 35, 50, 70, 85, 105, 135, 200, 300, 400, 600};
    private static final float[] STOPS = {0, 1.2f, 1.8f, 2.8f, 4, 5.6f, 8, 11, 16, 22};
    private static final String[] LOOKS = {"Standard", "Chrome", "Cinema", "Mono"};
    private static final String[] FORMATS = {"PNG", "EXR + PNG", "DNG + PNG", "DNG + EXR + PNG"};
    private int lens = 1, stop, format;
    private boolean grid = true, hidden;
    int roll, thirds, look;
    float focusX = .5f, focusY = .5f;
    final PhotoPass pass = new PhotoPass();

    Viewfinder() {
        super(Component.literal("One Mcoo in Time"));
        if (Capture.supportsHdr()) format = Capture.Format.DNG.ordinal();
    }

    public static Viewfinder active() {
        var mc = Minecraft.getInstance();
        return mc != null && mc.gui != null && mc.gui.screen() instanceof Viewfinder view ? view : null;
    }

    @Override protected void init() { Capture.connectClair(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {}
    @Override public void tick() {
        Capture.expire();
        if (minecraft.player == null) onClose();
    }
    @Override public void removed() {
        Capture.closeCamera();
        pass.close();
        super.removed();
    }

    int mm() { return LENSES[lens]; }
    public void preview(net.irisshaders.iris.targets.RenderTargets targets) {
        if (look != 0 || thirds != 0 || stop != 0) pass.render(this, targets);
    }
    float aperture() { return STOPS[stop]; }
    public float rollRadians() { return (float) Math.toRadians(roll); }
    public float verticalFov() {
        var window = minecraft.getWindow();
        double aspect = (double) Math.max(1, window.getWidth()) / Math.max(1, window.getHeight());
        return (float) Math.toDegrees(2 * Math.atan(18 / (aspect * mm())));
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        lens = Math.clamp(lens + (int) Math.signum(dy), 0, LENSES.length - 1);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            focusX = (float) event.x() / width;
            focusY = 1 - (float) event.y() / height;
            if (stop == 0) stop = 3;
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == GLFW_MOUSE_BUTTON_RIGHT && minecraft.player != null) {
            double speed = verticalFov() / (height * .15);
            minecraft.player.turn(dx * speed, dy * speed);
        }
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> Capture.request(Capture.Format.values()[format]);
            case GLFW_KEY_Q -> roll = Math.max(-180, roll - 1);
            case GLFW_KEY_E -> roll = Math.min(180, roll + 1);
            case GLFW_KEY_LEFT_BRACKET -> thirds = Math.max(-12, thirds - 1);
            case GLFW_KEY_RIGHT_BRACKET -> thirds = Math.min(12, thirds + 1);
            case GLFW_KEY_A -> stop = (stop + 1) % STOPS.length;
            case GLFW_KEY_F -> format = (format + 1) % FORMATS.length;
            case GLFW_KEY_C -> look = (look + 1) % LOOKS.length;
            case GLFW_KEY_V -> Capture.toggleRecording();
            case GLFW_KEY_G -> grid = !grid;
            case GLFW_KEY_H -> hidden = !hidden;
            case GLFW_KEY_R -> { roll = thirds = stop = look = 0; lens = 1; focusX = focusY = .5f; }
            case GLFW_KEY_TAB -> minecraft.setScreenAndShow(new CameraScreen());
            default -> { return super.keyPressed(event); }
        }
        return true;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (hidden) return;
        if (grid) for (int i = 1; i <= 2; i++) {
            int x = width * i / 3, y = height * i / 3;
            g.fill(x, 0, x + 1, height, 0x44ffffff);
            g.fill(0, y, width, y + 1, 0x44ffffff);
        }
        int cx = Math.round(focusX * width), cy = Math.round((1 - focusY) * height);
        for (int i : new int[]{-1, 1}) for (int j : new int[]{-1, 1}) {
            int x = cx + i * 9, y = cy + j * 7;
            g.fill(x, y, x - 4 * i, y + 1, GOLD);
            g.fill(x, y, x + 1, y - 4 * j, GOLD);
        }
        g.fill(0, 0, width, 17, 0xaa0c1017);
        g.fill(0, height - 42, width, height, 0xbb0c1017);
        String rec = Capture.recordingLabel();
        g.text(font, rec == null ? "ONE MCOO IN TIME" : rec, 6, 5, rec == null ? GOLD : 0xffff6655);
        String file = "F  /  " + FORMATS[format];
        g.text(font, file, width - font.width(file) - 6, 5, WHITE);
        String lensInfo = String.format(Locale.ROOT, "%dmm   %s   EV %+.1f   %d°   %s", mm(),
                stop == 0 ? "DOF OFF" : "F" + aperture(), thirds / 3f, roll, LOOKS[look]);
        g.centeredText(font, lensInfo, width / 2, height - 37, GOLD);
        g.centeredText(font, "滚轮变焦  右拖取景  左键对焦  A 光圈  Q/E 横滚  [ ] 曝光", width / 2, height - 25, WHITE);
        g.centeredText(font, "C 风格  G 网格  H 隐藏  R 重置  V 录制  空格拍摄", width / 2, height - 13, WHITE);
        if (!Capture.status.startsWith("照片保存至")) g.centeredText(font, Capture.status, width / 2, 22, WHITE);
    }
}
