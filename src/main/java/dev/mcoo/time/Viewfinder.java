package dev.mcoo.time;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;

public final class Viewfinder extends Screen {
    enum Setting {
        MODE("曝光模式"), SHUTTER("快门"), APERTURE("光圈"), ISO("感光度"), EV("曝光补偿"),
        WB("白平衡"), LOOK("风格"), DRIVE("自拍计时"), FORMAT("影像格式"), GRID("构图线");
        final String title;
        Setting(String title) { this.title = title; }
    }
    private static final int[] LENSES = {14,18,24,28,35,50,70,85,105,135,200,300,400,600};
    private static final float[] STOPS = {0,1.2f,1.8f,2.8f,4,5.6f,8,11,16,22};
    private static final int[] SPEEDS = {15,30,60,125,250,500,1000,2000,4000,8000};
    private static final int[] TEMPS = {5600,6500,7500,3200,4000,4800};
    private static final String[] LOOKS = {"STD", "CHROME", "CINE", "MONO"};
    private int lens = 1, stop = 4, speed = 4, sensitivity, white;
    boolean grid, manual, menu, help;
    int page;
    Optics optics = new Optics();
    final CameraKit kit = CameraKit.INSTANCE;
    final Equipment equipment = new Equipment();
    final LightLayers layers=new LightLayers();
    private boolean middle;
    int thirds, look, display, selected, drive;
    float focusX = .5f, focusY = .5f, bank;
    long countdown, focusUntil, flashUntil, noticeUntil;
    String notice, previousStatus;
    final PhotoPass pass = new PhotoPass();
    final Histogram histogram = new Histogram();
    final FinderDisplay overlay = new FinderDisplay();
    private record Pose(float pan, float tilt, float roll, float x, float y, float z) {}
    private static final Pose ZERO = new Pose(0,0,0,0,0,0);
    private Pose rig = ZERO, start, end;
    long playing;

