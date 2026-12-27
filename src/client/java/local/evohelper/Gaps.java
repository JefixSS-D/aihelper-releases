package local.evohelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public final class Gaps {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static Map<String, Gaps.Gap> map = new LinkedHashMap();

   private Gaps() {
   }

   private static Path file() {
      return Config.dir().resolve("gaps.json");
   }

   public static synchronized void load() {
      try {
         if (!Files.exists(file(), new LinkOption[0])) {
            return;
         }

         Map<String, Gaps.Gap> m = (Map<String, Gaps.Gap>)GSON.fromJson(
            Files.readString(file(), StandardCharsets.UTF_8), (new TypeToken<LinkedHashMap<String, Gaps.Gap>>() {}).getType()
         );
         if (m != null) {
            map = m;
         }

         map.values().removeIf(g -> Sanitizer.isAd(g.question) || Sanitizer.isSuspicious(g.question));
         save();
      } catch (Exception e) {
         EvoHelperClient.LOG.warn("Не удалось прочитать gaps.json: {}", e.toString());
      }
   }

   private static void save() {
      try {
         Files.writeString(file(), GSON.toJson(map), StandardCharsets.UTF_8, new OpenOption[0]);
      } catch (Exception e) {
         EvoHelperClient.LOG.warn("Не удалось сохранить gaps.json: {}", e.toString());
      }
   }

   public static synchronized void add(String question) {
      String key = Knowledge.normalize(question);
      if (!key.isEmpty() && !Sanitizer.isAd(question) && !Sanitizer.isSuspicious(question)) {
         Gaps.Gap g = (Gaps.Gap)map.computeIfAbsent(key, k -> new Gaps.Gap());
         g.question = question;
         g.count++;
         g.last = System.currentTimeMillis();
         if (map.size() > 300) {
            String drop = null;
            long bestCount = Long.MAX_VALUE;
            long bestLast = Long.MAX_VALUE;
            for (Entry<String, Gaps.Gap> e : map.entrySet()) {
               Gaps.Gap g2 = e.getValue();
               if (g2 == null) continue;
               if (g2.count < bestCount || g2.count == bestCount && g2.last < bestLast) {
                  bestCount = g2.count;
                  bestLast = g2.last;
                  drop = e.getKey();
               }
            }
            if (drop != null) map.remove(drop);
         }

         save();
      }
   }

   public static synchronized void remove(String question) {
      if (map.remove(Knowledge.normalize(question)) != null) {
         save();
      }
   }

   public static synchronized void clear() {
      map.clear();
      save();
   }

   public static synchronized List<Gaps.Gap> top() {
      List<Gaps.Gap> list = new ArrayList<>(map.values());
      list.sort(
         Comparator.<Gaps.Gap>comparingInt(g -> g.count)
            .reversed()
            .thenComparing(Comparator.<Gaps.Gap>comparingLong(g -> g.last).reversed())
      );
      return list;
   }

   public static final class Gap {
      public String question = "";
      public int count;
      public long last;
   }
}
