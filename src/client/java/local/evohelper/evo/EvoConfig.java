package local.evohelper.evo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import local.evohelper.Config;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Настройки EvoChat-части (кланы, проверка, подсветка, таймеры).
 * Файл: config/evohelper/clans/evo.json — отдельно от общих настроек мода,
 * чтобы правки не ломали конфиг ИИ-части.
 */
public final class EvoConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static EvoConfig instance = new EvoConfig();

	/** EvoChat-часть включена (дополнительно к общему выключателю AiHelper). */
	public boolean enabled = true;

	// ------------------------------------------------------------ сбор из чата
	public List<String> chat_regexes = new ArrayList<>(List.of(
		"^[^ⒼⓁ]*[ⒼⓁ]\\s*(?:[^A-Za-z0-9_\\s\\[]+\\s*)?(?<nick>[A-Za-z0-9_]{3,16})\\s*(?:\\[[^\\]]*\\]\\s*)*:\\s*(?<text>.+)$",
		"^(?:\\[[^\\]]*\\]\\s*)*(?<nick>[A-Za-z0-9_]{3,16})\\s*[»:>→]\\s*(?<text>.+)$",
		"^<(?<nick>[A-Za-z0-9_]{3,16})>\\s*(?<text>.+)$"
	));
	public List<String> ignore_nicks = new ArrayList<>();
	public int max_players = 3000;
	public boolean collect_levels = true;

	// ------------------------------------------------------------ проверка
	/** Команда, по которой сервер открывает меню статистики. {nick} — ник. */
	public String stats_command = "statistics {nick}";
	public int stats_timeout_sec = 8;
	public int check_delay_ms = 800;
	public boolean clan_recheck = true;
	public boolean report_mismatch = true;
	/** Выбранный клан в меню. */
	public String selected_clan = "";

	// ------------------------------------------------------------ подсветка
	public boolean highlight = true;
	public boolean highlight_players = true;
	/** Прозрачность рамки, %. Сквозь стены нельзя — глубина проверяется всегда. */
	public int highlight_alpha = 26;
	public int highlight_range = 64;
	public String default_clan_color = "#4DA3FF";
	public String enemy_color = "#FF5252";
	public String friend_color = "#4CD964";
	public Map<String, String> clan_colors = new LinkedHashMap<>();
	public List<String> enemies = new ArrayList<>();
	public List<String> friends = new ArrayList<>();
	/** Кланы, которым подсветку включил Я вручную (квадрат в меню). Пусто — никого. */
	public List<String> highlight_clans = new ArrayList<>();
	/** Ники, которым подсветку включил Я вручную. */
	public List<String> highlight_nicks = new ArrayList<>();

	// ------------------------------------------------------------ ИИ
	/** Свой промт: подмешивается к системной инструкции чата и аналитика. */
	public String ai_prompt = "";
	/** Передавать ИИ данные кланов (база, присутствие) — так она делает выводы по фактам. */
	public boolean ai_use_clans = true;
	/** Просить ИИ сначала подумать, потом ответить коротко. */
	public boolean ai_think = true;
	/** Ответы кратко. */
	public boolean ai_short = false;
	/** Лимит символов в ответе ИИ-аналитика. */
	public int ai_max_chars = 1200;
	/** Как часто снимать присутствие игроков, сек. */
	public int presence_scan_sec = 5;
	/** Готовые разборы кланов от ИИ: клан → текст тактики. */
	public Map<String, String> clan_tactics = new LinkedHashMap<>();


	// ------------------------------------------------------------ ручная подсветка

	/** Подсвечивается ли ник (явно, вручную). */
	public boolean isNickHighlighted(String nick) {
		if (nick == null) return false;
		for (String n : highlight_nicks) {
			if (n != null && n.equalsIgnoreCase(nick)) return true;
		}
		return false;
	}

	/** Подсвечивается ли клан (явно, вручную). */
	public boolean isClanHighlighted(String clan) {
		if (clan == null || clan.isBlank()) return false;
		for (String c : highlight_clans) {
			if (c != null && c.equalsIgnoreCase(clan)) return true;
		}
		return false;
	}

	public void toggleNickHighlight(String nick) {
		if (nick == null || nick.isBlank()) return;
		if (isNickHighlighted(nick)) {
			highlight_nicks.removeIf(n -> n != null && n.equalsIgnoreCase(nick));
		} else {
			highlight_nicks.add(nick);
		}
	}

	public void toggleClanHighlight(String clan) {
		if (clan == null || clan.isBlank()) return;
		if (isClanHighlighted(clan)) {
			highlight_clans.removeIf(c -> c != null && c.equalsIgnoreCase(clan));
		} else {
			highlight_clans.add(clan);
		}
	}

	// ------------------------------------------------------------ обмен
	/** ID устройства (HWID) — создаётся один раз, нужен для обмена базой между игроками. */
	public String device_id = "";
	/** Имя устройства в интерфейсе обмена. */
	public String device_name = "";
	/** Передавать вместе с базой статистику присутствия. */
	public boolean share_presence = true;
	/** Передавать заметки редактора. */
	public boolean share_notes = true;
	/** Журнал обменов: кто, когда, сколько записей. */
	public List<Share> shares = new ArrayList<>();

	/** Запись журнала обмена базами. */
	public static final class Share {
		public String id = "";
		public String name = "";
		/** "in" — получили, "out" — отдали. */
		public String dir = "in";
		public long at = System.currentTimeMillis();
		public int players;

		public Share() {
		}

		public Share(String id, String name, String dir, int players) {
			this.id = id == null ? "" : id;
			this.name = name == null ? "" : name;
			this.dir = dir;
			this.players = players;
			this.at = System.currentTimeMillis();
		}
	}

	// ------------------------------------------------------------ таймеры
	public boolean timers = true;
	public List<Timer> timers_list = new ArrayList<>(List.of(
		new Timer("Ивент", 30, "#FFB020"),
		new Timer("Сундук", 60, "#4DA3FF")
	));

	/** Таймер ивента. */
	public static final class Timer {
		public String name = "Ивент";
		public int minutes = 30;
		public String color = "#FFB020";
		public boolean running = false;
		public boolean fired = false;
		public transient long startedAt = System.currentTimeMillis();

		public Timer() {
		}

		public Timer(String name, int minutes, String color) {
			this.name = name;
			this.minutes = minutes;
			this.color = color;
		}

		public long leftMs() {
			return Math.max(0L, this.startedAt + (long) this.minutes * 60_000L - System.currentTimeMillis());
		}
	}

	private EvoConfig() {
	}

	public static EvoConfig get() {
		return instance;
	}

	private static Path file() {
		return local.evohelper.EvoPaths.file("clans/evo.json");
	}

	public static void load() {
		Path path = file();
		try {
			if (Files.exists(path)) {
				EvoConfig loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), EvoConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			}
			instance.fix();
			// свой промт держим отдельным текстовым файлом: удобно править и передавать
			try {
				Path prompt = local.evohelper.EvoPaths.file("ai/prompt.txt");
				if (Files.exists(prompt)) {
					instance.ai_prompt = Files.readString(prompt, StandardCharsets.UTF_8).trim();
				}
			} catch (Throwable ignored) {
			}
			save();
		} catch (Throwable t) {
			instance = new EvoConfig();
		}
	}

	public static void save() {
		Path path = file();
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(instance, EvoConfig.class), StandardCharsets.UTF_8);
			Path prompt = local.evohelper.EvoPaths.file("ai/prompt.txt");
			Files.writeString(prompt, instance.ai_prompt == null ? "" : instance.ai_prompt, StandardCharsets.UTF_8);
		} catch (IOException ignored) {
		}
	}

	private void fix() {
		if (this.chat_regexes == null || this.chat_regexes.isEmpty()) {
			this.chat_regexes = new ArrayList<>(new EvoConfig().chat_regexes);
		}
		if (this.ignore_nicks == null) this.ignore_nicks = new ArrayList<>();
		if (this.clan_colors == null) this.clan_colors = new LinkedHashMap<>();
		if (this.enemies == null) this.enemies = new ArrayList<>();
		if (this.friends == null) this.friends = new ArrayList<>();
		if (this.timers_list == null) this.timers_list = new ArrayList<>();
		if (this.stats_command == null || !this.stats_command.contains("{nick}")) {
			this.stats_command = "statistics {nick}";
		}
		this.highlight_alpha = Math.max(0, Math.min(100, this.highlight_alpha));
		this.check_delay_ms = Math.max(200, this.check_delay_ms);
	}

	/**
	 * Можно ли сейчас что-то делать: учитывает и свой выключатель, и главный
	 * (Config.enabled), и паник-мод/скрытие (Config.safe_mode). Меню при этом остаётся доступным.
	 */
	public boolean active() {
		Config base = Config.get();
		return this.enabled && base.enabled && !base.safe_mode;
	}

	public boolean ignored(String nick) {
		for (String n : this.ignore_nicks) {
			if (n.equalsIgnoreCase(nick)) return true;
		}
		return false;
	}

	public boolean isEnemy(String nick) {
		for (String n : this.enemies) {
			if (n.equalsIgnoreCase(nick)) return true;
		}
		return false;
	}

	public boolean isFriend(String nick) {
		for (String n : this.friends) {
			if (n.equalsIgnoreCase(nick)) return true;
		}
		return false;
	}

	public String clanColorHex(String clan) {
		if (clan == null || clan.isBlank()) return this.default_clan_color;
		String hex = this.clan_colors.get(clan);
		return hex == null || hex.isBlank() ? this.default_clan_color : hex;
	}

	public int colorFor(String nick, String clan, int alpha) {
		if (this.isEnemy(nick)) return withAlpha(this.enemy_color, alpha);
		if (this.isFriend(nick)) return withAlpha(this.friend_color, alpha);
		return withAlpha(this.clanColorHex(clan), alpha);
	}

	public static int parseHex(String hex, int fallback) {
		if (hex == null) return fallback;
		String h = hex.trim().replace("#", "");
		if (h.length() == 8) h = h.substring(2);
		if (h.length() != 6) return fallback;
		try {
			return 0xFF000000 | Integer.parseInt(h, 16);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	public static int withAlpha(String hex, int alpha) {
		return (alpha & 0xFF) << 24 | parseHex(hex, 0xFF4DA3FF) & 0xFFFFFF;
	}

	/** Палитра цветов кланов (те же тона, что темы AiHelper). */
	public static final String[] PALETTE = {
		"#4DA3FF", "#8B5CF6", "#4CD964", "#FF8A3D", "#FF5252",
		"#FFD84D", "#2DD4BF", "#F472B6", "#A3E635", "#94A3B8"
	};

	/** Следующий цвет палитры после текущего. */
	public static String nextColor(String currentHex) {
		String hex = currentHex == null ? "" : currentHex.toUpperCase(java.util.Locale.ROOT);
		for (int i = 0; i < PALETTE.length; i++) {
			if (PALETTE[i].equalsIgnoreCase(hex)) return PALETTE[(i + 1) % PALETTE.length];
		}
		return PALETTE[0];
	}

	public static String toHex(int argb) {
		return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
	}
}
