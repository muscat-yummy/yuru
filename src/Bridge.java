package yuru;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static yuru.Y.*;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.*;
import java.lang.invoke.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.text.Text;
import org.lwjgl.opengl.GL30;
import yuru.mix.*;

public class Bridge {
  static final boolean child = System.getProperty("yuru.join") != null;
  static final int BASE = 16384, MAX = 1280 * 720 * 4, SIZE = BASE + MAX, COUNT = 256;
  static final VarHandle V =
      MethodHandles.byteBufferViewVarHandle(int[].class, ByteOrder.nativeOrder());
  static Link publishing;
  static long started = System.nanoTime(), lastFrame;
  static boolean hidden;
  static int fps = 30;

  public static int cap() {
    if (live()) return 60;
    if (child && mc().player != null) return 12;
    if (mc().currentScreen instanceof View) return 60;
    return 0;
  }

  static class Link {
    final MappedByteBuffer map;
    final Path file;
    final ByteBuffer pixels;
    int read, write, serial;

    Link(String id, boolean create) throws IOException {
      UUID key = UUID.fromString(id);
      file = Alt.dir.resolve(key + ".view");
      try (var ch =
          FileChannel.open(
              file,
              create
                  ? Set.of(
                      StandardOpenOption.READ,
                      StandardOpenOption.WRITE,
                      StandardOpenOption.CREATE_NEW)
                  : Set.of(StandardOpenOption.READ, StandardOpenOption.WRITE))) {
        if (create && Files.getFileStore(file).supportsFileAttributeView("posix"))
          Files.setPosixFilePermissions(
              file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        if (!create && ch.size() != SIZE) throw new IOException("映像サイズ");
        map = ch.map(FileChannel.MapMode.READ_WRITE, 0, SIZE);
      }
      pixels = map.slice(BASE, MAX);
    }

    int get(int off) {
      return (int) V.getVolatile(map, off);
    }

    void set(int off, int v) {
      V.setVolatile(map, off, v);
    }

    boolean stale(int off, int ms) {
      return Integer.toUnsignedLong(time() - get(off)) > ms;
    }

    void event(int type, double a, double b, int c, int d) {
      if (write - get(20) >= COUNT) {
        set(12, 1);
        return;
      }
      int p = 256 + (write % COUNT) * 40;
      map.putInt(p, type)
          .putDouble(p + 4, a)
          .putDouble(p + 12, b)
          .putInt(p + 20, c)
          .putInt(p + 24, d);
      set(16, ++write);
    }

    void receive() {
      var client = mc();
      var win = client.getWindow();
      long handle = win.getHandle();
      var keys = (KeyAccess) (Object) client.keyboard;
      var mouse = (MouseAccess) (Object) client.mouse;
      int limit = get(16);
      while (read < limit) {
        int p = 256 + (read % COUNT) * 40;
        double a = map.getDouble(p + 4), b = map.getDouble(p + 12);
        int c = map.getInt(p + 20), d = map.getInt(p + 24);
        switch (map.getInt(p)) {
          case 1 -> keys.yuruKey(handle, (int) a, (int) b, c, d);
          case 2 -> keys.yuruChar(handle, (int) a, (int) b);
          case 3 -> mouse.yuruButton(handle, (int) a, (int) b, c);
          case 4 -> mouse.yuruWheel(handle, a, b);
          case 5 -> {
            if (client.currentScreen != null)
              mouse.yuruPos(handle, a * win.getWidth(), b * win.getHeight());
          }
          case 6 -> {
            if (client.currentScreen == null && client.player != null) {
              double s = client.options.getMouseSensitivity().getValue() * .6 + .2;
              double k = s * s * s * 8;
              client.player.changeLookDirection(
                  a * k, b * k * (client.options.getInvertYMouse().getValue() ? -1 : 1));
            }
          }
          case 7 -> KeyBinding.unpressAll();
        }
        set(20, ++read);
      }
    }
  }

  static int time() {
    return (int) System.currentTimeMillis();
  }

