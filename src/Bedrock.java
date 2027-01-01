package yuru;

import static yuru.Y.*;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.concurrent.Future;
import net.minecraft.client.network.ServerAddress;
import yuru.internal.auth.MinecraftAuth;
import yuru.internal.auth.bedrock.BedrockAuthManager;
import yuru.internal.auth.msa.model.MsaDeviceCode;
import yuru.internal.auth.msa.service.impl.DeviceCodeMsaAuthService;

final class Bedrock {
  static final String VERSION="1.26.50";
  static final Map<String,BedrockAuthManager> sessions=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static final Map<String,Bedrock> connections=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static final Set<String> expired=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  static boolean saved(String user){return "bedrock".equals(cfg.getProperty("alt."+user));}
  static String label(String user){return cfg.getProperty("be.name."+user,user);}
  static Path vault(String user){return Microsoft.vault(user).resolveSibling("be-"+user.toLowerCase(Locale.ROOT)+".bin");}
  static boolean available(String user){
    return sessions.containsKey(user) || Microsoft.WINDOWS && !expired.contains(user) && Files.isRegularFile(vault(user));
  }
  static void login(Consumer<MsaDeviceCode> display,int generation)throws Exception{
    var auth=BedrockAuthManager.create(MinecraftAuth.createHttpClient(),VERSION)
        .login(DeviceCodeMsaAuthService::new,display);
    var profile=auth.getMinecraftMultiplayerToken().getUpToDate();
    String displayName=profile.getDisplayName(),xuid=profile.getXuid();
    if(xuid==null || !xuid.matches("[0-9]{1,20}") || displayName==null || displayName.isBlank())throw new IllegalArgumentException();
    mc().execute(()->{
      if(Microsoft.generation!=generation)return;
      Microsoft.clear();
      String user=null;
      for(String name:Accounts.saved())if(saved(name) && xuid.equals(cfg.getProperty("be.xuid."+name)))user=name;
      if(user==null){
        String base=displayName.replaceAll("[^a-zA-Z0-9_]","_");
        base=base.substring(0,Math.min(base.length(),16));
        user=base;
        var taken=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        taken.addAll(Accounts.saved());taken.add(Accounts.hostName());taken.addAll(Accounts.slots.keySet());
        for(int i=1;taken.contains(user);i++){
          String suffix="_"+i;user=base.substring(0,Math.min(16-suffix.length(),base.length()))+suffix;
        }
      }
      put("alt."+user,"bedrock");put("be.name."+user,displayName);put("be.xuid."+user,xuid);
      sessions.put(user,auth);expired.remove(user);save();
      boolean stored=Microsoft.WINDOWS && Microsoft.seal(vault(user),BedrockAuthManager.toJson(auth).toString());
      Microsoft.message=displayName+(stored?" を保存":" を追加（認証は今回のみ）");
      Alt.status=Microsoft.message;
    });
  }
  static void forget(String user){
    sessions.remove(user);expired.remove(user);cfg.remove("be.name."+user);cfg.remove("be.xuid."+user);
    try{Files.deleteIfExists(vault(user));}catch(Exception e){Alt.report("ログイン情報を削除できませんでした");}
  }
  static String defaultAddress(){
    if(Alt.server().isBlank())return "";
    String host=ServerAddress.parse(Alt.server()).getAddress();
    return (host.contains(":")?"["+host+"]":host)+":19132";
  }
  static String address(){return cfg.getProperty("be.server."+Alt.server(),defaultAddress());}
  static ServerAddress parse(String input){
    if(!input.matches("(?:[a-zA-Z0-9._-]+|\\[[0-9a-fA-F:]+\\]):[0-9]{1,5}"))
      throw new IllegalArgumentException("ホスト名:ポート を入力");
    int port=Integer.parseInt(input.substring(input.lastIndexOf(':')+1));
    if(port<1 || port>65535)throw new IllegalArgumentException("ポート番号を確認");
    return ServerAddress.parse(input);
  }
  static void saveAddress(String input){
    try{parse(input);put("be.server."+Alt.server(),input);save();Alt.report("Bedrock 接続先を保存");}
    catch(IllegalArgumentException e){Alt.report(e.getMessage());}
  }

