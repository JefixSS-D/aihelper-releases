package local.evohelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public final class Stats {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static Stats.Data data = new Stats.Data();

   private Stats() {
   }

   private static Path file() {
      return Config.dir().resolve("stats.json");
   }

   public static synchronized void load() {
      try {
         if (!Files.exists(file(), new LinkOption[0])) {
            return;
         }

         Stats.Data d = (Stats.Data)GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), Stats.Data.class);
         if (d != null) {
            data = d;
         }

         if (data.ais == null) {
            data.ais = new LinkedHashMap();
         }

         if (data.hours == null || data.hours.length != 24) {
            data.hours = new long[24];
         }

         if (data.top == null) {
            data.top = new LinkedHashMap();
         }

         if (data.ruleHits == null) {
            data.ruleHits = new LinkedHashMap();
         }

         if (data.qstats == null) {
            data.qstats = new LinkedHashMap();
         }
      } catch (Exception e) {
         EvoHelperClient.LOG.warn("Не удалось прочитать stats.json: {}", e.toString());
      }
   }

   private static void save() {
      try {
         Path tmp = Config.dir().resolve("stats.tmp");
         Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8, new OpenOption[0]);
         Files.move(tmp, file(), new CopyOption[]{StandardCopyOption.REPLACE_EXISTING});
      } catch (IOException e) {
         EvoHelperClient.LOG.warn("Не удалось сохранить stats.json: {}", e.toString());
      }
   }

   private static Stats.QuestionStat qstat(String question) {
      String key = Knowledge.normalize(question);
      if (key.isEmpty()) {
         return null;
      }

      Stats.QuestionStat qs = (Stats.QuestionStat)data.qstats.computeIfAbsent(key, k -> new Stats.QuestionStat());
      if (data.qstats.size() > 350) {
         data.qstats.entrySet().removeIf(e -> {
            Stats.QuestionStat v = (Stats.QuestionStat)e.getValue();
            return v.ok + v.sent + v.miss + v.bad <= 1;
         });
         if (data.qstats.size() > 350) {
            Iterator<Entry<String, Stats.QuestionStat>> it = data.qstats.entrySet().iterator();
            if (it.hasNext()) {
               it.next();
               it.remove();
            }
         }
      }

      return qs;
   }

   public static synchronized Stats.Data get() {
      return data;
   }

   public static synchronized Map<String, Stats.Ai> ais() {
      return new LinkedHashMap(data.ais);
   }

   public static synchronized int ruleHits(String rule) {
      return rule == null ? 0 : (Integer)data.ruleHits.getOrDefault(Filter.ruleKey(rule), 0);
   }

   public static synchronized void question(String text) {
      data.questions++;
      data.hours[LocalTime.now().getHour()]++;
      String key = Knowledge.normalize(text);
      if (!key.isEmpty()) {
         data.top.merge(key, 1, Integer::sum);
         if (data.top.size() > 300) {
            data.top.values().removeIf(v -> v <= 1);
            if (data.top.size() > 300) {
               data.top.clear();
            }
         }
      }

      save();
   }

   public static synchronized void answered() {
      data.answered++;
      save();
   }

   public static synchronized void answered(String question, boolean fast, boolean confident) {
      data.answered++;
      if (fast) {
         data.fast++;
      } else if (confident) {
         data.confident++;
      } else {
         data.uncertain++;
      }

      Stats.QuestionStat qs = qstat(question);
      if (qs != null) {
         qs.ok++;
         if (fast) {
            qs.fast++;
         } else if (confident) {
            qs.confident++;
         }
      }

      save();
   }

   public static synchronized void sent() {
      data.sent++;
      save();
   }

   public static synchronized void sent(String question) {
      data.sent++;
      Stats.QuestionStat qs = qstat(question);
      if (qs != null) {
         qs.sent++;
      }

      save();
   }

   public static synchronized void noAnswer() {
      data.noAnswer++;
      save();
   }

   public static synchronized void noAnswer(String question) {
      data.noAnswer++;
      Stats.QuestionStat qs = qstat(question);
      if (qs != null) {
         qs.miss++;
      }

      save();
   }

   public static synchronized void blocked() {
      data.blocked++;
      save();
   }

   public static synchronized void error() {
      data.errors++;
      save();
   }

   public static synchronized void rated(boolean good) {
      if (good) {
         data.ratedGood++;
      } else {
         data.ratedBad++;
      }

      save();
   }

   public static synchronized void rated(String question, boolean good) {
      if (good) {
         data.ratedGood++;
      } else {
         data.ratedBad++;
      }

      Stats.QuestionStat qs = qstat(question);
      if (qs != null) {
         if (good) {
            qs.confident++;
         } else {
            qs.bad++;
         }
      }

      save();
   }

   public static synchronized void filtered() {
      data.filtered++;
      save();
   }

   public static synchronized void filtered(Stats.FilterKind kind, String rule) {
      data.filtered++;
      if (kind != null) {
         switch (kind) {
            case PHRASE:
               data.filteredPhrase++;
               break;
            case AI:
               data.filteredAi++;
               break;
            case AD:
               data.filteredAd++;
               break;
            case MANUAL:
               data.filteredManual++;
         }
      }

      if (rule != null && !rule.isBlank()) {
         String rk = Filter.ruleKey(rule);
         if (!rk.isEmpty()) {
            data.ruleHits.merge(rk, 1, Integer::sum);
            if (data.ruleHits.size() > 400) {
               data.ruleHits.values().removeIf(v -> v <= 0);
            }
         }
      }

      save();
   }

   public static synchronized void learned() {
      data.learned++;
      save();
   }

   public static synchronized void ai(String name, boolean ok, long ms) {
      Stats.Ai a = (Stats.Ai)data.ais.computeIfAbsent(name, k -> new Stats.Ai());
      if (ok) {
         a.ok++;
         a.totalMs += ms;
      } else {
         a.fail++;
      }

      save();
   }

   public static synchronized List<Entry<String, Integer>> topQuestions(int n) {
      List<Entry<String, Integer>> all = new ArrayList<>(data.top.entrySet());
      all.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
      List<Entry<String, Integer>> out = new ArrayList<>();
      for (int i = 0; i < all.size() && i < n; i++) {
         out.add(Map.entry(all.get(i).getKey(), all.get(i).getValue()));
      }
      return out;
   }

   public static synchronized List<Stats.QSummary> sureQuestions(int n) {
      return data.qstats
         .entrySet()
         .stream()
         .filter(e -> {
            Stats.QuestionStat v = (Stats.QuestionStat)e.getValue();
            return v.bad == 0 && (v.fast > 0 || v.confident > 0);
         })
         .sorted(
            Comparator.<Entry<String, Stats.QuestionStat>>comparingInt(e -> e.getValue().fast > 0 ? 1 : 0)
               .reversed()
               .thenComparingInt(
                  e -> -(((Stats.QuestionStat)e.getValue()).sent * 3 + ((Stats.QuestionStat)e.getValue()).confident * 2 + ((Stats.QuestionStat)e.getValue()).ok)
               )
         )
         .limit(n)
         .map(e -> {
            Stats.QuestionStat v = (Stats.QuestionStat)e.getValue();
            return new Stats.QSummary((String)e.getKey(), v.ok, v.sent, v.miss, v.fast, v.confident, v.bad);
         })
         .toList();
   }

   public static synchronized List<Stats.QSummary> missedQuestions(int n) {
      return data.qstats
         .entrySet()
         .stream()
         .filter(e -> ((Stats.QuestionStat)e.getValue()).miss > 0)
         .sorted(Comparator.comparingInt(e -> -((Stats.QuestionStat)e.getValue()).miss))
         .limit(n)
         .map(e -> {
            Stats.QuestionStat v = (Stats.QuestionStat)e.getValue();
            return new Stats.QSummary((String)e.getKey(), v.ok, v.sent, v.miss, v.fast, v.confident, v.bad);
         })
         .toList();
   }

   public static synchronized int sureQuestionsCount() {
      int c = 0;

      for (Stats.QuestionStat v : data.qstats.values()) {
         if (v.bad == 0 && (v.fast > 0 || v.confident > 0)) {
            c++;
         }
      }

      return c;
   }

   public static synchronized void reset() {
      data = new Stats.Data();
      save();
   }

   public static final class Ai {
      public long ok;
      public long fail;
      public long totalMs;
   }

   public static final class Data {
      public long questions;
      public long answered;
      public long sent;
      public long noAnswer;
      public long errors;
      public long learned;
      public long ratedGood;
      public long ratedBad;
      public long filtered;
      public long fast;
      public long confident;
      public long uncertain;
      public long blocked;
      public long filteredPhrase;
      public long filteredAi;
      public long filteredAd;
      public long filteredManual;
      public Map<String, Stats.Ai> ais = new LinkedHashMap();
      public long[] hours = new long[24];
      public Map<String, Integer> top = new LinkedHashMap();
      public Map<String, Integer> ruleHits = new LinkedHashMap();
      public Map<String, Stats.QuestionStat> qstats = new LinkedHashMap();
   }

   public enum FilterKind {
      PHRASE,
      AI,
      AD,
      MANUAL;
   }

   public record QSummary(String question, int ok, int sent, int miss, int fast, int confident, int bad) {
   }

   public static final class QuestionStat {
      public int ok;
      public int sent;
      public int miss;
      public int bad;
      public int fast;
      public int confident;
   }
}
