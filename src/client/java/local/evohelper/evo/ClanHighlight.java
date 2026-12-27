package local.evohelper.evo;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Подсветка игроков по кланам/врагам — рамка по РЕАЛЬНОМУ хитбоксу игрока.
 *
 * Что было криво раньше: рамка рисовалась как прямоугольник с центром «где-то на груди»
 * и размерами, обрезанными по clamp (10..140 px в ширину, 14..220 в высоту). Вблизи
 * игрок выше 220 пикселей на экране — рамка уезжала и висела вокруг пустоты, вдали
 * наоборот раздувалась. Никакого отношения к самому игроку она не имела.
 *
 * Как сейчас: берутся 8 углов AABB игрока (getBoundingBox), проецируются в экран той же
 * камерой, что и раньше (позиция глаз, yaw/pitch, FOV), и 12 рёбер рисуются линиями по
 * спроецированным точкам. Рамка садится ровно по телу, тянется с перспективой и не
 * обрезается никакими clamp'ами.
 *
 * 3D-путь (RenderType/MultiBufferSource/LevelRenderer.renderLineBox/WorldRenderEvents)
 * в 26.2 отсутствует, поэтому всё считается и рисуется в HUD-слое — но геометрия
 * настоящая, а не придуманная.
 *
 * Сквозь стены не видно: перед отрисовкой проверяется прямая видимость, за блоком
 * рамки нет. Опции отключить это нет — как договаривались.
 */
public final class ClanHighlight {
   private static final Identifier ID = Identifier.fromNamespaceAndPath(local.evohelper.EvoPaths.MOD_ID, "evo_highlight");
   /** Потолок на количество заливок за кадр, чтобы 20 игроков рядом не просаживали FPS. */
   private static final int FILL_BUDGET = 20000;
   private static final int[][] EDGES = {
      {0, 1}, {1, 3}, {3, 2}, {2, 0},
      {4, 5}, {5, 7}, {7, 6}, {6, 4},
      {0, 4}, {1, 5}, {2, 6}, {3, 7}
   };

   private ClanHighlight() {
   }

   public static void register() {
      HudElementRegistry.addLast(ID, (graphics, delta) -> {
         try {
            draw(graphics);
         } catch (Throwable ignored) {
         }
      });
   }

   private static void draw(GuiGraphicsExtractor g) {
      EvoConfig cfg = EvoConfig.get();
      if (!cfg.active() || !cfg.highlight || !cfg.highlight_players) return;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) return;
      if (mc.gui.screen() != null) return;

      int sw = mc.getWindow().getGuiScaledWidth();
      int sh = mc.getWindow().getGuiScaledHeight();
      if (sw <= 0 || sh <= 0) return;

      int fov = 70;
      try {
         fov = mc.options.fov().get();
      } catch (Throwable ignored) {
      }
      if (fov < 30 || fov > 150) fov = 70;

      double scale = (sh / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);
      Vec3 eye = mc.player.getEyePosition();
      double yawR = Math.toRadians(mc.player.getViewYRot(1.0F));
      double pitchR = Math.toRadians(mc.player.getViewXRot(1.0F));
      double sinY = Math.sin(yawR);
      double cosY = Math.cos(yawR);
      double sinP = Math.sin(pitchR);
      double cosP = Math.cos(pitchR);
      // forward / right / up камеры
      double fx = -sinY * cosP;
      double fy = -sinP;
      double fz = cosY * cosP;
      double rx = cosY;
      double rz = sinY;
      double ux = -sinP * sinY;
      double uy = cosP;
      double uz = sinP * cosY;

      double range = cfg.highlight_range <= 0 ? 512.0 : Math.min(512, cfg.highlight_range);
      int alpha = Math.max(60, Math.min(255, Math.round(cfg.highlight_alpha / 100.0F * 255.0F)));
      Font font = mc.font;
      int budget = FILL_BUDGET;

