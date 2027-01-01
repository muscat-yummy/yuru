package yuru;

import static yuru.Y.*;

import baritone.api.*;
import baritone.api.event.events.*;
import baritone.api.event.events.type.EventState;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.*;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.session.Session;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.network.*;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.login.LoginHelloC2SPacket;
import net.minecraft.network.packet.s2c.login.LoginHelloS2CPacket;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import org.slf4j.LoggerFactory;
import yuru.mix.AccountAccess;

public final class Accounts {
  static final Map<String, Slot> slots = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  static final Map<Object, Slot> contexts = new ConcurrentHashMap<>();
  static final Set<ClientConnection> owned = ConcurrentHashMap.newKeySet();
  static final Set<PacketListener> retired =
      Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
  static Slot root, active, current;
  static volatile Thread owner;
  static String pending, drop;
  static long transition;
  static boolean closing;

  static class Slot {
    Controls control;
    BedrockSlot bedrock;
    final Set<String> haulBlocks=new HashSet<>();
    int pickSlot=-1;
    final Session session;
    Object login;
    net.minecraft.client.session.ProfileKeys keys =
        net.minecraft.client.session.ProfileKeys.MISSING;
    final ClientConnection connection;
    final String user;
    final long created = System.nanoTime();
    final IBaritone bot;
    volatile boolean connecting, canceled;
    volatile String failure;
    volatile String phase = "接続中";
    volatile ClientWorld world;
    volatile ClientPlayerEntity player;
    ClientPlayerInteractionManager manager;
    InGameHud hud;
    Entity camera, target;
    HitResult cross;
    Screen screen;
    boolean sent, paused, position, announced;
    String last = "";
    long authTime;

    Slot(Session identity, ClientConnection link, IBaritone agent) {
      session = identity;
      connection = link;
      user = session.getUsername();
      bot = agent;
    }

    boolean ready() {
      return player != null && manager != null && world != null && position && connection.isOpen();
    }

    void save() {
      var c = mc();
      world = c.world;
      player = c.player;
      manager = c.interactionManager;
      camera = c.cameraEntity;
      hud = c.inGameHud;
      screen = c.currentScreen;
      target = c.targetedEntity;
      cross = c.crosshairTarget;
      sent = Alt.sent;
      last = Alt.last;
      authTime = Alt.authTime;
      paused = Jobs.paused;
    }

    void install() {
      current = this;
      var c = mc();
      c.world = world;
      c.player = player;
      c.interactionManager = manager;
      c.cameraEntity = camera;
      c.targetedEntity = target;
      c.crosshairTarget = cross;
      c.currentScreen = screen;
      ((AccountAccess) c).yuruHud(hud);
      Alt.sent = sent;
      Alt.last = last;
      Alt.authTime = authTime;
      Jobs.paused = paused;
    }

    void fail(Throwable t) {
      LoggerFactory.getLogger("Yuru").warn("Session error for " + user, t);
      failure = t.getClass().getSimpleName() + ": " + Objects.toString(t.getMessage(), "");
    }
  }

  public static ClientPlayerEntity boundPlayer(Object ctx) {
    Slot s = contexts.get(ctx);
    return s == null || Thread.currentThread() == owner && current == s ? null : s.player;
  }

  public static ClientWorld boundWorld(Object ctx) {
    Slot s = contexts.get(ctx);
    return s == null || Thread.currentThread() == owner && current == s ? null : s.world;
  }

  public static boolean background() {
    return Thread.currentThread() == owner && current != active;
  }

  public static Session identity() {
    return Thread.currentThread() == owner && current != null && current != root
        ? current.session
        : null;
  }

  public static net.minecraft.client.session.ProfileKeys profileKeys() {
    return identity() == null ? null : current.keys;
  }

  public static IBaritone agent() {
    return Thread.currentThread() == owner && current != null ? current.bot : null;
  }

  public static boolean handlesClose(ClientConnection c) {
    return owned.contains(c);
  }

  static String hostName() {
    return root == null ? mc().getSession().getUsername() : root.user;
  }

  static <T> T scope(Slot slot, Supplier<T> work) {
    if (current == slot) return work.get();
    Slot old = current;
    old.save();
    try {
      slot.install();
      return work.get();
    } finally {
      slot.save();
      old.install();
    }
  }

