package local.evohelper.evo;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Обмен базой кланов между игроками без сервера: у каждого клиента свой ID (HWID),
 * база упаковывается в текстовый код (gzip + base64), который можно скинуть в ЛС/дискорд,
 * а второй игрок вставляет его в «Обмен» и получает данные. Ничего никуда не отправляется.
 */
public final class ClanShare {
	private static final String PREFIX = "EVOHELPER:";
	private static final int MAX_PLAYERS = 4000;

	public record Result(boolean ok, String message, int added, int updated, int skipped) {
	}

	private ClanShare() {
	}

	/** Стабильный ID устройства: генерируется один раз и лежит в evo.json. */
	public static String deviceId() {
		EvoConfig cfg = EvoConfig.get();
		if (cfg.device_id == null || cfg.device_id.isBlank()) {
			cfg.device_id = Long.toHexString(UUID.randomUUID().getMostSignificantBits() & 0xFFFFFFFFFFFFL).toUpperCase(Locale.ROOT);
			EvoConfig.save();
		}
		if (cfg.device_name == null || cfg.device_name.isBlank()) {
			cfg.device_name = "устройство-" + cfg.device_id.substring(0, Math.min(4, cfg.device_id.length()));
			EvoConfig.save();
		}
		return cfg.device_id;
	}

	public static String deviceName() {
		deviceId();
		return EvoConfig.get().device_name;
	}

	/** Собрать код для передачи другому игроку: clan пусто = вся база. */
	public static String export(String clan) {
		EvoConfig cfg = EvoConfig.get();
		List<ClanPlayer> list = ClanPresence.players(clan);
		StringBuilder sb = new StringBuilder();
		sb.append("EVO1\t").append(deviceId()).append('\t').append(clean(deviceName())).append('\t')
			.append(System.currentTimeMillis() / 1000L).append('\t').append(list.size()).append('\n');

		int n = 0;
		for (ClanPlayer p : list) {
			if (n++ >= MAX_PLAYERS) break;
			sb.append(clean(p.nick)).append('\t')
				.append(clean(p.clan)).append('\t')
				.append(p.level).append('\t')
				.append(p.kills).append('\t')
				.append(p.deaths).append('\t')
				.append(p.money).append('\t')
				.append(p.verified ? 1 : 0).append('\t')
				.append(cfg.share_presence ? p.checks : 0).append('\t')
				.append(cfg.share_presence ? p.onlineSeconds : 0L).append('\t')
				.append(cfg.share_presence ? p.lastSeen : 0L).append('\t')
				.append(cfg.share_presence ? p.messages : 0).append('\t')
				.append(cfg.share_notes ? clean(p.note) : "");
			sb.append('\n');
		}

		String code = PREFIX + encode(sb.toString());
		remember(new EvoConfig.Share(deviceId(), deviceName(), "out", Math.min(n, list.size())));
		return code;
	}

