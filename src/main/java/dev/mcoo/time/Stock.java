package dev.mcoo.time;

import java.awt.Color;

enum Stock {
    // Layer response: red/green/blue sensitivity, contrast, density response, grain, halation, reciprocity loss.
    DAY("Sunlit 100",100,Medium.NEGATIVE,1.04f,1,.96f,1.02f,FilmCurve.colour(0.88f,1.28f,0.04f),.024f,.025f,.07f),
    NEG("Amber 400",400,Medium.NEGATIVE,1.14f,1,.87f,.94f,FilmCurve.colour(0.9f,1.36f,0.01f),.045f,.04f,.1f),
    NIGHT("CineStill 800T",800,Medium.NEGATIVE,.8f,.98f,1.27f,1.05f,FilmCurve.colour(0.98f,1.45f,0.04f),.063f,.72f,.14f),
    PORTRA("Kodak Portra 400",400,Medium.NEGATIVE,1.07f,1,.95f,.87f,FilmCurve.colour(0.98f,1.52f,-0.07f),.036f,.03f,.09f),
    GOLD("Kodak Gold 200",200,Medium.NEGATIVE,1.17f,1.03f,.8f,1.04f,FilmCurve.colour(0.83f,1.2f,0.09f),.043f,.055f,.12f),
    SUPERIA("Fuji Superia 400",400,Medium.NEGATIVE,.95f,1.09f,1.04f,1.1f,FilmCurve.colour(0.9f,1.27f,0.07f),.049f,.035f,.12f),
    MONO("Silver 400",400,Medium.SILVER,.29f,.60f,.11f,1.16f,FilmCurve.silver(0.9f,1.2f),.052f,.04f,.13f),
    TRIX("Kodak Tri-X 400",400,Medium.SILVER,.32f,.52f,.16f,1.32f,FilmCurve.silver(0.82f,1.23f),.07f,.04f,.21f),
    HP5("Ilford HP5 Plus",400,Medium.SILVER,.27f,.54f,.19f,.96f,FilmCurve.silver(0.97f,1.36f),.061f,.03f,.18f),
    FP4("Ilford FP4 Plus",125,Medium.SILVER,.25f,.55f,.2f,1.14f,FilmCurve.silver(0.91f,1.28f),.031f,.025f,.2f),
    ACROS("Fuji Acros II",100,Medium.SILVER,.25f,.6f,.15f,1.12f,FilmCurve.silver(1f,1.4f),.016f,.015f,.02f),
    SFX("Ilford SFX 200",200,Medium.SILVER,.28f,.72f,.12f,1.08f,FilmCurve.silver(0.88f,1.2f),.034f,.035f,.12f),
    EKTAR("Kodak Ektar 100",100,Medium.NEGATIVE,1.12f,1.03f,.86f,1.22f,FilmCurve.colour(0.9f,1.28f,0.14f),.018f,.025f,.06f),
    CINED("CineStill 50D",50,Medium.NEGATIVE,1.06f,1.02f,.94f,1.08f,FilmCurve.colour(0.96f,1.46f,0.055f),.018f,.28f,.05f),
    REDSCALE("Lomography Redscale XR",200,Medium.NEGATIVE,1f,1f,1f,1.10f,FilmCurve.colour(0.84f,1.25f,0.04f),.055f,.10f,.14f),
    DELTA("Ilford Delta 3200",3200,Medium.SILVER,.24f,.56f,.2f,1.03f,FilmCurve.silver(0.79f,1.16f),.112f,.08f,.25f),
    VELVIA("Fuji Velvia 50",50,Medium.SLIDE,1.1f,1.05f,.99f,1.58f,FilmCurve.colour(2.55f,0.73f,0.2f),.018f,.012f,.14f),
    PROVIA("Fuji Provia 100F",100,Medium.SLIDE,.97f,1,1.06f,1.35f,FilmCurve.colour(2.45f,0.73f,0.06f),.016f,.016f,.04f),
    E100("Ektachrome E100",100,Medium.SLIDE,.96f,1,1.09f,1.43f,FilmCurve.colour(2.4f,0.73f,0.09f),.022f,.017f,.09f),
    K64("Kodachrome 64",64,Medium.SLIDE,1.13f,.98f,.92f,1.54f,FilmCurve.colour(2.5f,0.73f,0.11f),.029f,.018f,.18f),
    ASTIA("Fuji Astia 100F",100,Medium.SLIDE,1.04f,1,.98f,1.21f,FilmCurve.colour(2.25f,0.73f,-0.04f),.019f,.02f,.07f),
    SCALA("Agfa Scala 200X",200,Medium.SLIDE,.31f,.55f,.14f,1.55f,FilmCurve.silver(2.4f,0.73f),.039f,.03f,.17f),
    COLOR("Soft Color",800,Medium.PAPER,1.07f,1,.92f,.9f,.84f,.04f,.065f,.1f),
    BW("Soft Mono",800,Medium.PAPER,.29f,.6f,.11f,.96f,0,.053f,.04f,.12f),
    ICE("Frost Blue",800,Medium.PAPER,.81f,1.04f,1.24f,.98f,.87f,.029f,.04f,.12f),
    PEACH("Peach Milk",800,Medium.PAPER,1.24f,.98f,.88f,.8f,.77f,.045f,.08f,.1f),
    POP("Candy Pop",800,Medium.PAPER,1.05f,.95f,1.04f,1.25f,1.33f,.037f,.045f,.12f),
    SEPIA("Sepia 600",600,Medium.PAPER,1.24f,.99f,.71f,.97f,.24f,.067f,.07f,.14f),
    AERO("Kodak Aerochrome III",400,Medium.SLIDE,1f,.86f,.62f,1.36f,FilmCurve.colour(2.25f,.73f,.12f),.042f,.025f,.12f);
    final String name;
    final int iso,capacity;
    final Medium medium;
    final float red,green,blue,contrast,grain,halo,loss;
    final FilmCurve curve;

