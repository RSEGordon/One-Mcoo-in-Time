package dev.mcoo.time;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.Arrays;

/** Pixel geometry shared by the display, live image blit and mouse routing. */
final class PhoneLayout {
    final int width, height;
    final boolean landscape, overlay;
    final double ratio, scale, length, rail, span, start, end, half;
    private final Rectangle frame;

    PhoneLayout(int width, int height, double ratio) {
        this.width = width;
        this.height = height;
        this.ratio = ratio;
        landscape = width >= height;
        // One coordinate runs from the tools to the shutter, the other from album to flip.
        scale = Math.min(Math.min(width, height) / 850., Math.max(width, height) / 1120.);
        length = Math.max(width, height) / scale;
        half = Math.min(width, height) / (2 * scale);
        double aspect = landscape ? ratio : 1 / ratio;
        double size = Math.min(length, 2 * half * aspect);
        double extra = length - size;
        rail = Math.clamp(extra * .677, 292, 532);
        // Float controls over matching and wider frames. On ultrawide monitors centre the
        // entire camera instead of pushing the image and shutter to the far right.
        overlay = extra < rail;
        span = size / aspect;
        end = length - rail - Math.max(0, (extra - 784) / 2);
        start = overlay ? 0 : end - size;
        // Round the dimensions once. Rounding two opposite corners separately can drop a row or column.
        int major = Math.max(1, (int)Math.round(size * scale));
        int minor = Math.clamp(Math.round(major / aspect), 1, Math.min(width, height));
        int origin = overlay ? (Math.max(width, height) - major) / 2 : Math.max(0, (int)Math.round(end * scale) - major);
        frame = landscape ? new Rectangle(origin, (height - minor) / 2, major, minor)
                : new Rectangle((width - minor) / 2, origin, minor, major);
    }

    Rectangle frame() { return frame; }
    Point at(double across, double along) {
        double side = (half + (landscape ? -across : across)) * scale;
        int a = (int)Math.round(side), b = (int)Math.round(along * scale);
        return landscape ? new Point(b, a) : new Point(a, b);
    }
    double across(Point p) { return landscape ? half - p.y / scale : p.x / scale - half; }
    double along(Point p) { return (landscape ? p.x : p.y) / scale; }
    boolean preview(Point p) { return frame.contains(p) && along(p) < end; }
    boolean near(Point p, Point center, double radius) {
        return p.distanceSq(center) <= radius * radius * scale * scale;
    }
    boolean floatingTools() { return start < 80; }
    Point tool(int i) { return at(half - 313 + i * 118, floatingTools() ? start + 60 : start - Math.min(start / 2, 92)); }
    Point shutter() { return at(0, end + rail * .48 + (532 - rail) * .054); }
    double shutterRadius() { return Math.min(71, rail * .195); }
    boolean shutterHit(Point p) { return near(p, shutter(), shutterRadius() + 6); }
    boolean moreHit(Point p) { return near(p, more(), Math.min(42, rail * .082)); }
    Point album() { return at(-half * .7, along(shutter())); }
    Point flip() { return at(half * .7, along(shutter())); }
    Point more() { return at(0, end + rail * .765 + (532 - rail) * .04); }
    Point mode(int offset) { return modeAt(offset); }
    Point modeAt(double offset) { return at(offset * 118, end + Math.min(65, rail * .133)); }
    Point zoom(int slot, int count) {
        return at((slot - (count - 1) * .5) * Math.min(91, span / Math.max(1, count + .3)), end - 85);
    }
    int zoomHit(Point p, int count) {
        if (count <= 1 || Math.abs(along(p) - (end - 85)) > 44) return -1;
        double interval = Math.min(91, span / (count + .3));
        int i = (int)Math.round(across(p) / interval + (count - 1) * .5);
        return i >= 0 && i < count ? i : -1;
    }
    Point center() { return new Point(width / 2, height / 2); }
    Point aboutBack() { return new Point(width / 2, height / 2 + (int)Math.round(166 * scale)); }
    boolean aboutBackHit(Point p) {
        Point b = aboutBack();
        return Math.abs(p.x - b.x) <= 133 * scale && Math.abs(p.y - b.y) <= 39 * scale;
    }
    boolean inAbout(Point p) {
        return Math.abs(p.x - width / 2) <= 286 * scale && Math.abs(p.y - height / 2) <= 228 * scale;
    }
    Point proButton(boolean confirm) {
        return new Point((int)Math.round(width / 2. + (confirm ? 146 : -146) * scale),
                (int)Math.round(height / 2. + 76 * scale));
    }
    boolean proHit(Point p, boolean confirm) {
        Point b = proButton(confirm);
        return Math.abs(p.x - b.x) < 132 * scale && Math.abs(p.y - b.y) < 42 * scale;
    }
    Point ratioButton(int index) {
        return new Point((int)Math.round(width / 2. + (index - 1.5) * 155 * scale), (int)Math.round(height / 2. + 36 * scale));
    }
    boolean ratioHit(Point p, int i) {
        Point b = ratioButton(i);
        return Math.abs(p.x - b.x) < 75 * scale && Math.abs(p.y - b.y) < 74 * scale;
    }
    // Keep the live subject visible while choosing a filter. Only the zoom row is replaced.
    Point filterPoint(double x, double y) {
        double cx = landscape ? (Math.max(start, frame.x / scale) + end) * .5 : half;
        double bottom = landscape ? (frame.y + frame.height) / scale : end;
        return new Point((int)Math.round((cx + x) * scale), (int)Math.round((bottom - 119 + y) * scale));
    }
    Point filterTab(int i, int count) { return filterPoint((i - (count - 1) * .5) * (494. / count), -42); }
    Point filterNext(int direction) { return filterPoint(173 * direction, 38); }
    Point filterDetail(int direction) { return filterPoint(287 * direction, 38); }
    Point filterAction(boolean done) { return filterPoint(done ? 304 : -304, -42); }
    boolean inFilter(Point p) {
        Point center = filterPoint(0,0);
        return Math.abs(p.x-center.x) < 366*scale && Math.abs(p.y-center.y) < 90*scale;
    }
    Point item(int index) {
        return new Point((int)Math.round(width / 2. + (index % 3 - 1) * 185 * scale),
                (int)Math.round(height / 2. + (index / 3 - 1) * 152 * scale));
    }
    // The saved frame is a centre crop of the full render, not of the displaced preview.
    Point2D.Double sensor(Point p) {
        double x = (p.x - frame.getCenterX()) / frame.width;
        double y = (p.y - frame.getCenterY()) / frame.height;
        return new Point2D.Double(.5 + x * Math.min(1, ratio * height / width),
                .5 - y * Math.min(1, width / (height * ratio)));
    }
    Point screen(double u, double v) {
        return new Point((int)Math.round(frame.getCenterX() + (u - .5) * frame.width / Math.min(1, ratio * height / width)),
                (int)Math.round(frame.getCenterY() - (v - .5) * frame.height / Math.min(1, width / (height * ratio))));
    }

    static final int NORMAL = 24;
    static int[] stops(int min, int max) {
        if (min == max) return new int[]{min};
        int[] steps = new int[6];
        int n = 0;
        steps[n++] = min;
        for (int mm : new int[]{NORMAL, 2 * NORMAL, 84, 10 * NORMAL})
            if (mm > min && mm <= max) steps[n++] = mm;
        if (n < 5 && steps[n - 1] != max) steps[n++] = max;
        return Arrays.copyOf(steps, n);
    }
}
