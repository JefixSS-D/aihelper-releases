package local.evohelper.evo;

/** Один игрок в базе EvoChat: ник, клан, уровень, данные /statistics и статистика присутствия. */
public final class ClanPlayer {
	public String nick = "";
	public String clan = "";
	public int level;
	public int kills;
	public int deaths;
	public int money;
	public int hours;
	public String source = "чат";
	public long updatedAt;
	/** Клан подтверждён меню статистики. */
	public boolean verified;
	public boolean online;
	/** Заметка из редактора. */
	public String note = "";

	/** Присутствие: первый/последний раз в сети, суммарно секунд. */
	public long firstSeen;
	public long lastSeen;
	public long onlineSeconds;
	/** Сколько раз проверяли и когда последний раз. */
	public int checks;
	public long lastCheck;
	/** Секунды присутствия по часам суток (0..23). */
	public long[] hourSeconds = new long[24];
	/** Сообщений в чате (тоже доказывает, что был в сети). */
	public int messages;
	public long lastChat;
	/** Чем последний раз подтвердилось присутствие: таб / чат / проверка. */
	public String seenBy = "";

	public ClanPlayer() {
	}

	public ClanPlayer(String nick, String clan, int level) {
		this.nick = nick;
		this.clan = clan == null ? "" : clan;
		this.level = level;
		this.updatedAt = System.currentTimeMillis();
	}

	public boolean hasClan() {
		return this.clan != null && !this.clan.isBlank() && !this.clan.equals("-");
	}

	public String clanOrDash() {
		return this.hasClan() ? this.clan : "—";
	}

	/** Добавить секунды присутствия в общий счётчик и в бакет текущего часа. */
	public void addOnline(int seconds, int hour) {
		if (seconds <= 0) return;
		long now = System.currentTimeMillis();
		if (this.firstSeen == 0L) this.firstSeen = now;
		this.lastSeen = now;
		this.onlineSeconds += seconds;
		if (this.hourSeconds == null) this.hourSeconds = new long[24];
		if (hour >= 0 && hour < 24) this.hourSeconds[hour] += seconds;
	}

	/** Игрок написал в чат — значит был в сети. */
	public void markChat() {
		long now = System.currentTimeMillis();
		this.messages++;
		this.lastChat = now;
		this.lastSeen = now;
		this.seenBy = "чат";
		if (this.firstSeen == 0L) this.firstSeen = now;
	}

	/** Отметка о проверке через /statistics. */
	public void markCheck(boolean answered) {
		this.checks++;
		this.lastCheck = System.currentTimeMillis();
		if (answered) {
			this.seenBy = "проверка";
			this.lastSeen = this.lastCheck;
			if (this.firstSeen == 0L) this.firstSeen = this.lastCheck;
		}
	}

	public long[] hours() {
		if (this.hourSeconds == null) this.hourSeconds = new long[24];
		return this.hourSeconds;
	}

	/** Суммарно часов в сети, дробное. */
	public double onlineHours() {
		return this.onlineSeconds / 3600.0;
	}

	/** Топ-3 часа суток по активности: "19-20, 21-22". */
	public String bestHours() {
		long[] h = this.hours();
		int[] idx = new int[]{-1, -1, -1};
		for (int round = 0; round < 3; round++) {
			long best = 0L;
			int at = -1;
			for (int i = 0; i < 24; i++) {
				boolean used = false;
				for (int j = 0; j < round; j++) if (idx[j] == i) used = true;
				if (!used && h[i] > best) {
					best = h[i];
					at = i;
				}
			}
			idx[round] = at;
			if (at < 0) break;
		}
		StringBuilder sb = new StringBuilder();
		for (int i : idx) {
			if (i < 0) continue;
			if (sb.length() > 0) sb.append(", ");
			sb.append(String.format("%02d:00", i));
		}
		return sb.length() == 0 ? "нет данных" : sb.toString();
	}

	/** "3 ч 12 мин", "48 мин", "—". */
	public String onlineText() {
		long mins = this.onlineSeconds / 60L;
		if (mins <= 0L) return "—";
		if (mins < 60L) return mins + " мин";
		return (mins / 60L) + " ч " + (mins % 60L) + " мин";
	}

	/** Источник данных о присутствии для интерфейса. */
	public String seenByText() {
		if (this.online) return "в табе";
		if (this.seenBy == null || this.seenBy.isBlank()) return "нет данных";
		return this.seenBy;
	}

	public String lastSeenText() {
		if (this.lastSeen <= 0L) return "не видели";
		long d = System.currentTimeMillis() - this.lastSeen;
		if (d < 60_000L) return "сейчас";
		if (d < 3_600_000L) return (d / 60_000L) + " мин назад";
		if (d < 86_400_000L) return (d / 3_600_000L) + " ч назад";
		return (d / 86_400_000L) + " дн назад";
	}
}
