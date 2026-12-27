package local.evohelper.evo;

import local.evohelper.Toasts;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Ловит строки чата и собирает игроков по кланам. Вызывается из EvoHelperClient рядом с ChatListener. */
public final class ClanTracker {
	private static final int MAX_LAST = 40;

	/** Последняя разобранная строка — для вкладки «Кланы». */
	public record Seen(String line, String nick, String clan, int level, boolean parsed) {
	}

	private static final Deque<Seen> LAST = new ArrayDeque<>();
	private static int lines;
	private static int parsed;
	private static String lastRaw = "";
	private static long lastAt;

	private ClanTracker() {
	}

	/** Строка чата из события Fabric (игровой чат и сообщения плагинов). */
	public static void onLine(Component message) {
		if (message == null) return;
		String line = ClanParser.strip(message.getString());
		if (line.isEmpty()) return;
		long now = System.currentTimeMillis();
		// сервер иногда присылает одну строку дважды (game + chat) — отсекаем дубль
		if (line.equals(lastRaw) && now - lastAt < 250L) return;
		lastRaw = line;
		lastAt = now;

		EvoConfig cfg = EvoConfig.get();
		if (!cfg.active()) return;
		lines++;

		// Сервер иногда пишет статистику прямо в чат: «Никнейм: X | Клан: Y | Уровень: 12».
		if (line.contains("Клан") && (line.contains("Уровень") || line.contains("Никнейм"))) {
			String nick = ClanParser.field(line, "Никнейм", "Ник", "Игрок");
			String clan = ClanParser.field(line, "Клан", "Группировка");
			int level = ClanParser.intField(line, "Уровень", "Ур.");
			if (!nick.isBlank() && !clan.isBlank() && nick.matches("[A-Za-z0-9_]{2,16}")) {
				boolean mismatch = ClanBase.applyStats(nick, clan, level);
				if (mismatch && cfg.report_mismatch) {
					Toasts.add(Toasts.Kind.PROBLEM, "Клан изменился: " + nick, clan, 0xFFFF5252);
				}
				ClanPresence.markChat(nick);
				push(new Seen(line, nick, clan, level, true));
				return;
			}
		}

		ClanParser.Line p = ClanParser.parse(line);
		if (p == null) {
			push(new Seen(line, "", "", 0, false));
			return;
		}
		parsed++;
		ClanBase.see(p.nick(), p.clan(), p.level(), "чат");
		ClanPresence.markChat(p.nick());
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
	}
}
