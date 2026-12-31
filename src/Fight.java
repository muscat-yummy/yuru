package yuru;
import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.item.*;
import net.minecraft.potion.*;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import yuru.api.YuruAddon.Control;
import static yuru.Combat.*;
import net.minecraft.screen.slot.SlotActionType;


final class Fight {
  Accounts.Slot slot;
  final String user;
  final Mode mode;
  final Patrol patrol;
  final DuelGear gear = new DuelGear();
  Footwork brain=new Footwork();
  UUID id;
  String target="–", phase="", reason="";
  int t, expire, lastSwing=-100, lastHit=-100, attempts, hits, taken, best, combo, pots, apples, axes;
  float damage, received, prevSelf, prevEnemy;
  boolean hurt,hit;
  Vec3d previous;
  PlayerEntity tracked;

  Fight(Accounts.Slot s,Mode mode,PlayerEntity enemy) {
    slot=s;
    user=s.user;
    this.mode=mode;
    patrol=mode.security()?new Patrol(s,mode):null;
    t=mode==Mode.Counter || mode.security()?0:-100;
    prevSelf=hp(s.player);
    phase="警戒中";
    if (enemy!=null) lock(enemy);
  }
  static float hp(PlayerEntity p) { return p.getHealth()+p.getAbsorptionAmount(); }
  double opt(int i) { return value(user,i); }
  boolean enabled(int i) { return opt(i)>=.5; }
  String state() { return t<0?"開始まで "+((-t+19)/20)+" 秒":phase; }
  List<String> stats() {
    return List.of(mode+"   /   "+target+"   /   "+Math.max(0,t)/20+" 秒",
        "攻撃  "+attempts+"     推定命中  "+hits+"     被弾  "+taken,
        "最大コンボ  "+best+"     盾への斧攻撃  "+axes,
        String.format(Locale.ROOT,"推定与ダメージ  %.1f     被ダメージ  %.1f",damage,received),
        "ポーション  "+pots+"     金リンゴ  "+apples,
        reason.isEmpty()?state():reason);
  }
  void detach() {
    if (slot.player!=null) account(slot.player,tracked);
    slot=null;
    tracked=null;
  }
  void lock(PlayerEntity e) {
    id=e.getUuid();
    target=e.getGameProfile().getName();
    tracked=e;
    previous=null;
    prevEnemy=hp(e);
    lastSwing=lastHit=-100;
    combo=0;
    hit=false;
    brain=new Footwork();
  }
  void confirm() {
    if (t-lastSwing>10 || lastHit>=lastSwing) return;
    hit=true;
    hits++;
    combo=t-lastHit<=23?combo+1:1;
    best=Math.max(best,combo);
    lastHit=t;
  }
  void account(ClientPlayerEntity b,PlayerEntity e) {
    received+=Math.max(0,prevSelf-hp(b));
    prevSelf=hp(b);
    if (e!=null) {
      if (t-lastSwing<=10 && hp(e)<prevEnemy) {
        damage+=prevEnemy-hp(e);
        confirm();
      }
      prevEnemy=hp(e);
    }
  }
  void step(Control c) {
    var b=slot.player;
    t++;
    if (b.isSpectator()) { Controls.clear(slot,"サブが観戦モード"); return; }
    if(patrol!=null){patrol.step(this,c);return;}
    var e=id==null?null:slot.world.getPlayerByUuid(id);
    account(b,e);
    String end=null;
    if (id!=null) {
      if (e==null) end=tracked!=null && tracked.isDead()?"相手死亡":"相手退出";
      else if (e.isDead()) end="相手死亡";
      else if (!e.isAlive()) end="相手退出";
      else if (e.isSpectator()) end="相手が観戦モード";
      else if (b.distanceTo(e)>40) end="相手が範囲外";
      else if (mode==Mode.Counter && t>=expire) end="反撃終了";
      if (end!=null) {
        if (mode!=Mode.Counter) { Controls.clear(slot,end); return; }
        id=null;
        tracked=e=null;
        target="–";
        combo=0;
      }
    }
    if (t<0) return;
    if (DuelGear.find(b,0)<0 && DuelGear.find(b,1)<0) { Controls.clear(slot,"使用できる武器なし"); return; }
    if (gear.recover(this,c,b,e)) { phase="回復中"; return; }
    int weapon=DuelGear.equip(this,0);
    if (weapon<0) weapon=DuelGear.equip(this,1);
    if (weapon<0) { Controls.clear(slot,"使用できる武器なし"); return; }
    if (e==null) {
      phase="警戒中";
      c.hotbar(weapon);
      hurt=hit=false;
      return;
    }
    tracked=e;
    boolean shield=enabled(0) && e.isBlocking() && e.getActiveItem().isOf(Items.SHIELD) && b.distanceTo(e)<5.5;
    int axe=shield?DuelGear.equip(this,1):-1;
    if (axe>=0) weapon=axe;
    boolean changed=b.getInventory().selectedSlot!=weapon;
    if (changed) c.hotbar(weapon);
    var eye=b.getEyePos();
    var pos=e.getPos();
    var delta=previous==null?Vec3d.ZERO:pos.subtract(previous);
    previous=pos;
    double inset=e.getWidth()*.4;
    c.lookAt(pos.x+MathHelper.clamp(delta.x*.65,-inset,inset),
        pos.y+MathHelper.clamp(eye.y-pos.y+delta.y*.4,.15,e.getHeight()*.85),
        pos.z+MathHelper.clamp(delta.z*.65,-inset,inset));
    float charge=c.cooldown();
    boolean aimed=c.aimedEntity()==e.getId() && b.canSee(e);
    boolean swing=!changed && charge>=.96f && e.hurtTime<=1 && aimed && c.attack(e.getId());
    if (swing) {
      lastSwing=t;
      attempts++;
      if (axe>=0) axes++;
    }
    if (hurt) combo=0;
    var plan=brain.plan(t,pos.subtract(b.getPos()).horizontalLength(),charge,hurt,hit,
        swing && enabled(3),enabled(5));
    hurt=hit=false;
    phase=plan.forward()<0?"後退中":aimed || b.distanceTo(e)<3.1?"交戦中":"追跡中";
    walk(c,b,plan.forward(),enabled(4)?plan.lateral():0,plan.sprint());
  }

  void walk(Control c,ClientPlayerEntity p,int forward,int side,boolean sprint) {
    if (forward==0 && side==0) return;
    for (int[] dir:new int[][]{{forward,side},{forward,-brain.side},{forward,brain.side},
        {0,brain.side},{0,-brain.side}}) {
      int f=dir[0],s=dir[1];
      if (f==0 && s==0) continue;
      double yaw=Math.toRadians(p.getYaw());
      Vec3d offset=new Vec3d(s*Math.cos(yaw)-f*Math.sin(yaw),0,
          f*Math.cos(yaw)+s*Math.sin(yaw)).normalize().multiply(.76);
      Box box=p.getBoundingBox().offset(offset);
      var world=p.getWorld();
      if (world.containsFluid(box.stretch(0,-.5,0))) continue;
      boolean obstacle=!world.isSpaceEmpty(p,box);
      if (obstacle && (!p.isOnGround() || !world.isSpaceEmpty(p,box.offset(0,1,0))
          || !world.isSpaceEmpty(p,p.getBoundingBox().offset(0,1,0)))) continue;
      if (!obstacle && world.isSpaceEmpty(p,box.offset(0,-(p.isOnGround()?.75:1.9),0))) continue;
      c.move(f,s,obstacle,false,sprint && f>0 && p.getHungerManager().getFoodLevel()>6);
      return;
    }
  }
}
