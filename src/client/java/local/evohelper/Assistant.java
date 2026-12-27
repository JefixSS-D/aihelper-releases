package local.evohelper;

import local.evohelper.evo.ClanAnalyst;
import local.evohelper.evo.EvoConfig;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class Assistant {
   private static final Map<Assistant.Mode, List<Assistant.Message>> HISTORY = new EnumMap(Assistant.Mode.class);
   private static final Map<Assistant.Mode, Boolean> BUSY = new EnumMap(Assistant.Mode.class);

   private Assistant() {
   }

   public static List<Assistant.Message> history(Assistant.Mode mode) {
      return (List<Assistant.Message>)HISTORY.computeIfAbsent(mode, m -> new ArrayList());
   }

   public static boolean thinking(Assistant.Mode mode) {
      return (Boolean)BUSY.getOrDefault(mode, false);
   }

   /** Системная инструкция чата: персона + свой промт + факты по кланам. */
   private static String chatPersona() {
      EvoConfig cfg = EvoConfig.get();
      StringBuilder sb = new StringBuilder(
         "Ты помощник по кланам игрового сервера Minecraft. Общаешься по-русски, коротко и по делу: "
            + "разбираешь активность кланов, предлагаешь тактику, отвечаешь на вопросы про базу игроков. "
            + "Не выдумывай ники и цифры — бери только из данных ниже."
      );
      if (cfg.ai_prompt != null && !cfg.ai_prompt.isBlank()) {
         sb.append("\n\nПРОМТ ПОЛЬЗОВАТЕЛЯ:\n").append(cfg.ai_prompt.trim());
      }
      if (cfg.ai_use_clans) {
         String facts = ClanAnalyst.facts("");
         if (!facts.isBlank()) {
            if (facts.length() > 3000) facts = facts.substring(0, 3000) + "\n…";
            sb.append("\n\nДАННЫЕ КЛАНОВ:\n").append(facts);
         }
      }
      if (cfg.ai_think) sb.append("\n\nСначала подумай над данными молча, в ответ выведи только итог.");
      if (cfg.ai_short) sb.append("\nОтвечай кратко.");
      return sb.toString();
   }

   public static void send(Assistant.Mode mode, String text) {
      send(mode, text, null);
   }

   public static void send(Assistant.Mode mode, String text, Consumer<String> after) {
      if (!thinking(mode) && !text.isBlank()) {
         List<Assistant.Message> history = history(mode);
         StringBuilder dialog = new StringBuilder();

         for (int i = Math.max(0, history.size() - 8); i < history.size(); i++) {
            Assistant.Message m = (Assistant.Message)history.get(i);
            dialog.append(m.mine() ? "Стафф: " : "ИИ: ").append(m.text()).append('\n');
         }

         history.add(new Assistant.Message(true, text));
         BUSY.put(mode, true);
         String relevant = Knowledge.forPrompt(dialog + text);
         String system = mode == Assistant.Mode.CHAT
            ? Assistant.chatPersona() + "\n\nПОДХОДЯЩИЕ ЗАПИСИ БАЗЫ:\n" + relevant
            : "Ты редактор базы знаний помощника стаффа игрового сервера. Меняй базу только по просьбе стаффа, ничего не выдумывай, делай минимум правок: не больше 3 и без пересказов одного и того же вопроса разными словами. Верни только JSON: {\"reply\": короткий ответ стаффу, \"edits\": [{\"op\": \"set\"|\"delete\"|\"rule\", \"q\": вопрос, \"a\": ответ или текст правила}]}. set - добавить или заменить ответ на вопрос, delete - удалить вопрос, rule - правило поведения. Если менять нечего, edits пустой.\n\nПРАВИЛА:\n"
               + Config.get().ai_rules
               + "\n\nПОДХОДЯЩИЕ ЗАПИСИ БАЗЫ:\n"
               + relevant;
         EvoAiClient.chat(system, dialog + "Стафф: " + text, mode == Assistant.Mode.EDITOR ? 2000 : 0)
            .whenComplete((raw, err) -> Minecraft.getInstance().execute(() -> {
               BUSY.put(mode, false);
               String reply;
               if (err != null) {
                  Throwable t = err.getCause() != null ? err.getCause() : err;
                  reply = "Ошибка: " + t.getMessage();
                  Toasts.add(Toasts.Kind.ERROR, "Ошибка API", String.valueOf(t.getMessage()), -1022358);
               } else {
                  reply = mode == Assistant.Mode.CHAT ? raw.strip() : apply(raw);
               }

               history.add(new Assistant.Message(false, reply));
               if (after != null) {
                  after.accept(reply);
               }
            }));
      }
   }

   private static String apply(String raw) {
      JsonObject json = Learner.parse(raw);
      if (json != null && json.has("reply")) {
         StringBuilder out = new StringBuilder(json.get("reply").getAsString());
         JsonArray edits = json.has("edits") && json.get("edits").isJsonArray() ? json.getAsJsonArray("edits") : null;

         for (int i = 0; edits != null && i < Math.min(edits.size(), 5); i++) {
            try {
               JsonObject e = edits.get(i).getAsJsonObject();
               String op = e.get("op").getAsString();
               if (op.equals("rule")) {
                  Config cfg = Config.get();
                  cfg.ai_rules = (cfg.ai_rules + "\n" + e.get("a").getAsString()).strip();
                  Config.save();
                  out.append("\n[новое правило] ").append(e.get("a").getAsString());
               } else if (op.equals("delete")) {
                  boolean ok = Knowledge.delete(e.get("q").getAsString());
                  out.append(ok ? "\n[удалено] " : "\n[не найдено] ").append(e.get("q").getAsString());
               } else if (op.equals("set")) {
                  if (Knowledge.set(e.get("q").getAsString(), e.get("a").getAsString())) {
                     Stats.learned();
                  }

                  out.append("\n[записано] ").append(e.get("q").getAsString()).append(" -> ").append(e.get("a").getAsString());
               }
            } catch (Exception ex) {
               out.append("\n[правка не применена: ").append(ex.getMessage()).append(']');
            }
         }

         return out.toString();
      } else {
         return "Не получилось разобрать ответ ИИ (возможно, он оборвался). Ничего не изменено. Повторите запрос короче.";
      }
   }

   public record Message(boolean mine, String text) {
   }

   public enum Mode {
      CHAT,
      EDITOR;
   }
}
