package local.evohelper;

import net.minecraft.client.Minecraft;

/**
 * Паник-мод: одной клавишей гасит всю активность мода — подсветку, HUD, уведомления,
 * проверки и парсинг чата. Само меню по клавише открывается всегда, чтобы можно было вернуть всё назад.
 */
public final class Panic {
	private Panic() {}

	public static boolean on() {
		return Config.get().panic;
	}

	public static void toggle() {
		boolean next = !Config.get().panic;
		set(next);
	}

	public static void set(boolean value) {
		Config cfg = Config.get();
		cfg.panic = value;
		Config.save();
		if (value) {
			Toasts.clear();
			Hud.reset();
			OnlineChecker.stop("паник-мод");
		}
		var mc = Minecraft.getInstance();
		if (mc.player != null) {
			if (value) {
				mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
					"§c[EvoHelper] паник-мод включён: подсветка, HUD и проверки выключены"), true);
			} else {
				mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
					"§a[EvoHelper] паник-мод выключен: всё снова работает"), true);
			}
		}
		EvoHelperClient.LOG.info("Паник-мод: {}", value ? "включён" : "выключен");
	}
}
