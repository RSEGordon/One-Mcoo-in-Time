package dev.mcoo.time;

enum Gate {
    FULL("135  标准",36,24,36), XPAN("135  XPan",65,24,21),
    M645("120  645",56,41.5,16), M66("120  6×6",56,56,12), M67("120  6×7",69,56,10),
    M68("120  6×8",76,56,9), M69("120  6×9",84,56,8), M612("120  6×12",112,56,6), M617("120  6×17",168,56,4);
    final String title;
    final int width,frames;
    final double height;
    Gate(String title,int width,double height,int frames){this.title=title;this.width=width;this.height=height;this.frames=frames;}
    double ratio(){return width/height;}
    boolean roll120(){return this!=FULL && this!=XPAN;}
    // Least common multiples: exact fractional roll lengths, including mixed frame sizes.
    int length(){return roll120()?720:252;}
    int pitch(){return length()/frames;}
    String specs(){return width+" × "+(height==(int)height?Integer.toString((int)height):Double.toString(height))+" mm  /  "+frames+" 张";}
}
