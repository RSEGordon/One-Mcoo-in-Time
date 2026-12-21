package dev.mcoo.time;

import java.util.List;

/** Stable Fn identities. Legacy slots in camera.properties index the immutable lists below. */
enum SettingId {
    MODE, SHUTTER, APERTURE, ISO, EV, WB, LOOK, DRIVE, FORMAT, GRID,
    FOCUS("对焦模式"), AREA("对焦区域"), PEAKING("峰值显示"), ZEBRA("斑马线"),
    STABILIZATION("防抖"), RECIPE("摄影配方"), METER("测光方式"), TARGET("对焦目标"), ASPECT("画幅");

    static final List<SettingId> PHOTO=List.of(MODE,SHUTTER,APERTURE,ISO,EV,WB,LOOK,DRIVE,FORMAT,GRID,
            FOCUS,AREA,PEAKING,ZEBRA,STABILIZATION,RECIPE,METER,TARGET,ASPECT);
    static final List<SettingId> VIDEO=PHOTO.stream().filter(id->id!=ASPECT).toList();
    final String title;
    SettingId(){title=null;}
    SettingId(String title){this.title=title;}
    Viewfinder.Setting dial(){return title==null?Viewfinder.Setting.valueOf(name()):null;}
}
