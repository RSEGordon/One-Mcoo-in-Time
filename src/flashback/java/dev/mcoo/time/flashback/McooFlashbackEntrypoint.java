package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.KeyframeRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import dev.mcoo.time.McooReplayState;

public final class McooFlashbackEntrypoint implements ClientModInitializer {
    @Override public void onInitializeClient(){
        KeyframeRegistry.register(McooFlashbackKeyframeType.INSTANCE);
        KeyframeRegistry.register(FocusKeyframe.TYPE);
        KeyframeRegistry.register(FilterKeyframe.TYPE);
        KeyframeRegistry.register(FilmKeyframe.TYPE);
        KeyframeRegistry.register(WhiteBalanceKeyframe.TYPE);
        ExposureKeyframe.register();
        PhotoKey.install();
        ClientPlayConnectionEvents.DISCONNECT.register((listener,mc)->mc.execute(()->{
            LensPanel.reset();McooReplayState.reset();
        }));
    }
}