    // Instant prints keep their existing paper rendering and border settings.
    Stock(String name,int iso,Medium medium,float r,float g,float b,float contrast,float chroma,float grain,float halo,float loss){
        this(name,iso,medium,r,g,b,contrast,FilmCurve.paper(chroma),grain,halo,loss);
    }
    Stock(String name,int iso,Medium medium,float r,float g,float b,float contrast,FilmCurve curve,float grain,float halo,float loss){
        this.name=name;this.iso=iso;this.medium=medium;capacity=medium==Medium.PAPER?8:36;
        red=r;green=g;blue=b;this.contrast=contrast;this.curve=curve;
        this.grain=grain;this.halo=halo;this.loss=loss;
    }
    // Apparent cluster spacing on the film plane, not silver crystal diameter.
    float grainPitchMm(){
        float texture=switch(this){
            case ACROS,EKTAR,PORTRA,PROVIA -> .84f;
            case TRIX,REDSCALE,K64 -> 1.16f;
            default -> 1f;
        };
        return .019f*texture*(float)Math.pow(iso/100.,.39);
    }
    boolean mono(){return curve.mono();}
    Color border(){return switch(this){case ICE->new Color(219,234,245);case PEACH->new Color(255,225,218);
        case POP->new Color(39,36,46);case SEPIA->new Color(233,214,181);default->new Color(249,247,239);};}
    boolean infraredProxy(){return this==SFX;}
    boolean aerochrome(){return this==AERO;}
    boolean redscale(){return this==REDSCALE;}
    boolean redHalation(){return this==NIGHT || this==CINED;}
    // Effective density under a neutral light box. Illustrative RGB estimates,
    // not Status M readings. Reversing stock for redscale does not add a red mask.
    record Base(double red,double green,double blue){
        double transmission(int c){return Math.pow(10,-(c==0?red:c==1?green:blue));}
        int code(int c){return (int)Math.round(255*Math.pow(transmission(c),1/2.2));}
        Color color(){return new Color(code(0),code(1),code(2));}
    }
    Base negativeBase(){
        return switch(this){
            case PORTRA -> new Base(.22,.62,.92);
            case GOLD -> new Base(.23,.65,1.02);
            case EKTAR -> new Base(.20,.59,.89);
            case SUPERIA -> new Base(.25,.58,.86);
            case NIGHT -> new Base(.27,.63,.91);
            case CINED -> new Base(.21,.56,.87);
            case REDSCALE,NEG,DAY -> new Base(.24,.61,.94);
            case TRIX -> new Base(.24,.23,.22);
            case HP5,SFX -> new Base(.20,.19,.19);
            case FP4,ACROS -> new Base(.14,.14,.14);
            case DELTA -> new Base(.29,.28,.28);
            case MONO -> new Base(.18,.18,.18);
            default -> new Base(.13,.13,.13);
        };
    }
}
