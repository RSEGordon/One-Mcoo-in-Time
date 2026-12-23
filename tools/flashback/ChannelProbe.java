package dev.mcoo.time.flashback;

import com.google.gson.*;
import com.moulberry.flashback.state.*;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import dev.mcoo.time.*;
import java.nio.file.*;
import java.util.*;
import static dev.mcoo.time.flashback.ReplayProbe.check;

/** Share the same project across two isolated launches, first with Vector3 and then without it. */
final class ChannelProbe {
    static void test(Path dir)throws Exception{
        var project=dir.resolve("omt-vector3.json");
        boolean vector=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vector3");
        check(vector==(PhotoKey.editor!=null),"Vector3 bridge not loaded");
        if(vector){
            var state=new EditorState();
            var exp=new ReplayExposure(ReplayExposure.Mode.M,false,400,0,180);
            var start=new McooCameraState("STANDARD",24,4,3,1./60,0,exp);
            var middle=new McooCameraState("STANDARD",67,11,1,1./60,3,exp).withGate(McooCameraState.Gate.MFT);
            var end=new McooCameraState("STANDARD",70,8,17,1./60,2,exp).withGate(McooCameraState.Gate.APS_C);
            LensPanel.put(state,0,start);LensPanel.put(state,10,middle);LensPanel.put(state,20,end);
            long stamp=state.acquireWrite();
            try{
                var track=state.getCurrentScene(stamp).keyframeTracks.getFirst();
                PhotoKey.editor.enable(track,true);
                check(PhotoKey.editor.enabled(track),"native channels not registered");
                track.keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));
                var key=(PhotoKey)track.keyframesByTick.get(10);
                PhotoKey.editor.mask(key,Set.of("iris"));
                PhotoKey.readMetadata(key,JsonParser.parseString("""
                    {"vector3_group":"omt-test","vector3_curve":{"points":[
                      {"x":0,"y":0,"outDx":0.42,"outDy":0},{"x":1,"y":1,"inDx":-0.33333334,"inDy":-0.33333334}]}}
                    """).getAsJsonObject());
                check(PhotoKey.editor.mask((PhotoKey)key.copy()).equals(Set.of("iris")),"copy mask");
            }finally{state.release(stamp);}
            state.save(project);
        }else if(!Files.exists(project))return;
        var state=EditorState.load(project).copy();
        var at=LensSampler.at(state,10);
        check(Math.abs(at.focalLength()-47)<.001 && at.aperture()==11 && at.focusDistance()==10
            && at.gate()==McooCameraState.Gate.AUTO && at.exposureCompensation()==1,"sparse iris "+at);
        check(LensSampler.at(state,20).gate()==McooCameraState.Gate.APS_C,"sensor cut");
        var sample=LensSampler.at(state,15);
        check(sample.aperture()>9.9 && sample.aperture()<10.2 && Math.abs(sample.focalLength()-58.5)<.001,"curve "+sample);
        var file=dir.resolve(vector?"omt-vector-copy.json":"omt-native-copy.json");state.save(file);
        String json=Files.readString(file);
        for(String field:List.of("vector3_channels","vector3_group","vector3_curve","vector3$perChannel"))
            check(json.contains(field),"missing "+field);
        LensPanel.put(state,10,at.withExposure(9,at.shutterSpeed(),at.exposureCompensation(),at.exposure()));
        check(LensSampler.at(state,10).aperture()==9,"editing imported key");
        var stamp=state.acquireWrite();
        try{state.getCurrentScene(stamp).undo(s->{});}finally{state.release(stamp);}
        check(LensSampler.at(state,10).equals(at),"channel undo");
        // A key with only ND must not change focal length or end a curve at the wrong value.
        var end=LensSampler.at(state,20);
        var nd=new ReplayExposure(end.exposure().mode(),false,400,3,180);
        var stale=new McooCameraState("STANDARD",24,4,3,1./60,0,nd);
        var tail=new McooFlashbackKeyframe(stale,InterpolationType.LINEAR);
        tail.select(Set.of("nd"));
        stamp=state.acquireWrite();
        try{state.getCurrentScene(stamp).setKeyframe(0,30,tail);}finally{state.release(stamp);}
        for(float t:new float[]{30,31,60}){
            var held=LensSampler.at(state,t);
            check(held!=null && held.focalLength()==70 && held.exposure().nd()==3 && held.gate()==end.gate(),"partial tail "+t+" "+held);
        }
        var prev=LensSampler.at(state,5);
        var changed=prev.withExposure(6,prev.shutterSpeed(),prev.exposureCompensation(),prev.exposure());
        LensPanel.editLens(state,5,prev,changed,"iris");
        stamp=state.acquireRead();
        try{
            var item=(PhotoKey)state.getCurrentScene(stamp).keyframeTracks.getFirst().keyframesByTick.get(5);
            check(Set.of("iris").equals(item.selected()),"panel inserted extra keys "+item.selected());
        }finally{state.release(stamp);}
        check(Math.abs(LensSampler.at(state,5).focalLength()-35.5)<.001,"zoom after panel edit");
        LensPanel.exposure(state,0,ExposureKeyframe.Field.IRIS,prev.withExposure(8,1./60,0,prev.exposure()));
        check(LensSampler.at(state,5).aperture()==8,"independent iris must win");
        System.out.println("STABLE portable channels vector="+vector+" iris="+sample.aperture()+" zoom="+sample.focalLength());
    }
}
