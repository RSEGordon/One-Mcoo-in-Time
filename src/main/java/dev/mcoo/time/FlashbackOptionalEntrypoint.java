package dev.mcoo.time;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** Loads integrated Flashback code only when Flashback itself is installed. */
public final class FlashbackOptionalEntrypoint implements ClientModInitializer {
    @Override public void onInitializeClient(){
        if(!FabricLoader.getInstance().isModLoaded("flashback"))return;
        try{
            var type=Class.forName("dev.mcoo.time.flashback.McooFlashbackEntrypoint");
            ((ClientModInitializer)type.getDeclaredConstructor().newInstance()).onInitializeClient();
        }catch(ClassNotFoundException ignored){}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Cannot initialize integrated Flashback support",e);}
    }
}