  static void worldEvent(ClientWorld world, EventState event) {
    try {
      var constructor = WorldEvent.class.getConstructor(ClientWorld.class, EventState.class);
      current.bot.getGameEventHandler().onWorldEvent(constructor.newInstance(world, event));
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  public static void reconfigure() {
    var c = mc();
    if (c.getNetworkHandler() != null) c.getNetworkHandler().clearWorld();
    c.player = null;
    c.cameraEntity = null;
    c.interactionManager = null;
    c.world = null;
    c.inGameHud.clear();
    Controls.clear(current,"ディメンション変更");
    current.position = false;
  }

  public static void backgroundWorld(ClientWorld next) {
    Mining.release(current);
    worldEvent(next, EventState.PRE);
    mc().world = next;
    current.position = false;
    worldEvent(next, EventState.POST);
  }

  static void begin() {
    if (root != null) return;
    var c = mc();
    if (c.player == null
        || c.getNetworkHandler() == null
        || (c.getCurrentServerEntry() == null && c.getServer() == null))
      throw new IllegalStateException("ワールド参加後に実行");
    var primary = BaritoneAPI.getProvider().getPrimaryBaritone();
    Slot first = new Slot(c.getSession(), c.getNetworkHandler().getConnection(), primary);
    first.save();
    first.position = true;
    owner = Thread.currentThread();
    root = active = current = first;
    slots.put(root.user, root);
    contexts.put(root.bot.getPlayerContext(), root);
  }

  static List<String> saved() {
    return cfg.stringPropertyNames().stream()
        .filter(k -> k.startsWith("alt."))
        .map(k -> k.substring(4))
        .sorted(String.CASE_INSENSITIVE_ORDER)
        .toList();
  }

  static void open(String user) throws Exception {
    if(Bedrock.saved(user)){Bedrock.join(user);return;}
    if ("ms".equals(cfg.getProperty("alt." + user))) {
      Microsoft.join(user);
      return;
    }
    connect(user, null);
  }

  static void connect(String user, Session authorized) throws Exception {
    boolean online = authorized != null;
    begin();
    if (slots.containsKey(user) || Alt.peers.keySet().stream().anyMatch(user::equalsIgnoreCase))
      throw new IllegalArgumentException("同名のアカウントが接続中");
    boolean local = root.connection.isLocal();
    SocketAddress endpoint = root.connection.getAddress();
    if (!root.connection.isOpen()
        || endpoint == null
        || (!local && !(endpoint instanceof InetSocketAddress)))
      throw new IllegalStateException("接続先を取得できない");
    String target = Alt.server();
    var server = ServerAddress.parse(local ? "localhost" : target);
    var id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + user).getBytes(StandardCharsets.UTF_8));
    Session session =
        online
            ? authorized
            : new Session(
                user, id, "0", Optional.empty(), Optional.empty(), Session.AccountType.LEGACY);
    var ctor = root.bot.getClass().getDeclaredConstructor(MinecraftClient.class);
    ctor.setAccessible(true);
    var slot =
        new Slot(
            session,
            local
                ? ClientConnection.connectLocal(endpoint)
                : new ClientConnection(NetworkSide.CLIENTBOUND),
            (IBaritone) ctor.newInstance(mc()));
    if (online) slot.login = Microsoft.sessions.get(user);
    slot.hud = new InGameHud(mc(), mc().getItemRenderer());
    slot.connecting = true;
    owned.add(slot.connection);
    slots.put(user, slot);
    contexts.put(slot.bot.getPlayerContext(), slot);
    var serverInfo = local ? null : new ServerInfo("Yuru", target, ServerInfo.ServerType.OTHER);
    var c = mc();
    boolean useNative = c.options.shouldUseNativeTransport();
    ClientLoginNetworkHandler login =
        new ClientLoginNetworkHandler(
            slot.connection,
            c,
            serverInfo,
            null,
            false,
            Duration.ZERO,
            t -> slot.phase = t.getString()) {
          @Override
          public void onHello(LoginHelloS2CPacket packet) {
            if (online) {
              Microsoft.hello(slot, packet);
              return;
            }
            slot.failure = "正規ログインが必要な接続先。ランチャーで認証済みのアカウントを使用";
            slot.connection.disconnect(Text.literal(slot.failure));
          }

          @Override
          public void onDisconnected(Text text) {
            slot.failure = text.getString();
          }
        };
    CompletableFuture.runAsync(
        () -> {
          try {
            if (online) {
              var service =
                  new com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService(
                      c.getNetworkProxy());
              slot.keys =
                  net.minecraft.client.session.ProfileKeys.create(
                      service.createUserApiService(session.getAccessToken()),
                      session,
                      c.runDirectory.toPath());
            }
            if (!local)
              ClientConnection.connect((InetSocketAddress) endpoint, useNative, slot.connection)
                  .syncUninterruptibly();
            if (slot.canceled) {
              slot.connection.disconnect(Text.literal("Canceled"));
              return;
            }
            slot.connection.connect(
                local ? endpoint.toString() : server.getAddress(),
                local ? 0 : server.getPort(),
                login);
            slot.connection.send(new LoginHelloC2SPacket(user, session.getUuidOrNull()));
          } catch (Exception | LinkageError e) {
            slot.fail(e);
          } finally {
            slot.connecting = false;
          }
        });
    Alt.report(user + " の接続を開始");
  }

