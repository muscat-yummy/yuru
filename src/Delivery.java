package yuru;

import static yuru.Y.*;
import baritone.api.pathing.goals.GoalNear;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Identifier;

final class Delivery {
  static final Map<String,Set<Item>> tables=new HashMap<>();
  static final Map<Accounts.Slot,Delivery> jobs=new IdentityHashMap<>();
  final Set<Item> items;
  final Accounts.Slot host=Accounts.root;
  final long deadline=System.nanoTime()+120_000_000_000L;
  int next, sent;
  boolean moving;
  Delivery(Set<Item> items) {this.items=items;}
  static Set<Item> items(Set<String> ids) {
    if(tables.isEmpty()) {
      try(var in=new InputStreamReader(Ui.resource("drops.json"),StandardCharsets.UTF_8)) {
        JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e->{
          Set<Item> items=new HashSet<>();
          for(var v:e.getValue().getAsJsonArray()) items.add(Registries.ITEM.get(new Identifier(v.getAsString())));
          tables.put(e.getKey(),items);
        });
      } catch(IOException ex) {return Set.of();}
    }
    Set<Item> out=new HashSet<>();
    for(String id:ids) out.addAll(tables.getOrDefault(id,Set.of()));
    return out;
  }
  static int find(Accounts.Slot slot,Set<Item> items) {
    var p=slot.player;
    for(int i=9;i<=44;i++) {
      var stack=p.playerScreenHandler.getSlot(i).getStack();
      if(!stack.isEmpty() && !stack.hasNbt() && items.contains(stack.getItem())) return i;
    }
    return -1;
  }
  static void track(Set<Identifier> ids) {
    var s=Accounts.current;
    if(s==null) return;
    s.pickSlot=-1;
    s.haulBlocks.clear();
    for(var id:ids) if(id.getNamespace().equals("minecraft")) s.haulBlocks.add(id.getPath());
  }
  static boolean worn(net.minecraft.item.ItemStack stack) {
    return stack.isIn(net.minecraft.registry.tag.ItemTags.PICKAXES) && stack.isDamageable()
        && Durability.low(stack.getMaxDamage(),stack.getDamage());
  }
  static int spare(Accounts.Slot s) {
    return Durability.spare(i->{
      var item=s.player.getInventory().getStack(i);
      return item.isIn(net.minecraft.registry.tag.ItemTags.PICKAXES) && !worn(item);
    });
  }
  static boolean beforeDig(boolean area,net.minecraft.util.math.BlockPos pos) {
    var s=Accounts.current;
    if(s==null || s==Accounts.root || s==Accounts.active || s.player.isCreative()) return true;
    if(area) {
      var id=Registries.BLOCK.getId(s.world.getBlockState(pos).getBlock());
      if(id.getNamespace().equals("minecraft")) s.haulBlocks.add(id.getPath());
    }
    var stack=s.player.getMainHandStack();
    if(stack.isIn(net.minecraft.registry.tag.ItemTags.PICKAXES)) s.pickSlot=s.player.getInventory().selectedSlot;
    if(!flag("work.rule.11") || !worn(stack)) return true;
    // Baritone may reselect a faster, worn tool even after switching to a spare.
    int replacement=spare(s);
    if(replacement<0 || replacement>=9) return false;
    s.player.getInventory().selectedSlot=s.pickSlot=replacement;
    return true;
  }
  static void autoCollect() {
    for(var s:Accounts.slots.values()) {
      if(s==Accounts.root || s==Accounts.active || !s.ready() || s.control!=null || s.paused
          || jobs.containsKey(s) || !s.player.isAlive() || s.player.isSpectator() || s.player.isCreative()) continue;
      var dig=Excavation.get(s.bot);
      if(!s.bot.getMineProcess().isActive() && (dig==null || !dig.isActive())) continue;
      if(!worn(s.player.getMainHandStack()) &&
          (s.pickSlot<0 || !worn(s.player.getInventory().getStack(s.pickSlot)))) continue;
      int replacement=spare(s);
      if(replacement>=0) {
        var p=s.player;
        var inv=p.getInventory();
        int dest=worn(p.getMainHandStack())?inv.selectedSlot:s.pickSlot;
        if(replacement<9) {
          if(inv.selectedSlot==dest) inv.selectedSlot=replacement;
          s.pickSlot=replacement;
        } else if(p.currentScreenHandler==p.playerScreenHandler && p.playerScreenHandler.getCursorStack().isEmpty()) {
          Accounts.scope(s,()->{
            s.manager.clickSlot(p.playerScreenHandler.syncId,replacement==40?45:replacement,dest,SlotActionType.SWAP,p);
            return null;
          });
          s.pickSlot=dest;
        }
        continue;
      }
      var drops=items(s.haulBlocks);
      Accounts.scope(s,()->Jobs.execute("stop"));
      if(!Accounts.root.ready() || !Accounts.root.player.isAlive()
          || s.world.getRegistryKey()!=Accounts.root.world.getRegistryKey()) {
        say(s.user+" の採掘を停止。本体に戻れません");
        continue;
      }
      jobs.put(s,new Delivery(drops));
      say(s.user+"  ツルハシ耐久25%以下のため回収に移行");
    }
  }
  static String begin(Set<String> workers,Set<String> ids) {
    Set<Item> items=items(ids);
    int count=0;
    for(String name:workers) {
      var s=Accounts.slots.get(name);
      if(s==null || s==Accounts.root || s==Accounts.active || !s.ready() || s.player.isCreative()
          || s.world.getRegistryKey()!=Accounts.root.world.getRegistryKey() || find(s,items)<0) continue;
      Controls.clear(s,"回収");
      Accounts.scope(s,()->Jobs.execute("stop"));
      jobs.put(s,new Delivery(items)); count++;
    }
    return count==0?"待機中のサブに対象品がありません":count+" 人が本体へ届けます";
  }
  static void cancel(Accounts.Slot s) {
    if(jobs.remove(s)!=null && s.ready()) s.bot.getCustomGoalProcess().onLostControl();
  }
  static void tick() {
    for(var s:List.copyOf(jobs.keySet())) {
      var job=jobs.get(s);
      if(!dark || job.host!=Accounts.root || !s.ready() || s==Accounts.active || s.control!=null
          || !job.host.ready() || Accounts.slots.get(s.user)!=s || !s.player.isAlive() || !job.host.player.isAlive()
          || s.world.getRegistryKey()!=job.host.world.getRegistryKey() || System.nanoTime()>job.deadline) {
        cancel(s); say(s.user+" の回収を中止"); continue;
      }
      Accounts.scope(s,()->{job.step(s);return null;});
    }
  }
  void step(Accounts.Slot s) {
    var p=s.player;
    if(p.currentScreenHandler!=p.playerScreenHandler || !p.playerScreenHandler.getCursorStack().isEmpty()
        || p.isSpectator() || p.isCreative() || ticks<next) return;
    int i=find(s,items);
    if(i<0 && sent>0) {cancel(s);say(s.user+" が "+sent+" 個を本体の足元に渡しました");return;}
    var receiver=s.world.getPlayerByUuid(host.player.getUuid());
    if(receiver==null || p.distanceTo(receiver)>1.6 || !p.canSee(receiver)) {
      s.bot.getCustomGoalProcess().setGoalAndPath(new GoalNear(host.player.getBlockPos(),1));
      moving=true; next=ticks+30; return;
    }
    if(moving) {s.bot.getPathingBehavior().cancelEverything();moving=false;next=ticks+5;return;}
    if(i<0) {cancel(s);say(s.user+" が本体に戻りました");return;}
    if(receiver.isSpectator() || p.isInLava() || receiver.isOnFire()
        || s.world.getPlayers().stream().anyMatch(o->o!=p && o!=receiver && !o.isSpectator() && o.distanceTo(receiver)<2
          && Accounts.slots.values().stream().noneMatch(t->t.player!=null && t.player.getUuid().equals(o.getUuid())))) return;
    var stack=p.playerScreenHandler.getSlot(i).getStack();
    if(host.player.getInventory().getEmptySlot()<0 && host.player.getInventory().main.stream().noneMatch(
        v->!v.hasNbt() && v.isOf(stack.getItem()) && v.getCount()+stack.getCount()<=v.getMaxCount())) return;
    p.setYaw((float)Math.toDegrees(Math.atan2(receiver.getZ()-p.getZ(),receiver.getX()-p.getX()))-90);
    p.setPitch(65);
    p.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket.LookAndOnGround(p.getYaw(),65,p.isOnGround()));
    sent+=stack.getCount();
    s.manager.clickSlot(p.playerScreenHandler.syncId,i,1,SlotActionType.THROW,p);
    next=ticks+10;
  }
}
