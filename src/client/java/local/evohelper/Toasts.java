package local.evohelper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Уведомления в углу экрана — тот же стиль, что в AiHelper (полоска цвета слева). */
public final class Toasts {
	private record Toast(String title, String text, int color, long until) {}

	private static final List<Toast> LIST = new ArrayList<>();

	private Toasts() {}

	public enum Kind { INFO, GOOD, BAD, CLAN, CHECK }

	public static void info(String title, String text) {
		add(Kind.INFO, title, text, 0xFF4DA3FF);
	}

	public static void good(String title, String text) {
		add(Kind.GOOD, title, text, 0xFF4CD964);
	}

	public static void bad(String title, String text) {
		add(Kind.BAD, title, text, 0xFFFF5252);
	}

	public static void add(Kind kind, String title, String text, int color) {
		Config cfg = Config.get();
		if (cfg.panic) return;
		switch (kind) {
			case GOOD -> Sounds.play(Sounds.Kind.GOOD);
			case BAD -> Sounds.play(Sounds.Kind.BAD);
			case CHECK -> Sounds.play(Sounds.Kind.CHECK);
			default -> { }
		}
		if (!cfg.notifications) return;
		LIST.add(new Toast(title, text == null ? "" : text, color, System.currentTimeMillis() + 6000));
		while (LIST.size() > 4) LIST.remove(0);
	}

	public static void clear() {
		LIST.clear();
	}

	public static void render(GuiGraphicsExtractor g) {
		if (LIST.isEmpty() || Config.get().panic) return;
		long now = System.currentTimeMillis();
		LIST.removeIf(t -> t.until() < now);
		if (LIST.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int w = 180;
		int x = mc.getWindow().getGuiScaledWidth() - w - 4;
		int y = 24;
		for (Toast t : LIST) {
			List<String> lines = new ArrayList<>();
			String rest = t.text();
			while (!rest.isEmpty() && lines.size() < 3) {
				String part = font.plainSubstrByWidth(rest, w - 14);
				if (part.isEmpty()) break;
				lines.add(part);
				rest = rest.substring(part.length()).trim();
			}
			int h = 18 + lines.size() * 10;
			g.fill(x, y, x + w, y + h, 0xF0141414);
			g.fill(x, y, x + 3, y + h, t.color());
			g.text(font, t.title(), x + 8, y + 5, t.color(), false);
			int ly = y + 16;
			for (String line : lines) {
				g.text(font, line, x + 8, ly, 0xFFCCCCCC, false);
				ly += 10;
			}
			y += h + 4;
		}
	}
}
