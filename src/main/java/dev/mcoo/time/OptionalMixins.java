package dev.mcoo.time;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import java.util.List;
import java.util.Set;

public final class OptionalMixins implements IMixinConfigPlugin {
    public boolean shouldApplyMixin(String target,String mixin){
        var loader=FabricLoader.getInstance();
        if(mixin.endsWith(".SkySourceMixin") || mixin.endsWith(".SkyUniformsMixin")
                || mixin.endsWith(".SkyPipelineMixin") || mixin.endsWith(".SkyMeshMixin"))
            return loader.isModLoaded("flashback") && loader.isModLoaded("iris");
        if(mixin.endsWith(".ReplayFontMixin"))return loader.getModContainer("flashback")
                .map(m->m.getMetadata().getVersion().getFriendlyString().split("[+]")[0].equals("0.43.6")).orElse(false);
        if(mixin.endsWith(".ReplayVoxyStorageMixin"))return loader.isModLoaded("flashback") && loader.isModLoaded("voxy");
        if(mixin.endsWith(".StandalonePhotoTrackMixin"))return loader.isModLoaded("flashback") && !loader.isModLoaded("vector3");
        if(mixin.endsWith(".ReplayRayMixin"))return loader.isModLoaded("flashback")
                && (target.startsWith("com.moulberry.") || loader.isModLoaded("vector3"));
        if(mixin.endsWith(".Vector3OverlayMixin") || mixin.endsWith(".Vector3OverlayAlphaMixin"))
            return loader.isModLoaded("flashback") && loader.isModLoaded("vector3") && loader.isModLoaded("emergency_exit");
        if(mixin.endsWith(".Vector3LightingMixin") || mixin.endsWith(".Vector3LensMenuMixin") || mixin.endsWith(".Vector3AlbedoMixin")
                || mixin.endsWith(".Vector3DispatcherAccessor") || mixin.endsWith(".Vector3FrameAccessor"))
            return loader.isModLoaded("flashback") && loader.isModLoaded("vector3");
        if(mixin.endsWith(".FlashbackLensMenuMixin"))return loader.isModLoaded("flashback") && !loader.isModLoaded("vector3");
        if(mixin.startsWith("dev.mcoo.time.flashback.mixin."))return loader.isModLoaded("flashback");
        if(target.startsWith("me.cortex.voxy."))return loader.isModLoaded("voxy");
        if(target.startsWith("ml.mypals.litematicapass."))return loader.isModLoaded("litematicapass");
        if(target.startsWith("ml.mypals.exit."))return loader.isModLoaded("emergency_exit");
        if(target.startsWith("dev.flymetothemcoo."))return loader.isModLoaded("flymetothemcoo");
        return !target.startsWith("net.irisshaders.") || loader.isModLoaded("iris");
    }
    public void onLoad(String pack){}
    public String getRefMapperConfig(){return null;}
    public void acceptTargets(Set<String> targets,Set<String> others){}
    public List<String> getMixins(){return null;}
    public void preApply(String target,ClassNode node,String name,IMixinInfo info){}
    public void postApply(String target,ClassNode node,String name,IMixinInfo info){}
}
