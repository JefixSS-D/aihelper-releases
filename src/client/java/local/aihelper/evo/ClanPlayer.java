package local.aihelper.evo;

/** Один игрок в базе EvoChat: ник, клан, уровень и данные из меню /statistics. */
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
}
