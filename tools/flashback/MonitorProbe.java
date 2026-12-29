package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.state.*;
import dev.mcoo.time.*;
import java.nio.file.Path;
import java.util.Set;
import static dev.mcoo.time.flashback.ReplayProbe.check;

/** Exercise the panel writers with and without Vector3 in the isolated replay client. */
final class MonitorProbe {
    static void test(Path dir) throws Exception {
        var state=new EditorState();
        var a=new McooCameraState("STANDARD",24,4,4,1./100,0,new ReplayExposure(ReplayExposure.Mode.M,false,100,0,0));
        var b=new McooCameraState("STANDARD",70,8,12,1./400,2,new ReplayExposure(ReplayExposure.Mode.M,false,400,0,0));
        LensPanel.put(state,0,a);LensPanel.put(state,20,b);
        var film=new ReplayFilm(ReplayFilm.STOCKS.getFirst(),75,125);
        var glass=new ReplayFilter(ReplayFilter.Kind.STAR,2,3);
        long stamp=state.acquireWrite();
        try{
            var track=state.getCurrentScene(stamp).keyframeTracks.getFirst();
            check(PhotoKey.channels(track),"new lens channel default");
            track.keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));
        }finally{state.release(stamp);}
        var mid=LensSampler.at(state,10);
        check(Math.abs(mid.aperture()-Math.sqrt(32))<1e-5 && Math.abs(mid.shutterSpeed()-.005)<1e-6 &&
                Math.abs(mid.exposure().iso()-200)<.001,"geometric midpoint "+mid);
        check(LensPanel.saveFocus(state,10,6,false),"save focus");
        var next=LensSampler.at(state,10);
        check(LensPanel.saveExposure(state,10,ExposureKeyframe.Field.IRIS,next.withExposure(7,.005,1,next.exposure())),"save iris");
        next=LensSampler.at(state,10);
        check(LensPanel.saveExposure(state,10,ExposureKeyframe.Field.EV,next.withExposure(7,.005,3,next.exposure())),"save EV");
        check(LensPanel.saveLook(state,10,film,null) && LensPanel.saveLook(state,10,null,glass),"save look");
        var file=dir.resolve("combined.json");state.save(file);
        var copy=EditorState.load(file).copy();
        stamp=copy.acquireWrite();
        try{
            var scene=copy.getCurrentScene(stamp);
            check(scene.keyframeTracks.size()==1,"unexpected split");
            var key=(PhotoKey)scene.keyframeTracks.getFirst().keyframesByTick.get(10);
            var mask=key.selected();
            check(mask.equals(Set.of("focus","iris","ev","stock","grain","halo","kind","grade","strength")),"mask "+mask);
            scene.undo(s->{});
        }finally{copy.release(stamp);}
        var undo=LensSampler.sample(copy,10);
        check(undo.filter.equals(ReplayFilter.NONE) && undo.film.equals(film),"undo glass only");
        stamp=copy.acquireWrite();
        try{copy.getCurrentScene(stamp).redo(s->{});}finally{copy.release(stamp);}
        var sample=LensSampler.sample(copy,10);
        var lens=sample.composed();
        check(lens.aperture()==7 && lens.focusDistance()==6 && lens.exposureCompensation()==3 &&
                sample.film.equals(film) && sample.filter.equals(glass),"reloaded key "+lens);
        check(LensSampler.sample(copy,9.9f).film.equals(ReplayFilm.OFF) && LensSampler.sample(copy,19).filter.equals(glass)
                && LensSampler.sample(copy,20).filter.equals(ReplayFilter.NONE),"held look");
        check(Math.abs(LensSampler.at(copy,5).focalLength()-35.5)<.001 &&
                Math.abs(LensSampler.at(copy,15).exposure().iso()-Math.sqrt(80000))<.001,"independent curves");
        LensPanel.focus(copy,0,2);LensPanel.filter(copy,0,ReplayFilter.NONE);
        LensPanel.saveFocus(copy,10,5,false);LensPanel.saveLook(copy,10,null,ReplayFilter.NONE);
        check(LensSampler.at(copy,10).focusDistance()==5 && LensSampler.sample(copy,10).filter.equals(ReplayFilter.NONE),"legacy priority");
        LensPanel.enable(copy,16,LensSampler.at(copy,16),false);
        check(LensSampler.at(copy,16)==null && LensSampler.at(copy,19)==null && LensSampler.at(copy,20)!=null &&
                Math.abs(LensSampler.at(copy,15).focalLength()-58.5)<.001,"sparse enable cut");
        System.out.println("STABLE combined lens, stops, JSON, history and legacy overrides OK; vector="+(PhotoKey.editor!=null));
    }
}
