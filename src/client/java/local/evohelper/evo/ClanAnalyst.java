package local.evohelper.evo;

import local.evohelper.EvoAiClient;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ИИ-аналитик кланов: собирает факты (сколько и когда игроки в сети, как часто проверяли,
 * совпадает ли клан) и просит ИИ сделать разбор и тактику. Результат лежит в
 * EvoConfig.clan_tactics и переживает перезапуск.
 */
public final class ClanAnalyst {
	private static final Map<String, Boolean> RUNNING = new ConcurrentHashMap<>();
	private static final Map<String, String> ERROR = new ConcurrentHashMap<>();

	private static final String DEFAULT_RULES = """
		Ты — аналитик кланов в Minecraft. Тебе дают факты о клане: состав, когда игроки
		бывают в сети, сколько времени проводят, как часто их проверяли и совпадал ли клан.
		Задача: короткий разбор и практическая тактика.
		Пиши по-русски, без воды, списком:
		1) Когда клан активен (конкретные часы по данным).
		2) Сколько их обычно в сети и кто самые активные.
		3) Слабые места: когда почти никого нет, кто выпадает.
		4) Тактика: когда заходить, кого искать, чего избегать.
		Опирайся только на факты. Если данных мало — так и скажи и укажи, что надо собрать.
		Не выдумывай ники и цифры.
		""";

	private ClanAnalyst() {
	}

	public static boolean running(String clan) {
		return RUNNING.getOrDefault(key(clan), false);
	}

	public static String error(String clan) {
		return ERROR.getOrDefault(key(clan), "");
	}

	public static String result(String clan) {
		String k = key(clan);
		try {
			java.nio.file.Path f = file(k);
			if (java.nio.file.Files.isRegularFile(f)) {
				return java.nio.file.Files.readString(f, java.nio.charset.StandardCharsets.UTF_8).trim();
			}
		} catch (Throwable ignored) {
		}
		return EvoConfig.get().clan_tactics.getOrDefault(k, "");
	}

	/** Файл разбора: config/evohelper/clans/tactics/<клан>.txt */
	private static java.nio.file.Path file(String key) {
		String safe = key.replaceAll("[^\\p{L}\\p{N}_-]", "_");
		return local.evohelper.EvoPaths.file("clans/tactics/" + safe + ".txt");
	}

	public static void clear(String clan) {
		String k = key(clan);
		EvoConfig.get().clan_tactics.remove(k);
		ERROR.remove(k);
		try {
			java.nio.file.Files.deleteIfExists(file(k));
		} catch (Throwable ignored) {
		}
		EvoConfig.save();
	}

