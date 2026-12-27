package local.evohelper.evo;

import local.evohelper.Toasts;
import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Проверка игроков: по очереди отправляет команду статистики, читает меню через {@link ClanCheck}
 * и сверяет клан с базой. Один проход = и онлайн, и перепроверка клана.
 */
public final class ClanChecker {
	/** Результат по одному игроку. */
	public record Result(String nick, String baseClan, String serverClan, boolean answered, boolean mismatch) {
		public String text() {
			if (!this.answered) return this.nick + " — нет ответа";
			if (this.mismatch) return this.nick + " — " + (this.baseClan.isBlank() ? "—" : this.baseClan) + " → " + this.serverClan;
			return this.nick + " — " + (this.serverClan.isBlank() ? "клана нет" : this.serverClan) + " ✓";
		}
	}

	private static final Deque<String> QUEUE = new ArrayDeque<>();
	private static final List<Result> RESULTS = new ArrayList<>();
	private static final int MAX_RESULTS = 60;

	private static String current = "";
	private static long nextAt;
	private static boolean running;
	private static int total;
	private static int done;
	private static int mismatches;
	private static int silent;

	private ClanChecker() {
	}

	public static void start(Collection<String> nicks) {
		EvoConfig cfg = EvoConfig.get();
		if (!cfg.active()) {
			Toasts.add(Toasts.Kind.PROBLEM, "Проверка", "мод выключен или включён паник-мод", 0xFFFF5252);
			return;
		}
		QUEUE.clear();
		for (String n : new LinkedHashSet<>(nicks)) {
			if (n != null && !n.isBlank()) QUEUE.add(n);
		}
		if (QUEUE.isEmpty()) {
			Toasts.add(Toasts.Kind.PROBLEM, "Проверка", "в базе нет игроков — сначала соберите их из чата", 0xFFFF5252);
			return;
		}
		RESULTS.clear();
		total = QUEUE.size();
		done = 0;
		mismatches = 0;
		silent = 0;
		current = "";
		nextAt = 0L;
		running = true;
		Toasts.add(Toasts.Kind.QUESTION, "Проверка запущена", "игроков: " + total, 0xFF4DA3FF);
	}

	/** Ники выбранного клана, иначе — вся база. */
	public static List<String> selectedNicks() {
		EvoConfig cfg = EvoConfig.get();
		List<String> nicks = new ArrayList<>();
		if (cfg.selected_clan != null && !cfg.selected_clan.isBlank()) {
			for (ClanPlayer p : ClanBase.clan(cfg.selected_clan)) nicks.add(p.nick);
			if (!nicks.isEmpty()) return nicks;
		}
		for (ClanPlayer p : ClanBase.all()) nicks.add(p.nick);
		return nicks;
	}

	public static void startSelected() {
		start(selectedNicks());
	}

	public static void stop() {
		if (!running && QUEUE.isEmpty()) return;
		running = false;
		QUEUE.clear();
		current = "";
		ClanCheck.cancel();
	}

	public static boolean running() {
		return running;
	}

	public static int done() {
		return done;
	}

	public static int total() {
		return total;
	}

	public static int mismatches() {
		return mismatches;
	}

	public static int silent() {
		return silent;
	}

	public static String currentNick() {
		return current;
	}

	public static String status() {
		if (!running) return total > 0 ? "готово: " + done + "/" + total : "не запускалась";
		return "проверяю " + current + " · " + done + "/" + total;
	}

	public static List<Result> results() {
		return RESULTS;
	}

	public static void tick() {
		EvoConfig cfg = EvoConfig.get();
		if (!cfg.active()) {
			if (running) stop();
			return;
		}
		if (!running) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) {
			stop();
			return;
		}
		if (ClanCheck.waiting()) return;
		long now = System.currentTimeMillis();
		if (now < nextAt) return;

		String nick = QUEUE.poll();
		if (nick == null) {
			running = false;
			current = "";
			Toasts.add(Toasts.Kind.QUESTION, "Проверка завершена",
				"проверено " + done + ", расхождений " + mismatches + ", без ответа " + silent, 0xFF4CD964);
			return;
		}
		current = nick;
		String command = cfg.stats_command.replace("{nick}", nick);
		try {
			mc.getConnection().sendCommand(command.startsWith("/") ? command.substring(1) : command);
		} catch (Throwable ignored) {
		}
		ClanCheck.request(nick, cfg.stats_timeout_sec);
	}

	/** Результат по одному игроку (зовёт {@link ClanCheck}). */
	public static void onStats(String nick, ClanCheck.Found found) {
		done++;
		EvoConfig cfg = EvoConfig.get();
		ClanPlayer base = ClanBase.get(nick);
		String baseClan = base == null ? "" : base.clan;
		if (found == null) {
			silent++;
			ClanBase.markOnline(nick, false);
			if (base != null) base.markCheck(false);
			addResult(new Result(nick, baseClan, "", false, false));
		} else {
			String serverClan = found.clan() == null ? "" : found.clan().trim();
			boolean mismatch = cfg.clan_recheck && ClanBase.applyStats(nick, serverClan, found.level());
			ClanBase.markOnline(nick, true);
			if (base != null) base.markCheck(true);
			if (mismatch) {
				mismatches++;
				if (cfg.report_mismatch) {
					Toasts.add(Toasts.Kind.PROBLEM, "Клан изменился: " + nick,
						(baseClan.isBlank() ? "—" : baseClan) + " → " + (serverClan.isBlank() ? "—" : serverClan), 0xFFFF5252);
				}
			}
			addResult(new Result(nick, baseClan, serverClan, true, mismatch));
		}
		nextAt = System.currentTimeMillis() + Math.max(200, cfg.check_delay_ms);
	}

	private static void addResult(Result result) {
		RESULTS.add(0, result);
		while (RESULTS.size() > MAX_RESULTS) RESULTS.remove(RESULTS.size() - 1);
	}
}
