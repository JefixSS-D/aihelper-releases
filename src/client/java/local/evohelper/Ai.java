package local.evohelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Необязательный ИИ-помощник (как в AiHelper): любой OpenAI-совместимый API.
 * Ключ вставляется в меню («ИИ» -> поле «API-ключ») или в config.json, поле api_key.
 */
public final class Ai {
	public record Msg(boolean mine, String text) {}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final List<Msg> HISTORY = new ArrayList<>();

	public static volatile boolean busy;
	public static volatile String error = "";

	private Ai() {}

	public static boolean configured() {
		return Config.get().api_key != null && !Config.get().api_key.isBlank();
	}

	public static List<Msg> history() {
		return HISTORY;
	}

	public static void clear() {
		HISTORY.clear();
		error = "";
	}

	/** Отправляет вопрос в ИИ. Ответ появится в истории, меню перерисуется само. */
	public static void ask(String text) {
		if (text == null || text.isBlank() || busy) return;
		Config cfg = Config.get();
		if (!cfg.ai && !configured()) {
			error = "включите ИИ и вставьте API-ключ";
			return;
		}
		if (!configured()) {
			error = "нет API-ключа";
			return;
		}
		HISTORY.add(new Msg(true, text));
		busy = true;
		error = "";
		String base = cfg.base_url == null || cfg.base_url.isBlank()
			? "https://generativelanguage.googleapis.com/v1beta/openai"
			: cfg.base_url.replaceAll("/+$", "");
		String model = cfg.model == null || cfg.model.isBlank() ? "gemini-4-hydrogen" : cfg.model;

		JsonArray messages = new JsonArray();
		JsonObject system = new JsonObject();
		system.addProperty("role", "system");
		system.addProperty("content", cfg.ai_prompt);
		messages.add(system);
		for (Msg m : List.copyOf(HISTORY)) {
			JsonObject o = new JsonObject();
			o.addProperty("role", m.mine() ? "user" : "assistant");
			o.addProperty("content", m.text());
			messages.add(o);
		}
		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.add("messages", messages);

		CompletableFuture.runAsync(() -> {
			try {
				HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/chat/completions"))
					.header("Content-Type", "application/json")
					.header("Authorization", "Bearer " + cfg.api_key.trim())
					.timeout(Duration.ofSeconds(Math.max(10, cfg.ai_timeout_sec)))
					.POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
					.build();
				HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
				if (res.statusCode() / 100 != 2) {
					error = "HTTP " + res.statusCode() + ": " + shortText(res.body());
					return;
				}
				String answer = parse(res.body());
				if (answer.isBlank()) {
					error = "пустой ответ модели";
					return;
				}
				HISTORY.add(new Msg(false, answer));
			} catch (Throwable t) {
				error = t.getClass().getSimpleName() + ": " + t.getMessage();
				EvoHelperClient.LOG.warn("Ошибка запроса к ИИ", t);
			} finally {
				busy = false;
			}
		});
	}

	private static String parse(String body) {
		try {
			JsonObject json = JsonParser.parseString(body).getAsJsonObject();
			JsonArray choices = json.getAsJsonArray("choices");
			if (choices == null || choices.isEmpty()) return "";
			JsonObject first = choices.get(0).getAsJsonObject();
			JsonObject message = first.getAsJsonObject("message");
			return message != null && message.has("content") ? message.get("content").getAsString().trim() : "";
		} catch (Throwable t) {
			return "";
		}
	}

	private static String shortText(String s) {
		if (s == null) return "";
		String one = s.replaceAll("\\s+", " ").trim();
		return one.length() > 160 ? one.substring(0, 160) + "..." : one;
	}
}
