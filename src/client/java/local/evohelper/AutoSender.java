package local.evohelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;

public final class AutoSender {
   private static final long MIN_GAP_MS = 2500L;
   private static final Random RNG = new Random();
   private static boolean wasRunning = false;
   private static long nextGlobalAtMs = 0L;
   private static long lastAnySendAtMs = 0L;
   private static int roundIndex = 0;
   private static String lastSentId = "";
   private static String lastSentText = "";
   private static int sentCount = 0;
   private static final Map<String, Long> NEXT_BY_ID = new HashMap();

   private AutoSender() {
   }

   public static int sentCount() {
      return sentCount;
   }

   public static String lastSentText() {
      return lastSentText;
   }

   public static int activeCount() {
      int n = 0;

      for (Config.AutoMessage m : Config.get().autosend_messages) {
         if (isRunnable(m)) {
            n++;
         }
      }

      return n;
   }

   private static boolean isRunnable(Config.AutoMessage m) {
      return m != null && m.on && m.text != null && !clean(m.text).isEmpty();
   }

   public static String clean(String raw) {
      if (raw == null) {
         return "";
      }

      String s = raw.replace('§', ' ').replaceAll("\\p{Cntrl}+", " ").trim();
      if (s.length() > 250) {
         s = s.substring(0, 250).trim();
      }

      return s;
   }

   public static int effectiveCooldownSec(Config.AutoMessage m) {
      int base = Math.max(5, Math.min(86400, Config.get().autosend_interval_sec));
      return m != null && m.cooldown_sec >= 5 ? Math.min(86400, m.cooldown_sec) : base;
   }

   public static void resetTimers() {
      long now = System.currentTimeMillis();
      Config cfg = Config.get();
      int base = Math.max(5, Math.min(86400, cfg.autosend_interval_sec));
      nextGlobalAtMs = now + base * 1000L;
      NEXT_BY_ID.clear();

      for (Config.AutoMessage m : cfg.autosend_messages) {
         if (isRunnable(m)) {
            NEXT_BY_ID.put(m.id, now + effectiveCooldownSec(m) * 1000L);
         }
      }
   }

   public static void tick() {
      Config cfg = Config.get();
      boolean allowed = cfg.autosend_enabled && !cfg.safe_mode && AuthManager.isUnlocked() && (!cfg.autosend_require_bot || cfg.enabled);
      Minecraft mc = Minecraft.getInstance();
      boolean inWorld = mc != null && mc.getConnection() != null && mc.player != null;
      if (allowed && inWorld) {
         List<Config.AutoMessage> active = activeList(cfg);
         if (active.isEmpty()) {
            wasRunning = false;
         } else {
            long now = System.currentTimeMillis();
            if (!wasRunning) {
               wasRunning = true;
               resetTimers();
            } else if (now - lastAnySendAtMs >= 2500L) {
               if (cfg.autosend_per_message) {
                  NEXT_BY_ID.keySet().removeIf(id -> active.stream().noneMatch(m -> m.id.equals(id)));

                  for (Config.AutoMessage m : active) {
                     long due = (Long)NEXT_BY_ID.computeIfAbsent(m.id, k -> now + effectiveCooldownSec(m) * 1000L);
                     if (now >= due) {
                        dispatch(mc, m, now);
                        NEXT_BY_ID.put(m.id, now + effectiveCooldownSec(m) * 1000L);
                        return;
                     }
                  }
               } else {
                  int base = Math.max(5, Math.min(86400, cfg.autosend_interval_sec));
                  if (nextGlobalAtMs <= 0L) {
                     nextGlobalAtMs = now + base * 1000L;
                  } else if (now >= nextGlobalAtMs) {
                     Config.AutoMessage picked = pickNext(active, cfg.autosend_random);
                     if (picked != null) {
                        dispatch(mc, picked, now);
                        nextGlobalAtMs = now + base * 1000L;
                     }
                  }
               }
            }
         }
      } else {
         wasRunning = false;
      }
   }

   private static List<Config.AutoMessage> activeList(Config cfg) {
      List<Config.AutoMessage> out = new ArrayList();

      for (Config.AutoMessage m : cfg.autosend_messages) {
         if (isRunnable(m)) {
            out.add(m);
         }
      }

      return out;
   }

