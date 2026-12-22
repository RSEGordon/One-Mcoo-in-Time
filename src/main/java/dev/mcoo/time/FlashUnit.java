package dev.mcoo.time;

import java.util.List;

/** Optical profiles. The zoom head alone uses the FX guide number table. */
enum FlashUnit {
    ZOOM("变焦机顶灯", "GN 23–35.5   /   24–85 mm", "可调覆盖角，适合通用直闪",0,0),
    MINI("迷你补光灯", "GN 14   /   28 mm", "轻量广角，近距离柔和补光",14,28),
    BULB("镁光灯 · 银碗", "GN 22   /   24 mm   /   暖白", "复古反光碗，宽幅暖光，自动换泡",22,24),
    INSTANT("拍立得强闪", "GN 11   /   35 mm", "近距离突出主体，留意高光溢出",11,35),
    SOFT("拍立得柔闪", "GN 6   /   28 mm", "近景补光，保留更多环境光",6,28);

    final String title,spec,description;
    final int fixedHead;
    private final double gn;
    FlashUnit(String title,String spec,String description,double gn,int head){
        this.title=title;this.spec=spec;this.description=description;this.gn=gn;fixedHead=head;
    }
    private static final List<FlashUnit> DIGITAL=List.of(ZOOM,MINI),FILM=List.of(ZOOM,MINI,BULB),PAPER=List.of(INSTANT,SOFT);
    static List<FlashUnit> options(CameraKit.Body body){
        return switch(body){case DIGITAL->DIGITAL;case FILM->FILM;case INSTANT->PAPER;case ACTION->List.of();};
    }
    int head(int beam){return this==ZOOM?Flash.HEAD[beam]:fixedHead;}
    double guideNumber(int beam){
        if(this!=ZOOM)return gn;
        // Nikon SB-700 manual H-24, FX standard pattern at ISO 100.
        return switch(head(beam)){
            case 24->23;case 35->28;case 50->31;case 85->35.5;
            default->throw new IllegalArgumentException("Unknown flash head");
        };
    }
}