  @SuppressWarnings({"rawtypes", "unchecked"})
  public static boolean route(PacketListener listener, Packet packet) {
    if (!retired.isEmpty() && retired.contains(listener)) return true;
    if (Thread.currentThread() != owner) return false;
    for (Slot slot : slots.values()) {
      if (slot.connection.getPacketListener() != listener) continue;
      if (slot.canceled) return true;
      if (slot == active) {
        if (packet instanceof PlayerPositionLookS2CPacket) slot.position = true;
        return false;
      }
      try {
        scope(
            slot,
            () -> {
              if (listener.accepts(packet)) {
                packet.apply(listener);
                if (packet instanceof GameJoinS2CPacket
                    && mc().getServer() != null
                    && root.player != null)
                  mc().getServer().setLocalPlayerUuid(root.player.getUuid());
                if (packet instanceof PlayerPositionLookS2CPacket) slot.position = true;
              }
              return null;
            });
      } catch (RuntimeException | LinkageError ex) {
        slot.fail(ex);
      }
      return true;
    }
    return false;
  }

  static void simulate(Slot slot) {
    if (slot.connecting) return;
    if (slot.player == null || slot.manager == null || slot.world == null) {
      slot.connection.tick();
      return;
    }
    var c = mc();
    c.interactionManager.tick();
    c.world.runQueuedChunkUpdates();
    if (!slot.position) return;
    c.inGameHud.tick(false);
    var provider = TickEvent.createNextProvider();
    var bus = slot.bot.getGameEventHandler();
    c.gameRenderer.updateTargetedEntity(1);
    bus.onTick(provider.apply(EventState.PRE, TickEvent.Type.IN));
    // LocalPlayer's Baritone hook can only send PRE to a registered bot.
    // Our independent background instances still need their own look update.
    if (slot.control==null && BaritoneAPI.getProvider().getBaritoneForPlayer(slot.player)!=slot.bot)
      bus.onPlayerUpdate(new PlayerUpdateEvent(EventState.PRE));
    Controls.tick(slot);
    bus.onPlayerUpdate(new PlayerUpdateEvent(EventState.POST));
    c.world.tick(() -> true);
    bus.onPostTick(provider.apply(EventState.POST, TickEvent.Type.IN));
  }

  static void select(Slot next) {
    if (next == null || next == active) return;
    if (!next.ready()) {
      Alt.report(next.user + " はまだ接続中");
      return;
    }
    var c = mc();
    if (c.currentScreen != null) c.setScreen(null);
    if (c.player != null && c.player.currentScreenHandler != c.player.playerScreenHandler)
      c.player.closeHandledScreen();
    if (c.interactionManager != null) c.interactionManager.cancelBlockBreaking();
    Controls.clear(next,"手動操作へ切り替え");
    KeyBinding.unpressAll();
    Y.releaseFlight();
    active.save();
    active.screen = null;
    active = next;
    next.screen = null;
    next.install();
    c.worldRenderer.setWorld(null);
    c.worldRenderer.setWorld(c.world);
    c.particleManager.setWorld(c.world);
    c.getBlockEntityRenderDispatcher().setWorld(c.world);
    c.setCameraEntity(next.camera == null ? c.player : next.camera);
    c.gameRenderer.onCameraEntitySet(c.getCameraEntity());
    c.getSoundManager().stopAll();
    c.crosshairTarget = null;
    c.targetedEntity = null;
    c.setScreen(null);
    c.updateWindowTitle();
    transition = System.nanoTime();
    c.inGameHud.setOverlayMessage(Text.literal("Yuru  •  " + next.user + "    F8 で次へ"), false);
  }

  static void release(Slot slot) {
    Delivery.jobs.remove(slot);
    Mining.release(slot);
    Controls.clear(slot,slot.failure==null?"サブ切断":"内部エラー");
    if (Combat.chosen==slot) Combat.chosen=null;
    slot.canceled = true;
    if (slot.connection.getPacketListener() != null)
      retired.add(slot.connection.getPacketListener());
    if (slot.connection.isOpen()) slot.connection.disconnect(Text.literal("Yuru disconnect"));
    owned.remove(slot.connection);
    if (slot != active && slot.world != null) {
      try {
        scope(
            slot,
            () -> {
              slot.bot.getPathingBehavior().cancelEverything();
              worldEvent(null, EventState.PRE);
              worldEvent(null, EventState.POST);
              return null;
            });
      } catch (RuntimeException | LinkageError ex) {
        slot.fail(ex);
      }
    }
    contexts.remove(slot.bot.getPlayerContext());
    slots.remove(slot.user);
    Alt.peers.remove(slot.user);
    Jobs.states.remove(slot.user);
  }

