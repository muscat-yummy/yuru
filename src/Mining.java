package yuru;

import static yuru.Y.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.util.math.BlockPos;

public final class Mining {
  private static final VeinBook<Accounts.Slot> book = new VeinBook<>();
  private static final Set<Accounts.Slot> waiting = new HashSet<>();

  static boolean enabled() { return !flag("baritone.sharedTargets"); }

  static void release(Accounts.Slot s) {
    book.release(s);
    waiting.remove(s);
  }

  static void reset() {
    book.clear();
    waiting.clear();
  }

  static boolean working(Accounts.Slot s) {
    return s.ready() && !s.canceled && s.player.isAlive()
        && !(s==Accounts.current ? Jobs.paused : s.paused)
        && s.bot.getMineProcess().isActive();
  }

  static void sweep() {
    if (!enabled() || Accounts.slots.size()<2) { reset(); return; }
    book.sweep(ticks,Mining::working);
    waiting.removeIf(s -> !working(s));
  }

  static boolean waiting() {
    return enabled() && waiting.contains(Accounts.current);
  }

  private static VeinBook.Point point(BlockPos p) {
    return new VeinBook.Point(p.getX(),p.getY(),p.getZ());
  }

  public static void lost(Object process) {
    if (Thread.currentThread()!=Accounts.owner) return;
    for (var s:Accounts.slots.values())
      if (s.bot.getMineProcess()==process) { release(s); return; }
  }

  public static Stream<BlockPos> candidates(Object process, List<BlockPos> list) {
    var s=Accounts.current;
    if (s==null || Thread.currentThread()!=Accounts.owner || !enabled()
        || s.bot.getMineProcess()!=process || !working(s)) return list.stream();
    var dimension=s.world.getRegistryKey();
    boolean multiple=false;
    for (var other:Accounts.slots.values()) {
      if (other!=s && working(other) && other.world.getRegistryKey().equals(dimension)) {
        multiple=true;
        break;
      }
    }
    if (!multiple || list.isEmpty()) {
      release(s);
      return list.stream();
    }
    var points=list.stream().map(Mining::point).toList();
    var assigned=book.allocate(s,dimension.getValue().toString(),points,ticks);
    if (assigned.isEmpty()) waiting.add(s);
    else waiting.remove(s);
    return list.stream().filter(p -> assigned.contains(point(p)));
  }

  public static boolean blocked(Object process) {
    var s=Accounts.current;
    return s!=null && s.bot.getMineProcess()==process && waiting();
  }
}
