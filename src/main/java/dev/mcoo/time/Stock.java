package dev.mcoo.time;

import java.awt.Color;

enum Stock {
    // Layer response: red/green/blue sensitivity, contrast, chroma, grain, halation, reciprocity loss.
    DAY("Sunlit 100",100,Medium.NEGATIVE,1.04f,1,.96f,1.02f,1.05f,.024f,.025f,.07f),
    NEG("Amber 400",400,Medium.NEGATIVE,1.14f,1,.87f,.94f,.98f,.045f,.04f,.1f),
    NIGHT("CineStill 800T",800,Medium.NEGATIVE,.8f,.98f,1.27f,1.05f,1.04f,.063f,.32f,.14f),
    PORTRA("Kodak Portra 400",400,Medium.NEGATIVE,1.07f,1,.95f,.87f,.87f,.036f,.03f,.09f),
    GOLD("Kodak Gold 200",200,Medium.NEGATIVE,1.17f,1.03f,.8f,1.04f,1.14f,.043f,.055f,.12f),
    SUPERIA("Fuji Superia 400",400,Medium.NEGATIVE,.95f,1.09f,1.04f,1.1f,1.07f,.049f,.035f,.12f),
    MONO("Silver 400",400,Medium.SILVER,.29f,.60f,.11f,1.16f,0,.052f,.04f,.13f),
    TRIX("Kodak Tri-X 400",400,Medium.SILVER,.32f,.52f,.16f,1.32f,0,.07f,.04f,.21f),
    HP5("Ilford HP5 Plus",400,Medium.SILVER,.27f,.54f,.19f,.96f,0,.061f,.03f,.18f),
    FP4("Ilford FP4 Plus",125,Medium.SILVER,.25f,.55f,.2f,1.14f,0,.031f,.025f,.2f),
    ACROS("Fuji Acros II",100,Medium.SILVER,.25f,.6f,.15f,1.12f,0,.016f,.015f,.02f),
    DELTA("Ilford Delta 3200",3200,Medium.SILVER,.24f,.56f,.2f,1.03f,0,.112f,.08f,.25f),
    VELVIA("Fuji Velvia 50",50,Medium.SLIDE,1.1f,1.05f,.99f,1.58f,1.39f,.018f,.012f,.14f),
    PROVIA("Fuji Provia 100F",100,Medium.SLIDE,.97f,1,1.06f,1.35f,1.07f,.016f,.016f,.04f),
    E100("Ektachrome E100",100,Medium.SLIDE,.96f,1,1.09f,1.43f,1.12f,.022f,.017f,.09f),
    K64("Kodachrome 64",64,Medium.SLIDE,1.13f,.98f,.92f,1.54f,1.11f,.029f,.018f,.18f),
    ASTIA("Fuji Astia 100F",100,Medium.SLIDE,1.04f,1,.98f,1.21f,.9f,.019f,.02f,.07f),
    SCALA("Agfa Scala 200X",200,Medium.SLIDE,.31f,.55f,.14f,1.55f,0,.039f,.03f,.17f),
    COLOR("Soft Color",800,Medium.PAPER,1.07f,1,.92f,.9f,.84f,.04f,.065f,.1f),
    BW("Soft Mono",800,Medium.PAPER,.29f,.6f,.11f,.96f,0,.053f,.04f,.12f),
    ICE("Frost Blue",800,Medium.PAPER,.81f,1.04f,1.24f,.98f,.87f,.029f,.04f,.12f),
    PEACH("Peach Milk",800,Medium.PAPER,1.24f,.98f,.88f,.8f,.77f,.045f,.08f,.1f),
    POP("Candy Pop",800,Medium.PAPER,1.05f,.95f,1.04f,1.25f,1.33f,.037f,.045f,.12f),
    SEPIA("Sepia 600",600,Medium.PAPER,1.24f,.99f,.71f,.97f,.24f,.067f,.07f,.14f);
    final String name;
    final int iso,capacity;
    final Medium medium;
    final float red,green,blue,contrast,chroma,grain,halo,loss;
    Stock(String name,int iso,Medium medium,float r,float g,float b,float contrast,float chroma,float grain,float halo,float loss){
        this.name=name;this.iso=iso;this.medium=medium;capacity=medium==Medium.PAPER?8:36;
        red=r;green=g;blue=b;this.contrast=contrast;this.chroma=chroma;this.grain=grain;this.halo=halo;this.loss=loss;
    }
    Color border(){return switch(this){case ICE->new Color(219,234,245);case PEACH->new Color(255,225,218);
        case POP->new Color(39,36,46);case SEPIA->new Color(233,214,181);default->new Color(249,247,239);};}
}
