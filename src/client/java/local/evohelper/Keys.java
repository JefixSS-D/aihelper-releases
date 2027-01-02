package local.evohelper;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.resources.Identifier;

public final class Keys {
   public static KeyMapping open;
   public static KeyMapping demo;
   private static boolean restoreHeld = false;

   private Keys() {
   }

   /**
    * Человекочитаемое имя привязки. Minecraft отдаёт сырой ключ перевода
    * ("key.keyboard.n", "key.mouse.left"), поэтому разбираем его сами.
    */
   public static String label(String raw) {
      if (raw == null || raw.isBlank()) {
         return "нет";
      }

      String code = raw;
      if (code.startsWith("key.keyboard.")) {
         code = code.substring("key.keyboard.".length());
      } else if (code.startsWith("key.mouse.")) {
         String mouse = code.substring("key.mouse.".length());
         if (mouse.equals("left")) {
            return "ЛКМ";
         }
         if (mouse.equals("right")) {
            return "ПКМ";
         }
         if (mouse.equals("middle")) {
            return "СКМ";
         }
         return "Мышь " + mouse;
      } else if (!code.startsWith("key.")) {
         return raw;
      }

      if (code.equals("space")) {
         return "Space";
      }
      if (code.equals("escape")) {
         return "Esc";
      }
      if (code.equals("enter")) {
         return "Enter";
      }
      if (code.equals("tab")) {
         return "Tab";
      }
      if (code.equals("backspace")) {
         return "Backspace";
      }
      if (code.equals("delete")) {
         return "Delete";
      }
      if (code.equals("left") || code.equals("right") || code.equals("up") || code.equals("down")) {
         return code.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + code.substring(1);
      }
      if (code.startsWith("left.") || code.startsWith("right.")) {
         int dot = code.indexOf('.');
         String side = code.startsWith("left.") ? "L" : "R";
         return side + code.substring(dot + 1).replace('.', ' ').toUpperCase(java.util.Locale.ROOT);
      }
      if (code.length() == 1) {
         return code.toUpperCase(java.util.Locale.ROOT);
      }
      return code.replace('.', ' ').toUpperCase(java.util.Locale.ROOT);
   }


   /**
    * Сырой id клавиши ("key.keyboard.n") — без GLFW.
    * KeyMapping.getTranslatedKeyMessage() и InputConstants.Key.getDisplayName()
    * внутри зовут GLFW.glfwGetKeyName. Любой такой вызов до glfwInit кладёт в
    * очередь GLFW ошибку 0x10001, а 26.2 на первом же шаге GLX._initGlfw падает
    * с "GLFW error before init" и игра не запускается. Поэтому берём имя клавиши
    * напрямую из InputConstants.Key.getName(), а к самому объекту лезем рефлексией.
    */
   private static String rawId(Object keyObject) {
      if (keyObject == null) {
         return null;
      }

      try {
         java.lang.reflect.Method name = keyObject.getClass().getMethod("getName");
         Object value = name.invoke(keyObject);
         if (value instanceof String s && !s.isBlank()) {
            return s;
         }
         if (value instanceof net.minecraft.network.chat.Component c) {
            return c.getString();
         }
      } catch (Throwable ignored) {
      }

      return null;
   }

   private static Object mappingKey(KeyMapping mapping) {
      for (String field : new String[]{"key", "boundKey", "defaultKey"}) {
         try {
            java.lang.reflect.Field f = KeyMapping.class.getDeclaredField(field);
            f.setAccessible(true);
            Object value = f.get(mapping);
            if (value != null) {
               return value;
            }
         } catch (Throwable ignored) {
         }
      }

      for (String method : new String[]{"getKey", "getDefaultKey"}) {
         try {
            java.lang.reflect.Method m = KeyMapping.class.getMethod(method);
            Object value = m.invoke(mapping);
            if (value != null) {
               return value;
            }
         } catch (Throwable ignored) {
         }
      }

      return null;
   }

   /** Подпись клавиши открытия меню (по умолчанию N). */
   public static String openKeyLabel() {
      if (open == null) {
         return "нет";
      }

      try {
         String raw = rawId(mappingKey(open));
         if (raw != null) {
            return label(raw);
         }
      } catch (Throwable ignored) {
      }

      return "N";
   }

   public static String restoreKeyLabel() {
      int code = Config.get().restore_key;
      if (code <= 0) {
         return "PageUp + PageDown";
      }

      try {
         String raw = rawId(Type.KEYSYM.getOrCreate(code));
         if (raw != null) {
            return label(raw);
         }
      } catch (Throwable ignored) {
      }

      return "Key " + code;
   }

   static void register() {
      Category category = Category.register(Identifier.fromNamespaceAndPath(EvoPaths.MOD_ID, "main"));
      open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.evohelper.open", Type.KEYSYM, 78, category));
      demo = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.evohelper.demo", Type.KEYSYM, 295, category));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         boolean safe = Config.get().safe_mode;

         while (open.consumeClick()) {
            if (client.gui.screen() != null) continue;
            boolean ok = false;
            if (!safe) {
               try {
                  StealthOverlay.openPreferred(client);
                  ok = client.gui.screen() != null;
               } catch (Throwable t) {
                  EvoHelperClient.LOG.error("Не удалось открыть меню (оверлей), открываю обычное окно", t);
               }
            }
            // паник-мод или оверлей не сработал — обычное меню по клавише всегда доступно
            if (!ok && (!safe || Config.get().menu_in_safe_mode)) {
               client.gui.setScreen(new EvoScreen());
               ok = client.gui.screen() != null;
            }

            if (ok) {
               EvoHelperClient.LOG.info("EvoHelper: меню открыто по клавише {} ({})", openKeyLabel(), client.gui.screen().getClass().getSimpleName());
            } else {
               EvoHelperClient.LOG.warn(
                  "EvoHelper: клавиша {} нажата, но меню не открылось (safe_mode={}, menu_in_safe_mode={})",
                  new Object[]{openKeyLabel(), safe, Config.get().menu_in_safe_mode}
               );
            }
         }

         if (demo != null) {
            while (demo.consumeClick()) {
               DiscordGuard.toggleManual();
            }
         }

         checkRestoreTrigger(client);
      });
   }

   private static void checkRestoreTrigger(Minecraft client) {
      if (client.getWindow() == null) {
         restoreHeld = false;
      } else {
         int code = Config.get().restore_key;
         boolean pressed;
         if (code <= 0) {
            pressed = InputConstants.isKeyDown(client.getWindow(), 266) && InputConstants.isKeyDown(client.getWindow(), 267);
         } else {
            pressed = InputConstants.isKeyDown(client.getWindow(), code);
         }

         if (pressed && !restoreHeld) {
            if (Config.get().safe_mode) {
               if (client.gui.screen() == null) {
                  PanicMode.restore(client);
               }
            } else {
               StealthOverlay.toggle(client);
            }
         }

         restoreHeld = pressed;
      }
   }
}
