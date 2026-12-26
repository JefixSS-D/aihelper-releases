package local.evohelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * Автообновление с GitHub: смотрит последний релиз в репозитории, сравнивает версии и умеет
 * скачать новый jar сразу в папку mods. Всё сетевое — в отдельном потоке, игра не подвисает.
 */
public final class Updater {
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	/** Состояние для меню. */
	public static volatile String status = "обновление не проверялось";
	public static volatile String latest = "";
	public static volatile String downloadUrl = "";
	public static volatile String notes = "";
	public static volatile boolean downloading = false;
	public static volatile int progress = 0;

	private Updater() {}

	public static String currentVersion() {
		return FabricLoader.getInstance().getModContainer("evohelper")
			.map(c -> c.getMetadata().getVersion().getFriendlyString())
			.orElse("1.0.0");
	}

	/** Проверка релизов: сначала основной репозиторий, потом резервный. */
	public static void checkAsync() {
		status = "проверяю обновления...";
		CompletableFuture.runAsync(() -> {
			Config cfg = Config.get();
			String found = fetch(cfg.update_repo);
			if (found == null) found = fetch(cfg.update_repo_fallback);
			if (found == null) {
				status = "не удалось проверить обновления";
				return;
			}
			if (isNewer(latest, currentVersion())) {
				status = "доступна версия " + latest;
				if (!latest.equals(cfg.last_seen_version)) {
					cfg.last_seen_version = latest;
					Config.save();
					Toasts.info("EvoHelper " + latest, "есть обновление — Настройки → Обновление");
					Sounds.play(Sounds.Kind.CHECK);
				}
			} else {
				status = "установлена последняя версия";
			}
		});
	}

	private static String fetch(String repo) {
		if (repo == null || repo.isBlank()) return null;
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + repo + "/releases/latest"))
				.header("Accept", "application/vnd.github+json")
				.header("User-Agent", "EvoHelper")
				.timeout(Duration.ofSeconds(15))
				.build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) return null;
			JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
			latest = json.has("tag_name") ? json.get("tag_name").getAsString().replaceFirst("^[vV]", "") : "";
			notes = json.has("body") && !json.get("body").isJsonNull() ? json.get("body").getAsString() : "";
			downloadUrl = "";
			if (json.has("assets")) {
				JsonArray assets = json.getAsJsonArray("assets");
				for (JsonElement el : assets) {
					JsonObject asset = el.getAsJsonObject();
					String name = asset.has("name") ? asset.get("name").getAsString() : "";
					if (name.endsWith(".jar") && !name.contains("-sources") && !name.contains("-dev")) {
						downloadUrl = asset.get("browser_download_url").getAsString();
						break;
					}
				}
			}
			return latest;
		} catch (Throwable t) {
			EvoHelperClient.LOG.debug("Не удалось проверить {}: {}", repo, t.toString());
			return null;
		}
	}

	/** true, если a новее b (сравнение по числам, «1.2.10» > «1.2.9»). */
	public static boolean isNewer(String a, String b) {
		int[] x = parts(a);
		int[] y = parts(b);
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int l = i < x.length ? x[i] : 0;
			int r = i < y.length ? y[i] : 0;
			if (l != r) return l > r;
		}
		return false;
	}

	private static int[] parts(String version) {
		if (version == null || version.isBlank()) return new int[0];
		String[] raw = version.replaceFirst("^[vV]", "").split("[^0-9]");
		java.util.List<Integer> out = new java.util.ArrayList<>();
		for (String s : raw) {
			if (s.isEmpty()) continue;
			try {
				out.add(Integer.parseInt(s));
			} catch (NumberFormatException ignored) {
				// пропускаем мусор вроде «beta»
			}
		}
		return out.stream().mapToInt(Integer::intValue).toArray();
	}

	/** Скачивает новый jar в папку mods и просит перезапустить игру. */
	public static void downloadAsync() {
		if (downloading) return;
		if (downloadUrl == null || downloadUrl.isBlank()) {
			Toasts.bad("Обновление", "в релизе нет jar-файла");
			return;
		}
		downloading = true;
		progress = 0;
		status = "скачиваю...";
		CompletableFuture.runAsync(() -> {
			try {
				Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
				Files.createDirectories(mods);
				Path target = mods.resolve("evohelper-" + latest + ".jar");
				HttpRequest req = HttpRequest.newBuilder(URI.create(downloadUrl))
					.header("User-Agent", "EvoHelper")
					.timeout(Duration.ofSeconds(120))
					.build();
				HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
				if (res.statusCode() / 100 != 2) {
					status = "скачивание не удалось: HTTP " + res.statusCode();
					downloading = false;
					return;
				}
				try (InputStream in = res.body()) {
					Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
				}
				progress = 100;
				status = "скачано: " + target.getFileName() + " — перезапусти игру";
				downloading = false;
				Toasts.good("Обновление скачано", target.getFileName() + " — перезапусти игру");
			} catch (Throwable t) {
				downloading = false;
				status = "ошибка скачивания: " + t.getMessage();
				EvoHelperClient.LOG.warn("Не удалось скачать обновление", t);
			}
		});
	}
}
