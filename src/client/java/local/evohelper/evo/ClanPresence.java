package local.evohelper.evo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Присутствие игроков: раз в несколько секунд смотрит список онлайна (таб) и копит
 * по каждому игроку суммарное время в сети и распределение по часам суток.
 * Из этих данных ИИ строит статистику и тактику по клану.
 */
public final class ClanPresence {
	private static long lastScan;
	private static final Set<String> ONLINE = new HashSet<>();

	public static Set<String> online() {
		return ONLINE;
	}

	public static int onlineCount(String clan) {
		int n = 0;
		for (ClanPlayer p : ClanBase.all()) {
			if (p.online && (clan == null || clan.isBlank() || clan.equalsIgnoreCase(p.clan))) n++;
		}
		return n;
	}

	/** Игрок написал в чат: считается, что он в сети (даже если таб скрыт). */
	public static void markChat(String nick) {
		if (nick == null || nick.isBlank() || !EvoConfig.get().active()) return;
		ClanPlayer p = ClanBase.get(nick);
		if (p == null) return;
		p.markChat();
		ClanBase.requestSave();
	}

	public static void tick() {
		if (!EvoConfig.get().active()) return;
		long now = System.currentTimeMillis();
		int step = Math.max(2, EvoConfig.get().presence_scan_sec) * 1000;
		if (lastScan != 0L && now - lastScan < step) return;
		long dt = lastScan == 0L ? step : Math.min(step * 4L, now - lastScan);
		lastScan = now;

		Set<String> names = scan();
		int hour = LocalTime.now().getHour();
		List<ClanPlayer> all = ClanBase.all();
		if (all.isEmpty()) {
			ONLINE.clear();
			ONLINE.addAll(names);
			return;
		}

		boolean changed = false;
		for (ClanPlayer p : all) {
			boolean on = names.contains(p.nick.toLowerCase(Locale.ROOT));
			if (on) {
				p.addOnline((int) (dt / 1000L), hour);
				changed = true;
			}
			if (p.online != on) {
				p.online = on;
				if (on) p.seenBy = "таб";
				changed = true;
			}
		}

		ONLINE.clear();
		ONLINE.addAll(names);
		if (changed) ClanBase.requestSave();
	}

	/** Цвет метки игрока: враг / союзник / цвет клана / по умолчанию. */
	public static int colorFor(String nick) {
		EvoConfig cfg = EvoConfig.get();
		if (cfg.enemies.contains(nick)) return EvoConfig.parseHex(cfg.enemy_color, 0xFF5252);
		if (cfg.friends.contains(nick)) return EvoConfig.parseHex(cfg.friend_color, 0x4CD964);
		int fallback = EvoConfig.parseHex(cfg.default_clan_color, 0x4DA3FF);
		ClanPlayer p = ClanBase.get(nick);
		if (p != null && p.hasClan()) return EvoConfig.parseHex(cfg.clanColorHex(p.clan), fallback);
		return fallback;
	}

	/** Имя из профиля: в новых версиях authlib аксессор переименован, читаем через reflection. */
	private static String profileName(Object profile) {
		if (profile == null) return "";
		for (String m : new String[]{"name", "getName"}) {
			try {
				Object v = profile.getClass().getMethod(m).invoke(profile);
				if (v instanceof String str && !str.isBlank()) return str;
			} catch (Throwable ignored) {
			}
		}
		return "";
	}

	/** Ники из таб-листа; пусто, если сервер список не отдаёт. */
	private static Set<String> scan() {
		Set<String> out = new HashSet<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || mc.player == null) return out;
		Collection<PlayerInfo> list;
		try {
			list = mc.getConnection().getOnlinePlayers();
		} catch (Throwable ignored) {
			return out;
		}
		for (PlayerInfo info : list) {
			try {
				String name = profileName(info.getProfile());
				if (!name.isBlank()) out.add(name.toLowerCase(Locale.ROOT));
			} catch (Throwable ignored) {
			}
		}
		return out;
	}

	/** Сумма секунд по часам суток для клана (или всей базы). */
	public static long[] hourTotals(String clan) {
		long[] total = new long[24];
		for (ClanPlayer p : ClanBase.all()) {
			if (clan == null || clan.isBlank() || clan.equalsIgnoreCase(p.clan)) {
				long[] h = p.hours();
				for (int i = 0; i < 24 && i < h.length; i++) total[i] += h[i];
			}
		}
		return total;
	}

	public static List<ClanPlayer> players(String clan) {
		List<ClanPlayer> out = new ArrayList<>();
		for (ClanPlayer p : ClanBase.all()) {
			if (clan == null || clan.isBlank() || clan.equalsIgnoreCase(p.clan)) out.add(p);
		}
		return out;
	}

	public static long totalOnlineSeconds(String clan) {
		long s = 0;
		for (ClanPlayer p : players(clan)) s += p.onlineSeconds;
		return s;
	}

	public static int totalChecks(String clan) {
		int n = 0;
		for (ClanPlayer p : players(clan)) n += p.checks;
		return n;
	}

	/** Средний интервал между проверками клана, секунды (0 — если нечего считать). */
	public static long avgCheckIntervalSec(String clan) {
		List<Long> stamps = new ArrayList<>();
		for (ClanPlayer p : players(clan)) {
			if (p.lastCheck > 0L && p.checks > 1) stamps.add(p.lastCheck);
		}
		if (stamps.size() < 2) return 0L;
		stamps.sort(Long::compareTo);
		return Math.max(0L, (stamps.get(stamps.size() - 1) - stamps.get(0)) / (stamps.size() - 1));
	}

	public static long lastSeenAny(String clan) {
		long last = 0L;
		for (ClanPlayer p : players(clan)) last = Math.max(last, p.lastSeen);
		return last;
	}

	public static String agoText(long ms) {
		if (ms <= 0L) return "нет данных";
		long d = System.currentTimeMillis() - ms;
		if (d < 60_000L) return "только что";
		if (d < 3_600_000L) return (d / 60_000L) + " мин назад";
		if (d < 86_400_000L) return (d / 3_600_000L) + " ч назад";
		return (d / 86_400_000L) + " дн назад";
	}

	public static String intervalText(long sec) {
		if (sec <= 0L) return "нет данных";
		if (sec < 60L) return sec + " с";
		if (sec < 3600L) return (sec / 60L) + " мин";
		return (sec / 3600L) + " ч " + (sec % 3600L / 60L) + " мин";
	}

	/** Текст часа: "19:00–20:00". */
	public static String hourRange(int hour) {
		return String.format("%02d:00–%02d:00", hour, (hour + 1) % 24);
	}

	/** Готовый текстовый отчёт для буфера обмена: цифры + разбор ИИ. */
	public static String report(String clan) {
		StringBuilder sb = new StringBuilder();
		sb.append("=== ").append(clan == null || clan.isBlank() ? "вся база" : clan).append(" ===\n");
		sb.append(ClanAnalyst.facts(clan));
		String ai = ClanAnalyst.result(clan);
		if (!ai.isEmpty()) sb.append("\n--- разбор ИИ ---\n").append(ai).append('\n');
		return sb.toString();
	}

	/** Сброс накопленной статистики присутствия (по клану или по всем). */
	public static void reset(String clan) {
		for (ClanPlayer p : players(clan)) {
			p.onlineSeconds = 0L;
			p.hourSeconds = new long[24];
			p.checks = 0;
			p.lastCheck = 0L;
			p.firstSeen = 0L;
		}
		ClanBase.requestSave();
	}
}
