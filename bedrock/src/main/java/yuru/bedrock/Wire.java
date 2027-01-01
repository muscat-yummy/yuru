package yuru.bedrock;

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

public final class Wire implements BedrockPacketHandler, AutoCloseable, Consumer<String> {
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
  private void idle(){
    if(!ready || closed)return;
    var input=new PlayerAuthInputPacket();input.setPosition(position);input.setRotation(rotation);
    input.setPlayMode(ClientPlayMode.NORMAL);input.setInputMode(InputMode.MOUSE);
    input.setInputInteractionModel(InputInteractionModel.CROSSHAIR);input.setTick(++tick);
    input.setMotion(Vector2f.ZERO);input.setDelta(Vector3f.ZERO);input.setCameraOrientation(Vector3f.ZERO);
    input.setAnalogMoveVector(Vector2f.ZERO);input.setRawMoveVector(Vector2f.ZERO);input.setInteractRotation(Vector2f.ZERO);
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
