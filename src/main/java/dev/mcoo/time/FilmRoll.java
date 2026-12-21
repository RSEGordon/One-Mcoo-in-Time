package dev.mcoo.time;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;
import static dev.mcoo.time.CameraKit.*;

/** Unfinished rolls live outside screenshots. Only publish a complete directory. */
final class FilmRoll {
    private static final String PREFIX="ROLL_";
    static boolean published(Path folder){return folder.getFileName().toString().startsWith(PREFIX);}
    private static Path pending(Path root,Stock stock,Gate gate){
        return root.getParent().getParent().resolve("one_mcoo_in_time/pending").resolve((gate.roll120()?"120_":"135_")+stock.name());
    }
    private static List<Path> frames(Path folder)throws IOException {
        if(!Files.isDirectory(folder))return List.of();
        try(var files=Files.list(folder)){
            return files.filter(p->p.getFileName().toString().matches("[0-9]{3}_[0-9]{3}_[0-9_]+_[A-Z0-9]+\\.(frame|png)"))
                    .sorted().toList();
        }
    }
    private static int length(List<Path> files){
        return files.isEmpty()?0:Integer.parseInt(files.getLast().getFileName().toString().substring(4,7));
    }
    private static Gate lastGate(List<Path> files){
        String last=files.getLast().getFileName().toString();
        return Gate.valueOf(last.substring(last.lastIndexOf('_')+1,last.lastIndexOf('.')));
    }
    private static boolean full(List<Path> files,Gate gate) {
        return !files.isEmpty() && length(files)+lastGate(files).pitch()>gate.length();
    }
    static void recover(Path root,CameraKit kit)throws IOException {
        for(Stock stock:Stock.values())if(stock.medium!=Medium.PAPER)for(Gate gate:List.of(Gate.FULL,Gate.M66)) {
            Path dir=pending(root,stock,gate);var files=frames(dir);
            if(files.isEmpty())continue;
            int consumed=full(files,gate)?gate.length():length(files);
            kit.recoverFilm(stock,lastGate(files),consumed);
            if(full(files,gate))publish(root,dir,files,stock,gate);
        }
    }
    private static String publish(Path root,Path dir,List<Path> files,Stock stock,Gate gate)throws IOException {
        String first=files.getFirst().getFileName().toString();
        String name=PREFIX+first.substring(8,first.lastIndexOf('_'))+(gate.roll120()?"_120_":"_135_")+stock.name.replace(' ','_');
        Files.createDirectories(root);
        for(Path p:files)if(p.toString().endsWith(".frame"))Files.move(p,p.resolveSibling(p.getFileName().toString().replace(".frame",".png")));
        Files.move(dir,root.resolve(name));
        return "整卷完成 · "+files.size()+" 张 · Backspace 查看";
    }
    static String write(Path root,CameraKit kit,Stock stock,Gate gate,String time,Shot shot,BufferedImage image)throws IOException {
        if(!kit.canExpose(stock,gate))throw new IOException("Loaded roll mismatch");
        Path dir=pending(root,stock,gate);Files.createDirectories(dir);
        var files=frames(dir);
        if(!files.isEmpty() && lastGate(files)!=gate)throw new IOException("Film gate mismatch");
        int used=Math.max(length(files),kit.length(stock,gate));
        int next=used+gate.pitch();
        if(next>gate.length() || full(files,gate))throw new IOException("Roll is full");
        String frame=String.format(Locale.ROOT,"%03d_%03d_%s_%s.frame",files.size()+1,next,time,gate.name());
        Path temporary=dir.resolve("writing.tmp");
        try(var out=Files.newOutputStream(temporary)){shot.print(image,"png",out);}
        Files.move(temporary,dir.resolve(frame));
        boolean done=next+gate.pitch()>gate.length();
        kit.commitFilm(stock,gate,done?gate.length():next);
        if(done)return publish(root,dir,frames(dir),stock,gate);
        return (kit.manualWind?"V 过片上弦":"已过片")+" · 余 "+((gate.length()-next)/gate.pitch())+" 张";
    }
    static boolean hasFrames(Path root,Stock stock,Gate gate){return Files.isDirectory(pending(root,stock,gate));}
}
