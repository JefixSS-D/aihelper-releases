package local.evohelper.chat;

import local.evohelper.Config;
import local.evohelper.EvoHelperClient;
import local.evohelper.Toasts;
import local.evohelper.data.DataManager;
import local.evohelper.data.PlayerData;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Ловит строки чата: собирает игроков по кланам и уровням. Всё — в главном потоке. */
public final class ChatListener {
	/** Собственные сообщения мода начинаются с этого префикса и не разбираются повторно. */
	public static final String MARK = "[Evo] ";
	private static final int MAX_LAST = 40;

	/** Последние разобранные строки — для вкладки «Обзор»/отладки. */
	public record Seen(String line, String nick, String clan, int level, boolean parsed) {}

	private static final Deque<Seen> LAST = new ArrayDeque<>();
	private static int lines;
	private static int parsed;

	private ChatListener() {}

	public static void onGame(Component message) {
		if (message == null) return;
		handle(message.getString());
	}

	/** CHAT-событие: подпись/отправитель нам не нужны, ник берём из текста. */
	public static void onChat(Component message) {
		if (message == null) return;
		handle(message.getString());
	}

	private static void handle(String raw) {
		if (raw == null) return;
		String line = ChatParser.strip(raw);
		if (line.isEmpty() || line.startsWith(MARK)) return;
		Config cfg = Config.get();
		if (!cfg.active()) return;
		lines++;

		// Иногда сервер пишет статистику прямо в чат: «Никнейм: X | Клан: Y | Уровень: 12».
		// Тогда меню можно вообще не открывать — забираем данные из строки.
		if (line.contains("Клан") && (line.contains("Уровень") || line.contains("Никнейм"))) {
			String nick = ChatParser.field(line, "Никнейм", "Ник", "Игрок");
			String clan = ChatParser.field(line, "Клан", "Группировка");
			int level = ChatParser.intField(line, "Уровень", "Ур.");
			if (!nick.isBlank() && !clan.isBlank() && nick.matches("[A-Za-z0-9_]{2,16}")) {
				boolean mismatch = DataManager.applyStats(nick, clan, level);
				if (mismatch && cfg.report_mismatch) {
					Toasts.bad("Клан изменился: " + nick, clan);
				}
				push(new Seen(line, nick, clan, level, true));
				return;
			}
		}

		ChatParser.Line p = ChatParser.parse(line);
		if (p == null) {
			push(new Seen(line, "", "", 0, false));
			return;
		}
		parsed++;
		PlayerData data = DataManager.see(p.nick(), p.clan(), p.level(), "чат");
		if (data != null && p.hasClan() && cfg.clan_recheck && !data.verified) {
			// клан ещё не подтверждён сервером — отметим как «из чата»
			data.source = "чат";
		}
		push(new Seen(line, p.nick(), p.clan(), p.level(), true));
	}

	private static void push(Seen seen) {
		LAST.addFirst(seen);
		while (LAST.size() > MAX_LAST) LAST.removeLast();
	}

	public static List<Seen> last() {
		return List.copyOf(LAST);
	}

	public static int lines() {
		return lines;
	}

	public static int parsed() {
		return parsed;
	}

	public static void resetCounters() {
		lines = 0;
		parsed = 0;
		LAST.clear();
		EvoHelperClient.LOG.info("Счётчики разбора чата сброшены");
	}
}