      double[] sx = new double[8];
      double[] sy = new double[8];
      boolean[] ok = new boolean[8];

      for (Player p : mc.level.players()) {
         if (p == null || p == mc.player || !p.isAlive()) continue;

         Vec3 center = p.position().add(0.0, p.getBbHeight() * 0.5, 0.0);
         double dist = eye.distanceTo(center);
         if (dist < 0.6) continue;
         if (dist > range) continue;

         double dcx = center.x - eye.x;
         double dcy = center.y - eye.y;
         double dcz = center.z - eye.z;
         if (dcx * fx + dcy * fy + dcz * fz <= 0.35) continue;

         // не сквозь стены
         boolean visible;
         try {
            visible = mc.player.hasLineOfSight(p);
         } catch (Throwable t) {
            visible = false;
         }
         if (!visible) continue;

         AABB box = p.getBoundingBox().inflate(0.06);
         boolean any = false;
         for (int i = 0; i < 8; i++) {
            double vx = ((i & 1) == 0 ? box.minX : box.maxX) - eye.x;
            double vy = ((i & 2) == 0 ? box.minY : box.maxY) - eye.y;
            double vz = ((i & 4) == 0 ? box.minZ : box.maxZ) - eye.z;
            double depth = vx * fx + vy * fy + vz * fz;
            if (depth <= 0.05) {
               ok[i] = false;
               continue;
            }

            double xc = vx * rx + vz * rz;
            double yc = vx * ux + vy * uy + vz * uz;
            sx[i] = sw / 2.0 + xc / depth * scale;
            sy[i] = sh / 2.0 - yc / depth * scale;
            ok[i] = true;
            any = true;
         }
         if (!any) continue;

         String nick = p.getName().getString();
         int color = withAlpha(ClanPresence.colorFor(nick), alpha);

         int fillColor = withAlpha(ClanPresence.colorFor(nick), Math.max(0, Math.min(160, alpha)));
         if (budget > 0) {
            budget -= fillSilhouette(g, sx, sy, ok, fillColor, budget);
         }
         if (budget > 0) {
            for (int[] e : EDGES) {
               if (!ok[e[0]] || !ok[e[1]]) continue;
               budget -= line(g, sx[e[0]], sy[e[0]], sx[e[1]], sy[e[1]], color, budget);
            }
         }

         double top = Double.MAX_VALUE;
         double mid = 0.0;
         int counted = 0;
         for (int i = 0; i < 8; i++) {
            if (!ok[i]) continue;
            if (sy[i] < top) top = sy[i];
            mid += sx[i];
            counted++;
         }
         if (counted == 0 || top > sh + 60 || top < -60) continue;

         String label = nick;
         ClanPlayer rec = ClanBase.get(nick);
         if (rec != null && rec.hasClan()) label = nick + " [" + rec.clan + "]";

         int tw = font.width(label);
         int tx = (int) Math.round(mid / counted - tw / 2.0);
         int ty = (int) Math.round(top) - 12;
         g.fill(tx - 3, ty - 2, tx + tw + 3, ty + 9, withAlpha(0x101018, Math.min(200, alpha + 60)));
         g.text(font, label, tx, ty, color | 0xFF000000, true);
      }
   }


   /**
    * Полупрозрачная заливка силуэта: строится выпуклая оболочка спроецированных углов
    * хитбокса и заливается по строкам. Это ближайший аналог тинта модели из EvoChat
    * (там красили вершинный поток через MultiBufferSource, которого в 26.2 нет),
    * с той разницей, что красится только видимое — сквозь стены ничего не светится.
    */
   private static int fillSilhouette(GuiGraphicsExtractor g, double[] sx, double[] sy, boolean[] ok, int color, int budget) {
      double[] xs = new double[8];
      double[] ys = new double[8];
      int n = 0;
      for (int i = 0; i < 8; i++) {
         if (!ok[i]) continue;
         xs[n] = sx[i];
         ys[n] = sy[i];
         n++;
      }
      if (n < 3) return 0;

      // сортировка по (x, y) — простая вставками, точек всего 8
      for (int i = 1; i < n; i++) {
         double x = xs[i];
         double y = ys[i];
         int j = i - 1;
         while (j >= 0 && (xs[j] > x || xs[j] == x && ys[j] > y)) {
            xs[j + 1] = xs[j];
            ys[j + 1] = ys[j];
            j--;
         }
         xs[j + 1] = x;
         ys[j + 1] = y;
      }

      double[] hx = new double[16];
      double[] hy = new double[16];
      int k = 0;
      for (int i = 0; i < n; i++) {
         while (k >= 2 && cross(hx[k - 2], hy[k - 2], hx[k - 1], hy[k - 1], xs[i], ys[i]) <= 0.0) {
            k--;
         }
         hx[k] = xs[i];
         hy[k] = ys[i];
         k++;
      }
      for (int i = n - 2, lower = k + 1; i >= 0; i--) {
         while (k >= lower && cross(hx[k - 2], hy[k - 2], hx[k - 1], hy[k - 1], xs[i], ys[i]) <= 0.0) {
            k--;
         }
         hx[k] = xs[i];
         hy[k] = ys[i];
         k++;
      }
      if (k > 1) k--;
      if (k < 3) return 0;

      double minY = Double.MAX_VALUE;
      double maxY = -Double.MAX_VALUE;
      for (int i = 0; i < k; i++) {
         if (hy[i] < minY) minY = hy[i];
         if (hy[i] > maxY) maxY = hy[i];
      }

      int y0 = (int) Math.floor(minY);
      int y1 = (int) Math.ceil(maxY);
      if (y1 - y0 > 4000) return 0;

      int used = 0;
      for (int y = y0; y <= y1; y++) {
         if (used >= budget) break;
         double scan = y + 0.5;
         double left = Double.MAX_VALUE;
         double right = -Double.MAX_VALUE;
         for (int i = 0; i < k; i++) {
            int j = (i + 1) % k;
            double ya = hy[i];
            double yb = hy[j];
            if (ya == yb) continue;
            if (scan < Math.min(ya, yb) || scan >= Math.max(ya, yb)) continue;
            double t = (scan - ya) / (yb - ya);
            double x = hx[i] + (hx[j] - hx[i]) * t;
            if (x < left) left = x;
            if (x > right) right = x;
         }
         if (left > right) continue;
         int xa = (int) Math.round(left);
         int xb = (int) Math.round(right);
         if (xb <= xa) continue;
         g.fill(xa, y, xb, y + 1, color);
         used++;
      }
      return used;
   }

   private static double cross(double ax, double ay, double bx, double by, double cx, double cy) {
      return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
   }

   /**
    * Отрезок по пикселям: HUD-контекст умеет только заливку прямоугольника, поэтому
    * линия рисуется шагами по 1 px. Возвращает, сколько заливок потрачено.
    */
   private static int line(GuiGraphicsExtractor g, double x1, double y1, double x2, double y2, int color, int budget) {
      double dx = x2 - x1;
      double dy = y2 - y1;
      int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
      if (steps <= 0) {
         if (budget <= 0) return 0;
         g.fill((int) Math.round(x1), (int) Math.round(y1), (int) Math.round(x1) + 1, (int) Math.round(y1) + 1, color);
         return 1;
      }
      if (steps > budget) {
         steps = Math.max(0, budget);
      }
      if (steps <= 0) return 0;

      double stepX = dx / Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
      double stepY = dy / Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
      double x = x1;
      double y = y1;
      for (int i = 0; i <= steps; i++) {
         int px = (int) Math.round(x);
         int py = (int) Math.round(y);
         g.fill(px, py, px + 1, py + 1, color);
         x += stepX;
         y += stepY;
      }
      return steps + 1;
   }

   private static int withAlpha(int rgb, int alpha) {
      return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
   }
}
