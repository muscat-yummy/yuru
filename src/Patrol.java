package yuru;

import static yuru.Y.*;
import java.util.*;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.*;
import yuru.api.YuruAddon.Control;

final class Patrol {
  final BlockPos home;
  final boolean escort;
  int point, next, routeAt, shieldUntil;
  Vec3d waypoint, threat;

  Patrol(Accounts.Slot s, Combat.Mode mode) {
    home=s.player.getBlockPos().toImmutable();
    escort=mode==Combat.Mode.Bodyguard;
    point=Math.floorMod(s.user.hashCode(),8);
  }
  static String key(String u, Combat.Mode m) { return "guard."+u+"."+m.name()+"."; }
  static boolean players(String u, Combat.Mode m) {
    return Boolean.parseBoolean(cfg.getProperty(key(u,m)+"players",""+(m==Combat.Mode.Alsok)));
  }
  static boolean mobs(String u, Combat.Mode m) {
    return Boolean.parseBoolean(cfg.getProperty(key(u,m)+"mobs",""+(m==Combat.Mode.Bodyguard)));
  }
  static boolean eligible(LivingEntity e,boolean people,boolean monsters) {
    if(!e.isAlive() || e.isSpectator()) return false;
    if(e instanceof PlayerEntity p)
      return people && !p.isCreative() && !Trust.friendly(p.getGameProfile().getName());
    return monsters && e instanceof HostileEntity;
  }
  static Vec3d incoming(Fight f,Box main) {
    var w=f.slot.world;
    var self=f.slot.player.getBoundingBox().expand(.2);
    Vec3d source=null;
    int earliest=15;
    for(var arrow:w.getEntitiesByClass(PersistentProjectileEntity.class,main.expand(45),
        a->a.getVelocity().lengthSquared()>.02)) {
      if(arrow.getOwner() instanceof PlayerEntity p && Trust.friendly(p.getGameProfile().getName())) continue;
      Vec3d pos=arrow.getPos(),v=arrow.getVelocity();
      for(int i=0;i<earliest;i++){
        Vec3d end=pos.add(v);
        if(main.raycast(pos,end).isPresent() || self.raycast(pos,end).isPresent()){
          earliest=i;
          source=arrow.getPos().subtract(arrow.getVelocity().normalize().multiply(4));
          break;
        }
        pos=end;
        v=v.multiply(.99).add(0,arrow.hasNoGravity()?0:-.05,0);
      }
    }
    if(source!=null) return source;
    for(var e:w.getEntitiesByClass(LivingEntity.class,main.expand(36),
        a->eligible(a,true,true) && a.getActiveItem().isOf(Items.BOW))){
      Vec3d eye=e.getEyePos(), delta=main.getCenter().subtract(eye);
      if(delta.normalize().dotProduct(e.getRotationVec(1))>.975) return eye;
    }
    return null;
  }
  static boolean equipShield(Fight f) {
    var b=f.slot.player;
    if(b.getOffHandStack().isOf(Items.SHIELD)) return true;
    if(b.currentScreenHandler!=b.playerScreenHandler || !b.playerScreenHandler.getCursorStack().isEmpty()) return false;
    for(int i=0;i<36;i++) if(b.getInventory().getStack(i).isOf(Items.SHIELD)){
      f.slot.manager.clickSlot(b.playerScreenHandler.syncId,i<9?36+i:i,40,SlotActionType.SWAP,b);
      return b.getOffHandStack().isOf(Items.SHIELD);
    }
    return false;
  }
  void step(Fight f,Control c) {
    var b=f.slot.player;
    var w=f.slot.world;
    var main=Accounts.root;
    f.account(b,null);
    if(escort && (main==null || !main.ready() || !main.player.isAlive()
        || main.world.getRegistryKey()!=w.getRegistryKey())){
      if(b.isUsingItem()) c.releaseUse();
      f.phase="本体を待機中"; return;
    }
    Vec3d center=escort?main.player.getPos():Vec3d.ofBottomCenter(home);
    double radius=MathHelper.clamp(num(key(f.user,f.mode)+"radius",escort?8:16),4,32);
    boolean people=players(f.user,f.mode), monsters=mobs(f.user,f.mode);
    if(escort){
      Vec3d danger=incoming(f,main.player.getBoundingBox().expand(.25));
      if(danger!=null){threat=danger;shieldUntil=f.t+5;}
      if(f.t<shieldUntil && equipShield(f) && !b.getItemCooldownManager().isCoolingDown(Items.SHIELD)){
        f.phase="盾で防御中";
        if(b.isUsingItem() && !b.getActiveItem().isOf(Items.SHIELD)) c.releaseUse();
        c.lookAt(threat.x,threat.y,threat.z);
        if(!b.isUsingItem()) c.use(true);
        Vec3d d=threat.subtract(center);
        move(f,c,center.add(new Vec3d(d.x,0,d.z).normalize().multiply(1.3)),.24,true);
        return;
      }
      if(b.getActiveItem().isOf(Items.SHIELD)) c.releaseUse();
    }
    LivingEntity enemy=null;
    double best=Double.MAX_VALUE;
    if(b.getPos().distanceTo(center)<=radius+2){
      for(var e:w.getEntitiesByClass(LivingEntity.class,new Box(center,center).expand(radius),
          a->eligible(a,people,monsters) && a.getPos().squaredDistanceTo(center)<=radius*radius)){
        double score=e.getPos().distanceTo(center)+b.distanceTo(e)*.45+(b.canSee(e)?0:6);
        if(score<best){best=score;enemy=e;}
      }
    }
    f.target=enemy==null?"–":enemy.getName().getString();
    if(f.gear.recover(f,c,b,enemy instanceof PlayerEntity p?p:null)){f.phase="回復中";return;}
    if(enemy!=null){
      f.phase="迎撃中";
      int weapon=enemy.isBlocking()?DuelGear.equip(f,1):-1;
      if(weapon<0) weapon=DuelGear.equip(f,0);
      if(weapon<0) weapon=DuelGear.equip(f,1);
      if(weapon<0){Controls.clear(f.slot,"武器なし");return;}
      c.hotbar(weapon);
      var aim=enemy.getBoundingBox().getCenter();
      c.lookAt(aim.x,aim.y,aim.z);
      if(b.getEyePos().distanceTo(aim)<3.1 && b.canSee(enemy) && c.cooldown()>=.94f
          && c.attack(enemy.getId())){f.attempts++;f.lastSwing=f.t;}
      move(f,c,enemy.getPos(),b.canSee(enemy)?1.65:.45,true);
    } else if(escort) {
      f.phase="護衛中";
      move(f,c,center,2,false);
    } else {
      f.phase="巡回中";
      double angle=point*Math.PI/4;
      Vec3d goal=center.add(Math.cos(angle)*radius*.65,0,Math.sin(angle)*radius*.65);
      if(next==0) next=f.t+100;
      if(f.t>=next || b.getPos().subtract(goal).horizontalLength()<1){
        point=(point+1)%8; next=f.t+100; routeAt=0;
      }
      move(f,c,goal,.4,false);
    }
  }

