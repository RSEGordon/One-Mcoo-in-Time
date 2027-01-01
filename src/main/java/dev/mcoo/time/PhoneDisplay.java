package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.Objects;
import javax.imageio.ImageIO;

import static dev.mcoo.time.PhoneCameraScreen.Mode;

/** Transparent camera controls. Repaint only on a state change, independently of the world frame rate. */
final class PhoneDisplay {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(CameraHub.ID, "phone");
    private static final Color WHITE = new Color(247, 247, 247), RED = new Color(250, 45, 44),
            GOLD = new Color(255, 215, 91), GLASS = new Color(20, 20, 23, 116),
            TOOL = new Color(35, 35, 36, 216), EDGE = new Color(255, 255, 255, 47);
    private static final Font FONT = font();
    private static final BufferedImage LOGO = logo();
    private static final String VERSION = FabricLoader.getInstance().getModContainer(CameraHub.ID)
            .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
    private DynamicTexture texture;
    private BufferedImage pixels;
    private volatile BufferedImage thumb;
    private volatile int request;
    private Graphics2D g;
    private PhoneLayout l;
    private int hash;

    private static BufferedImage logo() {
        try (var in = PhoneDisplay.class.getResourceAsStream("/assets/one_mcoo_in_time/icon.png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException ignored) { return null; }
    }

    private static Font font() {
        try (var data = PhoneDisplay.class.getResourceAsStream("/assets/hiore/font/harmony_sans.ttf")) {
            if (data != null) {
                Font font = Font.createFont(Font.TRUETYPE_FONT, data);
                if (font.canDisplay('拍')) return font;
            }
        } catch (IOException | FontFormatException ignored) {}
        return new Font(Font.SANS_SERIF, Font.PLAIN, 24);
    }

    void refreshAlbum(CameraKit.Body body) {
        int id = ++request;
        var root = MediaFolders.media(body);
        Thread.startVirtualThread(() -> {
            try {
                var library = new Library(root);
                var index = AlbumIndex.scan(root, body, library, () -> id != request);
                if (index == null || id != request) return;
                var shots = index.shots().isEmpty() ? index.legacy() : index.shots();
                var image = shots.isEmpty() ? null : library.thumbnail(shots.getFirst());
                if (id == request) thumb = image;
            } catch (IOException | RuntimeException ignored) { /* Retain the album button if a file is unavailable. */ }
        });
    }

    void close() {
        request++;
        if (texture != null) Minecraft.getInstance().getTextureManager().release(ID);
        texture = null;
        pixels = thumb = null;
    }

    void draw(GuiGraphicsExtractor gui, PhoneCameraScreen s, Point mouse) {
        l = s.layout();
        var v = s.finder;
        long now = System.nanoTime();
        boolean focus = now < s.focusUntil, zoom = now < s.zoomUntil;
        String notice = now < v.noticeUntil ? v.notice : null;
        String rec = v.capture.recordingLabel();
        int timer = s.remaining(now);
        var af = v.session.af;
        var optics = v.session.optics;
        boolean filterHint = !s.filtersOpen && !s.moreOpen && !s.ratioOpen && !s.confirmPro && !s.switching()
                && s.showTool(2) && l.near(mouse, l.tool(2), 48);
        int transition = Math.clamp((int)((now - s.transition) / 10_000_000L), 0, 18);
        var image = thumb;
        int state = Objects.hash(l, image, s.mode, transition, s.confirmPro, s.ratioOpen, s.ratioChoice, s.canFlip(),
                s.moreOpen, s.aboutOpen, s.output, s.grid, s.flashOn(), s.timer(), timer, v.session.look, rec, notice,
                s.filtersOpen, s.filterTab, optics.diffuser, optics.grade, optics.mix, optics.lut,
                optics.hasLuts(), v.session.timing.nd, v.session.recipe, v.session.ae.monitorLut, filterHint,
                Math.round(v.session.zoomTarget * 10), zoom, focus,
                focus ? l.screen(af.x, af.y) : null, focus ? af.state : null, now < s.releaseUntil);
        if (texture == null || state != hash) {
            if (texture == null || pixels.getWidth() != l.width || pixels.getHeight() != l.height) {
                if (texture != null) Minecraft.getInstance().getTextureManager().release(ID);
                pixels = new BufferedImage(l.width, l.height, BufferedImage.TYPE_INT_ARGB);
                texture = new DynamicTexture("Phone camera", l.width, l.height, false);
                Minecraft.getInstance().getTextureManager().register(ID, texture);
            }
            g = pixels.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            view(s, focus);
            if (rec == null && timer == 0) {
                tools(s);
                modes(s, transition);
                if (filterHint) {
                    at(l.at(l.across(l.tool(2)), l.along(l.tool(2)) + 115));
                    pill(110, 56, 28, TOOL);
                    text("滤镜", 0, 0, 25, 88, WHITE, true);
                }
            }
            actions(s, image, now < s.releaseUntil, rec != null);
            if (s.filtersOpen) filters(s);
            else zoom(s, zoom);
            if (s.confirmPro || s.ratioOpen || s.moreOpen) {
                g.setTransform(new AffineTransform());
                g.setColor(new Color(0, 0, 0, 112));
                g.fillRect(0, 0, l.width, l.height);
                if (s.aboutOpen) about();
                else if (s.confirmPro) professional();
                else if (s.ratioOpen) ratios(s);
                else sheet(s);
            } else feedback(rec, timer, notice);
            g.dispose();
            var dest = texture.getPixels().getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer();
            for (int argb : ((DataBufferInt)pixels.getRaster().getDataBuffer()).getData())
                dest.put((argb & 0xff00ff00) | (argb & 255) << 16 | (argb >> 16 & 255));
            texture.upload();
            hash = state;
        }
        gui.blit(RenderPipelines.GUI_TEXTURED, ID, 0, 0, 0f, 0f, s.width, s.height, s.width, s.height);
    }

    /** Coordinates within a control are independent of both DPI and the Minecraft GUI scale. */
    private void at(Point p) {
        g.setTransform(AffineTransform.getTranslateInstance(p.x, p.y));
        g.scale(l.scale, l.scale);
    }
    private void stroke(double width, Color color) {
        g.setStroke(new BasicStroke((float)width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color);
    }
    private void disk(double r, Color c) {
        g.setColor(c);
        g.fill(new Ellipse2D.Double(-r, -r, r * 2, r * 2));
    }
    private void ring(double r, double width, Color c) {
        stroke(width, c);
        g.draw(new Ellipse2D.Double(-r, -r, r * 2, r * 2));
    }
    private void pill(double w, double h, double corner, Color bg) {
        var rect = new RoundRectangle2D.Double(-w / 2, -h / 2, w, h, corner * 2, corner * 2);
        g.setColor(bg);
        g.fill(rect);
        stroke(1.25, EDGE);
        g.draw(rect);
    }
    private void text(String value, double x, double y, int size, double max, Color color, boolean bold) {
        Font f = FONT.deriveFont(bold ? Font.BOLD : Font.PLAIN, (float)size);
        var bounds = f.getStringBounds(value, g.getFontRenderContext());
        if (bounds.getWidth() > max) {
            f = f.deriveFont((float)(size * max / bounds.getWidth()));
            bounds = f.getStringBounds(value, g.getFontRenderContext());
        }
        g.setFont(f);
        g.setColor(color);
        g.drawString(value, (float)(x - bounds.getCenterX()), (float)(y - bounds.getCenterY()));
    }
    private void line(int... xy) {
        var path = new Path2D.Float();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i+1]);
        g.draw(path);
    }
    private void view(PhoneCameraScreen s, boolean focus) {
        Rectangle f = l.frame();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, l.width, l.height);
        g.setComposite(AlphaComposite.Clear);
        g.fill(f);
        g.setComposite(AlphaComposite.SrcOver);
        if (s.grid) {
            stroke(Math.max(1, 1.45 * l.scale), new Color(255, 255, 255, 92));
            for (int i = 1; i < 3; i++) {
                int x = f.x + f.width * i / 3, y = f.y + f.height * i / 3;
                g.drawLine(x, f.y, x, f.y + f.height);
                g.drawLine(f.x, y, f.x + f.width, y);
            }
        }
        if (l.overlay) {
            Point from = l.at(0, l.end - 44), to = l.at(0, l.end + l.rail);
            g.setPaint(new LinearGradientPaint(from, to, new float[]{0, .22f, 1}, new Color[]{
                    new Color(0,0,0,0), new Color(0,0,0,140), new Color(0,0,0,190)}));
            g.fillRect(0,0,l.width,l.height);
        }
        if (focus) {
            var af = s.finder.session.af;
            g.setClip(f);
            at(l.screen(af.x, af.y));
            stroke(4, af.state == Focus.State.LOST ? WHITE : GOLD);
            ring(48, 3, g.getColor());
            for (int j = 0; j < 4; j++) {
                g.rotate(Math.PI / 2);
                line(0, -48, 0, -37);
            }
            g.setClip(null);
        }
    }

