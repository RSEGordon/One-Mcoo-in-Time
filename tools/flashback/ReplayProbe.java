package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.combo_options.*;
import com.moulberry.flashback.exporting.*;
import com.moulberry.flashback.keyframe.KeyframeRegistry;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.record.ReplayExporter;
import com.moulberry.flashback.state.*;
import dev.mcoo.time.*;
import net.minecraft.client.Minecraft;
import java.nio.file.*;
import static dev.mcoo.time.flashback.McooFlashbackKeyframeType.INSTANCE;

public final class ReplayProbe {
    private static int tick;
    private static Path recording,frames;
    private static final McooCameraState start=new McooCameraState("STANDARD",24,2.8,3,1./125,-1);
    private static final McooCameraState end=new McooCameraState("STANDARD",70,8,40,1./60,1);
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void keys(EditorState state){
        LensPanel.put(state,0,start);LensPanel.put(state,20,end);
        long stamp=state.acquireWrite();
        try{state.getCurrentScene(stamp).keyframeTracks.getFirst().keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));}
        finally{state.release(stamp);}
    }
    private static void test(Path dir){
        check(KeyframeRegistry.getTypes().stream().filter(t->t.id().equals(INSTANCE.id())).count()==1,"registry");
        var state=new EditorState();keys(state);Path file=dir.resolve("omt-editor.json");state.save(file);
        var copy=EditorState.load(file).copy();
        long edit=copy.acquireWrite();
        try{
            var scene=copy.getCurrentScene(edit);scene.undo(s->{});
            check(scene.keyframeTracks.getFirst().keyframesByTick.size()==1,"undo");
            scene.redo(s->{});check(scene.keyframeTracks.getFirst().keyframesByTick.size()==2,"redo");
        }finally{copy.release(edit);}
        for(var mode:InterpolationType.values()){
            var stamp=copy.acquireWrite();
            try{copy.getCurrentScene(stamp).keyframeTracks.getFirst().keyframesByTick.values().forEach(k->k.interpolationType(mode));}
            finally{copy.release(stamp);}
            var sample=LensSampler.at(copy,10);
            check(sample!=null && Double.isFinite(sample.aperture()) && sample.focalLength()>=24 && sample.focalLength()<=70,"interpolation "+mode);
            if(mode==InterpolationType.LINEAR)check(Math.abs(sample.focalLength()-47)<.001,"midpoint");
            if(mode==InterpolationType.HOLD)check(sample.equals(start),"hold");
        }
        check(LensSampler.at(copy,25).equals(end),"last");
        long stamp=copy.acquireWrite();
        try{copy.getCurrentScene(stamp).keyframeTracks.getFirst().enabled=false;}finally{copy.release(stamp);}
        check(LensSampler.at(copy,10)==null,"disabled");
        System.out.println("STABLE Flashback registry, JSON, project copy, interpolation and disabled track OK");
        check(LensPanel.focus(state,5,2) && LensPanel.focus(state,15,10),"add focus track");
        long lock=state.acquireWrite();
        try{
            var scene=state.getCurrentScene(lock);
            check(scene.keyframeTracks.size()==2 && scene.keyframeTracks.getFirst().keyframesByTick.size()==2,"focus modified lens keys");
            scene.keyframeTracks.getLast().keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));
        }finally{state.release(lock);}
        state.save(file);var focused=EditorState.load(file).copy();
        var midpoint=LensSampler.at(focused,10);
        check(Math.abs(midpoint.focusDistance()-10./3)<1e-4 && midpoint.focalLength()==47 && midpoint.exposureCompensation()==0,"independent focus interpolation");
        check(LensSampler.at(focused,0).equals(start) && LensSampler.at(focused,20).equals(end.focused(10)),"focus boundaries");
        lock=focused.acquireWrite();
        try{focused.getCurrentScene(lock).keyframeTracks.getLast().enabled=false;}finally{focused.release(lock);}
        check(LensSampler.at(focused,10).focusDistance()==21.5,"restore lens focus");
        System.out.println("STABLE independent focus track, JSON, dioptres and fallback OK");
    }
    public static void tick(Minecraft mc)throws Exception{
        if(tick>=145 && !Flashback.isInReplay())return;
        if(Flashback.isExporting())return;
        var root=mc.gameDirectory.toPath().toAbsolutePath().normalize();
        switch(++tick){
            case 30 -> test(root);
            case 45 -> {
                var server=mc.getSingleplayerServer();server.execute(()->{
                    var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
                    server.getCommands().performPrefixedCommand(src,"tp @s 1700.5 270 214.5 0 0");
                    server.getCommands().performPrefixedCommand(src,"fill 1695 268 213 1705 275 220 air");
                    server.getCommands().performPrefixedCommand(src,"fill 1699 270 227 1701 272 227 sea_lantern");
                    server.getCommands().performPrefixedCommand(src,"fill 1697 268 227 1697 274 227 red_concrete");
                    server.getCommands().performPrefixedCommand(src,"time set day");
                });
            }
            case 80 -> {Flashback.startRecordingReplay();check(Flashback.RECORDER!=null,"start replay "+Flashback.getRecordingIncompatibleMods());}
            case 135 -> {
                var recorder=Flashback.RECORDER;Flashback.RECORDER=null;recorder.endTickWithContext(true);
                recording=root.resolve("probe-"+System.currentTimeMillis()+".zip");
                ReplayExporter.export(recorder.finish(),recording,"OMT lab");check(Files.isRegularFile(recording),"recording");
                System.out.println("STABLE replay created");
            }
            case 145 -> Flashback.openReplayWorld(recording);
            case 180 -> {
                var state=EditorStateManager.getCurrent();check(state!=null,"editor");keys(state);
                LensPanel.focus(state,0,3);LensPanel.focus(state,20,12);
                long stamp=state.acquireWrite();
                try{
                    var camera=new KeyframeTrack(CameraKeyframeType.INSTANCE);
                    for(int tick:new int[]{0,25})camera.keyframesByTick.put(tick,new CameraKeyframe(new org.joml.Vector3d(1700.5,270,214.5),0,0,0));
                    state.getCurrentScene(stamp).keyframeTracks.add(camera);
                }finally{state.release(stamp);}
                var server=Flashback.getReplayServer();server.replayPaused=true;server.goToReplayTick(10);
            }
            case 215 -> {
                var s=McooReplayState.current();check(s!=null,"active sampling");
                System.out.println("STABLE replay "+s+" FOV="+mc.gameRenderer.mainCamera().getFov());
                check(Math.abs(s.focalLength()-47)<.01,"replay midpoint");
                check(Math.abs(mc.gameRenderer.mainCamera().getFov()-s.verticalFov(16./9))<.1,"FOV");
                check(Viewfinder.active()==null,"camera UI opened");
                System.out.println("STABLE replay camera "+mc.gameRenderer.mainCamera().position());
                net.minecraft.client.Screenshot.grab(mc.gameDirectory,"replay114.png",mc.gameRenderer.mainRenderTarget(),1,c->{});
                var state=EditorStateManager.getCurrent();long stamp=state.acquireWrite();
                try{state.getCurrentScene(stamp).keyframeTracks.getFirst().enabled=false;}finally{state.release(stamp);}
            }
            case 222 -> {
                check(McooReplayState.current()==null && Math.abs(mc.gameRenderer.mainCamera().getFov()-24.34)>1,"FOV restored");
                var state=EditorStateManager.getCurrent();long stamp=state.acquireWrite();
                try{state.getCurrentScene(stamp).keyframeTracks.getFirst().enabled=true;}finally{state.release(stamp);}
            }
            case 230 -> {
                frames=Files.createTempDirectory(root,"probe-frames-");
                var settings=new ExportSettings("OMT lab",EditorStateManager.getCurrent().copy(),mc.player.position(),0,0,640,360,0,20,
                        ExportProjection.PERSPECTIVE,1,10,false,false,VideoContainer.PNG_SEQUENCE,VideoCodec.PNG,"png",0,false,false,true,false,null,frames,"frame_%04d");
                Flashback.EXPORT_JOB=new ExportJob(settings);
            }
            case 260 -> {
                try(var list=Files.list(frames)){
                    var files=list.filter(p->p.toString().endsWith(".png")).sorted().toList();check(files.size()==10,"PNG export");
                    var first=javax.imageio.ImageIO.read(files.getFirst().toFile());var last=javax.imageio.ImageIO.read(files.getLast().toFile());
                    check(first.getWidth()==640 && first.getHeight()==360,"output shape");
                    int changes=0;for(int y=0;y<360;y++)for(int x=0;x<640;x++)if(first.getRGB(x,y)!=last.getRGB(x,y))changes++;
                    check(changes>1000,"unchanged output");
                }
                System.out.println("STABLE export "+frames.getFileName());System.out.println("STABLE done");mc.stop();
            }
        }
    }
}
