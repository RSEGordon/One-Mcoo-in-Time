package dev.mcoo.time;

import dev.hiore.adapter262.HiOreScreenRegistry;
import dev.hiore.components.IconKey;
import dev.hiore.components.IconRegistry;
import dev.hiore.components.IconSpec;
import dev.hiore.components.LiteralText;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** The hub reads the card title and description from the owning Fabric mod. */
public final class CameraHub implements ClientModInitializer {
    public static final String ID = "one_mcoo_in_time";
    public static final IconKey MARK = IconKey.of(ID + ":aperture");

    @Override public void onInitializeClient() {
        if (!registerMark()) {
            IconRegistry.register(MARK, IconSpec.ofStrings(
                    "..####..", ".#....#.", "########", "##....##",
                    "##.##.##", "##....##", "########", "........"));
        }
        HiOreScreenRegistry.register(new HiOreScreenRegistry.Entry(ID, new LiteralText("One Mcoo in Time"),
                MARK, ID + ":icon.png", 100, CameraHub::available, () -> {
                    if (available()) Minecraft.getInstance().gui.setScreen(new PhoneCameraScreen(new Viewfinder()));
                }));
    }

    private static boolean available() {
        var mc = Minecraft.getInstance();
        return mc.level != null && mc.player != null && !RideRecorder.running() && !LogRecorder.finishing;
    }

    private static boolean registerMark() {
        try (var input = CameraHub.class.getResourceAsStream("/assets/one_mcoo_in_time/one-mcoo-in-time-white.svg")) {
            if (input == null) return false;
            IconRegistry.registerSvg(MARK, new String(input.readAllBytes(), StandardCharsets.UTF_8));
            return true;
        } catch (IOException | IllegalArgumentException e) {
            LoggerFactory.getLogger("OneMcooInTime").warn("Could not load the aperture icon", e);
            return false;
        }
    }

}
