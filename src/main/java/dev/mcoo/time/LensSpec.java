package dev.mcoo.time;

enum LensSpec {
    FREE("Free Zoom",14,600,1.2f,0,"自由变焦 · 可调叶片"), WIDE("Wide",14,24,2.8f,5,"超广角"), STANDARD("Standard",24,70,2.8f,7,"标准变焦"),
    PRIME("Portrait",85,85,1.8f,9,"轻量人像"), TELE("Tele",70,200,2.8f,8,"长焦变焦"), SUPER("Super Tele",200,600,5.6f,9,"超长焦"),
    AURORA("Aurora",24,24,1.4f,9,"星野广角"), STREET("Street",35,35,1.2f,11,"环境人像"),
    NOCTURNE("Nocturne",50,50,.95f,11,"夜景 · 极浅景深"), LUMEN("Lumen",58,58,1.4f,9,"柔和过渡"),
    VELVET("Velvet",85,85,1.2f,11,"柔润人像"), SONNET("Sonnet",135,135,1.8f,11,"远摄人像"),
    CINE25("Atlas 25",25,25,1.8f,11,"广角 · 低呼吸",2,1), CINE35("Atlas 35",35,35,1.4f,11,"标准 · 低呼吸",1.5f,1),
    CINE50("Atlas 50",50,50,1.2f,11,"高速 · 低呼吸",1.3f,1), CINEZOOM("Dolly",28,80,2.8f,11,"恒定通光量变焦",3,1),
    SCOPE50("Scope Blue",50,50,1.8f,10,"1.6× 变形 · 蓝色拉丝",2.1f,1.6f), SCOPE75("Scope Gold",75,75,2f,12,"2× 变形 · 琥珀拉丝",2.4f,2),
    TRAVEL("Voyager",28,400,4,9,"天涯头 · 14.3× 变焦"), FISH("Orbit",10,10,2.8f,7,"对角线鱼眼"),
    SWIRL("Helios 44-2",58,58,2,8,"八羽怪 · 4 组 6 片 · 旋焦"), BUBBLE("Opal",100,100,2.8f,15,"泡泡散景 · 亮边"),
    MIRROR("Eclipse",500,500,8,0,"折返 · 环形散景"), MACRO("Dew",100,100,2.8f,9,"微距 · 0.20 m"),
    LUX28("Summilux-M",28,28,1.4f,9,"ASPH. · 7 组 10 片"), LUX35("Summilux-M",35,35,1.4f,11,"ASPH. · 5 组 9 片"),
    NOX35("Noctilux-M",35,35,1.2f,11,"ASPH. · 5 组 10 片"), LUX50("Summilux-M",50,50,1.4f,11,"ASPH. · 5 组 8 片"),
    NOX50("Noctilux-M",50,50,.95f,11,"ASPH. · 5 组 8 片"), NOX75("Noctilux-M",75,75,1.25f,11,"ASPH. · 6 组 9 片"),
    PK20("CineAlta PK6",20,20,1.8f,9,"S35 · 超广角",2,1), PK25("CineAlta PK6",25,25,1.8f,9,"S35 · 广角",2,1),
    PK35("CineAlta PK6",35,35,1.8f,9,"S35 · 标准",2,1), PK50("CineAlta PK6",50,50,1.8f,9,"S35 · 中近景",2,1),
    PK85("CineAlta PK6",85,85,1.8f,9,"S35 · 特写",2,1), PK135("CineAlta PK6",135,135,1.8f,9,"S35 · 长焦",2,1),
    CY21("Distagon T*",21,21,2.8f,9,"Contax · TLS 改装",3.2f,1), CY28("Distagon T*",28,28,2,9,"Contax · Hollywood",2.2f,1),
    CY35("Distagon T*",35,35,1.4f,9,"Contax · TLS 改装",1.6f,1), CY50("Planar T* AE",50,50,1.4f,6,"Contax · 忍者星",1.6f,1),
    CY85("Planar T* AE",85,85,1.4f,8,"Contax · 忍者星",1.6f,1), CY100("Planar T*",100,100,2,9,"Contax · TLS 改装",2.1f,1),
    SATURN35("Saturn",35,35,2.8f,10,"1.6× · 13 组 18 片 · 中性",2.9f,1.6f), VENUS35("Venus",35,35,2.8f,10,"1.6× · 13 组 18 片",2.9f,1.6f),
    VENUS50("Venus",50,50,2.8f,10,"1.6× · 13 组 16 片",2.9f,1.6f), VENUS75("Venus",75,75,2.8f,10,"1.6× · 13 组 15 片",2.9f,1.6f),
    VENUS100("Venus",100,100,2.8f,13,"1.6× · 13 组 15 片",2.9f,1.6f), VENUS135("Venus",135,135,2.8f,12,"1.8× · 11 组 16 片",2.9f,1.8f),
    SHIFT("Axis TS",24,24,3.5f,8,"移轴 · ±12 mm / ±8.5°"),
    TILT50("铭匠 Tilt 50",50,50,1.4f,12,"倾斜焦平面 · 可旋转 · 无平移"), BLOOM("七工匠 繁花",50,50,1.4f,10,"炸焦 · 强烈旋焦 · 边缘花瓣散景"),
    PANCAKE("SONY 饼干头",9,1200,.95f,11,"幻想镜头 · F0.95–22 · 内变焦"),
    PIPE("沧野 1250 抬镜",1250,1250,36,0,"水管头 · 固定 F36 · 低解析"),
    PURPLE("SONY 紫霞仙子",50,50,1.8f,7,"FE 50 趣味 G 版 · 5 组 6 片"),
    OM28("Zuiko Auto-W",28,28,2.8f,6,"OM · 轻巧广角"), FD35("Canon FD",35,35,2,8,"老款凹前组风格"),
    TAK50("Super-Takumar",50,50,1.4f,8,"M42 · 暖调柔光"), JUP9("Jupiter-9",85,85,2,15,"Sonnar 风格 · 柔焦人像"),
    NIK105("Nikkor AI-S",105,105,2.5f,7,"经典人像 · 层次过渡"), HEKTOR("Leitz Elmar",135,135,4,12,"旁轴远摄 · 低反差"),
    MF45("Fjord 45",45,45,3.5f,9,"120 · 645 广角"),MF65("Fjord 65",65,65,4,9,"120 · 6×7 广角"),
    MF80("Fjord 80",80,80,2.8f,8,"120 · 6×6 标准"),MF110("Fjord 110",110,110,2,9,"120 · 人像"),
    MF150("Fjord 150",150,150,4,9,"120 · 长焦"),MF90("Panorama 90",90,90,5.6f,10,"120 · 6×17 大像场"),
    BRASS85("Brass Petzval",85,85,2,10,"135 · 强旋焦 · 边缘场曲"),
    MF120("Fjord Swirl",120,120,2.8f,12,"120 · 旋焦 · 柔和过渡"),
    MFOPAL("Opal 150",150,150,4,15,"120 · 泡泡散景 · 亮边");
    final String name,description;
    final int min,max,blades;
    final float open,transmission,squeeze;
    LensSpec(String name,int min,int max,float open,int blades,String description) {this(name,min,max,open,blades,description,open,1);}
    LensSpec(String name,int min,int max,float open,int blades,String description,float t,float squeeze) {
        this.name=name;this.min=min;this.max=max;this.open=open;this.blades=blades;this.description=description;
        this.transmission=t/open;this.squeeze=squeeze;
    }
    float maximum(float mm) {
        if(this!=TRAVEL)return open;
        return mm<=28?4:mm<=35?4.5f:mm<=50?5:mm<=70?5.6f:mm<=105?6.3f:mm<=200?7.1f:8;
    }
    String iris(float f) {
        if(transmission==1)return "F"+f;
        return "T"+Math.round(f*transmission*10)/10f;
    }
    String label() {return (min==max?""+min:min+"–"+max)+"mm   "+iris(open)+(this==TRAVEL?"–8":"");}
    boolean super35(){return switch(this){case PK20,PK25,PK35,PK50,PK85,PK135->true;default->false;};}
    boolean contax(){return switch(this){case CY21,CY28,CY35,CY50,CY85,CY100->true;default->false;};}
    boolean ninja(){return this==CY50 || this==CY85;}
    boolean mediumFormat(){return switch(this){
        case MF45,MF65,MF80,MF110,MF150,MF90,MF120,MFOPAL->true;default->false;
    };}
    boolean film135(){return switch(this){
        case OM28,FD35,TAK50,JUP9,NIK105,HEKTOR,SWIRL,BRASS85,BUBBLE,MIRROR,CY50,CY85->true;
        default->false;
    };}
    boolean filmMount(Gate gate){return gate.roll120()?mediumFormat():film135() || gate==Gate.XPAN && this==MF90;}
    float swirl(){return switch(this){case SWIRL->1.32f;case BRASS85->1.8f;case MF120->1.52f;case BLOOM->1.65f;default->0;};}
    float curvature(){return switch(this){case BRASS85->.31f;case MF120->.15f;case BLOOM->.28f;default->0;};}
    boolean bubble(){return this==BUBBLE || this==MFOPAL;}
    float veiling(){return switch(this){
        case SWIRL -> .085f;case BRASS85 -> .11f;case MF120 -> .065f;case BLOOM -> .16f;case MFOPAL -> .04f;
        case JUP9 -> .12f;case TAK50,HEKTOR -> .07f;case FD35 -> .03f;
        case NOX50 -> .055f;case NOX35,NOX75 -> .025f;case CY50,CY85 -> .065f;case CY28,CY35 -> .035f;
        default -> 0;
    };}
    float circle(){return switch(this){
        case MF45->76;case MF65,MF150,MFOPAL->105;case MF80,MF110->86;case MF120->94;case MF90->205;
        case SHIFT,TILT50->67;case FREE,PANCAKE->0;default->super35()?32:46;
    };}
    boolean closesAt16(){return switch(this){
        case SWIRL,BRASS85,BLOOM,TILT50,LUX28,LUX35,LUX50,NOX35,NOX50,NOX75,SATURN35,VENUS35,VENUS50,VENUS75,VENUS100,VENUS135->true;
        default->false;
    };}
}
