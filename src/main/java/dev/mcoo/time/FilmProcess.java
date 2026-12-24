package dev.mcoo.time;

/** The process is selected before exposure because pending frames are already developed. */
enum FilmProcess {
    NORMAL(0,"正常冲洗"), POSITIVE(1,"负片正冲"), NEGATIVE(2,"反转片负冲");

    final int code;
    final String label;
    FilmProcess(int code,String label){this.code=code;this.label=label;}

    static FilmProcess cross(Stock film){
        if(film.medium==Medium.NEGATIVE)return POSITIVE;
        if(film.medium==Medium.SLIDE && !film.mono() && !film.aerochrome() && film!=Stock.K64)return NEGATIVE;
        return NORMAL;
    }
}