  static void hide() {
    if (hidden) return;
    long win = mc().getWindow().getHandle();
    if (mc().getWindow().isFullscreen()) mc().getWindow().toggleFullscreen();
    glfwHideWindow(win);
    hidden = true;
  }

  static void detach() {
    if (publishing != null) {
      publishing.set(12, 1);
      org.lwjgl.system.MemoryUtil.memSet(
          org.lwjgl.system.MemoryUtil.memAddress(publishing.map) + 64, 0, SIZE - 64);
    }
    publishing = null;
    KeyBinding.unpressAll();
    if (hidden && !child) {
      glfwShowWindow(mc().getWindow().getHandle());
      hidden = false;
    }
  }

  static void attach(String id) throws IOException {
    if (mc().currentScreen instanceof View || publishing != null) return;
    Link link = new Link(id, false);
    if (link.stale(0, 4000) || link.get(12) != 0) return;
    publishing = link;
    hide();
    KeyBinding.unpressAll();
    if (mc().currentScreen instanceof Panel) mc().setScreen(null);
  }

  static void change(String name) throws Exception {
    if (publishing != null) {
      for (int i = 0; i < name.length(); i++) publishing.map.put(100 + i, (byte) name.charAt(i));
      publishing.set(40, name.length());
      return;
    }
    if (name.equalsIgnoreCase(Alt.name())) {
      mc().setScreen(null);
      return;
    }
    String id = UUID.randomUUID().toString();
    Link link = new Link(id, true);
    link.set(0, time());
    Alt.send(name, "view " + id);
    mc().setScreen(new View(name, link));
  }

  public static boolean live() {
    return publishing != null;
  }

  public static void before() {
    if (child && !hidden && mc() != null && mc().getWindow() != null) hide();
    if (child && ticks % 40 == 0 && System.nanoTime() - started > 10_000_000_000L) {
      long pid = Long.getLong("yuru.parent", -1);
      if (pid > 0 && !ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false))
        mc().scheduleStop();
    }
    Link l = publishing;
    if (l == null) return;
    if (!Alt.linked() || l.get(12) != 0 || l.stale(0, 4000)) {
      detach();
      return;
    }
    l.set(4, time());
    l.receive();
  }

