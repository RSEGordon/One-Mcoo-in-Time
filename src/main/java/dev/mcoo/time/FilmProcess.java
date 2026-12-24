package dev.mcoo.time;

/** A sealed roll is committed to one process when opened. */
enum FilmProcess {
    NORMAL(0,"正常冲洗"), POSITIVE(1,"负片正冲"), NEGATIVE(2,"反转片负冲"),
    PUSH_ONE(3,"迫冲 +1 档"), PUSH_TWO(4,"迫冲 +2 档"), PULL_ONE(5,"拉冲 −1 档");

    final int code;
    final String label;
    FilmProcess(int code,String label){this.code=code;this.label=label;}

    boolean crossed(){return this==POSITIVE || this==NEGATIVE;}
    String tag(){return this==NORMAL?"":crossed()?"_CROSS":"_"+name();}
    static java.util.List<FilmProcess> options(Stock stock,boolean latent){
        var result=new java.util.ArrayList<FilmProcess>();
        result.add(NORMAL);
        if(cross(stock)!=NORMAL)result.add(cross(stock));
        if(latent && stock!=Stock.K64 && !stock.aerochrome() && stock.medium!=Medium.PAPER){
            result.add(PUSH_ONE);
            if(stock.medium!=Medium.SLIDE)result.add(PUSH_TWO);
            result.add(PULL_ONE);
        }
        return result;
    }

    static FilmProcess cross(Stock film){
        if(film.medium==Medium.NEGATIVE)return POSITIVE;
        if(film.medium==Medium.SLIDE && !film.mono() && !film.aerochrome() && film!=Stock.K64)return NEGATIVE;
        return NORMAL;
    }
}
