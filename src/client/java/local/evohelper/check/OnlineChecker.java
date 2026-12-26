package local.evohelper.check;

import local.evohelper.Config;
import local.evohelper.EvoHelperClient;
import local.evohelper.Sounds;
import local.evohelper.Toasts;
import local.evohelper.data.DataManager;
import local.evohelper.data.PlayerData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Проверка игроков: модуль по очереди отправляет /statistics <ник>, читает открывшееся меню
 * ({@link StatisticsReader}) и сверяет клан с базой мода. Один проход = и онлайн, и перепроверка клана.
 */
public final class OnlineChecker {
	/** Результат по одному игроку. */
	public record Result(String nick, String baseClan, String serverClan, boolean answered, boolean mismatch, long at) {
		public String text() {
			if (!answered) return nick + " — нет ответа";
			if (mismatch) return nick + " — клан: " + baseClan + " → " + serverClan;
			return nick + " — клан " + (serverClan.isBlank() ? "—" : serverClan) + " ✓";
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

	private OnlineChecker() {}

	/** Запуск проверки для конкретных ников. */
	public static void start(Collection<String> nicks) {
		if (!Config.get().active()) {
			Toasts.bad("Проверка", "мод выключен или включён паник-мод");
			return;
		}
		QUEUE.clear();
		for (String n : new LinkedHashSet<>(nicks)) {
			if (n != null && !n.isBlank()) QUEUE.add(n);
		}
		if (QUEUE.isEmpty()) {
			Toasts.bad("Проверка", "в базе нет игроков — сначала соберите их из чата");
			return;
		}
		RESULTS.clear();
		total = QUEUE.size();
		done = 0;
		mismatches = 0;
		silent = 0;
		current = "";
		nextAt = 0;
		running = true;
		Toasts.info("Проверка запущена", "игроков: " + total);
		EvoHelperClient.LOG.info("Проверка: {} игроков", total);
	}

	/** Проверить выбранный клан (или всю базу, если клан не выбран). */
	public static void startSelected() {
		start(selectedNicks());
	}

	/** Ники выбранного клана; если клан не выбран — все из базы. */
	public static List<String> selectedNicks() {
		Config cfg = Config.get();
		List<String> nicks = new ArrayList<>();
		if (cfg.selected_clan != null && !cfg.selected_clan.isBlank()) {
			for (PlayerData p : DataManager.clan(cfg.selected_clan)) nicks.add(p.nick);
			if (!nicks.isEmpty()) return nicks;
		}
		for (PlayerData p : DataManager.all()) nicks.add(p.nick);
		return nicks;
	}

	public static void stop(String reason) {
		if (!running && QUEUE.isEmpty()) return;
		running = false;
		QUEUE.clear();
		current = "";
		StatisticsReader.cancel();
		if (reason != null && !reason.isBlank()) {
			EvoHelperClient.LOG.info("Проверка остановлена: {}", reason);
		}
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

	/** Клиентский тик: двигает очередь и ждёт меню статистики. */
	public static void tick() {
		if (!Config.get().active()) {
			if (running) stop("паник-мод");
			return;
		}
		if (!running) return;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.getConnection() == null) {
			stop("нет подключения к серверу");
			return;
		}
		// Ждём, пока StatisticsReader прочитает меню или упадёт таймаут.
		if (StatisticsReader.waiting()) return;
		long now = System.currentTimeMillis();
		if (now < nextAt) return;

		String nick = QUEUE.poll();
		if (nick == null) {
			running = false;
			current = "";
			String text = "проверено " + done + ", расхождений " + mismatches + ", без ответа " + silent;
			Toasts.good("Проверка завершена", text);
			EvoHelperClient.LOG.info("Проверка завершена: {}", text);
			return;
		}
		current = nick;
		Config cfg = Config.get();
		String command = cfg.stats_command.replace("{nick}", nick);
		try {
			mc.getConnection().sendCommand(command.startsWith("/") ? command.substring(1) : command);
		} catch (Throwable t) {
			EvoHelperClient.LOG.warn("Не удалось отправить команду проверки", t);
		}
		StatisticsReader.request(nick, cfg.stats_timeout_sec);
	}

	/** Результат по одному игроку из {@link StatisticsReader}. */
	public static void onStats(String nick, StatisticsReader.Found found) {
		done++;
		Config cfg = Config.get();
		PlayerData base = DataManager.get(nick);
		String baseClan = base == null ? "" : base.clan;
		if (found == null) {
			silent++;
			DataManager.markOnline(nick, false);
			addResult(new Result(nick, baseClan, "", false, false, System.currentTimeMillis()));
		} else {
			String serverClan = found.clan() == null ? "" : found.clan().trim();
			boolean mismatch = cfg.clan_recheck && DataManager.applyStats(nick, serverClan, found.level());
			DataManager.markOnline(nick, true);
			if (mismatch) {
				mismatches++;
				if (cfg.report_mismatch) {
					Toasts.bad("Клан изменился: " + nick, (baseClan.isBlank() ? "—" : baseClan) + " → " + (serverClan.isBlank() ? "—" : serverClan));
					Sounds.play(Sounds.Kind.BAD);
				}
			}
			addResult(new Result(nick, baseClan, serverClan, true, mismatch, System.currentTimeMillis()));
		}
		nextAt = System.currentTimeMillis() + Math.max(120, cfg.check_delay_ms);
	}

	private static void addResult(Result result) {
		RESULTS.add(0, result);
		while (RESULTS.size() > MAX_RESULTS) RESULTS.remove(RESULTS.size() - 1);
	}

	public static String exportResults() {
		StringBuilder sb = new StringBuilder();
		for (Result r : RESULTS) sb.append(r.text()).append('\n');
		return sb.toString();
	}

	/** Ники игроков выбранного клана в нижнем регистре (для меню). */
	public static List<String> clanNicks(String clan) {
		List<String> out = new ArrayList<>();
		for (PlayerData p : DataManager.clan(clan)) out.add(p.nick.toLowerCase(Locale.ROOT));
		return out;
	}
}
