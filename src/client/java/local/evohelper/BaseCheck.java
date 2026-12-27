package local.evohelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

public final class BaseCheck {
   private BaseCheck() {
   }

   public static List<BaseCheck.Issue> run() {
      List<String[]> pairs = Knowledge.pairs();
      int max = Config.get().max_answer_chars;
      List<BaseCheck.Issue> out = new ArrayList();
      Map<String, String[]> seen = new HashMap();

      for (String[] p : pairs) {
         String key = Knowledge.normalize(p[0]);
         String[] first = (String[])seen.putIfAbsent(key, p);
         if (first != null) {
            out.add(new BaseCheck.Issue(BaseCheck.Type.DUPLICATE, p[0], p[1], first[0], first[1]));
         }

         if (p[1].length() > max) {
            out.add(new BaseCheck.Issue(BaseCheck.Type.TOO_LONG, p[0], p[1], "", ""));
         }
      }

      for (int i = 0; i < pairs.size(); i++) {
         for (int j = i + 1; j < pairs.size(); j++) {
            String[] a = (String[])pairs.get(i);
            String[] b = (String[])pairs.get(j);
            if (!Knowledge.normalize(a[0]).equals(Knowledge.normalize(b[0]))
               && firstWord(a[0]).equals(firstWord(b[0]))
               && Knowledge.similarity(a[0], b[0]) >= 0.9
               && !Knowledge.normalize(a[1]).equals(Knowledge.normalize(b[1]))) {
               out.add(new BaseCheck.Issue(BaseCheck.Type.CONFLICT, a[0], a[1], b[0], b[1]));
            }
         }
      }

      return out;
   }

   private static String firstWord(String q) {
      String n = Knowledge.normalize(q);
      int i = n.indexOf(32);
      return i < 0 ? n : n.substring(0, i);
   }

   public static void shorten(String question, String answer) {
      int max = Config.get().max_answer_chars;
      AiClient.chat(
            "Сократи ответ до " + max + " символов. Сохрани все команды, цифры, цены и условия, ничего не выдумывай. Верни только текст ответа, без пояснений.",
            answer
         )
         .whenComplete((raw, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) {
               Toasts.add(Toasts.Kind.ERROR, "Не удалось сократить", String.valueOf(err.getMessage()), -1022358);
            } else {
               String text = raw.strip();
               if (!text.isEmpty() && text.length() <= max) {
                  Learner.PENDING.add(new Learner.Proposal(question, text, "сокращённый длинный ответ"));
                  Toasts.add(Toasts.Kind.LEARNING, "Сокращение готово", "Проверьте его во вкладке «Обучение».", -11152260);
               } else {
                  Toasts.add(Toasts.Kind.PROBLEM, "Не удалось сократить", "ИИ не уложился в " + max + " символов.", -2047936);
               }
            }
         }));
   }

   public record Issue(BaseCheck.Type type, String q, String a, String otherQ, String otherA) {
      public String describe() {
         return switch (this.type) {
            case DUPLICATE -> "Повтор вопроса. Ответ 1: " + this.a + " Ответ 2: " + this.otherA;
            case CONFLICT -> "Похожие вопросы с разными ответами. «" + this.otherQ + "»: " + this.otherA;
            case TOO_LONG -> "Ответ длиннее лимита (" + this.a.length() + " из " + Config.get().max_answer_chars + " симв.)";
         };
      }
   }

   public enum Type {
      DUPLICATE,
      CONFLICT,
      TOO_LONG;
   }
}
