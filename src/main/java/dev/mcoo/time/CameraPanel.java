package dev.mcoo.time;

import dev.hiore.components.*;
import dev.hiore.core.geom.Insets;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.*;

import java.util.EnumMap;
import java.util.List;

import static dev.hiore.layout.LayoutStyle.Align.CENTER;
import static dev.hiore.layout.LayoutStyle.Direction.*;
import static dev.hiore.layout.LayoutStyle.Justify.SPACE_BETWEEN;
import static dev.hiore.theme.ColorRole.*;
import static dev.hiore.theme.TypeRole.*;
import static dev.mcoo.time.CameraButton.Style.*;
import static dev.mcoo.time.Capture.Format.*;
import static dev.mcoo.time.Viewfinder.Setting.*;

/** A transparent live viewport and a compact, full-height camera inspector. */
final class CameraPanel {
    static final OreTheme THEME = OreTokens.SOFT.derive()
            .override(SURFACE_BASE, 0xF5151921).override(SURFACE_CARD, 0xEA161A22)
            .override(SURFACE_RAISED_DEFAULT, 0xFF292F3A).override(SURFACE_RAISED_HOVER, 0xFF384353)
            .override(SURFACE_RAISED_PRESSED, 0xFF1C232E).override(SURFACE_RAISED_DISABLED, 0xFF252B35)
            .override(SURFACE_SUNKEN, 0xFF0F131B).override(DIVIDER_LIGHT, 0xFF343B46)
            .override(TEXT_PRIMARY, 0xFFF9FAFD).override(TEXT_SECONDARY, 0xFFDAE1EA)
            .override(TEXT_MUTED, 0xFFA8B4C5).override(TEXT_DISABLED, 0xFF8C96A8)
            .override(ACCENT_DEFAULT, 0xFF88D8FF).override(ACCENT_HOVER, 0xFFA9E5FF)
            .override(ACCENT_PRESSED, 0xFF53B5ED).override(TEXT_ON_ACCENT, 0xFF0B2435)
            .override(SELECTION, 0xFF234357).override(ACCENT_HIGHLIGHT, 0xFF99DFFF)
            .override(ACCENT_HIGHLIGHT_PRESSED, 0xFF2A536B).override(FOCUS_RING, 0xFF98DEFE)
            .override(TOAST_SUCCESS_ACCENT, 0xFF6FE4B3).override(Radius.LG, 10)
            .override(BODY, new TypeStyle(10, 14, TEXT_PRIMARY))
            .override(LABEL, new TypeStyle(9, 12, TEXT_SECONDARY))
            .override(CAPTION, new TypeStyle(8, 11, TEXT_MUTED)).build();

    private static final int PANEL = 222, INNER = PANEL - 32;
    private static final int BAR = 44;
    private static final int HEIGHT = SizeToken.HUB_DRAWER_HEIGHT.value() - 2 * Space.MD.value() - BAR - Space.SM.value();
    private final CameraScreen screen;
    private final Viewfinder view;
    private final CameraKit kit;
    private final int canvas, width;
    private final boolean hdr;
    private final EnumMap<Capture.Format,CameraButton> formats = new EnumMap<>(Capture.Format.class);
    private final EnumMap<Exposure.Mode,CameraButton> modes = new EnumMap<>(Exposure.Mode.class);
    private final EnumMap<Viewfinder.Setting,OreLabel> readings = new EnumMap<>(Viewfinder.Setting.class);
    private OreBox preview;
    private OreLabel focal, modeName, note, status, source;
    private CameraButton shutter, switchMod, modHub;
    private ComponentContext ctx;
    private String previous = Capture.status;

    CameraPanel(CameraScreen screen, int canvas, boolean hdr) {
        this.screen = screen;
        this.canvas = canvas;
        this.width = canvas - 2 * Space.MD.value();
        this.hdr = hdr;
        view = screen.finder;
        kit = view.kit;
    }