  // Search only walkable cells. Never dig through the building being protected.
  static boolean free(Accounts.Slot s,BlockPos p){
    var state=s.world.getBlockState(p);
    return state.getCollisionShape(s.world,p).isEmpty() && state.getFluidState().isEmpty()
        && !state.isOf(net.minecraft.block.Blocks.FIRE);
  }
  static boolean stand(Accounts.Slot s,BlockPos p){
    var floor=s.world.getBlockState(p.down());
    return free(s,p) && free(s,p.up()) && floor.isSideSolidFullSquare(s.world,p.down(),Direction.UP)
        && !floor.isOf(net.minecraft.block.Blocks.MAGMA_BLOCK);
  }
  static Vec3d route(Accounts.Slot s,Vec3d goal){
    BlockPos start=s.player.getBlockPos(), best=start;
    var first=new HashMap<BlockPos,BlockPos>();
    var queue=new ArrayDeque<BlockPos>();
    queue.add(start);first.put(start,start);
    double score=Vec3d.ofBottomCenter(start).squaredDistanceTo(goal);
    while(!queue.isEmpty() && first.size()<360 && score>.35){
      var p=queue.remove();
      for(var dir:Direction.Type.HORIZONTAL){
        var q=p.offset(dir);
        if(first.containsKey(q)) continue;
        if(!stand(s,q)){
          if(free(s,p.up(2)) && stand(s,q.up())) q=q.up();
          else if(free(s,q.up()) && stand(s,q.down())) q=q.down();
          else continue;
        }
        if(first.putIfAbsent(q,p.equals(start)?q:first.get(p))!=null) continue;
        queue.add(q);
        double d=Vec3d.ofBottomCenter(q).squaredDistanceTo(goal);
        if(d<score){score=d;best=q;}
      }
    }
    return start.equals(best)?null:Vec3d.ofBottomCenter(first.get(best));
  }
  void move(Fight f,Control c,Vec3d goal,double stop,boolean facing){
    var b=f.slot.player;
    var delta=goal.subtract(b.getPos());
    if(delta.horizontalLength()<stop && Math.abs(delta.y)<1.5){routeAt=0;return;}
    Vec3d ahead=b.getPos().add(new Vec3d(delta.x,0,delta.z).normalize().multiply(.8));
    if(!b.horizontalCollision && stand(f.slot,BlockPos.ofFloored(ahead)) && Math.abs(delta.y)<1.5){
      waypoint=goal;routeAt=0;
    } else if(f.t>=routeAt){
      waypoint=route(f.slot,goal);routeAt=f.t+5;
    }
    if(waypoint==null) return;
    Vec3d d=waypoint.subtract(b.getPos());
    float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
    if(!facing)c.look(yaw,0);
    double turn=Math.toRadians(yaw-b.getYaw());
    c.move((float)Math.cos(turn),(float)-Math.sin(turn),b.isOnGround() && d.y>.45,false,
        !facing && delta.horizontalLength()>5);
  }
}
