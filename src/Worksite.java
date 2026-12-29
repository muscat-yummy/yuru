package yuru;

import static yuru.Y.*;
import baritone.api.*;
import baritone.api.schematic.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.block.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;

final class Worksite {
  static final String[] labels={"水への進入を避ける","移動中のブロック破壊","足場の設置","ダッシュ","飛び越し","真下掘り","水バケツで着地","持ち物の自動整理","下から一層ずつ建築","露出した鉱石だけ採掘"};
  static Settings.Setting<Boolean> setting(int i) {
    var s=BaritoneAPI.getSettings();
    return switch(i) {
      case 1 -> s.allowBreak;
      case 2 -> s.allowPlace;
      case 3 -> s.allowSprint;
      case 4 -> s.allowParkour;
      case 5 -> s.allowDownward;
      case 6 -> s.allowWaterBucketFall;
      case 7 -> s.allowInventory;
      case 8 -> s.buildInLayers;
      default -> s.allowOnlyExposedOres;
    };
  }
  static boolean value(int i) {
    return i==0?BaritoneAPI.getSettings().blocksToAvoid.value.contains(Blocks.WATER):setting(i).value;
  }
  static void apply(int i,boolean v) {
    if(i!=0) setting(i).value=v;
    else {
      var avoid=BaritoneAPI.getSettings().blocksToAvoid;
      var list=new ArrayList<>(avoid.value);
      list.removeIf(b->b==Blocks.WATER);
      if(v) list.add(Blocks.WATER);
      avoid.value=list;
    }
  }
  static boolean initialized;
  static void init() {
    if(initialized) return;
    for(int i=0;i<labels.length;i++)
      if(cfg.containsKey("work.rule."+i)) apply(i,flag("work.rule."+i));
    initialized=true;
  }
  static void change(int i) {
    boolean next=!value(i);
    apply(i,next);
    put("work.rule."+i,next);
    save();
  }

  static BlockPos a,b,origin;
  static IStaticSchematic model;
  static String file="",status="";
  static boolean loading,fill;
  static Object world;
  static Plan preview;
  static void checkWorld() {
    if(world!=mc().world) {
      world=mc().world;
      a=b=origin=null;
      preview=null;
    }
  }
  static BlockPos aim(boolean adjacent) {
    if(mc().crosshairTarget instanceof BlockHitResult h && h.getType()==HitResult.Type.BLOCK)
      return adjacent?h.getBlockPos().offset(h.getSide()):h.getBlockPos();
    return mc().player==null?null:mc().player.getBlockPos();
  }
  static String xyz(BlockPos p) {return p==null?"未指定":p.getX()+"  "+p.getY()+"  "+p.getZ();}
  static File folder() { return new File(mc().runDirectory,"schematics"); }
  static List<File> files() {
    var system=BaritoneAPI.getProvider().getSchematicSystem();
    File[] fs=folder().listFiles(f->f.isFile() && system.getByFile(f).isPresent());
    return fs==null?List.of():Arrays.stream(fs).sorted().toList();
  }
  static void load(File f) {
    if(loading) return;
    preview=null; model=null; file=f.getName(); loading=true; status="読み込み中…";
    var format=BaritoneAPI.getProvider().getSchematicSystem().getByFile(f);
    CompletableFuture.supplyAsync(()->{
      try(var in=new BufferedInputStream(new FileInputStream(f))) {
        if(f.length()>16777216) return null;
        return format.orElseThrow().parse(in);
      } catch(Exception | LinkageError ex) { return null; }
    }).whenComplete((result,error)->mc().execute(()->{
      model=result; loading=false; status=model==null?"読込失敗。形式と容量 (16 MiB 以下) を確認":"";
    }));
  }
  record Plan(BlockPos min,int w,int h,int d,BlockState material,IStaticSchematic shape) {
    String size(){return w+" × "+h+" × "+d;}
    boolean valid() {
      return w>0 && h>0 && d>0 && w<=512 && h<=512 && d<=512 && (long)w*h*d<=2000000
          && min.getY()>=mc().world.getBottomY() && min.getY()+h<=mc().world.getTopY()
          && mc().world.getWorldBorder().contains(min) && mc().world.getWorldBorder().contains(min.add(w-1,h-1,d-1));
    }
    boolean clearing() { return shape==null && material.isAir(); }

