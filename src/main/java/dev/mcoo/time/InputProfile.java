package dev.mcoo.time;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Per-pack, per-effective-option memory. Camera WB remains separate from the source gain. */
final class InputProfile {
    private final CameraMemory memory;
    final String id;
    private boolean reference;
    private int milliEv;
    private InputCalibration.Gain auto;

    static String key(String pack,Map<String,String> options){
        var canonical=new StringBuilder(pack);
        new TreeMap<>(options).forEach((name,value)->canonical.append('\n').append(name).append('=').append(value));
        return pack+"."+UUID.nameUUIDFromBytes(canonical.toString().getBytes(StandardCharsets.UTF_8));
    }
    InputProfile(Properties data,String id){
        this.id=id;
        memory=new CameraMemory(data,"hdr."+id);
        reference=memory.flag("reference");
        auto=InputCalibration.Gain.parse(memory.text("chartV1"));
        milliEv=memory.get("milliEv",0,-4000,4000);
    }
    // Auto temporarily replaces the manual source selection and gain. Undo restores both exactly.
    boolean reference(){return auto!=null || reference;}
    InputCalibration.Gain automatic(){return auto;}
    void automatic(InputCalibration.Gain value){
        memory.put("chartV1",value==null?"":value.encode());auto=value;
    }
    float channel(int c){return auto==null?gain():auto.scale(c);}
    float ev(int c){return (auto==null?level():auto.value(c))/1000f;}
    void reference(boolean enabled){memory.put("reference",enabled);reference=enabled;}
    void level(int value){
        if(Math.abs((long)value)>4000)throw new IllegalArgumentException();
        memory.put("milliEv",value);milliEv=value;
    }
    int level(){return reference && auto==null?milliEv:0;}
    float gain(){return (float)Math.pow(2,level()/1000.);}
    String label(){return id.substring(id.lastIndexOf('.')+1,id.lastIndexOf('.')+9);}
    String trimKey(){return id+(reference()?".reference":".original");}
}
