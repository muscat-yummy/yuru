package yuru;

import static yuru.Y.*;
import static yuru.Accounts.*;
import baritone.api.IBaritone;
import baritone.api.event.events.type.EventState;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.*;
import net.minecraft.client.session.Session;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.*;
import net.minecraft.network.*;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.*;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.chunk.*;
import yuru.mix.BedrockWorldAccess;

/** One Java simulation per Bedrock connection. Only same-server Geyser peers
 * visible to the Java client can supply the corresponding Java terrain. */
final class BedrockSlot {
  final Bedrock owner;
  final ItemStack[] inventory=new ItemStack[41];
  final Map<Long,String> names=new HashMap<>(),types=new HashMap<>();
  final Map<UUID,Long> players=new HashMap<>();
  final Set<BlockPos> dirty=new LinkedHashSet<>();
  final Set<Integer> mirrored=new HashSet<>();
  final Map<Long,WorldChunk> chunks=new HashMap<>();
  Slot slot;
  ClientWorld source;
  UUID mirror;
  String mirrorName;
  Vec3d pos;
  int revision,dimension,selected;
  boolean creative,failed;
  float hp=20;
  BedrockSlot(Bedrock owner){this.owner=owner;Arrays.fill(inventory,ItemStack.EMPTY);}
  @SuppressWarnings("unchecked") void send(String op,Object... data){
    if(owner.ready && !owner.closed)((BiConsumer<String,Object[]>)owner.link).accept(op,data);
  }
  static Vec3d vec(Object[] a,int i){
    return new Vec3d((float)a[i],(float)a[i+1],(float)a[i+2]);
  }
  void receive(Object[] a){
    if(owner.closed)return;
    switch((String)a[0]){
      case "spawn","position" -> {
        pos=vec(a,2).subtract(0,1.62,0);
        if(a[0].equals("spawn")){dimension=(int)a[1];creative="CREATIVE".equals(a[5]);}
        else{
          revision=(int)a[1];
          if(slot!=null){
            var b=slot.player;
            b.refreshPositionAndAngles(pos.x,pos.y,pos.z,(float)a[5],(float)a[6]);
            b.setVelocity(Vec3d.ZERO);
          }
        }
      }
      case "dimension" -> {dimension=(int)a[1];source=null;players.clear();names.clear();types.clear();}
      case "motion" -> {if(slot!=null)slot.player.setVelocity(vec(a,1));}
      case "select" -> {selected=(int)a[1];if(slot!=null)slot.player.getInventory().selectedSlot=selected;}
      case "item" -> {
        int index=(int)a[1];
        var id=Identifier.tryParse((String)a[2]);
        var stack=id==null?ItemStack.EMPTY:new ItemStack(Registries.ITEM.get(id),(int)a[3]);
        if(stack.isDamageable())stack.setDamage((int)a[4]);
        inventory[index]=stack;
        if(slot!=null)slot.player.getInventory().setStack(index,stack.copy());
      }
      case "hp" -> {hp=(float)a[1];if(slot!=null)slot.player.setHealth(hp);}
      case "player" -> {names.put((long)a[1],(String)a[2]);players.put((UUID)a[3],(long)a[1]);}
      case "mob" -> types.put((long)a[1],(String)a[2]);
      case "remove" -> {names.remove((long)a[1]);types.remove((long)a[1]);players.values().remove(a[1]);}
      case "block" -> {if(slot!=null && dirty.size()<4096)dirty.add(new BlockPos((int)a[1],(int)a[2],(int)a[3]));}
    }
  }
  static void tickAll(){
    for(var be:List.copyOf(Bedrock.connections.values())){
      if(!be.ready)continue;
      var sim=be.sim;
      try{sim.sync();}
      catch(Exception | LinkageError ex){
        sim.failed=true;
        if(sim.slot!=null)sim.detach();
        org.slf4j.LoggerFactory.getLogger("Yuru").warn("Bedrock world sync",ex);
        Alt.report(be.user+"  ワールド同期失敗  "+ex.getClass().getSimpleName());
      }
    }
  }
  PlayerEntity find(ClientWorld w){
    if(w==null || pos==null || root.player==null || hp<=0)return null;
    int dim=w.getRegistryKey()==World.NETHER?1:w.getRegistryKey()==World.END?2:0;
    if(dim!=dimension)return null;
    if(mirror!=null)return w.getPlayerByUuid(mirror);
    String name=Bedrock.label(owner.user).replace(' ','_');
    String xuid=cfg.getProperty("be.xuid."+owner.user,"");
    UUID floodgate=new UUID(0,Long.parseUnsignedLong(xuid));
    for(var p:w.getPlayers()){
      if(p==root.player)continue;
      String actual=p.getGameProfile().getName();
      if(!p.getUuid().equals(floodgate) && !actual.equalsIgnoreCase(name)
          && !actual.equalsIgnoreCase("."+name))continue;
      if(p.getPos().distanceTo(pos)>5)continue;
      mirrorName=actual;mirror=p.getUuid();return p;
    }
    return null;
  }
  void sync()throws Exception{
    if(failed || !dark)return;
    var w=root.world;
    var peer=find(w);
    if(slot!=null && (peer==null || source!=w || slot.failure!=null || !peer.isAlive()
        || !w.isChunkLoaded(slot.player.getBlockPos()))){
      if(slot.failure!=null)failed=true;
      detach();return;
    }
    if(peer==null || !peer.isAlive())return;
    if(slot==null){
      if(slots.containsKey(owner.user))return;
      attach(w,peer);
    }
    scope(slot,()->{
      copyTerrain();
      copyActors();
      return null;
    });
  }
  void attach(ClientWorld w,PlayerEntity peer)throws Exception{
    var c=mc();source=w;
    var session=new Session(owner.user,peer.getUuid(),"0",Optional.empty(),Optional.empty(),Session.AccountType.LEGACY);
    var ctor=root.bot.getClass().getDeclaredConstructor(net.minecraft.client.MinecraftClient.class);
    ctor.setAccessible(true);
    var link=new Link();
    var s=new Slot(session,link,(IBaritone)ctor.newInstance(c));
    var base=root.player.networkHandler;
    var state=new ClientConnectionState(new GameProfile(peer.getUuid(),owner.user),
        c.getTelemetryManager().createWorldSession(false,null,null),base.getRegistryManager(),
        base.getEnabledFeatures(),base.getBrand(),c.getCurrentServerEntry(),null);
    var net=new ClientPlayNetworkHandler(c,link,state){
      @Override public PlayerListEntry getPlayerListEntry(UUID id){return base.getPlayerListEntry(id);}
      @Override public PlayerListEntry getPlayerListEntry(String name){return base.getPlayerListEntry(name);}
      @Override public Collection<PlayerListEntry> getPlayerList(){return base.getPlayerList();}
      @Override public void sendChatMessage(String msg){Accounts.chat(owner.user+" "+msg);}
      @Override public void sendChatCommand(String cmd){Alt.report("Bedrock は通常チャットのみ");}
    };
    var props=new ClientWorld.Properties(w.getDifficulty(),false,false);
    s.world=new ClientWorld(net,props,w.getRegistryKey(),w.getDimensionEntry(),5,5,
        c::getProfiler,c.worldRenderer,false,0L);
    ((BedrockWorldAccess)(Object)net).yuruSetBedrockWorld(s.world);
    s.hud=new InGameHud(c,c.getItemRenderer());
    s.manager=new Actions(net);
    var b=new ClientPlayerEntity(c,s.world,net,new net.minecraft.stat.StatHandler(),
        new net.minecraft.client.recipebook.ClientRecipeBook(),false,false);
    s.player=b;s.camera=b;
    b.input=new KeyboardInput(c.options);b.setId(peer.getId());
    b.copyPositionAndRotation(peer);b.setHealth(hp);b.setOnGround(peer.isOnGround());
    for(int i=0;i<inventory.length;i++)b.getInventory().setStack(i,inventory[i].copy());
    b.getInventory().selectedSlot=selected;
    s.world.addEntity(b);
    slot=s;s.bedrock=this;slots.put(s.user,s);contexts.put(s.bot.getPlayerContext(),s);owned.add(link);
    scope(s,()->{
      worldEvent(s.world,EventState.PRE);
      s.manager.setGameMode(creative?GameMode.CREATIVE:GameMode.SURVIVAL);
      worldEvent(s.world,EventState.POST);
      return null;
    });
    s.position=true;
  }
  void detach(){
    if(slot==null)return;
    send("pause");
    if(active==slot)select(root);
    var old=slot;slot=null;
    if(slots.get(old.user)==old)release(old);
    source=null;dirty.clear();chunks.clear();mirrored.clear();
  }
  void copyTerrain(){
    var b=slot.player;var w=slot.world;
    int cx=b.getBlockX()>>4,cz=b.getBlockZ()>>4;
    w.getChunkManager().setChunkMapCenter(cx,cz);
    w.setTimeOfDay(source.getTimeOfDay());
    chunks.keySet().removeIf(k->Math.abs(ChunkPos.getPackedX(k)-cx)>5 || Math.abs(ChunkPos.getPackedZ(k)-cz)>5);
    int budget=2;
    outer:for(int radius=0;radius<=4;radius++)for(int x=cx-radius;x<=cx+radius;x++)for(int z=cz-radius;z<=cz+radius;z++){
      if(Math.max(Math.abs(x-cx),Math.abs(z-cz))!=radius)continue;
      var ch=source.getChunkManager().getChunk(x,z,ChunkStatus.FULL,false);
      long k=ChunkPos.toLong(x,z);
      if(ch==null || chunks.get(k)==ch)continue;
      var packet=new ChunkDataS2CPacket(ch,source.getLightingProvider(),null,null);
      b.networkHandler.onChunkData(packet);chunks.put(k,ch);
      if(--budget==0)break outer;
    }
    for(var p:dirty)if(source.isChunkLoaded(p) && w.isChunkLoaded(p))
      w.handleBlockUpdate(p,source.getBlockState(p),19);
    dirty.clear();
  }
  void copyActors(){
    var world=slot.world;
    Set<Integer> keep=new HashSet<>();
    for(Entity e:source.getEntities()){
      if(e.getUuid().equals(mirror) || e.isRemoved() || e.getPos().squaredDistanceTo(slot.player.getPos())>64*64)continue;
      if(!(e instanceof LivingEntity || e instanceof PersistentProjectileEntity))continue;
      int id=e.getId();
      Entity copy=world.getEntityById(id);
      if(copy==slot.player)continue;
      if(copy!=null && !copy.getUuid().equals(e.getUuid())){world.removeEntity(id,Entity.RemovalReason.DISCARDED);copy=null;}
      if(copy==null){
        copy=e instanceof PlayerEntity p?new OtherClientPlayerEntity(world,p.getGameProfile()):e.getType().create(world);
        if(copy==null)continue;
        copy.setId(id);copy.setUuid(e.getUuid());copy.copyPositionAndRotation(e);world.addEntity(copy);
      }
      keep.add(id);
      copy.copyPositionAndRotation(e);copy.setVelocity(e.getVelocity());copy.setPose(e.getPose());
      if(copy instanceof LivingEntity dest && e instanceof LivingEntity src){
        dest.setHealth(src.getHealth());dest.setHeadYaw(src.getHeadYaw());
        for(var eq:EquipmentSlot.values())if(!ItemStack.areEqual(dest.getEquippedStack(eq),src.getEquippedStack(eq)))
          dest.equipStack(eq,src.getEquippedStack(eq).copy());
        if(src.isUsingItem() && !dest.isUsingItem())dest.setCurrentHand(src.getActiveHand());
        else if(!src.isUsingItem() && dest.isUsingItem())dest.clearActiveItem();
      }
    }
    for(int id:mirrored)if(!keep.contains(id))world.removeEntity(id,Entity.RemovalReason.DISCARDED);
    mirrored.clear();mirrored.addAll(keep);
  }
  void frame(){
    var b=slot.player;
    if(!source.isChunkLoaded(b.getBlockPos())){send("pause");return;}
    var v=b.getVelocity();var dir=b.getRotationVec(1);
    int index=b.getInventory().selectedSlot;
    if(index!=selected){selected=index;send("select",index);}
    send("frame",revision,new double[]{b.getX(),b.getY()+1.62,b.getZ(),b.getYaw(),b.getPitch(),
        b.input.movementSideways,b.input.movementForward,b.input.jumping?1:0,b.input.sneaking || b.isBlocking()?1:0,
        b.isSprinting()?1:0,v.x,v.y,v.z,dir.x,dir.y,dir.z,b.isOnGround()?1:0,b.horizontalCollision?1:0});
  }
  final class Link extends ClientConnection {
    boolean open=true;
    Link(){super(NetworkSide.CLIENTBOUND);}
    @Override public boolean isOpen(){return open && !owner.closed;}
    @Override public java.net.SocketAddress getAddress(){return root.connection.getAddress();}
    @Override public void disconnect(Text reason){open=false;}
    @Override public void tick(){}
    @Override public void send(Packet<?> packet){send(packet,null,true);}
    @Override public void send(Packet<?> packet,PacketCallbacks cb){send(packet,cb,true);}
    @Override public void send(Packet<?> packet,PacketCallbacks cb,boolean flush){
      if(packet instanceof HandSwingC2SPacket)BedrockSlot.this.send("swing");
    }
  }
  final class Actions extends ClientPlayerInteractionManager {
    BlockPos digging;
    Direction face;
    float progress;
    int last=-1;
    Actions(ClientPlayNetworkHandler h){super(mc(),h);}
    @Override public void tick(){}
    @Override public void attackEntity(PlayerEntity p,Entity target){
      if(p!=slot.player || target==p || !target.isAlive() || p.squaredDistanceTo(target)>25)return;
      long id=players.getOrDefault(target.getUuid(),0L);
      if(target instanceof PlayerEntity other && id==0){
        for(var entry:names.entrySet())if(other.getGameProfile().getName().equalsIgnoreCase(entry.getValue()))id=entry.getKey();
        if(id==0)return;
      }
      String type=Registries.ENTITY_TYPE.getId(target.getType()).toString();
      long[] candidates=types.entrySet().stream().filter(e->type.equals(e.getValue())).mapToLong(Map.Entry::getKey).toArray();
      send("select",p.getInventory().selectedSlot);
      send("attack",id,candidates,target.getX(),target.getY(),target.getZ());
      p.resetLastAttackedTicks();
    }
    void dig(String op){send("dig",op,digging.getX(),digging.getY(),digging.getZ(),face.getId());}
    @Override public boolean attackBlock(BlockPos p,Direction side){
      if(p.equals(digging))return updateBlockBreakingProgress(p,side);
      cancelBlockBreaking();
      var state=slot.world.getBlockState(p);
      if(state.isAir() || !source.isChunkLoaded(p) || state.getHardness(slot.world,p)<0)return false;
      digging=p.toImmutable();face=side;progress=0;
      send("select",slot.player.getInventory().selectedSlot);dig("START_BREAK");return true;
    }
    @Override public boolean updateBlockBreakingProgress(BlockPos p,Direction side){
      if(!p.equals(digging))return attackBlock(p,side);
      if(last==ticks)return true;
      last=ticks;
      var state=source.getBlockState(p);
      if(state.isAir()){dirty.add(p);cancelBlockBreaking();return false;}
      progress+=creative?1:state.calcBlockBreakingDelta(slot.player,slot.world,p);
      if(progress>=1){
        dig("BLOCK_PREDICT_DESTROY");dirty.add(p);digging=null;
      }else dig("BLOCK_CONTINUE_DESTROY");
      return true;
    }
    @Override public boolean isBreakingBlock(){return digging!=null;}
    @Override public void cancelBlockBreaking(){if(digging!=null){dig("ABORT_BREAK");digging=null;}}
    @Override public boolean breakBlock(BlockPos p){return attackBlock(p,Direction.UP);}
    @Override public void clickSlot(int sync,int slot,int button,SlotActionType action,PlayerEntity p){}
    @Override public ActionResult interactBlock(ClientPlayerEntity p,Hand h,BlockHitResult hit){return ActionResult.PASS;}
    @Override public ActionResult interactItem(PlayerEntity p,Hand h){
      if(p.getStackInHand(h).isOf(Items.SHIELD)){p.setCurrentHand(h);return ActionResult.CONSUME;}
      return ActionResult.PASS;
    }
    @Override public void stopUsingItem(PlayerEntity p){p.clearActiveItem();}
  }
}
