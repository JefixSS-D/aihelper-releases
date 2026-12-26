package local.evohelper;

import com.mojang.blaze3d.platform.InputConstants;
import local.evohelper.chat.ChatListener;
import local.evohelper.check.OnlineChecker;
import local.evohelper.clan.Clans;
import local.evohelper.data.DataManager;
import local.evohelper.data.PlayerData;
import local.evohelper.timer.Timers;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Единственное меню мода — оболочка в стиле AiHelper: тёмная панель, сайдбар с вкладками,
 * карточки и свой ввод. Внутри — кланы, игроки, проверка через /statistics, подсветка,
 * таймеры, ИИ и настройки (вместо десятка отдельных экранов вроде ClanListScreen).
 */
public final class EvoScreen extends Screen {
	private static final int WHITE = 0xFFE6E6E6;
	private static final int GREY = 0xFF9A9A9A;
	private static final int DIM = 0xFF5F5F5F;
	private static final int GREEN = 0xFF55D47C;
	private static final int RED = 0xFFF0666A;
	private static final int YELLOW = 0xFFE0C040;
	private static final int PANEL = 0xF5141414;
	private static final int SIDE = 0xFF0E0E0E;
	private static final int CARD = 0xFF1B1B1B;
	private static final int CARD_HOVER = 0xFF232323;
	private static final int BORDER = 0xFF2A2A2A;
	private static final int SIDEBAR = 92;
	private static final int HEADER = 30;
	private static final int ROW = 17;

	private enum Tab {
		OVERVIEW("Обзор"), CLANS("Кланы"), PLAYERS("Игроки"), CHECK("Проверка"),
		HIGHLIGHT("Подсветка"), TIMERS("Таймеры"), AI("ИИ"), SETTINGS("Настройки");

		final String title;

		Tab(String title) {
			this.title = title;
		}
	}

	private record Hit(int x, int y, int w, int h, Runnable action) {}

	private final Font fnt = Minecraft.getInstance().font;
	private final List<Hit> hits = new ArrayList<>();
	private static Tab tab = Tab.OVERVIEW;

	private int px, py, pw, ph;
	private int vx, vy, vw, vh;
	private final float[] scroll = new float[Tab.values().length];
	private final float[] target = new float[Tab.values().length];
	private float indicator = -1;
	private int contentHeight;
	private boolean dragging;
	private boolean stick;

	private String flash = "";
	private int flashColor = GREEN;
	private long flashUntil;

	/** Переназначение клавиши: ждём следующее нажатие. */
	private KeyMapping binding;
	private boolean confirmClear;
	private String aiDraft = "";
	private String searchText = "";

	private EditBox search;
	private EditBox apiKey;
	private EditBox apiBase;
	private EditBox apiModel;
	private EditBox ask;
	private EditBox statsCmd;
	private EditBox ignoreNicks;
	private EditBox chatRegex;
	private EditBox timerName;
	private EditBox repoBox;

	public EvoScreen() {
		super(Component.literal("EvoHelper"));
	}

	// ------------------------------------------------------------------ init

	@Override
	protected void init() {
		pw = Math.min(this.width - 12, 486);
		ph = Math.min(this.height - 12, 302);
		px = (this.width - pw) / 2;
		py = (this.height - ph) / 2;
		vx = px + SIDEBAR + 8;
		vy = py + HEADER + 4;
		vw = pw - SIDEBAR - 22;
		vh = ph - HEADER - 22;
		Config cfg = Config.get();

		search = box("поиск по нику или клану", 32, searchText, v -> {
			searchText = v;
			stick = false;
			target[Tab.PLAYERS.ordinal()] = 0;
		});
		apiKey = box("API-ключ (вставьте сюда)", 400, cfg.api_key, v -> cfg.api_key = v.trim());
		apiBase = box("адрес API без /chat/completions", 300, cfg.base_url, v -> cfg.base_url = v.trim());
		apiModel = box("модель", 120, cfg.model, v -> cfg.model = v.trim());
		ask = box("вопрос к ИИ, Enter — отправить", 2000, aiDraft, v -> aiDraft = v);
		statsCmd = box("statistics {nick}", 120, cfg.stats_command, v -> {
			if (v.contains("{nick}")) cfg.stats_command = v.trim();
		});
		ignoreNicks = box("Ник1, Ник2", 500, String.join(", ", cfg.ignore_nicks), v ->
			cfg.ignore_nicks = new ArrayList<>(java.util.Arrays.stream(v.split(","))
				.map(String::trim).filter(x -> !x.isEmpty()).toList()));
		chatRegex = box("регулярка: группы (?<nick>…) и (?<text>…)", 500,
			cfg.chat_regexes.isEmpty() ? "" : cfg.chat_regexes.get(0), v -> {
				if (cfg.chat_regexes.isEmpty()) cfg.chat_regexes.add(v);
				else cfg.chat_regexes.set(0, v);
			});
		timerName = box("название таймера", 32, "", v -> { });
		repoBox = box("JefixSS-D/EvoHelper", 80, cfg.update_repo, v -> {
			if (!v.isBlank()) cfg.update_repo = v.trim();
		});
	}

