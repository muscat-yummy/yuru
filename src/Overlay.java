package yuru;

import static org.lwjgl.opengl.GL11.*;
import static yuru.Y.*;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

public class Overlay {
  public static int w, h, texture, tw, th;
  public static boolean valid;
  public static Vec3d eye;
  public static DrawContext d;

  static long lastFrame;
  static float yaw, pitch;
  static Vec3d cameraPos;

  public static void blur(DrawContext ctx) {
    if (!on("Motion Blur") || mc().player == null || mc().currentScreen != null) {
      valid = false;
      return;
    }
    var camera = mc().gameRenderer.getCamera();
    long now = System.nanoTime(), elapsed = now - lastFrame;
    lastFrame = now;
    double seconds = Math.max(.001, elapsed * 1e-9);
    double distance = cameraPos == null ? 0 : cameraPos.distanceTo(camera.getPos());
    double rotation =
        Math.hypot(MathHelper.wrapDegrees(camera.getYaw() - yaw), camera.getPitch() - pitch);
    // Ramp out sub-pixel drift without changing the strength of normal movement.
    double motion = Math.max(distance / .1, rotation / 3.0) / seconds;
    double weight = flag("blurMove") ? MathHelper.clamp((motion - .1) / .9, 0, 1) : 1;
    cameraPos = camera.getPos();
    yaw = camera.getYaw();
    pitch = camera.getPitch();
    if (weight == 0) {
      valid = false;
      return;
    }
    int x = mc().getFramebuffer().viewportWidth, y = mc().getFramebuffer().viewportHeight;
    if (x <= 0 || y <= 0) {
      valid = false;
      return;
    }
    ctx.draw();
    RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
    if (texture == 0) texture = glGenTextures();
    int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
    int sampler = RenderSystem.getShaderTexture(0);
    RenderSystem.bindTexture(texture);
    try {
      if (tw != x || th != y) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glCopyTexImage2D(GL_TEXTURE_2D, 0, GL_RGB8, 0, 0, x, y, 0);
        valid = true;
        tw = x;
        th = y;
        return;
      }
      if (!valid || elapsed > 250000000L || distance > 8 || rotation > 90) {
        valid = true;
        glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, x, y);
        return;
      }
      float opacity =
          (float)
                  Math.pow(
                      MathHelper.clamp(num("Motion Blur", .64), .05, .92),
                      Math.max(.01, elapsed * 6e-8))
              * (float) weight;
      int a = ctx.getScaledWindowWidth(), b = ctx.getScaledWindowHeight();
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();
      RenderSystem.setShader(GameRenderer::getPositionTexProgram);
      RenderSystem.setShaderTexture(0, texture);
      RenderSystem.setShaderColor(1, 1, 1, opacity);
      var buf = Tessellator.getInstance().getBuffer();
      buf.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
      buf.vertex(0, b, 0).texture(0, 0).next();
      buf.vertex(a, b, 0).texture(1, 0).next();
      buf.vertex(a, 0, 0).texture(1, 1).next();
      buf.vertex(0, 0, 0).texture(0, 1).next();
      BufferRenderer.drawWithGlobalProgram(buf.end());
      RenderSystem.setShaderColor(1, 1, 1, 1);
      RenderSystem.enableDepthTest();
      RenderSystem.disableBlend();
      RenderSystem.bindTexture(texture);
      glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, x, y);
    } finally {
      RenderSystem.setShaderTexture(0, sampler);
      RenderSystem.bindTexture(previous);
    }
  }

  public static Map<BlockPos, String> ores = new LinkedHashMap<>(), next = new LinkedHashMap<>();
  public static int cursor, r;
  public static BlockPos center;

  public static void reset() {
    Scene.world = null;
    Scene.origin = null;
    cursor = 0;
    ores.clear();
    next.clear();
    valid = false;
  }

  public static void scan() {
    if (!on("XRay")) {
      cursor = 0;
      ores.clear();
      next.clear();
      return;
    }
    if (cursor == 0) {
      center = mc().player.getBlockPos();
      r = (int) num("XRay", 12);
    }
    int n = 2 * r + 1;
    for (int i = 0; i < 3072; i++) {
      int x = cursor % n - r, y = cursor / n % n - r, z = cursor / n / n - r;
      if (x * x + y * y + z * z <= r * r) {
        var pos = center.add(x, y, z);
        String id = Registries.BLOCK.getId(mc().world.getBlockState(pos).getBlock()).getPath();
        if (id.endsWith("_ore") || id.equals("ancient_debris"))
          next.put(pos, id.replace("deepslate_", "").replace("_ore", ""));
      }
      if (++cursor >= n * n * n) {
        cursor = 0;
        ores = next;
        next = new LinkedHashMap<>();
        break;
      }
    }
  }

  record Point(int x, int y, double factor) {}

  public static Point project(Vec3d pos) {
    return Scene.project(pos, true);
  }

  public static void label(Point p, String s, int color) {
    if (p == null) return;
    var t = mc().textRenderer;
    int a = t.getWidth(s) / 2;
    d.fill(p.x - a - 2, p.y - 6, p.x + a + 3, p.y + 5, 0xa5101722);
    d.drawText(t, s, p.x - a, p.y - 4, color, false);
  }

  public static void draw(DrawContext ctx, float delta) {
    var c = mc();
    var p = c.player;
    if (p == null || c.world == null) return;
    d = ctx;
    w = d.getScaledWindowWidth();
    h = d.getScaledWindowHeight();
    var cam = c.gameRenderer.getCamera();
    eye = cam.getPos();
    Extra.draw(delta);
    Preview.draw(ctx);
    if (on("Travel HUD"))
      d.drawText(
          c.textRenderer,
          String.format(
              Locale.ROOT,
              flag("xyzOnly") ? "%.1f  %.1f  %.1f" : "%.1f  %.1f  %.1f   %s   %.1f m/s",
              p.getX(),
              p.getY(),
              p.getZ(),
              p.getHorizontalFacing(),
              20 * p.getVelocity().horizontalLength()),
          6,
          6,
          -1,
          true);
    if (on("ESP") || on("Prediction") || on("Money ESP")) {
      var board = c.world.getScoreboard();
      var obj = board.getNullableObjective(cfg.getProperty("objective", "money"));
      if (obj == null && on("Money ESP"))
        for (var o : board.getObjectives())
          if (o.getName().matches("(?i)money|balance|coins|cash|所持金")) {
            obj = o;
            break;
          }
      for (var e : c.world.getEntities()) {
        if (e == p || !e.isAlive()) continue;
        var pos = e.getLerpedPos(delta);
        double dist = p.distanceTo(e);
        if (on("ESP") && dist <= num("ESP", 64) && target(e, "ESP")) {
          if (!flag("boxSight") || p.canSee(e))
            Scene.box(
                e.getBoundingBox().offset(pos.subtract(e.getPos())),
                (net.minecraft.entity.LivingEntity) e);
        }
        if (on("Prediction") && dist < 64 && target(e, "Prediction")) {
          var q =
              project(
                  pos.add(
                          e.getPos()
                              .subtract(e.prevX, e.prevY, e.prevZ)
                              .multiply(1, flag("flatPredict") ? 0 : 1, 1)
                              .multiply(num("Prediction", 5)))
                      .add(0, .2, 0));
          if (q != null) d.drawBorder(q.x - 3, q.y - 3, 7, 7, 0xffffc057);
        }
        if (on("Money ESP")
            && obj != null
            && e instanceof PlayerEntity
            && dist <= num("Money ESP", 32)) {
          var score = board.getScore(e, obj);
          if (score != null && (!flag("hideZero") || score.getScore() != 0))
            label(project(pos.add(0, e.getHeight() + .65, 0)), "$ " + score.getScore(), 0xff80ffc2);
        }
      }
    }
    if (on("XRay")) {
      int n = 0;
      Point closest = null;
      double best = 900;
      String name = "";
      for (var entry : ores.entrySet()) {
        var q = project(entry.getKey().toCenterPos());
        if (q == null) continue;
        String id = entry.getValue();
        if (flag("hide." + (id.equals("nether_gold") ? "gold" : id))) continue;
        int color =
            switch (id) {
              case "diamond" -> 0xff56f3ff;
              case "gold", "nether_gold" -> 0xffffcf55;
              case "redstone" -> 0xffff6969;
              case "emerald" -> 0xff61eb8d;
              default -> 0xffdddddd;
            };
        d.drawBorder(q.x - 2, q.y - 2, 5, 5, color);
        double s = Math.pow(q.x - w / 2, 2) + Math.pow(q.y - h / 2, 2);
        if (s < best) {
          best = s;
          closest = q;
          name = id + " " + Math.round(eye.distanceTo(entry.getKey().toCenterPos())) + "m";
        }
        if (++n > 600) break;
      }
      if (closest != null) label(new Point(closest.x, closest.y - 10, 0), name, -1);
    }
    if (on("Projectile ESP")) trajectory();
    d = null;
  }

  public static void trajectory() {
    var p = mc().player;
    var item = p.isUsingItem() ? p.getActiveItem() : p.getMainHandStack();
    double speed = 1.5, g = .03;
    if (item.isOf(Items.BOW)) {
      speed = p.isUsingItem() ? 3 * BowItem.getPullProgress(p.getItemUseTime()) : 3;
      g = .05;
    } else if (item.isOf(Items.CROSSBOW)) {
      speed = 3.15;
      g = .05;
    } else if (item.isOf(Items.TRIDENT)) {
      speed = 2.5;
      g = .05;
    } else if (!(item.isOf(Items.ENDER_PEARL) || item.isOf(Items.SNOWBALL) || item.isOf(Items.EGG)))
      return;
    var pos = p.getEyePos().add(0, -.1, 0);
    var v =
        p.getRotationVec(1)
            .multiply(speed)
            .add(p.getVelocity().multiply(1, p.isOnGround() ? 0 : 1, 1));
    for (int i = 0; i < num("Projectile ESP", 90); i++) {
      var end = pos.add(v);
      var hit =
          mc().world
              .raycast(
                  new RaycastContext(
                      pos,
                      end,
                      RaycastContext.ShapeType.COLLIDER,
                      RaycastContext.FluidHandling.NONE,
                      p));
      var entity =
          ProjectileUtil.getEntityCollision(
              mc().world,
              p,
              pos,
              hit.getPos(),
              new Box(pos, end).expand(.4),
              e -> e != p && e.canHit() && !e.isSpectator());
      if (entity != null || hit.getType() != HitResult.Type.MISS) {
        var at = entity != null ? entity.getPos() : hit.getPos();
        label(
            project(at),
            String.format(Locale.ROOT, "%.1f m", p.getEyePos().distanceTo(at))
                + (flag("showTime") ? String.format(Locale.ROOT, "  %.2f s", (i + 1) / 20d) : ""),
            0xffffcf70);
        break;
      }
      var q = project(end);
      if (!flag("impactOnly") && q != null) d.fill(q.x, q.y, q.x + 2, q.y + 2, 0xee89e4ff);
      pos = end;
      v = v.multiply(.99).add(0, -g, 0);
    }
  }
}
