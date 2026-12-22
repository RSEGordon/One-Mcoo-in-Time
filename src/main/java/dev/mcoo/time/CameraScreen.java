package dev.mcoo.time;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.components.*;
import dev.hiore.components.scene.SceneModel;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import java.util.List;

public final class CameraScreen extends Screen {
    public static final KeyMapping OPEN = new KeyMapping("key.one_mcoo_in_time.camera",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("one_mcoo_in_time", "camera")));
    public static final KeyMapping RECORD=new KeyMapping("key.one_mcoo_in_time.ride",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_F6,OPEN.getCategory());
    public static final KeyMapping MONITOR=new KeyMapping("key.one_mcoo_in_time.monitor",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_F7,OPEN.getCategory());
    private HiOreHost host;
    private OreLabel status;
    private String previous;

    final Viewfinder finder;
    CameraScreen(Viewfinder finder) {
        super(Component.literal("One Mcoo in Time"));
        this.finder = finder;
    }

    @Override protected void init() {
        finder.capture.clair.connect(finder.capture);
        if (host != null && host.isMounted()) host.unmount();
        host = HiOreHost.mount(this, new SceneModel(SizeToken.MODAL_W_MD, SizeToken.TOOLTIP_MAX_WIDTH,
                OreTokens.DARK, Space.SM, Space.XS, List.of(this::panel)));
    }

    private OreBox panel(ComponentContext ctx) {
        var root = new OreBox(ctx);
        root.style().width(300).height(210).direction(LayoutStyle.Direction.COLUMN).gap(3);
        root.addChild(label(ctx, "ONE MCOO IN TIME", TypeRole.TITLE));
        root.addChild(label(ctx, finder.capture.clair.profile(), TypeRole.CAPTION));
        root.addChild(button(ctx, "进入取景器  /  LIVE VIEW", ButtonVariant.PRIMARY,
                () -> minecraft.setScreenAndShow(finder)));
        root.addChild(button(ctx, "拍摄 PNG", ButtonVariant.SECONDARY, () -> finder.capture.request(Capture.Format.PNG)));
        root.addChild(button(ctx, "Linear DNG + PNG", ButtonVariant.SECONDARY, () -> finder.capture.request(Capture.Format.DNG)));
        root.addChild(button(ctx, "Bayer RAW + PNG", ButtonVariant.SECONDARY, () -> finder.capture.request(Capture.Format.BAYER)));
        root.addChild(button(ctx, "EXR + PNG", ButtonVariant.SECONDARY, () -> finder.capture.request(Capture.Format.EXR)));
        root.addChild(button(ctx, "DNG + EXR + PNG", ButtonVariant.SECONDARY, () -> finder.capture.request(Capture.Format.BOTH)));
        previous = Capture.status;
        status = label(ctx, previous, TypeRole.BODY);
        root.addChild(status);
        root.addChild(button(ctx, "返回游戏", ButtonVariant.SECONDARY, this::onClose));
        return root;
    }

    private OreLabel label(ComponentContext ctx, String text, TypeRole role) {
        var label = new OreLabel(ctx, new LiteralText(text), role, LabelOverflow.ELLIPSIS, 300);
        label.style().width(300);
        return label;
    }

    private OreButton button(ComponentContext ctx, String text, ButtonVariant variant, Runnable action) {
        var button = new OreButton(ctx, variant, ControlSize.MD, new LiteralText(text), action);
        button.style().width(300).height(19);
        return button;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        finder.capture.expire();
        if (status != null && !Capture.status.equals(previous)) {
            previous = Capture.status;
            status.setText(new LiteralText(previous));
        }
    }

    @Override public void removed() {
        finder.layers.close();
        finder.histogram.close();
        finder.pass.close();
        finder.capture.close();
        super.removed();
    }
}
