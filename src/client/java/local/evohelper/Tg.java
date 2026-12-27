package local.evohelper;

import java.util.concurrent.CompletableFuture;

/**
 * Заглушка Telegram-бота: в EvoHelper бот убран полностью.
 * Класс оставлен только чтобы не ломать старые вызовы (уведомления, журналы).
 */
public final class Tg {
   public static String status = "Telegram отключён в EvoHelper";

   private Tg() {
   }

   public static void start() {
   }

   public static void goodbye() {
   }

   public static void entry(Object entry) {
   }

   public static void proposal(Object proposal) {
   }

   public static void forward(Toasts.Kind kind, String title, String text) {
   }

   public static void updateNotice(String title, String text, boolean hasJar) {
   }

   public static CompletableFuture<String> test() {
      return CompletableFuture.completedFuture("Telegram отключён");
   }
}
