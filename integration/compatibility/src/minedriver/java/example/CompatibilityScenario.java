package example;

import com.google.gson.JsonParser;
import io.github.billstark001.minedriver.api.ProbeContext;
import io.github.billstark001.minedriver.api.Scenario;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;

/** Compiles unchanged against each pinned Mojang-named runtime; assertions use native state. */
public final class CompatibilityScenario implements Scenario {
  @Override
  public void run(ProbeContext context) throws Exception {
    Map<?, ?> environment = (Map<?, ?>) context.call("session.inspect");
    String version = environment.get("minecraft").toString();
    boolean legacy = version.equals("1.21.1");
    context.require(
        Boolean.TRUE.equals(environment.get("development")), "Development guard stays enabled");
    Map<?, ?> isolation = (Map<?, ?>) context.call("input.isolation.status");
    context.require(
        Boolean.TRUE.equals(isolation.get("isolated")), "Session isolates native input");
    context.require(
        ((List<?>) isolation.get("missingHooks")).isEmpty(),
        "All version-specific hooks installed");
    context.call("window.configure", Map.of("width", 640, "height", 480, "guiScale", 2));
    context.click(io.github.billstark001.minedriver.api.Selector.key("menu.options"));
    context.call("render.await", Map.of("frames", 3));
    context.onClient(
        () -> {
          Object keyboard = Minecraft.getInstance().keyboardHandler;
          Class<?> constants = Class.forName("com.mojang.blaze3d.platform.InputConstants");
          int escape = constants.getField("KEY_ESCAPE").getInt(null);
          long handle = handle(legacy);
          if (legacy) {
            var callback =
                keyboard
                    .getClass()
                    .getDeclaredMethod(
                        "keyPress", long.class, int.class, int.class, int.class, int.class);
            callback.setAccessible(true);
            callback.invoke(keyboard, handle, escape, 0, 1, 0);
            callback.invoke(keyboard, handle, escape, 0, 0, 0);
          } else {
            Class<?> event = Class.forName("net.minecraft.client.input.KeyEvent");
            var callback =
                keyboard.getClass().getDeclaredMethod("keyPress", long.class, int.class, event);
            callback.setAccessible(true);
            Object key =
                List.of("26.4", "26.4.1").contains(version)
                    ? event
                        .getConstructor(int.class, int.class, int.class, boolean.class)
                        .newInstance(escape, 0, 0, false)
                    : event
                        .getConstructor(int.class, int.class, int.class)
                        .newInstance(escape, 0, 0);
            callback.invoke(keyboard, handle, 1, key);
            callback.invoke(keyboard, handle, 0, key);
          }
          return null;
        });
    context.require(
        !inspect(context).get("screen").toString().endsWith(".TitleScreen"),
        "External ESC is blocked");
    context.call("input.key", Map.of("key", "W", "action", "PRESS"));
    context.require(context.onClient(() -> polled(version)), "Virtual key reaches native polling");
    context.call("input.key", Map.of("key", "W", "action", "RELEASE"));
    context.require(
        !context.onClient(() -> polled(version)), "Native polling releases virtual key");
    context.call("render.await", Map.of("frames", 3));
    Map<?, ?> ui = (Map<?, ?>) context.call("ui.snapshot");
    Map<?, ?> render = (Map<?, ?>) ui.get("render");
    context.require(
        render.get("failure") == null, "Render adapter has no capture errors: " + render);
    context.require(
        !((List<?>) render.get("draws")).isEmpty(), "Rendered text geometry is captured");
    checkCapture(context, "compatibility-options", "text");
    context.call("input.key", Map.of("key", "ESCAPE"));
    context.require(
        inspect(context).get("screen").toString().endsWith(".TitleScreen"),
        "Native ESC returns to title");
    context.activate(io.github.billstark001.minedriver.api.Selector.key("menu.options"));
    context.call("input.key", Map.of("key", "ESCAPE"));
    var textScreen =
        context.onClient(
            () -> {
              var screen = new CompatibilityInputScreen();
              CompatibilityClothScenario.show(screen);
              return screen;
            });
    context.call("input.text", Map.of("value", "MineDriver文字"));
    context.require(
        "MineDriver文字".equals(context.onClient(textScreen::value)),
        "Native character callbacks reach the focused EditBox");
    if (List.of("26.3", "26.4", "26.4.1").contains(version)) {
      int shortcut =
          context.onClient(
              () ->
                  Class.forName("net.minecraft.client.input.InputQuirks")
                      .getField("EDIT_SHORTCUT_KEY_MODIFIER")
                      .getInt(null));
      context.call("input.key", Map.of("key", "A", "modifiers", shortcut));
      context.call("input.text", Map.of("value", "replacement"));
      context.require(
          "replacement".equals(context.onClient(textScreen::value)),
          "SDL select-all shortcut replaces the entire EditBox value");
    }
    context.call("ui.title");
    context.call("resources.language", Map.of("code", "zh_cn"));
    context.call("assert.widget", Map.of("selector", Map.of("key", "menu.options")));
    context.call("resources.language", Map.of("code", "en_us"));
    context.onClient(
        () -> {
          visibility(version, false);
          return null;
        });
    try {
      context.call("wait.state", Map.of("path", "focused", "equals", false));
      context.call(
          "world.create", Map.of("mode", "SURVIVAL", "flat", true, "timeoutMillis", 180000));
      context.call("assert.state", Map.of("path", "paused", "equals", false));
      var playerId = context.onClient(() -> Minecraft.getInstance().player.getUUID());
      double start =
          context.onServer(
              () ->
                  Minecraft.getInstance()
                      .getSingleplayerServer()
                      .getPlayerList()
                      .getPlayer(playerId)
                      .getZ());
      context.call("input.key", Map.of("key", "W", "action", "PRESS"));
      try {
        context.await(
            "background movement reaches server",
            Duration.ofSeconds(15),
            () ->
                context.onServer(
                    () ->
                        Math.abs(
                                Minecraft.getInstance()
                                        .getSingleplayerServer()
                                        .getPlayerList()
                                        .getPlayer(playerId)
                                        .getZ()
                                    - start)
                            > 0.1));
      } finally {
        context.call("input.key", Map.of("key", "W", "action", "RELEASE"));
      }
    } finally {
      context.onClient(
          () -> {
            visibility(version, true);
            return null;
          });
    }
    context.call(
        "world.fixture",
        Map.of(
            "blocks",
            List.of(Map.of("x", 1, "y", 5, "z", 0, "state", "minecraft:gold_block")),
            "inventory",
            List.of(Map.of("slot", 0, "item", "minecraft:stone", "count", 16))));
    Map<?, ?> snapshot =
        (Map<?, ?>)
            context.call(
                "world.snapshot",
                Map.of("blocks", List.of(Map.of("x", 1, "y", 5, "z", 0)), "slots", List.of(0)));
    context.require(
        "minecraft:gold_block"
            .equals(((Map<?, ?>) ((List<?>) snapshot.get("blocks")).get(0)).get("id")),
        "Server block assertion");
    context.require(
        ((Number) ((Map<?, ?>) ((List<?>) snapshot.get("inventory")).get(0)).get("count"))
                .intValue()
            == 16,
        "Server inventory assertion");
    context.call("input.key", Map.of("key", "E"));
    context.call("render.await", Map.of("frames", 5));
    Map<?, ?> inventory = (Map<?, ?>) context.call("ui.snapshot");
    List<?> slots = (List<?>) inventory.get("slots");
    context.require(slots.size() >= 36, "Native inventory slots include empty stacks");
    Map<?, ?> inventoryRender = (Map<?, ?>) inventory.get("render");
    context.require(inventoryRender.get("failure") == null, "Inventory render capture succeeds");
    context.require(
        ((List<?>) inventoryRender.get("draws"))
            .stream()
                .map(value -> (Map<?, ?>) value)
                .anyMatch(value -> "item".equals(value.get("type"))),
        "Native item draws have geometry");
    int menuSlot =
        ((Number)
                slots.stream()
                    .map(value -> (Map<?, ?>) value)
                    .filter(value -> "minecraft:stone".equals(value.get("item")))
                    .findFirst()
                    .orElseThrow()
                    .get("menuSlot"))
            .intValue();
    context.call("input.click", Map.of("slot", menuSlot));
    context.await(
        "server confirms inventory pickup", Duration.ofSeconds(10), () -> count(context) == 0);
    context.call("input.click", Map.of("slot", menuSlot));
    context.await(
        "server confirms inventory replacement",
        Duration.ofSeconds(10),
        () -> count(context) == 16);
    checkCapture(context, "compatibility-inventory", "item");
    context.call("input.key", Map.of("key", "ESCAPE"));
    context.call("network.command", Map.of("command", "time set noon"));
    context.require(
        Boolean.TRUE.equals(((Map<?, ?>) context.call("network.inspect")).get("connected")),
        "Native play connection");
    context.call("world.disconnect");
  }

