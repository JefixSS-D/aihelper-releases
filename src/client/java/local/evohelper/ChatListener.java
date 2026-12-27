package local.evohelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.SuggestCommand;
import net.minecraft.network.chat.HoverEvent.ShowText;

public final class ChatListener {
   public static final String MARK = "[AI] ";
   private static final int MAX_LOG = 300;
   private static final int MAX_RAW = 1000;
   private static final Pattern CONTEXT_PRONOUN = Pattern.compile(
      "(?iu)(?<![\\p{L}\\p{N}_])(он|она|оно|они|его|ее|её|их|ему|ей|им|ним|ней|этот|эта|это|эти|этого|этой|этим|этом|тот|та|то|те|того|той|такой|такая|такое|такие|там|туда|оттуда|тут|сюда)(?![\\p{L}\\p{N}_])"
   );
   public static final List<ChatListener.Entry> LOG = new ArrayList();
   public static final Deque<ChatListener.RawLine> RAW = new ArrayDeque();
   private static final Map<String, Long> LAST_BY_NICK = new HashMap();
   private static final Deque<Long> AUTO_TIMES = new ArrayDeque();
   private static final Deque<ChatListener.Entry> QUEUE = new ArrayDeque();
   private static int inFlight = 0;
   private static int nextId = 1;
   private static final ScheduledExecutorService LATER = Executors.newSingleThreadScheduledExecutor(r -> {
      Thread t = new Thread(r, "evohelper-send");
      t.setDaemon(true);
      return t;
   });

   private ChatListener() {
   }

   public static void onLine(Component message) {
      if (AuthManager.isUnlocked() && !Config.get().safe_mode) {
         try {
            handle(message.getString());
         } catch (Exception e) {
            EvoHelperClient.LOG.warn("Ошибка обработки строки чата: {}", e.toString());
         }
      }
   }

