package local.evohelper.evo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Подсветка как в EvoChat 1.2.0, но тем, что в 26.2 вообще существует.
 *
 * У них (PlayerHighlightMixin) модель игрока красилась подменой MultiBufferSource на
 * TintVertexConsumerProvider с цветом клана и силой getHighlightStrength(). В 26.2
 * MultiBufferSource выпилен, вершинный поток не перехватить, зато у EntityRenderState
 * есть outlineColor — ванильный контур модели, цвет которого задаётся здесь.
 *
 * Цвет тот же, что у них: ClanHighlightConfig.getEffectiveColor(clan) → враги #FF5555,
 * друзья #55FF55, свой цвет клана, иначе — без подсветки. Себя не красим, как и они.
 * Контур рисуется сквозь стены — это поведение ванильного outline, оставлено как просили.
 */
public final class ClanOutline {
   private ClanOutline() {
   }

   public static void apply(Entity entity, EntityRenderState state) {
      if (state == null) {
         return;
      }

      try {
         EvoConfig cfg = EvoConfig.get();
         if (!cfg.active() || !cfg.highlight || !cfg.highlight_players) {
            state.outlineColor = 0;
            return;
         }

         // Демка (шаринг экрана в Discord): подсветка гаснет вместе с окном мода.
         // Плюс общий выключатель «скрывать при записи» из настроек.
         local.evohelper.Config main = local.evohelper.Config.get();
         boolean sharing = local.evohelper.DiscordGuard.isSharing();
         boolean hideForCapture = main.hide_on_capture && (!main.stealth_only_on_share || sharing);
         if (sharing || hideForCapture || main.dnd) {
            state.outlineColor = 0;
            return;
         }
         if (!(entity instanceof Player player)) {
            return;
         }

         Minecraft mc = Minecraft.getInstance();
         if (mc == null || mc.player == null || player == mc.player) {
            return;
         }

         String nick = player.getName().getString();
         // Подсветка ТОЛЬКО по моему выбору в меню: квадрат у клана или у игрока.
         // Само по себе наличие клана ничего не подсвечивает.
         ClanPlayer rec = ClanBase.get(nick);
         boolean chosen = cfg.isNickHighlighted(nick) || (rec != null && rec.hasClan() && cfg.isClanHighlighted(rec.clan));
         if (!chosen) {
            state.outlineColor = 0;
            return;
         }

         // Только если игрок реально виден от первого лица. Стоишь за стеной —
         // подсветки нет, даже если в F5 камера смотрит через эту стену.
         boolean seen;
         try {
            seen = mc.player.hasLineOfSight(player);
         } catch (Throwable t) {
            seen = false;
         }
         if (!seen) {
            state.outlineColor = 0;
            return;
         }

         int rgb = ClanPresence.colorFor(nick);
         int alpha = Math.max(48, Math.min(255, Math.round(cfg.highlight_alpha / 100.0F * 255.0F)));
         state.outlineColor = (alpha << 24) | (rgb & 0xFFFFFF);
      } catch (Throwable ignored) {
      }
   }
}
