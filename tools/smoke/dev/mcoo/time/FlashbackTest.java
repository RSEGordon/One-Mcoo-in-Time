package dev.mcoo.time;

import net.minecraft.client.Minecraft;

/** Only the dedicated replay fixture needs Flashback on the compiler classpath. */
final class FlashbackTest {
    static void tick(Minecraft mc){
        if(!mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("stableLab"))throw new AssertionError("sandbox only");
        try{Class.forName("dev.mcoo.time.flashback.ReplayProbe").getMethod("tick",Minecraft.class).invoke(null,mc);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
}
