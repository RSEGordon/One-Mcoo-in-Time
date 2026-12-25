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
            FilmChemistry.repeat=null;
            Files.move(dir,root.resolve("WAIT_"+name.substring(PREFIX.length())));
            return "已收卷 · Backspace 打开暗盒选择冲洗方式";
        }
        for(Path p:files)if(p.toString().endsWith(".frame"))Files.move(p,p.resolveSibling(p.getFileName().toString().replace(".frame",".png")));
        Files.move(dir,root.resolve(name));
        return "整卷完成 · "+files.size()+" 张 · Backspace 查看";
    }
    static void back(Viewfinder view,boolean repeat){
        var k=view.kit;
        Path dir=pending(Capture.albumRoot(),k.film,k.gate);
        try{
            var files=frames(dir);
            if(Capture.busy() || files.isEmpty() || !layers(dir) || Files.exists(dir.resolve(SEALED)))
                throw new IOException("No open layer roll");
            if(repeat){
                FilmChemistry.repeat=files.getLast();
                k.wind();
                view.notify("下一次快门叠加到上一格");
            }else{
                Files.writeString(dir.resolve("opened"),Integer.toString(files.size()));
                view.notify("后盖已打开并关闭 · 当前卷漏光");
            }
        }catch(IOException e){view.notify("需要已曝光且未封卷的新格式胶卷");}
    }
    static String write(Path root,CameraKit kit,Stock stock,Gate gate,String time,Shot shot,LatentFrame latent)throws IOException {
        if(!kit.canExpose(stock,gate))throw new IOException("Loaded roll mismatch");
        Path dir=pending(root,stock,gate);Files.createDirectories(dir);
        if(Files.exists(dir.resolve(SEALED)))throw new IOException("Roll was rewound");
        var files=frames(dir);
        if(!files.isEmpty() && lastGate(files)!=gate)throw new IOException("Film gate mismatch");
        if(!files.isEmpty() && files.getLast().equals(FilmChemistry.repeat)){
            Path previous=files.getLast();
            var saved=LatentFrame.read(previous);
            var old=saved.latent();
            if(old.width()!=latent.width() || old.height()!=latent.height() || old.sensorWidth()!=latent.sensorWidth())
                throw new IOException("Exposure size changed");
            old.add(latent);
            Path tmp=dir.resolve("writing.tmp");
            old.store(tmp,saved.meta());
            Files.move(tmp,previous,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            FilmChemistry.repeat=null;
            kit.commitFilm(stock,gate,length(files));
            return "多重曝光完成 · 未增加画格";
        }
        int used=Math.max(length(files),kit.length(stock,gate));
        int next=used+gate.pitch();
        if(next>gate.length() || full(files,gate))throw new IOException("Roll is full");
        String frame=String.format(Locale.ROOT,"%03d_%03d_%s_%s.frame",files.size()+1,next,time,gate.name());
        Path temporary=dir.resolve("writing.tmp");
        Path marker=dir.resolve(DEFERRED);
        if(files.isEmpty()){FilmChemistry.start(dir);Files.writeString(marker,"layers-v1");}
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
        if(!layers(dir)){
            Files.deleteIfExists(FilmLab.master(temporary));
            Files.deleteIfExists(Path.of(temporary+".holes"));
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
    record Bath(FilmProcess process,int temperature,long time){
        static Bath saved(Path dir){
            Path note=dir.resolve(".lab/bath");
            if(!Files.isRegularFile(note,LinkOption.NOFOLLOW_LINKS))return null;
            try{
                if(Files.size(note)>100)return null;
                String[] fields=Files.readString(note).split(" ");
                if(fields.length!=3)return null;
                return new Bath(FilmProcess.valueOf(fields[0]),Integer.parseInt(fields[1]),Long.parseLong(fields[2]));
            }catch(IOException | IllegalArgumentException invalid){return null;}
        }
        static Bath begin(Path dir,FilmProcess process,int temperature)throws IOException{
            Path stage=dir.resolve(".lab");
            if(!Files.exists(stage))Files.createDirectory(stage);
            if(!Files.isDirectory(stage,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid stage");
            Path note=stage.resolve("bath");
            if(!Files.exists(note)){
                Path tmp=Files.createTempFile(stage,"recipe-",".tmp");
                Files.writeString(tmp,process.name()+" "+temperature+" "+System.currentTimeMillis());
                Files.move(tmp,note,StandardCopyOption.ATOMIC_MOVE);
            }
            var bath=saved(dir);
            if(bath==null || bath.process!=process || bath.temperature!=temperature)
                throw new IOException("Cannot change a committed process");
            return bath;
        }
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
    static Path develop(Path dir,FilmProcess process,java.util.function.BiConsumer<Integer,Integer> progress)throws IOException {
        return develop(dir,process,0,progress);
    }
    static Path develop(Path dir,FilmProcess process,int temperature,java.util.function.BiConsumer<Integer,Integer> progress)throws IOException {
        return develop(dir,process,temperature,progress,net.minecraft.client.Minecraft.getInstance());
    }
    static synchronized Path develop(Path dir,FilmProcess process,int temperature,
            java.util.function.BiConsumer<Integer,Integer> progress,java.util.concurrent.Executor render)throws IOException {
        if(!selectable(dir) || !choices(dir).contains(process))
            throw new IOException("Invalid roll or process");
        var files=frames(dir);
        if(files.isEmpty())throw new IOException("Empty roll");
        boolean latent=layers(dir);
        Path target=destination(dir,process);
        Path stage=dir.resolve(".lab");
        long time=Bath.begin(dir,process,temperature).time();
        if(latent)FilmBase.freeze(dir,stock(dir),process,temperature);
        int index=0;
        for(Path frame:files){
            progress.accept(++index,files.size());
            Path source=!latent && process.crossed() && !blank(frame)?alternate(frame):frame;
            if(!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS) || Files.size(source)==0)
                throw new IOException("Missing exposure: "+source);
            Path out=stage.resolve(frame.getFileName().toString().replace(".frame",".png"));
            if(latent && !blank(frame)){
                Path receipt=Path.of(out+".done");
                if(FilmCheckpoint.valid(receipt,source,out))continue;
                Files.deleteIfExists(receipt);
                Files.deleteIfExists(out);
                Files.deleteIfExists(out.resolveSibling(out.getFileName().toString().replace(".png",".omtneg")));
                Files.deleteIfExists(Path.of(out+".holes"));
                LatentFrame.develop(source,out,stock(dir),lastGate(List.of(frame)),process,
                        FilmChemistry.load(source,temperature,time),render);
                FilmCheckpoint.commit(receipt,source,out);
                continue;
            }
            Files.deleteIfExists(out);
            try{Files.createLink(out,source);}
            catch(IOException | UnsupportedOperationException e){Files.copy(source,out);}
        }
        publish(stage,target);
        try{
            for(Path frame:files){
                Files.deleteIfExists(alternate(frame));
                Files.deleteIfExists(frame);
            }
            Files.deleteIfExists(dir.resolve("opened"));
            Files.deleteIfExists(dir.resolve("condition"));
            Files.deleteIfExists(dir.resolve(DEFERRED));
            Files.deleteIfExists(dir.resolve(SEALED));
            Files.deleteIfExists(dir);
        }catch(IOException e){
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Unused film candidates retained in {}",dir,e);
        }
        return target;
    }
    private static void publish(Path stage,Path target)throws IOException{
        // A freshly closed preview can still be open in a Windows file indexer.
        // Retry only the directory rename. Never replace an existing roll.
        for(int attempt=0;;attempt++){
            try{Files.move(stage,target);return;}
            catch(AccessDeniedException busy){
                if(attempt>=6 || Files.exists(target,LinkOption.NOFOLLOW_LINKS))throw busy;
                try{Thread.sleep(25L<<attempt);}
                catch(InterruptedException interrupted){
                    Thread.currentThread().interrupt();
                    throw new IOException("Roll publication interrupted",interrupted);
                }
            }
        }
    }
    static boolean hasFrames(Path root,Stock stock,Gate gate){return Files.isDirectory(pending(root,stock,gate));}
}
