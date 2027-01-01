package yuru.bedrock;

import org.cloudburstmc.protocol.bedrock.data.inventory.*;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.*;
import org.cloudburstmc.protocol.bedrock.data.definitions.*;
import org.cloudburstmc.protocol.common.SimpleDefinitionRegistry;
import static org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.*;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioDatagramChannel;
import org.cloudburstmc.netty.channel.raknet.RakChannelFactory;
import org.cloudburstmc.netty.channel.raknet.config.RakChannelOption;
import org.cloudburstmc.protocol.bedrock.*;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.data.*;
import org.cloudburstmc.protocol.bedrock.data.auth.*;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.cloudburstmc.protocol.bedrock.netty.initializer.BedrockClientInitializer;
import org.cloudburstmc.protocol.bedrock.util.EncryptionUtils;
import org.cloudburstmc.protocol.common.PacketSignal;
import org.cloudburstmc.math.vector.*;
import org.jose4j.jws.*;
import org.jose4j.json.JsonUtil;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public final class Wire implements BedrockPacketHandler, AutoCloseable, Consumer<String>, BiConsumer<String,Object[]> {
  private final NioEventLoopGroup group=new NioEventLoopGroup(1,(ThreadFactory)r->{
    Thread t=new Thread(r,"Yuru Bedrock");t.setDaemon(true);return t;
  });
  private final BiConsumer<String,String> event;
  private final KeyPair keys;
  private final String name,xuid;
  private String token,skin;
  private volatile Channel channel;
  private volatile BedrockClientSession client;
  private volatile boolean closed,ready;
  private boolean encrypted,started;
  private long entity,tick;
  private Vector3f position;
  private Vector3f rotation=Vector3f.ZERO;

  public Wire(String name,String xuid,String token,KeyPair keys,BiConsumer<String,String> event){
    this.name=name;this.xuid=xuid;this.token=token;this.keys=keys;this.event=event;
  }
  public void start(String host,int port,String device) throws Exception {
    skin=identity(host+":"+port,device);
    var connection=new Bootstrap().group(group)
      .channelFactory(RakChannelFactory.client(NioDatagramChannel.class))
      .option(RakChannelOption.RAK_PROTOCOL_VERSION,11)
      .option(RakChannelOption.RAK_GUID,ThreadLocalRandom.current().nextLong())
      .handler(new BedrockClientInitializer(){
        @Override protected void initSession(BedrockClientSession s){
          if(closed){s.disconnect();return;}
          client=s;
          s.setCodec(Bedrock_v2193.CODEC);
          s.setPacketHandler(Wire.this);
          var request=new RequestNetworkSettingsPacket();
          request.setProtocolVersion(s.getCodec().getProtocolVersion());
          s.sendPacketImmediately(request);
        }
      }).connect(new InetSocketAddress(host,port));
    channel=connection.channel();
    if(closed){channel.close();return;}
    connection.addListener(f->{if(!f.isSuccess())fail("UDP 接続失敗");});
    channel.closeFuture().addListener(f->fail("切断されました"));
    channel.eventLoop().schedule(()->{if(!ready)fail("参加タイムアウト");},45,TimeUnit.SECONDS);
  }
  private static String b64(byte[] bytes){return Base64.getEncoder().encodeToString(bytes);}
  private String identity(String address,String device) throws Exception {
    Map<String,Object> m=new HashMap<>();
    byte[] pixels=new byte[64*64*4];
    for(int i=0;i<pixels.length;i+=4){
      pixels[i]=72;pixels[i+1]=64;pixels[i+2]=(byte)142;pixels[i+3]=(byte)255;
    }
    m.put("SkinId",UUID.randomUUID().toString());m.put("SkinData",b64(pixels));
    m.put("SkinImageWidth",64);m.put("SkinImageHeight",64);
    m.put("SkinResourcePatch",b64("{\"geometry\":{\"default\":\"geometry.humanoid.custom\"}}".getBytes(StandardCharsets.UTF_8)));
    m.put("SkinGeometryDataEngineVersion",b64("0.0.0".getBytes(StandardCharsets.UTF_8)));
    m.put("ArmSize","wide");m.put("SkinColor","#48408E");
    for(String k:List.of("AnimatedImageData","PersonaPieces","PieceTintColors"))m.put(k,List.of());
    for(String k:List.of("SkinGeometryData","SkinAnimationData","CapeId","CapeData","PlatformOfflineId","PlatformOnlineId","ProfileHash"))m.put(k,"");
    for(String k:List.of("PremiumSkin","PersonaSkin","TrustedSkin","OverrideSkin","CapeOnClassicSkin","IsEditorMode","ClientIsEditorCapable","CompatibleWithClientSideChunkGen"))m.put(k,false);
    for(String k:List.of("CapeImageWidth","CapeImageHeight","UIProfile","PlatformType","ClientEditorConnectionIntent"))m.put(k,0);
    m.put("ServerAddress",address);m.put("ThirdPartyName",name);m.put("LanguageCode","ja_JP");
    m.put("GameVersion",Bedrock_v2193.CODEC.getMinecraftVersion());m.put("DeviceId",device);
    m.put("DeviceModel","Yuru");m.put("DeviceOS",1);m.put("GuiScale",-1);m.put("MaxViewDistance",6);
    m.put("DefaultInputMode",1);m.put("CurrentInputMode",1);m.put("GraphicsMode",1);m.put("MemoryTier",3);
    m.put("ClientRandomId",ThreadLocalRandom.current().nextLong());m.put("SelfSignedId",UUID.randomUUID().toString());
    var j=new JsonWebSignature();
    j.setAlgorithmHeaderValue(AlgorithmIdentifiers.ECDSA_USING_P384_CURVE_AND_SHA384);
    j.setHeader("x5u",b64(keys.getPublic().getEncoded()));j.setKey(keys.getPrivate());
    j.setPayload(JsonUtil.toJson(m));return j.getCompactSerialization();
  }
  private void send(BedrockPacket p){client.sendPacket(p);}
  @Override public PacketSignal handlePacket(BedrockPacket p){
    if(closed)return PacketSignal.HANDLED;
    try {
      receive(p);
      if(p instanceof NetworkSettingsPacket a && token!=null){
        client.setCompression(a.getCompressionAlgorithm());
        var login=new LoginPacket();login.setProtocolVersion(client.getCodec().getProtocolVersion());
        login.setAuthPayload(new TokenPayload(token,AuthType.FULL));login.setClientJwt(skin);
        client.sendPacketImmediately(login);token=skin=null;
      }else if(p instanceof ServerToClientHandshakePacket a && !encrypted){
        var j=new JsonWebSignature();
        j.setCompactSerialization(a.getJwt());
        if(!AlgorithmIdentifiers.ECDSA_USING_P384_CURVE_AND_SHA384.equals(j.getAlgorithmHeaderValue()))throw new GeneralSecurityException();
        var key=EncryptionUtils.parseKey(j.getHeader("x5u"));
        j.setKey(key);
        byte[] salt=Base64.getDecoder().decode((String)JsonUtil.parseJson(j.getPayload()).get("salt"));
        client.enableEncryption(EncryptionUtils.getSecretKey(keys.getPrivate(),key,salt));
        encrypted=true;client.sendPacketImmediately(new ClientToServerHandshakePacket());
      }else if(p instanceof ResourcePacksInfoPacket a){
        if(a.isForcedToAccept() && !a.getResourcePackInfos().isEmpty()){fail("必須リソースパック非対応");return PacketSignal.HANDLED;}
        var cache=new ClientCacheStatusPacket();cache.setSupported(false);send(cache);
        packs(ResourcePackClientResponsePacket.Status.HAVE_ALL_PACKS);
      }else if(p instanceof ResourcePackStackPacket){
        packs(ResourcePackClientResponsePacket.Status.COMPLETED);
      }else if(p instanceof StartGamePacket a && !started){
        started=true;entity=a.getRuntimeEntityId();position=a.getPlayerPosition();
        emit("spawn",a.getDimensionId(),position.getX(),position.getY(),position.getZ(),String.valueOf(a.getPlayerGameType()));
        var radius=new RequestChunkRadiusPacket();radius.setRadius(5);radius.setMaxRadius(5);send(radius);
        loading(ServerboundLoadingScreenPacketType.START_LOADING_SCREEN);
      }else if(p instanceof PlayStatusPacket a){
        if(a.getStatus()==PlayStatusPacket.Status.PLAYER_SPAWN && started && !ready){
          loading(ServerboundLoadingScreenPacketType.END_LOADING_SCREEN);
          var init=new SetLocalPlayerAsInitializedPacket();init.setRuntimeEntityId(entity);send(init);
          ready=true;event.accept("ready","");
          client.getPeer().getChannel().eventLoop().scheduleAtFixedRate(this::idle,50,50,TimeUnit.MILLISECONDS);
        }else if(a.getStatus().name().contains("FAILED"))fail(a.getStatus().name());
      }else if(p instanceof MovePlayerPacket a && a.getRuntimeEntityId()==entity){
        position=a.getPosition();rotation=a.getRotation();
      }else if(p instanceof NetworkStackLatencyPacket a && a.isFromServer()){
        var pong=new NetworkStackLatencyPacket();pong.setTimestamp(a.getTimestamp());pong.setFromServer(false);send(pong);
      }else if(p instanceof DisconnectPacket a)fail(String.valueOf(a.getReason()));
      return PacketSignal.HANDLED;
    }catch(Exception | LinkageError e){fail("通信エラー "+p.getPacketType());return PacketSignal.HANDLED;}
  }
  private void loading(ServerboundLoadingScreenPacketType type){
    var packet=new ServerboundLoadingScreenPacket();packet.setType(type);send(packet);
  }
  private void packs(ResourcePackClientResponsePacket.Status status){
    var packet=new ResourcePackClientResponsePacket();packet.setStatus(status);send(packet);
  }
  // Only JDK values cross the isolated transport class loader.
  private Consumer<Object[]> sink=a->{};
  public void events(Consumer<Object[]> consumer){sink=consumer;}
  private void emit(Object... args){sink.accept(args);}
  private final ItemData[] hotbar=new ItemData[9];
  private final List<PlayerBlockActionData> digging=new ArrayList<>();
  private final Map<Long,Long> unique=new HashMap<>();
  private final Map<Long,Vector3f> actors=new HashMap<>();
  private int selected;
  private boolean sprint,sneak,jump,teleport;
  private double[] frame;
  private int revision;
  private void correct(Vector3f pos){
    position=pos;frame=null;revision++;
    emit("position",revision,pos.getX(),pos.getY(),pos.getZ(),rotation.getY(),rotation.getX());
  }
  private void item(int container,int slot,ItemData data){
    if(container==119)slot=40;
    else if(container==120)slot=39-slot;
    else if(container!=0)return;
    if(slot<0 || slot>40)return;
    if(data==null || data.getDefinition()==null)data=ItemData.AIR;
    if(slot<9)hotbar[slot]=data;
    emit("item",slot,data.getDefinition().getIdentifier(),data.getCount(),data.getDamage());
  }
  private void receive(BedrockPacket p){
    if(p instanceof ItemComponentPacket a){
      client.getPeer().getCodecHelper().setItemDefinitions(SimpleDefinitionRegistry.<ItemDefinition>builder().addAll(a.getItems()).build());
    }else if(p instanceof InventoryContentPacket a){
      int j=0;for(var data:a.getContents())item(a.getContainerId(),j++,data);
    }else if(p instanceof InventorySlotPacket a)item(a.getContainerId(),a.getSlot(),a.getItem());
    else if(p instanceof MobEquipmentPacket a && a.getRuntimeEntityId()==entity && a.getContainerId()==0){
      int slot=a.getHotbarSlot();if(slot>=0 && slot<9){selected=slot;item(0,slot,a.getItem());emit("select",slot);}
    }else if(p instanceof SetHealthPacket a)emit("hp",(float)a.getHealth());
    else if(p instanceof UpdateAttributesPacket a && a.getRuntimeEntityId()==entity){
      for(var attr:a.getAttributes())if(attr.getName().equals("minecraft:health"))emit("hp",attr.getValue());
    }else if(p instanceof ChangeDimensionPacket a){
      emit("dimension",a.getDimension());correct(a.getPosition());
      var ack=new PlayerActionPacket();ack.setRuntimeEntityId(entity);ack.setBlockPosition(Vector3i.ZERO);
      ack.setResultPosition(Vector3i.ZERO);ack.setAction(PlayerActionType.DIMENSION_CHANGE_SUCCESS);send(ack);
    }else if(p instanceof CorrectPlayerMovePredictionPacket a)correct(a.getPosition());
    else if(p instanceof SetEntityMotionPacket a && a.getRuntimeEntityId()==entity)
      emit("motion",a.getMotion().getX(),a.getMotion().getY(),a.getMotion().getZ());
    else if(p instanceof MovePlayerPacket a){
      if(a.getRuntimeEntityId()==entity){
        rotation=a.getRotation();teleport=a.getMode()==MovePlayerPacket.Mode.TELEPORT;correct(a.getPosition());
      }else if(actors.containsKey(a.getRuntimeEntityId()))actors.put(a.getRuntimeEntityId(),a.getPosition());
    }else if(p instanceof AddPlayerPacket a){
      unique.put(a.getUniqueEntityId(),a.getRuntimeEntityId());actors.put(a.getRuntimeEntityId(),a.getPosition());
      emit("player",a.getRuntimeEntityId(),a.getUsername(),a.getUuid());
    }else if(p instanceof AddEntityPacket a){
      unique.put(a.getUniqueEntityId(),a.getRuntimeEntityId());actors.put(a.getRuntimeEntityId(),a.getPosition());
      emit("mob",a.getRuntimeEntityId(),a.getIdentifier());
    }else if(p instanceof RemoveEntityPacket a){
      var id=unique.remove(a.getUniqueEntityId());if(id!=null){actors.remove(id);emit("remove",id);}
    }else if(p instanceof MoveEntityAbsolutePacket a && actors.containsKey(a.getRuntimeEntityId()))actors.put(a.getRuntimeEntityId(),a.getPosition());
    else if(p instanceof MoveEntityDeltaPacket a){
      var prev=actors.get(a.getRuntimeEntityId());
      if(prev!=null)actors.put(a.getRuntimeEntityId(),Vector3f.from(
          a.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_X)?a.getX():prev.getX(),
          a.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_Y)?a.getY():prev.getY(),
          a.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_Z)?a.getZ():prev.getZ()));
    }else if(p instanceof UpdateBlockPacket a){
      var b=a.getBlockPosition();emit("block",b.getX(),b.getY(),b.getZ());
    }
  }
  @Override public void accept(String op,Object[] args){
    if(closed || !ready)return;
    client.getPeer().getChannel().eventLoop().execute(()->{
      if(closed)return;
      switch(op){
        case "frame" -> {if((int)args[0]==revision)frame=(double[])args[1];}
        case "pause" -> {frame=null;digging.clear();}
        case "swing" -> {var a=new AnimatePacket();a.setRuntimeEntityId(entity);a.setAction(AnimatePacket.Action.SWING_ARM);send(a);}
        case "select" -> {
          int index=(int)args[0];if(index<0 || index>=9 || index==selected)return;
          selected=index;var a=new MobEquipmentPacket();a.setRuntimeEntityId(entity);a.setHotbarSlot(index);
          a.setInventorySlot(index);a.setItem(held());send(a);
        }
        case "dig" -> {
          var action=new PlayerBlockActionData();action.setAction(PlayerActionType.valueOf((String)args[0]));
          action.setBlockPosition(Vector3i.from((int)args[1],(int)args[2],(int)args[3]));
          action.setFace((int)args[4]);digging.add(action);
        }
        case "attack" -> {
          long id=(long)args[0];
          if(id==0){
            double best=1.15;
            for(long candidate:(long[])args[1]){
              var pos=actors.get(candidate);if(pos==null)continue;
              double distance=pos.distance(Vector3f.from((double)args[2],(double)args[3],(double)args[4]));
              if(distance<best){best=distance;id=candidate;}
            }
          }
          if(!actors.containsKey(id) || actors.get(id).distance(position)>5)return;
          var a=new InventoryTransactionPacket();a.setTransactionType(InventoryTransactionType.ITEM_USE_ON_ENTITY);
          a.setActionType(1);a.setRuntimeEntityId(id);a.setHotbarSlot(selected);a.setItemInHand(held());
          a.setPlayerPosition(position);a.setClickPosition(Vector3f.ZERO);send(a);
        }
      }
    });
  }
  private ItemData held(){return hotbar[selected]==null?ItemData.AIR:hotbar[selected];}
  private void apply(PlayerAuthInputPacket input){
    var flags=input.getInputData();
    if(teleport){flags.add(HANDLE_TELEPORT);teleport=false;}
    if(!digging.isEmpty()){
      flags.add(PERFORM_BLOCK_ACTIONS);input.getPlayerActions().addAll(digging);digging.clear();
    }
    double[] a=frame;
    if(a==null)return;
    position=Vector3f.from(a[0],a[1],a[2]);rotation=Vector3f.from(a[4],a[3],a[3]);
    input.setPosition(position);input.setRotation(rotation);
    input.setInteractRotation(Vector2f.from(a[4],a[3]));
    var move=Vector2f.from(a[5],a[6]);
    input.setMotion(move);input.setAnalogMoveVector(move);input.setRawMoveVector(move);
    input.setDelta(Vector3f.from(a[10],a[11],a[12]));
    input.setCameraOrientation(Vector3f.from(a[13],a[14],a[15]));
    if(a[5]>0)flags.add(LEFT);if(a[5]<0)flags.add(RIGHT);
    if(a[6]>0)flags.add(UP);if(a[6]<0)flags.add(DOWN);
    if(a[7]>0){flags.add(JUMPING);flags.add(JUMP_DOWN);flags.add(JUMP_CURRENT_RAW);}
    if(a[8]>0){flags.add(SNEAKING);flags.add(SNEAK_DOWN);flags.add(SNEAK_CURRENT_RAW);}
    if(a[9]>0){flags.add(SPRINTING);flags.add(SPRINT_DOWN);}
    if(a[16]>0)flags.add(VERTICAL_COLLISION);
    if(a[17]>0)flags.add(HORIZONTAL_COLLISION);
    if(jump!=(a[7]>0)){jump=!jump;flags.add(jump?JUMP_PRESSED_RAW:JUMP_RELEASED_RAW);if(jump)flags.add(START_JUMPING);}
    if(sneak!=(a[8]>0)){sneak=!sneak;flags.add(sneak?START_SNEAKING:STOP_SNEAKING);flags.add(sneak?SNEAK_PRESSED_RAW:SNEAK_RELEASED_RAW);}
    if(sprint!=(a[9]>0)){sprint=!sprint;flags.add(sprint?START_SPRINTING:STOP_SPRINTING);}
  }
  private void idle(){
    if(!ready || closed)return;
    var input=new PlayerAuthInputPacket();input.setPosition(position);input.setRotation(rotation);
    input.setPlayMode(ClientPlayMode.NORMAL);input.setInputMode(InputMode.MOUSE);
    input.setInputInteractionModel(InputInteractionModel.CROSSHAIR);input.setTick(++tick);
    input.setMotion(Vector2f.ZERO);input.setDelta(Vector3f.ZERO);input.setCameraOrientation(Vector3f.ZERO);
    input.setAnalogMoveVector(Vector2f.ZERO);input.setRawMoveVector(Vector2f.ZERO);input.setInteractRotation(Vector2f.ZERO);
    apply(input);
    send(input);
  }
  @Override public void accept(String message){
    if(!ready || closed)throw new IllegalStateException();
    var chat=new TextPacket();chat.setType(TextPacket.Type.CHAT);chat.setSourceName(name);
    chat.setXuid(xuid);chat.setMessage(message);send(chat);
  }
  @Override public void onDisconnect(CharSequence reason){fail("接続終了");}
  private synchronized void fail(String reason){
    if(closed)return;closed=true;ready=false;
    if(channel!=null)channel.close();
    group.shutdownGracefully(0,2,TimeUnit.SECONDS);
    event.accept("end",reason);
  }
  @Override public void close(){fail("退出");}
}