  static Class<?> implementation;
  static synchronized Class<?> wire() throws Exception {
    if(implementation==null){
      Path temp=Files.createTempFile("yuru-bedrock-",".jar");
      temp.toFile().deleteOnExit();
      try(var in=Bedrock.class.getResourceAsStream("/assets/yuru/bedrock.bin")){
        if(in==null)throw new java.io.IOException();
        Files.copy(in,temp,StandardCopyOption.REPLACE_EXISTING);
      }
      var loader=new URLClassLoader(new java.net.URL[]{temp.toUri().toURL()},ClassLoader.getPlatformClassLoader());
      implementation=Class.forName("yuru.bedrock.Wire",true,loader);
    }
    return implementation;
  }
  final String user;
  volatile AutoCloseable link;
  volatile boolean closed;
  boolean ready;
  Future<?> pending;
  final BedrockSlot sim=new BedrockSlot(this);
  Bedrock(String user){this.user=user;}
  static void join(String user){
    if(!dark || connections.containsKey(user))return;
    if(!available(user)){Alt.report("Bedrock で再認証してください");return;}
    if(mc().getNetworkHandler()==null){Alt.report("ワールド参加後に実行");return;}
    var endpoint=parse(address());
    Accounts.begin();
    var conn=new Bedrock(user);
    connections.put(user,conn);
    var current=sessions.get(user);
    String expected=cfg.getProperty("be.xuid."+user);
    conn.pending=Microsoft.worker.submit(()->conn.connect(endpoint,current,expected));
    Alt.report(user+"  Bedrock 接続中");
  }
  void connect(ServerAddress endpoint,BedrockAuthManager auth,String expected){
    boolean authenticated=false;
    try{
      if(auth==null)auth=BedrockAuthManager.fromJson(MinecraftAuth.createHttpClient(),VERSION,Microsoft.unseal(vault(user)));
      var profile=auth.getMinecraftMultiplayerToken().getUpToDate();
      if(!profile.getXuid().equals(expected))throw new IllegalStateException();
      authenticated=true;
      if(closed)return;
      var manager=auth;
      mc().execute(()->{
        if(connections.get(user)!=this)return;
        sessions.put(user,manager);
        if(Microsoft.WINDOWS)Microsoft.seal(vault(user),BedrockAuthManager.toJson(manager).toString());
      });
      var cl=wire();
      Thread.currentThread().setContextClassLoader(cl.getClassLoader());
      BiConsumer<String,String> callback=(event,message)->mc().execute(()->{
        if(connections.get(user)!=this)return;
        if(event.equals("ready")){ready=true;Alt.report(user+"  Bedrock 参加完了");}
        else stop(message);
      });
      link=(AutoCloseable)cl.getConstructors()[0].newInstance(profile.getDisplayName(),profile.getXuid(),
          profile.getToken(),auth.getSessionKeyPair(),callback);
      if(closed){link.close();return;}
      Consumer<Object[]> events=data->mc().execute(()->{if(!closed)sim.receive(data);});
      cl.getMethod("events",Consumer.class).invoke(link,events);
      cl.getMethod("start",String.class,int.class,String.class)
        .invoke(link,endpoint.getAddress(),endpoint.getPort(),auth.getDeviceId().toString());
    }catch(Exception | LinkageError e){
      boolean retry=!authenticated;
      mc().execute(()->{
        if(connections.get(user)!=this)return;
        if(retry){sessions.remove(user);expired.add(user);}
        stop(retry?"Bedrock の再認証が必要":"Bedrock 通信の初期化失敗");
      });
    }finally{Thread.currentThread().setContextClassLoader(Bedrock.class.getClassLoader());}
  }
  @SuppressWarnings("unchecked")
  boolean chat(String text){
    if(!ready || closed)return false;
    try{((Consumer<String>)link).accept(text);return true;}
    catch(RuntimeException e){Alt.report("送信できません");return false;}
  }
  void stop(String reason){
    closed=true;if(!Accounts.closing)sim.detach();connections.remove(user,this);
    if(pending!=null)pending.cancel(true);
    try{if(link!=null)link.close();}catch(Exception ignored){}
    if(!reason.isBlank())Alt.report(user+"  "+reason);
  }
  static void stopAll(){for(var c:List.copyOf(connections.values()))c.stop("");}
}
