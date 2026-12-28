package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Same-volume moves, reversible as a group. A conflicting destination never gets replaced. */
record MediaTrash(Map<Path,Path> files) {
    static MediaTrash video(Path movie)throws IOException{
        var sources=new ArrayList<Path>();
        sources.add(movie);
        companion(sources,ReplayMetadata.sidecar(movie),ReplayMetadata.HEADER);
        companion(sources,movie.resolveSibling(movie.getFileName()+".csv"),LogRecorder.REPORT_HEADER);
        return move(movie.getParent(),sources);
    }
    // A matching filename alone does not identify an OMT report. Read only the known ASCII header.
    private static void companion(List<Path> files,Path csv,String header)throws IOException{
        if(!Files.isRegularFile(csv,LinkOption.NOFOLLOW_LINKS))return;
        try(var in=Files.newInputStream(csv,LinkOption.NOFOLLOW_LINKS)){
            String prefix=new String(in.readNBytes(header.length()+2),java.nio.charset.StandardCharsets.US_ASCII);
            if(prefix.startsWith(header+"\n") || prefix.equals(header+"\r\n"))files.add(csv);
        }
    }
    static MediaTrash move(Path root,List<Path> sources)throws IOException{
        if(sources.isEmpty())throw new IOException("No media");
        var trash=root.resolve(".trash");
        if(Files.isSymbolicLink(trash))throw new IOException("Invalid trash folder");
        var dir=Files.createDirectory(Files.createDirectories(trash).resolve(System.currentTimeMillis()+"-"+UUID.randomUUID()));
        var paths=new LinkedHashMap<Path,Path>();
        for(var p:sources){
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Missing file");
            paths.put(p,dir.resolve(p.getFileName()));
        }
        var result=new MediaTrash(Map.copyOf(paths));result.apply(false);return result;
    }
    void restore()throws IOException{apply(true);}
    private void apply(boolean undo)throws IOException{
        var moved=new LinkedHashMap<Path,Path>();
        try{
            for(var pair:files.entrySet()){
                Path from=undo?pair.getValue():pair.getKey(),to=undo?pair.getKey():pair.getValue();
                Files.move(from,to);moved.put(to,from);
            }
        }catch(IOException e){
            for(var pair:moved.entrySet())try{Files.move(pair.getKey(),pair.getValue());}catch(IOException err){e.addSuppressed(err);}
            throw e;
        }
    }
}
