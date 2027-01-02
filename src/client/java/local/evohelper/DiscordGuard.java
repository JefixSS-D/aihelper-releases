package local.evohelper;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class DiscordGuard {
   private static final long FAST_POLL_MS = 45L;
   private static final long SLOW_POLL_MS = 1000L;
   private static final long RESTORE_DEBOUNCE_MS = 1200L;
   private static volatile ScheduledExecutorService exec;
   private static volatile boolean sharing = false;
   private static volatile boolean manual = false;
   private static volatile String source = "";
   private static volatile String lastDiag = "";
   private static volatile boolean startupLogged = false;
   private static long quietSinceMs = 0L;
   private static long lastSlowCheckMs = 0L;
   private static String lastSlowHit = null;
   private static boolean prevFastActive = false;
   private static long shareStartMs = 0L;
   private static long lastShareLogMs = 0L;

   private DiscordGuard() {
   }

   public static boolean isSharing() {
      return sharing || manual;
   }

   /** Ручной режим "демка": включается клавишей и галочкой в меню. */
   public static boolean isManual() {
      return manual;
   }

   public static void setManual(boolean on) {
      if (manual == on) {
         return;
      }

      manual = on;
      Config cfg = Config.get();
      if (on) {
         source = "manual";
         EvoHelperClient.LOG.info("Демка включена вручную — меню, тосты, сообщения и подсветка скрыты");
         PanicMode.hideForStream(cfg.keep_stealth_overlay_on_share);
      } else {
         source = "";
         EvoHelperClient.LOG.info("Демка выключена вручную — возвращаю меню и подсветку");
         PanicMode.restoreAfterStream();
      }
   }

   public static boolean toggleManual() {
      setManual(!manual);
      return manual;
   }

   public static String source() {
      return source;
   }

   public static String lastDiag() {
      return lastDiag;
   }

   public static String logDiagnosticsNow() {
      if (!WinCapture.isWindows()) {
         return "доступно только на Windows 10/11";
      }

      String diag = WinCapture.dumpCaptureDiagnostics();
      lastDiag = diag;
      EvoHelperClient.LOG.info("DiscordGuard diagnostics: {}", diag);
      return diag;
   }

   public static synchronized void start() {
      if (WinCapture.isWindows() && exec == null) {
         exec = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "evohelper-discord-guard");
            t.setDaemon(true);
            return t;
         });
         exec.scheduleWithFixedDelay(DiscordGuard::pollSafe, 500L, 45L, TimeUnit.MILLISECONDS);
      }
   }

   public static synchronized void stop() {
      ScheduledExecutorService s = exec;
      exec = null;
      if (s != null) {
         s.shutdownNow();
      }

      sharing = false;
      source = "";
      quietSinceMs = 0L;
      lastSlowHit = null;
      prevFastActive = false;
   }

   private static void pollSafe() {
      try {
         Config cfg = Config.get();
         long now = System.currentTimeMillis();
         if (!cfg.auto_hide_on_discord_share && !cfg.auto_hide_on_obs && !cfg.auto_hide_on_any_capture) {
            sharing = false;
            source = "";
            quietSinceMs = 0L;
            lastSlowHit = null;
            prevFastActive = false;
            if (!startupLogged) {
               startupLogged = true;
               String diag = WinCapture.dumpCaptureDiagnostics();
               lastDiag = diag;
               EvoHelperClient.LOG.info("DiscordGuard started (all disabled): {}", diag);
            }

            return;
         }

         String fastHit = WinCapture.detectFastLogCapture(cfg.auto_hide_on_discord_share, cfg.auto_hide_on_obs);
         boolean fastActive = fastHit != null;
         if (prevFastActive && !fastActive) {
            lastSlowCheckMs = 0L;
         }

         prevFastActive = fastActive;
         String detected = fastHit;
         if (detected == null) {
            if (now - lastSlowCheckMs >= 1000L) {
               lastSlowCheckMs = now;
               lastSlowHit = WinCapture.detectSlowOsCapture(cfg.auto_hide_on_discord_share, cfg.auto_hide_on_obs, cfg.auto_hide_on_any_capture);
            }

            detected = lastSlowHit;
         }

         if (detected == null && cfg.auto_hide_on_hook_dll) {
            detected = WinCapture.detectInjectedHook(cfg.auto_hide_on_discord_share, cfg.auto_hide_on_obs);
         }

         boolean nowSharing = detected != null;
         if (nowSharing) {
            quietSinceMs = 0L;
            if (!sharing) {
               sharing = true;
               source = detected;
               shareStartMs = now;
               lastShareLogMs = now;
               EvoHelperClient.LOG
                  .info("Screen share detected ({}) — hiding instantly & purging AI messages (keepStealth={})", detected, cfg.keep_stealth_overlay_on_share);
               PanicMode.hideForStream(cfg.keep_stealth_overlay_on_share);
            } else {
               source = detected;
            }

            if (now - lastShareLogMs >= 10000L) {
               lastShareLogMs = now;
               EvoHelperClient.LOG
                  .info(
                     "Демка активна {} с (источник={}, discordHook={}, obsHook={}) — меню и подсветка скрыты",
                     (now - shareStartMs) / 1000L,
                     source,
                     WinCapture.isDiscordHookLoaded(),
                     WinCapture.isObsHookLoaded()
                  );
            }
         } else if (sharing) {
            if (quietSinceMs == 0L) {
               quietSinceMs = now;
            } else if (now - quietSinceMs >= 1200L) {
               sharing = false;
               source = "";
               quietSinceMs = 0L;
               if (cfg.auto_restore_after_share && !manual) {
                  PanicMode.restoreAfterStream();
               } else {
                  EvoHelperClient.LOG.info("Screen share ended (auto-restore disabled)");
               }
            }
         }

         if (!startupLogged) {
            startupLogged = true;
            String diag = WinCapture.dumpCaptureDiagnostics();
            lastDiag = diag;
            EvoHelperClient.LOG
               .info(
                  "DiscordGuard started (discord={}, obs={}, any_capture={}): {}",
                  new Object[]{cfg.auto_hide_on_discord_share, cfg.auto_hide_on_obs, cfg.auto_hide_on_any_capture, diag}
               );
         }
      } catch (Throwable t) {
         EvoHelperClient.LOG.warn("DiscordGuard poll error: {}", t.toString());
      }
   }
}
