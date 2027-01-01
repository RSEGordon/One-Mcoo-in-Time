package dev.mcoo.time;

import dev.hiore.components.scene.SceneModel;
import dev.hiore.theme.SizeToken;
import dev.hiore.theme.Space;
import dev.mcoo.time.FilterTray.Control;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.awt.Point;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;

/** The mod hub has a separate camera surface. It shares the normal finder and capture pipeline. */
final class PhoneCameraScreen extends CameraScreen {
    enum Mode {
        NIGHT("夜景"), ACTION("闪拍"), PORTRAIT("人像"), PHOTO("拍照"), MOVIE("录像"), PRO("专业"), MORE("更多");
        final String title;
        Mode(String title) { this.title = title; }
    }
    enum Filter {
        LOOK("风格"), GLASS("镜前"), ND("减光"), RECIPE("配方"), LUT("LUT");
        final String title;
        Filter(String title) { this.title = title; }
    }
    private static final List<Filter> DIGITAL_FILTERS = List.of(Filter.LOOK, Filter.GLASS, Filter.ND, Filter.RECIPE);
    private static final List<Filter> WITH_LUT = List.of(Filter.values());
    private static final List<Filter> FILM_FILTERS = List.of(Filter.GLASS, Filter.ND);
    private static final int[][] ASPECTS = {{2, 7}, {3, 3}, {4, 8}, {0, 0}};
    private static final List<Capture.Format> PRINTS = List.of(Capture.Format.PNG, Capture.Format.JPEG, Capture.Format.TIFF);
    private static final List<Capture.Format> HDR = List.of(Capture.Format.PNG, Capture.Format.JPEG, Capture.Format.TIFF,
            Capture.Format.DNG, Capture.Format.BAYER, Capture.Format.EXR, Capture.Format.BOTH);
    private static final int[] DELAYS = {0, 3, 10};
    private final PhoneDisplay display = new PhoneDisplay();
    private PhoneLayout layout;
    private final int originalAspect;
    private CameraType originalCamera;
    private CameraRig.Pose rearPose;
    private float rearZoom;
    private boolean swipingSettings;
    private double swipeStart;
    private String previousStatus = Capture.status;
    private Runnable restorePreset;
    private int timerIndex, zoomSlot = -1, modeSlot = -1;
    int ratioChoice;
    private double dragFrom, startZoom;
    private boolean rotating, sliding;
    private long deadline;
    final int[] stops;
    Mode mode = Mode.PHOTO;
    boolean grid, moreOpen, ratioOpen, confirmPro, filtersOpen;
    int filterTab;
    long focusUntil, releaseUntil, zoomUntil, transition;
    int previousMode;

    PhoneCameraScreen(Viewfinder finder) {
        super(finder);
        originalAspect = finder.session.timing.aspect;
        ratioChoice = finder.kit.ui.get("phoneRatio", 0, 0, ASPECTS.length - 1);
        grid = !finder.kit.ui.flag("phoneGridOff");
        var lens = finder.kit.lens;
        stops = finder.kit.body == CameraKit.Body.INSTANT ? new int[]{65} : PhoneLayout.stops(lens.min, lens.max);
        if (finder.kit.digital()) finder.session.focal = finder.session.zoomTarget = Math.clamp(PhoneLayout.NORMAL, lens.min, lens.max);
    }

    @Override SceneModel scene(SizeToken canvas, boolean hdr) {
        // HiOre owns only the cross-mod drawer. It must stay above the camera and consume modal input.
        return new SceneModel(canvas, SizeToken.HUB_DRAWER_HEIGHT, CameraPanel.THEME, Space.NONE, Space.NONE, List.of());
    }

    @Override protected void init() {
        super.init();
        if (originalCamera == null) {
            originalCamera = minecraft.options.getCameraType();
            if (canFlip() && originalCamera == CameraType.THIRD_PERSON_FRONT) beginSelfie();
        }
        rotating = sliding = swipingSettings = false;
        zoomSlot = modeSlot = -1;
        applyRatio();
        display.refreshAlbum(finder.kit.body);
    }

    private void applyRatio() {
        if (!finder.kit.digital() || mode == Mode.MOVIE) return;
        var win = minecraft.getWindow();
        boolean wide = win.getWidth() >= win.getHeight();
        finder.session.timing.aspect = ASPECTS[ratioChoice][wide ? 0 : 1];
        var af = finder.session.af;
        if (!finder.inFrame(af.x, af.y)) af.center();
    }

