package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Ratings and flags are stored separately so sorting never touches originals. */
final class Library {
    private final Properties marks=new Properties();
    private final Path root;
    private final LinkedHashMap<Path,BufferedImage> thumbs=new LinkedHashMap<>(32,.75f,true);
    Library(Path folder){root=folder;}
    void load() throws IOException {
        Path path=root.resolve(".ratings.properties");
        if(Files.isRegularFile(path))try(var in=Files.newInputStream(path)){marks.load(in);}
    }
    private String key(Path base){return root.relativize(base).toString().replace('\\','/');}
    int rating(Path base){String s=marks.getProperty(key(base),"0");return s.isEmpty()?0:Math.clamp(Character.digit(s.charAt(0),10),0,5);}
    boolean favorite(Path base){return marks.getProperty(key(base),"").endsWith("*");}
    String badge(Path base){return (favorite(base)?"♥  ":"")+"★".repeat(Math.clamp(rating(base),0,5));}
    void mark(Path base,int stars,boolean fav) throws IOException {
        write(key(base),stars+(fav?"*":""));
    }
    String note(Path base){return marks.getProperty("note:"+key(base),"");}
    void annotate(Path base,String text)throws IOException {write("note:"+key(base),text);}
    private void write(String key,String value)throws IOException {
        String old=marks.getProperty(key,"");
        marks.setProperty(key,value);
        Path tmp=root.resolve(".ratings.tmp");
        try {
            try(var out=Files.newOutputStream(tmp)){marks.store(out,"One Mcoo in Time");}
            Files.move(tmp,root.resolve(".ratings.properties"),StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException e){marks.setProperty(key,old);throw e;}
    }
    void archive(Path base) throws IOException {
        Path dir=root.resolve(".trash").resolve(Long.toString(System.currentTimeMillis()));
        Files.createDirectories(dir);
        var moved=new ArrayList<Path>();
        try {
            for(String ext:List.of("png","jpg","exr","dng")) {
                Path file=Path.of(base+"."+ext);
                if(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) {
                    Files.move(file,dir.resolve(file.getFileName()));moved.add(file);
                }
            }
        }catch(IOException error){
            for(Path file:moved)Files.move(dir.resolve(file.getFileName()),file);
            throw error;
        }
    }
    BufferedImage thumbnail(Path base) throws IOException {
        var image=thumbs.get(base);if(image!=null)return image;
        Path print=Album.find(base,"png","jpg");
        if(print!=null) {
            try(var input=ImageIO.createImageInputStream(print.toFile())) {
                var decoder=ImageIO.getImageReaders(input).next();
                try {
                    decoder.setInput(input,true,true);
                    int stride=Math.max(1,Math.max(decoder.getWidth(0),decoder.getHeight(0))/320);
                    var params=decoder.getDefaultReadParam();params.setSourceSubsampling(stride,stride,0,0);
                    image=decoder.read(0,params);
                }finally{decoder.dispose();}
            }
        } else image=Negative.read(Album.find(base,"exr","dng"),0,5600,320,Recipe.PRESETS[0]).image();
        thumbs.put(base,image);
        if(thumbs.size()>36)thumbs.pollFirstEntry();
        return image;
    }
}
