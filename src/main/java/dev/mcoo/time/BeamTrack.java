package dev.mcoo.time;

import java.util.*;
import dev.mcoo.time.LaserDamage.Hit;

/** Reconstruct tick-stepped positions with a one-tick moving average.
 * Only affects long exposures. Never bridge gaps or a different source. */
final class BeamTrack {
    private static final long TICK=50_000_000L;
    private record Point(long time,Hit hit){}
    record Segment(Hit start,Hit end){}
    private static final class Track {
        final Deque<Point> points=new ArrayDeque<>();
        Hit last;
    }
    private final Map<Integer,Track> tracks=new HashMap<>();
    void clear(){tracks.clear();}
    void retain(List<Hit> beams){
        tracks.keySet().removeIf(id->beams.stream().noneMatch(hit->hit.id()==id));
    }
    Segment sample(Hit hit,long time){
        var track=tracks.computeIfAbsent(hit.id(),id->new Track());
        var points=track.points;
        Hit start=track.last==null?hit:track.last;
        if(!points.isEmpty() && time<=points.getLast().time)points.clear();
        points.addLast(new Point(time,hit));
        double u=0,v=0;
        long remaining=TICK;
        var iter=points.descendingIterator();
        while(iter.hasNext()){
            Point q=iter.next();
            long duration=iter.hasNext()?Math.min(remaining,time-q.time):remaining;
            u+=duration*(double)q.hit.u();
            v+=duration*(double)q.hit.v();
            remaining-=duration;
            time=q.time;
            if(remaining==0){
                while(iter.hasNext()){iter.next();iter.remove();}
                break;
            }
        }
        track.last=new Hit(hit.id(),(float)(u/TICK),(float)(v/TICK),hit.power(),hit.rgb());
        return new Segment(start,track.last);
    }
}