	/** Запустить разбор клана (или всей базы, если клан пуст). */
	public static void analyze(String clan) {
		String k = key(clan);
		if (RUNNING.getOrDefault(k, false)) return;
		EvoConfig cfg = EvoConfig.get();
		String facts = facts(clan);
		if (facts.isBlank()) {
			ERROR.put(k, "Нечего анализировать: в базе нет игроков этого клана.");
			return;
		}
		RUNNING.put(k, true);
		ERROR.remove(k);
		String system = systemPrompt();
		String user = facts + "\n\nЕсли нужно — добавь, каких данных не хватает и как их собрать (какие проверки/наблюдения).";
		EvoAiClient.chat(system, user).whenComplete((raw, err) -> {
			RUNNING.put(k, false);
			if (err != null) {
				Throwable t = err.getCause() == null ? err : err.getCause();
				ERROR.put(k, "Ошибка ИИ: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
				return;
			}
			String text = raw == null ? "" : raw.trim();
			int max = Math.max(200, EvoConfig.get().ai_max_chars);
			if (text.length() > max) text = text.substring(0, max).trim() + "…";
			EvoConfig.get().clan_tactics.put(k, text);
			EvoConfig.save();
			try {
				java.nio.file.Path f = file(k);
				java.nio.file.Files.createDirectories(f.getParent());
				java.nio.file.Files.writeString(f, text, java.nio.charset.StandardCharsets.UTF_8);
			} catch (Throwable ignored) {
			}
		});
	}

	private static String key(String clan) {
		return clan == null || clan.isBlank() ? "*" : clan.trim();
	}

	private static String systemPrompt() {
		EvoConfig cfg = EvoConfig.get();
		StringBuilder sb = new StringBuilder();
		if (cfg.ai_prompt != null && !cfg.ai_prompt.isBlank()) {
			sb.append(cfg.ai_prompt.trim()).append("\n\n");
		}
		sb.append(DEFAULT_RULES.trim());
		if (cfg.ai_think) {
			sb.append("\n\nСначала подумай над данными молча, в ответ выведи только итог.");
		}
		if (cfg.ai_short) {
			sb.append("\nОтвечай максимально кратко: не больше 6 строк.");
		}
		return sb.toString();
	}

	/** Факты о клане текстом, из которых ИИ делает выводы. */
	public static String facts(String clan) {
		List<ClanPlayer> list = ClanPresence.players(clan);
		if (list.isEmpty()) return "";
		list.sort(Comparator.comparingLong((ClanPlayer p) -> p.onlineSeconds).reversed());
		long[] hours = ClanPresence.hourTotals(clan);
		String title = clan == null || clan.isBlank() ? "вся база" : ("клан " + clan);

		StringBuilder sb = new StringBuilder();
		sb.append("Данные: ").append(title).append('\n');
		sb.append("Игроков в базе: ").append(list.size()).append('\n');
		sb.append("Сейчас в сети: ").append(ClanPresence.onlineCount(clan)).append('\n');
		sb.append("Суммарно в сети: ").append(minutes(ClanPresence.totalOnlineSeconds(clan))).append('\n');
		sb.append("Проверок через статистику: ").append(ClanPresence.totalChecks(clan))
			.append(" (в среднем раз в ").append(ClanPresence.intervalText(ClanPresence.avgCheckIntervalSec(clan))).append(")\n");
		sb.append("Последний раз кого-то видели: ").append(ClanPresence.agoText(ClanPresence.lastSeenAny(clan))).append('\n');

		sb.append("Активность по часам (минуты в сети):\n");
		boolean any = false;
		for (int i = 0; i < 24; i++) {
			if (hours[i] <= 0L) continue;
			any = true;
			sb.append("  ").append(ClanPresence.hourRange(i)).append(" — ").append(hours[i] / 60L).append(" мин\n");
		}
		if (!any) sb.append("  нет данных (нужно больше наблюдений)\n");

		sb.append("Игроки (ник, клан, уровень, время в сети, лучшие часы, проверок, последний раз):\n");
		int shown = 0;
		for (ClanPlayer p : list) {
			if (shown++ >= 40) {
				sb.append("  … и ещё ").append(list.size() - 40).append('\n');
				break;
			}
			sb.append("  ").append(p.nick)
				.append(" | ").append(p.clanOrDash())
				.append(" | ур.").append(p.level)
				.append(" | ").append(p.onlineText())
				.append(" | ").append(p.bestHours())
				.append(" | проверок ").append(p.checks)
				.append(" | ").append(p.lastSeenText());
			if (p.verified) sb.append(" | клан подтверждён меню");
			if (EvoConfig.get().enemies.contains(p.nick)) sb.append(" | врaг");
			if (EvoConfig.get().friends.contains(p.nick)) sb.append(" | союзник");
			sb.append('\n');
		}
		return sb.toString();
	}

	private static String minutes(long seconds) {
		long mins = seconds / 60L;
		if (mins < 60L) return mins + " мин";
		return (mins / 60L) + " ч " + (mins % 60L) + " мин";
	}

	public static String shortName(String clan) {
		return clan == null || clan.isBlank() ? "вся база" : clan.toUpperCase(Locale.ROOT);
	}
}
