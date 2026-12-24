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
    private static final String DEFERRED="process-on-open";
    static boolean waiting(Path folder){return folder.getFileName().toString().startsWith("WAIT_");}
    private static Path alternate(Path frame){return frame.resolveSibling(frame.getFileName()+".alternate");}
    private static final String SEALED="rewound";
    static boolean blank(Path base){return base.getFileName().toString().contains("_00000000_000000_000_");}
    static Stock stock(Path folder){
        for(var s:Stock.values())if(folder.getFileName().toString().endsWith("_"+s.name.replace(' ','_')))return s;
        return null;
    }
    static boolean published(Path folder){return folder.getFileName().toString().startsWith(PREFIX);}
    private static Path pending(Path root,Stock stock,Gate gate){
        return MediaFolders.pending(root,(gate.roll120()?"120_":"135_")+stock.name());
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
            if(Files.exists(dir.resolve(SEALED))){rewind(root,kit,stock,lastGate(files));continue;}
            int consumed=full(files,gate)?gate.length():length(files);
            kit.recoverFilm(stock,lastGate(files),consumed);
            if(full(files,gate))publish(root,kit,dir,files,stock,gate);
        }
    }
    static String rewind(Path root,CameraKit kit,Stock stock,Gate gate)throws IOException {
        Path dir=pending(root,stock,gate);var files=frames(dir);
        if(files.isEmpty() || lastGate(files)!=gate)throw new IOException("No matching roll");
        int used=length(files),number=files.size();
        // This marker is the commit point. Recovery finishes padding instead of reopening the roll.
        Path marker=dir.resolve(SEALED);
        if(!Files.exists(marker))Files.createFile(marker);
        kit.commitFilm(stock,gate,gate.length());
        if(used+gate.pitch()<=gate.length()){
            int w,h;
            if(LatentFrame.stored(files.getLast())){
                int[] size=LatentFrame.dimensions(files.getLast(),gate);w=size[0];h=size[1];
            }else try(var input=javax.imageio.ImageIO.createImageInputStream(files.getLast().toFile())){
                var decoders=javax.imageio.ImageIO.getImageReaders(input);
                if(!decoders.hasNext())throw new IOException("Missing film header");
                var decoder=decoders.next();
                try{decoder.setInput(input);w=decoder.getWidth(0);h=decoder.getHeight(0);}finally{decoder.dispose();}
            }
            var encoded=new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new BufferedImage(w,h,BufferedImage.TYPE_BYTE_GRAY),"png",encoded);
            byte[] black=encoded.toByteArray();
            while((used+=gate.pitch())<=gate.length()){
                Path target=dir.resolve(String.format(Locale.ROOT,"%03d_%03d_00000000_000000_000_%s.frame",++number,used,gate.name()));
                Files.move(Files.write(dir.resolve("black.tmp"),black),target);
            }
        }
        return publish(root,kit,dir,frames(dir),stock,gate);
    }
    private static String publish(Path root,CameraKit kit,Path dir,List<Path> files,Stock stock,Gate gate)throws IOException {
        String first=files.getFirst().getFileName().toString();
        boolean deferred=Files.exists(dir.resolve(DEFERRED));
        String process=deferred || kit.process(stock,gate)==FilmProcess.NORMAL?"":"_CROSS";
        String name=PREFIX+first.substring(8,first.lastIndexOf('_'))+process+(gate.roll120()?"_120_":"_135_")+stock.name.replace(' ','_');
        Files.createDirectories(root);
        if(deferred){
            Files.move(dir,root.resolve("WAIT_"+name.substring(PREFIX.length())));
            return "已收卷 · Backspace 打开暗盒选择冲洗方式";
        }
        for(Path p:files)if(p.toString().endsWith(".frame"))Files.move(p,p.resolveSibling(p.getFileName().toString().replace(".frame",".png")));
        Files.move(dir,root.resolve(name));
        return "整卷完成 · "+files.size()+" 张 · Backspace 查看";
    }
    static String write(Path root,CameraKit kit,Stock stock,Gate gate,String time,Shot shot,LatentFrame latent)throws IOException {
        if(!kit.canExpose(stock,gate))throw new IOException("Loaded roll mismatch");
        Path dir=pending(root,stock,gate);Files.createDirectories(dir);
        if(Files.exists(dir.resolve(SEALED)))throw new IOException("Roll was rewound");
        var files=frames(dir);
        if(!files.isEmpty() && lastGate(files)!=gate)throw new IOException("Film gate mismatch");
        int used=Math.max(length(files),kit.length(stock,gate));
        int next=used+gate.pitch();
        if(next>gate.length() || full(files,gate))throw new IOException("Roll is full");
        String frame=String.format(Locale.ROOT,"%03d_%03d_%s_%s.frame",files.size()+1,next,time,gate.name());
        Path temporary=dir.resolve("writing.tmp");
        Path marker=dir.resolve(DEFERRED);
        if(files.isEmpty())Files.writeString(marker,"layers-v1");
        if(layers(dir))latent.store(temporary,shot);
        else {
            // A previously exposed roll must retain its old processing choices.
            boolean deferred=Files.exists(marker);
            if(deferred && FilmProcess.cross(stock)!=FilmProcess.NORMAL){
                latent.print(temporary,stock,gate,FilmProcess.cross(stock),Dng.metadata(shot));
                Files.move(temporary,alternate(dir.resolve(frame)),StandardCopyOption.REPLACE_EXISTING);
            }
            latent.print(temporary,stock,gate,deferred?FilmProcess.NORMAL:kit.process(stock,gate),Dng.metadata(shot));
        }
        Files.move(temporary,dir.resolve(frame));
        boolean done=next+gate.pitch()>gate.length();
        kit.commitFilm(stock,gate,done?gate.length():next);
        if(!done && !kit.manualWind)Mechanism.motor();
        if(done)return publish(root,kit,dir,frames(dir),stock,gate);
        return (kit.manualWind?"V 过片上弦":"已过片")+" · 余 "+((gate.length()-next)/gate.pitch())+" 张";
    }
    private static boolean layers(Path dir)throws IOException{
        Path marker=dir.resolve(DEFERRED);
        return Files.exists(marker) && Files.size(marker)>0;
    }
    static List<FilmProcess> choices(Path dir){
        return FilmProcess.options(stock(dir),dir.resolve(DEFERRED).toFile().length()>0);
    }
    private static Path destination(Path dir,FilmProcess process){
        String suffix=dir.getFileName().toString().substring(5);
        if(process!=FilmProcess.NORMAL){
            int gate=Math.max(suffix.lastIndexOf("_135_"),suffix.lastIndexOf("_120_"));
            if(gate<0)throw new IllegalArgumentException("Invalid roll name");
            suffix=suffix.substring(0,gate)+process.tag()+suffix.substring(gate);
        }
        return dir.resolveSibling(PREFIX+suffix);
    }
    static boolean selectable(Path dir){
        return waiting(dir) && (dir.getFileName().toString().contains("_135_") || dir.getFileName().toString().contains("_120_")) && stock(dir)!=null && Files.isRegularFile(dir.resolve(DEFERRED))
                && choices(dir).stream().noneMatch(process->Files.exists(destination(dir,process)));
    }
    // Stage the complete selection next to its destination. A failure before the
    // directory rename leaves the original exposures available for a retry.
    static Path develop(Path dir,FilmProcess process)throws IOException{
        return develop(dir,process,(n,total)->{});
    }
    static synchronized Path develop(Path dir,FilmProcess process,java.util.function.BiConsumer<Integer,Integer> progress)throws IOException {
        if(!selectable(dir) || !choices(dir).contains(process))
            throw new IOException("Invalid roll or process");
        var files=frames(dir);
        if(files.isEmpty())throw new IOException("Empty roll");
        boolean latent=layers(dir);
        Path target=destination(dir,process);
        Path stage=Files.createTempDirectory(dir,".select-");
        try{
            int index=0;
            for(Path frame:files){
                progress.accept(++index,files.size());
                Path source=!latent && process.crossed() && !blank(frame)?alternate(frame):frame;
                if(!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS) || Files.size(source)==0)
                    throw new IOException("Missing exposure: "+source);
                Path out=stage.resolve(frame.getFileName().toString().replace(".frame",".png"));
                if(latent && !blank(frame)){
                    LatentFrame.develop(source,out,stock(dir),lastGate(List.of(frame)),process);
                    continue;
                }
                try{Files.createLink(out,source);}
                catch(IOException | UnsupportedOperationException e){Files.copy(source,out);}
            }
            Files.move(stage,target);
        }catch(IOException | RuntimeException e){
            try(var staged=Files.list(stage)){
                for(Path p:staged.toList())Files.deleteIfExists(p);
            }
            Files.deleteIfExists(stage);
            throw e;
        }
        try{
            for(Path frame:files){
                Files.deleteIfExists(alternate(frame));
                Files.deleteIfExists(frame);
            }
            Files.deleteIfExists(dir.resolve(DEFERRED));
            Files.deleteIfExists(dir.resolve(SEALED));
            Files.deleteIfExists(dir);
        }catch(IOException e){
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Unused film candidates retained in {}",dir,e);
        }
        return target;
    }
    static boolean hasFrames(Path root,Stock stock,Gate gate){return Files.isDirectory(pending(root,stock,gate));}
}