    private void tools(PhoneCameraScreen s) {
        int first = s.showTool(0) ? 0 : s.showTool(1) ? 1 : 2;
        int last = s.showTool(2) ? 2 : s.showTool(1) ? 1 : 0;
        if (first > last) return;
        Point a = l.tool(first), b = l.tool(last);
        at(new Point((a.x + b.x) / 2, (a.y + b.y) / 2));
        if (!l.landscape) g.rotate(Math.PI / 2);
        pill(l.floatingTools() ? 83 : Math.min(83, l.start - 14), 83 + (last - first) * 118, 42, TOOL);
        if (s.showTool(2)) film(s);
        if (s.showTool(1)) timer(s);
        if (s.showTool(0)) flash(s);
    }

    private void film(PhoneCameraScreen s) {
        at(l.tool(2));
        stroke(3.3, s.filtersOpen || s.filtered() ? GOLD : WHITE);
        g.drawRoundRect(-19, -15, 38, 30, 6, 6);
        line(-19, -7, 19, -7);
        line(-19, 7, 19, 7);
        for (int i = -10; i <= 10; i += 10) {
            line(i, -14, i, -8);
            line(i, 8, i, 14);
        }
    }

    private void timer(PhoneCameraScreen s) {
        at(l.tool(1));
        if (s.timer() == 0) {
            stroke(3, WHITE);
            for (int i = 0; i < 22; i++) {
                g.rotate(Math.PI / 11);
                g.fillOval(-2, -22, 4, 4);
            }
            g.drawArc(-14, -14, 28, 28, -26, 143);
            g.drawArc(-14, -14, 28, 28, 154, 143);
            line(-17, -17, 17, 17);
        } else {
            ring(21, 2.6, GOLD);
            text(Integer.toString(s.timer()), 0, 0, 23, 32, GOLD, true);
        }
    }

