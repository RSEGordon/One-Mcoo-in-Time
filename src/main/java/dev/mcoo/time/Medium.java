package dev.mcoo.time;

enum Medium {
    NEGATIVE("彩色负片"), SILVER("黑白负片"), SLIDE("反转片"), PAPER("一次成像");
    final String label;
    Medium(String label){this.label=label;}
    Stock[] stocks(){return java.util.Arrays.stream(Stock.values()).filter(s->s.medium==this).toArray(Stock[]::new);}
}
