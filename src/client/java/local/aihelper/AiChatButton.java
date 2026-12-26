package local.aihelper;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterExtract;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class AiChatButton {
   private static final int H = 18;
   private static final int TOP = 4;
   private static final int MARGIN = 6;

   private AiChatButton() {
   }

   public static void attach(Minecraft client, Screen screen, int scaledWidth) {
      if (!Config.get().safe_mode) {
         int initW = measureWidth(client.font, ChatListener.readyCount());
         int initX = scaledWidth - initW - 6;
         Button hitbox = Button.builder(Component.empty(), b -> {
            if (!Config.get().safe_mode) {
               StealthOverlay.openPreferred(client);
            }
         }).pos(initX + 1, 5).size(Math.max(20, initW - 2), 16).build();
         Screens.getWidgets(screen).add(hitbox);
         ScreenEvents.afterExtract(screen).register((AfterExtract)(s, g, mx, my, delta) -> {
            if (Config.get().safe_mode) {
               hitbox.visible = false;
               hitbox.active = false;
            } else {
               hitbox.visible = true;
               hitbox.active = true;
               g.nextStratum();
               render(g, client.font, hitbox, mx, my, s.width);
            }
         });
      }
   }

   private static int measureWidth(Font font, int ready) {
      int labelW = font.width("✦ ") + font.width("AI");
      if (ready > 0) {
         String badge = ready > 99 ? "99+" : Integer.toString(ready);
         return 7 + labelW + 5 + Math.max(11, font.width(badge) + 6) + 5;
      } else {
         return 7 + labelW + 5 + 5 + 6;
      }
   }

   private static void render(GuiGraphicsExtractor g, Font font, Button hitbox, int mx, int my, int screenWidth) {
      Config cfg = Config.get();
      int[] theme = AiScreen.themeColors();
      int accent = theme[0];
      int accentText = theme[2];
      int selectedBg = theme[3];
      boolean locked = AuthManager.isLocked();
      int ready = locked ? 0 : ChatListener.readyCount();
      int w = measureWidth(font, ready);
      int x = screenWidth - w - 6;
      int y = 4;
      hitbox.setX(x + 1);
      hitbox.setY(y + 1);
      hitbox.setWidth(Math.max(20, w - 2));
      boolean hover = mx >= x && mx < x + w && my >= y && my < y + 18;
      boolean updateReady = Updater.hasUpdate() || Updater.hasStaged();
      int border = locked ? -2056386 : (!cfg.enabled ? -4699054 : (hover ? accent : (ready > 0 ? mixAlpha(accent, 204) : (cfg.dnd ? -12697268 : -13815488))));
      int topFill = hover ? mixAlpha(selectedBg, 248) : -232972246;
      int botFill = hover ? mixAlpha(selectedBg, 250) : -200141797;
      rounded(g, x, y + 1, w, 18, 1711276032);
      rounded(g, x, y, w, 18, border);
      g.fill(x + 2, y + 1, x + w - 2, y + 9, topFill);
      g.fill(x + 1, y + 2, x + w - 1, y + 9, topFill);
      g.fill(x + 1, y + 9, x + w - 1, y + 18 - 2, botFill);
      g.fill(x + 2, y + 18 - 2, x + w - 2, y + 18 - 1, botFill);
      g.fill(x + 3, y + 1, x + w - 3, y + 2, hover ? 1174405119 : 587202559);
      int tx = x + 7;
      int ty = y + 5 + 1;
      int starColor = locked ? -2047936 : (!cfg.enabled ? -1022358 : (cfg.dnd ? -8551791 : accentText));
      g.text(font, "✦", tx, ty, starColor, false);
      g.text(font, "AI", tx + font.width("✦ "), ty, hover ? -1 : (cfg.dnd ? -5196610 : -1381137), false);
      if (locked) {
         int lx = x + w - 10;
         int ly = y + 6;
         g.fill(lx + 1, ly, lx + 4, ly + 1, -2047936);
         g.fill(lx + 1, ly + 1, lx + 2, ly + 3, -2047936);
         g.fill(lx + 3, ly + 1, lx + 4, ly + 3, -2047936);
         g.fill(lx, ly + 3, lx + 5, ly + 7, -2047936);
      } else if (ready > 0) {
         String badge = ready > 99 ? "99+" : Integer.toString(ready);
         int bw = Math.max(11, font.width(badge) + 6);
         int bx = x + w - bw - 4;
         int by = y + 3;
         int bh = 12;
         rounded(g, bx, by, bw, bh, hover ? theme[1] : accent);
         g.text(font, badge, bx + (bw - font.width(badge)) / 2, by + (bh - 8) / 2 + 1, -1, false);
      } else {
         int dot = !cfg.enabled ? -1022358 : (cfg.dnd ? -8551791 : (cfg.auto() ? -2047936 : -11152260));
         int dx = x + w - 10;
         int dy = y + 7;
         g.fill(dx, dy, dx + 4, dy + 4, dot);
         g.fill(dx + 1, dy - 1, dx + 3, dy + 5, dot);
         g.fill(dx - 1, dy + 1, dx + 5, dy + 3, dot);
      }

      if (updateReady) {
         int uColor = Updater.hasStaged() ? -11152260 : -2047936;
         int ux = x + w - 3;
         int uy = y - 1;
         g.fill(ux - 1, uy - 1, ux + 3, uy + 3, -15855852);
         g.fill(ux, uy, ux + 2, uy + 2, uColor);
      }

      if (hover) {
         String tip = locked
            ? "EvoHelper · нужен пароль устройства"
            : (
               !cfg.enabled
                  ? "EvoHelper · выключен"
                  : (
                     ready > 0
                        ? "EvoHelper · готово: " + ready
                        : (cfg.dnd ? "EvoHelper · тихо (DND)" : (cfg.auto() ? "EvoHelper · авто" : "EvoHelper · подсказки"))
                  )
            );
         if (Updater.hasStaged()) {
            tip = tip + " · обнова готова";
         } else if (Updater.hasUpdate()) {
            tip = tip + " · есть v" + Updater.latestVersion();
         }

         int tw = font.width(tip) + 10;
         int tipX = Math.max(4, Math.min(screenWidth - tw - 4, x + w - tw));
         int tipY = y + 18 + 3;
         rounded(g, tipX, tipY, tw, 14, -267316455);
         g.fill(tipX + 2, tipY, tipX + tw - 2, tipY + 1, border);
         g.text(font, tip, tipX + 5, tipY + 3, -2301718, false);
      }
   }

   private static int mixAlpha(int rgb, int alphaByte) {
      return rgb & 16777215 | (alphaByte & 0xFF) << 24;
   }

   private static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
      g.fill(x + 2, y, x + w - 2, y + 1, color);
      g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
      g.fill(x, y + 2, x + w, y + h - 2, color);
      g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
      g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
   }
}
