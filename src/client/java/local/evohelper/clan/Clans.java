package local.evohelper.clan;

import local.evohelper.Config;
import local.evohelper.data.DataManager;
import local.evohelper.data.PlayerData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Работа с кланами: цвета, состав, враги/союзники. Тонкая прослойка над базой и настройками. */
public final class Clans {
	private Clans() {}

	public static Map<String, Integer> all() {
		return DataManager.clans();
	}

	public static List<PlayerData> players(String clan) {
		return DataManager.clan(clan);
	}

	public static int chosenColor(String clan) {
		return Config.parseHex(Config.get().clanColorHex(clan), 0xFF4DA3FF);
	}

	public static void setColor(String clan, String hex) {
		if (clan == null || clan.isBlank()) return;
		Config.get().clan_colors.put(clan, hex);
		Config.save();
	}

	public static boolean isEnemyClan(String clan) {
		Config cfg = Config.get();
		for (String nick : cfg.enemies) {
			PlayerData p = DataManager.get(nick);
			if (p != null && p.hasClan() && p.clan.equalsIgnoreCase(clan)) return true;
		}
		return false;
	}

	/** Переключить ник в списке врагов/союзников. */
	public static void toggleEnemy(String nick) {
		Config cfg = Config.get();
		if (cfg.isEnemy(nick)) cfg.enemies.removeIf(n -> n.equalsIgnoreCase(nick));
		else {
			cfg.friends.removeIf(n -> n.equalsIgnoreCase(nick));
			cfg.enemies.add(nick);
		}
		Config.save();
	}

	public static void toggleFriend(String nick) {
		Config cfg = Config.get();
		if (cfg.isFriend(nick)) cfg.friends.removeIf(n -> n.equalsIgnoreCase(nick));
		else {
			cfg.enemies.removeIf(n -> n.equalsIgnoreCase(nick));
			cfg.friends.add(nick);
		}
		Config.save();
	}

	/** Состав клана одной строкой: «Ник1, Ник2, ...». */
	public static String roster(String clan) {
		List<String> nicks = new ArrayList<>();
		for (PlayerData p : players(clan)) nicks.add(p.nick);
		return String.join(", ", nicks);
	}

	/** Палитра для выбора цвета клана (те же тона, что в AiHelper). */
	public static final String[] PALETTE = {
		"#4DA3FF", "#8B5CF6", "#4CD964", "#FF8A3D", "#FF5252",
		"#FFD84D", "#2DD4BF", "#F472B6", "#A3E635", "#94A3B8"
	};
}