    PhoneLayout layout() {
        var win = minecraft.getWindow();
        int w = Math.max(1, win.getWidth()), h = Math.max(1, win.getHeight());
        double r = finder.cropRatio();
        if (layout == null || layout.width != w || layout.height != h || layout.ratio != r)
            layout = new PhoneLayout(w, h, r);
        return layout;
    }

    @Override public void extractBackground(GuiGraphicsExtractor gui, int mx, int my, float dt) {}

    @Override public void extractRenderState(GuiGraphicsExtractor gui, int mx, int my, float dt) {
        display.draw(gui, this, pixel(mx, my));
        super.extractRenderState(gui, mx, my, dt);
    }

    @Override public void tick() {
        super.tick();
        if (minecraft.gui.screen() != this) return;
        if (deadline != 0 && System.nanoTime() >= deadline) {
            deadline = 0;
            release();
        }
        if (!Capture.status.equals(previousStatus)) {
            previousStatus = Capture.status;
            if (previousStatus.startsWith("已保存")) {
                display.refreshAlbum(finder.kit.body);
                finder.notify("已保存");
            } else if (!previousStatus.startsWith("正在") && !finder.capture.filming()) finder.notify(previousStatus);
        }
    }

    int timer() { return DELAYS[timerIndex]; }
    int remaining(long now) { return (int)Math.ceil(Math.max(0, deadline - now) / 1e9); }
    boolean available(Mode next) {
        return finder.kit.digital() || next == Mode.PHOTO || next == Mode.PRO || next == Mode.MORE;
    }
    @Override boolean busy() { return super.busy() || finder.capture.filming() || deadline != 0; }
    @Override void enter() { if (!busy()) super.enter(); }

    @Override void shoot() {
        if (finder.capture.filming()) { finder.capture.toggleRecording(); return; }
        if (deadline != 0) { deadline = 0; return; }
        if (busy()) return;
        moreOpen = filtersOpen = false;
        if (mode == Mode.MOVIE) { finder.capture.toggleRecording(); return; }
        if (developing()) { finder.notify(InstantPrint.waiting() ? "相纸显影中" : "闪光灯充电中"); return; }
        if (timer() != 0 && !finder.kit.needsWind() && finder.kit.remaining() != 0)
            deadline = System.nanoTime() + timer() * 1_000_000_000L;
        else release();
    }

    private void release() {
        boolean wind = finder.kit.needsWind();
        super.shoot();
        if (!wind && finder.capture.busy()) releaseUntil = System.nanoTime() + 130_000_000L;
    }

    private void restorePhoto() {
        if (restorePreset != null) {
            restorePreset.run();
            restorePreset = null;
        }
        finder.session.timing.aspect = originalAspect;
    }

    private void select(Mode next) {
        if (busy() || !available(next)) return;
        filtersOpen = false;
        if (next == Mode.PRO) {
            rotating = sliding = swipingSettings = false;
            modeSlot = zoomSlot = -1;
            confirmPro = true;
            return;
        }
        if (next == Mode.MORE) { settings(!moreOpen); return; }
        moreOpen = false;
        if (next == mode) return;
        if (rearPose != null) {
            float frontZoom = finder.session.zoomTarget;
            finder.session.zoomTarget = rearZoom;
            changeMode(next);
            rearZoom = finder.session.zoomTarget;
            finder.session.zoomTarget = frontZoom;
        } else changeMode(next);
    }

    private void changeMode(Mode next) {
        restorePhoto();
        previousMode = mode.ordinal();
        transition = System.nanoTime();
        mode = next;
        if (finder.kit.digital()) finder.setDial(next == Mode.MOVIE ? CameraMenu.Dial.MOVIE : CameraMenu.Dial.PHOTO);
        applyRatio();
        if (next != Mode.NIGHT && next != Mode.ACTION && next != Mode.PORTRAIT) return;
        var s = finder.session;
        var ae = s.ae;
        var oldMode = ae.mode;
        int meter = finder.kit.meter;
        boolean auto = ae.autoIso, locked = ae.locked;
        int speed = s.speed, stop = s.stop, look = s.look;
        float mm = s.zoomTarget;
        restorePreset = () -> {
            if (finder.kit.meter != meter) finder.meterMode(meter);
            ae.mode = oldMode;
            ae.autoIso = auto;
            ae.locked = locked;
            s.speed = speed;
            s.stop = stop;
            s.look = look;
            s.zoomTarget = mm;
        };
        ae.locked = false;
        ae.autoIso = true;
        if (meter == 3) finder.meterMode(0);
        if (next == Mode.PORTRAIT) {
            ae.mode = Exposure.Mode.A;
            s.stop = 0;
            s.look = 4;
            s.zoomTarget = Math.clamp(48, finder.kit.lens.min, finder.kit.lens.max);
        } else {
            ae.mode = Exposure.Mode.S;
            s.speed = Arrays.binarySearch(CameraSession.SPEEDS, next == Mode.NIGHT ? 30 : 1000);
        }
    }