  private static void checkCapture(ProbeContext context, String name, String type)
      throws Exception {
    var capture = (Map<?, ?>) context.screenshot(name);
    var image = ImageIO.read(Path.of(capture.get("path").toString()).toFile());
    var sidecar = Path.of(capture.get("uiSnapshot").toString());
    var ui = JsonParser.parseString(Files.readString(sidecar)).getAsJsonObject();
    var window = ui.getAsJsonObject("window");
    var render = ui.getAsJsonObject("render");
    context.require(
        image != null
            && image.getWidth() == window.get("width").getAsInt()
            && image.getHeight() == window.get("height").getAsInt(),
        name + " PNG matches the framebuffer dimensions");
    context.require(
        ui.get("screenId").equals(render.get("screenId"))
            && ui.get("frame").getAsLong()
                == ((Number) capture.get("requestedAfterFrame")).longValue(),
        name + " has the matching UI snapshot");

    // Both immediate GUI draws and extracted render states use GUI coordinates.
    double scale = window.get("scale").getAsDouble();
    for (var element : render.getAsJsonArray("draws")) {
      var draw = element.getAsJsonObject();
      if (!type.equals(draw.get("type").getAsString())) continue;
      var bounds = draw.getAsJsonObject("clippedBounds");
      double x = bounds.get("x").getAsDouble(), y = bounds.get("y").getAsDouble();
      int left = Math.max(0, (int) Math.floor(x * scale));
      int top = Math.max(0, (int) Math.floor(y * scale));
      int right =
          Math.min(
              image.getWidth(), (int) Math.ceil((x + bounds.get("width").getAsDouble()) * scale));
      int bottom =
          Math.min(
              image.getHeight(), (int) Math.ceil((y + bounds.get("height").getAsDouble()) * scale));
      for (int row = top; row < bottom; row++)
        for (int col = left; col < right; col++)
          if (image.getRGB(col, row) != image.getRGB(left, top)) return;
    }
    context.require(false, name + " contains visible pixels within a " + type + " draw");
  }

