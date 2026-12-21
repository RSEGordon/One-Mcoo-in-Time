package dev.mcoo.time;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import javax.sound.sampled.AudioFormat;

/** A separate stereo mix of Minecraft channels. Never opens an OS capture device. */
public final class GameAudio {
    public interface Buffer { Sample time$sample(); }
    static final int RATE=48000;
    private static volatile GameAudio active;
    private final long start;
    private final Map<Object,Voice> voices=new IdentityHashMap<>();
    private final ArrayList<Voice> tails=new ArrayList<>();
    private long written;
    private final float[] mix=new float[4096];
    private final byte[] packed=new byte[8192];
    public record Sample(short[] data,int channels,float rate) {
        public static Sample copy(ByteBuffer bytes,AudioFormat format){
            if(bytes==null || bytes.remaining()==0 || bytes.remaining()>8*1024*1024 || format.getSampleSizeInBits()!=16
                    || format.getChannels()<1 || format.getChannels()>2 || format.getSampleRate()<=0)return null;
            var b=bytes.duplicate().order(format.isBigEndian()?ByteOrder.BIG_ENDIAN:ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            short[] data=new short[b.remaining()];b.get(data);
            return new Sample(data,format.getChannels(),format.getSampleRate());
        }
    }
    private static final class Voice {
        final Deque<Sample> samples=new ArrayDeque<>();
        final long first;
        long last=Long.MAX_VALUE;
        double cursor;
        float gain,pitch;
        boolean looping;
        Voice(long first,float gain,float pitch,boolean looping){this.first=first;this.gain=gain;this.pitch=pitch;this.looping=looping;}
        void add(float[] mix,long offset,int frames){
            for(int i=(int)Math.clamp(first-offset,0,frames);i<frames && offset+i<last;i++){
                Sample s=samples.peek();if(s==null)return;
                int length=s.data.length/s.channels;
                if(cursor>=length){
                    cursor-=length;
                    if(!looping || length==0)samples.remove();
                    i--;continue;
                }
                int j=(int)cursor*s.channels;
                mix[i*2]+=s.data[j]*gain;mix[i*2+1]+=s.data[j+s.channels-1]*gain;
                cursor+=s.rate*pitch/RATE;
            }
        }
    }
    GameAudio(long time){start=time;active=this;}
    private long now(){return (System.nanoTime()-start)*RATE/1_000_000_000L;}
    public static boolean recording(){return active!=null;}
    public static void play(Object source,Collection<Sample> samples,float volume,float pitch,boolean loop){
        var a=active;if(a==null || samples.isEmpty())return;
        synchronized(a){
            if(a.voices.size()>=128)return;
            var v=new Voice(a.now(),volume,pitch,loop);v.samples.addAll(samples);a.voices.put(source,v);
        }
    }
    public static void append(Object source,Sample sample){
        var a=active;if(a==null || sample==null)return;
        synchronized(a){var v=a.voices.get(source);if(v!=null && v.samples.size()<8)v.samples.add(sample);}
    }
    public static void stop(Object source){
        var a=active;if(a==null)return;
        synchronized(a){var v=a.voices.remove(source);if(v!=null){v.last=a.now();if(v.last>a.written && a.tails.size()<128)a.tails.add(v);}}
    }
    public static void update(Object source,float gain,float pitch){
        var a=active;if(a==null)return;
        synchronized(a){var v=a.voices.get(source);if(v!=null){v.gain=gain;v.pitch=pitch;}}
    }
    void detach(){if(active==this)active=null;}
    void writeUntil(OutputStream out,long end)throws IOException {
        while(written<end){
            int frames=(int)Math.min(end-written,mix.length/2);
            Arrays.fill(mix,0);
            synchronized(this){
                for(var v:voices.values())v.add(mix,written,frames);
                for(var v:tails)v.add(mix,written,frames);
                written+=frames;tails.removeIf(v->v.last<=written);
            }
            for(int i=0;i<frames*2;i++){
                int value=Math.clamp(Math.round(mix[i]),-32768,32767);
                packed[i*2]=(byte)value;packed[i*2+1]=(byte)(value>>8);
            }
            out.write(packed,0,frames*4);
        }
    }
}
