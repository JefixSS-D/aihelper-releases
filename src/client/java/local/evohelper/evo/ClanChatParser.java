package local.evohelper.evo;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Разбор клана прямо из чата — копия парсера EvoChat 1.2.0
 * (Grend/chatlogger/parser/ChatMessageParser, CHAT_PATTERN из его {@code <clinit>}):
 *
 * <pre>
 * ([A-Za-zА-Яа-яЁё][A-Za-z0-9_А-Яа-яЁё]*)[^\[]*\[([^\]]+)\]\s*\[(\d+)\]:
 * </pre>
 *
 * Группы: 1 — ник, 2 — клан, 3 — уровень. Отбраковка как у них: ник не из одних цифр,
 * длина 1..16; уровень 1..1000. Найденное сразу пишется в базу кланов с источником "чат",
 * отметку «проверено» ставит только /statistics из меню (это наша доработка).
 */
public final class ClanChatParser {
   private static final Pattern CHAT_PATTERN = Pattern.compile(
      "([A-Za-zА-Яа-яЁё][A-Za-z0-9_А-Яа-яЁё]*)[^\\[]*\\[([^\\]]+)\\]\\s*\\[(\\d+)\\]:"
   );

   private ClanChatParser() {
   }

   /** true — если строка распознана как сообщение игрока и запись в базе обновлена. */
   public static boolean parse(String line) {
      if (line == null || line.isEmpty()) {
         return false;
      }

      try {
         Matcher m = CHAT_PATTERN.matcher(line);
         if (!m.find()) {
            return false;
         }

         String nick = m.group(1);
         if (nick.matches("^\\d+$") || nick.length() < 1 || nick.length() > 16) {
            return false;
         }

         String clan = m.group(2);
         if (clan == null || clan.isBlank()) {
            return false;
         }

         int level;
         try {
            level = Integer.parseInt(m.group(3));
         } catch (NumberFormatException e) {
            return false;
         }
         if (level < 1 || level > 1000) {
            return false;
         }

         ClanBase.see(nick, clan, level, "чат");
         return true;
      } catch (Throwable t) {
         return false;
      }
   }
}
