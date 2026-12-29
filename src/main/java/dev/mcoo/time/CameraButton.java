package dev.mcoo.time;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.IconKey;
import dev.hiore.components.IconRegistry;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.components.platform.TextMetrics;
import dev.hiore.core.color.ColorMath;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.ControlState;
import dev.hiore.theme.TypeRole;

import static dev.hiore.theme.ColorRole.*;

/** Icon and caption share a single hit target, focus stop and hover transition. */
final class CameraButton extends OreInteractive {
    enum Style { NAV, OPTION, SHUTTER }

    static final IconKey SWITCH = svg("switch", "<path d='M3 7h18l-4-4M21 17H3l4 4'/>");
    static final IconKey HUB = svg("hub", "<path d='M3 3h7v7H3ZM14 3h7v7h-7ZM3 14h7v7H3ZM14 14h7v7h-7Z'/>");
    static final IconKey BAG = svg("bag", "<rect x='3' y='7' width='18' height='13' rx='3'/>"
            + "<path d='M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M3 12h18M12 11v3'/>");
    static final IconKey ALBUM = svg("album", "<rect x='3' y='3' width='18' height='18' rx='3'/>"
            + "<circle cx='8' cy='8' r='1.6'/><path d='m4 18 5-5 3 3 5-6 4 5'/>");
    static final IconKey MONITOR = svg("monitor", "<rect x='2' y='4' width='20' height='14' rx='2'/>"
            + "<path d='M8 21h8m-4-3v3M10 8l5 3-5 3Z'/>");
    static final IconKey FOLDER = svg("folder", "<path d='M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2ZM3 10h18'/>");
    static final IconKey CLOSE = svg("close", "<path d='M6 6l12 12M6 18 18 6'/>");
    static final IconKey FINDER = svg("finder", "<path d='M3 9V4h5m8 0h5v5m0 6v5h-5m-8 0H3v-5'/><circle cx='12' cy='12' r='4'/>");
    static final IconKey CAMERA = svg("camera", "<path d='M4 7h3l2-3h6l2 3h3a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z'/>"
            + "<circle cx='12' cy='13' r='4'/>");
    static final IconKey MINUS = svg("minus", "<path d='M5 12h14'/>");
    static final IconKey PLUS = svg("plus", "<path d='M5 12h14M12 5v14'/>");

    private static IconKey svg(String name, String body) {
        var key = IconKey.of(CameraHub.ID + ":" + name);
        IconRegistry.registerSvg(key, "<svg viewBox='0 0 24 24' fill='none' stroke='currentColor' "
                + "stroke-width='1.8' stroke-linejoin='round' stroke-linecap='round'>" + body + "</svg>");
        return key;
    }

    private final Style style;
    private final IconKey glyph;
    private final Runnable action;
    private final TypeRole role;
    private LiteralText label;
    private TextMetrics metrics;
    boolean selected;

    CameraButton(ComponentContext ctx, Style style, IconKey glyph, String text, int width, int height, Runnable action) {
        super(ctx);
        this.style = style;
        this.glyph = glyph;
        this.action = action;
        role = style == Style.SHUTTER ? TypeRole.HEADING : TypeRole.BODY;
        label(text);
        style().width(width).height(height);
    }

    void label(String text) {
        if (label != null && label.text().equals(text)) return;
        label = new LiteralText(text);
        metrics = context.textMeasurer().measure(label, role, 0);
    }

    @Override protected void activate() { action.run(); }

    private int background(ControlState state) {
        if (state == ControlState.DISABLED) return color(SURFACE_RAISED_DISABLED);
        boolean hover = state == ControlState.HOVER || state == ControlState.FOCUSED;
        boolean press = state == ControlState.PRESSED;
        if (style == Style.SHUTTER)
            return color(press ? ACCENT_PRESSED : hover ? ACCENT_HOVER : ACCENT_DEFAULT);
        if (selected) return color(hover ? ACCENT_HIGHLIGHT_PRESSED : SELECTION);
        if (press || hover) return color(press ? SURFACE_RAISED_PRESSED : SURFACE_RAISED_HOVER);
        return style == Style.NAV ? 0 : color(SURFACE_RAISED_DEFAULT);
    }

    @Override public void renderBackground(IRenderContext ctx) {
        int fill = ColorMath.lerp(background(transitionFrom()), background(state()), transition());
        ctx.submitSdfRect(bounds(), fill, style == Style.SHUTTER ? 8 : 5, 0);
        drawFocus(ctx);
    }

    @Override public void renderForeground(IRenderContext ctx) {
        ColorRole ink = !isEnabled() ? TEXT_DISABLED : style == Style.SHUTTER ? TEXT_ON_ACCENT
                : selected ? ACCENT_HIGHLIGHT : state() == ControlState.DEFAULT ? TEXT_SECONDARY : TEXT_PRIMARY;
        var box = bounds();
        int size = style == Style.SHUTTER ? 16 : 13;
        int offset = glyph == null ? 0 : size + (label.text().isEmpty() ? 0 : 5);
        float x = box.x() + (box.width() - metrics.width() - offset) * .5f;
        if (glyph != null) icon(ctx, glyph, x, box.y() + (box.height() - size) * .5f, size, ink);
        if (!label.text().isEmpty()) text(ctx, label, x + offset, textCenterY(box.y(), box.height(), metrics), role, ink);
    }
}
