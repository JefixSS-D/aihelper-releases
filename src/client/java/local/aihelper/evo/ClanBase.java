package local.aihelper.evo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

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
import java.util.TreeMap;

/** База игроков EvoChat: config/aihelper/players.json. Всё в главном потоке, запись на диск отложенная. */
public final class ClanBase {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Type TYPE = new TypeToken<LinkedHashMap<String, ClanPlayer>>() {
	}.getType();

	private static final Map<String, ClanPlayer> PLAYERS = new LinkedHashMap<>();
	private static long dirtyAt;
	private static long savedAt;

	private ClanBase() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("aihelper").resolve("players.json");
	}

	public static void load() {
		PLAYERS.clear();
		Path path = file();
		if (!Files.exists(path)) return;
		try {
			Map<String, ClanPlayer> loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), TYPE);
			if (loaded != null) {
				for (Map.Entry<String, ClanPlayer> e : loaded.entrySet()) {
					ClanPlayer p = e.getValue();
					if (p != null && p.nick != null && !p.nick.isBlank()) PLAYERS.put(e.getKey().toLowerCase(Locale.ROOT), p);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	public static void save() {
		Path path = file();
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(PLAYERS, TYPE), StandardCharsets.UTF_8);
			savedAt = System.currentTimeMillis();
			dirtyAt = 0L;
		} catch (Throwable ignored) {
		}
	}

	public static void tick() {
		if (dirtyAt == 0L) return;
		long now = System.currentTimeMillis();
		if (now - dirtyAt > 3000L && now - savedAt > 3000L) save();
	}

	/** Пометить базу изменённой — сохранение произойдёт в tick(). */
	public static void requestSave() {
		touch();
	}

	private static void touch() {
		if (dirtyAt == 0L) dirtyAt = System.currentTimeMillis();
	}

	public static ClanPlayer get(String nick) {
		return nick == null || nick.isBlank() ? null : PLAYERS.get(nick.toLowerCase(Locale.ROOT));
	}

	/** Запоминает игрока из чата; обновляет клан/уровень, если они изменились. */
	public static ClanPlayer see(String nick, String clan, int level, String source) {
		if (nick == null || nick.isBlank()) return null;
		EvoConfig cfg = EvoConfig.get();
		if (cfg.ignored(nick)) return null;
		String key = nick.toLowerCase(Locale.ROOT);
		ClanPlayer p = PLAYERS.get(key);
		if (p == null) {
			if (PLAYERS.size() >= cfg.max_players) return null;
			p = new ClanPlayer(nick, clan, level);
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

	/** Применяет данные из меню /statistics. true — если клан разошёлся с базой. */
	public static boolean applyStats(String nick, String clan, int level) {
		ClanPlayer p = get(nick);
		if (p == null) {
			p = see(nick, clan, level, "/statistics");
			if (p == null) return false;
			p.verified = true;
			return false;
		}
		boolean mismatch = false;
		if (clan != null && !clan.isBlank() && !clan.equalsIgnoreCase(p.clan)) {
			mismatch = p.hasClan();
			p.clan = clan;
		}
		if (level > 0 && EvoConfig.get().collect_levels) p.level = level;
		p.verified = true;
		p.source = "/statistics";
		p.updatedAt = System.currentTimeMillis();
		touch();
		return mismatch;
	}

	public static void markOnline(String nick, boolean online) {
		ClanPlayer p = get(nick);
		if (p != null) p.online = online;
	}

	public static void remove(String nick) {
		if (nick != null) PLAYERS.remove(nick.toLowerCase(Locale.ROOT));
		touch();
	}

	public static void clear() {
		PLAYERS.clear();
		save();
	}

	public static int size() {
		return PLAYERS.size();
	}

	public static List<ClanPlayer> all() {
		List<ClanPlayer> list = new ArrayList<>(PLAYERS.values());
		list.sort(Comparator.comparing(p -> p.nick.toLowerCase(Locale.ROOT)));
		return list;
	}

	public static List<ClanPlayer> clan(String clan) {
		List<ClanPlayer> out = new ArrayList<>();
		if (clan == null || clan.isBlank()) return out;
		for (ClanPlayer p : PLAYERS.values()) {
			if (p.hasClan() && p.clan.equalsIgnoreCase(clan)) out.add(p);
		}
		out.sort(Comparator.comparing(p -> p.nick.toLowerCase(Locale.ROOT)));
		return out;
	}

	/** Кланы с количеством игроков, по убыванию. */
	public static Map<String, Integer> clans() {
		Map<String, Integer> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (ClanPlayer p : PLAYERS.values()) {
			if (p.hasClan()) map.merge(p.clan, 1, Integer::sum);
		}
		List<Map.Entry<String, Integer>> entries = new ArrayList<>(map.entrySet());
		entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		Map<String, Integer> sorted = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> e : entries) sorted.put(e.getKey(), e.getValue());
		return sorted;
	}

	public static List<ClanPlayer> search(String query) {
		if (query == null || query.isBlank()) return all();
		String q = query.toLowerCase(Locale.ROOT);
		List<ClanPlayer> out = new ArrayList<>();
		for (ClanPlayer p : PLAYERS.values()) {
			if (p.nick.toLowerCase(Locale.ROOT).contains(q)
				|| p.clan != null && p.clan.toLowerCase(Locale.ROOT).contains(q)) {
				out.add(p);
			}
		}
		out.sort(Comparator.comparing(p -> p.nick.toLowerCase(Locale.ROOT)));
		return out;
	}

	public static String roster(String clan) {
		List<String> nicks = new ArrayList<>();
		for (ClanPlayer p : clan(clan)) nicks.add(p.nick);
		return String.join(", ", nicks);
	}

	public static String exportClans() {
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, Integer> e : clans().entrySet()) {
			sb.append(e.getKey()).append(" (").append(e.getValue()).append("): ").append(roster(e.getKey())).append('\n');
		}
		return sb.toString();
	}
}