  public static void capture() {
    Link l = publishing;
    if (l == null || System.nanoTime() - lastFrame < 1_000_000_000L / fps) return;
    lastFrame = System.nanoTime();
    var c = mc();
    var fb = c.getFramebuffer();
    int width = fb.textureWidth, height = fb.textureHeight;
    if (width <= 0 || height <= 0) return;
    double factor = Math.min(1, Math.min(1280d / width, 720d / height));
    int w = Math.max(1, (int) (width * factor)), h = Math.max(1, (int) (height * factor));
    int read = glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),
        draw = glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
    if (w != width || h != height) {
      if (small == null || small.textureWidth != w || small.textureHeight != h) {
        if (small != null) small.delete();
        small = new net.minecraft.client.gl.SimpleFramebuffer(w, h, false, false);
      }
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
      GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, small.fbo);
      GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_LINEAR);
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, small.fbo);
    }
    l.set(8, ++l.serial);
    l.set(24, w);
    l.set(28, h);
    l.set(32, c.currentScreen == null && c.player != null ? 1 : 0);
    glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, l.pixels);
    l.set(8, ++l.serial);
    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
  }

  static net.minecraft.client.gl.SimpleFramebuffer small;

  public static boolean key(int key, int scan, int action, int mods) {
    if (!(mc().currentScreen instanceof View v)) return false;
    if (key == GLFW_KEY_F8) {
      if (action == GLFW_PRESS) v.close();
      return true;
    }
    v.link.event(1, key, scan, action, mods);
    return true;
  }

  public static boolean chars(int ch, int mods) {
    if (!(mc().currentScreen instanceof View v)) return false;
    v.link.event(2, ch, mods, 0, 0);
    return true;
  }

  public static boolean cursor(double x, double y) {
    if (!(mc().currentScreen instanceof View v)) return false;
    if (v.locked) {
      if (v.hasPos) {
        v.dx += x - v.lastX;
        v.dy += y - v.lastY;
      }
      v.lastX = x;
      v.lastY = y;
      v.hasPos = true;
    } else v.link.event(5, x / mc().getWindow().getWidth(), y / mc().getWindow().getHeight(), 0, 0);
    return true;
  }

  public static boolean click(int b, int action, int mods) {
    if (!(mc().currentScreen instanceof View v)) return false;
    v.flush();
    v.link.event(3, b, action, mods, 0);
    return true;
  }

  public static boolean wheel(double x, double y) {
    if (!(mc().currentScreen instanceof View v)) return false;
    v.link.event(4, x, y, 0, 0);
    return true;
  }

  static class View extends Screen {
    final Link link;
    final String name;
    final long start = System.nanoTime();
    int tex, prev, w, h;
    boolean locked, hasPos, focused = true;
    double dx, dy, lastX, lastY;
    ByteBuffer copy = ByteBuffer.allocateDirect(MAX);

    View(String n, Link l) {
      super(Text.literal("Yuru • " + n));
      name = n;
      link = l;
    }

    public boolean shouldPause() {
      return false;
    }

    void lock(boolean state) {
      if (locked == state) return;
      locked = state;
      hasPos = false;
      dx = dy = 0;
      glfwSetInputMode(
          client.getWindow().getHandle(),
          GLFW_CURSOR,
          state ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);
    }

    void flush() {
      if (dx != 0 || dy != 0) {
        link.event(6, dx, dy, 0, 0);
        dx = dy = 0;
      }
    }

    public void tick() {
      link.set(0, time());
      if (!Alt.linked()
          || link.get(12) != 0
          || (System.nanoTime() - start > 6_000_000_000L && link.stale(4, 4000))) {
        close();
        say("Alt Tool 接続終了  " + name);
        return;
      }
      int n = link.get(40);
      if (n > 0 && n <= 16) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append((char) link.map.get(100 + i));
        link.set(40, 0);
        close();
        run("*change " + b);
      }
    }

    public void removed() {
      link.set(12, 1);
      lock(false);
      KeyBinding.unpressAll();
      if (tex != 0) glDeleteTextures(tex);
      tex = 0;
      try {
        Files.deleteIfExists(link.file);
      } catch (IOException ignored) {
      }
    }

    public void render(DrawContext d, int x, int y, float f) {
      link.set(0, time());
      boolean active = client.isWindowFocused();
      if (focused && !active) link.event(7, 0, 0, 0, 0);
      focused = active;
      lock(active && link.get(32) == 1);
      flush();
      int seq = link.get(8);
      if (seq != prev && (seq & 1) == 0) {
        int a = link.get(24), b = link.get(28);
        if (a > 0 && b > 0 && a <= 1280 && b <= 720) {
          copy.clear();
          copy.put(link.pixels.slice(0, a * b * 4));
          copy.flip();
          VarHandle.acquireFence();
          if (link.get(8) == seq) {
            if (tex == 0) tex = glGenTextures();
            RenderSystem.bindTexture(tex);
            if (w != a || h != b) {
              glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
              glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
              glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, a, b, 0, GL_RGBA, GL_UNSIGNED_BYTE, copy);
            } else glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, a, b, GL_RGBA, GL_UNSIGNED_BYTE, copy);
            w = a;
            h = b;
            prev = seq;
          }
        }
      }
      if (tex == 0) d.fill(0, 0, width, height, 0xff151b21);
      else {
        d.draw();
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        var buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        buf.vertex(0, height, 0).texture(0, 0).next();
        buf.vertex(width, height, 0).texture(1, 0).next();
        buf.vertex(width, 0, 0).texture(1, 1).next();
        buf.vertex(0, 0, 0).texture(0, 1).next();
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableDepthTest();
      }
      String s = (tex == 0 ? "接続中  " : "") + name + "   •   F8 で戻る";
      int left = width - textRenderer.getWidth(s) - 12;
      d.fill(left - 4, 5, width - 6, 20, 0xb918222d);
      d.drawText(textRenderer, s, left, 9, 0xffe1efff, false);
    }
  }
}