  public static void shutdown() {
    if (root == null || closing || Thread.currentThread() != owner) return;
    closing = true;
    Bedrock.stopAll();
    Mining.reset();
    try {
      if (active != root) {
        active.save();
        active = root;
        root.install();
      }
      for (Slot s : List.copyOf(slots.values())) if (s != root) release(s);
      Alt.peers.remove(root.user);
      Jobs.states.remove(root.user);
      contexts.clear();
      slots.clear();
      active = current = root = null;
      owner = null;
      pending = drop = null;
      transition = 0;
    } finally {
      closing = false;
    }
  }

  static void tick() {
    if (root == null) return;
    active.save();
    Mining.sweep();
    if (!root.connection.isOpen() || root.failure != null) {
      boolean original = active == root;
      var link = root.connection;
      shutdown();
      if (!original) {
        if (link.isOpen()) link.disconnect(Text.literal("Session ended"));
        link.handleDisconnection();
      }
      return;
    }
    BedrockSlot.tickAll();
    for (Slot s : List.copyOf(slots.values())) {
      if (s == root && s == active) continue;
      if (s != root) {
        if (s.ready() && !s.announced) {
          s.announced = true;
          Alt.status = s.user + " が参加しました";
        }
        if (!s.ready()
            && System.nanoTime() - s.created > 45_000_000_000L
            && s.player == null
            && s.failure == null) s.failure = "タイムアウト";
        if (s.user.equalsIgnoreCase(drop)
            || s.failure != null
            || !s.connecting && !s.connection.isOpen()) {
          if (s == active) select(root);
          String msg =
              s.failure != null
                  ? s.failure
                  : s.connection.getDisconnectReason() != null
                      ? s.connection.getDisconnectReason().getString()
                      : "切断";
          release(s);
          Alt.report(s.user + "  " + msg);
          continue;
        }
      }
      if (s != active)
        try {
          scope(
              s,
              () -> {
                simulate(s);
                return null;
              });
        } catch (RuntimeException | LinkageError ex) {
          s.fail(ex);
        }
    }
    drop = null;
    if (pending != null) {
      String n = pending;
      pending = null;
      select(slots.get(n));
    }
  }

  static void list() {
    if (root == null) return;
    for (Slot s : slots.values()) {
      Alt.peers.put(s.user, Alt.server());
      Jobs.states.put(s.user, s.ready() ? scope(s, Jobs::state) : s.phase);
    }
  }

  static boolean command(String action, String args) throws Exception {
    String[] a = args.strip().split("\\s+", 2);
    String user = a[0];
    var be=Bedrock.connections.get(user);
    if(be!=null && action.equals("*leave")){be.stop("退出");return true;}
    if(be!=null && be.sim.slot==null && (action.equals("*change") || action.equals("*bot"))){Alt.report("本体の近くで同期後に操作可能");return true;}
    if (action.equals("*alts")) {
      var allNames = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
      allNames.addAll(saved());
      allNames.addAll(Alt.peers.keySet());
      allNames.addAll(slots.keySet());
      allNames.remove(hostName());
      Alt.report(
          allNames.isEmpty()
              ? "保存したサブはありません"
              : String.join(
                  "  ",
                  allNames.stream()
                      .map(n -> n + ((slots.containsKey(n) && slots.get(n).ready() || Bedrock.connections.containsKey(n) && Bedrock.connections.get(n).ready) ? " (参加中)" : ""))
                      .toList()));
      return true;
    }
    if (action.equals("*offline")) {
      if (a.length != 1 || user.equalsIgnoreCase(hostName()) || !user.matches("[a-zA-Z0-9_]{1,16}"))
        throw new IllegalArgumentException("ユーザー名");
      if (saved().stream().anyMatch(user::equalsIgnoreCase))
        throw new IllegalArgumentException("登録済み");
      put("alt." + user, "offline");
      save();
      Alt.report(user + " を保存");
      return true;
    }
    if (action.equals("*join")
        && !(Alt.linked() && Alt.peers.containsKey(user) && !slots.containsKey(user))
        && saved().stream().anyMatch(user::equalsIgnoreCase)) {
      open(saved().stream().filter(user::equalsIgnoreCase).findFirst().orElseThrow());
      return true;
    }
    if (root == null) return false;
    if (action.equals("*bot") && user.equalsIgnoreCase("all")) {
      for (Slot s : slots.values())
        if (s != root && s.ready()) job(s, a.length == 2 ? a[1] : "status");
      if (Alt.linked() && Alt.peers.keySet().stream().anyMatch(x -> !slots.containsKey(x)))
        Jobs.issue(user, a.length == 2 ? a[1] : "status");
      return true;
    }
    Slot s = slots.get(user);
    if (s == null) return false;
    switch (action) {
      case "*change" -> pending = s.user;
      case "*leave" -> {
        if (s == root) throw new IllegalArgumentException("本体はゲームメニューから退出");
        drop = s.user;
      }
      case "*bot" -> job(s, a.length == 2 ? a[1] : "status");
      default -> {
        return false;
      }
    }
    return true;
  }