    String format() { return output == Capture.Format.BOTH ? "DNG + EXR" : output.label.replace("+PNG", ""); }
    String ratioLabel(int i) {
        return i == 3 ? "全屏" : TimedDrive.ASPECTS[ASPECTS[i][layout().landscape ? 0 : 1]].replace("竖 ", "");
    }
    boolean selectedRatio(int i) { return ratioChoice == i; }
    boolean canSetRatio() { return finder.kit.digital() && mode != Mode.MOVIE; }
    boolean canFlip() {
        return !finder.kit.action() && minecraft.player != null && !minecraft.player.isSpectator();
    }
    boolean showTool(int i) {
        return switch (i) {
            case 0 -> finder.flash.available(finder) && !(finder.kit.body == CameraKit.Body.INSTANT && finder.kit.ui.flag("paperAutoFlash"));
            case 1 -> mode != Mode.MOVIE;
            case 2 -> finder.kit.digital() || finder.film();
            default -> false;
        };
    }
    boolean flashOn() {
        return finder.flash.available(finder) && (finder.kit.body == CameraKit.Body.INSTANT &&
                finder.kit.ui.flag("paperAutoFlash") ? finder.shutter() < 60 : finder.flash.enabled);
    }
    private void tool(int i) {
        if (busy() || !showTool(i)) return;
        switch (i) {
            case 0 -> finder.flash.quickToggle();
            case 1 -> {
                timerIndex = (timerIndex + 1) % DELAYS.length;
                finder.notify(timer() == 0 ? "定时拍摄已关闭" : timer() + " 秒定时拍摄");
            }
            case 2 -> toggleFilters();
        }
    }

    List<Filter> filterTabs() {
        if (finder.film()) return FILM_FILTERS;
        var o = finder.session.optics;
        return o.hasLuts() || o.lut != null ? WITH_LUT : DIGITAL_FILTERS;
    }

    Filter filter() { return filterTabs().get(filterTab); }

    boolean filtered(Filter tab) {
        var s = finder.session;
        return switch (tab) {
            case LOOK -> s.look != 0;
            case GLASS -> s.optics.diffuser != 0;
            case ND -> s.timing.nd != 0;
            case RECIPE -> !s.recipe.equals(Recipe.PRESETS[0]);
            case LUT -> s.optics.lut != null && s.optics.mix > 0;
        };
    }

    boolean filtered() {
        for (var tab : filterTabs()) if (filtered(tab)) return true;
        return false;
    }

    private void toggleFilters() {
        filtersOpen = !filtersOpen;
        if (!filtersOpen) return;
        settings(false);
        swipingSettings = false;
        finder.noticeUntil = 0;
        if (finder.kit.digital()) {
            try { finder.session.optics.scan(); }
            catch (IOException ex) { finder.notify("无法读取 LUT 目录"); }
        }
        if (filterTab >= filterTabs().size()) filterTab = 0;
    }

    private void resetFilters() {
        finder.filters.reset(finder);
        if (finder.kit.digital()) finder.session.look = 0;
        if (filterTab >= filterTabs().size()) filterTab = 0;
    }

    String filterValue() {
        var s = finder.session;
        return switch (filter()) {
            case LOOK -> CameraSession.LOOKS[s.look];
            case GLASS -> s.optics.filterName();
            case ND -> TimedDrive.ndLabel(s.timing.nd);
            case RECIPE -> s.recipe.name();
            case LUT -> s.optics.lut == null ? "关闭" : s.optics.value(Optics.Control.FILTER.ordinal(), finder);
        };
    }

    String filterDetail() {
        var o = finder.session.optics;
        if (filter() == Filter.GLASS && o.diffuser != 0) return o.filterSpec();
        if (filter() == Filter.LUT && o.lut != null)
            return o.mix * 10 + "%" + (finder.session.ae.monitorLut ? " · 仅监看" : "");
        return null;
    }

