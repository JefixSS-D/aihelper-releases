package local.evohelper.chat;

import local.evohelper.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Разбор строк чата: ник, клан в скобках, уровень в скобках и текст сообщения. */
public final class ChatParser {
	/** Разобранная строка чата. clan/level = пусто/0, если в строке их нет. */
	public record Line(String raw, String nick, String clan, int level, String text) {
		public boolean hasClan() {
			return clan != null && !clan.isBlank();
		}
	}

	private static List<Pattern> cache;
	private static String cacheKey = "";

	private ChatParser() {}

	/** Убирает §-коды и лишние пробелы. */
	public static String strip(String s) {
		if (s == null) return "";
		String out = s.replaceAll("(?i)§[0-9a-fk-o0-9r]", "");
		return out.replace('\u00A0', ' ').trim();
	}

	private static List<Pattern> patterns() {
		List<String> raw = Config.get().chat_regexes;
		String key = String.join("\u0000", raw);
		if (cache != null && key.equals(cacheKey)) return cache;
		List<Pattern> out = new ArrayList<>();
		for (String r : raw) {
			try {
				out.add(Pattern.compile(r));
			} catch (PatternSyntaxException e) {
				// битую регулярку просто пропускаем, остальные продолжают работать
			}
		}
		cache = out;
		cacheKey = key;
		return out;
	}

	/** Главный разбор: возвращает null, если строка не похожа на сообщение игрока. */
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
				continue; // в регулярке нет нужных групп
			}
			if (nick == null || nick.length() < 2) continue;
			String clan = clanOf(raw, nick);
			int level = levelOf(raw, nick);
			return new Line(raw, nick, clan, level, text == null ? "" : text.trim());
		}
		return null;
	}

	/** Клан — первая скобка [Клан] (не число) рядом с ником. */
	private static String clanOf(String raw, String nick) {
		int at = raw.indexOf(nick);
		String around = at >= 0 ? raw.substring(Math.max(0, at - 24), Math.min(raw.length(), at + nick.length() + 24)) : raw;
		Matcher m = Pattern.compile("\\[([^\\]]{1,20})\\]").matcher(around);
		while (m.find()) {
			String inside = m.group(1).trim();
			if (inside.isEmpty()) continue;
			if (inside.matches("\\d{1,3}")) continue;              // [123] — это уровень
			if (inside.matches("(?i)(admin|moder|helper|staff|vip|premium|youtuber|dev|owner|curator)")) return inside;
			if (inside.matches("[A-Za-zА-Яа-я0-9_]{1,16}")) return inside;
		}
		return "";
	}

	/** Уровень — скобка с числом [123]. */
	private static int levelOf(String raw, String nick) {
		int at = raw.indexOf(nick);
		String around = at >= 0 ? raw.substring(Math.max(0, at - 24), Math.min(raw.length(), at + nick.length() + 32)) : raw;
		Matcher m = Pattern.compile("\\[(\\d{1,4})\\]").matcher(around);
		int level = 0;
		while (m.find()) {
			int v = Integer.parseInt(m.group(1));
			if (v > 0 && v < 5000) level = v;
		}
		return level;
	}

	/** Значение поля из текста меню: «Клан: last» -> «last». */
	public static String field(String text, String... names) {
		if (text == null || text.isEmpty()) return "";
		for (String name : names) {
			Matcher m = Pattern.compile("(?iu)" + Pattern.quote(name) + "\\s*[:：]\\s*([^\\n|,;]{1,40})").matcher(text);
			if (m.find()) return m.group(1).trim();
		}
		return "";
	}

	/** Число из поля: «Уровень: 194» -> 194 (0, если не нашлось). */
	public static int intField(String text, String... names) {
		String value = field(text, names);
		if (value.isEmpty()) return 0;
		Matcher m = Pattern.compile("(\\d{1,9})").matcher(value.replace(" ", ""));
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** Нормализованный ник для сравнения (без регистра). */
	public static String key(String nick) {
		return nick == null ? "" : nick.toLowerCase(Locale.ROOT);
	}
}
