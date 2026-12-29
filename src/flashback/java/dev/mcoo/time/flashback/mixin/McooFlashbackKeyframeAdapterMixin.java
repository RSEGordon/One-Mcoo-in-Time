package dev.mcoo.time.flashback.mixin;

import com.google.gson.JsonElement;
import dev.mcoo.time.flashback.PhotoKey;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.flashback.McooFlashbackKeyframe;
import dev.mcoo.time.flashback.FocusKeyframe;
import dev.mcoo.time.flashback.FilterKeyframe;
import dev.mcoo.time.ReplayFilter;
import dev.mcoo.time.ReplayFilm;
import dev.mcoo.time.flashback.FilmKeyframe;
import dev.mcoo.time.ReplayWhiteBalance;
import dev.mcoo.time.flashback.WhiteBalanceKeyframe;
import dev.mcoo.time.flashback.ExposureKeyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Type;

/** Keeps the optional track inside Flashback project JSON without touching base camera code. */
@Mixin(value=Keyframe.TypeAdapter.class,remap=false)
public final class McooFlashbackKeyframeAdapterMixin {
    @Inject(method="serialize(Lcom/moulberry/flashback/keyframe/Keyframe;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;",at=@At("HEAD"),cancellable=true,remap=false)
    private void oneMcoo$serialize(Keyframe keyframe,Type type,JsonSerializationContext context,CallbackInfoReturnable<JsonElement> cir){
        if(!(keyframe instanceof McooFlashbackKeyframe || keyframe instanceof FocusKeyframe || keyframe instanceof ExposureKeyframe || keyframe instanceof FilterKeyframe || keyframe instanceof WhiteBalanceKeyframe || keyframe instanceof FilmKeyframe))return;
        var json=new JsonObject();json.addProperty("type",keyframe.keyframeType().id());
        if(keyframe instanceof FocusKeyframe f)json.addProperty("metres",f.metres());
        else if(keyframe instanceof FilmKeyframe f)json.add("film",context.serialize(f.value(),ReplayFilm.class));
        else if(keyframe instanceof WhiteBalanceKeyframe wb)json.add("balance",context.serialize(wb.value(),ReplayWhiteBalance.class));
        else if(keyframe instanceof FilterKeyframe f)json.add("filter",context.serialize(f.value(),ReplayFilter.class));
        else if(keyframe instanceof ExposureKeyframe e){json.addProperty("number",e.number());json.addProperty("angle",e.angle());}
        else {
            var lens=(McooFlashbackKeyframe)keyframe;
            json.addProperty("enabled",lens.enabled());
            json.add("film",context.serialize(lens.film(),ReplayFilm.class));
            json.add("filter",context.serialize(lens.filter(),ReplayFilter.class));
            json.add("value",context.serialize(lens.value(),McooCameraState.class));
        }
        ((PhotoKey)keyframe).writeMetadata(json);
        json.add("interpolation_type",context.serialize(keyframe.interpolationType()));cir.setReturnValue(json);
    }
    @Inject(method="deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lcom/moulberry/flashback/keyframe/Keyframe;",at=@At("HEAD"),cancellable=true,remap=false)
    private void oneMcoo$deserialize(JsonElement element,Type type,com.google.gson.JsonDeserializationContext context,CallbackInfoReturnable<Keyframe> cir){
        if(!element.isJsonObject())return;
        var json=element.getAsJsonObject();if(!json.has("type"))return;
        String id=json.get("type").getAsString();
        var field=ExposureKeyframe.Field.byId(id);
        if(!McooFlashbackKeyframe.ID.equals(id) && !FocusKeyframe.ID.equals(id) && !FilterKeyframe.ID.equals(id) && !WhiteBalanceKeyframe.ID.equals(id) && !FilmKeyframe.ID.equals(id) && field==null)return;
        InterpolationType interpolation=context.deserialize(json.get("interpolation_type"),InterpolationType.class);
        if(interpolation==null)interpolation=InterpolationType.getDefault();
        if(FilmKeyframe.ID.equals(id)){
            var key=new FilmKeyframe(context.deserialize(json.get("film"),ReplayFilm.class));
            key.interpolationType(interpolation);cir.setReturnValue(PhotoKey.readMetadata(key,json));return;
        }
        if(WhiteBalanceKeyframe.ID.equals(id)){
            var key=new WhiteBalanceKeyframe(context.deserialize(json.get("balance"),ReplayWhiteBalance.class));
            key.interpolationType(interpolation);cir.setReturnValue(PhotoKey.readMetadata(key,json));return;
        }
        if(FilterKeyframe.ID.equals(id)){
            var key=new FilterKeyframe(context.deserialize(json.get("filter"),ReplayFilter.class));
            key.interpolationType(interpolation);cir.setReturnValue(PhotoKey.readMetadata(key,json));return;
        }
        if(field!=null){
            if(!json.has("number"))throw new JsonParseException("Missing One Mcoo exposure value");
            cir.setReturnValue(PhotoKey.readMetadata(new ExposureKeyframe(field,json.get("number").getAsDouble(),json.has("angle") && json.get("angle").getAsBoolean(),interpolation),json));return;
        }
        if(FocusKeyframe.ID.equals(id)){
            if(!json.has("metres"))throw new JsonParseException("Missing One Mcoo focus distance");
            cir.setReturnValue(PhotoKey.readMetadata(new FocusKeyframe(json.get("metres").getAsDouble(),interpolation),json));return;
        }
        McooCameraState value=context.deserialize(json.get("value"),McooCameraState.class);
        if(value==null)throw new JsonParseException("Missing One Mcoo lens state");
        cir.setReturnValue(PhotoKey.readMetadata(new McooFlashbackKeyframe(value,interpolation,!json.has("enabled") || json.get("enabled").getAsBoolean(),
                context.deserialize(json.get("film"),ReplayFilm.class),context.deserialize(json.get("filter"),ReplayFilter.class)),json));
    }
}