    OreSurface header(ComponentContext context) {
        ctx = context;
        var bar = surface(SurfaceVariant.PANEL, width, BAR, 12, ROW);
        bar.style().alignItems(CENTER).gap(5);
        bar.addChild(new OreIcon(ctx, CameraHub.MARK, 23));
        bar.addChild(label("One Mcoo in Time", TITLE, 128));
        switchMod = nav(CameraButton.SWITCH, "切换模组", 70, screen::switchMod);
        modHub = nav(CameraButton.HUB, "模组中心", 70, screen::modHub);
        bar.addChild(switchMod);
        bar.addChild(modHub);
        bar.addChild(spacer());
        bar.addChild(rule(1, 16));
        bar.addChild(nav(CameraButton.BAG, "器材库", 68, screen::equipment));
        bar.addChild(nav(CameraButton.ALBUM, "相册", 58, screen::album));
        bar.addChild(nav(CameraButton.MONITOR, "影像监控台", 87, screen::monitor));
        bar.addChild(nav(CameraButton.FOLDER, "输出目录", 78, screen::folders));
        bar.addChild(rule(1, 16));
        bar.addChild(nav(CameraButton.CLOSE, "退出", 56, screen::onClose));
        return bar;
    }

    OreBox workspace(ComponentContext context) {
        int left = width - PANEL - 8;
        var row = box(ROW, width, HEIGHT, 8);
        var live = box(COLUMN, left, HEIGHT, 0);
        var clair = view.capture.clair;
        boolean showClair = hdr && clair.hasClair();
        var tag = surface(SurfaceVariant.CARD, showClair ? 216 : 144, 26, 8, ROW);
        tag.style().alignItems(CENTER).gap(6);
        tag.addChild(label("●", BODY, 10).setColorOverride(TOAST_SUCCESS_ACCENT));
        tag.addChild(label("实时取景", LABEL, 40));
        tag.addChild(rule(1, 10));
        var win = net.minecraft.client.Minecraft.getInstance().getWindow();
        tag.addChild(label(win.getWidth()+" × "+win.getHeight(), LABEL, 59));
        if (showClair) {
            tag.addChild(rule(1, 10));
            tag.addChild(label(clair.layered() ? "Clair HDR v2" : "Clair HDR v1", LABEL, 59));
        }
        live.addChild(tag);
        preview = box(COLUMN, left, HEIGHT - 26 - BAR, 0);
        live.addChild(preview);
        var tools = surface(SurfaceVariant.CARD, left, BAR, 10, ROW);
        tools.style().alignItems(CENTER).gap(6);
        boolean zoom = kit.body != CameraKit.Body.INSTANT && kit.lens.min != kit.lens.max;
        tools.addChild(label(kit.body == CameraKit.Body.INSTANT ? "固定泛焦" : kit.lens.name, BODY, 82));
        if (zoom) tools.addChild(nav(CameraButton.MINUS, "", 24, () -> view.zoom(-1)));
        focal = centered("", BODY, 49);
        tools.addChild(focal);
        if (zoom) tools.addChild(nav(CameraButton.PLUS, "", 24, () -> view.zoom(1)));
        tools.addChild(rule(1, 16));
        String hint = kit.action() ? "空格拍摄" : kit.body == CameraKit.Body.DIGITAL ? "点击对焦 · 右键拖动构图" : "右键拖动构图";
        status = new OreLabel(ctx, new LiteralText(hint), LABEL, LabelOverflow.WRAP, left - 338, 2, TextAlign.START);
        tools.addChild(status);
        tools.addChild(spacer());
        tools.addChild(nav(CameraButton.FINDER, "进入取景器", 87, screen::enter));
        live.addChild(tools);
        row.addChild(live);
        row.addChild(inspector());
        return row;
    }

    boolean overPreview(double x, double y) {
        // Same centered CONTAIN transform as the scene, in Minecraft GUI units.
        double scale = Math.min((double)screen.width / canvas, (double)screen.height / SizeToken.HUB_DRAWER_HEIGHT.value());
        return scale > 0 && preview.contains((float)((x - screen.width * .5) / scale + canvas * .5),
                (float)((y - screen.height * .5) / scale + SizeToken.HUB_DRAWER_HEIGHT.value() * .5));
    }

