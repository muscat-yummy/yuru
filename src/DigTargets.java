package yuru;

import static yuru.Y.*;
import baritone.api.*;
import java.util.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class DigTargets {
  private static final Map<IBaritone,DigTargets> jobs=new WeakHashMap<>();
  private final Set<Identifier> ids=new HashSet<>();
  private BlockPos locked;
  private Object world;
  private final DigWatch watch=new DigWatch();
  static IBaritone current() {
    var bot=Accounts.agent();
    return bot==null?BaritoneAPI.getProvider().getPrimaryBaritone():bot;
  }
  public static void release(Object process) {
    if(jobs.isEmpty()) return;
    for(var e:jobs.entrySet()) if(e.getKey().getMineProcess()==process) {
      e.getValue().locked=null;

      e.getValue().ids.clear();
    }
  }
  static boolean manual(IBaritone bot) {
    if(Accounts.background() || mc().currentScreen!=null || !mc().options.attackKey.isPressed()) return false;
    bot.getInputOverrideHandler().clearAllKeys();
    return true;
  }
  public static boolean hold(Object process) {
    if(mc().player!=null && current().getMineProcess()==process && manual(current())) return true;
    if(jobs.isEmpty() || Jobs.paused || mc().player==null) return false;
    var bot=current();
    var job=jobs.get(bot);
    if(job==null || bot.getMineProcess()!=process) return false;
    var pos=job.locked;
    if(pos==null) return false;
    var state=mc().world.getBlockState(pos);
    var ctx=bot.getPlayerContext();
    double reach=Math.min(mc().interactionManager.getReachDistance(),ctx.playerController().getBlockReachDistance());
    var aim=baritone.api.utils.RotationUtils.reachable(ctx,pos,reach);
    if(job.world!=mc().world || state.isAir() || aim.isEmpty()
        || job.watch.stalled(mc().interactionManager.getBlockBreakingProgress(),
            state.calcBlockBreakingDelta(mc().player,mc().world,pos))) {
      job.locked=null;
      return false;
    }
    bot.getInputOverrideHandler().clearAllKeys();
    bot.getLookBehavior().updateTarget(aim.get(),true);
    if(ctx.isLookingAt(pos)) bot.getInputOverrideHandler().setInputForceState(baritone.api.utils.input.Input.CLICK_LEFT,true);
    return true;
  }


  static void command(IBaritone bot,String cmd) {
    var job=new DigTargets();
    jobs.put(bot,job);
    for(String word:cmd.split("\\s+")) {
      if(word.equalsIgnoreCase("mine") || word.matches("[0-9]+")) continue;
      Identifier id=Identifier.tryParse(word);
      if(id!=null && Registries.BLOCK.containsId(id)) job.ids.add(id);
    }
    Delivery.track(job.ids);
  }
  public static boolean allow(Object manager,BlockPos pos) {
    if(manager!=mc().interactionManager || mc().player==null || mc().world==null || Jobs.paused) return true;
    var bot=Accounts.agent();
    if(bot==null) bot=BaritoneAPI.getProvider().getPrimaryBaritone();
    var dig=Excavation.get(bot);
    boolean area=dig!=null && dig.isActive();
    if(!area && !bot.getMineProcess().isActive()) return true;
    if(!DigPolicy.fromController(baritone.api.utils.IPlayerController.class)) return true;
    var job=jobs.computeIfAbsent(bot,b->new DigTargets());
    if(area && !dig.accepts(pos)) return false;
    boolean passage=!area && !job.ids.isEmpty()
        && !job.ids.contains(Registries.BLOCK.getId(mc().world.getBlockState(pos).getBlock()));
    if(passage && !Worksite.value(10)) return false;
    var hit=bot.getPlayerContext().objectMouseOver();
    if(!(hit instanceof net.minecraft.util.hit.BlockHitResult h)
        || h.getType()!=net.minecraft.util.hit.HitResult.Type.BLOCK || !pos.equals(h.getBlockPos())
        || !DigWatch.reachable(mc().player.getEyePos().squaredDistanceTo(h.getPos()),
            mc().interactionManager.getReachDistance(),bot.getPlayerContext().playerController().getBlockReachDistance())) return false;
    if(!Delivery.beforeDig(area,pos)) return false;
    // Pathing owns the timing of support and tunnel blocks.
    if(passage) { job.locked=null; return true; }
    if(!area && !pos.equals(job.locked)) {
      job.watch.reset();
      job.locked=pos.toImmutable();
      job.world=mc().world;
    }


    return true;
  }
}