  private static Map<?, ?> inspect(ProbeContext context) {
    return (Map<?, ?>) context.call("session.inspect");
  }

  private static int count(ProbeContext context) {
    Map<?, ?> snapshot = (Map<?, ?>) context.call("world.snapshot", Map.of("slots", List.of(0)));
    return ((Number) ((Map<?, ?>) ((List<?>) snapshot.get("inventory")).get(0)).get("count"))
        .intValue();
  }

  private static long handle(boolean legacy) throws Exception {
    Object window = Minecraft.getInstance().getWindow();
    return (Long) window.getClass().getMethod(legacy ? "getWindow" : "handle").invoke(window);
  }

  private static boolean polled(String version) throws Exception {
    Class<?> constants = Class.forName("com.mojang.blaze3d.platform.InputConstants");
    int key = constants.getField("KEY_W").getInt(null);
    if (List.of("26.3", "26.4", "26.4.1").contains(version))
      return (Boolean) constants.getMethod("isKeyDown", int.class).invoke(null, key);
    if (version.equals("1.21.1"))
      return (Boolean)
          constants.getMethod("isKeyDown", long.class, int.class).invoke(null, handle(true), key);
    Object window = Minecraft.getInstance().getWindow();
    return (Boolean)
        constants.getMethod("isKeyDown", window.getClass(), int.class).invoke(null, window, key);
  }

  private static void visibility(String version, boolean visible) throws Exception {
    boolean sdl = List.of("26.3", "26.4", "26.4.1").contains(version);
    String method =
        sdl
            ? (visible ? "SDL_ShowWindow" : "SDL_HideWindow")
            : (visible ? "glfwShowWindow" : "glfwHideWindow");
    Class.forName(sdl ? "org.lwjgl.sdl.SDLVideo" : "org.lwjgl.glfw.GLFW")
        .getMethod(method, long.class)
        .invoke(null, handle(version.equals("1.21.1")));
  }
}
