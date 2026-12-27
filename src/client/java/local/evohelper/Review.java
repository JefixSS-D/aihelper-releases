package local.evohelper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class Review {
   public static final List<Review.Item> ITEMS = new ArrayList();
   private static int imports = 0;

   private Review() {
   }

   public static int nextImportNumber() {
      return imports + 1;
   }

   private static Review.Item find(String question) {
      String key = Knowledge.normalize(question);

      for (Review.Item i : ITEMS) {
         if (Knowledge.normalize(i.question).equals(key)) {
            return i;
         }
      }

      return null;
   }

   private static String currentAnswer(String question) {
      String key = Knowledge.normalize(question);

      for (String[] p : Knowledge.pairs()) {
         if (Knowledge.normalize(p[0]).equals(key)) {
            return p[1];
         }
      }

      return null;
   }

   public static int addPairs(String source, List<String[]> pairs) {
      imports++;
      int touched = 0;
      Iterator var3 = pairs.iterator();

      while (true) {
         String a;
         Review.Item item;
         while (true) {
            if (!var3.hasNext()) {
               return touched;
            }

            String[] p = (String[])var3.next();
            String q = p[0].replaceAll("\\s+", " ").trim();
            a = p[1].replaceAll("\\s+", " ").trim();
            if (!q.isEmpty() && !a.isEmpty()) {
               item = find(q);
               if (item != null) {
                  break;
               }

               String base = currentAnswer(q);
               if (base == null || !Knowledge.normalize(base).equals(Knowledge.normalize(a))) {
                  item = new Review.Item(q);
                  if (base != null) {
                     item.variants.add(new Review.Variant("В базе сейчас", base, true));
                  }

                  ITEMS.add(item);
                  break;
               }
            }
         }

         boolean duplicate = false;

         for (Review.Variant v : item.variants) {
            if (Knowledge.normalize(v.text()).equals(Knowledge.normalize(a))) {
               duplicate = true;
            }
         }

         if (!duplicate) {
            item.variants.add(new Review.Variant(source, a, false));
            touched++;
         }
      }
   }

   public static int loadBase() {
      int n = 0;

      for (String[] p : Knowledge.pairs()) {
         if (find(p[0]) == null) {
            Review.Item item = new Review.Item(p[0]);
            item.variants.add(new Review.Variant("В базе сейчас", p[1], true));
            ITEMS.add(item);
            n++;
         }
      }

      return n;
   }

   public static int addAiAnswers() {
      int n = 0;

      for (ChatListener.Entry e : ChatListener.LOG) {
         if (!e.answer.isEmpty() && e.status != ChatListener.Status.ERROR && e.status != ChatListener.Status.BLOCKED) {
            String base = currentAnswer(e.question);
            if (base == null || !Knowledge.normalize(base).equals(Knowledge.normalize(e.answer))) {
               Review.Item item = find(e.question);
               if (item == null) {
                  item = new Review.Item(e.question);
                  if (base != null) {
                     item.variants.add(new Review.Variant("В базе сейчас", base, true));
                  }

                  ITEMS.add(item);
               }

               boolean duplicate = false;

               for (Review.Variant v : item.variants) {
                  if (Knowledge.normalize(v.text()).equals(Knowledge.normalize(e.answer))) {
                     duplicate = true;
                  }
               }

               if (!duplicate) {
                  item.variants.add(new Review.Variant("ИИ в чате", e.answer, false));
                  n++;
               }
            }
         }
      }

      return n;
   }

   public static int addProposals() {
      int n = 0;

      for (Learner.Proposal p : new ArrayList<>(Learner.PENDING)) {
         if (!p.question().isEmpty() && p.options().isEmpty()) {
            Review.Item item = find(p.question());
            if (item == null) {
               item = new Review.Item(p.question());
               String base = currentAnswer(p.question());
               if (base != null) {
                  item.variants.add(new Review.Variant("В базе сейчас", base, true));
               }

               ITEMS.add(item);
            }

            boolean duplicate = false;

            for (Review.Variant v : item.variants) {
               if (Knowledge.normalize(v.text()).equals(Knowledge.normalize(p.answer()))) {
                  duplicate = true;
               }
            }

            Learner.PENDING.remove(p);
            if (!duplicate) {
               item.variants.add(new Review.Variant(p.source().startsWith("вики") ? "Вики" : "Игрок", p.answer(), false));
               n++;
            }
         }
      }

      return n;
   }

   public static int selectedCount() {
      int n = 0;

      for (Review.Item i : ITEMS) {
         Review.Variant v = i.chosen();
         if (v != null && !v.base()) {
            n++;
         }
      }

      return n;
   }

   public static int apply() throws IOException {
      List<String[]> write = new ArrayList();

      for (Review.Item i : ITEMS) {
         Review.Variant v = i.chosen();
         if (v != null && !v.base()) {
            write.add(new String[]{i.question, v.text()});
         }
      }

      int changed = Knowledge.setAll(write);

      for (int k = 0; k < changed; k++) {
         Stats.learned();
      }

      ITEMS.removeIf(i -> {
         Review.Variant vx = i.chosen();
         return vx != null && !vx.base();
      });
      return changed;
   }

   public static void clear() {
      ITEMS.clear();
   }

   public static void addCustom(Review.Item item, String text) {
      String t = text.replaceAll("\\s+", " ").trim();
      if (!t.isEmpty()) {
         item.variants.add(new Review.Variant("Моя правка", t, false));
         item.selected = item.variants.size() - 1;
      }
   }

   public static void generate(Review.Item item, String style, Consumer<String> done) {
      Review.Variant base = item.chosen() != null ? item.chosen() : (Review.Variant)item.variants.get(0);
      int max = Config.get().max_answer_chars;

      String how = switch (style) {
         case "short" -> "Сократи ответ, сохранив все команды, цифры, цены и условия.";
         case "long" -> "Сделай ответ подробнее, но только за счёт фактов из базы ниже, ничего не выдумывай.";
         default -> "Перепиши ответ другими словами, смысл и все факты сохрани.";
      };
      item.generating = true;
      String system = how
         + " Ответ не длиннее "
         + max
         + " символов, по-русски, обычным дефисом, без эмодзи, начинается с повтора темы вопроса. Верни только текст ответа.\n\nБАЗА:\n"
         + Knowledge.relevant(Knowledge.pairsText(), item.question, 10);
      EvoAiClient.chat(system, "Вопрос: " + item.question + "\nОтвет: " + base.text()).whenComplete((raw, err) -> Minecraft.getInstance().execute(() -> {
         item.generating = false;
         if (err != null) {
            done.accept("Ошибка: " + (err.getCause() != null ? err.getCause().getMessage() : err.getMessage()));
         } else {
            String text = raw.strip();
            if (text.length() > max) {
               text = text.substring(0, max).strip();
            }

            String label = style.equals("short") ? "ИИ: короче" : (style.equals("long") ? "ИИ: подробнее" : "ИИ: иначе");
            item.variants.add(new Review.Variant(label, text, false));
            done.accept("Добавлен вариант: " + label);
         }
      }));
   }

   public static final class Item {
      public final String question;
      public final List<Review.Variant> variants = new ArrayList();
      public int selected;
      public boolean generating;

      Item(String question) {
         this.question = question;
      }

      public Review.Variant chosen() {
         return this.selected >= 0 && this.selected < this.variants.size() ? (Review.Variant)this.variants.get(this.selected) : null;
      }
   }

   public record Variant(String source, String text, boolean base) {
   }
}