    private void flash(PhoneCameraScreen s) {
        at(l.tool(0));
        var bolt = new Polygon(new int[]{5, -13, -2, -5, 13, 2}, new int[]{-21, 3, 3, 21, -3, -3}, 6);
        g.setColor(s.flashOn() ? GOLD : WHITE);
        g.fill(bolt);
        if (!s.flashOn()) {
            stroke(9, TOOL);
            line(-17, -17, 17, 17);
            stroke(3.4, WHITE);
            line(-17, -17, 17, 17);
        }
    }

    private void modes(PhoneCameraScreen s, int phase) {
        double active = s.mode.ordinal() + (s.previousMode - s.mode.ordinal()) * Math.pow(1 - phase / 18., 3);
        for (Mode mode : Mode.values()) {
            double offset = mode.ordinal() - active;
            if (Math.abs(offset) > 3.5) continue;
            boolean selected = mode == s.mode;
            int brightness = (int)Math.clamp(215 - 100 * (Math.abs(offset) - 2), l.overlay ? 152 : 115, 219);
            at(l.modeAt(offset));
            if (l.landscape) g.rotate(-Math.PI / 2);
            text(mode.title, 0, 0, 31, 94, selected ? WHITE : new Color(brightness, brightness, brightness), selected);
        }
        at(l.at(0, l.along(l.mode(0)) + Math.min(51, l.rail * .115)));
        disk(Math.min(8, l.rail * .021), RED);
    }

