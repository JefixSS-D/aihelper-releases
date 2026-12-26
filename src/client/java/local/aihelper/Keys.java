package local.aihelper;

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
      Category category = Category.register(Identifier.fromNamespaceAndPath("aihelper", "main"));
      open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.aihelper.open", Type.KEYSYM, 74, category));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         boolean safe = Config.get().safe_mode;

         while (open.consumeClick()) {
            if (!safe && client.gui.screen() == null) {
               StealthOverlay.openPreferred(client);
            } else if (safe && Config.get().menu_in_safe_mode && client.gui.screen() == null) {
               // паник-мод включён: оверлей не показываем, но обычное меню по клавише доступно
               client.gui.setScreen(new AiScreen());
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