	private EditBox box(String hint, int max, String value, Consumer<String> onChange) {
		EditBox b = new EditBox(fnt, 0, 0, 100, 10, Component.literal(hint));
		b.setMaxLength(max);
		b.setBordered(false);
		b.setHint(Component.literal(hint));
		b.setValue(value == null ? "" : value);
		b.setResponder(onChange);
		b.visible = false;
		return this.addRenderableWidget(b);
	}

	@Override
	public void removed() {
		Config.save();
		super.removed();
	}

	private void setTab(Tab t) {
		tab = t;
		binding = null;
		confirmClear = false;
		this.setFocused(null);
	}

	// ------------------------------------------------------------------ render

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		hits.clear();
		mxGlobal = mx;
		myGlobal = my;
		Config cfg = Config.get();
		int i = tab.ordinal();

		rounded(g, px - 1, py - 1, pw + 2, ph + 2, BORDER);
		rounded(g, px, py, pw, ph, PANEL);
		g.fill(px + 1, py + 1, px + SIDEBAR, py + ph - 1, SIDE);
		g.fill(px + SIDEBAR, py + 1, px + SIDEBAR + 1, py + ph - 1, BORDER);

		text(g, "✦ EvoHelper", px + 10, py + 11, cfg.panic ? RED : WHITE);

		float wanted = py + HEADER + 4 + tab.ordinal() * ROW;
		indicator = indicator < 0 ? wanted : indicator + (wanted - indicator) * Math.min(1f, delta * 0.7f);
		rounded(g, px + 6, Math.round(indicator), SIDEBAR - 12, 16, 0xFF1F2B3A);
		g.fill(px + 6, Math.round(indicator) + 3, px + 8, Math.round(indicator) + 13, 0xFF4DA3FF);

		int ty = py + HEADER + 4;
		for (Tab t : Tab.values()) {
			boolean on = t == tab;
			if (!on && over(mx, my, px + 6, ty, SIDEBAR - 12, 16)) rounded(g, px + 6, ty, SIDEBAR - 12, 16, CARD);
			text(g, t.title, px + 14, ty + 4, on ? 0xFFCFE6FF : GREY);
			if (t == Tab.CHECK && OnlineChecker.running()) rounded(g, px + SIDEBAR - 15, ty + 5, 6, 6, YELLOW);
			hits.add(new Hit(px + 6, ty, SIDEBAR - 12, 16, () -> setTab(t)));
			ty += ROW;
		}

		text(g, cfg.panic ? "● паник" : cfg.enabled ? "● работает" : "● выключен",
			px + 10, py + ph - 16, cfg.panic ? RED : cfg.enabled ? GREEN : DIM);

		text(g, tab.title, vx, py + 11, WHITE);
		g.fill(px + SIDEBAR + 1, py + HEADER - 1, px + pw - 1, py + HEADER, BORDER);
		g.fill(px + SIDEBAR + 1, py + HEADER - 1, px + SIDEBAR + 70, py + HEADER, 0xFF4DA3FF);
		button(g, "×", px + pw - 22, py + 7, 15, 15, mx, my, false, this::onClose);

		// плавная прокрутка вкладки
		float max = Math.max(0, contentHeight - vh);
		if (stick) target[i] = max;
		target[i] = Math.max(0, Math.min(max, target[i]));
		scroll[i] += (target[i] - scroll[i]) * Math.min(1f, delta * 0.6f);
		if (Math.abs(target[i] - scroll[i]) < 0.6f) scroll[i] = target[i];

		for (EditBox b : List.of(search, apiKey, apiBase, apiModel, ask, statsCmd, ignoreNicks, chatRegex, timerName, repoBox)) {
			b.visible = false;
		}

		g.enableScissor(vx, vy, vx + vw + 10, vy + vh);
		int top = vy - Math.round(scroll[i]);
		int mouseY = my >= vy && my < vy + vh ? my : -1000;
		contentHeight = switch (tab) {
			case OVERVIEW -> drawOverview(g, top, mx, mouseY);
			case CLANS -> drawClans(g, top, mx, mouseY);
			case PLAYERS -> drawPlayers(g, top, mx, mouseY);
			case CHECK -> drawCheck(g, top, mx, mouseY);
			case HIGHLIGHT -> drawHighlight(g, top, mx, mouseY);
			case TIMERS -> drawTimers(g, top, mx, mouseY);
			case AI -> drawAi(g, top, mx, mouseY);
			case SETTINGS -> drawSettings(g, top, mx, mouseY);
		} - top;
		super.extractRenderState(g, mx, my, delta);
		g.disableScissor();

		if (contentHeight > vh) {
			int sx = px + pw - 8;
			int thumb = Math.max(16, vh * vh / contentHeight);
			int off = Math.round((vh - thumb) * Math.min(1f, scroll[i] / Math.max(1, contentHeight - vh)));
			g.fill(sx, vy, sx + 3, vy + vh, CARD);
			g.fill(sx, vy + off, sx + 3, vy + off + thumb, dragging ? 0xFF4DA3FF : DIM);
		}