    String adjacentFilter(int dir) {
        return switch (filter()) {
            case LOOK -> CameraSession.LOOKS[Math.floorMod(finder.session.look + dir, CameraSession.LOOKS.length)];
            case RECIPE -> FilterTray.nextRecipe(finder, dir).name();
            default -> null;
        };
    }

    boolean canAdjust(int dir, boolean detail) {
        var o = finder.session.optics;
        if (filter() == Filter.ND)
            return dir < 0 ? finder.session.timing.nd > 0 : finder.session.timing.nd < (finder.film() ? 16 : TimedDrive.AUTO_ND);
        if (!detail) return true;
        if (filter() == Filter.GLASS) return dir < 0 ? o.grade > 0 : o.grade < (o.diffuser == 3 ? 2 : 3);
        return dir < 0 ? o.mix > 0 : o.mix < 10;
    }

    private void adjustFilter(int delta, boolean detail) {
        if (!canAdjust(delta, detail)) return;
        var s = finder.session;
        var o = s.optics;
        switch (filter()) {
            case LOOK -> s.look = Math.floorMod(s.look + delta, CameraSession.LOOKS.length);
            case GLASS -> finder.filters.adjust(finder, detail ? Control.GRADE : Control.GLASS, delta);
            case ND -> finder.filters.adjust(finder, Control.ND, delta);
            case RECIPE -> finder.filters.adjust(finder, Control.RECIPE, delta);
            case LUT -> {
                if (!detail && !o.hasLuts()) {
                    o.removeLut();
                    filterTab = 0;
                    return;
                }
                String error = finder.filters.adjust(finder, detail ? Control.MIX : Control.LUT, delta);
                if (error != null && !error.isEmpty()) finder.notify(error);
            }
        }
    }

    private void filterClick(Point p) {
        var l = layout();
        if (l.near(p, l.filterAction(true), 50)) { filtersOpen = false; return; }
        if (l.near(p, l.filterAction(false), 50)) { resetFilters(); return; }
        int n = filterTabs().size();
        for (int i = 0; i < n; i++) {
            Point tab = l.filterTab(i, n);
            if (Math.abs(p.y - tab.y) < 40 * l.scale && Math.abs(p.x - tab.x) < 247. / n * l.scale) {
                filterTab = i;
                return;
            }
        }
        for (int dir : new int[]{-1, 1}) {
            if (l.near(p, l.filterNext(dir), 44)) { adjustFilter(dir, false); return; }
            Point side = l.filterDetail(dir);
            if (Math.abs(side.x - p.x) < 65 * l.scale && Math.abs(side.y - p.y) < 38 * l.scale) {
                if (filterDetail() != null) adjustFilter(dir, true);
                else if (adjacentFilter(dir) != null) adjustFilter(dir, false);
                return;
            }
        }
    }

    private void option(int i) {
        if (busy()) return;
        moreOpen = i < 3;
        switch (i) {
            case 0 -> { grid = !grid; finder.kit.ui.put("phoneGridOff", !grid); }
            case 1 -> {
                if (canSetRatio()) {
                    moreOpen = false;
                    ratioOpen = true;
                } else enter();
            }
            case 2 -> {
                if (!canSetRatio()) { album(); return; }
                var choices = Capture.supportsHdr() ? HDR : PRINTS;
                output = choices.get((choices.indexOf(output) + 1) % choices.size());
            }
            case 3 -> equipment();
            case 4 -> monitor();
            case 5 -> folders();
            case 6 -> switchMod();
            case 7 -> modHub();
            case 8 -> onClose();
        }
    }
    private void beginSelfie() {
        // The front camera points at eye height. Tilt slightly down to leave room for the shoulders.
        var s = finder.session;
        rearZoom = s.zoomTarget;
        if (finder.kit.digital()) s.focal = s.zoomTarget = Math.clamp(48, finder.kit.lens.min, finder.kit.lens.max);
        float tilt = Math.min(5f, 240f / finder.mm());
        rearPose = finder.mount.swapPose(new CameraRig.Pose(0, tilt, 0, 0, 0, 0));
        s.af.center();
    }

    private void endSelfie() {
        finder.mount.swapPose(rearPose);
        rearPose = null;
        finder.session.focal = finder.session.zoomTarget = rearZoom;
        finder.session.af.center();
    }

