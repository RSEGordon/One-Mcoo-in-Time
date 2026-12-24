package dev.mcoo.time;

import java.util.regex.Pattern;

/** Euphoria 1.11.6 terrain adapter. Only use free mask slots on untagged terrain. */
public final class PlantMask {
    private PlantMask(){}
    private static final Pattern OUTPUT=Pattern.compile(
            "gl_FragData\\s*\\[\\s*1\\s*\\]\\s*=\\s*vec4\\s*\\(\\s*smoothnessD\\s*,\\s*materialMask\\s*,");
    public static String prepare(String source){
        if(!IrisReplay.profileId().equals("EUPHORIA 1.11.6") || !source.contains("glColor")
                || !source.contains("int mat") || source.contains("omtPlant"))return source;
        var out=OUTPUT.matcher(source);
        if(!out.find())return source;
        return source.substring(0,out.start())+"""
                float omtPlant=0.0;
                if(materialMask==0.0){
                    if((mat==10132 || mat==10133) && glColor.b<0.999) omtPlant=245.0;
                    else if(mat==10924 || mat==10925 || mat==10923 || mat==10927) omtPlant=246.0;
                    else if(mat==10005 || mat==10021 || mat==10039 || mat==10753) omtPlant=247.0;
                    else if(mat==10001 || mat==10349 || mat==11009 || mat==10629 || mat==10632) omtPlant=248.0;
                    else if(mat==10003 || mat==10019 || mat==10023 || mat==10521 || mat==10015) omtPlant=249.0;
                    if(omtPlant>0.0) materialMask=omtPlant/255.0;
                }
                """+source.substring(out.start());
    }
}
