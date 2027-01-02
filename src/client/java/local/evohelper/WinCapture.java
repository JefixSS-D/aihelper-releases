package local.evohelper;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.foreign.Linker.Option;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

public final class WinCapture {
   private static final int WDA_EXCLUDEFROMCAPTURE = 17;
   private static final long HKEY_CURRENT_USER = -2147483647L;
   private static final long HKEY_LOCAL_MACHINE = -2147483646L;
   private static final int KEY_READ_64 = 131353;
   private static final int ERROR_SUCCESS = 0;
   private static final int ERROR_FILE_NOT_FOUND = 2;
   private static final int ERROR_NO_MORE_ITEMS = 259;
   private static final int PROCESS_QUERY_LIMITED_INFORMATION = 4096;
   private static final String[] CAPTURE_STORE_PATHS = new String[]{
      "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore\\graphicsCaptureWithoutBorder\\NonPackaged",
      "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore\\graphicsCaptureProgrammatic\\NonPackaged",
      "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore\\graphicsCaptureWithoutBorder",
      "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore\\graphicsCaptureProgrammatic",
      "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore\\screenCapture\\NonPackaged",
      "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore\\screenCapture"
   };
   private static final String[] DISCORD_KEYS = new String[]{
      "discord",
      "vesktop",
      "equibop",
      "armcord",
      "legcord",
      "betterdiscord",
      "vencord",
      "dorion",
      "phoenix",
      "rustcord",
      "dolphin",
      "abaddon",
      "webcord"
   };
   private static final String[] OBS_KEYS = new String[]{"obs64", "obs32", "obs-studio"};
   private static final String[] OTHER_CAPTURE_KEYS = new String[]{
      "streamlabs",
      "chrome",
      "msedge",
      "brave",
      "opera",
      "vivaldi",
      "firefox",
      "yandex",
      "browser",
      "zoom",
      "teams",
      "ms-teams",
      "slack",
      "telegram",
      "bandicam",
      "sharex",
      "screenrecorder"
   };
   private static final String[] STREAM_TITLE_MARKERS = new String[]{
      "screen share",
      "stop streaming",
      "go live",
      "демонстрация экрана",
      "демонстрации экрана",
      "показ экрана",
      "остановить трансляцию",
      "вы ведете трансляцию",
      "вы ведёте трансляцию"
   };
   private static final boolean IS_WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
   private static volatile boolean initialized = false;
   private static volatile boolean available = false;
   private static volatile boolean regReady = false;
   private static volatile boolean enumReady = false;
   private static volatile boolean discordDetectReady = false;
   private static volatile String lastStatus = IS_WINDOWS ? "не проверено" : "доступно только на Windows 10/11";
   private static MethodHandle findWindowW;
   private static MethodHandle getWindowThreadProcessId;
   private static MethodHandle setWindowDisplayAffinity;
   private static MethodHandle getWindowDisplayAffinity;
   private static MethodHandle regOpenKeyExW;
   private static MethodHandle regEnumKeyExW;
   private static MethodHandle regQueryValueExW;
   private static MethodHandle regCloseKey;
   private static final long FILETIME_UNIX_EPOCH = 116444736000000000L;
   private static final int GWL_EXSTYLE = -20;
   private static final int WS_EX_TOPMOST = 8;
   private static final int WS_EX_TOOLWINDOW = 128;
   private static MethodHandle enumWindows;
   private static MethodHandle isWindowVisible;
   private static MethodHandle getWindowTextW;
   private static MethodHandle getClassNameW;
   private static MethodHandle getWindowRect;
   private static MethodHandle getWindowLongW;
   private static MethodHandle openProcess;
   private static MethodHandle queryFullProcessImageNameW;
   private static MethodHandle closeHandle;
   private static MethodHandle getModuleHandleW;
   private static MethodHandle enumCallbackTarget;
   private static final AtomicReference<String> ENUM_MATCH = new AtomicReference(null);
   private static final int[] ENUM_DISCORD_COUNT = new int[]{0};
   private static final List<String> ENUM_DISCORD_META = new ArrayList();
   private static volatile boolean enumDiagMode = false;

   private WinCapture() {
   }

   public static boolean isWindows() {
      return IS_WINDOWS;
   }

   public static String lastStatus() {
      return lastStatus;
   }

   public static String apiSummary() {
      if (!IS_WINDOWS) {
         return "non-windows";
      }

      if (!initialized) {
         ensureInit();
      }

      return "wda="
         + available
         + ", reg="
         + regReady
         + ", enum="
         + enumReady
         + ", os="
         + System.getProperty("os.name")
         + " "
         + System.getProperty("os.version");
   }