    private OreSurface inspector() {
        var panel = surface(SurfaceVariant.PANEL, PANEL, HEIGHT, 16, COLUMN);
        panel.style().justifyContent(SPACE_BETWEEN);
        var title = box(ROW, INNER, 20, 0);
        title.addChild(label("快速拍摄", TITLE, 102));
        title.addChild(right(kit.body.label, LABEL, INNER - 102));
        panel.addChild(title);

        var exposure = box(COLUMN, INNER, 44, 6);
        modeName = right("", LABEL, INNER - 72);
        exposure.addChild(heading("曝光模式", modeName));
        var choices = box(ROW, INNER, 24, 5);
        if (kit.body == CameraKit.Body.INSTANT || view.film() && !kit.filmAutoMeter) {
            choices.addChild(label(view.film() ? "手动测光" : "固定光圈 · 自动快门", LABEL, INNER));
        } else {
            var allowed = view.film() ? List.of(Exposure.Mode.A, Exposure.Mode.M) : List.of(Exposure.Mode.values());
            for (var mode : allowed) {
                var option = new CameraButton(ctx, OPTION, null, mode.name(), view.film() ? 92 : 34, 24,
                        () -> { view.mode(mode); refresh(); });
                modes.put(mode, option);
                choices.addChild(option);
            }
        }
        exposure.addChild(choices);
        panel.addChild(exposure);

        var dials = box(COLUMN, INNER, 114, 6);
        boolean instant = kit.body == CameraKit.Body.INSTANT;
        dials.addChild(dial(APERTURE, !view.fixedIris()));
        dials.addChild(dial(Viewfinder.Setting.SHUTTER, !instant));
        dials.addChild(dial(ISO, kit.digital()));
        dials.addChild(dial(EV, true));
        panel.addChild(dials);
        panel.addChild(rule(INNER, 1));
        panel.addChild(output());
        shutter = new CameraButton(ctx, CameraButton.Style.SHUTTER, CameraButton.CAMERA, "拍摄", INNER, 34, screen::shoot);
        panel.addChild(shutter);
        return panel;
    }

    private OreWidget dial(Viewfinder.Setting setting, boolean adjustable) {
        var row = new OreWidget(ctx) {
            @Override public boolean wheel(int delta) {
                if (!adjustable || delta == 0) return false;
                adjust(setting, Integer.signum(delta));
                return true;
            }
        };
        row.style().direction(ROW).alignItems(CENTER).width(INNER).height(24);
        row.addChild(label(setting.title, LABEL, INNER - 115));
        if (adjustable) row.addChild(nav(CameraButton.MINUS, "", 24, () -> adjust(setting, -1)));
        var value = centered("", BODY, adjustable ? 67 : 115);
        readings.put(setting, value);
        row.addChild(value);
        if (adjustable) row.addChild(nav(CameraButton.PLUS, "", 24, () -> adjust(setting, 1)));
        return row;
    }

    private void adjust(Viewfinder.Setting setting, int delta) {
        view.adjust(setting, delta);
        refresh();
    }

    private OreBox output() {
        var section = box(COLUMN, INNER, 90, 6);
        source = right("", LABEL, INNER - 72);
        section.addChild(heading(kit.digital() ? "照片格式" : view.film() ? "胶卷" : "相纸", source));
        if (kit.digital()) {
            var prints = box(ROW, INNER, 24, 5);
            for (var format : List.of(PNG, JPEG, TIFF)) prints.addChild(format(format, format.label, 60));
            section.addChild(prints);
            if (hdr) {
                var raw = box(ROW, INNER, 24, 4);
                raw.addChild(format(DNG, "DNG", 38));
                raw.addChild(format(BAYER, "Bayer", 43));
                raw.addChild(format(EXR, "EXR", 36));
                raw.addChild(format(BOTH, "DNG + EXR", 61));
                section.addChild(raw);
            }
        } else {
            section.addChild(label(kit.stock().name, HEADING, INNER));
            section.addChild(label(view.film() ? kit.gate.title : "正方形相纸", LABEL, INNER));
        }
        note = label("", CAPTION, INNER);
        section.addChild(note);
        if (kit.digital() && !hdr) section.addChild(label("RAW 和 EXR 需要兼容的 HDR 光影", CAPTION, INNER));
        return section;
    }

