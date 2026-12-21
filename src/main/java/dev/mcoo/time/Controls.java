package dev.mcoo.time;

import static org.lwjgl.glfw.GLFW.*;

/** Fn slots are positions, not Setting ordinals. Photo and movie banks are independent. */
final class Controls {
    static final String[] BUTTONS={"未分配","测光锁定","峰值显示","放大检查","快捷菜单","照片回放","镜头","构图线","对焦回中","斑马线","感光度","白平衡","器材库","菜单"};
    private static final int[] KEYS={0,GLFW_KEY_U,GLFW_KEY_K,GLFW_KEY_Z,GLFW_KEY_X,GLFW_KEY_BACKSPACE,GLFW_KEY_L,GLFW_KEY_G,GLFW_KEY_HOME,GLFW_KEY_GRAVE_ACCENT,GLFW_KEY_I,GLFW_KEY_W,GLFW_KEY_B,GLFW_KEY_TAB};
    private final CameraMemory store;
    private final int[][] slots=new int[2][12];
    private final int[] buttons=new int[5];
    Controls(CameraKit kit){
        store=new CameraMemory(kit.memory,"controls");
        for(int b=0;b<2;b++)for(int i=0;i<12;i++)slots[b][i]=store.get("fn"+b+"."+i,i,0,itemCount(b)-1);
        for(int i=0;i<5;i++)buttons[i]=store.get("key"+i,0,0,KEYS.length-1);
    }
    int button(int index){return buttons[index];}
    void assign(int index,int action){buttons[index]=action;store.put("key"+index,action);}
    int mapped(int key){
        if(key!=GLFW_KEY_0 && (key<GLFW_KEY_6 || key>GLFW_KEY_9))return key;
        int index=key==GLFW_KEY_0?4:key-GLFW_KEY_6;
        int code=KEYS[buttons[index]];return code==0?key:code;
    }
    private int bank(Viewfinder v){return v.session.dial==CameraMenu.Dial.PHOTO?0:1;}
    private java.util.List<SettingId> options(int bank){return bank==0?SettingId.PHOTO:SettingId.VIDEO;}
    private int itemCount(int bank){return options(bank).size();}
    SettingId item(Viewfinder v,int i){int b=bank(v);return options(b).get(slots[b][i]);}
    void edit(Viewfinder v,int delta){
        int b=bank(v),i=v.selected;
        int next=Math.floorMod(slots[b][i]+delta,itemCount(b));
        for(int j=0;j<12;j++)if(slots[b][j]==next) {slots[b][j]=slots[b][i];break;}
        slots[b][i]=next;
        for(int j=0;j<12;j++)store.put("fn"+b+"."+j,slots[b][j]);
        v.overlay.invalidate();
    }
    void reset(Viewfinder v){
        int b=bank(v);
        for(int j=0;j<12;j++){slots[b][j]=j;store.put("fn"+b+"."+j,j);}
        v.overlay.invalidate();
    }
    String value(Viewfinder v,SettingId item){return switch(item){
        case FOCUS -> v.session.af.mode.label;
        case AREA -> v.session.af.area.label;
        case PEAKING -> v.session.af.peaking?"开":"关";
        case ZEBRA -> v.session.ae.zebra==0?"关":Exposure.ZEBRA[v.session.ae.zebra]+"%";
        case STABILIZATION -> new String[]{"关","标准","仅俯仰"}[v.session.timing.stabilization];
        case RECIPE -> v.session.recipe.name();
        case METER -> v.kit.meterName();
        case TARGET -> v.session.af.target.label;
        case ASPECT -> TimedDrive.ASPECTS[v.session.timing.aspect];
        default -> v.value(item.dial());
    };}
}
