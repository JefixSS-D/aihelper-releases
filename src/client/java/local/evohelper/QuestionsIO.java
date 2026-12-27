package local.evohelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;

public final class QuestionsIO {
   private QuestionsIO() {
   }

   public static Path exportFile() {
      return Config.dir().resolve("questions.txt");
   }

   public static Path importFile() {
      return Config.dir().resolve("import.txt");
   }

   public static List<String> collect(boolean onlyUnanswered) {
      Map<String, String> all = new LinkedHashMap();

      for (Gaps.Gap g : Gaps.top()) {
         all.putIfAbsent(Knowledge.normalize(g.question), g.question);
      }

      for (ChatListener.Entry e : ChatListener.LOG) {
         all.putIfAbsent(Knowledge.normalize(e.question), e.question);
      }

      for (Entry<String, Integer> e : Stats.topQuestions(300)) {
         all.putIfAbsent((String)e.getKey(), (String)e.getKey());
      }

      List<String> out = new ArrayList();
      double threshold = Config.get().fast_threshold / 100.0;

      for (String q : all.values()) {
         String text = q.replaceAll("\\s+", " ").trim();
         if (text.length() >= 4 && !Sanitizer.isAd(text) && !Sanitizer.isSuspicious(text)) {
            if (onlyUnanswered) {
               Knowledge.Match m = Knowledge.bestMatch(text);
               if (m != null && m.score() >= threshold) {
                  continue;
               }
            }

            out.add(text);
         }
      }

      return out;
   }

   private static String prompt() {
      int max = Config.get().max_answer_chars;
      return "=== ИНСТРУКЦИЯ ДЛЯ ТЕБЯ (всё, что выше, - список вопросов игроков сервера DiamondWorld PrisonEvo) ===\nОтветь на каждый вопрос из списка выше по своей базе знаний о сервере и его вики.\nФормат строго такой, без markdown, без нумерации и без комментариев между парами:\nВ: вопрос так, как он написан в списке\nО: ответ\nПравила:\n1. Ответ начинай с повтора темы вопроса. Например: В: как сделать клан? О: Чтобы сделать клан, введи /clan create.\n2. Ответ полный и по делу: 1-2 предложения, не длиннее "
         + max
         + " символов. Команды, меню, цены, уровни и этапы сохраняй.\n3. Только обычный дефис вместо длинного тире, без эмодзи.\n4. Ничего не выдумывай. Если точно не знаешь, пиши: О: НЕТ ДАННЫХ\n5. Если вопрос не про сервер (реклама, болтовня), тоже пиши: О: НЕТ ДАННЫХ\n6. Не пропускай вопросы и не меняй их порядок.\n7. Выдавай ответы частями по 40 пар. После каждой части жди от меня слово \"дальше\" и продолжай с того же места.\n=== КОНЕЦ ИНСТРУКЦИИ ===\n";
   }

   public static int export(boolean full) throws IOException {
      Map<String, String> out = new LinkedHashMap();

      for (String q : collect(!full)) {
         out.putIfAbsent(Knowledge.normalize(q), q);
      }

      if (full) {
         for (String[] p : Knowledge.pairs()) {
            out.putIfAbsent(Knowledge.normalize(p[0]), p[0].replaceAll("\\s+", " ").trim());
         }
      }

      StringBuilder sb = new StringBuilder();

      for (String q : out.values()) {
         sb.append("В: ").append(q).append("\nО: \n\n");
      }

      sb.append(prompt());
      Files.writeString(exportFile(), sb.toString(), StandardCharsets.UTF_8, new OpenOption[0]);
      return out.size();
   }

   public static void open(Path file) {
      try {
         String path = file.toAbsolutePath().toString();
         String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
         String[] cmd = os.contains("win")
            ? new String[]{"explorer.exe", path}
            : (os.contains("mac") ? new String[]{"open", path} : new String[]{"xdg-open", path});
         new ProcessBuilder(cmd).start();
      } catch (Exception e) {
         EvoHelperClient.LOG.warn("Не удалось открыть файл: {}", e.toString());
      }
   }

   public static List<String[]> parse(String text) {
      List<String[]> out = new ArrayList();
      String q = null;
      StringBuilder a = null;

      for (String raw : text.replace("\r", "").split("\n")) {
         String line = raw.strip();
         if (line.startsWith("=== ИНСТРУКЦИЯ")) {
            break;
         }

         if (!line.startsWith("В:") && !line.startsWith("Q:")) {
            if ((line.startsWith("О:") || line.startsWith("A:")) && q != null) {
               a = new StringBuilder(line.substring(2).strip());
            } else if (a != null && !line.isEmpty()) {
               a.append(' ').append(line);
            }
         } else {
            flush(out, q, a);
            q = line.substring(2).strip();
            a = null;
         }
      }

      flush(out, q, a);
      return out;
   }

   private static void flush(List<String[]> out, String q, StringBuilder a) {
      if (q != null && !q.isEmpty() && a != null && a.length() != 0) {
         String text = a.toString().strip();
         String up = text.toUpperCase(Locale.ROOT);
         if (!up.startsWith("НЕТ ДАННЫХ") && !up.equals("SKIP")) {
            out.add(new String[]{q, text});
         }
      }
   }

   public static int importPairs(String text) throws IOException {
      List<String[]> pairs = parse(text);
      int changed = Knowledge.setAll(pairs);

      for (int i = 0; i < changed; i++) {
         Stats.learned();
      }

      return changed;
   }

   public static int reviewText(String source, String text) {
      return Review.addPairs(source, parse(text));
   }

   public static int reviewFile(String source) throws IOException {
      return !Files.exists(importFile(), new LinkOption[0]) ? -1 : reviewText(source, Files.readString(importFile(), StandardCharsets.UTF_8));
   }

   public static int reviewClipboard(String source) {
      return reviewText(source, Minecraft.getInstance().keyboardHandler.getClipboard());
   }

   public static int importFromFile() throws IOException {
      return !Files.exists(importFile(), new LinkOption[0]) ? -1 : importPairs(Files.readString(importFile(), StandardCharsets.UTF_8));
   }

   public static int importFromClipboard() throws IOException {
      return importPairs(Minecraft.getInstance().keyboardHandler.getClipboard());
   }
}
