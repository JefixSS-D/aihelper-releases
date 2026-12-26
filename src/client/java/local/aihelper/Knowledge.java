package local.aihelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Knowledge {
   private static volatile String text = "";
   private static volatile int entries = 0;
   private static final String DEFAULT = "# База знаний AI Helper. Строки, начинающиеся с #, игнорируются.\n# Замените пример ниже правилами, командами, ценами и FAQ вашего сервера.\n# Удобнее всего писать парами: «В:» вопрос, «О:» ответ. Можно и просто обычным текстом.\n# После правок нажмите «Перезагрузить базу» (кнопка AI в чате -> Обучение).\n\nВ: Как вступить в клан?\nО: Напишите /clan create <название>. Нужно 5000 монет. (ПРИМЕР, замените на свои данные)\n";
   private static final Set<String> STOP = Set.of(
      new String[]{
         "как",
         "где",
         "что",
         "это",
         "для",
         "или",
         "если",
         "можно",
         "надо",
         "нужно",
         "чтоб",
         "када",
         "когд",
         "скол",
         "знач",
         "ском",
         "поче",
         "заче",
         "какой",
         "какие",
         "какая",
         "каки",
         "како",
         "кака",
         "такое",
         "тако",
         "мне",
         "тут",
         "там",
         "есть",
         "вопр"
      }
   );

   private Knowledge() {
   }

   public static Path file() {
      return Config.dir().resolve("knowledge.txt");
   }

   public static synchronized void load() {
      try {
         Files.createDirectories(Config.dir(), new FileAttribute[0]);
         if (!Files.exists(file(), new LinkOption[0])) {
            Files.writeString(
               file(),
               "# База знаний AI Helper. Строки, начинающиеся с #, игнорируются.\n# Замените пример ниже правилами, командами, ценами и FAQ вашего сервера.\n# Удобнее всего писать парами: «В:» вопрос, «О:» ответ. Можно и просто обычным текстом.\n# После правок нажмите «Перезагрузить базу» (кнопка AI в чате -> Обучение).\n\nВ: Как вступить в клан?\nО: Напишите /clan create <название>. Нужно 5000 монет. (ПРИМЕР, замените на свои данные)\n",
               StandardCharsets.UTF_8,
               new OpenOption[0]
            );
         }

         StringBuilder sb = new StringBuilder();
         int n = 0;

         for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
            if (!line.startsWith("#")) {
               if (line.startsWith("В:") || line.startsWith("Q:")) {
                  n++;
               }

               sb.append(line).append('\n');
            }
         }

         text = sb.toString().strip();
         entries = n;
      } catch (IOException e) {
         AiHelperClient.LOG.error("Не удалось прочитать knowledge.txt", e);
      }
   }

   public static String forPrompt() {
      String t = text;
      int max = Config.get().knowledge_max_chars;
      return t.length() > max ? t.substring(0, max) : t;
   }

   public static String forPrompt(String question) {
      return text.length() <= 6000 ? forPrompt() : relevant(text, question, Config.get().prompt_records);
   }

   public static String relevant(String base, String question, int limit) {
      List<String> blocks = new ArrayList();
      StringBuilder cur = new StringBuilder();

      for (String line : base.split("\n")) {
         if (line.isBlank() || line.startsWith("В:") || line.startsWith("Q:")) {
            if (!cur.isEmpty()) {
               blocks.add(cur.toString().strip());
            }

            cur.setLength(0);
         }

         if (!line.isBlank()) {
            cur.append(line).append('\n');
         }
      }

      if (!cur.isEmpty()) {
         blocks.add(cur.toString().strip());
      }

      List<Set<String>> stems = new ArrayList();

      for (String b : blocks) {
         stems.add(stems(b));
      }

      double[] score = new double[blocks.size()];

      for (String s : stems(question)) {
         int found = 0;

         for (Set<String> set : stems) {
            if (set.contains(s)) {
               found++;
            }
         }

         if (found != 0) {
            double weight = Math.log(1.0 + (double)blocks.size() / found);

            for (int i = 0; i < blocks.size(); i++) {
               if (((Set)stems.get(i)).contains(s)) {
                  boolean inQuestion = stems(((String)blocks.get(i)).split("\n")[0]).contains(s);
                  score[i] += inQuestion ? weight * 3.0 : weight;
               }
            }
         }
      }

      List<Integer> order = new ArrayList();

      for (int i = 0; i < score.length; i++) {
         if (score[i] > 0.0) {
            order.add(i);
         }
      }

      order.sort((a, b) -> Double.compare(score[b], score[a]));
      StringBuilder out = new StringBuilder();

      for (int i = 0; i < Math.min(limit, order.size()); i++) {
         out.append((String)blocks.get((Integer)order.get(i))).append("\n\n");
      }

      return out.toString().strip();
   }

   private static Set<String> stems(String s) {
      Set<String> out = new HashSet();

      for (String w : s.toLowerCase(Locale.ROOT).replace('ё', 'е').split("[^\\p{L}\\p{N}]+")) {
         if (w.length() >= 2 && (w.length() != 2 || w.matches("\\d+|кр|зо|ро|лб|лк|тп|[a-z]{2}"))) {
            String stem = w.length() > 4 && !w.matches("\\d+") ? w.substring(0, 4) : w;
            if (!STOP.contains(stem) && !STOP.contains(w)) {
               out.add(stem);
            }
         }
      }

      return out;
   }

   public static List<String[]> pairs() {
      List<String[]> out = new ArrayList();
      String q = null;

      for (String line : text.split("\n")) {
         line = line.strip();
         if (line.startsWith("В:") || line.startsWith("Q:")) {
            q = line.substring(2).strip();
         } else if (q != null && (line.startsWith("О:") || line.startsWith("A:"))) {
            out.add(new String[]{q, line.substring(2).strip()});
            q = null;
         }
      }

      return out;
   }

   public static Set<String> stemSet(String s) {
      return stems(s);
   }

   public static double similarity(String a, String b) {
      Set<String> x = stems(a);
      Set<String> y = stems(b);
      if (!x.isEmpty() && !y.isEmpty()) {
         int shared = 0;

         for (String s : x) {
            if (y.contains(s)) {
               shared++;
            }
         }

         boolean oneWord = x.size() == 1 && x.equals(y);
         return shared < 2 && !oneWord ? 0.0 : (double)shared / (x.size() + y.size() - shared);
      } else {
         return 0.0;
      }
   }

   public static Knowledge.Match bestMatch(String question) {
      Knowledge.Match best = null;

      for (String[] p : pairs()) {
         double s = similarity(question, p[0]);
         if (s > 0.0 && (best == null || s > best.score())) {
            best = new Knowledge.Match(p[0], p[1], s);
         }
      }

      return best;
   }

   public static String pairsText() {
      return text;
   }

   public static int size() {
      return text.length();
   }

   public static int entries() {
      return entries;
   }

   public static boolean truncated() {
      return text.length() > Config.get().knowledge_max_chars;
   }

   public static synchronized void append(String question, String answer) throws IOException {
      String q = question.replaceAll("\\s+", " ").trim();
      String a = answer.replaceAll("\\s+", " ").trim();
      Files.writeString(
         file(), "\nВ: " + q + "\nО: " + a + "\n", StandardCharsets.UTF_8, new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.APPEND}
      );
      load();
   }

   public static String normalize(String s) {
      return norm(s);
   }

   private static String norm(String s) {
      return s.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}\\p{N}/]+", " ").trim();
   }

   public static synchronized boolean set(String question, String answer) throws IOException {
      String q = question.replaceAll("\\s+", " ").trim();
      String a = answer.replaceAll("\\s+", " ").trim();
      if (!q.isEmpty() && !a.isEmpty()) {
         for (String[] p : pairs()) {
            if (norm(p[0]).equals(norm(q)) && norm(p[1]).equals(norm(a))) {
               return false;
            }
         }

         backup();
         remove(q);
         append(q, a);
         Gaps.remove(q);
         return true;
      } else {
         return false;
      }
   }

   public static synchronized int setAll(List<String[]> pairs) throws IOException {
      if (pairs.isEmpty()) {
         return 0;
      }

      Map<String, String> current = new HashMap();

      for (String[] p : pairs()) {
         current.put(norm(p[0]), norm(p[1]));
      }

      int changed = 0;
      boolean backedUp = false;

      for (String[] p : pairs) {
         String q = p[0].replaceAll("\\s+", " ").trim();
         String a = p[1].replaceAll("\\s+", " ").trim();
         if (!q.isEmpty() && !a.isEmpty() && !norm(a).equals(current.get(norm(q)))) {
            if (!backedUp) {
               backup();
               backedUp = true;
            }

            remove(q);
            append(q, a);
            Gaps.remove(q);
            current.put(norm(q), norm(a));
            changed++;
         }
      }

      load();
      return changed;
   }

   public static synchronized boolean delete(String question) throws IOException {
      backup();
      boolean found = remove(question);
      load();
      return found;
   }

   private static boolean remove(String question) throws IOException {
      List<String> out = new ArrayList();
      boolean skipping = false;
      boolean found = false;

      for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
         if (line.startsWith("В:") || line.startsWith("Q:")) {
            skipping = norm(line.substring(2)).equals(norm(question));
            found |= skipping;
         } else if (line.isBlank() || line.startsWith("#")) {
            skipping = false;
         }

         if (!skipping) {
            out.add(line);
         }
      }

      if (found) {
         Files.write(file(), out, StandardCharsets.UTF_8, new OpenOption[0]);
      }

      return found;
   }

   private static Path backupFile() {
      return Config.dir().resolve("knowledge.backup.txt");
   }

   private static void backup() throws IOException {
      Files.copy(file(), backupFile(), new CopyOption[]{StandardCopyOption.REPLACE_EXISTING});
   }

   public static synchronized boolean undo() throws IOException {
      if (!Files.exists(backupFile(), new LinkOption[0])) {
         return false;
      }

      Files.move(backupFile(), file(), new CopyOption[]{StandardCopyOption.REPLACE_EXISTING});
      load();
      return true;
   }

   public static void openInEditor() {
      try {
         load();
         String path = file().toAbsolutePath().toString();
         String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
         String[] cmd = os.contains("win")
            ? new String[]{"explorer.exe", path}
            : (os.contains("mac") ? new String[]{"open", path} : new String[]{"xdg-open", path});
         new ProcessBuilder(cmd).start();
      } catch (Exception e) {
         AiHelperClient.LOG.warn("Не удалось открыть файл базы: {}", e.toString());
      }
   }

   public record Match(String question, String answer, double score) {
   }
}
