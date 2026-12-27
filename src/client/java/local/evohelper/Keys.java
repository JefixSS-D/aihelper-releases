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
   private static boolean restoreHeld = false;

   private Keys() {
   }

   public static String restoreKeyLabel() {
      int code = Config.get().restore_key;
      if (code <= 0) {
         return "PageUp + PageDown";
      }

      try {
         return Type.KEYSYM.getOrCreate(code).getDisplayName().getString();
      } catch (Throwable ignored) {
         return "Key " + code;
      }
   }

   static void register() {
      Category category = Category.register(Identifier.fromNamespaceAndPath(EvoPaths.MOD_ID, "main"));
      open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.evohelper.open", Type.KEYSYM, 78, category));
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
