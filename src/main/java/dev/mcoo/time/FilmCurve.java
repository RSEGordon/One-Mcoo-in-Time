package dev.mcoo.time;

/** Estimated density excursions about 18% grey, in log10 optical density.
 * Positive coupling models interlayer inhibition, negative values model leakage.
 * Paper is a separate legacy print process, never evaluated as a negative. */
record FilmCurve(float shadows,float highlights,float coupling,boolean mono,float paperChroma) {
    static FilmCurve colour(float shadows,float highlights,float coupling){
        return new FilmCurve(shadows,highlights,coupling,false,0);
    }
    static FilmCurve silver(float shadows,float highlights){
        return new FilmCurve(shadows,highlights,0,true,0);
    }
    static FilmCurve paper(float chroma){
        return new FilmCurve(0,0,0,chroma==0,chroma);
    }
}
