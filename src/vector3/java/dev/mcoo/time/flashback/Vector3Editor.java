package dev.mcoo.time.flashback;

import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.channel.*;
import ml.mypals.vectorthree.fb.curve.SpeedCurves;
import ml.mypals.vectorthree.fb.prefab.PrefabGroups;
import ml.mypals.vectorthree.fb.timeline.TrackManagement;
import ml.mypals.vectorthree.fb.loop.TrackRepeat;
import java.util.*;

/** Loaded only for Flashback + Vector3. No duplicate key types or editor-owned camera state. */
public final class Vector3Editor implements PhotoKey.Editor {
    public Vector3Editor(){
        dev.mcoo.time.McooReplayState.lateLights(ml.mypals.vectorthree.mc.light.LightRenderer::hasLights);
        for(var fields:PhotoChannels.ALL)Channels.register(fields.type,new Spec(fields));
    }
    private record Spec(PhotoChannels fields) implements ChannelSpec<KeyframeChange> {
        public List<String> channels(Collection<Keyframe> keys){return fields.fields;}
        public String label(String id){return fields.labels.getOrDefault(id,id);}
        public KeyframeChange result(KeyframeChange change){return change;}
        public KeyframeChange change(KeyframeChange value){return value;}
        public boolean same(KeyframeChange a,KeyframeChange b,String id){return PhotoChannels.same(a,b,id);}
        public KeyframeChange compose(KeyframeChange base,Map<String,KeyframeChange> by){
            return PhotoChannels.compose(base,by);
        }
        public Keyframe keyframe(KeyframeChange value,Keyframe template){
            var key=PhotoChannels.key(value);
            key.interpolationType(template.interpolationType());
            PrefabGroups.tag(key,PrefabGroups.groupOf(template));
            return key;
        }
    }
    public boolean marking(){return ChannelRows.active();}
    public void mark(String id){ChannelRows.mark(id);}
    public boolean enabled(KeyframeTrack track){return Channels.enabled(track);}
    public void enable(KeyframeTrack track,boolean on){Channels.setEnabled(track,on);}
    public boolean repeating(KeyframeTrack track){return TrackRepeat.of(track)!=TrackRepeat.NONE;}
    public boolean locked(KeyframeTrack track){return TrackManagement.locked(track);}
    public Set<String> mask(PhotoKey key){return ChannelMasks.of(key);}
    public void mask(PhotoKey key,Set<String> ids){ChannelMasks.set(key,ids);}
    public void write(PhotoKey key,JsonObject json){
        ChannelMasks.write(key,json);
        SpeedCurves.write(key,json);
        PrefabGroups.writeGroup(key,json);
    }
    public void read(PhotoKey key,JsonObject json){
        ChannelMasks.read(key,json);
        SpeedCurves.read(key,json);
        PrefabGroups.readGroup(key,json);
    }
    public void copy(PhotoKey from,PhotoKey to){
        ChannelMasks.set(to,ChannelMasks.of(from));
        SpeedCurves.set(to,SpeedCurves.of(from));
        PrefabGroups.tag(to,PrefabGroups.groupOf(from));
    }
}