    public Viewfinder() {
        super(Component.literal("One Mcoo in Time"));
        fitLens();
    }
    public static Viewfinder active() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null) return null;
        if (mc.gui.screen() instanceof CameraScreen panel) return panel.finder;
        return mc.gui.screen() instanceof Viewfinder v ? v : null;
    }
    @Override protected void init() { Capture.connectClair(); previousStatus = Capture.status; overlay.invalidate(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {}
    private void notify(String text) { notice = text; noticeUntil = System.nanoTime() + 1_600_000_000L; }
    @Override public void tick() {
        Capture.expire();
        String status = Capture.status;
        if (!status.equals(previousStatus)) {
            previousStatus = status;
            if (!status.startsWith("S-Log3 /") && !status.startsWith("MP4 /") && !status.startsWith("正在")) notify(status.startsWith("已保存") ? "已保存" : status);
        }
        if (countdown != 0 && System.nanoTime() >= countdown) shoot();
        if (minecraft.player == null) onClose();
    }
    @Override public void removed() {
        layers.close();
        Capture.closeCamera();
        countdown = playing = 0;
        middle = false;
        overlay.close(); histogram.close(); pass.close();
        super.removed();
    }
    void fitLens() {
        while (LENSES[lens]<kit.lens.min) lens++;
        while (LENSES[lens]>kit.lens.max) lens--;
        if (stop!=0 && STOPS[stop]<kit.lens.open) while (STOPS[stop]<kit.lens.open) stop++;
        optics.blades=kit.body==CameraKit.Body.INSTANT?6:kit.lens.blades==0?6:kit.lens.blades;
        optics.profile(kit.lens,kit.body==CameraKit.Body.INSTANT);
        focusX=focusY=.5f;
        overlay.invalidate();
    }
    int mm() { return kit.body==CameraKit.Body.INSTANT?65:LENSES[lens]; }
    float sensorWidth() {
        if (kit.body==CameraKit.Body.DIGITAL) return 36;
        float ratio=(float)width/height;
        return kit.body==CameraKit.Body.INSTANT?62*Math.max(1,ratio):36*Math.max(1,ratio/1.5f);
    }
    double cropRatio() { return switch (kit.body) { case INSTANT -> 1; case FILM -> 1.5; default -> (double)width/height; }; }
    public void beginOptics() {
        Capture.releaseBase();
        layers.reset();
    }
    float maxAperture() { return kit.body==CameraKit.Body.INSTANT?8f:kit.lens.open; }
    float diffraction() { return optics.diffraction(aperture(),maxAperture()); }
    float aperture() { return kit.body==CameraKit.Body.INSTANT?8:STOPS[stop]; }
    int iso() { return kit.stock()==null?100 << sensitivity:kit.stock().iso; }
    int kelvin() { return TEMPS[white]; }
    private double apertureFactor() { return aperture() == 0 ? 1 : Math.pow(4 / aperture(), 2); }
    float meter() { return kit.meter==3?0:histogram.correction; }
    int shutter() { return manual ? SPEEDS[speed] : Math.clamp(Math.round(250 * apertureFactor() * iso() / 100 / Math.pow(2,meter())), 1, 8000); }
    float exposure() { return thirds / 3f + (float) (Math.log(250.0 / shutter() * apertureFactor() * iso() / 100) / Math.log(2)); }
    public void preview(net.irisshaders.iris.targets.RenderTargets targets) {
        if (kit.meter!=3 || display==1) histogram.sample(this);
        pass.render(this, targets);
    }
    public float verticalFov() {
        var window = minecraft.getWindow();
        double aspect = (double) Math.max(1, window.getWidth()) / Math.max(1, window.getHeight());
        return (float) Math.toDegrees(2 * Math.atan(sensorWidth() / (2 * aspect * mm())));
    }

    private static float mix(float a, float b, float t) { return a + (b-a)*t; }
    public Vec3 applyRig(Camera cam) {
        if (playing != 0) {
            float t = Math.clamp((System.nanoTime()-playing)/5_000_000_000f, 0, 1);
            if (t >= 1) playing = 0;
            t = t*t*(3-2*t);
            rig = new Pose(mix(start.pan,end.pan,t), mix(start.tilt,end.tilt,t), mix(start.roll,end.roll,t),
                    mix(start.x,end.x,t), mix(start.y,end.y,t), mix(start.z,end.z,t));
        }
        var q = cam.rotation();
        var offset = q.transform(new Vector3f(rig.x, rig.y, rig.z));
        float rad = (float) (Math.PI / 180);
        q.rotateYXZ(-rig.pan*rad, -rig.tilt*rad, rig.roll*rad);
        var up = q.transformInverse(new Vector3f(0,1,0));
        bank = (float) Math.toDegrees(Math.atan2(up.x, up.y));
        var pos = cam.position();
        if (offset.lengthSquared() == 0 || minecraft.level == null || minecraft.player == null) return pos;
        Vec3 to = pos.add(offset.x, offset.y, offset.z);
        var hit = minecraft.level.clip(new ClipContext(pos, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
        if (hit.getType() == HitResult.Type.MISS) return to;
        return pos.add(to.subtract(pos).normalize().scale(Math.max(0, pos.distanceTo(hit.getLocation()) - .15)));
    }

    String value(Setting s) {
        return switch (s) {
            case MODE -> manual ? "M" : "A";
            case SHUTTER -> "1/" + shutter();
            case APERTURE -> String.format(Locale.ROOT, "F%.1f", aperture());
            case ISO -> Integer.toString(iso());
            case EV -> String.format(Locale.ROOT, "%+.1f", thirds / 3f);
            case WB -> kelvin() + "K";
            case LOOK -> LOOKS[look];
            case DRIVE -> drive == 0 ? "S" : drive == 1 ? "2s" : "10s";
            case FORMAT -> kit.stock()==null?kit.selected().label:kit.stock().name+"  "+kit.remaining();
            case GRID -> grid ? "3 × 3" : "OFF";
        };
    }
    private void adjust(Setting s, int delta) {
        if (menu && page==2) {
            optics.adjustGlass(s.ordinal(),delta,kit);
            overlay.invalidate();
            return;
        }
        if (menu && page==1) {
            try {
                var control=Optics.Control.values()[s.ordinal()];
                if (control==Optics.Control.APERTURE) adjustStop(delta);
                else if (control==Optics.Control.BLADES && (kit.lens!=CameraKit.Lens.FREE || kit.body==CameraKit.Body.INSTANT))
                    notify("叶片由镜头决定，切换自由变焦可自定义");
                else optics.adjust(s.ordinal(),delta);
            } catch (java.io.IOException e) { notify(e.getMessage()); }
            overlay.invalidate();
            return;
        }
        switch (s) {
            case MODE -> {
                if (!manual) {
                    int target = shutter();
                    for (int i = 0; i < SPEEDS.length; i++)
                        if (Math.abs(SPEEDS[i]-target) < Math.abs(SPEEDS[speed]-target)) speed = i;
                }
                manual = !manual;
            }
            case SHUTTER -> {
                if (!manual) adjust(Setting.MODE, 1);
                speed = Math.clamp(speed + delta, 0, SPEEDS.length-1);
            }
            case APERTURE -> adjustStop(delta);
            case ISO -> { if (kit.stock()==null) sensitivity = Math.floorMod(sensitivity+delta, 8); else notify("ISO 由胶卷决定"); }
            case EV -> thirds = Math.clamp(thirds+delta, -12, 12);
            case WB -> white = Math.floorMod(white+delta, TEMPS.length);
            case LOOK -> look = Math.floorMod(look+delta, LOOKS.length);
            case DRIVE -> drive = Math.floorMod(drive+delta, 3);
            case FORMAT -> { if (kit.stock()==null) { kit.cycleFormat(delta); kit.save(); } else notify("按 B 更换胶卷"); }
            case GRID -> grid = !grid;
        }
        overlay.invalidate();
    }
    private void adjustStop(int delta) {
        if (kit.body==CameraKit.Body.INSTANT) { notify("固定光圈 F8"); return; }
        do { stop=Math.floorMod(stop+delta,STOPS.length); } while(STOPS[stop]<kit.lens.open && delta!=0);
    }
    private void openMenu(int next) {
        menu = true; page = next; selected = 0;
        if (page==1) try { optics.scan(); }
        catch (java.io.IOException e) { notify("滤镜目录不可用"); }
        overlay.invalidate();
    }
    private void shoot() {
        countdown = 0;
        if (Capture.request(kit.selected())) flashUntil = System.nanoTime()+100_000_000L;
        else notify(Capture.status);
    }
    private void shutterButton() {
        menu = false;
        if (countdown != 0) countdown = 0;
        else if (drive == 0 || Capture.recordingLabel() != null) shoot();
        else countdown = System.nanoTime() + (drive == 1 ? 2L : 10L)*1_000_000_000L;
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (equipment.open) return true;
        if (help) return true;
        int hit = overlay.hit(this, x, y);
        int d = (int) Math.signum(dy);
        if (menu || hit >= 0) {
            if (hit >= 0) selected = hit;
            adjust(Setting.values()[selected], d);
        } else if (middle) {
            playing = 0;
            rig = new Pose(rig.pan,rig.tilt,rig.roll,rig.x,rig.y,Math.clamp(rig.z-d*.25f,-6,6));
        } else if (kit.body!=CameraKit.Body.INSTANT) {
            int next=Math.clamp(lens+d,0,LENSES.length-1);
            if (LENSES[next]>=kit.lens.min && LENSES[next]<=kit.lens.max) lens=next;
        }
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (help) { help = false; return true; }
        int hit = overlay.hit(this, e.x(), e.y());
        if (equipment.open) { equipment.choose(this,hit); return true; }
        if (hit >= 0) {
            selected = hit;
            adjust(Setting.values()[selected], e.button() == GLFW_MOUSE_BUTTON_RIGHT ? -1 : 1);
        } else if (hit == FinderDisplay.BAG) bag();
        else if (hit == FinderDisplay.LENS) openMenu(1);
        else if (hit == FinderDisplay.GLASS) openMenu(2);
        else if (hit == FinderDisplay.FN) openMenu(0);
        else if (menu) menu = false;
        else if (hit == FinderDisplay.DISP) display = (display+1)%4;
        else if (hit == FinderDisplay.HELP) help = true;
        else if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE) middle = true;
        else if (e.button() == GLFW_MOUSE_BUTTON_LEFT) {
            focusX = (float)e.x()/width;
            focusY = 1-(float)e.y()/height;
            optics.focus = 0;
            if (stop == 0) { stop = 3; while(STOPS[stop]<kit.lens.open) stop++; }
            focusUntil = System.nanoTime()+800_000_000L;
        }
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE) middle = false;
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (menu || help || equipment.open) return true;
        if (e.button() == GLFW_MOUSE_BUTTON_LEFT) return true;
        playing = 0;
        float scale = verticalFov()/height;
        if (e.button() == GLFW_MOUSE_BUTTON_RIGHT)
            rig = new Pose(rig.pan+(float)dx*scale, rig.tilt+(float)dy*scale, rig.roll,rig.x,rig.y,rig.z);
        if (e.button() == GLFW_MOUSE_BUTTON_MIDDLE && middle)
            rig = new Pose(rig.pan,rig.tilt,rig.roll,Math.clamp(rig.x+(float)dx*.02f,-6,6),Math.clamp(rig.y-(float)dy*.02f,-6,6),rig.z);
        return true;
    }
    private void bag() {
        if (Capture.recordingLabel()!=null) { notify("请先停止录制"); return; }
        menu=false;
        countdown=0;
        equipment.open=true;
        overlay.invalidate();
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (equipment.open) { equipment.key(this,event.key()); return true; }
        if (help) { help = false; return true; }
        if (menu) {
            switch (event.key()) {
                case GLFW_KEY_LEFT -> selected = (selected+9)%10;
                case GLFW_KEY_RIGHT -> selected = (selected+1)%10;
                case GLFW_KEY_UP, GLFW_KEY_DOWN -> selected = (selected+5)%10;
                case GLFW_KEY_ENTER, GLFW_KEY_RIGHT_BRACKET -> adjust(Setting.values()[selected], 1);
                case GLFW_KEY_LEFT_BRACKET -> adjust(Setting.values()[selected], -1);
                case GLFW_KEY_SPACE -> shutterButton();
                case GLFW_KEY_TAB -> openMenu((page+1)%3);
                case GLFW_KEY_L, GLFW_KEY_X, GLFW_KEY_O -> {
                    int next=event.key()==GLFW_KEY_L?1:event.key()==GLFW_KEY_O?2:0;
                    if(page==next) menu=false; else openMenu(next);
                }
                case GLFW_KEY_R -> {
                    if(page==1) { optics=new Optics(); fitLens(); openMenu(1); }
                    if(page==2) { optics.automatic=true; optics.profile(kit.lens,kit.body==CameraKit.Body.INSTANT); overlay.invalidate(); }
                }
                case GLFW_KEY_ESCAPE -> menu = false;
            }
            return true;
        }
        switch (event.key()) {
            case GLFW_KEY_ESCAPE -> { if (countdown != 0) countdown = 0; else onClose(); }
            case GLFW_KEY_B -> bag();
            case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> shutterButton();
            case GLFW_KEY_D -> display = (display+1)%4;
            case GLFW_KEY_X -> openMenu(0);
            case GLFW_KEY_L -> openMenu(1);
            case GLFW_KEY_O -> openMenu(2);
            case GLFW_KEY_SLASH -> help = true;
            case GLFW_KEY_M -> adjust(Setting.MODE, 1);
            case GLFW_KEY_I -> adjust(Setting.ISO, 1);
            case GLFW_KEY_W -> adjust(Setting.WB, 1);
            case GLFW_KEY_T -> adjust(Setting.DRIVE, 1);
            case GLFW_KEY_Q, GLFW_KEY_E -> {
                playing = 0;
                rig = new Pose(rig.pan,rig.tilt,rig.roll+(event.key()==GLFW_KEY_E ? 1 : -1),rig.x,rig.y,rig.z);
            }
            case GLFW_KEY_1 -> { start = rig; notify("A   已保存起始机位"); }
            case GLFW_KEY_2 -> { end = rig; notify("B   已保存结束机位"); }
            case GLFW_KEY_P -> {
                if (start == null || end == null) notify("先用 1 和 2 保存两个机位");
                else playing = playing == 0 ? System.nanoTime() : 0;
            }
            case GLFW_KEY_LEFT_BRACKET -> adjust(Setting.EV,-1);
            case GLFW_KEY_RIGHT_BRACKET -> adjust(Setting.EV,1);
            case GLFW_KEY_A -> adjust(Setting.APERTURE,1);
            case GLFW_KEY_F -> adjust(Setting.FORMAT,1);
            case GLFW_KEY_C -> adjust(Setting.LOOK,1);
            case GLFW_KEY_V -> { countdown = 0; Capture.toggleRecording(); }
            case GLFW_KEY_G -> grid = !grid;
            case GLFW_KEY_H -> display = display == 3 ? 0 : 3;
            case GLFW_KEY_R -> { rig = ZERO; optics = new Optics(); thirds = look = sensitivity = white = drive = 0; stop = speed = 4; lens = 1; manual = false; fitLens(); countdown = playing = 0; }
            case GLFW_KEY_TAB -> minecraft.setScreenAndShow(new CameraScreen(this));
            default -> { return super.keyPressed(event); }
        }
        return true;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        overlay.draw(this, g, mx, my);
    }
}
