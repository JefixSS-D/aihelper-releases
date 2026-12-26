package local.evohelper.timer;

import local.evohelper.Config;
import local.evohelper.Sounds;
import local.evohelper.Toasts;

import java.util.List;
import java.util.Locale;

/** Таймеры ивентов: обратный отсчёт, сигнал об окончании и текст для HUD. */
public final class Timers {
	private Timers() {}

	public static List<Config.Timer> list() {
		Config cfg = Config.get();
		if (cfg.timers_list == null) cfg.timers_list = new java.util.ArrayList<>();
		return cfg.timers_list;
	}

	public static void add(String name, int minutes) {
		Config.Timer t = new Config.Timer(name, minutes, "#FFB020");
		list().add(t);
		Config.save();
	}

	public static void remove(Config.Timer timer) {
		list().remove(timer);
		Config.save();
	}

	public static void start(Config.Timer timer) {
		timer.startedAt = System.currentTimeMillis();
		timer.running = true;
		timer.fired = false;
		Config.save();
	}

	public static void stop(Config.Timer timer) {
		timer.running = false;
		Config.save();
	}

	/** Небольшой тик: проверяет, что таймер дошёл до нуля. */
	public static void tick() {
		Config cfg = Config.get();
		if (!cfg.timers || !cfg.active() || cfg.timers_list == null) return;
		boolean changed = false;
		for (Config.Timer t : cfg.timers_list) {
			if (!t.running || t.fired) continue;
			if (t.leftMs() <= 0) {
				t.fired = true;
				t.running = false;
				changed = true;
				Toasts.add(Toasts.Kind.INFO, "Таймер: " + t.name, "время вышло", Config.parseHex(t.color, 0xFFFFB020));
				Sounds.play(Sounds.Kind.TIMER);
			}
		}
		if (changed) Config.save();
	}

	/** «12:34» или «—», если таймер не запущен. */
	public static String text(Config.Timer timer) {
		if (!timer.running) return "—";
		long left = timer.leftMs();
		long sec = left / 1000;
		return String.format(Locale.ROOT, "%02d:%02d", sec / 60, sec % 60);
	}

	public static int runningCount() {
		int n = 0;
		for (Config.Timer t : list()) if (t.running) n++;
		return n;
	}
}
