import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioDatagramChannel;
import org.cloudburstmc.netty.channel.raknet.RakChannelFactory;
import org.cloudburstmc.netty.channel.raknet.config.RakChannelOption;
import org.cloudburstmc.protocol.bedrock.*;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.data.*;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.cloudburstmc.protocol.bedrock.netty.initializer.BedrockServerInitializer;
import org.cloudburstmc.protocol.bedrock.util.EncryptionUtils;
import org.cloudburstmc.protocol.common.PacketSignal;
import org.cloudburstmc.math.vector.Vector3f;
import java.util.concurrent.*;
import java.net.InetSocketAddress;
import yuru.bedrock.Wire;

public class BedrockLoop {
  public static void main(String[] args)throws Exception{
    var group=new NioEventLoopGroup(2);
    var client=EncryptionUtils.createKeyPair();
    var server=EncryptionUtils.createKeyPair();
    var ok=new CompletableFuture<Void>();
    var joined=new CompletableFuture<Void>();
    var wire=new Wire("Test","1","test-token",client,(event,reason)->{
      if(event.equals("ready"))joined.complete(null);
      else joined.completeExceptionally(new AssertionError(reason));
    });
    try{
      var ch=new ServerBootstrap().group(group).channelFactory(RakChannelFactory.server(NioDatagramChannel.class))
        .option(RakChannelOption.RAK_SUPPORTED_PROTOCOLS,new int[]{11})
        .childHandler(new BedrockServerInitializer(){
          protected void initSession(BedrockServerSession s){
            s.setCodec(Bedrock_v2193.CODEC);
            s.setPacketHandler(new BedrockPacketHandler(){
              boolean init,chat,idle,dig,swing,attack;
              public PacketSignal handlePacket(BedrockPacket p){
                System.out.println("Loopback "+p.getPacketType());
                try{
                  if(p instanceof RequestNetworkSettingsPacket req){
                    if(req.getProtocolVersion()!=2193)throw new AssertionError();
                    var settings=new NetworkSettingsPacket();
                    settings.setCompressionAlgorithm(PacketCompressionAlgorithm.ZLIB);
                    settings.setCompressionThreshold(1);
                    s.sendPacketImmediately(settings);
                    s.setCompression(PacketCompressionAlgorithm.ZLIB);
                  }else if(p instanceof LoginPacket l){
                    if(l.getClientJwt().isBlank())throw new AssertionError();
                    var salt=EncryptionUtils.generateRandomToken();
                    var handshake=new ServerToClientHandshakePacket();
                    handshake.setJwt(EncryptionUtils.createHandshakeJwt(server,salt));
                    s.sendPacketImmediately(handshake);
                    s.enableEncryption(EncryptionUtils.getSecretKey(server.getPrivate(),client.getPublic(),salt));
                  }else if(p instanceof ClientToServerHandshakePacket){
                    // Supply world metadata locally. Spawn and subsequent traffic go over UDP.
                    var start=new StartGamePacket();start.setRuntimeEntityId(42);
                    start.setPlayerPosition(Vector3f.from(0,65,0));wire.handlePacket(start);
                    var spawn=new PlayStatusPacket();spawn.setStatus(PlayStatusPacket.Status.PLAYER_SPAWN);
                    s.sendPacket(spawn);
                  }else if(p instanceof SetLocalPlayerAsInitializedPacket a)init=a.getRuntimeEntityId()==42;
                  else if(p instanceof TextPacket t)chat=t.getMessage().toString().equals("hello");
                  else if(p instanceof PlayerAuthInputPacket a){
                    idle|=a.getTick()>0 && a.getPosition().getX()==0.5f && a.getMotion().getY()==1;
                    dig|=!a.getPlayerActions().isEmpty();
                  }else if(p instanceof AnimatePacket)swing=true;
                  else if(p instanceof InventoryTransactionPacket a)attack=a.getRuntimeEntityId()==99 && a.getActionType()==1;
                  if(init && chat && idle && dig && swing && attack)ok.complete(null);
                }catch(Throwable t){joined.completeExceptionally(t);ok.completeExceptionally(t);}
                return PacketSignal.HANDLED;
              }
            });
          }
        }).bind("127.0.0.1",0).sync().channel();
      wire.start("127.0.0.1",((InetSocketAddress)ch.localAddress()).getPort(),java.util.UUID.randomUUID().toString());
      joined.get(14,TimeUnit.SECONDS);wire.accept("hello");
      var fake=new AddPlayerPacket();fake.setUniqueEntityId(99);fake.setRuntimeEntityId(99);
      fake.setPosition(Vector3f.from(1,65,0));fake.setUsername("Other");fake.setUuid(java.util.UUID.randomUUID());
      wire.handlePacket(fake);
      wire.accept("frame",new Object[]{0,new double[]{0.5,65,0,90,0,0,1,1,0,0,0,0,0,-1,0,0,1,0}});
      wire.accept("swing",new Object[]{});
      wire.accept("dig",new Object[]{"START_BREAK",1,63,0,1});
      wire.accept("attack",new Object[]{99L,new long[0],1d,65d,0d});
      ok.get(6,TimeUnit.SECONDS);
      System.out.println("Bedrock UDP loopback OK");
    }finally{wire.close();group.shutdownGracefully(0,1,TimeUnit.SECONDS);}
  }
}
