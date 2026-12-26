package local.aihelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpRequest.Builder;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class Tg {
   public static volatile String status = "выключен";
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L)).build();
   private static final Map<Integer, Integer> MESSAGE_TO_ENTRY = new ConcurrentHashMap();
   private static long offset = 0L;
   private static boolean started = false;
   private static long mutedUntil = 0L;
   private static int panelMessage = 0;
   private static String inputMode = "";
   private static int lastDigestDay = -1;
   private static boolean announced = false;

   private Tg() {
   }

   private static Config cfg() {
      return Config.get();
   }

   private static boolean active() {
      return cfg().tg_enabled && !cfg().tg_token.isBlank();
   }

   public static synchronized void start() {
      if (!started) {
         started = true;
         Thread t = new Thread(Tg::loop, "aihelper-telegram");
         t.setDaemon(true);
         t.start();
      }
   }

   private static void loop() {
      while (true) {
         try {
            if (!active()) {
               status = "выключен";
               Thread.sleep(3000L);
            } else {
               JsonObject res = api("getUpdates?timeout=25&offset=" + offset, null, 40);
               status = "подключён";
               if (!announced && !cfg().tg_chat.isBlank()) {
                  announced = true;
                  send0(cfg().tg_chat, "\ud83d\udfe2 Мод запущен и подключён.", null, null);
               }

               digest();

               for (JsonElement el : res.getAsJsonArray("result")) {
                  JsonObject u = el.getAsJsonObject();
                  offset = Math.max(offset, u.get("update_id").getAsLong() + 1L);
                  Minecraft.getInstance().execute(() -> {
                     try {
                        handle(u);
                     } catch (Exception e) {
                        AiHelperClient.LOG.warn("Ошибка обработки Telegram: {}", ex.toString());
                     }
                  });
               }
            }
         } catch (InterruptedException e) {
            return;
         } catch (Exception e) {
            status = "ошибка: " + shorten(String.valueOf(e.getMessage()));

            try {
               Thread.sleep(8000L);
            } catch (InterruptedException ex) {
               return;
            }
         }
      }
   }

   private static void digest() {
      int hour = cfg().tg_digest_hour;
      LocalDateTime now = LocalDateTime.now();
      if (hour >= 0 && now.getHour() == hour && now.getDayOfYear() != lastDigestDay && !cfg().tg_chat.isBlank()) {
         lastDigestDay = now.getDayOfYear();
         Minecraft.getInstance().execute(() -> send0(cfg().tg_chat, "\ud83d\udcc5 Ежедневный отчёт\n\n" + report(), null, null));
      }
   }

   private static String report() {
      Stats.Data d = Stats.get();
      StringBuilder sb = new StringBuilder();
      sb.append("\ud83d\udcac Вопросов: ").append(d.questions).append(" · ответов: ").append(d.answered).append(" · отправлено: ").append(d.sent);
      sb.append("\n❔ Без ответа: ").append(d.noAnswer).append(" · ошибок: ").append(d.errors).append(" · выучено: ").append(d.learned);
      List<Entry<String, Integer>> top = Stats.topQuestions(5);
      if (!top.isEmpty()) {
         sb.append("\n\n\ud83d\udd25 Чаще всего спрашивали:");

         for (Entry<String, Integer> e : top) {
            sb.append("\n").append(e.getValue()).append("x ").append((String)e.getKey());
         }
      }

      List<Gaps.Gap> gaps = Gaps.top();
      if (!gaps.isEmpty()) {
         sb.append("\n\n\ud83d\udd73 Нет в базе:");

         for (int i = 0; i < Math.min(5, gaps.size()); i++) {
            sb.append("\n").append(((Gaps.Gap)gaps.get(i)).count).append("x ").append(((Gaps.Gap)gaps.get(i)).question);
         }
      }

      return sb.toString();
   }

   public static void goodbye() {
      if (active() && !cfg().tg_chat.isBlank()) {
         try {
            JsonObject body = new JsonObject();
            body.addProperty("chat_id", cfg().tg_chat);
            body.addProperty("text", "\ud83d\udd34 Игра закрыта, мод остановлен.");
            api("sendMessage", body, 4);
         } catch (Exception var1) {
         }
      }
   }

   private static String shorten(String s) {
      s = s.replace(cfg().tg_token, "***");
      return s.length() > 100 ? s.substring(0, 100) + "..." : s;
   }

   private static JsonObject api(String method, JsonObject body, int timeoutSec) throws Exception {
      Builder b = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + cfg().tg_token + "/" + method)).timeout(Duration.ofSeconds(timeoutSec));
      if (body == null) {
         b.GET();
      } else {
         b.header("Content-Type", "application/json").POST(BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
      }

      HttpResponse<String> resp = HTTP.send(b.build(), BodyHandlers.ofString(StandardCharsets.UTF_8));
      JsonObject json = JsonParser.parseString((String)resp.body()).getAsJsonObject();
      if (json.has("ok") && json.get("ok").getAsBoolean()) {
         return json;
      } else {
         throw new IllegalStateException("Telegram: " + (json.has("description") ? json.get("description").getAsString() : resp.statusCode()));
      }
   }

   public static CompletableFuture<String> test() {
      return CompletableFuture.supplyAsync(() -> {
         try {
            JsonObject me = api("getMe", null, 15).getAsJsonObject("result");
            String name = "@" + me.get("username").getAsString();
            if (cfg().tg_chat.isBlank()) {
               return name + " найден. Напишите ему /start, он ответит вашим ID.";
            }

            send("Мод подключён.", null, null);
            return name + " работает, тестовое сообщение отправлено.";
         } catch (Exception e) {
            return "Ошибка: " + shorten(String.valueOf(e.getMessage()));
         }
      });
   }

   public static void send(String text, JsonArray keyboard, Integer entryId) {
      if (System.currentTimeMillis() >= mutedUntil) {
         send0(cfg().tg_chat, text, keyboard, entryId);
      }
   }

   private static void send0(String chat, String text, JsonArray keyboard, Integer entryId) {
      if (active() && !chat.isBlank()) {
         CompletableFuture.runAsync(() -> {
            try {
               JsonObject body = new JsonObject();
               body.addProperty("chat_id", chat);
               body.addProperty("text", text.length() > 3800 ? text.substring(0, 3800) + "..." : text);
               if (keyboard != null) {
                  JsonObject markup = new JsonObject();
                  markup.add("inline_keyboard", keyboard);
                  body.add("reply_markup", markup);
               }

               JsonObject res = api("sendMessage", body, 20);
               if (entryId != null) {
                  MESSAGE_TO_ENTRY.put(res.getAsJsonObject("result").get("message_id").getAsInt(), entryId);
               }
            } catch (Exception e) {
               status = "ошибка отправки: " + shorten(String.valueOf(e.getMessage()));
            }
         });
      }
   }

   private static JsonObject btn(String text, String data) {
      JsonObject b = new JsonObject();
      b.addProperty("text", text);
      b.addProperty("callback_data", data);
      return b;
   }

   private static JsonArray rows(JsonObject[]... rows) {
      JsonArray all = new JsonArray();

      for (JsonObject[] r : rows) {
         JsonArray row = new JsonArray();

         for (JsonObject b : r) {
            row.add(b);
         }

         all.add(row);
      }

      return all;
   }

   private static JsonArray buttons(String... pairs) {
      JsonArray row = new JsonArray();

      for (int i = 0; i + 1 < pairs.length; i += 2) {
         JsonObject b = new JsonObject();
         b.addProperty("text", pairs[i]);
         b.addProperty("callback_data", pairs[i + 1]);
         row.add(b);
      }

      JsonArray all = new JsonArray();
      all.add(row);
      return all;
   }

   public static void entry(ChatListener.Entry e) {
      Config c = cfg();
      if (c.tg_questions && active()) {
         String who = e.nicks.size() > 1 ? String.join(", ", e.nicks) : e.nick;
         String head = (e.local ? "\ud83d\udc8c /m " : "\ud83d\udcac /a ") + who + (e.count > 1 ? " (x" + e.count + ")" : "") + "\n❓ " + e.question + "\n\n";
         JsonObject[] last = new JsonObject[]{btn("\ud83d\udd04 Обновить", "r:" + e.id), btn("\ud83d\udeab Игнор " + e.nick, "i:" + e.id)};
         switch (e.status) {
            case READY:
            case SENT:
               String mark = e.fast ? "⚡ из базы" : (e.confident ? "\ud83d\udfe2 уверен" : "\ud83d\udfe1 не уверен");
               send(
                  head + "✅ " + e.answer + "\n\n" + mark + "\n✍ Можно ответить на это сообщение своим текстом.",
                  rows(new JsonObject[]{btn("\ud83d\udce4 Отправить", "s:" + e.id)}, last),
                  e.id
               );
               break;
            case NO_ANSWER:
               send(head + "\ud83d\udd73 В базе нет ответа.\n✍ Ответьте на это сообщение своим текстом: он уйдёт игроку и запишется в базу.", rows(last), e.id);
               break;
            case BLOCKED:
               send(head + "⛔ " + (e.answer.isEmpty() ? e.error : "Ответ заблокирован (ссылка): " + e.answer), rows(last), e.id);
               break;
            case ERROR:
               send(head + "⚠ Ошибка: " + e.error, rows(last), e.id);
         }
      }
   }

   public static void proposal(Learner.Proposal p) {
      if (cfg().tg_learning && active()) {
         if (p.options().isEmpty()) {
            String text = (p.question().isEmpty() ? "Вопрос не найден" : "В: " + p.question()) + "\nО: " + p.answer() + "\n(" + p.source() + ")";
            int h = (p.question() + "|" + p.answer()).hashCode();
            send(
               "\ud83d\udca1 " + text,
               p.question().isEmpty() ? null : rows(new JsonObject[]{btn("➕ Добавить", "pa:" + h), btn("✖ Отклонить", "pd:" + h)}),
               null
            );
         } else {
            StringBuilder sb = new StringBuilder("❓ " + p.source() + "\n\n✍ Ваш ответ: " + p.answer() + "\n\nВыберите вопрос:");
            JsonObject[] row = new JsonObject[p.options().size() + 1];
            int hash = (p.question() + "|" + p.answer()).hashCode();

            for (int i = 0; i < p.options().size(); i++) {
               sb.append("\n").append(i + 1).append(". ").append((String)p.options().get(i));
               row[i] = btn(String.valueOf(i + 1), "po:" + hash + ":" + i);
            }

            row[p.options().size()] = btn("✖ Ни один", "pd:" + hash);
            send(sb.toString(), rows(row), null);
         }
      }
   }

   public static void forward(Toasts.Kind kind, String title, String text) {
      Config c = cfg();
      if (active()) {
         boolean own = title.startsWith("Нет ответа")
            || title.startsWith("Ответ заблокирован")
            || title.equals("Ошибка API")
            || title.startsWith("Новый вопрос")
            || title.startsWith("Игроки ответили")
            || title.startsWith("Не нашёл вопрос")
            || title.startsWith("Доступен AI Helper ")
            || title.startsWith("AI Helper ") && title.endsWith(" готов");
         if (!own) {
            if (kind != Toasts.Kind.LEARNING || c.tg_learning) {
               if (kind != Toasts.Kind.PROBLEM && kind != Toasts.Kind.ERROR || c.tg_problems) {
                  if (kind != Toasts.Kind.QUESTION) {
                     send(title + (text != null && !text.isEmpty() ? "\n" + text : ""), null, null);
                  }
               }
            }
         }
      }
   }

   public static void updateNotice(String title, String details, boolean canDownload) {
      if (active()) {
         StringBuilder sb = new StringBuilder("\ud83d\udce6 ").append(title);
         if (details != null && !details.isBlank()) {
            sb.append("\n").append(details);
         }

         sb.append("\n\nТекущая: v").append(Updater.currentVersion());
         if (!Updater.latestVersion().isBlank()) {
            sb.append(" · последняя: v").append(Updater.latestVersion());
         }

         if (!Updater.latestUrl().isBlank()) {
            sb.append("\n\ud83d\udd17 ").append(Updater.latestUrl());
         }

         JsonArray kb = canDownload
            ? rows(new JsonObject[]{btn("⬇ Скачать и подготовить", "m:udl"), btn("\ud83d\udce6 Статус", "m:update")})
            : rows(new JsonObject[]{btn("\ud83d\udce6 Открыть статус обновления", "m:update")});
         send(sb.toString(), kb, null);
      }
   }

   private static void handle(JsonObject u) throws Exception {
      if (u.has("callback_query")) {
         JsonObject q = u.getAsJsonObject("callback_query");
         String chat = q.getAsJsonObject("message").getAsJsonObject("chat").get("id").getAsString();
         if (chat.equals(cfg().tg_chat)) {
            JsonObject msg = q.getAsJsonObject("message");
            int msgId = msg.get("message_id").getAsInt();
            String data = q.get("data").getAsString();
            if (data.startsWith("m:")) {
               panelAction(data.substring(2), msgId);
               JsonObject ack = new JsonObject();
               ack.addProperty("callback_query_id", q.get("id").getAsString());
               CompletableFuture.runAsync(() -> {
                  try {
                     api("answerCallbackQuery", ack, 15);
                  } catch (Exception var2x) {
                  }
               });
            } else {
               String answer = callback(data);
               String old = msg.has("text") ? msg.get("text").getAsString() : "";
               edit(msgId, old + "\n\n" + answer, null);
               JsonObject body = new JsonObject();
               body.addProperty("callback_query_id", q.get("id").getAsString());
               body.addProperty("text", answer);
               CompletableFuture.runAsync(() -> {
                  try {
                     api("answerCallbackQuery", body, 15);
                  } catch (Exception var2x) {
                  }
               });
            }
         }
      } else if (u.has("message")) {
         JsonObject m = u.getAsJsonObject("message");
         if (m.has("text")) {
            String chat = m.getAsJsonObject("chat").get("id").getAsString();
            String text = m.get("text").getAsString().strip();
            if (!chat.equals(cfg().tg_chat)) {
               if (text.startsWith("/start") || text.startsWith("/id")) {
                  sendTo(chat, "Ваш ID: " + chat + "\nВпишите его в моде: меню -> Настройки -> Telegram.");
               }
            } else {
               if (m.has("reply_to_message") && !text.startsWith("/")) {
                  Integer id = (Integer)MESSAGE_TO_ENTRY.get(m.getAsJsonObject("reply_to_message").get("message_id").getAsInt());
                  if (id != null) {
                     reply(replyToQuestion(id, text));
                     return;
                  }
               }
               String menuButton = switch (text) {
                  case "\ud83d\udcca Панель" -> "/menu";
                  case "\ud83d\udccb Последние" -> "/last";
                  case "\ud83d\udd73 Пробелы" -> "/gaps";
                  default -> text;
               };
               if (!menuButton.startsWith("/") && !inputMode.isEmpty()) {
                  String mode = inputMode;
                  inputMode = "";
                  menuButton = "/" + mode + " " + menuButton;
               } else if (!menuButton.startsWith("/")) {
                  menuButton = "/find " + menuButton;
               }

               reply(command(menuButton));
            }
         }
      }
   }

   private static void sendKeyboard() {
      String chat = cfg().tg_chat;
      CompletableFuture.runAsync(() -> {
         try {
            JsonObject body = new JsonObject();
            body.addProperty("chat_id", chat);
            body.addProperty("text", "Кнопки внизу всегда под рукой. Панель управления: /menu");
            JsonArray keyboard = new JsonArray();
            JsonArray r1 = new JsonArray();
            r1.add("\ud83d\udcca Панель");
            JsonArray r2 = new JsonArray();
            r2.add("\ud83d\udccb Последние");
            r2.add("\ud83d\udd73 Пробелы");
            keyboard.add(r1);
            keyboard.add(r2);
            JsonObject markup = new JsonObject();
            markup.add("keyboard", keyboard);
            markup.addProperty("resize_keyboard", true);
            body.add("reply_markup", markup);
            api("sendMessage", body, 20);
         } catch (Exception var6) {
         }
      });
   }

   private static void sendFile(Path file) {
      String chat = cfg().tg_chat;
      CompletableFuture.runAsync(
         () -> {
            try {
               String boundary = "----aihelper" + System.nanoTime();
               ByteArrayOutputStream out = new ByteArrayOutputStream();
               out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n" + chat + "\r\n").getBytes(StandardCharsets.UTF_8));
               out.write(
                  ("--"
                        + boundary
                        + "\r\nContent-Disposition: form-data; name=\"document\"; filename=\""
                        + file.getFileName()
                        + "\"\r\nContent-Type: text/plain\r\n\r\n")
                     .getBytes(StandardCharsets.UTF_8)
               );
               out.write(Files.readAllBytes(file));
               out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
               HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + cfg().tg_token + "/sendDocument"))
                  .timeout(Duration.ofSeconds(60L))
                  .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                  .POST(BodyPublishers.ofByteArray(out.toByteArray()))
                  .build();
               HTTP.send(req, BodyHandlers.ofString());
            } catch (Exception e) {
               status = "ошибка отправки файла: " + shorten(String.valueOf(e.getMessage()));
            }
         }
      );
   }

   private static void sendTo(String chat, String text) {
      CompletableFuture.runAsync(() -> {
         try {
            JsonObject body = new JsonObject();
            body.addProperty("chat_id", chat);
            body.addProperty("text", text);
            api("sendMessage", body, 20);
         } catch (Exception var3) {
         }
      });
   }

   private static void reply(String text) {
      if (text != null && !text.isEmpty()) {
         send0(cfg().tg_chat, text, null, null);
      }
   }

   private static String replyToQuestion(int id, String text) {
      ChatListener.Entry e = ChatListener.find(id);
      if (e == null) {
         return "Этот вопрос уже удалён из списка.";
      }

      if (!ChatListener.setAnswer(e, text)) {
         return "Не получилось: пустой ответ или некорректный ник.";
      }

      ChatListener.sendNow(e);

      try {
         if (Knowledge.set(e.question, e.answer)) {
            Stats.learned();
         }

         return "Отправлено игроку и записано в базу.";
      } catch (Exception ex) {
         return "Отправлено, но в базу записать не вышло: " + ex.getMessage();
      }
   }

   private static void edit(int messageId, String text, JsonArray keyboard) {
      String chat = cfg().tg_chat;
      CompletableFuture.runAsync(() -> {
         try {
            JsonObject body = new JsonObject();
            body.addProperty("chat_id", chat);
            body.addProperty("message_id", messageId);
            body.addProperty("text", text.length() > 3800 ? text.substring(0, 3800) + "..." : text);
            JsonObject markup = new JsonObject();
            markup.add("inline_keyboard", keyboard == null ? new JsonArray() : keyboard);
            body.add("reply_markup", markup);
            api("editMessageText", body, 20);
         } catch (Exception var6) {
         }
      });
   }

   private static String onOff(boolean v) {
      return v ? "вкл" : "выкл";
   }

   private static boolean isMutedNow() {
      return System.currentTimeMillis() < mutedUntil;
   }

   private static String muteLabel() {
      if (!isMutedNow()) {
         return "\ud83d\udd15 Тишина 30 мин";
      }

      long mins = Math.max(1L, (mutedUntil - System.currentTimeMillis() + 59999L) / 60000L);
      return "\ud83d\udd14 Снять тишину (" + mins + "м)";
   }

   private static String panelText() {
      return panelText("home");
   }

   private static String panelText(String page) {
      Config c = cfg();
      long ok = c.providers.stream().filter(p -> p.on && !p.key.isBlank()).count();
      Stats.Data d = Stats.get();
      int saved = PanicMode.savedMessageCount();
      boolean muted = isMutedNow();
      String muteLine = muted
         ? "\ud83d\udd15 Тишина ещё " + Math.max(1L, (mutedUntil - System.currentTimeMillis() + 59999L) / 60000L) + " мин"
         : "\ud83d\udd14 Уведомления идут";

      return switch (page) {
         case "guard" -> {
            StringBuilder sb = new StringBuilder();
            sb.append("\ud83d\udee1 Демка и OBS\n━━━━━━━━━━━━━━━━━━\n");
            sb.append("Состояние: ")
               .append(DiscordGuard.isSharing() ? "\ud83d\udd34 АКТИВЕН (" + DiscordGuard.source() + ")" : "⚪ захват не обнаружен")
               .append("\n");
            sb.append("Окно WDA: ").append(WinCapture.lastStatus()).append("\n");
            sb.append("Оверлей сейчас: ").append(StealthOverlay.isOpen() ? "открыт (" + StealthOverlay.windowSizeSummary() + ")" : "закрыт").append("\n\n");
            sb.append("• Скрытие окна: ")
               .append(onOff(c.hide_on_capture))
               .append(" (")
               .append(c.stealth_only_on_share ? "только на демке" : "всегда скрытое")
               .append(")\n");
            sb.append("• Discord: ")
               .append(onOff(c.auto_hide_on_discord_share))
               .append(" · OBS: ")
               .append(onOff(c.auto_hide_on_obs))
               .append(" · Браузеры: ")
               .append(onOff(c.auto_hide_on_any_capture))
               .append("\n");
            sb.append("• Оставлять окно WDA: ")
               .append(onOff(c.keep_stealth_overlay_on_share))
               .append(" · Авто-возврат: ")
               .append(onOff(c.auto_restore_after_share))
               .append("\n");
            sb.append("• Скрытых [AI]-сообщений в RAM: ").append(saved);
            yield sb.toString();
         }
         case "base" -> {
            StringBuilder sb = new StringBuilder();
            sb.append("\ud83d\udcda База знаний и вопросы\n━━━━━━━━━━━━━━━━━━\n");
            sb.append("Записей в базе: ").append(Knowledge.entries()).append("\n");
            sb.append("Пробелов: ").append(Gaps.top().size()).append(" · Ждут решения: ").append(Learner.PENDING.size()).append("\n");
            sb.append("Уверенных к отправке: ").append(ChatListener.sureReady().size()).append("\n");
            sb.append("В очереди: ")
               .append(ChatListener.queueSize())
               .append(" · Всего: ")
               .append(d.questions)
               .append(" · Отв: ")
               .append(d.answered)
               .append(" · Без отв: ")
               .append(d.noAnswer)
               .append("\n\n");
            sb.append("Выберите действие ниже:");
            yield sb.toString();
         }
         case "ai" -> {
            StringBuilder sb = new StringBuilder();
            sb.append("\ud83e\udd16 ИИ и чат\n━━━━━━━━━━━━━━━━━━\n");
            sb.append("Бот: ").append(c.enabled ? "\ud83d\udfe2 работает" : "\ud83d\udd34 выключен").append("\n");
            sb.append("Режим ответов: ").append(c.auto() ? "⚡ авто" : "✋ подсказки").append("\n");
            sb.append("Размышления (thinking): ").append(onOff(c.thinking)).append("\n");
            sb.append("Активных нейросетей: ").append(ok).append("\n");
            sb.append("В очереди: ").append(ChatListener.queueSize()).append(" · Ошибок сегодня: ").append(d.errors).append("\n\n");
            sb.append("Редактор меняет базу по вашим фразам, чат — просто общение.");
            yield sb.toString();
         }
         case "more" -> {
            StringBuilder sb = new StringBuilder();
            sb.append("⚙ Прочее и обновления\n━━━━━━━━━━━━━━━━━━\n");
            sb.append("Версия: v")
               .append(Updater.currentVersion())
               .append(
                  Updater.hasStaged()
                     ? " (готова v" + Updater.stagedVersion() + ")"
                     : (Updater.hasUpdate() ? " (новая v" + Updater.latestVersion() + ")" : " (актуальна)")
               )
               .append("\n");
            sb.append("Авто-обновление: ").append(c.autoUpdate() ? "вкл (скачивает само)" : "только уведомления").append("\n");
            sb.append("Звук в игре: ").append(onOff(c.sound)).append("\n");
            sb.append(muteLine).append("\n");
            sb.append("Скрытых [AI]-сообщений в RAM: ").append(saved);
            yield sb.toString();
         }
         default -> {
            StringBuilder sb = new StringBuilder();
            sb.append("✦ AI Helper · v").append(Updater.currentVersion()).append("\n━━━━━━━━━━━━━━━━━━\n");
            sb.append(c.enabled ? "\ud83d\udfe2 Работает" : "\ud83d\udd34 Выключен")
               .append(" · ")
               .append(c.auto() ? "⚡ Авто" : "✋ Подсказки")
               .append(" · \ud83e\udde0 ")
               .append(onOff(c.thinking))
               .append("\n");
            if (DiscordGuard.isSharing()) {
               sb.append("\ud83d\udd34 ЗАХВАТ АКТИВЕН: ").append(DiscordGuard.source()).append("\n");
            } else {
               sb.append("\ud83d\udee1 Защита: ")
                  .append(onOff(c.hide_on_capture))
                  .append(" (")
                  .append(c.stealth_only_on_share ? "только демка" : "всегда")
                  .append(")\n");
            }

            sb.append("\ud83d\udcfa Discord: ")
               .append(onOff(c.auto_hide_on_discord_share))
               .append(" · \ud83c\udfac OBS: ")
               .append(onOff(c.auto_hide_on_obs))
               .append(" · \ud83c\udfa5 Бр.: ")
               .append(onOff(c.auto_hide_on_any_capture))
               .append("\n\n");
            sb.append("\ud83d\udcda База: ")
               .append(Knowledge.entries())
               .append(" · \ud83d\udd73 ")
               .append(Gaps.top().size())
               .append(" · \ud83d\udca1 ")
               .append(Learner.PENDING.size())
               .append("\n");
            sb.append("\ud83d\udcac Очередь: ")
               .append(ChatListener.queueSize())
               .append(" · Вопр: ")
               .append(d.questions)
               .append(" · Отв: ")
               .append(d.answered)
               .append(" · Ош: ")
               .append(d.errors)
               .append("\n");
            sb.append("\ud83e\udde9 ИИ: ").append(ok).append(" · ").append(muteLine).append(" · \ud83d\udd0a ").append(onOff(c.sound));
            if (Updater.hasStaged()) {
               sb.append("\n\n✅ Обнова v").append(Updater.stagedVersion()).append(" готова — перезапустите MC.");
            } else if (Updater.hasUpdate()) {
               sb.append("\n\n\ud83c\udd95 Доступна v").append(Updater.latestVersion());
            }

            yield sb.toString();
         }
      };
   }

   private static JsonArray panelKeyboard(String page) {
      Config c = cfg();
      int saved = PanicMode.savedMessageCount();
      int pending = Learner.PENDING.size();

      return switch (page) {
         case "guard" -> rows(
            new JsonObject[]{
               btn(c.hide_on_capture ? "\ud83d\udee1 Скрытие: вкл" : "\ud83d\udee1 Скрытие: выкл", "m:guard:capture"),
               btn(c.stealth_only_on_share ? "\ud83c\udfad Только демка" : "\ud83c\udfad Всегда скрытое", "m:guard:onlyshare")
            },
            new JsonObject[]{
               btn(c.auto_hide_on_discord_share ? "\ud83d\udcfa Discord: вкл" : "\ud83d\udcfa Discord: выкл", "m:guard:discord"),
               btn(c.auto_hide_on_obs ? "\ud83c\udfac OBS: вкл" : "\ud83c\udfac OBS: выкл", "m:guard:obs")
            },
            new JsonObject[]{
               btn(c.auto_hide_on_any_capture ? "\ud83c\udfa5 Браузеры: вкл" : "\ud83c\udfa5 Браузеры: выкл", "m:guard:anycap"),
               btn(c.keep_stealth_overlay_on_share ? "\ud83e\ude9f Окно WDA: вкл" : "\ud83e\ude9f Окно WDA: выкл", "m:guard:keepwda")
            },
            new JsonObject[]{
               btn(c.auto_restore_after_share ? "↩ Авто-возврат: вкл" : "↩ Авто-возврат: выкл", "m:guard:arestore"),
               btn("\ud83e\ude7a Диагн. /diag", "m:guard:cdiag")
            },
            new JsonObject[]{btn("\ud83e\uddf9 Паника + чат", "m:guard:panic"), btn(saved > 0 ? "↩ Вернуть (" + saved + ")" : "↩ Вернуть", "m:guard:restore")},
            new JsonObject[]{btn("◀ В меню", "m:sec:home"), btn("\ud83d\udd04 Обновить", "m:sec:guard")}
         );
         case "base" -> rows(
            new JsonObject[]{btn("\ud83d\udccb Последние", "m:base:last"), btn("\ud83d\udca1 Предложения (" + pending + ")", "m:base:pending")},
            new JsonObject[]{btn("\ud83d\udd73 Пробелы", "m:base:gaps"), btn("✅ Уверенные", "m:base:sure")},
            new JsonObject[]{btn("\ud83d\udd0e Поиск", "m:base:find"), btn("✏ Добавить В|О", "m:base:add")},
            new JsonObject[]{btn("\ud83c\udf10 Вики", "m:base:wiki"), btn("\ud83d\udce4 Для DeepSeek", "m:base:questions")},
            new JsonObject[]{btn("◀ В меню", "m:sec:home"), btn("\ud83d\udcca Статистика", "m:base:stats")}
         );
         case "ai" -> rows(
            new JsonObject[]{
               btn(c.thinking ? "\ud83e\udde0 Мысли: вкл" : "\ud83e\udde0 Мысли: выкл", "m:ai:think"),
               btn(c.auto() ? "✋ Подсказки" : "⚡ Авто-ответ", "m:ai:auto")
            },
            new JsonObject[]{btn("\ud83e\udd16 Редактор ИИ", "m:ai:ai"), btn("\ud83d\udcad Чат с ИИ", "m:ai:chat")},
            new JsonObject[]{btn("\ud83d\udcac Чат игры", "m:ai:log"), btn("\ud83d\udcca Отчёт", "m:ai:stats")},
            new JsonObject[]{btn("◀ В меню", "m:sec:home"), btn("\ud83d\udd04 Обновить", "m:sec:ai")}
         );
         case "more" -> rows(
            new JsonObject[]{btn("\ud83d\udce6 Обновление", "m:more:update"), btn("\ud83d\udd0d Проверить обн.", "m:more:ucheck")},
            new JsonObject[]{btn(c.sound ? "\ud83d\udd0a Звук: вкл" : "\ud83d\udd07 Звук: выкл", "m:more:sound"), btn(muteLabel(), "m:more:mute")},
            new JsonObject[]{btn("\ud83d\udcbe Копия настроек", "m:more:backup"), btn("\ud83d\udce4 Файл базы", "m:more:export")},
            new JsonObject[]{btn("❓ Справка", "m:more:help"), btn("◀ В меню", "m:sec:home")}
         );
         default -> rows(
            new JsonObject[]{
               btn(c.enabled ? "\ud83d\udd34 Выключить" : "\ud83d\udfe2 Включить", "m:home:bot"), btn(c.auto() ? "✋ Подсказки" : "⚡ Авто-ответ", "m:home:auto")
            },
            new JsonObject[]{
               btn("\ud83d\udee1 Демка и OBS", "m:sec:guard"),
               btn(pending > 0 ? "\ud83d\udcda База (" + pending + ")" : "\ud83d\udcda База и вопросы", "m:sec:base")
            },
            new JsonObject[]{
               btn("\ud83e\udd16 ИИ и чат", "m:sec:ai"),
               btn(!Updater.hasUpdate() && !Updater.hasStaged() ? "⚙ Прочее и обнова" : "⚙ Прочее • Обн!", "m:sec:more")
            },
            new JsonObject[]{
               btn("\ud83e\uddf9 Паника + чат", "m:home:panic"),
               btn(saved > 0 ? "↩ Вернуть (" + saved + ")" : "\ud83d\udcca Статистика", saved > 0 ? "m:home:restore" : "m:home:stats")
            },
            new JsonObject[]{btn(muteLabel(), "m:home:mute"), btn("\ud83d\udd04 Обновить", "m:sec:home")}
         );
      };
   }

   private static String updateStatusText() {
      Config c = cfg();
      StringBuilder sb = new StringBuilder("\ud83d\udce6 Обновление AI Helper\n━━━━━━━━━━━━━━\n");
      sb.append("Текущая: v").append(Updater.currentVersion()).append("\n");
      if (!Updater.latestVersion().isBlank()) {
         sb.append("Последняя на GitHub: v").append(Updater.latestVersion()).append("\n");
      }

      sb.append("Статус: ").append(Updater.status()).append("\n");
      sb.append("Режим авто-обновления: ").append(c.autoUpdate() ? "вкл (скачивает само)" : "только уведомления").append("\n");
      if (Updater.hasStaged()) {
         sb.append("\n✅ Готово к установке: v").append(Updater.stagedVersion()).append(" — закройте и снова откройте Minecraft.\n");
      }

      if (!Updater.latestUrl().isBlank()) {
         sb.append("\n\ud83d\udd17 ").append(Updater.latestUrl());
      }

      String notes = Updater.latestNotes();
      if (notes != null && !notes.isBlank()) {
         String trimmed = notes.strip();
         if (trimmed.length() > 900) {
            trimmed = trimmed.substring(0, 900) + "...";
         }

         sb.append("\n\n\ud83d\udcdd Изменения:\n").append(trimmed);
      }

      return sb.toString();
   }

   private static JsonArray updateKeyboard() {
      Config c = cfg();
      List<JsonObject[]> r = new ArrayList();
      if (Updater.hasUpdate() && !Updater.hasStaged()) {
         r.add(new JsonObject[]{btn("\ud83d\udd0d Проверить снова", "m:ucheck"), btn("⬇ Скачать и подготовить", "m:udl")});
      } else {
         r.add(new JsonObject[]{btn("\ud83d\udd0d Проверить сейчас", "m:ucheck"), btn("⬇ Перепроверить и скачать", "m:udl")});
      }

      r.add(new JsonObject[]{btn(c.autoUpdate() ? "\ud83d\udd04 Авто-обн.: вкл" : "\ud83d\udd04 Авто-обн.: выкл", "m:uauto"), btn("◀ К прочему", "m:sec:more")});
      r.add(new JsonObject[]{btn("\ud83c\udfe0 В меню", "m:sec:home")});
      return rows((JsonObject[][])r.toArray(new JsonObject[0][]));
   }

   private static void showUpdateCard(Integer editId) {
      if (editId != null) {
         edit(editId, updateStatusText(), updateKeyboard());
      } else {
         send0(cfg().tg_chat, updateStatusText(), updateKeyboard(), null);
      }
   }

   private static void runUpdateCheckAsync(boolean autoDownload) {
      CompletableFuture.runAsync(() -> {
         Updater.checkNow(autoDownload);
         long deadline = System.currentTimeMillis() + 30000L;

         while (Updater.busy() && System.currentTimeMillis() < deadline) {
            try {
               Thread.sleep(300L);
            } catch (InterruptedException e) {
               Thread.currentThread().interrupt();
               return;
            }
         }

         showUpdateCard(null);
      });
   }

   private static void runUpdateDownloadAsync() {
      CompletableFuture.runAsync(() -> {
         Updater.downloadStaged();
         long deadline = System.currentTimeMillis() + 75000L;

         while (Updater.busy() && System.currentTimeMillis() < deadline) {
            try {
               Thread.sleep(400L);
            } catch (InterruptedException e) {
               Thread.currentThread().interrupt();
               return;
            }
         }

         showUpdateCard(null);
      });
   }

   private static void showPanel(Integer editId) {
      showPanel(editId, "home");
   }

   private static void showPanel(Integer editId, String page) {
      String safePage = page != null && !page.isBlank() ? page : "home";
      if (editId != null) {
         edit(editId, panelText(safePage), panelKeyboard(safePage));
      } else {
         send0(cfg().tg_chat, panelText(safePage), panelKeyboard(safePage), null);
      }
   }

   private static void panelAction(String rawAction, int messageId) {
      if (rawAction.startsWith("sec:")) {
         showPanel(messageId, rawAction.substring(4));
      } else {
         String page = "home";
         String action = rawAction;
         int colon = rawAction.indexOf(58);
         if (colon > 0) {
            page = rawAction.substring(0, colon);
            action = rawAction.substring(colon + 1);
         }

         Config c = cfg();

         try {
            switch (action) {
               case "bot":
                  c.enabled = !c.enabled;
                  break;
               case "auto":
                  c.mode = c.auto() ? "suggest" : "auto";
                  break;
               case "think":
                  c.thinking = !c.thinking;
                  break;
               case "capture":
                  c.hide_on_capture = !c.hide_on_capture;
                  if (c.hide_on_capture && (!c.stealth_only_on_share || DiscordGuard.isSharing())) {
                     Toasts.clear();
                  }
                  break;
               case "onlyshare":
                  c.stealth_only_on_share = !c.stealth_only_on_share;
                  if (!c.stealth_only_on_share) {
                     Toasts.clear();
                  }
                  break;
               case "discord":
                  c.auto_hide_on_discord_share = !c.auto_hide_on_discord_share;
                  break;
               case "obs":
                  c.auto_hide_on_obs = !c.auto_hide_on_obs;
                  break;
               case "anycap":
                  c.auto_hide_on_any_capture = !c.auto_hide_on_any_capture;
                  break;
               case "keepwda":
                  c.keep_stealth_overlay_on_share = !c.keep_stealth_overlay_on_share;
                  break;
               case "arestore":
                  c.auto_restore_after_share = !c.auto_restore_after_share;
                  break;
               case "cdiag":
                  CompletableFuture.runAsync(
                     () -> send0(cfg().tg_chat, "\ud83e\ude7a Диагностика демки / OBS (также в latest.log):\n" + DiscordGuard.logDiagnosticsNow(), null, null)
                  );
                  break;
               case "panic":
                  PanicMode.activate();
                  send0(cfg().tg_chat, "\ud83e\uddf9 Мод выключен, окно закрыто и [AI]-сообщения убраны из чата.", null, null);
                  break;
               case "restore":
                  Minecraft mc = Minecraft.getInstance();
                  PanicMode.restore(mc);
                  int n = PanicMode.restoreSavedMessages();
                  send0(cfg().tg_chat, "↩ Мод включён. Возвращено сообщений: " + n, null, null);
                  break;
               case "update":
                  showUpdateCard(messageId);
                  return;
               case "ucheck":
                  send0(cfg().tg_chat, "\ud83d\udd0d Проверяю обновления на GitHub Releases...", null, null);
                  runUpdateCheckAsync(false);
                  return;
               case "udl":
                  send0(cfg().tg_chat, "⬇ Проверяю и готовлю обновление (SHA-256)...", null, null);
                  runUpdateDownloadAsync();
                  return;
               case "uauto":
                  c.update_mode = c.autoUpdate() ? "notify" : "auto";
                  Config.save();
                  showUpdateCard(messageId);
                  return;
               case "sound":
                  c.sound = !c.sound;
                  break;
               case "mute":
                  mutedUntil = isMutedNow() ? 0L : System.currentTimeMillis() + 1800000L;
                  break;
               case "last":
                  reply(command("/last"));
                  break;
               case "pending":
                  reply(command("/pending"));
                  break;
               case "gaps":
                  reply(command("/gaps"));
                  break;
               case "sure":
                  reply(command("/sure"));
                  break;
               case "stats":
                  reply(report());
                  break;
               case "log":
                  reply(command("/log"));
                  break;
               case "wiki":
                  reply(command("/wiki"));
                  break;
               case "questions":
                  reply(command("/questions"));
                  break;
               case "backup":
                  reply(command("/backup"));
                  break;
               case "export":
                  reply(command("/export"));
                  break;
               case "help":
                  reply(command("/help"));
                  break;
               case "find":
                  inputMode = "find";
                  reply("\ud83d\udd0e Пришлите слово для поиска по базе.");
                  break;
               case "add":
                  inputMode = "add";
                  reply("✏ Пришлите в формате: вопрос | ответ");
                  break;
               case "ai":
                  inputMode = "ai";
                  reply("\ud83e\udd16 Напишите, что поменять в базе. Следующее сообщение уйдёт в редактор.");
                  break;
               case "chat":
                  inputMode = "chat";
                  reply("\ud83d\udcad Напишите вопрос, следующее сообщение уйдёт ИИ.");
            }

            Config.save();
         } catch (Exception e) {
            reply("Ошибка: " + e.getMessage());
         }

         showPanel(messageId, page);
      }
   }

   private static String callback(String data) {
      String[] p = data.split(":", 2);
      if (p.length < 2) {
         return "?";
      }

      if (p[0].equals("po")) {
         String[] parts = p[1].split(":");

         for (Learner.Proposal pr : List.copyOf(Learner.PENDING)) {
            if ((pr.question() + "|" + pr.answer()).hashCode() == Integer.parseInt(parts[0])) {
               int idx = Integer.parseInt(parts[1]);
               if (idx >= 0 && idx < pr.options().size()) {
                  Learner.PENDING.remove(pr);

                  try {
                     if (Knowledge.set((String)pr.options().get(idx), pr.answer())) {
                        Stats.learned();
                     }

                     return "✅ Записано: " + (String)pr.options().get(idx);
                  } catch (Exception e) {
                     return "Ошибка: " + e.getMessage();
                  }
               }

               return "?";
            }
         }

         return "Уже обработано";
      } else if (!p[0].equals("pa") && !p[0].equals("pd")) {
         ChatListener.Entry e = ChatListener.find(Integer.parseInt(p[1]));
         if (e == null) {
            return "Вопрос уже удалён";
         }

         switch (p[0]) {
            case "s":
               if (e.status == ChatListener.Status.SENT) {
                  return "✅ Уже отправлено";
               }

               ChatListener.sendNow(e);
               return e.status == ChatListener.Status.SENT ? "✅ Отправлено в игру" : "⚠ Нет ответа для отправки или нет подключения";
            case "r":
               ChatListener.regenerate(e);
               return "\ud83d\udd04 Спрашиваю ИИ заново, новый ответ придёт отдельно";
            case "i":
               if (!cfg().ignore_nicks.contains(e.nick)) {
                  cfg().ignore_nicks.add(e.nick);
               }

               Config.save();
               return "\ud83d\udeab " + e.nick + " в игноре";
            default:
               return "?";
         }
      } else {
         for (Learner.Proposal pr : List.copyOf(Learner.PENDING)) {
            if ((pr.question() + "|" + pr.answer()).hashCode() == Integer.parseInt(p[1])) {
               Learner.PENDING.remove(pr);
               if (p[0].equals("pd")) {
                  return "✖ Отклонено";
               }

               try {
                  if (Knowledge.set(pr.question(), pr.answer())) {
                     Stats.learned();
                  }

                  return "✅ Добавлено в базу";
               } catch (Exception e) {
                  return "Ошибка: " + e.getMessage();
               }
            }
         }

         return "Уже обработано";
      }
   }

   private static String command(String text) {
      if (!text.startsWith("/")) {
         return "Команды: /help";
      }

      String[] parts = text.split("\\s+", 2);
      String cmd = parts[0].toLowerCase().replaceAll("@.*", "");
      String arg = parts.length > 1 ? parts[1].strip() : "";
      Config c = cfg();

      try {
         switch (cmd) {
            case "/menu":
            case "/panel":
               showPanel(null);
               return "";
            case "/mute":
               int min = 30;

               try {
                  min = arg.isEmpty() ? 30 : Math.max(0, Math.min(1440, Integer.parseInt(arg)));
               } catch (NumberFormatException var13) {
               }

               mutedUntil = min == 0 ? 0L : System.currentTimeMillis() + min * 60000L;
               return min == 0 ? "\ud83d\udd14 Уведомления включены." : "\ud83d\udd15 Тишина на " + min + " мин. Команды работают как обычно.";
            case "/report":
               return report();
            case "/log":
               StringBuilder sb = new StringBuilder("\ud83d\udcac Последние строки чата:\n");
               int n = 0;

               for (ChatListener.RawLine r : ChatListener.RAW) {
                  if (n++ >= 12) {
                     break;
                  }

                  sb.append(r.text()).append("\n");
               }

               return n == 0 ? "Чат пока пуст." : sb.toString();
            case "/wiki":
               if (Wiki.running) {
                  return "Уже идёт: " + Wiki.status;
               } else {
                  if (arg.equalsIgnoreCase("base")) {
                     Wiki.start(Wiki.Mode.BASE);
                     return "\ud83c\udf10 Проверяю записи базы по вики. Расхождения придут как предложения.";
                  }

                  Wiki.start(Wiki.Mode.GAPS);
                  return "\ud83c\udf10 Ищу в вики ответы на вопросы игроков без ответа. (/wiki base - проверить саму базу)";
               }
            case "/questions": {
               int n = QuestionsIO.export(arg.equalsIgnoreCase("all"));
               if (n == 0) {
                  return "Вопросов без ответа нет.";
               }

               sendFile(QuestionsIO.exportFile());
               return "Вопросов в файле: "
                  + n
                  + ". Промпт для DeepSeek уже внизу файла. Ответы потом верните через «Импорт из буфера» в меню или файлом import.txt (папка config/aihelper).";
            }
            case "/reject":
               int count = Learner.PENDING.size();
               Learner.PENDING.clear();
               return "Отклонено предложений: " + count;
            case "/export":
               sendFile(Config.dir().resolve("knowledge.txt"));
               return "";
            case "/sure":
               List<ChatListener.Entry> list = ChatListener.sureReady();
               if (list.isEmpty()) {
                  return "Уверенных неотправленных ответов нет.";
               }

               for (int i = 0; i < Math.min(5, list.size()); i++) {
                  entry((ChatListener.Entry)list.get(i));
               }

               return "Уверенных ответов: " + list.size() + ". Отправить сразу все: /sendsure (по 2.5 с, не больше 10 за раз).";
            case "/sendsure": {
               int n = ChatListener.sendSure(10);
               return n == 0 ? "Нечего отправлять." : "\ud83d\udce4 Отправляю уверенные ответы: " + n;
            }
            case "/start":
            case "/help":
               if (cmd.equals("/start")) {
                  sendKeyboard();
               }

               return "Панель: /menu. Команды:\n/mute 30 - тишина на N минут (0 - выключить)\n/report - отчёт\n/log - чат игры\n/wiki - ответы из вики на вопросы без ответа (/wiki base - проверка базы)\n/questions - вопросы без ответа для DeepSeek (/questions all - вся база и все вопросы)\n/reject - отклонить все предложения\n/sure - уверенные ответы, /sendsure - отправить их\n/export - файл базы\n/status - состояние\n/auto on|off - авто-ответ\n/bot on|off - бот в игре\n/thinking on|off - размышления\n/capture on|off - скрытие окна на демке\n/stealthmode onlyshare|always - скрытое окно только на демке или всегда\n/discord on|off - авто-скрытие при демке в Discord\n/obs on|off - авто-скрытие при записи/стриме/повторе в OBS\n/anycapture on|off - скрытие также при браузере / Zoom\n/keepoverlay on|off - оставлять окно WDA на демке\n/autorestore on|off - авто-возврат чата и окна после демки\n/diag - диагностика демки / OBS\n/panic - выключить мод и очистить чат\n/restore - вернуть мод и сообщения\n/update [check|download|auto on|off] - обновления\n/last - последние вопросы\n/pending - предложения в базу\n/gaps - чего нет в базе\n/find слово - поиск по базе\n/add вопрос | ответ - добавить или заменить\n/del вопрос - удалить\n/undo - отменить правку базы\n/ai текст - редактор базы через ИИ\n/chat текст - просто поговорить с ИИ\n/stats - статистика\n/backup - копия настроек\n\nМожно ответить на сообщение с вопросом своим текстом: он уйдёт игроку и запишется в базу.";
            case "/id":
               return "Ваш ID: " + c.tg_chat;
            case "/status":
               return "Бот: "
                  + (c.enabled ? "включён" : "выключен")
                  + "\nРежим: "
                  + (c.auto() ? "авто" : "подсказки")
                  + "\nРазмышления: "
                  + (c.thinking ? "да" : "нет")
                  + "\nСкрытие окна на демке: "
                  + onOff(c.hide_on_capture)
                  + " ("
                  + (c.stealth_only_on_share ? "только на демке" : "всегда скрытое")
                  + ", "
                  + WinCapture.lastStatus()
                  + ")\nАвто-скрытие Discord: "
                  + onOff(c.auto_hide_on_discord_share)
                  + "\nАвто-скрытие OBS: "
                  + onOff(c.auto_hide_on_obs)
                  + "\nБраузеры / Zoom: "
                  + onOff(c.auto_hide_on_any_capture)
                  + (DiscordGuard.isSharing() ? "\n● ЗАХВАТ АКТИВЕН: " + DiscordGuard.source() : "")
                  + "\nОкно WDA на демке: "
                  + onOff(c.keep_stealth_overlay_on_share)
                  + "\nАвто-возврат после демки: "
                  + onOff(c.auto_restore_after_share)
                  + "\nВерсия: v"
                  + Updater.currentVersion()
                  + (Updater.latestVersion().isBlank() ? "" : " (последняя: v" + Updater.latestVersion() + ")")
                  + "\nОбновление: "
                  + Updater.status()
                  + "\nВ очереди: "
                  + ChatListener.queueSize()
                  + "\nЗаписей в базе: "
                  + Knowledge.entries()
                  + "\nЖдут решения: "
                  + Learner.PENDING.size()
                  + "\nНейросетей включено: "
                  + c.providers.stream().filter(px -> px.on && !px.key.isBlank()).count();
            case "/auto":
               return flag(arg, v -> c.mode = v ? "auto" : "suggest", "Авто-ответ");
            case "/bot":
               return flag(arg, v -> c.enabled = v, "Бот");
            case "/thinking":
               return flag(arg, v -> c.thinking = v, "Размышления");
            case "/capture":
               return flag(arg, v -> {
                  c.hide_on_capture = v;
                  if (v && (!c.stealth_only_on_share || DiscordGuard.isSharing())) {
                     Toasts.clear();
                  }
               }, "Скрытие окна на демке");
            case "/stealthmode":
               String m = arg.toLowerCase(Locale.ROOT);
               if (!m.equals("onlyshare") && !m.equals("share") && !m.equals("on")) {
                  if (!m.equals("always") && !m.equals("off")) {
                     return "Сейчас: "
                        + (c.stealth_only_on_share ? "onlyshare (только на демке)" : "always (всегда скрытое)")
                        + "\nИспользование: /stealthmode onlyshare|always";
                  }

                  c.stealth_only_on_share = false;
                  Toasts.clear();
                  Config.save();
                  return "Режим скрытия: всегда открывать скрытое окно WDA.";
               }

               c.stealth_only_on_share = true;
               Config.save();
               return "Режим скрытия: только во время демки (вне демки — обычное меню в игре).";
            case "/discord":
               return flag(arg, v -> c.auto_hide_on_discord_share = v, "Авто-скрытие при демке в Discord");
            case "/obs":
               return flag(arg, v -> c.auto_hide_on_obs = v, "Авто-скрытие при OBS (запись/стрим/камера/повтор)");
            case "/anycapture":
               return flag(arg, v -> c.auto_hide_on_any_capture = v, "Авто-скрытие при браузере / Zoom");
            case "/keepoverlay":
               return flag(arg, v -> c.keep_stealth_overlay_on_share = v, "Оставлять окно WDA на демке");
            case "/autorestore":
               return flag(arg, v -> c.auto_restore_after_share = v, "Авто-возврат после демки");
            case "/diag":
               CompletableFuture.runAsync(
                  () -> send0(cfg().tg_chat, "\ud83e\ude7a Диагностика демки (также в latest.log):\n" + DiscordGuard.logDiagnosticsNow(), null, null)
               );
               return "";
            case "/panic":
               PanicMode.activate();
               return "\ud83e\uddf9 Мод выключен, окно закрыто и [AI]-сообщения убраны из чата.";
            case "/restore": {
               PanicMode.restore(Minecraft.getInstance());
               int n = PanicMode.restoreSavedMessages();
               return "↩ Мод включён. Возвращено сообщений: " + n;
            }
            case "/update":
               String sub = arg.toLowerCase(Locale.ROOT);
               if (sub.equals("check")) {
                  runUpdateCheckAsync(false);
                  return "\ud83d\udd0d Проверяю обновления на GitHub Releases...";
               } else {
                  if (!sub.equals("download") && !sub.equals("dl")) {
                     if (sub.startsWith("auto")) {
                        String val = sub.length() > 4 ? sub.substring(4).strip() : "";
                        if (val.isEmpty()) {
                           return "Режим авто-обновления: " + onOff(c.autoUpdate()) + ". Переключить: /update auto on|off";
                        }

                        return flag(val, v -> c.update_mode = v ? "auto" : "notify", "Авто-обновление");
                     }

                     showUpdateCard(null);
                     return "";
                  }

                  runUpdateDownloadAsync();
                  return "⬇ Проверяю и готовлю обновление (SHA-256)...";
               }
            case "/last": {
               int n = 0;

               for (int i = ChatListener.LOG.size() - 1; i >= 0 && n < 5; n++) {
                  entry((ChatListener.Entry)ChatListener.LOG.get(i));
                  i--;
               }

               return n == 0 ? "Вопросов пока нет." : "";
            }
            case "/pending":
               for (Learner.Proposal p : List.copyOf(Learner.PENDING)) {
                  proposal(p);
               }

               return Learner.PENDING.isEmpty() ? "Предложений нет." : "";
            case "/gaps": {
               StringBuilder sb = new StringBuilder("Нет в базе (по частоте):\n");
               int n = 0;

               for (Gaps.Gap g : Gaps.top()) {
                  if (n++ >= 10) {
                     break;
                  }

                  sb.append(g.count).append("x ").append(g.question).append('\n');
               }

               return n == 0 ? "Пробелов пока нет." : sb.toString();
            }
            case "/find": {
               String needle = Knowledge.normalize(arg);
               StringBuilder sb = new StringBuilder();
               int n = 0;

               for (String[] p : Knowledge.pairs()) {
                  if (Knowledge.normalize(p[0] + " " + p[1]).contains(needle)) {
                     if (n++ >= 6) {
                        break;
                     }

                     sb.append("В: ").append(p[0]).append("\nО: ").append(p[1]).append("\n\n");
                  }
               }

               return needle.isEmpty() ? "Напишите: /find слово" : (n == 0 ? "Не найдено." : sb.toString());
            }
            case "/add":
            case "/edit":
               int bar = arg.indexOf(124);
               if (bar >= 1 && bar != arg.length() - 1) {
                  if (Knowledge.set(arg.substring(0, bar).strip(), arg.substring(bar + 1).strip())) {
                     Stats.learned();
                  }

                  return "Записано.";
               }

               return "Формат: /add вопрос | ответ";
            case "/del":
               return arg.isEmpty() ? "Формат: /del вопрос" : (Knowledge.delete(arg) ? "Удалено." : "Такого вопроса нет.");
            case "/undo":
               return Knowledge.undo() ? "Последняя правка отменена." : "Отменять нечего.";
            case "/ai":
               Assistant.send(Assistant.Mode.EDITOR, arg, Tg::reply);
               return arg.isEmpty() ? "Формат: /ai что поменять" : "Думаю...";
            case "/chat":
               Assistant.send(Assistant.Mode.CHAT, arg, Tg::reply);
               return arg.isEmpty() ? "Формат: /chat вопрос" : "Думаю...";
            case "/stats":
               Stats.Data d = Stats.get();
               return "Вопросов: "
                  + d.questions
                  + "\nОтветов: "
                  + d.answered
                  + "\nОтправлено: "
                  + d.sent
                  + "\nБез ответа: "
                  + d.noAnswer
                  + "\nОшибок: "
                  + d.errors
                  + "\nВыучено: "
                  + d.learned
                  + "\nОценки: "
                  + d.ratedGood
                  + " верно, "
                  + d.ratedBad
                  + " неверно";
            case "/backup":
               return "Копия: " + Backup.create().getFileName() + " (папка config/aihelper/backups)";
            default:
               return "Не знаю такой команды. /help";
         }
      } catch (Exception e) {
         return "Ошибка: " + e.getMessage();
      }
   }

   private static String flag(String arg, Consumer<Boolean> set, String name) {
      boolean on;
      if (!arg.equalsIgnoreCase("on") && !arg.equals("1") && !arg.equalsIgnoreCase("вкл")) {
         if (!arg.equalsIgnoreCase("off") && !arg.equals("0") && !arg.equalsIgnoreCase("выкл")) {
            return "Напишите on или off.";
         }

         on = false;
      } else {
         on = true;
      }

      set.accept(on);
      Config.save();
      return name + (on ? " включён." : " выключен.");
   }
}
