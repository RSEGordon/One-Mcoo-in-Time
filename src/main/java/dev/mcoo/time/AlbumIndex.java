package dev.mcoo.time;

import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Background catalog scan: group companions by path, never by bare file name. */
record AlbumIndex(List<Path> shots,List<Path> legacy,Set<Path> raws,List<Path> rolls) {
    static boolean edited(Path base){return base.getParent().endsWith("Edits") || base.getFileName().toString().contains("_EDIT_");}
    static AlbumIndex scan(Path folder,CameraKit.Body camera,Library catalog,BooleanSupplier cancelled) throws java.io.IOException {
        Files.createDirectories(folder);
        Map<Path,Long> shots=new HashMap<>();
        Set<Path> waiting=new LinkedHashSet<>();
        Set<Path> rawFiles=new HashSet<>();
        for(Path source:MediaFolders.sources(camera)){
            if(!Files.isDirectory(source,LinkOption.NOFOLLOW_LINKS))continue;
            if(cancelled.getAsBoolean())return null;
            catalog.load(source);
            try(var paths=Files.walk(source,2)) {
                paths.takeWhile(p->!cancelled.getAsBoolean()).forEach(p->{
                    if(camera==CameraKit.Body.FILM && Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS) && FilmRoll.selectable(p))
                        waiting.add(p);
                    if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))return;
                    String n=p.getFileName().toString();
                    if(!p.getParent().getFileName().toString().equals("Log") && n.matches(".+\\.(png|jpg|tif|dng|exr)")){
                        var base=p.resolveSibling(n.substring(0,n.length()-4));
                        shots.merge(base,p.toFile().lastModified(),Math::max);
                        if(n.endsWith(".dng") || n.endsWith(".exr"))rawFiles.add(base);
                    }
                });
            }
        }
        var ordered=shots.keySet().stream().sorted(Comparator.<Path>comparingLong(shots::get).reversed()).toList();
        var list=new ArrayList<Path>();var unknown=new ArrayList<Path>();
        var expected=Library.Source.valueOf(camera.name());
        for(var path:ordered){
            if(cancelled.getAsBoolean())return null;
            if(FilmRoll.published(path.getParent())!=(camera==CameraKit.Body.FILM))continue;
            if(path.getParent().endsWith("Edits")){list.add(path);continue;}
            var source=Library.source(path);
            if(source==expected)list.add(path);
            else if(source==Library.Source.LEGACY && camera==CameraKit.Body.DIGITAL)unknown.add(path);
        }
        list.stream().map(Path::getParent).filter(FilmRoll::published).forEach(waiting::add);
        var rolls=waiting.stream().sorted(Comparator.comparing((Path p)->p.getFileName().toString().substring(5)).reversed()).toList();
        return new AlbumIndex(List.copyOf(list),List.copyOf(unknown),Set.copyOf(rawFiles),rolls);
    }
}
