package dev.mcoo.time.flashback.mixin;

import com.moulberry.flashback.Flashback;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.nio.file.Path;

/** Voxy calls getBasePath only if its own replay LOD source was unavailable.
 * Keep the live database outside the world Flashback clears on a seek. */
@Pseudo
@Mixin(targets="me.cortex.voxy.client.VoxyClientInstance",remap=false)
abstract class ReplayVoxyStorageMixin {
    @Inject(method="getBasePath()Ljava/nio/file/Path;",at=@At("RETURN"),cancellable=true,require=0)
    private static void omt$replayFallback(CallbackInfoReturnable<Path> result){
        var replay=Flashback.getReplayServer();
        if(replay==null || replay.getMetadata()==null || result.getReturnValue()==null)return;
        var id=replay.getMetadata().replayIdentifier;
        if(id==null)return;
        var game=FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
        var original=result.getReturnValue().toAbsolutePath().normalize();
        if(!original.startsWith(game.resolve("flashback/temp/server")) || !original.endsWith("saves/replay/voxy"))return;
        var cache=game.resolve(".voxy/omt-replay").resolve(id.toString());
        result.setReturnValue(cache);
        org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info("Replay LOD fallback cache {}",cache);
    }
}
