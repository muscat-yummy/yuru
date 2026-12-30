package yuru;

import static yuru.Y.*;
import baritone.api.*;
import baritone.api.pathing.goals.*;
import baritone.api.process.*;
import baritone.api.utils.RotationUtils;
import baritone.api.utils.input.Input;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.block.*;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;

final class Excavation implements IBaritoneProcess {
  private static final Map<IBaritone,WeakReference<Excavation>> owners=new WeakHashMap<>();
  private final IBaritone bot;
  private final DigWatch watch=new DigWatch();
  private final Map<BlockPos,Integer> retries=new HashMap<>();
  private Crew<BlockPos> crew;
  private int scanStart,scanWait;
  private ClientWorld world;
  private ClientPlayerEntity player;
  private BlockPos min, max, target, destination, scanBest;
  private Vec3d last;
  private Goal route;
  private int tick, stuck, cursor, volume, nextSearch, travelTicks, failures;
  private double score;
  private String status;
  private Excavation(IBaritone bot) { this.bot=bot; }

  static Excavation get(IBaritone bot) {
    var ref=owners.get(bot);
    return ref==null?null:ref.get();
  }
  static void start(IBaritone bot, Worksite.Plan plan,Crew<BlockPos> crew,int index,int count) {
    var job=get(bot);
    if(job==null) {
      job=new Excavation(bot);
      bot.getPathingControlManager().registerProcess(job);
      owners.put(bot,new WeakReference<>(job));
    }
    job.onLostControl();
    job.world=mc().world;
    job.player=mc().player;
    job.crew=crew;
    job.min=plan.min();
    job.max=plan.min().add(plan.w(),plan.h(),plan.d());
    job.volume=plan.w()*plan.h()*plan.d();
    job.scanStart=(int)((long)job.volume*index/count);
    job.scanWait=0;
    job.tick=job.failures=job.nextSearch=0;
    job.status="範囲採掘";
  }
  public boolean isActive(){return world!=null;}
  public boolean isTemporary(){return false;}
  public String displayName0(){return status;}
  public void onLostControl() {
    if(isActive()) bot.getInputOverrideHandler().clearAllKeys();
    if(crew!=null) crew.release(this);
    crew=null;
    world=null; player=null; retries.clear();
    target=destination=scanBest=null; route=null; cursor=stuck=travelTicks=0;
    watch.reset();
  }
  boolean accepts(BlockPos p) {
    return player==mc().player && world==mc().world && (p.equals(target) || (target==null && route!=null))
        && p.getX()>=min.getX() && p.getX()<max.getX()
        && p.getY()>=min.getY() && p.getY()<max.getY()
        && p.getZ()>=min.getZ() && p.getZ()<max.getZ()
        && !support(p) && candidate(p);
  }
  private boolean loaded(BlockPos p) {
    return world.isChunkLoaded(p.getX()>>4,p.getZ()>>4);
  }
  private boolean candidate(BlockPos pos) {
    if(retries.getOrDefault(pos,0)>tick || !crew.available(pos,this,ticks)) return false;
    if(!loaded(pos)) return true;
    var state=world.getBlockState(pos);
    return !state.isAir() && !(state.getBlock() instanceof FluidBlock)
        && state.getHardness(world,pos)>=0 && !BaritoneAPI.getSettings().blocksToDisallowBreaking.value.contains(state.getBlock());
  }
  private boolean support(BlockPos p) {
    return player.getBoundingBox().offset(0,-.06,0).intersects(new Box(p))
        && p.getY()<player.getY();
  }
  private double distance(BlockPos p) {
    return player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(p));
  }
  private double reach() {
    return Math.min(mc().interactionManager.getReachDistance(),bot.getPlayerContext().playerController().getBlockReachDistance());
  }
  private boolean visible(BlockPos p) {
    return loaded(p) && !support(p) && distance(p)<=Math.pow(reach()+.87,2)
        && RotationUtils.reachable(bot.getPlayerContext(),p,reach()).isPresent();
  }
  private BlockPos local() {
    var feet=player.getBlockPos();
    if(feet.getX()+5<min.getX() || feet.getX()-5>=max.getX()
        || feet.getY()+6<min.getY() || feet.getY()-3>=max.getY()
        || feet.getZ()+5<min.getZ() || feet.getZ()-5>=max.getZ()) return null;
    List<BlockPos> options=new ArrayList<>();
    for(var p:BlockPos.iterate(Math.max(min.getX(),feet.getX()-5),Math.max(min.getY(),feet.getY()-3),
        Math.max(min.getZ(),feet.getZ()-5),Math.min(max.getX()-1,feet.getX()+5),
        Math.min(max.getY()-1,feet.getY()+6),Math.min(max.getZ()-1,feet.getZ()+5))) {
      if(loaded(p) && candidate(p) && !support(p)) options.add(p.toImmutable());
    }
    options.sort(Comparator.comparingDouble(p->distance(p)+(p.getY()<feet.getY()?12:0)));
    for(var p:options) if(visible(p)) return p;
    return null;
  }
  private PathingCommand hold() {
    return new PathingCommand(null,PathingCommandType.CANCEL_AND_SET_GOAL);
  }
  private void defer(BlockPos p) {
    crew.release(this);
    retries.put(p,tick+160);
    scanStart=(scanStart+2048)%volume;
    failures++;
    target=destination=null; route=null; watch.reset(); cursor=0; scanBest=null; nextSearch=0;
  }
  private PathingCommand dig() {
    var ctx=bot.getPlayerContext();
    var state=world.getBlockState(target);
    var aim=RotationUtils.reachable(ctx,target,reach());
    if(aim.isEmpty() || support(target)) {
      crew.release(this);target=null; watch.reset(); return hold();
    }
    int best=player.getInventory().selectedSlot;
    boolean protect=flag("work.rule.11") && Accounts.current!=null
        && Accounts.current!=Accounts.root && Accounts.current!=Accounts.active && !player.isCreative();
    float speed=protect && Delivery.worn(player.getMainHandStack())?0:player.getMainHandStack().getMiningSpeedMultiplier(state);
    for(int i=0;i<9;i++) {
      var item=player.getInventory().getStack(i);
      if(protect && Delivery.worn(item)) continue;
      float v=item.getMiningSpeedMultiplier(state);
      if(v>speed){speed=v;best=i;}
    }
    player.getInventory().selectedSlot=best;
    bot.getLookBehavior().updateTarget(aim.get(),true);
    var hit=ctx.objectMouseOver();
    boolean aligned=hit instanceof BlockHitResult h && h.getType()==HitResult.Type.BLOCK
        && target.equals(h.getBlockPos()) && DigWatch.reachable(player.getEyePos().squaredDistanceTo(h.getPos()),
            mc().interactionManager.getReachDistance(),ctx.playerController().getBlockReachDistance());
    int progress=aligned?mc().interactionManager.getBlockBreakingProgress():-1;
    if(watch.stalled(progress,aligned?state.calcBlockBreakingDelta(player,world,target):1f)) {
      defer(target);
      status="再探索中";
      return hold();
    }
    if(aligned) bot.getInputOverrideHandler().setInputForceState(Input.CLICK_LEFT,true);
    status="範囲採掘";
    return hold();
  }
  private Goal approach(BlockPos p) {
    List<Goal> spots=new ArrayList<>();
    for(int dy=-1;dy<=1;dy++) for(var dir:Direction.Type.HORIZONTAL) {
      var spot=p.offset(dir).up(dy);
      if(spot.equals(player.getBlockPos()) || !loaded(spot)) continue;
      if(world.getBlockState(spot).isAir() && world.getBlockState(spot.up()).isAir()
          && world.getBlockState(spot.down()).isSideSolidFullSquare(world,spot.down(),Direction.UP))
        spots.add(new GoalBlock(spot));
    }
    if(!spots.isEmpty()) {
      if(failures>0) return spots.get((failures-1)%spots.size());
      return new GoalComposite(spots.toArray(Goal[]::new));
    }
    var adjacent=new GoalGetToBlock(p);
    if(!adjacent.isInGoal(player.getBlockPos())) return adjacent;
    return new GoalBlock(p.offset(Direction.fromHorizontal(failures%4)));
  }
  // Bound the work per tick even for a two million block plan.
  private void survey() {
    int w=max.getX()-min.getX(),d=max.getZ()-min.getZ();
    if(tick<scanWait) return;
    if(cursor==0) {scanBest=null;score=Double.MAX_VALUE;}
    int stop=Math.min(volume,cursor+2048);
    for(;cursor<stop;cursor++) {
      int n=(scanStart+cursor)%volume;
      BlockPos p=min.add(n%w,max.getY()-min.getY()-1-n/(w*d),n/w%d);
      if(!candidate(p)) continue;
      double cost=distance(p);
      if(cost<score){score=cost;scanBest=p;}
    }
    if(cursor<volume && scanBest==null) return;
    cursor=0;
    if(scanBest==null) {
      if(!retries.isEmpty()) {status="再探索中";scanWait=tick+10;return;}
      onLostControl();return;
    }
    if(!crew.take(scanBest,this,ticks)) return;
    destination=scanBest;scanBest=null;
    route=approach(destination);last=player.getPos();stuck=travelTicks=0;
  }
  public PathingCommand onTick(boolean failed,boolean safe) {
    if(!dark || player!=mc().player || world!=mc().world || !player.isAlive()
        || !BaritoneAPI.getSettings().allowBreak.value || failures>=24) {
      if(failures>=24) say(player.getGameProfile().getName()+"  掘れる位置に移動できないため範囲採掘を停止");
      onLostControl();return null;
    }
    if(safe && DigTargets.manual(bot)) return new PathingCommand(null,PathingCommandType.REQUEST_PAUSE);
    tick++;
    retries.values().removeIf(t->t<=tick);
    BlockPos claim=target!=null?target:destination;
    if(claim!=null && !crew.take(claim,this,ticks)) {
      target=destination=null;route=null;watch.reset();cursor=nextSearch=0;
    }
    if(!safe && route!=null && !failed && stuck++<40)
      return new PathingCommand(route,PathingCommandType.SET_GOAL_AND_PATH);
    bot.getInputOverrideHandler().clearAllKeys();
    if(target!=null && (!loaded(target) || !candidate(target))) {
      if(loaded(target) && world.getBlockState(target).isAir()) failures=0;
      crew.release(this);target=null;watch.reset();nextSearch=0;
    }
    if(target!=null && !visible(target)){
      // Re-approach this block rather than selecting a different one on every aim change.
      destination=target;target=null;watch.reset();
      route=approach(destination);last=player.getPos();stuck=travelTicks=0;nextSearch=tick+5;
    }
    if(target==null && tick>=nextSearch && (player.isOnGround() || player.getAbilities().flying || player.isTouchingWater())) {
      target=local();nextSearch=tick+5;
      if(target!=null){crew.take(target,this,ticks);route=null;destination=null;cursor=0;watch.reset();}
    }
    if(target!=null) return dig();
    if(destination!=null) {
      if(!candidate(destination)) {crew.release(this);destination=null;route=null;cursor=0;}
      else {
        if(player.getPos().squaredDistanceTo(last)>.25){last=player.getPos();stuck=0;}
        if(failed || ++stuck>60 || ++travelTicks>1200 || route.isInGoal(player.getBlockPos())) {
          if(visible(destination)) {target=destination;destination=null;route=null;watch.reset();return dig();}
          defer(destination);return hold();
        }
      }
    }
    if(route==null && cursor==0 && !retries.isEmpty() && tick<nextSearch && tick%5!=0) return hold();
    if(route==null) survey();
    if(!isActive()) return null;
    if(route==null) return hold();
    status="移動中";
    return new PathingCommand(route,PathingCommandType.REVALIDATE_GOAL_AND_PATH);
  }
}