    private void actions(PhoneCameraScreen s, BufferedImage image, boolean pressed, boolean recording) {
        at(l.shutter());
        double r = l.shutterRadius();
        ring(r, 3.5, WHITE);
        if (recording) {
            g.setColor(RED);
            g.fillRoundRect(-25, -25, 50, 50, 12, 12);
        } else {
            disk(r * (pressed ? .63 : .794), s.mode == Mode.MOVIE ? RED : new Color(239, 239, 239));
        }
        if (recording) return;
        if (s.timer() != 0 && s.remaining(System.nanoTime()) > 0) {
            disk(r * .82, TOOL);
            text("取消", 0, 0, 28, 78, WHITE, true);
            return;
        }
        if (s.canFlip()) flip();
        at(l.album());
        disk(50, TOOL);
        if (image == null) {
            stroke(3.5, WHITE);
            g.drawRoundRect(-21, -17, 42, 34, 9, 9);
            line(-20, 9, -7, -3, 5, 10, 12, 4, 20, 12);
            g.fillOval(6, -11, 8, 8);
        } else {
            var clip = new Ellipse2D.Double(-50, -50, 100, 100);
            double fill = 100. / Math.min(image.getWidth(), image.getHeight());
            double w = image.getWidth() * fill, h = image.getHeight() * fill;
            g.setPaint(new TexturePaint(image, new Rectangle2D.Double(-w/2, -h/2, w, h)));
            g.fill(clip);
        }
        ring(50, 1.5, EDGE);
        at(l.more());
        if (!l.landscape) g.rotate(Math.PI / 2);
        if (s.moreOpen) g.rotate(Math.PI);
        stroke(6, WHITE);
        line(6, -29, -7, 0, 6, 29);
    }

    private void flip() {
        at(l.flip());
        disk(50, TOOL);
        ring(50, 1.2, EDGE);
        g.setColor(WHITE);
        g.fillRoundRect(-16, -15, 32, 25, 8, 8);
        g.fillRoundRect(-8, -20, 16, 10, 6, 6);
        g.setColor(new Color(36, 36, 36));
        g.fillOval(-8, -11, 16, 16);
        g.setColor(WHITE);
        g.fillOval(-4, -7, 8, 8);
        stroke(3.1, WHITE);
        line(-21, 3, -25, 8, -24, 13, -18, 17, -5, 19);
        line(-10, 14, -4, 19, -11, 23);
        line(21, 3, 25, 8, 24, 13, 19, 16, 7, 19);
    }

    private static String multiplier(double mm) {
        double value = Math.round(10 * mm / PhoneLayout.NORMAL) / 10.;
        return (value == (int)value ? String.valueOf((int)value) : String.format(Locale.ROOT, "%.1f", value)) + "x";
    }

    private void zoom(PhoneCameraScreen s, boolean adjusting) {
        var stops = s.stops;
        int count = stops.length;
        double target = count == 1 ? stops[0] : s.finder.session.zoomTarget;
        if (count == 1) {
            at(l.zoom(0, 1));
            pill(128, 65, 33, GLASS);
            text(stops[0] + " mm", 0, 0, 25, 106, WHITE, true);
            return;
        }
        int selected = 0;
        for (int i = 1; i < count; i++)
            if (Math.abs(Math.log(target / stops[i])) < Math.abs(Math.log(target / stops[selected]))) selected = i;
        double interval = Math.abs(l.across(l.zoom(1, count)) - l.across(l.zoom(0, count)));
        at(l.at(0, l.end - 85));
        if (!l.landscape) g.rotate(Math.PI / 2);
        pill(88, interval * (count - 1) + 88, 44, GLASS);
        for (int i = 0; i < count; i++) {
            at(l.zoom(i, count));
            boolean on = selected == i;
            if (on) disk(Math.min(36, interval * .44), new Color(245, 245, 246, 238));
            String label = stops[i] == 14 && (!on || target <= 14.01) ? "W" : multiplier(on ? target : stops[i]);
            text(label, 0, 0, 26, on ? Math.min(62, interval * .76) : 74, on ? Color.BLACK : WHITE, on);
        }
        if (adjusting) {
            at(l.at(0, l.end - 189));
            if (!l.landscape) g.rotate(Math.PI / 2);
            double span = Math.min(480, l.span * .73);
            double begin = Math.log(s.finder.kit.lens.min), range = Math.log(s.finder.kit.lens.max) - begin;
            for (int i = 0; i <= 48; i++) {
                double f = (Math.log(target) - begin) / range * 48;
                stroke(2.6, Math.abs(i - f) < .52 ? GOLD : WHITE);
                int y = (int)((.5 - i / 48.) * span);
                line(i % 4 == 0 ? -16 : -6, y, 6, y);
            }
            at(l.at(0, l.end - 278));
            pill(120, 60, 30, TOOL);
            text(Math.round(target) + " mm", 0, 0, 26, 100, WHITE, true);
        }
    }

