package local.evohelper.hud;

import local.evohelper.Config;
import local.evohelper.check.OnlineChecker;
import local.evohelper.data.DataManager;
import local.evohelper.data.PlayerData;
import local.evohelper.timer.Timers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Небольшая панель на экране: кланы, проверка, таймеры и индикатор паник-мода. */
public final class Hud {
	private Hud() {}

	/** Сброс визуального состояния (вызывается паник-модом). */
	public static void reset() {
		// панель ничего не копит — достаточно, что при панике она не рисуется
	}

	public static void render(GuiGraphicsExtractor g) {
		Config cfg = Config.get();
		if (!cfg.hud || !cfg.active()) return;
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		List<String> lines = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();

		if (cfg.hud_show_clans) {
			lines.add("Игроков: " + DataManager.size() + " · Кланов: " + DataManager.clans().size());
			colors.add(0xFFE6E6E6);
			String top = topClan();
			if (top != null) {
				lines.add("Топ клан: " + top);
				colors.add(Config.parseHex(cfg.clanColorHex(top), 0xFF4DA3FF));
			}
		}
		if (cfg.hud_show_checks && OnlineChecker.running()) {
			lines.add("Проверка: " + OnlineChecker.done() + "/" + OnlineChecker.total()
				+ (OnlineChecker.mismatches() > 0 ? " · ≠" + OnlineChecker.mismatches() : ""));
			colors.add(0xFFFFD84D);
		}
		if (cfg.timers && cfg.timers_hud) {
			for (Config.Timer t : Timers.list()) {
				if (!t.hud || !t.running) continue;
				lines.add(t.name + ": " + Timers.text(t));
				colors.add(Config.parseHex(t.color, 0xFFFFB020));
			}
		}
		if (lines.isEmpty() && !cfg.hud_show_panic) return;

		int w = 0;
		for (String line : lines) w = Math.max(w, font.width(line));
		w = Math.max(w, font.width("EvoHelper")) + 22;
		int h = 16 + lines.size() * 10 + (cfg.panic ? 12 : 0);
		int x = Math.max(2, Math.min(cfg.hud_x, mc.getWindow().getGuiScaledWidth() - w - 2));
		int y = Math.max(2, Math.min(cfg.hud_y, mc.getWindow().getGuiScaledHeight() - h - 2));

		g.fill(x, y, x + w, y + h, 0xB0141414);
		g.fill(x, y, x + 2, y + h, cfg.panic ? 0xFFFF5252 : 0xFF4DA3FF);
		g.text(font, "EvoHelper", x + 7, y + 4, 0xFFE6E6E6, false);
		int ly = y + 15;
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), x + 7, ly, colors.get(i), false);
			ly += 10;
		}
		if (cfg.panic) {
			g.text(font, "ПАНИК-МОД ВКЛЮЧЁН", x + 7, ly, 0xFFFF5252, false);
		}
	}

	private static String topClan() {
		for (Map.Entry<String, Integer> e : DataManager.clans().entrySet()) {
			if (e.getValue() <= 0) continue;
			return e.getKey() + " (" + e.getValue() + ")";
		}
		return null;
	}

	/** Ближайшие враги в радиусе 64 блока — короткая строка в HUD (используется в меню). */
	public static String enemiesNear() {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Config.get();
		if (mc.level == null || mc.player == null) return "";
		List<String> found = new ArrayList<>();
		for (PlayerData p : DataManager.all()) {
			if (!cfg.isEnemy(p.nick)) continue;
			var player = mc.level.players().stream().filter(pl -> pl.getGameProfile().getName().equalsIgnoreCase(p.nick)).findFirst();
			if (player.isEmpty()) continue;
			if (player.get().distanceTo(mc.player) > 64) continue;
			found.add(p.nick + " (" + Math.round(player.get().distanceTo(mc.player)) + "м)");
			if (found.size() >= 3) break;
		}
		return String.join(", ", found);
	}
}
