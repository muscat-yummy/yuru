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
import org.joml.Quaternionf;

public class Overlay {
  public static double fov = 70, scale;
  public static int w, h, texture, tw, th;
  public static boolean valid;
  public static Vec3d eye;
  public static Quaternionf rotation;
  public static DrawContext d;

  public static void blur(DrawContext ctx) {
    if (!on("Motion Blur") || mc().player == null || mc().currentScreen != null) {
      valid = false;
      return;
    }
    int x = mc().getFramebuffer().textureWidth, y = mc().getFramebuffer().textureHeight;
    if (texture == 0) texture = glGenTextures();
    RenderSystem.bindTexture(texture);
    if (!valid || tw != x || th != y) {
      glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
      glCopyTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 0, 0, x, y, 0);
      valid = true;
      tw = x;
      th = y;
      return;
    }
    int a = ctx.getScaledWindowWidth(), b = ctx.getScaledWindowHeight();
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.disableDepthTest();
    RenderSystem.setShader(GameRenderer::getPositionTexProgram);
    RenderSystem.setShaderTexture(0, texture);
    RenderSystem.setShaderColor(1, 1, 1, (float) num("Motion Blur", .32));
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
  }

  public static Map<BlockPos, String> ores = new LinkedHashMap<>(), next = new LinkedHashMap<>();
  public static int cursor, r;
  public static BlockPos center;

  public static void reset() {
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
    var v = pos.subtract(eye).toVector3f().rotate(rotation);
    if (v.z > -.05) return null;
    double k = -scale / v.z;
    int x = (int) (w * .5 + v.x * k), y = (int) (h * .5 - v.y * k);
    return x < -40 || x > w + 40 || y < -40 || y > h + 40 ? null : new Point(x, y, k);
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
    if (p == null || c.world == null || c.currentScreen instanceof Panel) return;
    d = ctx;
    w = d.getScaledWindowWidth();
    h = d.getScaledWindowHeight();
    var cam = c.gameRenderer.getCamera();
    eye = cam.getPos();
    rotation = new Quaternionf(cam.getRotation()).conjugate();
    scale = h * .5 / Math.tan(Math.toRadians(fov * .5));
    Extra.draw(delta);
    if (on("Travel HUD"))
      d.drawText(
          c.textRenderer,
          String.format(
              Locale.ROOT,
              "%.1f  %.1f  %.1f   %s   %.1f m/s",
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
          var q = project(pos.add(0, e.getHeight() / 2, 0));
          if (q != null) {
            int a = Math.max(2, (int) (q.factor * e.getWidth() / 2)),
                b = Math.max(3, (int) (q.factor * e.getHeight() / 2));
            d.drawBorder(q.x - a, q.y - b, 2 * a, 2 * b, 0xdf7aceff);
          }
        }
        if (on("Prediction") && dist < 64 && target(e, "Prediction")) {
          var q =
              project(
                  pos.add(
                          e.getPos()
                              .subtract(e.prevX, e.prevY, e.prevZ)
                              .multiply(num("Prediction", 5)))
                      .add(0, .2, 0));
          if (q != null) d.drawBorder(q.x - 3, q.y - 3, 7, 7, 0xffffc057);
        }
        if (on("Money ESP")
            && obj != null
            && e instanceof PlayerEntity
            && dist <= num("Money ESP", 32)) {
          var score = board.getScore(e, obj);
          if (score != null)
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
            String.format(Locale.ROOT, "%.1f m", p.getEyePos().distanceTo(at)),
            0xffffcf70);
        break;
      }
      var q = project(end);
      if (q != null) d.fill(q.x, q.y, q.x + 2, q.y + 2, 0xee89e4ff);
      pos = end;
      v = v.multiply(.99).add(0, -g, 0);
    }
  }
}
