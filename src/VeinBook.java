package yuru;

import java.util.*;
import java.util.function.Predicate;

/** Client-thread reservations. Never mutate Baritone's asynchronously refreshed lists. */
final class VeinBook<K> {
  record Point(int x, int y, int z) {
    boolean near(Point other, int radius) {
      return Math.abs(x-other.x)<=radius && Math.abs(y-other.y)<=radius
          && Math.abs(z-other.z)<=radius;
    }
  }
  record Claim(String dimension, Set<Point> points, int tick) {}
  private final Map<K, Claim> claims = new HashMap<>();

  void release(K key) { claims.remove(key); }
  void clear() { claims.clear(); }
  void sweep(int now, Predicate<K> alive) {
    claims.entrySet().removeIf(e -> now-e.getValue().tick()>60 || !alive.test(e.getKey()));
  }

  // Input is sorted by proximity by MineProcess.prune. Prefer an unfinished vein.
  Set<Point> allocate(K key, String dimension, List<Point> candidates, int tick) {
    var old=claims.get(key);
    var others=new ArrayList<Set<Point>>();
    for (var e:claims.entrySet())
      if (!e.getKey().equals(key) && e.getValue().dimension().equals(dimension))
        others.add(e.getValue().points());
    var free=new LinkedHashSet<Point>();
    Point preferred=null;
    outer: for (var p:candidates) {
      for (var group:others)
        for (var q:group) if (p.near(q,1)) continue outer;
      free.add(p);
      if (preferred==null && old!=null && old.dimension().equals(dimension)
          && old.points().contains(p)) preferred=p;
    }
    if (free.isEmpty()) {
      release(key);
      return Set.of();
    }
    var anchor=preferred!=null?preferred:free.iterator().next();
    var group=new LinkedHashSet<Point>();
    group.add(anchor);
    // Bound growth for continuous deposits (stone, dirt, etc.).
    var queue=new ArrayDeque<Point>();
    queue.add(anchor);
    while (!queue.isEmpty()) {
      var q=queue.removeFirst();
      for (var p:free)
        if (p.near(anchor,4) && p.near(q,1) && group.add(p)) queue.addLast(p);
    }
    claims.put(key,new Claim(dimension,group,tick));
    return group;
  }
}
