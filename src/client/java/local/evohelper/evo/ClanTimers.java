package local.evohelper.evo;

import local.evohelper.Toasts;

import java.util.List;
import java.util.Locale;

/** Таймеры ивентов: обратный отсчёт, сигнал по окончании. */
public final class ClanTimers {
	private ClanTimers() {
	}

	public static List<EvoConfig.Timer> list() {
		EvoConfig cfg = EvoConfig.get();
		if (cfg.timers_list == null) cfg.timers_list = new java.util.ArrayList<>();
		return cfg.timers_list;
	}

	public static void add(String name, int minutes) {
		list().add(new EvoConfig.Timer(name, minutes, "#FFB020"));
		EvoConfig.save();
	}

	public static void remove(EvoConfig.Timer timer) {
		list().remove(timer);
		EvoConfig.save();
	}

	public static void start(EvoConfig.Timer timer) {
		timer.startedAt = System.currentTimeMillis();
		timer.running = true;
		timer.fired = false;
		EvoConfig.save();
	}

	public static void stop(EvoConfig.Timer timer) {
		timer.running = false;
		EvoConfig.save();
	}

	public static void tick() {
		EvoConfig cfg = EvoConfig.get();
		if (!cfg.timers || !cfg.active()) return;
		boolean changed = false;
		for (EvoConfig.Timer t : list()) {
			if (!t.running || t.fired) continue;
			if (t.leftMs() <= 0L) {
				t.fired = true;
				t.running = false;
				changed = true;
				Toasts.add(Toasts.Kind.QUESTION, "Таймер: " + t.name, "время вышло", EvoConfig.parseHex(t.color, 0xFFFFB020));
			}
		}
		if (changed) EvoConfig.save();
	}

	public static String text(EvoConfig.Timer timer) {
		if (!timer.running) return "—";
		long sec = timer.leftMs() / 1000L;
		return String.format(Locale.ROOT, "%02d:%02d", sec / 60L, sec % 60L);
	}

	public static int runningCount() {
		int n = 0;
		for (EvoConfig.Timer t : list()) {
			if (t.running) n++;
		}
		return n;
	}
}