   private static void handle(String line) {
      // клан из чата — парсер EvoChat (ник [клан] [уровень]:), пишем сразу в базу
      if (line != null) {
         try {
            local.evohelper.evo.ClanChatParser.parse(line);
         } catch (Throwable ignored) {
         }
      }
      if (line != null && !line.isBlank() && !line.startsWith("[AI] ")) {
         Config cfg = Config.get();
         if (!cfg.safe_mode && cfg.enabled) {
            String nick = null;
            String text = null;

            for (Pattern p : cfg.chatPatterns()) {
               Matcher m = p.matcher(line.strip());
               if (m.matches()) {
                  try {
                     nick = m.group("nick");
                     text = m.group("text");
                  } catch (IllegalArgumentException e) {
                     continue;
                  }

                  if (nick != null && text != null) {
                     break;
                  }
               }
            }

            boolean question = text != null && cfg.looksLikeQuestion(text);
            RAW.addFirst(new ChatListener.RawLine(line, nick, question, text == null ? line : text.strip(), System.currentTimeMillis()));

            while (RAW.size() > 1000) {
               RAW.removeLast();
            }

            if (cfg.enabled && nick != null && text != null && !nick.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) {
               Learner.onPlayerLine(nick, text.strip());
            }

            if (cfg.enabled && nick != null && text != null && question) {
               text = text.strip();
               if (text.length() >= 3 && text.length() <= cfg.max_question_chars) {
                  if (Sanitizer.validNick(nick)) {
                     boolean isLocalMsg = cfg.isLocal(line.substring(0, Math.max(0, line.lastIndexOf(text))));
                     if (cfg.ignore_ads && Sanitizer.isAd(text)) {
                        Stats.filtered(Stats.FilterKind.AD, null);
                        Filter.recordEvent(nick, text, isLocalMsg, Filter.Source.AD, "реклама");
                     } else {
                        Minecraft mc = Minecraft.getInstance();
                        if (mc.player != null) {
                           if (!nick.equalsIgnoreCase(mc.getUser().getName())) {
                              for (String ignored : cfg.ignore_nicks) {
                                 if (nick.equalsIgnoreCase(ignored)) {
                                    return;
                                 }
                              }

                              String matchedRule = Filter.matchedIgnoredPhrase(text);
                              if (matchedRule != null) {
                                 Stats.filtered(Stats.FilterKind.PHRASE, matchedRule);
                                 Filter.recordEvent(nick, text, isLocalMsg, Filter.Source.PHRASE, matchedRule);
                              } else {
                                 long now = System.currentTimeMillis();
                                 Long last = (Long)LAST_BY_NICK.get(nick.toLowerCase(Locale.ROOT));
                                 if (last == null || now - last >= cfg.cooldown_per_player_sec * 1000L) {
                                    String context = buildChatContext();
                                    boolean ctxSensitive = needsContext(text) && !context.isBlank();
                                    Knowledge.Match fast = cfg.fast_answer && !ctxSensitive ? Knowledge.bestMatch(text) : null;
                                    boolean clearQuestion = fast != null && fast.score() * 100.0 >= cfg.fast_threshold;
                                    if (Filter.available() && !clearQuestion) {
                                       String fn = nick;
                                       String ft = text;
                                       String fc = context;
                                       boolean fl = isLocalMsg;
                                       Filter.check(fn, ft, fc, fl, keep -> {
                                          if (keep) {
                                             accept(fn, ft, fc, fl);
                                          }
                                       });
                                    } else {
                                       accept(nick, text, context, isLocalMsg);
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static boolean needsContext(String text) {
      if (text == null || text.isBlank()) {
         return false;
      }

      if (CONTEXT_PRONOUN.matcher(text).find()) {
         return true;
      }

      String norm = Knowledge.normalize(text);
      if (norm.isEmpty()) {
         return false;
      }

      int words = norm.split(" ").length;
      return words <= 3;
   }

   private static String buildChatContext() {
      int maxLines = Config.get().chat_context_lines;
      if (maxLines <= 0) {
         return "";
      }

      List<String> lines = new ArrayList(maxLines);
      int idx = 0;

      for (ChatListener.RawLine r : RAW) {
         idx++;
         if (idx != 1 && r.nick() != null && r.message() != null && !r.message().isBlank() && (r.text() == null || !r.text().startsWith("[AI] "))) {
            String msg = r.message().strip();
            if (!msg.isEmpty() && !msg.startsWith("[AI] ") && (!Config.get().ignore_ads || !Sanitizer.isAd(msg))) {
               if (msg.length() > 180) {
                  msg = msg.substring(0, 180) + "...";
               }

               String ch = Config.get().isLocal(r.text().substring(0, Math.max(0, r.text().lastIndexOf(r.message())))) ? "[L] " : "[G] ";
               lines.add(ch + r.nick() + ": " + msg);
               if (lines.size() >= maxLines) {
                  break;
               }
            }
         }
      }

      if (lines.isEmpty()) {
         return "";
      }

      Collections.reverse(lines);
      return String.join("\n", lines);
   }

   private static void accept(String nick, String text, String context, boolean local) {
      Config cfg = Config.get();
      long now = System.currentTimeMillis();
      String key = Knowledge.normalize(text);

      for (int i = LOG.size() - 1; i >= Math.max(0, LOG.size() - 20); i--) {
         ChatListener.Entry old = (ChatListener.Entry)LOG.get(i);
         if (now - old.created < 180000L && Knowledge.normalize(old.question).equals(key)) {
            if (!old.nicks.contains(nick)) {
               old.nicks.add(nick);
            }

            old.count++;
            LAST_BY_NICK.put(nick.toLowerCase(Locale.ROOT), now);
            return;
         }
      }

      ChatListener.Entry e = new ChatListener.Entry(nextId++, nick, text, context, local);
      LOG.add(e);

      while (LOG.size() > 300) {
         LOG.remove(0);
      }

      Stats.question(text);
      Toasts.add(Toasts.Kind.QUESTION, "Новый вопрос: " + nick, text, -10504961);
      Learner.watch(nick, text);
      if (QUEUE.size() >= 30) {
         e.status = ChatListener.Status.DROPPED;
         Toasts.add(Toasts.Kind.PROBLEM, "Очередь переполнена", "Вопрос пропущен, нажмите «Обновить» в меню.", -2047936);
      } else {
         LAST_BY_NICK.put(nick.toLowerCase(Locale.ROOT), now);
         if (cfg.suspicious_guard && Sanitizer.isSuspicious(text)) {
            e.status = ChatListener.Status.BLOCKED;
            e.error = "подозрительный вопрос (выдаёт себя за админа или ломает инструкции), сам не отвечаю";
            Stats.blocked();
            Toasts.add(Toasts.Kind.PROBLEM, "Подозрительный вопрос", nick + ": " + text, -1022358);
            Tg.entry(e);
         } else {
            boolean ctxSensitive = needsContext(text) && !e.context.isBlank();
            if (cfg.fast_answer && !ctxSensitive) {
               Knowledge.Match m = Knowledge.bestMatch(text);
               if (m != null && m.score() * 100.0 >= cfg.fast_threshold) {
                  e.fast = true;
                  e.model = "База знаний";
                  e.latencyMs = 0L;
                  finish(e, m.answer(), true);
                  return;
               }
            }

            enqueue(e, true, false);
         }
      }
   }

   public static void regenerate(ChatListener.Entry e) {
      if (AuthManager.isUnlocked()) {
         if (e.status != ChatListener.Status.THINKING && e.status != ChatListener.Status.QUEUED) {
            e.rating = 0;
            enqueue(e, false, true);
         }
      }
   }

   private static void enqueue(ChatListener.Entry e, boolean allowAuto, boolean first) {
      e.status = ChatListener.Status.QUEUED;
      e.answer = "";
      e.error = "";
      e.allowAuto = allowAuto;
      if (first) {
         QUEUE.addFirst(e);
      } else {
         QUEUE.addLast(e);
      }

      pump();
   }

   private static void pump() {
      if (AuthManager.isUnlocked()) {
         if (inFlight < EvoAiClient.capacity() && !QUEUE.isEmpty()) {
            int waiting = QUEUE.size();
            int fixed = Config.get().batch_size;
            int size = fixed > 0 ? Math.min(fixed, waiting) : (waiting > 8 ? 3 : (waiting >= 3 ? 2 : 1));
            List<ChatListener.Entry> batch = new ArrayList();

            while (batch.size() < size) {
               ChatListener.Entry e = (ChatListener.Entry)QUEUE.removeFirst();
               e.status = ChatListener.Status.THINKING;
               batch.add(e);
            }

            inFlight++;
            CompletableFuture<EvoAiClient.Reply> request = batch.size() == 1
               ? EvoAiClient.answerDetailed(((ChatListener.Entry)batch.get(0)).question, ((ChatListener.Entry)batch.get(0)).context)
               : EvoAiClient.answerBatchDetailed(batch.stream().map(e -> e.question).toList(), batch.stream().map(e -> e.context).toList());
            request.whenComplete((reply, err) -> Minecraft.getInstance().execute(() -> {
               inFlight--;

               try {
                  deliver(batch, reply, err);
               } catch (Exception var6) {
                  Exception ex = var6;
                  EvoHelperClient.LOG.warn("Не удалось разобрать ответ: {}", var6.toString());

                  for (ChatListener.Entry e : batch) {
                     if (e.status == ChatListener.Status.THINKING) {
                        fail(e, ex);
                     }
                  }
               }

               pump();
            }));
            pump();
         }
      }
   }

   private static void deliver(List<ChatListener.Entry> batch, EvoAiClient.Reply reply, Throwable err) {
      if (err != null) {
         for (ChatListener.Entry e : batch) {
            fail(e, err);
         }
      } else {
         String raw = reply.text();

         for (ChatListener.Entry e : batch) {
            e.model = reply.source();
            e.latencyMs = reply.ms();
         }

         if (batch.size() == 1) {
            finish((ChatListener.Entry)batch.get(0), raw, ((ChatListener.Entry)batch.get(0)).allowAuto);
         } else {
            JsonObject json = Learner.parse(raw);
            JsonArray answers = json == null ? null : json.getAsJsonArray("answers");
            if (answers == null || answers.size() != batch.size()) {
               throw new IllegalStateException("ИИ вернул не тот формат, нажмите «Обновить»");
            }

            for (int i = 0; i < batch.size(); i++) {
               finish((ChatListener.Entry)batch.get(i), answers.get(i).getAsString(), ((ChatListener.Entry)batch.get(i)).allowAuto);
            }
         }
      }
   }

   private static void fail(ChatListener.Entry e, Throwable err) {
      if (e.status != ChatListener.Status.DROPPED) {
         Throwable t = err.getCause() != null ? err.getCause() : err;
         e.status = ChatListener.Status.ERROR;
         e.error = String.valueOf(t.getMessage());
         Stats.error();
         Toasts.add(Toasts.Kind.ERROR, "Ошибка API", e.error, -1022358);
         Tg.entry(e);
         say(Component.literal("[AI] Ошибка API: " + e.error).withColor(16739179));
      }
   }

   private static void finish(ChatListener.Entry e, String raw, boolean allowAuto) {
      if (e.status != ChatListener.Status.DROPPED) {
         Config cfg = Config.get();
         String body = raw == null ? "" : raw.strip();
         e.confident = true;
         if (body.startsWith("[?]")) {
            e.confident = false;
            body = body.substring(3).strip();
         } else if (body.startsWith("[+]")) {
            body = body.substring(3).strip();
         }

         String answer = Sanitizer.clean(body, cfg.max_answer_chars);
         if (Sanitizer.isMetaSkip(answer)) {
            e.status = ChatListener.Status.NO_ANSWER;
            e.error = "пометка «не отвечать» (проверьте базу и добавьте вопрос в «Фильтр»)";
            EvoHelperClient.LOG.info("Skipped meta-answer for '{}': '{}'", e.question, answer);
            Stats.noAnswer(e.question);
            Toasts.add(Toasts.Kind.PROBLEM, "Пропущено: «не отвечать»", e.nick + ": " + e.question, -2047936);
         } else if (Sanitizer.isSkip(answer)) {
            e.status = ChatListener.Status.NO_ANSWER;
            Stats.noAnswer(e.question);
            Gaps.add(e.question);
            Tg.entry(e);
            Toasts.add(Toasts.Kind.PROBLEM, "Нет ответа", e.nick + ": " + e.question, -2047936);
         } else {
            e.answer = answer;
            if (cfg.block_links && Sanitizer.hasLink(answer)) {
               e.status = ChatListener.Status.BLOCKED;
               Stats.blocked();
               Tg.entry(e);
               Toasts.add(Toasts.Kind.PROBLEM, "Ответ заблокирован", "В нём ссылка: " + e.answer, -2047936);
            } else if (e.command() == null) {
               e.status = ChatListener.Status.ERROR;
               e.error = "некорректный ник";
            } else {
               e.status = ChatListener.Status.READY;
               if (!e.confident && !e.fast) {
                  Toasts.add(Toasts.Kind.PROBLEM, "ИИ не уверен", e.nick + ": " + e.question, -2047936);
               } else {
                  Sounds.play(Sounds.Kind.READY);
               }

               Stats.answered(e.question, e.fast, e.confident);
               Tg.entry(e);
               if (!allowAuto || !cfg.auto() || !autoAllowed() || !e.confident && cfg.auto_only_confident) {
                  suggest(e);
               } else {
                  sendNow(e);
               }
            }
         }
      }
   }

   private static boolean autoAllowed() {
      long now = System.currentTimeMillis();

      while (!AUTO_TIMES.isEmpty() && now - AUTO_TIMES.peekFirst() > 60000L) {
         AUTO_TIMES.removeFirst();
      }

      return AUTO_TIMES.size() < Math.max(1, Config.get().auto_max_per_minute);
   }

   private static void suggest(ChatListener.Entry e) {
      say(Component.literal("[AI] " + e.nick + " спрашивает: " + e.question).withColor(11184810));
      Style click = Style.EMPTY
         .withClickEvent(new SuggestCommand("/" + e.command()))
         .withHoverEvent(new ShowText(Component.literal("Вставить в чат: /" + e.command())))
         .withColor(7268256);
      MutableComponent line = Component.literal("[AI] Ответ: " + e.answer + " ").withColor(12745727);
      line.append(Component.literal("[вставить]").withStyle(click));
      say(line);
   }

   public static void sendNow(ChatListener.Entry e) {
      if (AuthManager.isUnlocked()) {
         Minecraft mc = Minecraft.getInstance();
         List<String> cmds = e.commands();
         if (!cmds.isEmpty() && mc.getConnection() != null) {
            boolean counted = false;

            for (String cmd : cmds) {
               Learner.SELF.add(cmd);
               if (!counted) {
                  Stats.sent(e.question);
                  counted = true;
               } else {
                  Stats.sent();
               }

               String finalCmd = cmd;
               if (mc.isSameThread()) {
                  mc.getConnection().sendCommand(finalCmd);
               } else {
                  mc.execute(() -> {
                     if (mc.getConnection() != null) {
                        mc.getConnection().sendCommand(finalCmd);
                     }
                  });
               }

               say(Component.literal("[AI] Отправлено: /" + cmd).withColor(7268256));
            }

            e.status = ChatListener.Status.SENT;
            AUTO_TIMES.addLast(System.currentTimeMillis());
         }
      }
   }

   public static boolean setAnswer(ChatListener.Entry e, String text) {
      String answer = Sanitizer.clean(text, Config.get().max_answer_chars);
      if (!answer.isBlank() && !Sanitizer.isSkip(answer) && Sanitizer.command(e.nick, answer, e.local) != null) {
         e.answer = answer;
         e.error = "";
         e.status = ChatListener.Status.READY;
         return true;
      } else {
         return false;
      }
   }

   public static ChatListener.Entry find(int id) {
      for (ChatListener.Entry e : LOG) {
         if (e.id == id) {
            return e;
         }
      }

      return null;
   }

   public static void copy(ChatListener.Entry e) {
      String cmd = e.command();
      if (cmd != null) {
         Minecraft.getInstance().keyboardHandler.setClipboard("/" + cmd);
      }
   }

   public static void manualQuestion(ChatListener.RawLine r) {
      if (r.nick() != null) {
         String text = r.message();
         boolean local = Config.get().isLocal(r.text().substring(0, Math.max(0, r.text().lastIndexOf(text))));
         accept(r.nick(), text, buildContextBefore(r), local);
      }
   }

   private static String buildContextBefore(ChatListener.RawLine target) {
      int maxLines = Config.get().chat_context_lines;
      if (maxLines <= 0) {
         return "";
      }

      List<String> lines = new ArrayList(maxLines);
      boolean seen = false;

      for (ChatListener.RawLine r : RAW) {
         if (!seen) {
            if (r == target) {
               seen = true;
            }
         } else if (r.nick() != null && r.message() != null && !r.message().isBlank() && (r.text() == null || !r.text().startsWith("[AI] "))) {
            String msg = r.message().strip();
            if (!msg.isEmpty() && !msg.startsWith("[AI] ") && (!Config.get().ignore_ads || !Sanitizer.isAd(msg))) {
               if (msg.length() > 180) {
                  msg = msg.substring(0, 180) + "...";
               }

               String ch = Config.get().isLocal(r.text().substring(0, Math.max(0, r.text().lastIndexOf(r.message())))) ? "[L] " : "[G] ";
               lines.add(ch + r.nick() + ": " + msg);
               if (lines.size() >= maxLines) {
                  break;
               }
            }
         }
      }

      if (lines.isEmpty()) {
         return "";
      }

      Collections.reverse(lines);
      return String.join("\n", lines);
   }

   public static boolean ignorePhrase(String text) {
      if (!Filter.isValidRule(text)) {
         return false;
      }

      Config cfg = Config.get();
      String clean = text.strip();
      String key = Filter.ruleKey(clean);

      for (String p : cfg.ignored_phrases) {
         if (Filter.ruleKey(p).equals(key)) {
            return false;
         }
      }

      cfg.ignored_phrases.add(clean);

      while (cfg.ignored_phrases.size() > 300) {
         cfg.ignored_phrases.remove(0);
      }

      Config.save();
      return true;
   }

   public static boolean markNotQuestion(ChatListener.Entry e) {
      if (e == null) {
         return false;
      }

      boolean added = ignorePhrase(e.question);
      e.status = ChatListener.Status.DROPPED;
      QUEUE.remove(e);
      LOG.remove(e);
      Stats.filtered(Stats.FilterKind.MANUAL, e.question);
      Filter.recordEvent(e.nick, e.question, e.local, Filter.Source.MANUAL, e.question);
      return added;
   }

   public static void restoreFilteredQuestion(Filter.Event ev) {
      if (ev != null) {
         Filter.removeEvent(ev);
         String nick = ev.nick() != null && !ev.nick().isBlank() ? ev.nick() : "player";
         accept(nick, ev.text(), "", ev.local());
      }
   }

   public static boolean removeIgnoredPhrase(int index) {
      Config cfg = Config.get();
      if (index >= 0 && index < cfg.ignored_phrases.size()) {
         cfg.ignored_phrases.remove(index);
         Config.save();
         return true;
      } else {
         return false;
      }
   }

   public static List<ChatListener.Entry> sureReady() {
      List<ChatListener.Entry> out = new ArrayList();

      for (ChatListener.Entry e : LOG) {
         if (e.status == ChatListener.Status.READY && (e.fast || e.confident) && !e.commands().isEmpty()) {
            out.add(e);
         }
      }

      return out;
   }

   public static int sendSure(int max) {
      if (!AuthManager.isUnlocked()) {
         return 0;
      }

      List<ChatListener.Entry> list = sureReady();
      int n = Math.min(max, list.size());

      for (int i = 0; i < n; i++) {
         ChatListener.Entry e = (ChatListener.Entry)list.get(i);
         LATER.schedule(() -> Minecraft.getInstance().execute(() -> {
            if (e.status == ChatListener.Status.READY) {
               sendNow(e);
            }
         }), 2500L * i, TimeUnit.MILLISECONDS);
      }

      return n;
   }

   public static int readyCount() {
      int count = 0;

      for (ChatListener.Entry e : LOG) {
         if (e.status == ChatListener.Status.READY) {
            count++;
         }
      }

      return count;
   }

   public static int queueSize() {
      return QUEUE.size();
   }

   public static void clearLog() {
      LOG.clear();
      QUEUE.clear();
   }

   /**
    * В чат мод не пишет ни строки: всё, что раньше уходило в чат («[AI] Ответ: ...»),
    * показывается тостом в углу и пишется в лог. Никаких сообщений от мода в чате нет.
    */
   private static void say(Component c) {
      String text = c == null ? "" : c.getString();
      EvoHelperClient.LOG.info("EvoHelper: {}", text);
      Minecraft mc = Minecraft.getInstance();
      if (mc != null) {
         mc.execute(() -> Toasts.add(Toasts.Kind.LEARNING, "EvoHelper", text, 0x6AC98E));
      }
   }

   public static final class Entry {
      public final int id;
      public final String nick;
      public final String question;
      public final String context;
      public final boolean local;
      boolean allowAuto = true;
      public String answer = "";
      public String error = "";
      public ChatListener.Status status = ChatListener.Status.THINKING;
      public final List<String> nicks = new ArrayList();
      public int count = 1;
      public int rating = 0;
      public boolean confident = true;
      public boolean fast = false;
      public String model = "";
      public long latencyMs = -1L;
      final long created = System.currentTimeMillis();

      Entry(int id, String nick, String question, String context, boolean local) {
         this.local = local;
         this.id = id;
         this.nick = nick;
         this.nicks.add(nick);
         this.question = question;
         this.context = context == null ? "" : context;
      }

      public String command() {
         return this.answer.isEmpty() ? null : Sanitizer.command(this.nick, this.answer, this.local);
      }

      public List<String> commands() {
         List<String> out = new ArrayList();

         for (String n : this.local ? this.nicks : List.of(this.nick)) {
            String c = this.answer.isEmpty() ? null : Sanitizer.command(n, this.answer, this.local);
            if (c != null) {
               out.add(c);
            }
         }

         return out;
      }
   }

   public record RawLine(String text, String nick, boolean question, String message, long time) {
   }

   public enum Status {
      QUEUED("в очереди"),
      THINKING("думаю..."),
      READY("ответ готов"),
      SENT("отправлено"),
      NO_ANSWER("нет ответа в базе"),
      BLOCKED("ответ заблокирован (ссылка)"),
      ERROR("ошибка"),
      DROPPED("пропущено (очередь)");

      public final String label;

      Status(String label) {
         this.label = label;
      }
   }
}