   private static Config.AutoMessage pickNext(List<Config.AutoMessage> active, boolean randomOrder) {
      if (active.isEmpty()) {
         return null;
      }

      if (active.size() == 1) {
         return (Config.AutoMessage)active.get(0);
      }

      if (randomOrder) {
         List<Config.AutoMessage> candidates = new ArrayList(active.size());

         for (Config.AutoMessage m : active) {
            if (!m.id.equals(lastSentId)) {
               candidates.add(m);
            }
         }

         if (candidates.isEmpty()) {
            candidates = active;
         }

         return (Config.AutoMessage)candidates.get(RNG.nextInt(candidates.size()));
      } else {
         if (roundIndex >= active.size()) {
            roundIndex = 0;
         }

         Config.AutoMessage m = (Config.AutoMessage)active.get(roundIndex);
         roundIndex = (roundIndex + 1) % active.size();
         return m;
      }
   }

   private static boolean dispatch(Minecraft mc, Config.AutoMessage m, long now) {
      if (mc != null && mc.getConnection() != null) {
         String msg = clean(m.text);
         if (msg.isEmpty()) {
            return false;
         }

         Runnable sendTask = () -> {
            if (mc.getConnection() != null) {
               if (msg.startsWith("/")) {
                  String cmd = msg.substring(1).trim();
                  if (cmd.isEmpty()) {
                     return;
                  }

                  Learner.SELF.add(cmd);
                  mc.getConnection().sendCommand(cmd);
               } else {
                  mc.getConnection().sendChat(msg);
               }
            }
         };
         if (mc.isSameThread()) {
            sendTask.run();
         } else {
            mc.execute(sendTask);
         }

         lastAnySendAtMs = now;
         lastSentId = m.id;
         lastSentText = msg;
         sentCount++;
         return true;
      } else {
         return false;
      }
   }

   public static boolean sendNow(Config.AutoMessage m) {
      if (AuthManager.isUnlocked() && m != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc != null && mc.getConnection() != null) {
            long now = System.currentTimeMillis();
            if (!dispatch(mc, m, now)) {
               return false;
            }

            if (Config.get().autosend_per_message) {
               NEXT_BY_ID.put(m.id, now + effectiveCooldownSec(m) * 1000L);
            } else {
               int base = Math.max(5, Math.min(86400, Config.get().autosend_interval_sec));
               nextGlobalAtMs = now + base * 1000L;
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean sendNextNow() {
      Config cfg = Config.get();
      List<Config.AutoMessage> active = activeList(cfg);
      if (active.isEmpty()) {
         return false;
      }

      Config.AutoMessage next = pickNext(active, cfg.autosend_random);
      return sendNow(next);
   }

   public static long nextInSec(Config.AutoMessage m) {
      Config cfg = Config.get();
      if (!cfg.autosend_enabled || !wasRunning || !isRunnable(m)) {
         return -1L;
      }

      if (!cfg.autosend_per_message) {
         return -1L;
      }

      Long due = (Long)NEXT_BY_ID.get(m.id);
      return due == null ? -1L : Math.max(0L, (due - System.currentTimeMillis() + 999L) / 1000L);
   }

   public static long nextGlobalInSec() {
      Config cfg = Config.get();
      if (cfg.autosend_enabled && wasRunning && activeCount() != 0) {
         long now = System.currentTimeMillis();
         if (cfg.autosend_per_message) {
            long best = Long.MAX_VALUE;

            for (Config.AutoMessage m : cfg.autosend_messages) {
               if (isRunnable(m)) {
                  Long due = (Long)NEXT_BY_ID.get(m.id);
                  if (due != null) {
                     best = Math.min(best, due);
                  }
               }
            }

            return best == Long.MAX_VALUE ? -1L : Math.max(0L, (best - now + 999L) / 1000L);
         } else {
            return nextGlobalAtMs <= 0L ? -1L : Math.max(0L, (nextGlobalAtMs - now + 999L) / 1000L);
         }
      } else {
         return -1L;
      }
   }

   public static String statusLine() {
      Config cfg = Config.get();
      if (!cfg.autosend_enabled) {
         return "выключено";
      }

      if (cfg.safe_mode) {
         return "пауза (безопасный режим)";
      }

      if (cfg.autosend_require_bot && !cfg.enabled) {
         return "пауза (бот выключен)";
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.getConnection() == null || mc.player == null) {
         return "ждёт входа на сервер";
      }

      if (activeCount() == 0) {
         return "нет включённых сообщений";
      }

      long sec = nextGlobalInSec();
      return sec < 0L ? "запускается..." : "следующее через " + formatDuration(sec);
   }

   public static String formatDuration(long sec) {
      if (sec < 60L) {
         return sec + " с";
      } else if (sec < 3600L) {
         long m = sec / 60L;
         long s = sec % 60L;
         return s == 0L ? m + " мин" : m + " мин " + s + " с";
      } else {
         long h = sec / 3600L;
         long m = sec % 3600L / 60L;
         return m == 0L ? h + " ч" : h + " ч " + m + " мин";
      }
   }
}
