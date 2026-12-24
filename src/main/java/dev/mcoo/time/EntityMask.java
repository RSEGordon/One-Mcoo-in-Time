package dev.mcoo.time;

import java.util.regex.Pattern;

/** Euphoria RGBA8 adapter. Keep the native 254 entity flag intact. */
public final class EntityMask {
    private EntityMask(){}
    public static boolean supported(){return IrisReplay.profileId().equals("EUPHORIA 1.11.6");}
    private static final Pattern OUTPUT=Pattern.compile(
            "gl_FragData\\s*\\[\\s*2\\s*\\]\\s*=\\s*vec4\\s*\\(\\s*smoothnessD\\s*,\\s*materialMask\\s*,");
    public static String prepare(String source){
        if(!supported() || source.contains("omtAnimal") || !source.contains("currentRenderedItemId")
                || !source.contains("emissionOld"))return source;
        var output=OUTPUT.matcher(source);
        if(!output.find())return source;
        return source.substring(0,output.start())+"""
                // Existing Euphoria mob IDs plus otherwise unmapped living entities.
                bool omtAnimal=entityId==51001 || entityId==50008 || entityId==50012 || entityId==50013
                    || entityId==50016 || entityId==50017 || (entityId>=50020 && entityId<=50068 && entityId%4==0)
                    || entityId==50080 || entityId==50084 || entityId==50100 || entityId==50104 || entityId==50108
                    || entityId==50116 || entityId==50120 || entityId==50124 || entityId==50152 || entityId==50204;
                if(omtAnimal && int(materialMask*255.1)==254 && smoothnessD==0.0 && emissionOld<=0.0 && currentRenderedItemId<=0)
                    smoothnessD=1.0/255.0;
                """+source.substring(output.start());
    }
}