    private void filters(PhoneCameraScreen s) {
        at(l.filterPoint(0, 0));
        pill(732, 180, 45, new Color(24, 24, 27, 225));
        stroke(1.4, EDGE);
        line(-335, -2, 335, -2);
        at(l.filterAction(false));
        text("重置", 0, 0, 25, 90, WHITE, false);
        at(l.filterAction(true));
        text("完成", 0, 0, 25, 90, GOLD, true);
        var tabs = s.filterTabs();
        for (int i = 0; i < tabs.size(); i++) {
            at(l.filterTab(i, tabs.size()));
            boolean selected = i == s.filterTab;
            if (selected) pill(462. / tabs.size(), 54, 27, new Color(255, 215, 91, 27));
            text(tabs.get(i).title, 0, 0, 26, 82, selected ? GOLD : WHITE, selected);
            if (s.filtered(tabs.get(i))) {
                stroke(4, GOLD);
                line(-12, 23, 12, 23);
            }
        }
        String detail = s.filterDetail();
        at(l.filterPoint(0, 38));
        text(s.filterValue(), 0, detail == null ? 0 : -13, 30, 256, WHITE, true);
        if (detail != null) text(detail, 0, 19, 22, 230, GOLD, true);
        for (int dir : new int[]{-1, 1}) {
            at(l.filterNext(dir));
            stroke(4, s.canAdjust(dir, false) ? WHITE : EDGE);
            line(-6 * dir, -12, 6 * dir, 0, -6 * dir, 12);
            at(l.filterDetail(dir));
            if (detail != null) {
                disk(26, new Color(255, 255, 255, 28));
                stroke(3.3, s.canAdjust(dir, true) ? WHITE : EDGE);
                line(-10, 0, 10, 0);
                if (dir > 0) line(0, -10, 0, 10);
            } else {
                String next = s.adjacentFilter(dir);
                if (next != null) text(next, 0, 0, 24, 124, new Color(190, 190, 195), false);
            }
        }
    }

    private void brand(int size) {
        if (LOGO == null) {
            ring(size * .34, 3, WHITE);
            text("i", 0, 0, size / 2, size, WHITE, true);
            return;
        }
        Shape clip = g.getClip();
        g.clip(new RoundRectangle2D.Double(-size/2., -size/2., size, size, size*.46, size*.46));
        g.drawImage(LOGO, -size/2, -size/2, size, size, null);
        g.setClip(clip);
    }

    private void about() {
        at(l.center());
        pill(572, 456, 52, new Color(28, 28, 31, 250));
        g.translate(0, -115);
        brand(150);
        text("One Mcoo in Time", 0, 118, 38, 504, WHITE, true);
        text(VERSION, 0, 166, 25, 470, new Color(196, 196, 203), false);
        text("RSEGordon", 0, 208, 24, 470, new Color(196, 196, 203), false);
        at(l.aboutBack());
        pill(266, 72, 36, new Color(255,255,255,18));
        text("返回", 0, 0, 28, 206, WHITE, true);
    }

    private void professional() {
        at(l.center());
        pill(608, 266, 48, new Color(34, 34, 37, 252));
        text("进入专业模式？", 0, -73, 36, 540, WHITE, true);
        text("打开 F8 取景器，使用上次选择的相机。", 0, -12, 26, 536, new Color(204, 204, 210), false);
        stroke(1.5, EDGE);
        line(0, 56, 0, 96);
        at(l.proButton(false));
        text("取消", 0, 0, 30, 184, WHITE, true);
        at(l.proButton(true));
        text("进入", 0, 0, 30, 184, new Color(102, 175, 255), true);
    }

