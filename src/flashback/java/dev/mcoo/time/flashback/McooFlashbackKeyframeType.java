package dev.mcoo.time.flashback;

import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import dev.mcoo.time.McooCameraState;
import dev.mcoo.time.McooReplayState;

public final class McooFlashbackKeyframeType implements KeyframeType<McooFlashbackKeyframe> {
    public static final McooFlashbackKeyframeType INSTANCE=new McooFlashbackKeyframeType();
    private McooFlashbackKeyframeType(){}
    @Override public String id(){return McooFlashbackKeyframe.ID;}
    @Override public String name(){return "One Mcoo 镜头";}
    @Override public McooFlashbackKeyframe createDirect(){
        var s=McooReplayState.current();return new McooFlashbackKeyframe(s==null?McooCameraState.defaults():s,
                com.moulberry.flashback.keyframe.interpolation.InterpolationType.getDefault(),true,McooReplayState.film(),McooReplayState.filter());
    }
    @Override public KeyframeCreatePopup<McooFlashbackKeyframe> createPopup(){return null;}
    @Override public boolean supportsHandler(KeyframeHandler handler){return handler instanceof LensSampler;}
    @Override public Class<? extends KeyframeChange> keyframeChangeType(){return McooFlashbackChange.class;}

}