		if (!flash.isEmpty() && System.currentTimeMillis() < flashUntil) {
			text(g, fnt.plainSubstrByWidth(flash, vw), vx, py + ph - 12, flashColor);
		}
	}

	// ------------------------------------------------------------------ вкладка «Обзор»

	private int drawOverview(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		y = header(g, "Состояние", y);
		y = toggle(g, "Мод включён", y, cfg.enabled, () -> {
			cfg.enabled = !cfg.enabled;
			Config.save();
		});
		y = toggle(g, "Паник-мод (выключает всё сразу)", y, cfg.panic, Panic::toggle);
		y = row(g, "Игроков в базе", String.valueOf(DataManager.size()), y);
		y = row(g, "Кланов", String.valueOf(DataManager.clans().size()), y);
		y = row(g, "Разобрано строк чата", ChatListener.parsed() + " из " + ChatListener.lines(), y);
		y = row(g, "Проверка", OnlineChecker.status(), y);
		y += 6;

		y = header(g, "Клавиши", y);
		y = keyRow(g, "Меню", Keys.open, y, mx, my);
		y = keyRow(g, "Паник-мод", Keys.panic, y, mx, my);
		y = keyRow(g, "Проверить клан/онлайн", Keys.check, y, mx, my);
		y = keyRow(g, "HUD вкл/выкл", Keys.hud, y, mx, my);
		y += 6;

		y = header(g, "Обновление", y);
		y = row(g, "Установлено", Updater.currentVersion(), y);
		y = row(g, "Последний релиз", Updater.latest.isBlank() ? "—" : Updater.latest, y);
		y = paragraph(g, Updater.status, y, GREY);
		y = buttons(g, y, List.of(
			btn("Проверить обновления", Updater::checkAsync),
			btn(Updater.downloading ? "Скачиваю..." : "Скачать и установить", Updater::downloadAsync)
		), mx, my);
		y += 6;

		y = header(g, "База", y);
		y = buttons(g, y, List.of(
			btn("Скопировать кланы", () -> {
				String text = DataManager.exportClans();
				Minecraft.getInstance().keyboardHandler.setClipboard(text);
				flash("Состав кланов скопирован в буфер", GREEN);
			}),
			btn("Открыть конфиг", () -> {
				try {
					var dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("evohelper");
					Util.getPlatform().openUri(dir.toUri().toString());
				} catch (Throwable t) {
					flash("Не удалось открыть папку", RED);
				}
			})
		), mx, my);
		y = buttons(g, y, List.of(
			btn(confirmClear ? "Точно удалить?" : "Очистить базу", () -> {
				if (!confirmClear) {
					confirmClear = true;
					flash("Нажмите ещё раз, чтобы удалить всю базу", YELLOW);
					return;
				}
				confirmClear = false;
				DataManager.clear();
				flash("База очищена", GREEN);
			})
		), mx, my);
		y += 4;
		y = paragraph(g, "Кланы собираются из чата автоматически: мод читает ник и [клан] рядом с ним. "
			+ "Проверка отправляет /statistics <ник>, читает открывшееся меню и сверяет клан с базой. "
			+ "Паник-мод гасит подсветку, HUD и проверки, но меню по клавише остаётся доступным.", y, DIM);
		return y;
	}

	// ------------------------------------------------------------------ вкладка «Кланы»

	private int drawClans(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		Map<String, Integer> clans = DataManager.clans();
		if (clans.isEmpty()) {
			y = paragraph(g, "Кланов пока нет. Игроки появляются здесь, как только в чате будет видно "
				+ "сообщение вида «Ник [Клан]: текст».", y, GREY);
			return y;
		}
		y = header(g, "Кланы (" + clans.size() + ")", y);
		for (Map.Entry<String, Integer> e : clans.entrySet()) {
			String clan = e.getKey();
			boolean selected = clan.equalsIgnoreCase(cfg.selected_clan);
			int color = Clans.chosenColor(clan);
			if (over(mx, my, vx, y, vw, 16) && !selected) rounded(g, vx, y, vw, 16, CARD);
			g.fill(vx + 4, y + 4, vx + 8, y + 12, color);
			text(g, clan, vx + 14, y + 4, selected ? 0xFFCFE6FF : WHITE);
			String right = e.getValue() + " чел.";
			text(g, right, vx + vw - 8 - fnt.width(right), y + 4, GREY);
			clickable(vx, y, vw, 16, () -> {
				cfg.selected_clan = selected ? "" : clan;
				Config.save();
				flash(selected ? "Клан снят с выбора" : "Выбран клан " + clan, GREEN);
			});
			// смена цвета кликом по кубику
			clickable(vx + 2, y + 2, 8, 12, () -> {
				String next = nextColor(color);
				Clans.setColor(clan, next);
				flash("Цвет клана " + clan + ": " + next, GREEN);
			});
			y += ROW;
		}
		y += 4;

		String clan = cfg.selected_clan;
		if (clan == null || clan.isBlank()) {
			y = paragraph(g, "Клакните клан, чтобы выбрать: дальше работают проверка, подсветка и состав.", y, DIM);
			return y;
		}
		List<PlayerData> players = Clans.players(clan);
		y = header(g, "Состав: " + clan + " (" + players.size() + ")", y);
		y = buttons(g, y, List.of(
			btn("Проверить клан", () -> OnlineChecker.start(OnlineChecker.selectedNicks())),
			btn("Скопировать", () -> {
				Minecraft.getInstance().keyboardHandler.setClipboard(Clans.roster(clan));
				flash("Состав скопирован", GREEN);
			}),
			btn("Врагами", () -> {
				for (PlayerData p : players) {
					if (!cfg.isEnemy(p.nick)) cfg.enemies.add(p.nick);
				}
				Config.save();
				flash("Клан " + clan + " добавлен во враги", RED);
			})
		), mx, my);
		y += 2;
		for (PlayerData p : players) {
			y = playerRow(g, p, y, mx, my);
		}
		return y;
	}

	private String nextColor(int current) {
		String hex = Config.toHex(current);
		for (int i = 0; i < Clans.PALETTE.length; i++) {
			if (Clans.PALETTE[i].equalsIgnoreCase(hex)) return Clans.PALETTE[(i + 1) % Clans.PALETTE.length];
		}
		return Clans.PALETTE[0];
	}

	// ------------------------------------------------------------------ вкладка «Игроки»

	private int drawPlayers(GuiGraphicsExtractor g, int y, int mx, int my) {
		List<PlayerData> list = DataManager.search(searchText);
		y = header(g, "Поиск", y);
		y = boxRow(g, search, y);
		y = row(g, "Найдено", String.valueOf(list.size()), y);
		y += 2;
		if (list.isEmpty()) {
			return paragraph(g, "Никого не найдено. Соберите игроков из чата или очистите поиск.", y, GREY);
		}
		int shown = 0;
		for (PlayerData p : list) {
			y = playerRow(g, p, y, mx, my);
			if (++shown >= 200) {
				y = paragraph(g, "…показаны первые 200, уточните поиск", y, DIM);
				break;
			}
		}
		return y;
	}

	private int playerRow(GuiGraphicsExtractor g, PlayerData p, int y, int mx, int my) {
		Config cfg = Config.get();
		boolean hover = over(mx, my, vx, y, vw, 16);
		if (hover) rounded(g, vx, y, vw, 16, CARD_HOVER);
		int color = cfg.colorFor(p.nick, p.clan, 0xFF);
		g.fill(vx + 3, y + 4, vx + 6, y + 12, color);
		text(g, p.nick, vx + 11, y + 4, WHITE);
		String clan = p.hasClan() ? "[" + p.clan + "]" : "";
		text(g, clan, vx + 11 + fnt.width(p.nick) + 5, y + 4, Config.parseHex(cfg.clanColorHex(p.clan), 0xFF4DA3FF));
		String right = (p.level > 0 ? "ур." + p.level + " " : "") + (p.verified ? "✓" : p.online ? "●" : "");
		if (!right.isBlank()) text(g, right, vx + vw - 8 - fnt.width(right), y + 4, p.verified ? GREEN : GREY);
		clickable(vx, y, vw - 66, 16, () -> OnlineChecker.start(List.of(p.nick)));
		button(g, "≠", vx + vw - 62, y + 1, 14, 14, mx, my, false, () -> {
			Clans.toggleEnemy(p.nick);
			flash(cfg.isEnemy(p.nick) ? p.nick + " в врагах" : p.nick + " убран из врагов", cfg.isEnemy(p.nick) ? RED : GREEN);
		});
		button(g, "✓", vx + vw - 46, y + 1, 14, 14, mx, my, false, () -> Clans.toggleFriend(p.nick));
		button(g, "–", vx + vw - 30, y + 1, 14, 14, mx, my, false, () -> {
			DataManager.remove(p.nick);
			flash(p.nick + " удалён из базы", YELLOW);
		});
		return y + ROW;
	}

	// ------------------------------------------------------------------ вкладка «Проверка»

	private int drawCheck(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		y = header(g, "Что делает проверка", y);
		y = paragraph(g, "Мод по очереди отправляет команду статистики для каждого игрока, ждёт меню, "
			+ "читает «Никнейм / Клан / Уровень» и сверяет с базой. Не совпало — запись обновляется, "
			+ "а вы получаете уведомление.", y, GREY);
		y += 4;

		y = header(g, "Команда", y);
		y = boxRow(g, statsCmd, y);
		y = row(g, "Шаблон", "{nick} заменяется на ник игрока", y);
		y += 2;
		y = step(g, "Таймаут меню, сек", String.valueOf(cfg.stats_timeout_sec), y,
			() -> cfg.stats_timeout_sec = Math.max(2, cfg.stats_timeout_sec - 1),
			() -> cfg.stats_timeout_sec = Math.min(30, cfg.stats_timeout_sec + 1));
		y = step(g, "Пауза между запросами, мс", String.valueOf(cfg.check_delay_ms), y,
			() -> cfg.check_delay_ms = Math.max(200, cfg.check_delay_ms - 100),
			() -> cfg.check_delay_ms = Math.min(5000, cfg.check_delay_ms + 100));
		y = toggle(g, "Перепроверять клан по меню", y, cfg.clan_recheck, () -> {
			cfg.clan_recheck = !cfg.clan_recheck;
			Config.save();
		});
		y = toggle(g, "Сообщать о расхождениях", y, cfg.report_mismatch, () -> {
			cfg.report_mismatch = !cfg.report_mismatch;
			Config.save();
		});
		y += 4;

		y = header(g, "Запуск", y);
		y = buttons(g, y, List.of(
			btn("Проверить клан", () -> OnlineChecker.start(OnlineChecker.selectedNicks())),
			btn("Стоп", () -> OnlineChecker.stop("вручную")),
			btn(OnlineChecker.running() ? "идёт..." : "Проверить всех", () -> {
				List<String> nicks = new ArrayList<>();
				for (PlayerData p : DataManager.all()) nicks.add(p.nick);
				OnlineChecker.start(nicks);
			})
		), mx, my);
		y = row(g, "Клан для проверки", cfg.selected_clan == null || cfg.selected_clan.isBlank() ? "вся база" : cfg.selected_clan, y);
		y = row(g, "Статус", OnlineChecker.status(), y);
		y += 4;

		y = header(g, "Результаты", y);
		if (OnlineChecker.results().isEmpty()) {
			y = paragraph(g, "Пока пусто. Запустите проверку — результаты появятся здесь и в уведомлениях.", y, DIM);
		} else {
			for (OnlineChecker.Result r : OnlineChecker.results()) {
				int color = !r.answered() ? GREY : r.mismatch() ? RED : GREEN;
				text(g, r.text(), vx, y, color);
				y += 11;
			}
		}
		return y;
	}

	// ------------------------------------------------------------------ вкладка «Подсветка»

	private int drawHighlight(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		y = header(g, "Подсветка игроков", y);
		y = toggle(g, "Подсветка включена", y, cfg.highlight, () -> {
			cfg.highlight = !cfg.highlight;
			Config.save();
		});
		y = toggle(g, "Рамка вокруг модели", y, cfg.highlight_players, () -> {
			cfg.highlight_players = !cfg.highlight_players;
			Config.save();
		});
		y = toggle(g, "Сквозь стены (по умолчанию выкл.)", y, cfg.highlight_through_walls, () -> {
			cfg.highlight_through_walls = !cfg.highlight_through_walls;
			Config.save();
		});
		y = paragraph(g, cfg.highlight_through_walls
			? "Внимание: рамка видна даже за стенами."
			: "Рамка рисуется с проверкой глубины — игрока за стеной не видно.", y, cfg.highlight_through_walls ? YELLOW : DIM);
		y = step(g, "Прозрачность, %", String.valueOf(cfg.highlight_alpha), y,
			() -> cfg.highlight_alpha = Math.max(0, cfg.highlight_alpha - 5),
			() -> cfg.highlight_alpha = Math.min(100, cfg.highlight_alpha + 5));
		y = step(g, "Радиус, блоков (0 = весь мир)", String.valueOf(cfg.highlight_range), y,
			() -> cfg.highlight_range = Math.max(0, cfg.highlight_range - 8),
			() -> cfg.highlight_range = Math.min(256, cfg.highlight_range + 8));
		y += 4;

		y = header(g, "Цвета", y);
		String clan = cfg.selected_clan == null ? "" : cfg.selected_clan;
		if (clan.isBlank()) {
			y = paragraph(g, "Выберите клан во вкладке «Кланы» — здесь появятся его цвет и состав.", y, DIM);
		} else {
			y = row(g, "Клан", clan, y);
			int x = vx;
			for (String hex : Clans.PALETTE) {
				int color = Config.parseHex(hex, 0xFF4DA3FF);
				g.fill(x, y + 2, x + 12, y + 12, color);
				if (Config.toHex(Clans.chosenColor(clan)).equalsIgnoreCase(hex)) {
					g.fill(x - 1, y + 1, x + 13, y + 2, WHITE);
					g.fill(x - 1, y + 12, x + 13, y + 13, WHITE);
				}
				String chosen = hex;
				clickable(x, y, 14, 14, () -> {
					Clans.setColor(clan, chosen);
					flash("Цвет клана " + clan + " → " + chosen, GREEN);
				});
				x += 16;
				if (x > vx + vw - 16) {
					x = vx;
					y += 16;
				}
			}
			y += 18;
		}
		y = row(g, "Врагов", String.valueOf(cfg.enemies.size()), y);
		y = row(g, "Союзников", String.valueOf(cfg.friends.size()), y);
		y = buttons(g, y, List.of(
			btn("Очистить врагов", () -> {
				cfg.enemies.clear();
				Config.save();
				flash("Список врагов очищен", GREEN);
			}),
			btn("Очистить союзников", () -> {
				cfg.friends.clear();
				Config.save();
				flash("Список союзников очищен", GREEN);
			})
		), mx, my);
		return y;
	}

	// ------------------------------------------------------------------ вкладка «Таймеры»

	private int drawTimers(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		y = header(g, "Таймеры ивентов", y);
		y = toggle(g, "Таймеры включены", y, cfg.timers, () -> {
			cfg.timers = !cfg.timers;
			Config.save();
		});
		y = toggle(g, "Показывать в HUD", y, cfg.timers_hud, () -> {
			cfg.timers_hud = !cfg.timers_hud;
			Config.save();
		});
		y += 2;
		List<Config.Timer> timers = Timers.list();
		for (Config.Timer t : timers) {
			boolean hover = over(mx, my, vx, y, vw, 16);
			if (hover) rounded(g, vx, y, vw, 16, CARD);
			g.fill(vx + 3, y + 4, vx + 6, y + 12, Config.parseHex(t.color, 0xFFFFB020));
			text(g, t.name, vx + 11, y + 4, WHITE);
			text(g, Timers.text(t), vx + vw - 130, y + 4, t.running ? GREEN : GREY);
			button(g, t.running ? "■" : "▶", vx + vw - 92, y + 1, 14, 14, mx, my, false, () -> {
				if (t.running) Timers.stop(t);
				else Timers.start(t);
			});
			button(g, "-1", vx + vw - 76, y + 1, 18, 14, mx, my, false, () -> {
				t.minutes = Math.max(1, t.minutes - 1);
				Config.save();
			});
			button(g, "+1", vx + vw - 56, y + 1, 18, 14, mx, my, false, () -> {
				t.minutes = Math.min(600, t.minutes + 1);
				Config.save();
			});
			button(g, "—", vx + vw - 26, y + 1, 16, 14, mx, my, false, () -> {
				Timers.remove(t);
				flash("Таймер удалён", YELLOW);
			});
			y += ROW;
		}
		y += 4;
		y = boxRow(g, timerName, y);
		y = buttons(g, y, List.of(
			btn("Добавить таймер", () -> {
				String name = timerName.getValue() == null || timerName.getValue().isBlank() ? "Ивент" : timerName.getValue().trim();
				Timers.add(name, 30);
				timerName.setValue("");
				flash("Таймер «" + name + "» добавлен на 30 мин", GREEN);
			})
		), mx, my);
		y = paragraph(g, "Таймер идёт по реальному времени, отсчёт виден в HUD. По окончании — уведомление и звук.", y, DIM);
		return y;
	}

	// ------------------------------------------------------------------ вкладка «ИИ»

	private int drawAi(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		y = header(g, "ИИ-помощник (необязательно)", y);
		y = paragraph(g, "Подходит любой OpenAI-совместимый API: Gemini, Groq, OpenRouter. Ключ хранится "
			+ "в config/evohelper/config.json — не показывайте файл чужим.", y, GREY);
		y = toggle(g, "ИИ включён", y, cfg.ai, () -> {
			cfg.ai = !cfg.ai;
			Config.save();
		});
		y = label(g, "API-ключ", y);
		y = boxRow(g, apiKey, y);
		y = label(g, "Адрес API", y);
		y = boxRow(g, apiBase, y);
		y = label(g, "Модель", y);
		y = boxRow(g, apiModel, y);
		y = buttons(g, y, List.of(
			btn("Пресет Gemini", () -> {
				cfg.base_url = "https://generativelanguage.googleapis.com/v1beta/openai";
				cfg.model = "gemini-4-hydrogen";
				apiBase.setValue(cfg.base_url);
				apiModel.setValue(cfg.model);
				Config.save();
				flash("Подставлен Gemini", GREEN);
			}),
			btn("Очистить историю", () -> {
				Ai.clear();
				flash("История ИИ очищена", GREEN);
			})
		), mx, my);
		y += 4;
		y = label(g, "Вопрос", y);
		y = boxRow(g, ask, y);
		y = buttons(g, y, List.of(
			btn(Ai.busy ? "думаю..." : "Спросить", () -> Ai.ask(aiDraft)),
			btn("В чат", () -> {
				String last = lastAnswer();
				if (last == null) {
					flash("Ответа пока нет", YELLOW);
					return;
				}
				Minecraft mc = Minecraft.getInstance();
				if (mc.getConnection() != null) mc.getConnection().sendChat(last);
			})
		), mx, my);
		if (!Ai.error.isBlank()) y = paragraph(g, "Ошибка: " + Ai.error, y, RED);
		y += 2;
		y = header(g, "История", y);
		List<Ai.Msg> history = Ai.history();
		if (history.isEmpty()) return paragraph(g, "Пока пусто.", y, DIM);
		for (Ai.Msg m : history) {
			int color = m.mine() ? WHITE : 0xFF9FD2FF;
			text(g, (m.mine() ? "Вы: " : "ИИ: "), vx, y, m.mine() ? GREY : 0xFF4DA3FF);
			for (String line : wrap(m.text(), vw - 24, 6)) {
				text(g, line, vx + 22, y, color);
				y += 11;
			}
			y += 3;
		}
		return y;
	}

	private String lastAnswer() {
		List<Ai.Msg> history = Ai.history();
		for (int i = history.size() - 1; i >= 0; i--) {
			if (!history.get(i).mine()) return history.get(i).text();
		}
		return null;
	}

	// ------------------------------------------------------------------ вкладка «Настройки»

	private int drawSettings(GuiGraphicsExtractor g, int y, int mx, int my) {
		Config cfg = Config.get();
		y = header(g, "Клавиши", y);
		y = keyRow(g, "Открыть меню", Keys.open, y, mx, my);
		y = keyRow(g, "Паник-мод", Keys.panic, y, mx, my);
		y = keyRow(g, "Проверить клан/онлайн", Keys.check, y, mx, my);
		y = keyRow(g, "HUD вкл/выкл", Keys.hud, y, mx, my);
		y += 4;

		y = header(g, "Уведомления и звук", y);
		y = toggle(g, "Уведомления", y, cfg.notifications, () -> {
			cfg.notifications = !cfg.notifications;
			Config.save();
		});
		y = toggle(g, "Звуки", y, cfg.sound, () -> {
			cfg.sound = !cfg.sound;
			Config.save();
		});
		y = step(g, "Громкость, %", String.valueOf(cfg.sound_volume), y,
			() -> cfg.sound_volume = Math.max(0, cfg.sound_volume - 10),
			() -> cfg.sound_volume = Math.min(100, cfg.sound_volume + 10));
		y += 4;

		y = header(g, "HUD", y);
		y = toggle(g, "Показывать HUD", y, cfg.hud, () -> {
			cfg.hud = !cfg.hud;
			Config.save();
		});
		y = toggle(g, "Кланы в HUD", y, cfg.hud_show_clans, () -> {
			cfg.hud_show_clans = !cfg.hud_show_clans;
			Config.save();
		});
		y = toggle(g, "Проверка в HUD", y, cfg.hud_show_checks, () -> {
			cfg.hud_show_checks = !cfg.hud_show_checks;
			Config.save();
		});
		y = step(g, "Отступ слева", String.valueOf(cfg.hud_x), y,
			() -> cfg.hud_x = Math.max(0, cfg.hud_x - 10),
			() -> cfg.hud_x = Math.min(400, cfg.hud_x + 10));
		y = step(g, "Отступ сверху", String.valueOf(cfg.hud_y), y,
			() -> cfg.hud_y = Math.max(0, cfg.hud_y - 10),
			() -> cfg.hud_y = Math.min(600, cfg.hud_y + 10));
		y += 4;

		y = header(g, "Разбор чата", y);
		y = label(g, "Основная регулярка", y);
		y = boxRow(g, chatRegex, y);
		y = row(g, "Разобрано", ChatListener.parsed() + " из " + ChatListener.lines() + " строк", y);
		y = buttons(g, y, List.of(
			btn("Сбросить счётчики", ChatListener::resetCounters),
			btn("Открыть конфиг", () -> {
				try {
					var dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("evohelper");
					Util.getPlatform().openUri(dir.toUri().toString());
				} catch (Throwable t) {
					flash("Не удалось открыть папку", RED);
				}
			})
		), mx, my);
		y = label(g, "Игнорировать ники (через запятую)", y);
		y = boxRow(g, ignoreNicks, y);
		y += 4;

		y = header(g, "Обновление", y);
		y = toggle(g, "Проверять при запуске", y, cfg.auto_update, () -> {
			cfg.auto_update = !cfg.auto_update;
			Config.save();
		});
		y = label(g, "Репозиторий релизов", y);
		y = boxRow(g, repoBox, y);
		y = row(g, "Версия", Updater.currentVersion() + " → " + (Updater.latest.isBlank() ? "?" : Updater.latest), y);
		y = buttons(g, y, List.of(
			btn("Проверить", Updater::checkAsync),
			btn("Скачать", Updater::downloadAsync)
		), mx, my);
		y += 2;
		y = paragraph(g, Updater.status, y, GREY);
		return y;
	}

	// ------------------------------------------------------------------ элементы

	private record Btn(String label, Runnable action) {}

	private static Btn btn(String label, Runnable action) {
		return new Btn(label, action);
	}

	private int header(GuiGraphicsExtractor g, String title, int y) {
		text(g, title, vx, y, 0xFFCFE6FF);
		g.fill(vx, y + 10, vx + vw, y + 11, BORDER);
		return y + 16;
	}

	private int label(GuiGraphicsExtractor g, String title, int y) {
		text(g, title, vx, y, GREY);
		return y + 11;
	}

	private int row(GuiGraphicsExtractor g, String title, String value, int y) {
		text(g, title, vx, y, GREY);
		String shown = fnt.plainSubstrByWidth(value == null ? "" : value, vw / 2);
		text(g, shown, vx + vw - fnt.width(shown), y, WHITE);
		return y + 12;
	}

	private int paragraph(GuiGraphicsExtractor g, String text, int y, int color) {
		for (String line : wrap(text, vw, 40)) {
			text(g, line, vx, y, color);
			y += 11;
		}
		return y + 2;
	}

	private int buttons(GuiGraphicsExtractor g, int y, List<Btn> list, int mx, int my) {
		int x = vx;
		int lineY = y;
		for (Btn b : list) {
			int w = Math.max(56, fnt.width(b.label()) + 14);
			if (x + w > vx + vw) {
				x = vx;
				lineY += 18;
			}
			button(g, b.label(), x, lineY, w, 15, mx, my, false, b.action());
			x += w + 4;
		}
		return lineY + 19;
	}

	private int toggle(GuiGraphicsExtractor g, String title, int y, boolean value, Runnable action) {
		boolean hover = over(mxGlobal, myGlobal, vx, y, vw, 18);
		if (hover) rounded(g, vx, y, vw, 18, CARD_HOVER);
		text(g, title, vx + 4, y + 5, WHITE);
		switchAt(g, value, vx + vw - 30, y + 4);
		clickable(vx, y, vw, 18, action);
		return y + 21;
	}

	private int step(GuiGraphicsExtractor g, String title, String value, int y, Runnable minus, Runnable plus) {
		text(g, title, vx + 4, y + 5, WHITE);
		button(g, "-", vx + vw - 76, y + 2, 14, 14, mxGlobal, myGlobal, false, minus);
		String shown = fnt.plainSubstrByWidth(value, 44);
		text(g, shown, vx + vw - 58 + (44 - fnt.width(shown)) / 2, y + 5, 0xFFCFE6FF);
		button(g, "+", vx + vw - 14, y + 2, 14, 14, mxGlobal, myGlobal, false, plus);
		return y + 19;
	}

	private void switchAt(GuiGraphicsExtractor g, boolean on, int x, int y) {
		int track = on ? 0xFF2E6EA8 : 0xFF333333;
		g.fill(x, y, x + 26, y + 10, track);
		g.fill(x + (on ? 16 : 2), y + 2, x + (on ? 24 : 10), y + 8, on ? 0xFF4DA3FF : 0xFF777777);
	}

	private int keyRow(GuiGraphicsExtractor g, String title, KeyMapping mapping, int y, int mx, int my) {
		text(g, title, vx + 4, y + 5, WHITE);
		boolean waiting = binding == mapping;
		String key = waiting ? "нажмите клавишу..." : mapping.getTranslatedKeyMessage().getString();
		int w = Math.max(60, fnt.width(key) + 12);
		button(g, key, vx + vw - w, y + 2, w, 15, mx, my, waiting, () -> binding = waiting ? null : mapping);
		return y + 19;
	}

	private int boxRow(GuiGraphicsExtractor g, EditBox box, int y) {
		g.fill(vx, y, vx + vw, y + 14, CARD);
		g.fill(vx, y + 14, vx + vw, y + 15, BORDER);
		box.setX(vx + 4);
		box.setY(y + 3);
		box.setWidth(vw - 8);
		box.visible = true;
		return y + 19;
	}

	private void flash(String message, int color) {
		flash = message;
		flashColor = color;
		flashUntil = System.currentTimeMillis() + 4000;
	}

	private int mxGlobal;
	private int myGlobal;

	private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
		g.text(fnt, s, x, y, color, false);
	}

	private static boolean over(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** Прямоугольник со срезанными углами — как в AiHelper. */
	private static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x + 2, y, x + w - 2, y + 1, color);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
		g.fill(x, y + 2, x + w, y + h - 2, color);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
	}

	private void clickable(int x, int y, int w, int h, Runnable action) {
		int top = Math.max(y, vy);
		int bottom = Math.min(y + h, vy + vh);
		if (bottom > top) hits.add(new Hit(x, top, w, bottom - top, action));
	}

	private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, int mx, int my,
						boolean highlighted, Runnable action) {
		boolean hover = over(mx, my, x, y, w, h);
		rounded(g, x, y, w, h, highlighted ? (hover ? 0xFF2A93FF : 0xFF4DA3FF) : (hover ? 0xFF333333 : BORDER));
		String shown = fnt.plainSubstrByWidth(label, w - 4);
		text(g, shown, x + (w - fnt.width(shown)) / 2, y + (h - 8) / 2 + 1, 0xFFFFFFFF);
		if (y < py + HEADER) hits.add(new Hit(x, y, w, h, action));
		else clickable(x, y, w, h, action);
	}

	private List<String> wrap(String s, int width, int maxLines) {
		List<String> out = new ArrayList<>();
		if (s == null || s.isEmpty()) return out;
		StringBuilder cur = new StringBuilder();
		for (String word : s.split(" ")) {
			String test = cur.isEmpty() ? word : cur + " " + word;
			if (fnt.width(test) <= width) {
				cur = new StringBuilder(test);
				continue;
			}
			if (!cur.isEmpty()) out.add(cur.toString());
			cur = new StringBuilder(fnt.width(word) <= width ? word : fnt.plainSubstrByWidth(word, width));
		}
		if (!cur.isEmpty()) out.add(cur.toString());
		if (out.size() > maxLines) {
			out = new ArrayList<>(out.subList(0, maxLines));
			String last = out.get(maxLines - 1);
			out.set(maxLines - 1, fnt.plainSubstrByWidth(last, Math.max(8, width - fnt.width("..."))) + "...");
		}
		return out;
	}

	// ------------------------------------------------------------------ ввод

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		mxGlobal = (int) mx;
		myGlobal = (int) my;
		if (event.button() == 0) {
			if (contentHeight > vh && over(mx, my, px + pw - 10, vy, 8, vh)) {
				dragging = true;
				dragTo(my);
				return true;
			}
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (over(mx, my, h.x(), h.y(), h.w(), h.h())) {
					this.setFocused(null);
					h.action().run();
					return true;
				}
			}
			this.setFocused(null);
		}
		if (my < vy || my >= vy + vh) return false;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			dragTo(event.y());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}

	private void dragTo(double my) {
		int i = tab.ordinal();
		float max = Math.max(0, contentHeight - vh);
		float f = (float) Math.max(0, Math.min(1, (my - vy) / vh));
		target[i] = scroll[i] = f * max;
		stick = f > 0.97f;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		int i = tab.ordinal();
		float max = Math.max(0, contentHeight - vh);
		target[i] = (float) Math.max(0, Math.min(max, target[i] - vertical * 24));
		stick = target[i] >= max - 1;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (binding != null) {
			if (!event.isEscape()) {
				binding.setKey(InputConstants.Type.KEYSYM.getOrCreate(event.key()));
				KeyMapping.resetMapping();
				Minecraft.getInstance().options.save();
				flash("Клавиша сохранена", GREEN);
			}
			binding = null;
			return true;
		}
		boolean enter = event.key() == 257 || event.key() == 335;
		if (enter && this.getFocused() == ask) {
			Ai.ask(aiDraft);
			return true;
		}
		if (event.isEscape() || this.getFocused() == null) {
			// Esc закрывает меню, но только если не вводим текст
			if (this.getFocused() == null) {
				this.onClose();
				return true;
			}
		}
		return super.keyPressed(event);
	}
}
