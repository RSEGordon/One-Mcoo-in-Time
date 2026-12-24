package dev.mcoo.time.mixin;

import dev.mcoo.time.EntityMask;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.MobCategory;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.irisshaders.iris.shaderpack.IdMap;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=IdMap.class,remap=false)
abstract class AnimalIds {
    @Inject(method="getEntityIdMap",at=@At("RETURN"),cancellable=true)
    private void time$animals(CallbackInfoReturnable<Object2IntFunction<NamespacedId>> result){
        var original=result.getReturnValue();
        if(original==null || !EntityMask.supported())return;
        result.setReturnValue(key->{
            int id=original.getInt(key);
            if(id>0 || !(key instanceof NamespacedId name) || !"minecraft".equals(name.getNamespace()))return id;
            if(name.getName().equals("mannequin") || name.getName().equals("player"))return 50016;
            // Villagers and other non-spawning living types also use MISC.
            if(switch(name.getName()){
                case "villager","wandering_trader","iron_golem","snow_golem","copper_golem",
                     "camel","cat","horse","donkey","mule","llama","trader_llama","skeleton_horse",
                     "zombie_horse","wolf","bat","bee","axolotl","tadpole","sniffer","happy_ghast" -> true;
                default -> false;
            })return 51001;
            var keyId=Identifier.tryParse(name.getName());
            if(keyId==null)return id;
            return BuiltInRegistries.ENTITY_TYPE.getOptional(keyId)
                    .filter(type->type.getCategory()!=MobCategory.MISC).isPresent()?51001:id;
        });
    }
}
