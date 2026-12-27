package local.evohelper.evo;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Подсветка игроков по кланам/врагам — метки на экране (2D), а не 3D-рамка.
 *
 * Почему так: в Minecraft 26.2 старый путь отрисовки в мире (MultiBufferSource / RenderType /
 * LevelRenderer.renderLineBox / WorldRenderEvents) выпилен, вместо него submit-node конвейер.
 * Метки считаются сами: мир → экран обычной проекцией по углам камеры и FOV, рисуются тем же
 * HUD-слоем, что и уведомления мода.
 *
 * Сквозь стены не видно: перед отрисовкой проверяется прямая видимость (hasLineOfSight),
 * поэтому за блоком метки нет — как и договаривались, опции отключить это нет.
 */
public final class ClanHighlight {
	private static final Identifier ID = Identifier.fromNamespaceAndPath(local.evohelper.EvoPaths.MOD_ID, "evo_highlight");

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
		int fov = 70;
		try {
			fov = mc.options.fov().get();
		} catch (Throwable ignored) {
		}
		if (fov < 30 || fov > 150) fov = 70;

		double scale = (sh / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);
		Vec3 eye = mc.player.getEyePosition();
		float yaw = mc.player.getViewYRot(1.0F);
		float pitch = mc.player.getViewXRot(1.0F);
		double yawR = Math.toRadians(yaw);
		double pitchR = Math.toRadians(pitch);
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
		double ux = fy * rz - fz * 0.0;
		double uy = fz * rx - fx * rz;
		double uz = fx * 0.0 - fy * rx;

		double range = cfg.highlight_range <= 0 ? 512.0 : cfg.highlight_range;
		int alpha = Math.max(24, Math.min(255, Math.round(cfg.highlight_alpha / 100.0F * 255.0F * 2.4F)));
		Font font = mc.font;

		for (Player p : mc.level.players()) {
			if (p == null || p == mc.player || !p.isAlive()) continue;
			String nick = p.getName().getString();
			double dx = p.getX() - eye.x;
			double dy = p.getY() + p.getBbHeight() * 0.55 - eye.y;
			double dz = p.getZ() - eye.z;
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (dist < 0.6 || dist > range) continue;
			double depth = dx * fx + dy * fy + dz * fz;
			if (depth <= 0.35) continue;
			// не сквозь стены
			boolean visible;
			try {
				visible = mc.player.hasLineOfSight(p);
			} catch (Throwable t) {
				visible = false;
			}
			if (!visible) continue;

			double xc = dx * rx + dz * rz;
			double yc = dx * ux + dy * uy + dz * uz;
			int cx = (int) Math.round(sw / 2.0 + xc / depth * scale);
			int cy = (int) Math.round(sh / 2.0 - yc / depth * scale);
			if (cx < -100 || cx > sw + 100 || cy < -100 || cy > sh + 100) continue;

			int w = (int) Math.max(10, Math.min(140, p.getBbWidth() / depth * scale * 1.15));
			int h = (int) Math.max(14, Math.min(220, p.getBbHeight() / depth * scale));
			int x1 = cx - w / 2;
			int y1 = cy - h / 2;
			int color = withAlpha(ClanPresence.colorFor(nick), alpha);
			box(g, x1, y1, w, h, color);
			if (cfg.highlight_players && dist <= 48) {
				String label = nick;
				ClanPlayer rec = ClanBase.get(nick);
				if (rec != null && rec.hasClan()) label = nick + " [" + rec.clan + "]";
				int tw = font.width(label);
				int tx = cx - tw / 2;
				int ty = y1 - 11;
				g.fill(tx - 3, ty - 2, tx + tw + 3, ty + 9, withAlpha(0x101018, Math.min(200, alpha + 60)));
				g.text(font, label, tx, ty, color | 0xFF000000, true);
			}
		}
	}

	private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x, y, x + 1, y + h, color);
		g.fill(x + w - 1, y, x + w, y + h, color);
	}

	private static int withAlpha(int rgb, int alpha) {
		return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
	}
}