    private void flip() {
        if (busy() || !canFlip()) return;
        if (rearPose == null) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            beginSelfie();
        } else {
            endSelfie();
            minecraft.options.setCameraType(originalCamera == CameraType.THIRD_PERSON_FRONT
                    ? CameraType.FIRST_PERSON : originalCamera);
        }
        rotating = false;
        focusUntil = zoomUntil = 0;
    }

    private void openProfessional() {
        if (busy()) return;
        confirmPro = false;
        // Restore the photo bank even when the prompt was opened from idle video.
        if (mode == Mode.MOVIE) select(Mode.PHOTO);
        enter();
    }

    private Point pixel(double x, double y) {
        var l = layout();
        return new Point((int)Math.round(x * l.width / width), (int)Math.round(y * l.height / height));
    }

    @Override public boolean keyPressed(KeyEvent key) {
        if (switching()) return super.keyPressed(key);
        if (confirmPro) {
            if (key.key() == GLFW_KEY_ESCAPE) confirmPro = false;
            else if (key.key() == GLFW_KEY_ENTER || key.key() == GLFW_KEY_KP_ENTER) openProfessional();
            return true;
        }
        if (ratioOpen || moreOpen) {
            if (key.key() == GLFW_KEY_ESCAPE) { ratioOpen = moreOpen = false; }
            return true;
        }
        if (filtersOpen) {
            switch (key.key()) {
                case GLFW_KEY_ESCAPE, GLFW_KEY_F10, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> filtersOpen = false;
                case GLFW_KEY_SPACE -> shoot();
                case GLFW_KEY_R -> resetFilters();
                case GLFW_KEY_LEFT, GLFW_KEY_RIGHT -> adjustFilter(key.key() == GLFW_KEY_RIGHT ? 1 : -1,
                        (key.modifiers() & GLFW_MOD_SHIFT) != 0 && filterDetail() != null);
                case GLFW_KEY_UP, GLFW_KEY_DOWN -> filterTab = Math.floorMod(
                        filterTab + (key.key() == GLFW_KEY_UP ? -1 : 1), filterTabs().size());
            }
            return true;
        }
        if (key.key() == GLFW_KEY_F10) { tool(2); return true; }
        if (key.key() == GLFW_KEY_ESCAPE) {
            if (deadline != 0) deadline = 0;
            else if (finder.capture.filming()) shoot();
            else if (!finder.capture.busy()) onClose();
            return true;
        }
        return super.keyPressed(key);
    }

    private void settings(boolean open) {
        if (busy()) return;
        rotating = sliding = false;
        modeSlot = zoomSlot = -1;
        moreOpen = open;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (switching()) return false;
        Point p = pixel(e.x(), e.y());
        var l = layout();
        if (confirmPro) {
            if (e.button() == GLFW_MOUSE_BUTTON_RIGHT) confirmPro = false;
            if (e.button() == GLFW_MOUSE_BUTTON_LEFT) {
                if (l.proHit(p, true)) openProfessional();
                else if (l.proHit(p, false)) confirmPro = false;
            }
            return true;
        }
        if (ratioOpen) {
            if (e.button() == GLFW_MOUSE_BUTTON_LEFT) {
                for (int i = 0; i < ASPECTS.length; i++) if (l.ratioHit(p, i)) {
                    ratioChoice = i;
                    finder.kit.ui.put("phoneRatio", i);
                    applyRatio();
                    break;
                }
            }
            ratioOpen = false;
            return true;
        }
        if (e.button() == GLFW_MOUSE_BUTTON_RIGHT) {
            if (filtersOpen) { filtersOpen = false; return true; }
            if (moreOpen) { moreOpen = false; return true; }
            rotating = l.preview(p) && !finder.kit.action();
            return rotating;
        }
        if (e.button() != GLFW_MOUSE_BUTTON_LEFT) return false;
        if (filtersOpen) {
            if (l.shutterHit(p)) shoot();
            else if (l.inFilter(p)) filterClick(p);
            else filtersOpen = false;
            return true;
        }
        if (l.moreHit(p) && !busy()) {
            swipeStart = l.along(p);
            swipingSettings = true;
            return true;
        }
        if (moreOpen) {
            for (int i = 0; i < 9; i++) {
                Point item = l.item(i);
                if (Math.abs(p.x - item.x) < (l.item(1).x - l.item(0).x) * .5 &&
                        Math.abs(p.y - item.y) < (l.item(3).y - l.item(0).y) * .5) {
                    option(i);
                    return true;
                }
            }
            moreOpen = false;
            return true;
        }
        if (l.shutterHit(p)) { shoot(); return true; }
        if (busy() && !l.preview(p)) return true;
        if (l.near(p, l.album(), 61)) { album(); return true; }
        if (canFlip() && l.near(p, l.flip(), 61)) { flip(); return true; }
        for (int i = 0; i < 3; i++)
            if (showTool(i) && l.near(p, l.tool(i), 54)) { tool(i); return true; }
        if (!busy() && Math.abs(l.along(p) - l.along(l.mode(0))) < 47) {
            int target = mode.ordinal() + (int)Math.round(l.across(p) / 118);
            if (target >= 0 && target < Mode.values().length) {
                modeSlot = target;
                dragFrom = l.across(p);
            }
            return true;
        }
        zoomSlot = l.zoomHit(p, stops.length);
        if (zoomSlot >= 0) {
            startZoom = finder.session.zoomTarget;
            dragFrom = l.across(p);
            sliding = false;
            return true;
        }
        if (l.preview(p) && finder.kit.body == CameraKit.Body.DIGITAL) {
            var uv = l.sensor(p);
            var af = finder.session.af;
            af.touch((float)uv.x, (float)uv.y);
            focusUntil = System.nanoTime() + 1_300_000_000L;
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (switching()) return false;
        if (moreOpen || ratioOpen || confirmPro || filtersOpen || swipingSettings) return true;
        var l = layout();
        if (rotating && e.button() == GLFW_MOUSE_BUTTON_RIGHT) {
            double factor = Math.min(1, l.width / (l.height * l.ratio)) * l.height / l.frame().height;
            return finder.mouseDragged(e, dx * factor, dy * factor);
        }
        if (e.button() != GLFW_MOUSE_BUTTON_LEFT) return false;
        if (zoomSlot >= 0) {
            double movement = l.across(pixel(e.x(), e.y())) - dragFrom;
            if (Math.abs(movement) > 4) sliding = true;
            if (sliding) {
                var lens = finder.kit.lens;
                finder.session.zoomTarget = (float)Math.clamp(startZoom * Math.exp(movement / 148), lens.min, lens.max);
                zoomUntil = System.nanoTime() + 750_000_000L;
            }
            return true;
        }
        return modeSlot >= 0;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (swipingSettings && e.button() == GLFW_MOUSE_BUTTON_LEFT) {
            swipingSettings = false;
            double travel = swipeStart - layout().along(pixel(e.x(), e.y()));
            if (Math.abs(travel) < 25) settings(!moreOpen);
            else settings(travel > 0);
            return true;
        }
        if (confirmPro || ratioOpen || moreOpen || filtersOpen) return true;
        if (e.button() == GLFW_MOUSE_BUTTON_RIGHT) {
            rotating = false;
            return true;
        }
        if (e.button() != GLFW_MOUSE_BUTTON_LEFT) return false;
        if (zoomSlot >= 0) {
            if (!sliding) finder.session.zoomTarget = stops[zoomSlot];
            zoomSlot = -1;
            sliding = false;
            return true;
        }
        if (modeSlot < 0) return false;
        double movement = layout().across(pixel(e.x(), e.y())) - dragFrom;
        int target = Math.abs(movement) < 38 ? modeSlot : mode.ordinal() - (int)Math.signum(movement);
        modeSlot = -1;
        if (target >= 0 && target < Mode.values().length) select(Mode.values()[target]);
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (switching()) return false;
        if (dy == 0 || moreOpen || ratioOpen || confirmPro || swipingSettings) return true;
        var l = layout();
        Point p = pixel(x, y);
        if (filtersOpen) {
            adjustFilter((int)Math.signum(dy), filterDetail() != null && l.inFilter(p)
                    && p.y > l.filterPoint(0, 0).y && Math.abs(p.x - l.filterPoint(0, 0).x) > 216 * l.scale);
            return true;
        }
        if (Math.abs(l.along(p) - l.along(l.mode(0))) < 47) {
            int target = mode.ordinal() + (int)Math.signum(dy);
            if (target >= 0 && target < Mode.values().length) select(Mode.values()[target]);
        } else if (l.preview(p) && stops.length > 1) {
            finder.zoom(dy);
            zoomUntil = System.nanoTime() + 750_000_000L;
        }
        return true;
    }

    @Override public void removed() {
        if (rearPose != null) endSelfie();
        if (originalCamera != null && minecraft.options.getCameraType() != originalCamera)
            minecraft.options.setCameraType(originalCamera);
        restorePhoto();
        display.close();
        super.removed();
    }
}
