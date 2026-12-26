package local.evohelper.data;

/** Один игрок в базе мода: ник, клан, уровень и то, что удалось вытащить из /statistics. */
public final class PlayerData {
	public String nick = "";
	public String clan = "";
	public int level;
	public int kills;
	public int deaths;
	public int money;
	public int hours;
	public String lastSeen = "";
	public String source = "чат";
	/** Когда последний раз обновляли запись (мс). */
	public long updatedAt;
	/** Подтверждён ли клан через /statistics. */
	public boolean verified;
	public boolean online;

	public PlayerData() {}

	public PlayerData(String nick, String clan, int level) {
		this.nick = nick;
		this.clan = clan == null ? "" : clan;
		this.level = level;
		this.updatedAt = System.currentTimeMillis();
	}

	public boolean hasClan() {
		return clan != null && !clan.isBlank() && !clan.equals("-");
	}

	public String clanOrDash() {
		return hasClan() ? clan : "—";
	}

	@Override
	public String toString() {
		return nick + (hasClan() ? " [" + clan + "]" : "") + (level > 0 ? " ур." + level : "");
	}
}
