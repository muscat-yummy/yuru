package trial;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.world.*;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.gen.*;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.util.math.Vec3d;
import yuru.Y;

/** Integrated-server fixture. No network servers or user worlds. */
public class Driver {
  static int age, phase, kind, round, checks, bad;
  static final int[] drops = {4,4,5,8,16,32,48,4,7,16,32,48};
  static double x,y,z;
  static volatile CowEntity cow;
  static long start;
  static final MinecraftClient c = MinecraftClient.getInstance();

  static void log(String msg){System.out.println("IMPACT "+msg);}
  static void phase(int n){phase=n;age=0;}
  static void check(boolean ok,String msg){
    checks++;
    if(!ok)bad++;
    if(!ok||round==0)log((ok?"OK ":"FAIL ")+msg);
  }
  static void end(){
    phase=99;
    log("END rounds="+round+" checks="+checks+" failures="+bad+" elapsed="+((System.nanoTime()-start)/1000000000L));
    c.scheduleStop();
  }

  public static void tick(){
    if(phase>=90)return;
    try{
      age++;
      if(age>1500){bad++;log("timeout phase "+phase+" kind="+kind);end();return;}
      if(phase==0){
        if(c.currentScreen instanceof TitleScreen&&c.isFinishedLoading()&&c.getOverlay()==null){
          phase(1);Y.dark=true;
          var rules=new GameRules();
          rules.get(GameRules.NATURAL_REGENERATION).set(false,null);
          rules.get(GameRules.DO_MOB_SPAWNING).set(false,null);
          var info=new LevelInfo("Impact",GameMode.SURVIVAL,false,Difficulty.NORMAL,true,rules,DataConfiguration.SAFE_MODE);
          c.createIntegratedServerLoader().createAndStart("Impact"+System.currentTimeMillis(),info,
              new GeneratorOptions(9,false,false),
              r->r.get(RegistryKeys.WORLD_PRESET).get(WorldPresets.FLAT).createDimensionsRegistryHolder(),c.currentScreen);
        }
        return;
      }
      var p=c.player;
      var server=c.getServer();
      if(p==null||server==null)return;
      var host=server.getPlayerManager().getPlayer(p.getUuid());
      if(host==null)return;
      switch(phase){
        case 1 -> {
          if(c.currentScreen!=null||!p.isOnGround()||age<130)return;
          x=p.getX();y=p.getY();z=p.getZ();
          start=System.nanoTime();log("start "+x+" "+y+" "+z);phase(2);
        }
        case 2 -> {
          if(age<24)return;
          int height=drops[kind];
          Y.put("on.NoFall",kind!=0);Y.put("fallPulse",kind>=7);
          server.execute(()->{
            host.setHealth(20);host.getHungerManager().setFoodLevel(20);
            host.fallDistance=0;host.setVelocity(Vec3d.ZERO);host.requestTeleport(x,y+height,z);
          });
          phase(3);
        }
        case 3 -> {
          if(p.getY()>y+2){if(kind==4||kind==10)Y.key(Y.menu());phase(4);}
        }
        case 4 -> {
          if(!p.isOnGround()||Math.abs(p.getY()-y)>.01)return;
          if(c.currentScreen!=null)c.setScreen(null);
          phase(5);
        }
        case 5 -> {
          if(age<7)return;
          float hp=host.getHealth();
          check(kind==0?hp<20:hp==20,"fall "+kind+" h="+drops[kind]+" hp="+hp);
          if(!host.isAlive()){end();return;}
          if(++kind<drops.length)phase(2);else{kind=0;phase(6);}
        }
        case 6 -> {
          if(age<10||!p.isOnGround())return;
          int k=kind;
          Y.put("on.NoFall",true);Y.put("fallPulse",false);Y.put("on.Criticals",k!=0);
          Y.put("v.critMode",k==0?0:(k-1)%3);
          Y.put("critAuraOnly",k>=7&&k<=10);
          Y.put("KillAura.2",true);Y.put("v.KillAura",3.0);
          p.setYaw(0);p.setPitch(19);
          server.execute(()->{
            var w=server.getOverworld();
            var mob=EntityType.COW.create(w);
            mob.setAiDisabled(true);mob.setSilent(true);mob.refreshPositionAndAngles(x,y,z+2,180,0);
            w.spawnEntity(mob);cow=mob;
          });
          phase(7);
        }
        case 7 -> {
          if(age<8||cow==null||p.getAttackCooldownProgress(.5f)<1)return;
          var mob=c.world.getEntityById(cow.getId());if(mob==null)return;
          if(kind>=4&&kind<=6||kind>=8&&kind<=10)Y.put("on.KillAura",true);
          else {
            if(kind==11)p.setSprinting(true);
            c.interactionManager.attackEntity(p,mob);
          }
          phase(8);
        }
        case 8 -> {
          if(age<16&&cow.getHealth()==10)return;
          Y.put("on.KillAura",false);
          float damage=10-cow.getHealth();
          check(Math.abs(damage-((kind==0||kind==7)?1:1.5))<.01,"hit "+kind+" damage="+damage);
          var old=cow;cow=null;server.execute(old::discard);
          if(++kind<=11){phase(6);return;}
          round++;kind=0;long elapsed=(System.nanoTime()-start)/1000000000L;
          log("round="+round+" checks="+checks+" failures="+bad+" seconds="+elapsed);
          if(bad>0||elapsed>=Integer.getInteger("trial.seconds",3600)){end();return;}
          phase(2);
        }
      }
    }catch(Throwable e){bad++;e.printStackTrace();end();}
  }
}
