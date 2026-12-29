package dev.mcoo.time.flashback;

import com.google.gson.*;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.*;
import imgui.moulberry90.ImGui;
import net.fabricmc.loader.api.FabricLoader;
import java.util.*;
import java.util.function.Consumer;

/** Flashback owns track IDs and interpolation. Optional editor metadata travels with copies and history. */
public abstract class PhotoKey extends Keyframe {
    public interface PortableTrack {
        boolean omt$perChannel();
        void omt$perChannel(boolean enabled);
    }
    interface Editor {
        void write(PhotoKey key,JsonObject json);
        void read(PhotoKey key,JsonObject json);
        void copy(PhotoKey from,PhotoKey to);
        void mark(String channel);
        boolean marking();
        boolean locked(KeyframeTrack track);
        boolean enabled(KeyframeTrack track);
        boolean repeating(KeyframeTrack track);
        void enable(KeyframeTrack track,boolean on);
        Set<String> mask(PhotoKey key);
        void mask(PhotoKey key,Set<String> ids);
    }
    static Editor editor;
    static void install(){
        if(!FabricLoader.getInstance().isModLoaded("vector3"))return;
        try{
            editor=(Editor)Class.forName("dev.mcoo.time.flashback.Vector3Editor").getDeclaredConstructor().newInstance();
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info("Vector3 photography channels registered");
        }catch(ReflectiveOperationException | LinkageError e){
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Vector3 channel API unavailable, using Flashback controls",e);
        }
    }
    public static void defaultChannels(KeyframeTrack track){
        if(track.keyframeType==McooFlashbackKeyframeType.INSTANCE)channels(track,true);
    }
    static void channels(KeyframeTrack track,boolean enabled){
        if(editor!=null)editor.enable(track,enabled);
        else if(track instanceof PortableTrack p)p.omt$perChannel(enabled);
    }
    static boolean channels(KeyframeTrack track){
        return editor!=null?editor.enabled(track):track instanceof PortableTrack p && p.omt$perChannel();
    }
    public static float sampleTime(KeyframeTrack track,float tick){
        var keys=track.keyframesByTick;
        if(keys.isEmpty() || tick<=keys.lastKey() || !(keys.lastEntry().getValue() instanceof PhotoKey)
                || !channels(track) || (editor!=null && editor.repeating(track)))return tick;
        // Returning null would make Flashback hold the raw last key, including its unkeyed values.
        return keys.lastKey();
    }
    static boolean locked(KeyframeTrack track){return editor!=null && editor.locked(track);}
    static boolean marking(){return editor!=null && editor.marking();}
    static void mark(String channel){if(editor!=null)editor.mark(channel);}

    private Set<String> fields;
    private String group;
    private Curve curve;
    public final void writeMetadata(JsonObject json){
        if(editor!=null){editor.write(this,json);return;}
        if(group!=null)json.addProperty("vector3_group",group);
        if(fields!=null){
            var array=new JsonArray();fields.forEach(array::add);json.add("vector3_channels",array);
        }
        if(curve!=null)json.add("vector3_curve",GSON.toJsonTree(curve));
    }
    public static <T extends PhotoKey> T readMetadata(T key,JsonObject json){
        if(editor!=null)editor.read(key,json);
        else ((PhotoKey)key).readPortable(json);
        return key;
    }
    private void readPortable(JsonObject json){
        if(json.has("vector3_group"))group=json.get("vector3_group").getAsString();
        if(json.has("vector3_channels") && json.get("vector3_channels").isJsonArray()){
            var ids=new LinkedHashSet<String>();
            for(var id:json.getAsJsonArray("vector3_channels"))if(id.isJsonPrimitive())ids.add(id.getAsString());
            fields=Set.copyOf(ids);
        }
        if(json.has("vector3_curve")){
            try{
                var c=GSON.fromJson(json.get("vector3_curve"),Curve.class);
                if(c!=null && c.points!=null && c.points.size()>1 && !c.points.contains(null))curve=c;
            }catch(JsonParseException ignored){}
        }
    }
    final <T extends PhotoKey> T copyMetadata(T target){
        if(editor!=null)editor.copy(this,target);
        else {
            PhotoKey key=target;key.fields=fields;key.group=group;key.curve=curve;
        }
        return target;
    }
    final void select(Set<String> ids){
        if(editor==null)fields=ids==null?null:Set.copyOf(ids);else editor.mask(this,ids);
    }
    final Set<String> selected(){return editor==null?fields:editor.mask(this);}
    final void markEdited(KeyframeChange previous){
        var mask=selected();
        var spec=PhotoChannels.of(keyframeType());
        if(mask==null || spec==null)return;
        var next=new LinkedHashSet<>(mask);
        var result=createChange();
        for(var id:spec.fields)if(!PhotoChannels.same(previous,result,id))next.add(id);
        select(next);
    }

