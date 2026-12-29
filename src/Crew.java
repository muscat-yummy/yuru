package yuru;

import java.util.HashMap;
import java.util.Map;

// Accessed on the client tick thread only. A paused worker cannot strand a claim.
final class Crew<T> {
  private record Claim(Object owner,int tick) {}
  private final Map<T,Claim> claims=new HashMap<>();

  boolean available(T target,Object worker,int now) {
    Claim c=claims.get(target);
    return c==null || c.owner==worker || now-c.tick>40;
  }
  boolean take(T target,Object worker,int now) {
    if(!available(target,worker,now)) return false;
    release(worker);
    claims.put(target,new Claim(worker,now));
    return true;
  }
  void release(Object worker) { claims.values().removeIf(c->c.owner==worker); }
}
