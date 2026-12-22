package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Ratings and flags are stored separately so sorting never touches originals. */
final class Library {
    private final Map<Path,Properties> catalogs=new LinkedHashMap<>();
    private final Path root;
    private final LinkedHashMap<Path,BufferedImage> thumbs=new LinkedHashMap<>(32,.75f,true);
    Library(Path folder){root=folder;}
    enum Source {DIGITAL,FILM,INSTANT,ACTION,LEGACY}
    static Source source(Path base){
        Path folder=base.getParent();
        if(FilmRoll.published(folder))return Source.FILM;
        String name=base.getFileName().toString();
        for(Source s:Source.values())if(name.endsWith("_"+s) || name.contains("_"+s+"_EDIT_") || folder.getFileName().toString().endsWith("_"+s))return s;
        // Older digital and action files shared a model name. A 'Wide' lens can belong to either.
        var file=Album.find(base,"png","jpg","tif","dng","exr");
        if(file!=null)try(var in=Files.newInputStream(file)){
            String header=new String(in.readNBytes(2048),java.nio.charset.StandardCharsets.ISO_8859_1);
            if(header.contains("Fixed 65mm"))return Source.INSTANT;
            if(header.contains("Mcoo") && !header.contains("Wide") && !header.contains("  135  ") && !header.contains("  120  ") && !file.toString().endsWith(".exr"))return Source.DIGITAL;
        }catch(IOException ignored){}
        return Source.LEGACY;
    }
    void load(Path folder) throws IOException {
        var marks=new Properties();catalogs.put(folder,marks);
        Path path=folder.resolve(".ratings.properties");
        if(Files.isRegularFile(path))try(var in=Files.newInputStream(path)){marks.load(in);}
    }
    private Path owner(Path base){
        Path parent=base.getParent();return catalogs.containsKey(parent)?parent:parent.getParent();
    }
    boolean sequence(Path base){return !catalogs.containsKey(base.getParent());}
    private String key(Path base){return owner(base).relativize(base).toString().replace('\\','/');}
    private String get(Path base,String prefix){return catalogs.get(owner(base)).getProperty(prefix+key(base),"");}
    int rating(Path base){String s=get(base,"");return s.isEmpty()?0:Math.clamp(Character.digit(s.charAt(0),10),0,5);}
    boolean favorite(Path base){return get(base,"").endsWith("*");}
    String badge(Path base){return (favorite(base)?"♥  ":"")+"★".repeat(Math.clamp(rating(base),0,5));}
    void mark(Path base,int stars,boolean fav) throws IOException {
        write(owner(base),key(base),stars+(fav?"*":""));
    }
    String note(Path base){return get(base,"note:");}
    void annotate(Path base,String text)throws IOException {write(owner(base),"note:"+key(base),text);}
    private void write(Path root,String key,String value)throws IOException {
        var marks=catalogs.get(root);
        String old=marks.getProperty(key,"");
        marks.setProperty(key,value);
        Path tmp=root.resolve(".ratings.tmp");
        try {
            try(var out=Files.newOutputStream(tmp)){marks.store(out,"One Mcoo in Time");}
            Files.move(tmp,root.resolve(".ratings.properties"),StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException e){marks.setProperty(key,old);throw e;}
    }
    void archive(Path base) throws IOException {
        Path dir=owner(base).resolve(".trash").resolve(Long.toString(System.currentTimeMillis()));
        Files.createDirectories(dir);
        var moved=new ArrayList<Path>();
        try {
            for(String ext:List.of("png","jpg","tif","exr","dng")) {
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
    Path contactSheet(Path folder,List<Path> frames)throws IOException {
        int columns=Math.min(6,Math.max(2,(int)Math.ceil(Math.sqrt(frames.size()))));
        int rows=(frames.size()+columns-1)/columns;
        var sheet=new BufferedImage(48+columns*360,96+rows*276,BufferedImage.TYPE_INT_RGB);
        var g=sheet.createGraphics();
        try {
            g.setColor(new java.awt.Color(22,21,19));g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(new java.awt.Color(255,192,100));g.setFont(new java.awt.Font("Monospaced",1,18));
            g.drawString(folder.getFileName().toString(),28,40);
            for(int i=0;i<frames.size();i++) {
                var base=frames.get(i);var image=thumbnail(base);
                double scale=Math.min(340./image.getWidth(),228./image.getHeight());
                int w=(int)(scale*image.getWidth()),h=(int)(scale*image.getHeight());
                int x=24+i%columns*360,y=72+i/columns*276;
                g.drawImage(image,x+(360-w)/2,y+(228-h)/2,w,h,null);
                g.drawString(base.getFileName().toString().split("_")[0]+"   "+badge(base),x+10,y+254);
            }
        }finally{g.dispose();}
        Path dir=root.resolve("contact-sheets").resolve(folder.getFileName());Files.createDirectories(dir);
        Path result=dir.resolve("sheet-"+System.currentTimeMillis()+".png");
        try(var out=Files.newOutputStream(result,StandardOpenOption.CREATE_NEW)){ImageIO.write(sheet,"png",out);}
        return result;
    }
    BufferedImage thumbnail(Path base) throws IOException {
        var image=thumbs.get(base);if(image!=null)return image;
        Path print=Album.find(base,"png","jpg","tif");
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
