package dev.mcoo.time.mixin;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;
import dev.mcoo.time.GameAudio;
import java.util.ArrayList;
import net.minecraft.client.sounds.AudioStream;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static org.lwjgl.openal.AL10.*;

@Mixin(Channel.class)
abstract class AudioChannel {
    @Shadow @Final private int source;
    @Shadow private AudioStream stream;
    @Unique private final ArrayList<GameAudio.Sample> time$initial=new ArrayList<>();
    @Unique private boolean time$playing;
    @Inject(method="attachStaticBuffer",at=@At("HEAD"))
    private void time$attach(SoundBuffer buffer,CallbackInfo ci){
        var sample=((GameAudio.Buffer)buffer).time$sample();if(sample!=null)time$initial.add(sample);
    }
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="pumpBuffers",at=@At(value="INVOKE",target="Lnet/minecraft/client/sounds/AudioStream;read(I)Ljava/nio/ByteBuffer;"))
    private java.nio.ByteBuffer time$stream(java.nio.ByteBuffer bytes){
        if(GameAudio.recording() && stream!=null){
            var sample=GameAudio.Sample.copy(bytes,stream.getFormat());
            if(time$playing)GameAudio.append(this,sample);else if(sample!=null)time$initial.add(sample);
        }
        return bytes;
    }
    @Inject(method="play",at=@At("RETURN"))
    private void time$play(CallbackInfo ci){
        if(GameAudio.recording())GameAudio.play(this,time$initial,alGetSourcef(source,AL_GAIN)*alGetListenerf(AL_GAIN),alGetSourcef(source,AL_PITCH),alGetSourcei(source,AL_LOOPING)!=0);
        time$playing=true;time$initial.clear();
    }
    @Inject(method={"setPitch","setVolume"},at=@At("RETURN"))
    private void time$update(float f,CallbackInfo ci){
        if(time$playing && GameAudio.recording())GameAudio.update(this,alGetSourcef(source,AL_GAIN)*alGetListenerf(AL_GAIN),alGetSourcef(source,AL_PITCH));
    }
    @Inject(method={"stop","destroy"},at=@At("HEAD"))
    private void time$stop(CallbackInfo ci){GameAudio.stop(this);time$playing=false;time$initial.clear();}
}