    private CameraButton format(Capture.Format format, String title, int width) {
        var button = new CameraButton(ctx, OPTION, null, title, width, 24, () -> { screen.output = format; refresh(); });
        formats.put(format, button);
        return button;
    }

    void refresh() {
        var mode = view.session.ae.mode;
        modes.forEach((key, button) -> button.selected = key == mode);
        formats.forEach((key, button) -> button.selected = key == screen.output);
        update(modeName, kit.body == CameraKit.Body.INSTANT ? "自动" : Exposure.NAMES[mode.ordinal()]);
        readings.forEach((setting, label) -> update(label, view.value(setting) + (setting == EV ? " EV" : "")));
        update(focal, view.focalLabel() + " mm");
        update(source, kit.digital() ? hdr ? Capture.profileId() : Capture.shaders() ? "Iris" : "OpenGL"
                : "剩余 " + kit.remaining() + " / " + kit.capacity() + " 张");
        update(note, !kit.digital() ? view.film() ? "整卷拍完后冲洗" : "拍摄后自动显影" : switch (screen.output) {
            case PNG -> "无损保存，适合直接分享";
            case JPEG -> "压缩保存，文件更小";
            case TIFF -> "保存为 TIFF 图像";
            default -> "同时保存 " + screen.output.label.replace("+", " + ");
        });
        boolean busy = screen.busy(), developing = screen.developing();
        switchMod.setEnabled(!busy);
        modHub.setEnabled(!busy);
        shutter.setEnabled(!busy && !developing);
        shutter.label(view.mechanism.winding(System.nanoTime()) ? "过片中…" : busy ? "处理中…"
                : developing ? "请稍候…" : kit.remaining() == 0 ? "打开器材库"
                : kit.needsWind() ? "过片上弦" : "拍摄");
        if (!previous.equals(Capture.status)) { previous = Capture.status; update(status, previous); }
    }

    private OreSurface surface(SurfaceVariant variant, int w, int h, int pad, LayoutStyle.Direction direction) {
        var surface = new OreSurface(ctx, variant);
        surface.style().direction(direction).width(w).height(h).gap(0)
                .padding(new Insets(direction == ROW ? 0 : pad, pad, direction == ROW ? 0 : pad, pad));
        return surface;
    }

    private OreBox box(LayoutStyle.Direction direction, int w, int h, int gap) {
        var box = new OreBox(ctx);
        box.style().direction(direction).width(w).height(h).gap(gap);
        if (direction == ROW) box.style().alignItems(CENTER);
        return box;
    }

    private OreBox spacer() {
        var space = new OreBox(ctx);
        space.style().width(0).flexGrow(1);
        return space;
    }

    private OreSurface rule(int w, int h) {
        return surface(SurfaceVariant.TOOLBAR, w, h, 0, ROW);
    }

    private OreBox heading(String text, OreLabel detail) {
        var row = box(ROW, INNER, 14, 0);
        row.addChild(label(text, BODY, 72));
        row.addChild(detail);
        return row;
    }

    private CameraButton nav(IconKey icon, String text, int width, Runnable action) {
        return new CameraButton(ctx, NAV, icon, text, width, 24, action);
    }

    private OreLabel label(String text, TypeRole role, int width) {
        return new OreLabel(ctx, new LiteralText(text), role, LabelOverflow.ELLIPSIS, width);
    }

    private OreLabel right(String text, TypeRole role, int width) {
        return new OreLabel(ctx, new LiteralText(text), role, LabelOverflow.ELLIPSIS, width, 1, TextAlign.END);
    }

    private OreLabel centered(String text, TypeRole role, int width) {
        return new OreLabel(ctx, new LiteralText(text), role, LabelOverflow.ELLIPSIS, width, 1, TextAlign.CENTER);
    }

    private static void update(OreLabel label, String text) {
        if (label.lines().size() != 1 || !label.lines().getFirst().equals(text)) label.setText(new LiteralText(text));
    }
}
