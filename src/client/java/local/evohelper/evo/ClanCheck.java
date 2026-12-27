package local.evohelper.evo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * Читает меню /statistics: собирает название и лор всех слотов и ищет там
 * «Никнейм / Клан / Уровень / Убийства / Смерти / Money / Отыграно». После чтения меню закрывается.
 */
public final class ClanCheck {
	public record Found(String nick, String clan, int level, int kills, int deaths, int money, int hours, String raw) {
	}

	private static String pendingNick = "";
	private static long deadline;
	private static long openedAt;
	private static AbstractContainerMenu opened;

	private ClanCheck() {
	}

	public static void request(String nick, int timeoutSec) {
		pendingNick = nick == null ? "" : nick;
		deadline = System.currentTimeMillis() + Math.max(2, timeoutSec) * 1000L;
		opened = null;
		openedAt = 0L;
	}

	public static void cancel() {
		pendingNick = "";
		opened = null;
		openedAt = 0L;
	}

	public static boolean waiting() {
		return !pendingNick.isEmpty();
	}

	public static String pendingNick() {
		return pendingNick;
	}

	/** Клиентский тик: ждёт меню, читает его и отдаёт результат в {@link ClanChecker}. */
	public static void tick() {
		if (pendingNick.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			cancel();
			return;
		}
		AbstractContainerMenu menu = player.containerMenu;
		long now = System.currentTimeMillis();
		if (menu == null || menu == player.inventoryMenu) {
			if (now > deadline) {
				String nick = pendingNick;
				cancel();
				ClanChecker.onStats(nick, null);
			}
			return;
		}
		if (opened != menu) {
			opened = menu;
			openedAt = now;
			return;
		}
		if (now - openedAt < 180L) return;

		Found found;
		try {
			found = read(menu, pendingNick);
		} catch (Throwable t) {
			found = null;
		}
		String nick = pendingNick;
		cancel();
		try {
			player.closeContainer();
		} catch (Throwable ignored) {
		}
		ClanChecker.onStats(nick, found);
	}

	public static Found read(AbstractContainerMenu menu, String expectedNick) {
		StringBuilder all = new StringBuilder();
		List<String> titles = new ArrayList<>();
		for (Slot slot : menu.slots) {
			ItemStack stack = slot.getItem();
			if (stack == null || stack.isEmpty()) continue;
			String name = ClanParser.strip(textOf(stack.getHoverName()));
			if (!name.isEmpty()) titles.add(name);
			all.append(name).append('\n');
			if (stack.has(DataComponents.LORE)) {
				ItemLore lore = stack.get(DataComponents.LORE);
				if (lore != null) {
					for (Component line : lore.lines()) {
						all.append(ClanParser.strip(textOf(line))).append('\n');
					}
				}
			}
		}
		String text = all.toString();
		String nick = ClanParser.field(text, "Никнейм", "Ник", "Игрок", "Player", "Nickname");
		if (nick.isBlank()) {
			for (String title : titles) {
				if (title.matches("[A-Za-z0-9_]{3,16}")) {
					nick = title;
					break;
				}
			}
		}
		if (nick.isBlank()) nick = expectedNick;
		String clan = ClanParser.field(text, "Клан", "Клан/Группировка", "Группировка", "Clan", "Guild");
		int level = ClanParser.intField(text, "Уровень", "Ур.", "Level");
		int kills = ClanParser.intField(text, "Убийства", "Kills");
		int deaths = ClanParser.intField(text, "Смерти", "Deaths");
		int money = ClanParser.intField(text, "Money", "Деньги", "Баланс");
		int hours = ClanParser.intField(text, "Отыграно на сервере", "Отыграно", "Playtime");
		return new Found(nick, clan, level, kills, deaths, money, hours, text);
	}

	private static String textOf(Component component) {
		return component == null ? "" : component.getString();
	}
}