    private void ratios(PhoneCameraScreen s) {
        at(l.center());
        pill(664, 270, 48, new Color(28, 28, 31, 249));
        text("照片比例", 0, -74, 33, 430, WHITE, true);
        for (int i = 0; i < 4; i++) {
            at(l.ratioButton(i));
            boolean selected = s.selectedRatio(i);
            Color ink = selected ? GOLD : WHITE;
            if (selected) pill(137, 145, 28, new Color(255, 214, 94, 24));
            double aspect = switch (i) {
                case 0 -> 4. / 3;
                case 1 -> 1.;
                case 2 -> 16. / 9;
                default -> l.length / (2 * l.half);
            };
            int side = Math.max(20, (int)Math.round(68 / aspect));
            int w = l.landscape ? 68 : side, h = l.landscape ? side : 68;
            stroke(3.8, ink);
            g.drawRoundRect(-w/2, -23-h/2, w, h, 11, 11);
            text(s.ratioLabel(i), 0, 39, 25, 120, ink, selected);
        }
    }

    private void sheet(PhoneCameraScreen s) {
        at(l.item(4));
        double spacing = (l.item(1).x - l.item(0).x) / l.scale;
        double unit = spacing / 185;
        g.scale(unit, unit);
        pill(570, 474, 56, new Color(20, 20, 23, 239));
        String[] labels = {"构图线", "画幅", "格式", "关于模组", "监控台", "输出目录", "切换模组", "模组中心", "退出"};
        if (!s.canSetRatio()) {
            labels[1] = "取景器";
            labels[2] = "相册";
        }
        for (int i = 0; i < labels.length; i++) {
            at(l.item(i));
            g.scale(unit, unit);
            text(labels[i], 0, 39, 24, 152, WHITE, false);
            g.translate(0, -21);
            stroke(3.5, WHITE);
            switch (i) {
                case 0 -> {
                    stroke(3, s.grid ? GOLD : WHITE);
                    for (int j = -9; j <= 9; j += 18) { line(j,-24,j,24); line(-24,j,24,j); }
                    if (!s.grid) line(-24, -24, 24, 24);
                }
                case 1 -> text(s.canSetRatio() ? s.ratioLabel(s.ratioChoice) : "F8", 0, 0, 31, 134, WHITE, true);
                case 2 -> {
                    if (s.canSetRatio()) text(s.format(), 0, 0, 29, 145, WHITE, true);
                    else {
                        g.drawRoundRect(-22,-18,44,36,8,8);
                        line(-22,11,-6,-4,8,10,16,2,22,8);
                        g.fillOval(6,-11,8,8);
                    }
                }
                case 3 -> brand(62);
                case 4 -> { g.drawRoundRect(-27,-22,54,36,7,7); line(0,14,0,22); line(-13,22,13,22); line(-17,-5,-9,-5,-3,-15,5,5,10,-6,17,-6); }
                case 5 -> line(-26,-18,-5,-18,2,-11,26,-11,26,19,-26,19,-26,-18);
                case 6 -> { line(-24,-11,24,-11,14,-21); line(24,11,-24,11,-14,21); }
                case 7 -> { for (int j = 0; j < 4; j++) { g.drawRoundRect(4,4,18,18,6,6); g.rotate(Math.PI / 2); } }
                case 8 -> { g.drawArc(-21,-21,42,42,125,290); line(0,-24,0,0); }
            }
        }
    }

    private void feedback(String rec, int timer, String notice) {
        var f = l.frame();
        if (timer > 0) {
            at(new Point((int)f.getCenterX(), (int)f.getCenterY()));
            disk(75, GLASS);
            text(Integer.toString(timer), 0, 0, 82, 130, WHITE, true);
        }
        String msg = rec != null ? rec : notice;
        if (msg == null || msg.isEmpty()) return;
        at(new Point((int)f.getCenterX(), (int)(f.y + (l.landscape ? 64 : 225) * l.scale)));
        double w = Math.min(f.width / l.scale * .77, 58 + FONT.deriveFont(25f).getStringBounds(msg, g.getFontRenderContext()).getWidth());
        pill(w, 60, 30, rec != null ? new Color(185, 19, 23, 230) : TOOL);
        text(msg, 0, 0, 25, w - 34, WHITE, false);
    }
}
