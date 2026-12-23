package dev.mcoo.time;

import java.util.Properties;

/** Named banks in camera.properties. Validate each field independently on upgrade. */
record CameraMemory(Properties data,String slot) {
    private String path(String key) {return "memory."+slot+"."+key;}
    void put(String key,Object value) {data.setProperty(path(key),value.toString());}
    boolean has(String key) {return data.containsKey(path(key));}
    String text(String key) {return data.getProperty(path(key),"");}
    int get(String key,int fallback,int min,int max) {
        try {return Math.clamp(Integer.parseInt(data.getProperty(path(key))),min,max);}
        catch(NumberFormatException absent) {return fallback;}
    }
    boolean flag(String key) {return Boolean.parseBoolean(data.getProperty(path(key)));}
    <E extends Enum<E>> E option(String key,E fallback) {
        try{return Enum.valueOf(fallback.getDeclaringClass(),data.getProperty(path(key),""));}
        catch(IllegalArgumentException invalid){return fallback;}
    }
}
