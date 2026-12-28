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


final class DuelGear {
    static int find(ClientPlayerEntity p,int kind){
        var inv=p.getInventory();
        for(int j=-1;j<36;j++){
            int i=j<0?inv.selectedSlot:j;
            var s=inv.getStack(i);
            if(s.isEmpty())continue;
            if(switch(kind){
                case 0 -> s.getItem() instanceof SwordItem;
                case 1 -> s.getItem() instanceof AxeItem;
                case 2 -> s.isOf(Items.SPLASH_POTION) && (PotionUtil.getPotion(s)==Potions.HEALING ||
                    PotionUtil.getPotion(s)==Potions.STRONG_HEALING);
                default -> s.isOf(Items.ENCHANTED_GOLDEN_APPLE);
            })return i;
        }
        return -1;
    }

  static int equip(Fight f,int kind) {
    var p=f.slot.player;
    int i=find(p,kind);
    if (i<9) return i;
    if (p.currentScreenHandler!=p.playerScreenHandler || !p.currentScreenHandler.getCursorStack().isEmpty())
      return -1;
    int free=-1;
    for (int j=8;j>=0;j--) {
      var stack=p.getInventory().getStack(j);
      if (stack.isEmpty()) { free=j; break; }
      if (free<0 && !(stack.getItem() instanceof SwordItem) && !(stack.getItem() instanceof AxeItem))
        free=j;
    }
    if (free<0) free=(p.getInventory().selectedSlot+1)%9;
    f.slot.manager.clickSlot(p.playerScreenHandler.syncId,i,free,SlotActionType.SWAP,p);
    return find(p,kind)==free?free:-1;
  }

  int eating,throwAt,healAt,appleAt;
  boolean recover(Fight f,Control c,ClientPlayerEntity b,PlayerEntity e) {
    int t=f.t;
    if (eating>0) {
      if (b.isUsingItem() && t<eating) {
        if (e!=null) {
          c.lookAt(e.getX(),e.getEyeY(),e.getZ());
          f.walk(c,b,-1,0,false);
        }
        return true;
      }
      if (b.isUsingItem()) c.releaseUse();
      eating=0;
    }
    if (throwAt>0) {
      c.look(b.getYaw(),84);
      if (t>=throwAt) {
        if (b.getMainHandStack().isOf(Items.SPLASH_POTION) && c.use(false)) f.pots++;
        throwAt=0;
        healAt=t+(int)Math.round(f.opt(8)*20);
      }
      return true;
    }
    if (b.isUsingItem()) return false;
    float hp=b.getHealth()*100/b.getMaxHealth();
    if (f.enabled(1) && hp<=f.opt(6) && t>=healAt && b.isOnGround()) {
      int pot=equip(f,2);
      if (pot>=0) {
        c.hotbar(pot);
        float yaw=e==null?b.getYaw():(float)Math.toDegrees(Math.atan2(e.getX()-b.getX(),b.getZ()-e.getZ()));
        c.look(yaw,84);
        throwAt=t+1;
        return true;
      }
    }
    if (f.enabled(2) && hp<=f.opt(7) && t>=appleAt && !b.hasStatusEffect(StatusEffects.REGENERATION)) {
      int apple=equip(f,3);
      if (apple>=0) {
        c.hotbar(apple);
        if (c.use(false)) {
          f.apples++;
          eating=t+38;
          appleAt=t+(int)Math.round(f.opt(9)*20);
          return true;
        }
        appleAt=t+10;
      }
    }
    return false;
  }
}
