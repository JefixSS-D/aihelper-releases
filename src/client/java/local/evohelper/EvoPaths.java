package local.evohelper;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Куда EvoHelper пишет файлы. Всё разложено по папкам, чтобы одно не ломало другое:
 *
 * config/evohelper/
 *   settings.json          — общие настройки мода
 *   stats.json             — счётчики
 *   ai/providers.json      — нейросети: ключи, модели, роли
 *   ai/prompt.txt          — свой промт (правится текстом)
 *   ai/knowledge.txt       — база знаний для ИИ
 *   clans/evo.json         — настройки кланов, проверки, подсветки, таймеров
 *   clans/players.json     — база игроков
 *   clans/tactics/*.txt    — разборы ИИ по каждому клану отдельным файлом
 *   updates/               — скачанные обновления
 */
public final class EvoPaths {
	public static final String MOD_ID = "evohelper";

	private EvoPaths() {
	}

	/** Корень: config/evohelper */
	public static Path root() {
		return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
	}

	/** Папка ИИ: config/evohelper/ai */
	public static Path ai() {
		return dir("ai");
	}

	/** Папка кланов: config/evohelper/clans */
	public static Path clans() {
		return dir("clans");
	}

	public static Path dir(String relative) {
		Path p = root().resolve(relative);
		try {
			Files.createDirectories(p);
		} catch (IOException ignored) {
		}
		return p;
	}

	/** Файл внутри корня с созданием родительских папок. */
	public static Path file(String relative) {
		Path p = root().resolve(relative);
		Path parent = p.getParent();
		if (parent != null) {
			try {
				Files.createDirectories(parent);
			} catch (IOException ignored) {
			}
		}
		return p;
	}

	/** Старая папка config/aihelper — оттуда переносим настройки один раз. */
	public static void migrateLegacy() {
		Path old = FabricLoader.getInstance().getConfigDir().resolve("aihelper");
		if (!Files.isDirectory(old)) return;
		copyIfMissing(old.resolve("config.json"), file("settings.json"));
		copyIfMissing(old.resolve("evo.json"), file("clans/evo.json"));
		copyIfMissing(old.resolve("players.json"), file("clans/players.json"));
		copyIfMissing(old.resolve("knowledge.txt"), file("ai/knowledge.txt"));
		copyIfMissing(old.resolve("stats.json"), file("stats.json"));
		Path oldUpdates = old.resolve("updates");
		if (Files.isDirectory(oldUpdates)) {
			try {
				Files.createDirectories(dir("updates"));
			} catch (Throwable ignored) {
			}
		}
	}

	private static void copyIfMissing(Path from, Path to) {
		try {
			if (!Files.isRegularFile(from) || Files.exists(to)) return;
			Path parent = to.getParent();
			if (parent != null) Files.createDirectories(parent);
			Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
		} catch (Throwable ignored) {
		}
	}
}