	/** Принять код от другого игрока и слить с базой. */
	public static Result importCode(String raw) {
		String code = raw == null ? "" : raw.trim();
		if (code.isEmpty()) return new Result(false, "Пустой код", 0, 0, 0);
		int at = code.indexOf(PREFIX);
		if (at >= 0) code = code.substring(at + PREFIX.length());
		code = code.replaceAll("\\s+", "");
		String text;
		try {
			text = decode(code);
		} catch (Throwable t) {
			return new Result(false, "Код не читается (обрезан или с ошибкой)", 0, 0, 0);
		}

		String[] lines = text.split("\n");
		if (lines.length == 0 || !lines[0].startsWith("EVO1")) {
			return new Result(false, "Это не код EvoHelper", 0, 0, 0);
		}

		String[] head = lines[0].split("\t", -1);
		String devId = head.length > 1 ? head[1] : "?";
		String devName = head.length > 2 && !head[2].isBlank() ? head[2] : ("устройство-" + devId);
		int added = 0;
		int updated = 0;
		int skipped = 0;

		for (int i = 1; i < lines.length; i++) {
			String line = lines[i];
			if (line.isBlank()) continue;
			String[] f = line.split("\t", -1);
			if (f.length < 7) {
				skipped++;
				continue;
			}
			String nick = f[0].trim();
			if (nick.isEmpty()) {
				skipped++;
				continue;
			}
			String clan = f[1].trim();
			int level = num(f[2], 1);
			int kills = num(f[3], 0);
			int deaths = num(f[4], 0);
			int money = num(f[5], 0);
			boolean verified = "1".equals(f[6].trim());
			int checks = f.length > 7 ? num(f[7], 0) : 0;
			long online = f.length > 8 ? lng(f[8]) : 0L;
			long lastSeen = f.length > 9 ? lng(f[9]) : 0L;
			int messages = f.length > 10 ? num(f[10], 0) : 0;
			String note = f.length > 11 ? f[11] : "";

			ClanPlayer p = ClanBase.get(nick);
			boolean isNew = p == null;
			if (isNew) p = ClanBase.see(nick, "", 1, "обмен");
			if (p == null) {
				skipped++;
				continue;
			}

			boolean changed = false;
			if (!clan.isBlank() && (p.clan == null || p.clan.isBlank())) {
				p.clan = clan;
				changed = true;
			} else if (!clan.isBlank() && !p.clan.equalsIgnoreCase(clan) && verified && !p.verified) {
				p.clan = clan;
				changed = true;
			}
			if (level > p.level) {
				p.level = level;
				changed = true;
			}
			if (kills > p.kills) {
				p.kills = kills;
				changed = true;
			}
			if (deaths > p.deaths) {
				p.deaths = deaths;
				changed = true;
			}
			if (money > p.money) {
				p.money = money;
				changed = true;
			}
			if (verified && !p.verified) {
				p.verified = true;
				changed = true;
			}
			if (checks > p.checks) {
				p.checks = checks;
				changed = true;
			}
			if (online > p.onlineSeconds) {
				p.onlineSeconds = online;
				changed = true;
			}
			if (lastSeen > p.lastSeen) {
				p.lastSeen = lastSeen;
				changed = true;
			}
			if (messages > p.messages) {
				p.messages = messages;
				changed = true;
			}
			if (!note.isBlank() && (p.note == null || p.note.isBlank())) {
				p.note = note;
				changed = true;
			}
			if (isNew) {
				added++;
			} else if (changed) {
				updated++;
			} else {
				skipped++;
			}
		}

		ClanBase.requestSave();
		remember(new EvoConfig.Share(devId, devName, "in", added + updated));
		String msg = "Принято от " + devName + ": новых " + added + ", обновлено " + updated
			+ (skipped > 0 ? ", без изменений " + skipped : "");
		return new Result(true, msg, added, updated, skipped);
	}

	private static void remember(EvoConfig.Share share) {
		EvoConfig cfg = EvoConfig.get();
		if (cfg.shares == null) cfg.shares = new ArrayList<>();
		cfg.shares.add(0, share);
		while (cfg.shares.size() > 20) cfg.shares.remove(cfg.shares.size() - 1);
		EvoConfig.save();
	}

	private static int num(String s, int fallback) {
		try {
			return Integer.parseInt(s.trim());
		} catch (Exception e) {
			return fallback;
		}
	}

	private static long lng(String s) {
		try {
			return Long.parseLong(s.trim());
		} catch (Exception e) {
			return 0L;
		}
	}

	/** Табуляции и переводы строк внутри значения ломают формат — вычищаем. */
	private static String clean(String s) {
		if (s == null) return "";
		return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
	}

	private static String encode(String text) {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
				gz.write(text.getBytes(StandardCharsets.UTF_8));
			}
			return Base64.getEncoder().encodeToString(out.toByteArray());
		} catch (Exception e) {
			return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
		}
	}

	private static String decode(String code) throws Exception {
		byte[] raw = Base64.getDecoder().decode(code);
		try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(raw))) {
			return new String(gz.readAllBytes(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			return new String(raw, StandardCharsets.UTF_8);
		}
	}
}
