package local.evohelper.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import local.evohelper.Config;
import local.evohelper.EvoHelperClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** База игроков: config/evohelper/players.json. Всё в главном потоке, файл пишется по таймеру. */
public final class DataManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Type TYPE = new TypeToken<LinkedHashMap<String, PlayerData>>() {}.getType();

	private static final Map<String, PlayerData> PLAYERS = new LinkedHashMap<>();
	private static long dirtyAt;
	private static long savedAt;

	private DataManager() {}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("evohelper").resolve("players.json");
	}

	public static void load() {
		Path path = file();
		PLAYERS.clear();
		if (!Files.exists(path)) return;
		try {
			String text = Files.readString(path, StandardCharsets.UTF_8);
			Map<String, PlayerData> loaded = GSON.fromJson(text, TYPE);
			if (loaded != null) {
				for (Map.Entry<String, PlayerData> e : loaded.entrySet()) {
					PlayerData p = e.getValue();
					if (p == null || p.nick == null || p.nick.isBlank()) continue;
					PLAYERS.put(e.getKey().toLowerCase(Locale.ROOT), p);
				}
			}
			EvoHelperClient.LOG.info("База игроков загружена: {}", PLAYERS.size());
		} catch (Throwable t) {
			EvoHelperClient.LOG.warn("Не удалось прочитать players.json", t);
		}
	}

	public static void save() {
		Path path = file();
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(PLAYERS, TYPE), StandardCharsets.UTF_8);
			savedAt = System.currentTimeMillis();
			dirtyAt = 0;
		} catch (IOException e) {
			EvoHelperClient.LOG.warn("Не удалось сохранить players.json", e);
		}
	}

	/** Отложенное сохранение: не дёргаем диск на каждой строке чата. */
	public static void tick() {
		if (dirtyAt == 0) return;
		long now = System.currentTimeMillis();
		if (now - dirtyAt > 3000 && now - savedAt > 3000) save();
	}

	public static void touch() {
		if (dirtyAt == 0) dirtyAt = System.currentTimeMillis();
	}

	public static PlayerData get(String nick) {
		if (nick == null || nick.isBlank()) return null;
		return PLAYERS.get(nick.toLowerCase(Locale.ROOT));
	}

	public static boolean seen(String nick) {
		return get(nick) != null;
	}

	/**
	 * Запоминает игрока из чата. Если клан или уровень изменились — обновляет запись.
	 * Возвращает запись или null, если ник отфильтрован.
	 */
	public static PlayerData see(String nick, String clan, int level, String source) {
		if (nick == null || nick.isBlank()) return null;
		Config cfg = Config.get();
		if (cfg.ignored(nick)) return null;
		String key = nick.toLowerCase(Locale.ROOT);
		PlayerData p = PLAYERS.get(key);
		boolean fresh = p == null;
		if (fresh) {
			if (PLAYERS.size() >= cfg.max_players) return null;
			p = new PlayerData(nick, clan, level);
			PLAYERS.put(key, p);
		}
		if (clan != null && !clan.isBlank() && !clan.equals(p.clan)) {
			p.clan = clan;
			p.verified = false;
		}
		if (cfg.collect_levels && level > 0) p.level = level;
		p.source = source;
		p.updatedAt = System.currentTimeMillis();
		touch();
		return p;
	}

	/** Обновление после разбора меню /statistics. Возвращает true, если клан не совпал с базой. */
	public static boolean applyStats(String nick, String clan, int level) {
		PlayerData p = get(nick);
		boolean mismatch = false;
		if (p == null) {
			p = see(nick, clan, level, "/statistics");
			if (p == null) return false;
			p.verified = true;
			return false;
		}
		if (clan != null && !clan.isBlank() && !clan.equalsIgnoreCase(p.clan)) {
			mismatch = p.hasClan();
			p.clan = clan;
		}
		if (level > 0 && Config.get().collect_levels) p.level = level;
		p.verified = true;
		p.source = "/statistics";
		p.updatedAt = System.currentTimeMillis();
		touch();
		return mismatch;
	}

	public static void markOnline(String nick, boolean online) {
		PlayerData p = get(nick);
		if (p != null) p.online = online;
	}

	public static void remove(String nick) {
		PLAYERS.remove(nick.toLowerCase(Locale.ROOT));
		touch();
	}

	public static void clear() {
		PLAYERS.clear();
		save();
	}

	public static int size() {
		return PLAYERS.size();
	}

	public static List<PlayerData> all() {
		List<PlayerData> list = new ArrayList<>(PLAYERS.values());
		list.sort(Comparator.comparing(p -> p.nick.toLowerCase(Locale.ROOT)));
		return list;
	}

	/** Игроки одного клана (без учёта регистра). */
	public static List<PlayerData> clan(String clan) {
		List<PlayerData> out = new ArrayList<>();
		if (clan == null || clan.isBlank()) return out;
		for (PlayerData p : PLAYERS.values()) {
			if (p.hasClan() && p.clan.equalsIgnoreCase(clan)) out.add(p);
		}
		out.sort(Comparator.comparing(p -> p.nick.toLowerCase(Locale.ROOT)));
		return out;
	}

	/** Кланы с количеством игроков, по убыванию. */
	public static Map<String, Integer> clans() {
		Map<String, Integer> map = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (PlayerData p : PLAYERS.values()) {
			if (p.hasClan()) map.merge(p.clan, 1, Integer::sum);
		}
		List<Map.Entry<String, Integer>> entries = new ArrayList<>(map.entrySet());
		entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		Map<String, Integer> sorted = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> e : entries) sorted.put(e.getKey(), e.getValue());
		return sorted;
	}

	/** Поиск по нику (частичное совпадение). */
	public static List<PlayerData> search(String query) {
		if (query == null || query.isBlank()) return all();
		String q = query.toLowerCase(Locale.ROOT);
		List<PlayerData> out = new ArrayList<>();
		for (PlayerData p : PLAYERS.values()) {
			if (p.nick.toLowerCase(Locale.ROOT).contains(q) || (p.clan != null && p.clan.toLowerCase(Locale.ROOT).contains(q))) {
				out.add(p);
			}
		}
		out.sort(Comparator.comparing(p -> p.nick.toLowerCase(Locale.ROOT)));
		return out;
	}

	/** Текст выгрузки: «Клан: Ник1, Ник2». */
	public static String exportClans() {
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, Integer> e : clans().entrySet()) {
			sb.append("§e").append(e.getKey()).append("§7 (").append(e.getValue()).append("): §f");
			List<String> nicks = new ArrayList<>();
			for (PlayerData p : clan(e.getKey())) nicks.add(p.nick);
			sb.append(String.join(", ", nicks)).append('\n');
		}
		return sb.toString();
	}
}