    int[] plots(int workers) {
      int[] weights=new int[w*d];
      var world=mc().world;
      var pos=new BlockPos.Mutable();
      for(int x=0;x<w;x++) for(int z=0;z<d;z++) {
        int index=Plots.index(x,z,w,d);
        int bx=min.getX()+x, bz=min.getZ()+z;
        // Unloaded columns are unknown, not already cleared.
        if(!world.isChunkLoaded(bx>>4,bz>>4)){weights[index]=h;continue;}
        for(int y=0;y<h;y++) {
          pos.set(bx,min.getY()+y,bz);
          var state=world.getBlockState(pos);
          if(!state.isAir() && !(state.getBlock() instanceof FluidBlock)
              && state.getHardness(world,pos)>=0) weights[index]++;
        }
      }
      return Plots.divide(weights,workers);
    }
    ISchematic slice(int start,int stop) {
      return new ISchematic() {
        public int widthX(){return w;}
        public int heightY(){return h;}
        public int lengthZ(){return d;}
        public boolean inSchematic(int x,int y,int z,BlockState current) {
          int n=clearing()?Plots.index(x,z,w,d):(w>=d?x:z);
          return n>=start && n<stop && ISchematic.super.inSchematic(x,y,z,current)
              && (shape==null || !shape.getDirect(x,y,z).isAir());
        }
        public BlockState desiredState(int x,int y,int z,BlockState current,List<BlockState> available) {
          return shape==null?material:shape.getDirect(x,y,z);
        }
      };
    }
  }
  static Plan plan(boolean schematic,String id) {
    if(schematic) return model==null || origin==null?null:
        new Plan(origin,model.widthX(),model.heightY(),model.lengthZ(),null,model);
    if(a==null || b==null) return null;
    return new Plan(new BlockPos(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ())),
        Math.abs(a.getX()-b.getX())+1,Math.abs(a.getY()-b.getY())+1,Math.abs(a.getZ()-b.getZ())+1,
        (fill?Registries.BLOCK.get(new Identifier(id)):Blocks.AIR).getDefaultState(),null);
  }
  static String start(Plan p,Set<String> names) {
    if(mc().world==null || p==null || !p.equals(preview) || world!=mc().world || !p.valid()) return "位置を再確認してください";
    if(names.isEmpty()) return "左からキャラを選択";
    var s=BaritoneAPI.getSettings();
    if(s.schematicOrientationX.value || s.schematicOrientationY.value || s.schematicOrientationZ.value
        || !s.buildRepeat.value.equals(Vec3i.ZERO) || !s.buildSubstitutes.value.isEmpty())
      return "Baritone の原点反転・繰り返し・置換を解除";
    if(!s.allowBreak.value && p.material==Blocks.AIR.getDefaultState()) return "ルールでブロック破壊を許可";
    if(!s.allowPlace.value && p.material!=Blocks.AIR.getDefaultState()) return "ルールで設置を許可";
    int length=Math.max(p.w,p.d),count=Math.min(length,names.size()),i=0;
    List<Accounts.Slot> team=new ArrayList<>();
    for(String name:names) {
      var slot=Accounts.slots.get(name);
      if(slot==null && !name.equals(Accounts.hostName())) return "参加中のキャラを選択";
      if(slot!=null && (!slot.ready() || slot.world.getRegistryKey()!=mc().world.getRegistryKey())) return "全員同じディメンションで実行";
      team.add(slot);
    }
    int[] cuts=p.clearing()?p.plots(names.size()):null;
    if(cuts!=null) {
      if(cuts.length==0) return "掘れるブロックがありません";
      count=cuts.length-1;
    }
    for(var slot:team) {
      if(i>=count) break;
      var part=cuts==null?p.slice(length*i/count,length*(i+1)/count):p.slice(cuts[i],cuts[i+1]);
      if(slot==null) build(part,p.min);
      else {
        Delivery.cancel(slot);
        Controls.clear(slot,"建築開始");
        Accounts.scope(slot,()->{build(part,p.min);return null;});
      }
      i++;
    }
    preview=null;
    return count+" 人で作業開始";
  }
  static void build(ISchematic part,BlockPos min) {
    Jobs.execute("stop");
    IBaritone bot=Accounts.agent();
    if(bot==null) bot=BaritoneAPI.getProvider().getPrimaryBaritone();
    bot.getBuilderProcess().build("Yuru",part,min);
  }
}
