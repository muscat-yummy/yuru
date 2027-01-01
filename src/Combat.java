package yuru;

import static yuru.Y.*;
import java.util.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;

public final class Combat {
  enum Mode {
    Duel("自分と対戦"), Target("相手を指定"), Counter("自動反撃"),
    Bodyguard("ボディーガード"), Alsok("ALSOK");
    boolean security(){return this==Bodyguard || this==Alsok;}
    final String label;
    Mode(String label) { this.label = label; }
    public String toString() { return label; }
  }
  static final Map<Accounts.Slot, Fight> live = new IdentityHashMap<>();
  static final Map<String, Fight> recent = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static final Map<String, String> drafts = new HashMap<>();
  static final ArrayDeque<String> messages = new ArrayDeque<>();
  static Accounts.Slot chosen;
  static String last = "";
  static final String[] options = {"斧で盾を崩す","自動回復ポーション","金リンゴを自動で食べる","ダッシュを入れ直す",
      "左右に動く","連続攻撃から離脱","ポーションを使う体力 (%)","金リンゴを食べる体力 (%)","ポーションの間隔 (秒)","金リンゴの間隔 (秒)"};
  static final double[] min = {0,0,0,0,0,0,1,1,.1,1};
  static final double[] max = {1,1,1,1,1,1,100,100,30,120};
  static final double[] def = {1,1,1,1,1,1,50,65,1.2,20};
  static String key(String user,int i) { return "combat."+user+"."+i; }
  static int setting(String k) {
    if (!k.matches("v\\.combat\\.[A-Za-z0-9_]{1,16}\\.[0-9]")) return -1;
    return k.charAt(k.length()-1)-'0';
  }
  static double value(String user,int i) {
    return Math.max(min[i],Math.min(max[i],num(key(user,i),def[i])));
  }
  static Mode mode(String user) {
    try { return Mode.valueOf(cfg.getProperty("duelMode."+user,"Duel")); }
    catch (IllegalArgumentException ex) { return Mode.Duel; }
  }
  static List<Accounts.Slot> subs() {
    return Accounts.slots.values().stream().filter(Addons::ready).toList();
  }
  static String state(Accounts.Slot s) {
    var f=live.get(s);
    if(LineUp.running(s)) return "整列中";
    return f==null?(Dance.dancing(s)?"ダンス中":"待機中"):f.state();
  }
  static String totals(String user) {
    int w=(int)num("wins."+user,0),l=(int)num("losses."+user,0);
    return w+" 勝   "+l+" 敗    勝率 "+(w+l==0?"–":Math.round(100.0*w/(w+l))+"%");
  }
  static String report(String msg) {
    last=msg;
    messages.add(msg);
    return msg;
  }
  static void flush() {
    if (chosen!=null && !Addons.ready(chosen)) chosen=null;
    while (!messages.isEmpty()) say(messages.remove());
  }
  static String start(Accounts.Slot s,Mode mode,String name) {
    if (!dark || !Addons.ready(s)) return report("参加中のサブを選択してください");
    String prefix=s.user+"  /  ";
    if (s==Accounts.active) return report(prefix+"手動操作中です。F8 で切り替えてください");
    if (s.control!=null) return report(prefix+"先に "+s.control.source+" を停止してください");
    var p=s.player;
    if (!p.isAlive()) return report(prefix+"リスポーンしてください");
    if (p.isSpectator()) return report(prefix+"観戦中です");
    if (DuelGear.find(p,0)<0 && DuelGear.find(p,1)<0) return report(prefix+"剣か斧が必要です");
    PlayerEntity enemy=null;
    if(mode==Mode.Bodyguard && (Accounts.root==null || !Accounts.root.ready()
        || Accounts.root.world.getRegistryKey()!=s.world.getRegistryKey())) return report(prefix+"本体と同じ場所で開始");
    if (mode!=Mode.Counter && !mode.security()) {
      if (mode==Mode.Duel) {
        if (mc().player!=null) enemy=s.world.getPlayerByUuid(mc().player.getUuid());
      } else {
        if (name.isBlank()) return report(prefix+"対戦相手の名前を入力してください");
        for (var other:s.world.getPlayers())
          if (other.getGameProfile().getName().equalsIgnoreCase(name.strip())) enemy=other;
      }
      if (enemy==null) return report(prefix+"同じワールドに相手が見つかりません");
      if (enemy==p) return report(prefix+"自分自身は指定できません");
      if (enemy.isSpectator()) return report(prefix+"相手は観戦中です");
      if (!enemy.isAlive()) return report(prefix+"相手が死亡しています");
      if (p.distanceTo(enemy)>(mode==Mode.Target?32:40)) return report(prefix+"開始範囲外です");
    }
    var f=new Fight(s,mode,enemy);
    boolean working=Accounts.scope(s,()->s.bot.getPathingBehavior().isPathing()
        || s.bot.getMineProcess().isActive() || Jobs.paused
        || s.bot.getPathingControlManager().mostRecentInControl().filter(x->x.isActive()).isPresent());
    if (!Controls.start(s,"Combat",f::step)) return report(prefix+"開始できません");
    live.put(s,f);
    put("duelMode."+s.user,mode.name());
    if (mode==Mode.Target) drafts.put(s.user,name.strip());
    save();
    return report(prefix+(working?"Baritone 停止  /  ":"")+mode+"  "+f.state()
        +(enemy==null?"":"  "+f.target+(enemy.isCreative()?"（相手は無敵）":"")));
  }
  static void ended(Accounts.Slot s,String reason) {
    var f=live.remove(s);
    if (f==null) return;
    f.reason=reason;
    recent.put(s.user,f);
    f.detach();
    if (!f.mode.security() && (reason.equals("相手死亡") || reason.equals("サブ死亡"))) {
      String k=(reason.equals("相手死亡")?"wins.":"losses.")+s.user;
      put("v."+k,(int)num(k,0)+1);
      save();
    }
    report(s.user+"  /  "+reason);
  }
  static void stopAll() {
    for (var s:List.copyOf(live.keySet())) Controls.clear(s,"手動停止");
  }
  static void stop(Accounts.Slot s) {
    if (live.containsKey(s)) Controls.clear(s,"手動停止");
    else report(s.user+"  /  停止中");
  }
  public static void damage(Object handler,EntityDamageS2CPacket packet) {
    for (var f:live.values()) {
      var p=f.slot.player;
      if (p==null || p.networkHandler!=handler && !(Accounts.root!=null && Accounts.root.player!=null && Accounts.root.player.networkHandler==handler && Bedrock.connections.values().stream().anyMatch(be->be.sim.slot!=null && be.sim.slot.player==p))) continue;
      var world=p.getWorld();
      var cause=world.getEntityById(packet.sourceCauseId());
      if (!(cause instanceof PlayerEntity) &&
          world.getEntityById(packet.sourceDirectId()) instanceof ProjectileEntity shot)
        cause=shot.getOwner();
      if (packet.entityId()==p.getId()) {
        f.taken++;
        f.hurt=true;
        if (f.mode==Mode.Counter && cause instanceof PlayerEntity other && other!=p
            && other.isAlive() && !other.isSpectator() && p.distanceTo(other)<=40) {
          if (!other.getUuid().equals(f.id)) {
            f.lock(other);
            if (other.isCreative()) report(f.user+"  /  反撃相手は無敵");
          }
          f.expire=f.t+240;
        }
      } else if (cause==p && f.id!=null && world.getEntityById(packet.entityId()) instanceof PlayerEntity victim
          && victim.getUuid().equals(f.id)) f.confirm();
    }
  }
  static void command(String args) {
    if (!dark) { say("Combat は Advanced で使用できます"); return; }
    String[] a=args.strip().split("\\s+");
    if (args.isBlank() || a.length>2) {
      say("*pvp <名前 | duel | guard | bodyguard | alsok | stop | stats | status> [サブ名]   /   *pvp stop all");
      return;
    }
    String op=a[0].toLowerCase(Locale.ROOT);
    if (op.equals("stop") && a.length==2 && a[1].equalsIgnoreCase("all")) {
      stopAll(); return;
    }
    var s=a.length==2?Accounts.slots.get(a[1]):chosen;
    if (a.length==1 && !Addons.ready(s)) {
      var available=subs().stream().filter(x->x!=Accounts.active && x.player.isAlive()
          && !x.player.isSpectator() && (x.control==null || live.containsKey(x))).toList();
      if (available.size()==1) s=available.get(0);
    }
    if (!Addons.ready(s)) { say("参加中のサブを指定  *pvp "+a[0]+" サブ名"); return; }
    var f=live.get(s);
    switch(op) {
      case "bodyguard" -> start(s,Mode.Bodyguard,"");
      case "alsok" -> start(s,Mode.Alsok,"");
      case "guard" -> start(s,Mode.Counter,"");
      case "duel" -> start(s,Mode.Duel,"");
      case "stop" -> stop(s);
      case "status" -> say(s.user+" / "+(f==null?mode(s.user):f.mode)+" / "+state(s)+(f==null?"":" / "+f.target));
      case "stats" -> {
        say(s.user+"  "+totals(s.user));
        if (f!=null) say(String.join("   ",f.stats()));
        var prev=recent.get(s.user);
        if (prev!=null) say(String.join("   ",prev.stats()));
      }
      default -> start(s,Mode.Target,a[0]);
    }
  }
}
