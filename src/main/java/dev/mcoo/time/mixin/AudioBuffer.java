package dev.mcoo.time.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.mcoo.time.GameAudio;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundBuffer.class)
abstract class AudioBuffer implements GameAudio.Buffer {
    @Unique private java.lang.ref.SoftReference<GameAudio.Sample> time$pcm;
    @Inject(method="<init>",at=@At("RETURN"))
    private void time$copy(ByteBuffer bytes,AudioFormat format,CallbackInfo ci){
        if(bytes.remaining()<=1024*1024 || GameAudio.recording())time$pcm=new java.lang.ref.SoftReference<>(GameAudio.Sample.copy(bytes,format));
    }
    public GameAudio.Sample time$sample(){return time$pcm==null?null:time$pcm.get();}
}