   public static void prepareHeadlessIfWindows() {
      if (IS_WINDOWS) {
         try {
            if (System.getProperty("java.awt.headless") == null) {
               System.setProperty("java.awt.headless", "false");
            }
         } catch (SecurityException var1) {
         }
      }
   }

   private static synchronized boolean ensureInit() {
      if (initialized) {
         return available;
      }

      initialized = true;
      if (!IS_WINDOWS) {
         available = false;
         lastStatus = "доступно только на Windows 10/11";
         return false;
      }

      try {
         Linker linker = Linker.nativeLinker();
         SymbolLookup user32 = SymbolLookup.libraryLookup("user32.dll", Arena.global());
         findWindowW = linker.downcallHandle(
            (MemorySegment)user32.find("FindWindowW").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.ADDRESS, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS}),
            new Option[0]
         );
         getWindowThreadProcessId = linker.downcallHandle(
            (MemorySegment)user32.find("GetWindowThreadProcessId").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS}),
            new Option[0]
         );
         setWindowDisplayAffinity = linker.downcallHandle(
            (MemorySegment)user32.find("SetWindowDisplayAffinity").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.JAVA_INT}),
            new Option[0]
         );
         getWindowDisplayAffinity = linker.downcallHandle(
            (MemorySegment)user32.find("GetWindowDisplayAffinity").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS}),
            new Option[0]
         );
         available = true;
         lastStatus = "готово";
         initDiscordDetection(linker, user32);
      } catch (Throwable t) {
         available = false;
         lastStatus = "не удалось загрузить user32.dll: " + t.getClass().getSimpleName();
         EvoHelperClient.LOG.warn("WinCapture unavailable: {}", t.toString());
      }

      return available;
   }

   private static void initDiscordDetection(Linker linker, SymbolLookup user32) {
      try {
         SymbolLookup advapi32 = SymbolLookup.libraryLookup("advapi32.dll", Arena.global());
         regOpenKeyExW = linker.downcallHandle(
            (MemorySegment)advapi32.find("RegOpenKeyExW").orElseThrow(),
            FunctionDescriptor.of(
               ValueLayout.JAVA_INT,
               new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS}
            ),
            new Option[0]
         );
         regEnumKeyExW = linker.downcallHandle(
            (MemorySegment)advapi32.find("RegEnumKeyExW").orElseThrow(),
            FunctionDescriptor.of(
               ValueLayout.JAVA_INT,
               new MemoryLayout[]{
                  ValueLayout.ADDRESS,
                  ValueLayout.JAVA_INT,
                  ValueLayout.ADDRESS,
                  ValueLayout.ADDRESS,
                  ValueLayout.ADDRESS,
                  ValueLayout.ADDRESS,
                  ValueLayout.ADDRESS,
                  ValueLayout.ADDRESS
               }
            ),
            new Option[0]
         );
         regQueryValueExW = linker.downcallHandle(
            (MemorySegment)advapi32.find("RegQueryValueExW").orElseThrow(),
            FunctionDescriptor.of(
               ValueLayout.JAVA_INT,
               new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS}
            ),
            new Option[0]
         );
         regCloseKey = linker.downcallHandle(
            (MemorySegment)advapi32.find("RegCloseKey").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS}),
            new Option[0]
         );
         regReady = true;
      } catch (Throwable t) {
         EvoHelperClient.LOG.warn("WinCapture Registry API unavailable: {}", t.toString());
      }

      try {
         SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
         enumWindows = linker.downcallHandle(
            (MemorySegment)user32.find("EnumWindows").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.JAVA_LONG}),
            new Option[0]
         );
         isWindowVisible = linker.downcallHandle(
            (MemorySegment)user32.find("IsWindowVisible").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS}),
            new Option[0]
         );
         getWindowTextW = linker.downcallHandle(
            (MemorySegment)user32.find("GetWindowTextW").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT}),
            new Option[0]
         );

         try {
            getClassNameW = linker.downcallHandle(
               (MemorySegment)user32.find("GetClassNameW").orElseThrow(),
               FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT}),
               new Option[0]
            );
            getWindowRect = linker.downcallHandle(
               (MemorySegment)user32.find("GetWindowRect").orElseThrow(),
               FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.ADDRESS}),
               new Option[0]
            );
            getWindowLongW = linker.downcallHandle(
               (MemorySegment)user32.find("GetWindowLongW").orElseThrow(),
               FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.JAVA_INT}),
               new Option[0]
            );
         } catch (Throwable var5) {
         }

         openProcess = linker.downcallHandle(
            (MemorySegment)kernel32.find("OpenProcess").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.ADDRESS, new MemoryLayout[]{ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT}),
            new Option[0]
         );
         queryFullProcessImageNameW = linker.downcallHandle(
            (MemorySegment)kernel32.find("QueryFullProcessImageNameW").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS}),
            new Option[0]
         );
         closeHandle = linker.downcallHandle(
            (MemorySegment)kernel32.find("CloseHandle").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS}),
            new Option[0]
         );

         try {
            getModuleHandleW = linker.downcallHandle(
               (MemorySegment)kernel32.find("GetModuleHandleW").orElseThrow(),
               FunctionDescriptor.of(ValueLayout.ADDRESS, new MemoryLayout[]{ValueLayout.ADDRESS}),
               new Option[0]
            );
         } catch (Throwable var4) {
         }

         enumCallbackTarget = MethodHandles.lookup()
            .findStatic(WinCapture.class, "onEnumWindow", MethodType.methodType(int.class, MemorySegment.class, new Class[]{long.class}));
         enumReady = true;
      } catch (Throwable t) {
         EvoHelperClient.LOG.warn("WinCapture EnumWindows API unavailable: {}", t.toString());
      }

      discordDetectReady = regReady || enumReady;
   }

   public static boolean excludeFromCapture(String uniqueWindowTitle) {
      if (uniqueWindowTitle == null || uniqueWindowTitle.isBlank()) {
         return false;
      }

      if (!ensureInit()) {
         return false;
      }

      int currentPid = (int)ProcessHandle.current().pid();

      try {
         Arena arena = Arena.ofConfined();

         boolean var17;
         label106: {
            boolean var18;
            label107: {
               label108: {
                  int ok;
                  label109: {
                     boolean pidOut;
                     try {
                        MemorySegment titleSeg = arena.allocateFrom(uniqueWindowTitle, StandardCharsets.UTF_16LE);
                        MemorySegment hwnd = (MemorySegment)findWindowW.invokeExact(MemorySegment.NULL, titleSeg);
                        if (hwnd != null && hwnd.address() != 0L) {
                           MemorySegment pidOutx = arena.allocate(ValueLayout.JAVA_INT);
                           int tid = (int)getWindowThreadProcessId.invokeExact(hwnd, pidOutx);
                           if (tid != 0 && pidOutx.get(ValueLayout.JAVA_INT, 0L) == currentPid) {
                              ok = (int)setWindowDisplayAffinity.invokeExact(hwnd, 17);
                              if (ok == 0) {
                                 lastStatus = "Windows отклонила WDA_EXCLUDEFROMCAPTURE";
                                 var17 = false;
                                 break label106;
                              }

                              MemorySegment affOut = arena.allocate(ValueLayout.JAVA_INT);
                              int got = (int)getWindowDisplayAffinity.invokeExact(hwnd, affOut);
                              int actual = affOut.get(ValueLayout.JAVA_INT, 0L);
                              if (got != 0 && actual == 17) {
                                 lastStatus = "скрыто от захвата (WDA_EXCLUDEFROMCAPTURE)";
                                 var18 = true;
                                 break label107;
                              }

                              lastStatus = "не подтверждено (affinity=" + actual + ")";
                              var18 = false;
                              break label108;
                           }

                           lastStatus = "найдено чужое окно с таким заголовком";
                           ok = 0;
                           break label109;
                        }

                        lastStatus = "окно оверлея ещё не найдено";
                        pidOut = false;
                     } catch (Throwable var13) {
                        if (arena != null) {
                           try {
                              arena.close();
                           } catch (Throwable var12) {
                              var13.addSuppressed(var12);
                           }
                        }

                        throw var13;
                     }

                     if (arena != null) {
                        arena.close();
                     }

                     return pidOut;
                  }

                  if (arena != null) {
                     arena.close();
                  }

                  return ok != 0;
               }

               if (arena != null) {
                  arena.close();
               }

               return var18;
            }

            if (arena != null) {
               arena.close();
            }

            return var18;
         }

         if (arena != null) {
            arena.close();
         }

         return var17;
      } catch (Throwable t) {
         lastStatus = "ошибка скрытия: " + t.getClass().getSimpleName();
         EvoHelperClient.LOG.warn("SetWindowDisplayAffinity failed: {}", t.toString());
         return false;
      }
   }

   public static String detectDiscordScreenShare() {
      return detectScreenShare(true, false, false);
   }

   public static String detectScreenShare(boolean includeOther) {
      return detectScreenShare(true, includeOther, includeOther);
   }

   public static String detectScreenShare(boolean includeDiscord, boolean includeObs, boolean includeOther) {
      String fast = detectFastLogCapture(includeDiscord, includeObs);
      return fast != null ? fast : detectSlowOsCapture(includeDiscord, includeObs, includeOther);
   }

   public static String detectFastLogCapture(boolean includeDiscord, boolean includeObs) {
      if (!IS_WINDOWS) {
         return null;
      }

      if (includeObs) {
         String obsHit = ObsLogWatcher.detectActive();
         if (obsHit != null) {
            return obsHit;
         }
      }

      if (includeDiscord) {
         String logHit = DiscordLogWatcher.detectActive();
         if (logHit != null) {
            return logHit;
         }
      }

      return null;
   }

   public static String detectSlowOsCapture(boolean includeDiscord, boolean includeObs, boolean includeOther) {
      if (!IS_WINDOWS) {
         return null;
      }

      if (!initialized) {
         ensureInit();
      }

      if (!discordDetectReady) {
         return null;
      }

      if (regReady) {
         String wgc = detectWgcCapture(includeDiscord, includeObs, includeOther);
         if (wgc != null) {
            return wgc;
         }
      }

      if (includeDiscord && enumReady) {
         String win = detectDiscordStreamWindow(false);
         if (win != null) {
            return win;
         }
      }

      return null;
   }

   /**
    * Хук захвата, загруженный прямо в процесс игры: Discord (DiscordHook64.dll)
    * или OBS (graphics-hook64.dll). Это единственный признак, который Discord
    * оставляет на своей стороне, поэтому он идёт как резервный источник.
    */
   public static String detectInjectedHook(boolean includeDiscord, boolean includeObs) {
      if (!IS_WINDOWS) {
         return null;
      }

      if (includeDiscord && isDiscordHookLoaded()) {
         return "discord-hook";
      }

      if (includeObs && isObsHookLoaded()) {
         return "obs-hook";
      }

      return null;
   }

   public static boolean isDiscordHookLoaded() {
      return isModuleLoaded("DiscordHook64.dll", "DiscordHook.dll");
   }

   public static boolean isObsHookLoaded() {
      return isModuleLoaded("graphics-hook64.dll", "graphics-hook32.dll");
   }

   private static boolean isModuleLoaded(String... dlls) {
      if (IS_WINDOWS && getModuleHandleW != null) {
         try {
            Arena arena = Arena.ofConfined();

            boolean var8;
            label67: {
               try {
                  for (String dll : dlls) {
                     MemorySegment seg = arena.allocateFrom(dll, StandardCharsets.UTF_16LE);
                     MemorySegment h = (MemorySegment)getModuleHandleW.invokeExact(seg);
                     if (h != null && h.address() != 0L) {
                        var8 = true;
                        break label67;
                     }
                  }
               } catch (Throwable var10) {
                  if (arena != null) {
                     try {
                        arena.close();
                     } catch (Throwable var9) {
                        var10.addSuppressed(var9);
                     }
                  }

                  throw var10;
               }

               if (arena != null) {
                  arena.close();
               }

               return false;
            }

            if (arena != null) {
               arena.close();
            }

            return var8;
         } catch (Throwable var11) {
            return false;
         }
      } else {
         return false;
      }
   }

   private static String fmtAgo(long filetime, long nowSec) {
      if (filetime <= 0L) {
         return String.valueOf(filetime);
      } else {
         long unix = (filetime - 116444736000000000L) / 10000000L;
         long ago = nowSec - unix;
         if (ago < 0L) {
            return "future";
         } else if (ago < 120L) {
            return ago + "s";
         } else if (ago < 7200L) {
            return ago / 60L + "m";
         } else {
            return ago < 172800L ? ago / 3600L + "h" : ago / 86400L + "d";
         }
      }
   }

   public static String dumpCaptureDiagnostics() {
      if (!IS_WINDOWS) {
         return "non-windows";
      }

      if (!initialized) {
         ensureInit();
      }

      long nowSec = System.currentTimeMillis() / 1000L;
      StringBuilder sb = new StringBuilder();
      sb.append(apiSummary())
         .append("; hide_on_capture=")
         .append(Config.get().hide_on_capture)
         .append(", onlyOnShare=")
         .append(Config.get().stealth_only_on_share)
         .append(", obs=")
         .append(Config.get().auto_hide_on_obs)
         .append(", overlayOpen=")
         .append(StealthOverlay.isOpen())
         .append(", win=")
         .append(StealthOverlay.windowSizeSummary())
         .append(", wdaVerified=")
         .append(StealthOverlay.isWdaVerified())
         .append(", wdaStatus=")
         .append(lastStatus);
      if (!regReady) {
         sb.append("; reg=unavailable");
      } else {
         try {
            Arena arena = Arena.ofConfined();

            try {
               MemorySegment nameBuf = arena.allocate(1024L);
               MemorySegment nameLen = arena.allocate(ValueLayout.JAVA_INT);
               MemorySegment hKeyOut = arena.allocate(ValueLayout.ADDRESS);
               MemorySegment subKeyOut = arena.allocate(ValueLayout.ADDRESS);
               MemorySegment valStartName = arena.allocateFrom("LastUsedTimeStart", StandardCharsets.UTF_16LE);
               MemorySegment valStopName = arena.allocateFrom("LastUsedTimeStop", StandardCharsets.UTF_16LE);
               MemorySegment dataBuf = arena.allocate(ValueLayout.JAVA_LONG);
               MemorySegment dataSize = arena.allocate(ValueLayout.JAVA_INT);
               List<String> capNames = new ArrayList();
               MemorySegment storeRoot = arena.allocateFrom(
                  "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\CapabilityAccessManager\\ConsentStore", StandardCharsets.UTF_16LE
               );
               if ((int)regOpenKeyExW.invokeExact(MemorySegment.ofAddress(-2147483647L), storeRoot, 0, 131353, hKeyOut) == 0) {
                  MemorySegment rootKey = hKeyOut.get(ValueLayout.ADDRESS, 0L);

                  try {
                     for (int idx = 0; idx < 256; idx++) {
                        nameLen.set(ValueLayout.JAVA_INT, 0L, 511);
                        int er = (int)regEnumKeyExW.invokeExact(
                           rootKey, idx, nameBuf, nameLen, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL
                        );
                        if (er == 259) {
                           break;
                        }

                        if (er == 0) {
                           int chars = nameLen.get(ValueLayout.JAVA_INT, 0L);
                           if (chars > 0) {
                              String cap = new String(nameBuf.asSlice(0L, chars * 2L).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_16LE);
                              String cl = cap.toLowerCase(Locale.ROOT);
                              if (cl.contains("captur")
                                 || cl.contains("screen")
                                 || cl.contains("record")
                                 || cl.contains("graphic")
                                 || cl.contains("broadcast")
                                 || cl.contains("mirror")) {
                                 capNames.add(cap);
                              }
                           }
                        }
                     }
                  } finally {
                     int ce = (int)regCloseKey.invokeExact(rootKey);
                  }
               }

               if (!capNames.isEmpty()) {
                  sb.append("; caps=").append(capNames);
               }

               long[] hives = new long[]{-2147483647L, -2147483646L};
               String[] hiveNames = new String[]{"HKCU", "HKLM"};
               int foundPaths = 0;
               int activeAny = 0;
               List<WinCapture.ConsentEntry> allEntries = new ArrayList();

               for (int hi = 0; hi < hives.length; hi++) {
                  MemorySegment hive = MemorySegment.ofAddress(hives[hi]);

                  for (String path : CAPTURE_STORE_PATHS) {
                     MemorySegment pathSeg = arena.allocateFrom(path, StandardCharsets.UTF_16LE);
                     int rc = (int)regOpenKeyExW.invokeExact(hive, pathSeg, 0, 131353, hKeyOut);
                     if (rc == 0) {
                        foundPaths++;
                        MemorySegment hKey = hKeyOut.get(ValueLayout.ADDRESS, 0L);
                        String shortPath = path.substring(path.indexOf("ConsentStore\\") + "ConsentStore\\".length());

                        try {
                           for (int idx = 0; idx < 256; idx++) {
                              nameLen.set(ValueLayout.JAVA_INT, 0L, 511);
                              int er = (int)regEnumKeyExW.invokeExact(
                                 hKey, idx, nameBuf, nameLen, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL
                              );
                              if (er == 259) {
                                 break;
                              }

                              if (er == 0) {
                                 int chars = nameLen.get(ValueLayout.JAVA_INT, 0L);
                                 if (chars > 0) {
                                    String subName = new String(nameBuf.asSlice(0L, chars * 2L).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_16LE);
                                    MemorySegment subSeg = arena.allocateFrom(subName, StandardCharsets.UTF_16LE);
                                    if ((int)regOpenKeyExW.invokeExact(hKey, subSeg, 0, 131353, subKeyOut) == 0) {
                                       MemorySegment subKey = subKeyOut.get(ValueLayout.ADDRESS, 0L);

                                       try {
                                          long start = readRegQword(subKey, valStartName, dataBuf, dataSize);
                                          long stop = readRegQword(subKey, valStopName, dataBuf, dataSize);
                                          boolean active = isActiveCapture(start, stop);
                                          if (active) {
                                             activeAny++;
                                          }

                                          if (start > 0L || active) {
                                             allEntries.add(
                                                new WinCapture.ConsentEntry(hiveNames[hi] + "\\" + shortPath + "/" + safeAppName(subName), start, stop, active)
                                             );
                                          }
                                       } finally {
                                          int var41 = (int)regCloseKey.invokeExact(subKey);
                                       }
                                    }
                                 }
                              }
                           }
                        } finally {
                           int var43 = (int)regCloseKey.invokeExact(hKey);
                        }
                     }
                  }
               }

               allEntries.sort((a, b) -> {
                  if (a.active != b.active) {
                     return a.active ? -1 : 1;
                  } else {
                     return Long.compare(b.start, a.start);
                  }
               });
               List<String> top = new ArrayList();

               for (int i = 0; i < Math.min(8, allEntries.size()); i++) {
                  WinCapture.ConsentEntry ce = (WinCapture.ConsentEntry)allEntries.get(i);
                  top.add(
                     ce.label
                        + "[s="
                        + fmtAgo(ce.start, nowSec)
                        + ",e="
                        + fmtAgo(ce.stop, nowSec)
                        + (ce.start > ce.stop && ce.stop > 0L ? ",s>e" : "")
                        + (ce.active ? ",ACTIVE" : "")
                        + "]"
                  );
               }

               sb.append("; paths=").append(foundPaths).append(", total=").append(allEntries.size()).append(", activeAny=").append(activeAny);
               if (!top.isEmpty()) {
                  sb.append(", newest=").append(top);
               }
            } catch (Throwable var66) {
               if (arena != null) {
                  try {
                     arena.close();
                  } catch (Throwable var62) {
                     var66.addSuppressed(var62);
                  }
               }

               throw var66;
            }

            if (arena != null) {
               arena.close();
            }
         } catch (Throwable t) {
            sb.append("; regErr=").append(t.toString());
         }
      }

      if (enumReady) {
         String winMatch = detectDiscordStreamWindow(true);
         sb.append("; discordWindows=").append(ENUM_DISCORD_COUNT[0]).append(", winMatch=").append(winMatch == null ? "none" : winMatch);
         if (!ENUM_DISCORD_META.isEmpty()) {
            sb.append(", winMeta=").append(ENUM_DISCORD_META);
         }
      }

      sb.append("; hookDll=").append(isDiscordHookLoaded());
      sb.append("; obsHookDll=").append(isObsHookLoaded());
      sb.append("; discordLog=[").append(DiscordLogWatcher.diagnostics()).append(']');
      sb.append("; obsLog=[").append(ObsLogWatcher.diagnostics()).append(']');
      return sb.toString();
   }

   private static boolean isActiveCapture(long start, long stop) {
      return start > 0L && (stop == 0L || start > stop);
   }

   private static String detectWgcCapture(boolean includeDiscord, boolean includeObs, boolean includeOther) {
      if (!includeDiscord && !includeObs && !includeOther) {
         return null;
      }

      try {
         Arena arena = Arena.ofConfined();

         String var40;
         label355: {
            try {
               MemorySegment hKeyOut = arena.allocate(ValueLayout.ADDRESS);
               MemorySegment nameBuf = arena.allocate(1024L);
               MemorySegment nameLen = arena.allocate(ValueLayout.JAVA_INT);
               MemorySegment subKeyOut = arena.allocate(ValueLayout.ADDRESS);
               MemorySegment valStartName = arena.allocateFrom("LastUsedTimeStart", StandardCharsets.UTF_16LE);
               MemorySegment valStopName = arena.allocateFrom("LastUsedTimeStop", StandardCharsets.UTF_16LE);
               MemorySegment dataBuf = arena.allocate(ValueLayout.JAVA_LONG);
               MemorySegment dataSize = arena.allocate(ValueLayout.JAVA_INT);
               long[] hives = new long[]{-2147483647L, -2147483646L};

               for (long hiveAddr : hives) {
                  MemorySegment hive = MemorySegment.ofAddress(hiveAddr);

                  for (String path : CAPTURE_STORE_PATHS) {
                     MemorySegment pathSeg = arena.allocateFrom(path, StandardCharsets.UTF_16LE);
                     int rc = (int)regOpenKeyExW.invokeExact(hive, pathSeg, 0, 131353, hKeyOut);
                     if (rc == 0) {
                        MemorySegment hKey = hKeyOut.get(ValueLayout.ADDRESS, 0L);

                        try {
                           for (int idx = 0; idx < 256; idx++) {
                              nameLen.set(ValueLayout.JAVA_INT, 0L, 511);
                              int er = (int)regEnumKeyExW.invokeExact(
                                 hKey, idx, nameBuf, nameLen, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL
                              );
                              if (er == 259) {
                                 break;
                              }

                              if (er == 0) {
                                 int chars = nameLen.get(ValueLayout.JAVA_INT, 0L);
                                 if (chars > 0) {
                                    String subName = new String(nameBuf.asSlice(0L, chars * 2L).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_16LE);
                                    String lower = subName.toLowerCase(Locale.ROOT);
                                    boolean isDiscord = includeDiscord && containsAny(lower, DISCORD_KEYS);
                                    boolean isObs = includeObs && containsAny(lower, OBS_KEYS);
                                    // Режим "любой захват": имя программы не важно — если
                                    // Windows сообщает, что кто-то прямо сейчас пишет экран,
                                    // прячемся. Именно так ловится Discord Phoenix (Rust, GPUI),
                                    // RustCord, браузеры и всё остальное мимо списка имён.
                                    boolean isOther = includeOther;
                                    if (isDiscord || isObs || isOther) {
                                       MemorySegment subSeg = arena.allocateFrom(subName, StandardCharsets.UTF_16LE);
                                       if ((int)regOpenKeyExW.invokeExact(hKey, subSeg, 0, 131353, subKeyOut) == 0) {
                                          MemorySegment subKey = subKeyOut.get(ValueLayout.ADDRESS, 0L);

                                          try {
                                             long start = readRegQword(subKey, valStartName, dataBuf, dataSize);
                                             long stop = readRegQword(subKey, valStopName, dataBuf, dataSize);
                                             if (isActiveCapture(start, stop)) {
                                                var40 = "WGC:" + safeAppName(subName);
                                                break label355;
                                             }
                                          } finally {
                                             int var43 = (int)regCloseKey.invokeExact(subKey);
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        } finally {
                           int var45 = (int)regCloseKey.invokeExact(hKey);
                        }
                     }
                  }
               }
            } catch (Throwable var59) {
               if (arena != null) {
                  try {
                     arena.close();
                  } catch (Throwable var56) {
                     var59.addSuppressed(var56);
                  }
               }

               throw var59;
            }

            if (arena != null) {
               arena.close();
            }

            return null;
         }

         if (arena != null) {
            arena.close();
         }

         return var40;
      } catch (Throwable t) {
         EvoHelperClient.LOG.debug("detectWgcCapture error: {}", t.toString());
         return null;
      }
   }

   private static boolean containsAny(String lower, String[] keys) {
      for (String k : keys) {
         if (lower.contains(k)) {
            return true;
         }
      }

      return false;
   }

   private static String safeAppName(String regSubName) {
      String s = regSubName.replace('#', '\\');
      int slash = Math.max(s.lastIndexOf(92), s.lastIndexOf(47));
      if (slash >= 0 && slash + 1 < s.length()) {
         return s.substring(slash + 1);
      } else {
         return regSubName.length() > 36 ? regSubName.substring(0, 36) : regSubName;
      }
   }

   private static long readRegQword(MemorySegment hKey, MemorySegment valName, MemorySegment dataBuf, MemorySegment dataSize) throws Throwable {
      dataSize.set(ValueLayout.JAVA_INT, 0L, 8);
      dataBuf.set(ValueLayout.JAVA_LONG, 0L, 0L);
      int rc = (int)regQueryValueExW.invokeExact(hKey, valName, MemorySegment.NULL, MemorySegment.NULL, dataBuf, dataSize);
      if (rc == 2) {
         return -2L;
      } else {
         return rc != 0 ? -1L : dataBuf.get(ValueLayout.JAVA_LONG, 0L);
      }
   }

   private static synchronized String detectDiscordStreamWindow(boolean diag) {
      ENUM_MATCH.set(null);
      ENUM_DISCORD_COUNT[0] = 0;
      ENUM_DISCORD_META.clear();
      enumDiagMode = diag;

      try {
         Arena arena = Arena.ofConfined();

         try {
            MemorySegment stub = Linker.nativeLinker()
               .upcallStub(
                  enumCallbackTarget,
                  FunctionDescriptor.of(ValueLayout.JAVA_INT, new MemoryLayout[]{ValueLayout.ADDRESS, ValueLayout.JAVA_LONG}),
                  arena,
                  new Option[0]
               );
            int var3 = (int)enumWindows.invokeExact(stub, 0L);
         } catch (Throwable var10) {
            if (arena != null) {
               try {
                  arena.close();
               } catch (Throwable var9) {
                  var10.addSuppressed(var9);
               }
            }

            throw var10;
         }

         if (arena != null) {
            arena.close();
         }
      } catch (Throwable var11) {
      } finally {
         enumDiagMode = false;
      }

      return (String)ENUM_MATCH.get();
   }

   private static int onEnumWindow(MemorySegment hwnd, long lParam) {
      try {
         if ((int)isWindowVisible.invokeExact(hwnd) == 0) {
            return 1;
         }

         Arena arena = Arena.ofConfined();

         byte var39;
         label289: {
            byte var34;
            label290: {
               int pid;
               label305: {
                  label291: {
                     byte var35;
                     label292: {
                        byte titleBuf;
                        try {
                           MemorySegment pidOut = arena.allocate(ValueLayout.JAVA_INT);
                           int tid = (int)getWindowThreadProcessId.invokeExact(hwnd, pidOut);
                           if (tid == 0) {
                              pid = 1;
                              break label305;
                           }

                           pid = pidOut.get(ValueLayout.JAVA_INT, 0L);
                           if (pid > 0 && pid != (int)ProcessHandle.current().pid()) {
                              MemorySegment titleBufx = arena.allocate(512L);
                              int len = (int)getWindowTextW.invokeExact(hwnd, titleBufx, 255);
                              String title = len > 0
                                 ? new String(titleBufx.asSlice(0L, len * 2L).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_16LE)
                                    .toLowerCase(Locale.ROOT)
                                 : "";
                              boolean titleHit = false;
                              if (!title.isEmpty()) {
                                 for (String marker : STREAM_TITLE_MARKERS) {
                                    if (title.contains(marker)) {
                                       titleHit = true;
                                       break;
                                    }
                                 }
                              }

                              if (!titleHit && !enumDiagMode) {
                                 var34 = 1;
                                 break label290;
                              }

                              MemorySegment proc = (MemorySegment)openProcess.invokeExact(4096, 0, pid);
                              if (proc != null && proc.address() != 0L) {
                                 try {
                                    MemorySegment pathBuf = arena.allocate(1024L);
                                    MemorySegment sizeBuf = arena.allocate(ValueLayout.JAVA_INT);
                                    sizeBuf.set(ValueLayout.JAVA_INT, 0L, 511);
                                    if ((int)queryFullProcessImageNameW.invokeExact(proc, 0, pathBuf, sizeBuf) == 0) {
                                       break label291;
                                    }

                                    int plen = sizeBuf.get(ValueLayout.JAVA_INT, 0L);
                                    if (plen > 0) {
                                       String exe = new String(pathBuf.asSlice(0L, plen * 2L).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_16LE)
                                          .toLowerCase(Locale.ROOT);
                                       if (containsAny(exe, DISCORD_KEYS)) {
                                          ENUM_DISCORD_COUNT[0]++;
                                          if (enumDiagMode && ENUM_DISCORD_META.size() < 6) {
                                             String cls = "?";
                                             if (getClassNameW != null) {
                                                MemorySegment clsBuf = arena.allocate(128L);
                                                int clen = (int)getClassNameW.invokeExact(hwnd, clsBuf, 63);
                                                if (clen > 0) {
                                                   cls = new String(clsBuf.asSlice(0L, clen * 2L).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_16LE);
                                                }
                                             }

                                             String sz = "?";
                                             if (getWindowRect != null) {
                                                MemorySegment rect = arena.allocate(16L);
                                                if ((int)getWindowRect.invokeExact(hwnd, rect) != 0) {
                                                   int w = rect.get(ValueLayout.JAVA_INT, 8L) - rect.get(ValueLayout.JAVA_INT, 0L);
                                                   int h = rect.get(ValueLayout.JAVA_INT, 12L) - rect.get(ValueLayout.JAVA_INT, 4L);
                                                   sz = w + "x" + h;
                                                }
                                             }

                                             String flags = "";
                                             if (getWindowLongW != null) {
                                                int ex = (int)getWindowLongW.invokeExact(hwnd, -20);
                                                if ((ex & 8) != 0) {
                                                   flags = flags + "T";
                                                }

                                                if ((ex & 128) != 0) {
                                                   flags = flags + "L";
                                                }
                                             }

                                             ENUM_DISCORD_META.add(cls + "(" + sz + (flags.isEmpty() ? "" : "," + flags) + (titleHit ? ",HIT" : "") + ")");
                                          }

                                          if (titleHit) {
                                             ENUM_MATCH.set("окно Discord");
                                             if (!enumDiagMode) {
                                                var39 = 0;
                                                break label289;
                                             }
                                          }
                                       }
                                    }
                                    break label291;
                                 } finally {
                                    int var22 = (int)closeHandle.invokeExact(proc);
                                 }
                              }

                              var35 = 1;
                              break label292;
                           }

                           titleBuf = 1;
                        } catch (Throwable var29) {
                           if (arena != null) {
                              try {
                                 arena.close();
                              } catch (Throwable var27) {
                                 var29.addSuppressed(var27);
                              }
                           }

                           throw var29;
                        }

                        if (arena != null) {
                           arena.close();
                        }

                        return titleBuf;
                     }

                     if (arena != null) {
                        arena.close();
                     }

                     return var35;
                  }

                  if (arena != null) {
                     arena.close();
                  }

                  return 1;
               }

               if (arena != null) {
                  arena.close();
               }

               return pid;
            }

            if (arena != null) {
               arena.close();
            }

            return var34;
         }

         if (arena != null) {
            arena.close();
         }

         return var39;
      } catch (Throwable var30) {
         return 1;
      }
   }

   private record ConsentEntry(String label, long start, long stop, boolean active) {
   }
}