  static boolean chat(String input) {
    String[] a = input.strip().split("\\s+", 2);
    Slot s = slots.get(a[0]);
    var be=Bedrock.connections.get(a[0]);
    if (!dark || (be==null ? s == null || s == root || !s.ready() : !be.ready)) {
      Alt.report("接続中のサブを選択してください");
      return false;
    }
    if (a.length < 2
        || a[1].isBlank()
        || a[1].startsWith("/")
        || a[1].length() > 256
        || a[1].chars().anyMatch(c -> c < 32 || c == 127 || c == 167)) {
      Alt.report("名前の後に通常のチャット本文を入力してください");
      return false;
    }
    if(be!=null)return be.chat(a[1]);
    try {
      scope(
          s,
          () -> {
            s.player.networkHandler.sendChatMessage(a[1]);
            return true;
          });
      Alt.report(s.user + " から送信しました");
      return true;
    } catch (Exception ex) {
      Alt.report("送信失敗 " + ex.getMessage());
      return false;
    }
  }

  static void job(Slot s, String command) {
    if (!command.strip().equalsIgnoreCase("status")) Controls.clear(s,"Baritone へ切り替え");
    String result = s.ready() ? scope(s, () -> Jobs.execute(command)) : "接続待ち";
    Alt.report(s.user + "  " + result);
  }

  static void suspendTools() {
    pending = null;
    if (root == null) return;
    back();
    for (Slot slot : slots.values()) {
      Controls.clear(slot,"Standard へ切り替え");
      if (slot == root || !slot.ready()) continue;
      scope(
          slot,
          () -> {
            if (!Jobs.paused
                && (slot.bot.getPathingBehavior().isPathing()
                    || slot.bot.getPathingBehavior().getInProgress().isPresent()
                    || slot.bot
                        .getPathingControlManager()
                        .mostRecentInControl()
                        .filter(p -> p.isActive())
                        .isPresent()
                    || slot.bot.getMineProcess().isActive())) Jobs.execute("pause");
            return null;
          });
    }
  }

  public static boolean cycle(boolean reverse) {
    if (!dark || root == null || mc().getNetworkHandler() == null || Bridge.live()) return false;
    var handler = mc().getNetworkHandler();
    var order =
        slots.values().stream()
            .filter(Slot::ready)
            .sorted(
                Comparator.comparing(
                        (Slot slot) -> {
                          var e = handler.getPlayerListEntry(slot.user);
                          return e != null
                              && e.getGameMode() == net.minecraft.world.GameMode.SPECTATOR;
                        })
                    .thenComparing(
                        slot -> {
                          var e = handler.getPlayerListEntry(slot.user);
                          return e == null || e.getScoreboardTeam() == null
                              ? ""
                              : e.getScoreboardTeam().getName();
                        })
                    .thenComparing(slot -> slot.user, String.CASE_INSENSITIVE_ORDER))
            .toList();
    if (order.size() < 2) return false;
    int index = order.indexOf(pending == null ? active : slots.get(pending));
    pending = order.get(Math.floorMod(index + (reverse ? -1 : 1), order.size())).user;
    return true;
  }

  public static boolean back() {
    if (root == null || root == active) return false;
    pending = root.user;
    return true;
  }

  public static void fade(net.minecraft.client.gui.DrawContext d) {
    if (transition == 0) return;
    double t = (System.nanoTime() - transition) / 300000000d;
    if (t >= 1) {
      transition = 0;
      return;
    }
    d.fill(
        0,
        0,
        d.getScaledWindowWidth(),
        d.getScaledWindowHeight(),
        ((int) (210 * (1 - t) * (1 - t)) << 24) | 0x10151c);
  }
}
