package local.evohelper.check;

import local.evohelper.EvoHelperClient;
import local.evohelper.chat.ChatParser;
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
 * Читает меню, которое сервер открывает на /statistics <ник>, и достаёт оттуда ник, клан и уровень.
 *
 * Как это работает: команда отправляется из {@link OnlineChecker}, сервер открывает контейнер,
 * мод ждёт, пока в слотах появятся предметы, собирает названия и лор всех слотов и ищет в тексте
 * строки «Никнейм: ...», «Клан: ...», «Уровень: ...». После чтения меню закрывается автоматически.
 */
public final class StatisticsReader {
	/** Что удалось вытащить из меню. */
	public record Found(String nick, String clan, int level, String raw) {}

	private static String pendingNick = "";
	private static long deadline;
	private static long openedAt;
	private static AbstractContainerMenu opened;
	private static boolean silent;

	private StatisticsReader() {}

	/** Запрос на чтение следующего меню статистики. */
	public static void request(String nick, int timeoutSec) {
		pendingNick = nick == null ? "" : nick;
		deadline = System.currentTimeMillis() + Math.max(2, timeoutSec) * 1000L;
		opened = null;
		openedAt = 0;
		silent = false;
	}

	/** Отменить ожидание (паник-мод, выход с сервера). */
	public static void cancel() {
		pendingNick = "";
		opened = null;
		openedAt = 0;
	}

	public static boolean waiting() {
		return !pendingNick.isEmpty();
	}

	public static String pendingNick() {
		return pendingNick;
	}

	/** Вызывается каждый клиентский тик. */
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

		// Меню ещё не открылось.
		if (menu == null || menu == player.inventoryMenu) {
			if (now > deadline) {
				String nick = pendingNick;
				cancel();
				OnlineChecker.onStats(nick, null);
			}
			return;
		}

		// Меню открылось — ждём пару тиков, чтобы сервер прислал содержимое.
		if (opened != menu) {
			opened = menu;
			openedAt = now;
			return;
		}
		if (now - openedAt < 180) return;

		Found found;
		try {
			found = read(menu, pendingNick);
		} catch (Throwable t) {
			EvoHelperClient.LOG.warn("Не удалось прочитать меню статистики", t);
			found = null;
		}
		String nick = pendingNick;
		cancel();
		try {
			player.closeContainer();
		} catch (Throwable ignored) {
			// на всякий случай: если сервер сам закрыл меню
		}
		OnlineChecker.onStats(nick, found);
	}

	/** Собирает весь текст слотов и разбирает поля. */
	public static Found read(AbstractContainerMenu menu, String expectedNick) {
		StringBuilder all = new StringBuilder();
		List<String> titles = new ArrayList<>();
		for (Slot slot : menu.slots) {
			ItemStack stack = slot.getItem();
			if (stack == null || stack.isEmpty()) continue;
			String name = ChatParser.strip(textOf(stack.getHoverName()));
			if (!name.isEmpty()) titles.add(name);
			all.append(name).append('\n');
			if (stack.has(DataComponents.LORE)) {
				ItemLore lore = stack.get(DataComponents.LORE);
				if (lore != null) {
					for (Component line : lore.lines()) all.append(ChatParser.strip(textOf(line))).append('\n');
				}
			}
		}
		String text = all.toString();
		String nick = ChatParser.field(text, "Никнейм", "Ник", "Игрок", "Player", "Nickname");
		if (nick.isBlank()) {
			// в некоторых меню ник — просто название предмета с головой игрока
			for (String title : titles) {
				if (title.matches("[A-Za-z0-9_]{3,16}")) {
					nick = title;
					break;
				}
			}
		}
		if (nick.isBlank()) nick = expectedNick;
		String clan = ChatParser.field(text, "Клан", "Клан/Группировка", "Группировка", "Clan", "Guild");
		int level = ChatParser.intField(text, "Уровень", "Ур.", "Level");
		int kills = ChatParser.intField(text, "Убийства", "Kills");
		int deaths = ChatParser.intField(text, "Смерти", "Deaths");
		int money = ChatParser.intField(text, "Money", "Деньги", "Баланс");
		int hours = ChatParser.intField(text, "Отыграно на сервере", "Отыграно", "Playtime");
		EvoHelperClient.LOG.debug("Статистика {}: clan={} level={} kills={} deaths={} money={} hours={}",
			nick, clan, level, kills, deaths, money, hours);
		return new Found(nick, clan, level, text);
	}

	private static String textOf(Component component) {
		return component == null ? "" : component.getString();
	}
}