    @Override public final void renderEditKeyframe(Consumer<Consumer<Keyframe>> update){
        if(editor==null && fields!=null && PhotoChannels.of(keyframeType())!=null){
            var spec=PhotoChannels.of(keyframeType());
            ImGui.textWrapped("本帧属性 · "+String.join("、",spec.fields.stream().filter(fields::contains).map(spec.labels::get).toList()));
            if(ImGui.smallButton("记录全部属性"))update.accept(k->((PhotoKey)k).fields=null);
        }
        if(editor==null && curve!=null && ImGui.smallButton("移除自定义速度曲线"))update.accept(k->((PhotoKey)k).curve=null);
        edit(updateFn->update.accept(k->{
            var key=(PhotoKey)k;
            var before=key.createChange();
            updateFn.accept(k);
            key.markEdited(before);
        }));
    }
    abstract void edit(Consumer<Consumer<Keyframe>> update);

    // Evaluate the same sparse properties on a plain Flashback installation. Temporary tracks are
    // ordinary Flashback tracks, so variable tick rates and all native interpolation types still work.
    public static KeyframeChange sample(KeyframeTrack track,float at,RealTimeMapping mapping){
        var keys=track.keyframesByTick;
        var spec=PhotoChannels.of(track.keyframeType);
        if(spec==null || keys.isEmpty() || at<keys.firstKey() ||
                keys.values().stream().noneMatch(k->k instanceof PhotoKey p && p.fields!=null))return null;
        var full=new KeyframeTrack(track.keyframeType);
        ((PortableTrack)full).omt$perChannel(false);
        full.keyframesByTick=keys;
        var base=full.createKeyframeChange(Math.min(at,keys.lastKey()),mapping);
        if(base==null)return null;
        var samples=new HashMap<String,KeyframeChange>();
        for(String id:spec.fields){
            var sub=new KeyframeTrack(track.keyframeType);
            ((PortableTrack)sub).omt$perChannel(false);
            keys.forEach((tick,key)->{
                var mask=((PhotoKey)key).fields;
                if(mask==null || mask.contains(id))sub.keyframesByTick.put(tick,key);
            });
            var subset=sub.keyframesByTick;
            if(subset.isEmpty() || subset.size()==keys.size())continue;
            float tick=Math.clamp(at,subset.firstKey(),subset.lastKey());
            var change=sub.createKeyframeChange(tick,mapping);
            if(change!=null)samples.put(id,change);
        }
        return PhotoChannels.compose(base,samples);
    }

    private static final Gson GSON=new Gson();
    private record Point(float x,float y,float inDx,float inDy,float outDx,float outDy){}
    private record Curve(List<Point> points){
        static float cubic(float a,float b,float c,float d,float t){
            float v=1-t;
            return v*v*v*a+3*v*v*t*b+3*v*t*t*c+t*t*t*d;
        }
        float at(float x){
            int i=1;
            while(i<points.size()-1 && points.get(i).x<x)i++;
            Point a=points.get(i-1),b=points.get(i);
            float lo=0,hi=1;
            for(int n=0;n<24;n++){
                float t=(lo+hi)*.5f;
                float mid=cubic(a.x,a.x+a.outDx,b.x+b.inDx,b.x,t);
                if(mid<x)lo=t;else hi=t;
            }
            return cubic(a.y,a.y+a.outDy,b.y+b.inDy,b.y,(lo+hi)*.5f);
        }
    }
    public final boolean curved(){return curve!=null;}
    public final float amount(float t){return curve==null?t:curve.at(t);}
}
