package local.evohelper.evo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Разбор строк чата: ник, клан в скобках, уровень в скобках и текст сообщения. */
public final class ClanParser {
	public record Line(String raw, String nick, String clan, int level, String text) {
		public boolean hasClan() {
			return this.clan != null && !this.clan.isBlank();
		}
	}

	private static List<Pattern> cache;
	private static String cacheKey = "";

	private ClanParser() {
	}

	public static String strip(String s) {
		if (s == null) return "";
		return s.replaceAll("(?i)§[0-9a-fk-o0-9r]", "").replace('\u00A0', ' ').trim();
	}

	private static List<Pattern> patterns() {
		List<String> raw = EvoConfig.get().chat_regexes;
		String key = String.join("\u0000", raw);
		if (cache != null && key.equals(cacheKey)) return cache;
		List<Pattern> out = new ArrayList<>();
		for (String r : raw) {
			try {
				out.add(Pattern.compile(r));
			} catch (PatternSyntaxException ignored) {
			}
		}
		cache = out;
		cacheKey = key;
		return out;
	}

	public static Line parse(String message) {
		String raw = strip(message);
		if (raw.isEmpty()) return null;
		for (Pattern p : patterns()) {
			Matcher m = p.matcher(raw);
			if (!m.find()) continue;
			String nick;
			String text;
			try {
				nick = m.group("nick");
				text = m.group("text");
			} catch (IllegalArgumentException e) {
				continue;
			}
			if (nick == null || nick.length() < 2) continue;
			return new Line(raw, nick, clanOf(raw, nick), levelOf(raw, nick), text == null ? "" : text.trim());
		}
		return null;
	}

	private static String clanOf(String raw, String nick) {
		int at = raw.indexOf(nick);
		String around = at >= 0
			? raw.substring(Math.max(0, at - 24), Math.min(raw.length(), at + nick.length() + 24))
			: raw;
		Matcher m = Pattern.compile("\\[([^\\]]{1,20})\\]").matcher(around);
		while (m.find()) {
			String inside = m.group(1).trim();
			if (inside.isEmpty() || inside.matches("\\d{1,3}")) continue;
			if (inside.matches("[A-Za-zА-Яа-я0-9_]{1,16}")) return inside;
		}
		return "";
	}

	private static int levelOf(String raw, String nick) {
		int at = raw.indexOf(nick);
		String around = at >= 0
			? raw.substring(Math.max(0, at - 24), Math.min(raw.length(), at + nick.length() + 32))
			: raw;
		Matcher m = Pattern.compile("\\[(\\d{1,4})\\]").matcher(around);
		int level = 0;
		while (m.find()) {
			int v = Integer.parseInt(m.group(1));
			if (v > 0 && v < 5000) level = v;
		}
		return level;
	}

	public static String field(String text, String... names) {
		if (text == null || text.isEmpty()) return "";
		for (String name : names) {
			Matcher m = Pattern.compile("(?iu)" + Pattern.quote(name) + "\\s*[:：]\\s*([^\\n|,;]{1,40})").matcher(text);
			if (m.find()) return m.group(1).trim();
		}
		return "";
	}

	public static int intField(String text, String... names) {
		String value = field(text, names);
		if (value.isEmpty()) return 0;
		Matcher m = Pattern.compile("(\\d{1,9})").matcher(value.replace(" ", ""));
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	public static String key(String nick) {
		return nick == null ? "" : nick.toLowerCase(Locale.ROOT);
	}
}
