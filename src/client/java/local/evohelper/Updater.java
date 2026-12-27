package local.evohelper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.net.ssl.SSLSession;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.ModOrigin.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.OpenUrl;
import net.minecraft.network.chat.HoverEvent.ShowText;

public final class Updater {
   private static final int MAX_REDIRECTS = 5;
   private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(8L);
   private static final Duration API_TIMEOUT = Duration.ofSeconds(15L);
   private static final Duration DOWNLOAD_TIMEOUT = Duration.ofSeconds(60L);
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(Redirect.NEVER).build();
   private static final AtomicBoolean APPLY_TRIGGERED = new AtomicBoolean(false);
   private static final AtomicBoolean BUSY = new AtomicBoolean(false);
   private static final AtomicReference<Component> PENDING_CHAT = new AtomicReference(null);
   private static volatile Updater.State state = Updater.State.IDLE;
   private static volatile String status = "не проверялось";
   private static volatile String latestVersion = "";
   private static volatile String latestUrl = "";
   private static volatile String latestNotes = "";
   private static volatile String stagedVersion = "";
   private static volatile String stagedFile = "";
   private static volatile UpdateCore.ReleaseInfo lastRelease = null;
   private static volatile String currentVersion = "0.0.0";
   private static volatile Path modsDir = null;
   private static volatile Path activeJar = null;

   private Updater() {
   }

   public static String currentVersion() {
      return currentVersion;
   }

   public static Updater.State state() {
      return state;
   }

   public static String status() {
      return status;
   }

   public static String latestVersion() {
      return latestVersion;
   }

   public static String latestUrl() {
      return latestUrl;
   }

   public static String latestNotes() {
      return latestNotes;
   }

   public static String stagedVersion() {
      return stagedVersion;
   }

   public static String stagedFile() {
      return stagedFile;
   }

   public static boolean busy() {
      return BUSY.get();
   }

   public static boolean hasUpdate() {
      return state == Updater.State.UPDATE_AVAILABLE || state == Updater.State.DOWNLOADING;
   }

   public static boolean hasStaged() {
      return state == Updater.State.STAGED && !stagedVersion.isEmpty();
   }

   public static Path updatesDir() {
      return Config.dir().resolve("updates");
   }

   private static Path pendingFile() {
      return updatesDir().resolve("pending.json");
   }

   private static Path rollbackDir() {
      return updatesDir().resolve("rollback");
   }

   private static Path applyLogFile() {
      return updatesDir().resolve("apply.log");
   }

   public static void start() {
      try {
         FabricLoader loader = FabricLoader.getInstance();
         modsDir = loader.getGameDir().resolve("mods").toAbsolutePath().normalize();
         Optional<ModContainer> self = loader.getModContainer(EvoPaths.MOD_ID);
         if (self.isPresent()) {
            currentVersion = ((ModContainer)self.get()).getMetadata().getVersion().getFriendlyString();
            activeJar = resolveActiveJar(((ModContainer)self.get()).getOrigin(), modsDir);
         }

         Runtime.getRuntime().addShutdownHook(new Thread(Updater::onStopping, "aihelper-update-apply"));
         cleanupAndInspectPending();
      } catch (Exception e) {
         EvoHelperClient.LOG.warn("Не удалось инициализировать проверку обновлений: {}", e.toString());
      }

      if (Config.get().update_check && state != Updater.State.STAGED) {
         checkNow(Config.get().autoUpdate());
      }
   }

   private static Path resolveActiveJar(ModOrigin origin, Path expectedModsDir) {
      if (origin != null && origin.getKind() == Kind.PATH && expectedModsDir != null) {
         List<Path> paths = origin.getPaths();
         if (paths == null) {
            return null;
         }

         for (Path p : paths) {
            if (p != null) {
               Path norm = p.toAbsolutePath().normalize();
               if (norm.getParent() != null
                  && norm.getParent().equals(expectedModsDir)
                  && Files.isRegularFile(norm, new LinkOption[0])
                  && UpdateCore.isSafeJarName(norm.getFileName().toString())) {
                  return norm;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static void cleanupAndInspectPending() {
      Path dir = updatesDir();
      if (Files.isDirectory(dir, new LinkOption[0])) {
         long cutoff = System.currentTimeMillis() - 86400000L;

         try {
            Stream<Path> stream = Files.list(dir);

            try {
               stream.filter(p -> {
                  String n = p.getFileName().toString();
                  return (n.endsWith(".part") || n.endsWith(".tmp")) && Files.isRegularFile(p, new LinkOption[0]);
               }).forEach(p -> {
                  try {
                     if (Files.getLastModifiedTime(p, new LinkOption[0]).toMillis() < cutoff) {
                        Files.deleteIfExists(p);
                     }
                  } catch (IOException var4x) {
                  }
               });
            } catch (Throwable var8) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var7) {
                     var8.addSuppressed(var7);
                  }
               }

               throw var8;
            }

            if (stream != null) {
               stream.close();
            }
         } catch (IOException var9) {
         }

         inspectApplyLog();
         UpdateCore.PendingUpdate pending = UpdateCore.readPending(pendingFile());
         if (pending == null) {
            try {
               if (Files.exists(pendingFile(), new LinkOption[0])) {
                  Files.deleteIfExists(pendingFile());
                  EvoHelperClient.LOG.warn("Удалён повреждённый pending.json обновления");
               }
            } catch (IOException var6) {
            }
         } else if (UpdateCore.compareVersions(currentVersion, pending.version()) >= 0) {
            safeDeletePendingFiles(pending);
            status = "обновлён до " + currentVersion;
            state = Updater.State.UP_TO_DATE;
            EvoHelperClient.LOG.info("EvoHelper успешно обновлён до версии {}", currentVersion);
            queueChat(Component.literal("Обновление установлено! Текущая версия: " + currentVersion).withColor(7268256));
         } else {
            Path stagedPath = safeChild(dir, pending.file());
            if (stagedPath != null && Files.isRegularFile(stagedPath, new LinkOption[0])) {
               String err = UpdateCore.verifyJar(stagedPath, EvoPaths.MOD_ID, pending.version(), pending.sha256());
               if (err != null) {
                  EvoHelperClient.LOG.warn("Подготовленное обновление не прошло повторную проверку ({}), отменено", err);
                  safeDeletePendingFiles(pending);
               } else {
                  stagedVersion = pending.version();
                  stagedFile = pending.file();
                  latestVersion = pending.version();
                  state = Updater.State.STAGED;
                  status = "готово к установке v" + stagedVersion + " (полностью закройте Minecraft)";
                  EvoHelperClient.LOG.info("Обнаружено подготовленное обновление EvoHelper v{} ({})", stagedVersion, stagedFile);
               }
            } else {
               safeDeletePendingFiles(pending);
            }
         }
      }
   }

   private static void inspectApplyLog() {
      Path log = applyLogFile();
      if (Files.isRegularFile(log, new LinkOption[0])) {
         try {
            List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            if (!lines.isEmpty()) {
               String last = ((String)lines.get(lines.size() - 1)).strip();
               if (!last.isEmpty()) {
                  EvoHelperClient.LOG.info("Результат применения обновления: {}", last);
               }
            }

            if (Files.size(log) > 32768L) {
               int from = Math.max(0, lines.size() - 40);
               Files.write(log, lines.subList(from, lines.size()), StandardCharsets.UTF_8, new OpenOption[0]);
            }
         } catch (IOException var3) {
         }
      }
   }

   public static void checkNow(boolean allowAutoDownload) {
      if (BUSY.compareAndSet(false, true)) {
         state = Updater.State.CHECKING;
         status = "проверка GitHub Releases...";
         Thread t = new Thread(() -> {
            try {
               runCheck(allowAutoDownload);
            } catch (Exception e) {
               String msg = friendlyError(e);
               state = Updater.State.ERROR;
               status = "не удалось проверить: " + msg;
               EvoHelperClient.LOG.warn("Проверка обновлений EvoHelper завершилась ошибкой: {}", e.toString());
            } finally {
               BUSY.set(false);
            }
         }, "evohelper-updater");
         t.setDaemon(true);
         t.start();
      }
   }

   private static void runCheck(boolean allowAutoDownload) throws Exception {
      String repo = Config.get().update_repo;
      if (!UpdateCore.isValidRepo(repo)) {
         repo = UpdateCore.DEFAULT_REPO;
      }
      if (!UpdateCore.isValidRepo(repo)) {
         throw new IOException("некорректное имя репозитория");
      }

      String apiUrl = "https://api.github.com/repos/" + repo + "/releases/latest";
      HttpResponse<byte[]> resp = getWithSafeRedirects(apiUrl, API_TIMEOUT, 1048576L, "application/vnd.github+json");
      int code = resp.statusCode();
      if (code == 404) {
         state = Updater.State.ERROR;
         status = "релизы недоступны (нет релизов или репозиторий приватный)";
         EvoHelperClient.LOG
            .warn("GitHub Releases вернул HTTP 404 для {}. Если репозиторий приватный, сделайте его публичным или скачивайте релизы вручную.", repo);
      } else if (code != 403 && code != 429) {
         if (code / 100 != 2) {
            state = Updater.State.ERROR;
            status = "ошибка GitHub API (HTTP " + code + ")";
         } else {
            String body = new String((byte[])resp.body(), StandardCharsets.UTF_8);
            UpdateCore.ReleaseInfo release = UpdateCore.parseRelease(body, repo);
            if (release == null) {
               state = Updater.State.UP_TO_DATE;
               status = "стабильных релизов пока нет";
            } else {
               lastRelease = release;
               latestVersion = release.version();
               latestUrl = release.htmlUrl();
               latestNotes = release.body() == null ? "" : release.body();
               if (UpdateCore.compareVersions(release.version(), currentVersion) <= 0) {
                  state = Updater.State.UP_TO_DATE;
                  status = "актуальная версия (" + currentVersion + ")";
                  EvoHelperClient.LOG.info("EvoHelper актуален: {} (последний релиз: {})", currentVersion, release.tagName());
               } else {
                  state = Updater.State.UPDATE_AVAILABLE;
                  status = "доступна версия " + release.version() + " (текущая " + currentVersion + ")";
                  EvoHelperClient.LOG.info("Доступно обновление EvoHelper: {} -> {} ({})", new Object[]{currentVersion, release.version(), release.htmlUrl()});
                  if (!allowAutoDownload) {
                     notifyUpdateAvailable(release);
                  } else if (release.jarAsset() == null) {
                     status = "доступна " + release.version() + ", но JAR не найден в релизе";
                     notifyUpdateAvailable(release);
                  } else {
                     stageReleaseInternal(release);
                  }
               }
            }
         }
      } else {
         state = Updater.State.ERROR;
         status = "GitHub временно ограничил запросы (HTTP " + code + ")";
         EvoHelperClient.LOG.warn("GitHub Releases вернул HTTP {}", code);
      }
   }

   public static void downloadStaged() {
      UpdateCore.ReleaseInfo release = lastRelease;
      if (release == null || release.jarAsset() == null) {
         checkNow(true);
      } else if (BUSY.compareAndSet(false, true)) {
         Thread t = new Thread(() -> {
            try {
               stageReleaseInternal(release);
            } catch (Exception e) {
               state = Updater.State.UPDATE_AVAILABLE;
               status = "не удалось скачать: " + friendlyError(e);
               EvoHelperClient.LOG.warn("Ошибка загрузки обновления EvoHelper: {}", e.toString());
               onClientThread(() -> Toasts.add(Toasts.Kind.ERROR, "Ошибка обновления", status, -1022358));
            } finally {
               BUSY.set(false);
            }
         }, "evohelper-updater");
         t.setDaemon(true);
         t.start();
      }
   }

   private static void stageReleaseInternal(UpdateCore.ReleaseInfo release) throws Exception {
      if (activeJar != null && modsDir != null) {
         UpdateCore.AssetInfo jar = release.jarAsset();
         if (jar == null) {
            state = Updater.State.UPDATE_AVAILABLE;
            status = "доступна " + release.version() + ", JAR-файл отсутствует";
            notifyUpdateAvailable(release);
         } else {
            state = Updater.State.DOWNLOADING;
            status = "проверка SHA-256 и загрузка " + jar.name() + "...";
            String checksumFileHash = null;
            if (release.checksumAsset() != null) {
               try {
                  HttpResponse<byte[]> sumResp = getWithSafeRedirects(release.checksumAsset().downloadUrl(), API_TIMEOUT, 65536L, "text/plain");
                  if (sumResp.statusCode() / 100 == 2) {
                     checksumFileHash = UpdateCore.parseSha256Text(new String((byte[])sumResp.body(), StandardCharsets.UTF_8), jar.name());
                  }
               } catch (Exception e) {
                  EvoHelperClient.LOG.warn("Не удалось загрузить файл контрольной суммы {}: {}", release.checksumAsset().name(), e.toString());
               }
            }

            String expectedSha = UpdateCore.resolveExpectedSha256(jar.sha256Digest(), checksumFileHash);
            if (expectedSha == null) {
               state = Updater.State.UPDATE_AVAILABLE;
               status = "доступна " + release.version() + " (нет подтверждённой SHA-256 — откройте релиз вручную)";
               EvoHelperClient.LOG.warn("Отказ от автообновления до {}: отсутствует или не совпадает SHA-256", release.version());
               notifyUpdateAvailable(release);
            } else {
               Files.createDirectories(updatesDir(), new FileAttribute[0]);
               Path part = safeChild(updatesDir(), jar.name() + ".part");
               Path target = safeChild(updatesDir(), jar.name());
               if (part != null && target != null) {
                  try {
                     downloadFileWithSafeRedirects(jar.downloadUrl(), part, DOWNLOAD_TIMEOUT, 52428800L);
                     String verifyErr = UpdateCore.verifyJar(part, EvoPaths.MOD_ID, release.version(), expectedSha);
                     if (verifyErr != null) {
                        Files.deleteIfExists(part);
                        state = Updater.State.ERROR;
                        status = "проверка не пройдена: " + verifyErr;
                        EvoHelperClient.LOG.warn("Обновление {} отклонено: {}", jar.name(), verifyErr);
                        onClientThread(() -> Toasts.add(Toasts.Kind.ERROR, "Обновление отклонено", verifyErr, -1022358));
                     } else {
                        UpdateCore.moveAtomically(part, target);
                        UpdateCore.PendingUpdate pending = new UpdateCore.PendingUpdate(
                           release.version(), jar.name(), expectedSha, modsDir.toString(), activeJar.getFileName().toString(), Instant.now().toString()
                        );
                        UpdateCore.writePendingAtomic(pendingFile(), pending);
                        stagedVersion = release.version();
                        stagedFile = jar.name();
                        state = Updater.State.STAGED;
                        status = "готово к установке v" + release.version() + " (SHA-256 OK, перезапустите игру)";
                        EvoHelperClient.LOG
                           .info(
                              "EvoHelper v{} скачан, проверен (SHA-256 {}) и подготовлен к установке после закрытия игры",
                              release.version(),
                              UpdateCore.shortHash(expectedSha)
                           );
                        notifyStaged(release);
                     }
                  } catch (Exception e) {
                     try {
                        Files.deleteIfExists(part);
                     } catch (IOException var8) {
                     }

                     throw e;
                  }
               } else {
                  throw new IOException("небезопасное имя файла обновления");
               }
            }
         }
      } else {
         state = Updater.State.UPDATE_AVAILABLE;
         status = "доступна " + release.version() + " (автозамена доступна только для установленного JAR в mods/)";
         notifyUpdateAvailable(release);
      }
   }

   public static void cancelStaged() {
      UpdateCore.PendingUpdate pending = UpdateCore.readPending(pendingFile());
      safeDeletePendingFiles(pending);
      stagedVersion = "";
      stagedFile = "";
      if (lastRelease != null && UpdateCore.compareVersions(lastRelease.version(), currentVersion) > 0) {
         state = Updater.State.UPDATE_AVAILABLE;
         status = "подготовка отменена; доступна " + lastRelease.version();
      } else {
         state = Updater.State.IDLE;
         status = "подготовка отменена";
      }
   }

   public static void onStopping() {
      if (APPLY_TRIGGERED.compareAndSet(false, true)) {
         try {
            UpdateCore.PendingUpdate pending = UpdateCore.readPending(pendingFile());
            if (pending == null || modsDir == null || activeJar == null) {
               return;
            }

            if (UpdateCore.compareVersions(pending.version(), currentVersion) <= 0) {
               safeDeletePendingFiles(pending);
               return;
            }

            Path targetDir = Path.of(pending.targetDir(), new String[0]).toAbsolutePath().normalize();
            if (!targetDir.equals(modsDir)) {
               EvoHelperClient.LOG.warn("Путь targetDir в pending.json не совпадает с mods/, замена отменена");
               return;
            }

            Path stagedPath = safeChild(updatesDir(), pending.file());
            Path oldPath = safeChild(modsDir, pending.oldJar());
            if (stagedPath == null || oldPath == null || !Files.isRegularFile(stagedPath, new LinkOption[0])) {
               return;
            }

            String err = UpdateCore.verifyJar(stagedPath, EvoPaths.MOD_ID, pending.version(), pending.sha256());
            if (err != null) {
               EvoHelperClient.LOG.warn("Отказ от замены JAR при выходе: {}", err);
               safeDeletePendingFiles(pending);
               return;
            }

            Files.createDirectories(rollbackDir(), new FileAttribute[0]);
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            Path script = updatesDir().resolve(windows ? "apply-update.ps1" : "apply-update.sh");
            if (windows) {
               Files.writeString(script, "\ufeff" + UpdateCore.windowsApplyScript(), StandardCharsets.UTF_8, new OpenOption[0]);
            } else {
               Files.writeString(script, UpdateCore.posixApplyScript(), StandardCharsets.UTF_8, new OpenOption[0]);

               try {
                  Files.setPosixFilePermissions(
                     script, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE)
                  );
               } catch (Exception var12) {
               }
            }

            long pid = ProcessHandle.current().pid();
            List<String> cmd = windows
               ? List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.toAbsolutePath().toString())
               : List.of("/bin/sh", script.toAbsolutePath().toString());
            ProcessBuilder pb = new ProcessBuilder(cmd);
            Map<String, String> env = pb.environment();
            env.put("AIHELPER_PID", Long.toString(pid));
            env.put("AIHELPER_STAGED_JAR", stagedPath.toAbsolutePath().toString());
            env.put("AIHELPER_MODS_DIR", modsDir.toAbsolutePath().toString());
            env.put("AIHELPER_NEW_NAME", pending.file());
            env.put("AIHELPER_OLD_NAME", pending.oldJar());
            env.put("AIHELPER_EXPECTED_SHA", pending.sha256());
            env.put("AIHELPER_PENDING_FILE", pendingFile().toAbsolutePath().toString());
            env.put("AIHELPER_ROLLBACK_DIR", rollbackDir().toAbsolutePath().toString());
            env.put("AIHELPER_LOG_FILE", applyLogFile().toAbsolutePath().toString());
            pb.redirectInput(java.lang.ProcessBuilder.Redirect.from(new File(windows ? "NUL" : "/dev/null")));
            pb.redirectOutput(java.lang.ProcessBuilder.Redirect.appendTo(applyLogFile().toFile()));
            pb.redirectError(java.lang.ProcessBuilder.Redirect.appendTo(applyLogFile().toFile()));
            pb.start();
            EvoHelperClient.LOG.info("Запущен безопасный помощник замены JAR для EvoHelper v{} после закрытия PID {}", pending.version(), pid);
         } catch (Exception e) {
            EvoHelperClient.LOG.warn("Не удалось запустить применение обновления после выхода (старый JAR сохранён): {}", e.toString());
         }
      }
   }

   public static void tick() {
      // Раньше здесь текст обновления вываливался в чат. В чат мод не пишет:
      // очередь просто чистится, само сообщение уже показано тостом.
      PENDING_CHAT.set(null);
   }

   public static boolean openReleasePage() {
      String url = latestUrl;
      if (!UpdateCore.isAllowedReleaseUrl(url, "JefixSS-D/aihelper")) {
         return false;
      }

      try {
         String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
         String[] cmd = os.contains("win")
            ? new String[]{"rundll32", "url.dll,FileProtocolHandler", url}
            : (os.contains("mac") ? new String[]{"open", url} : new String[]{"xdg-open", url});
         new ProcessBuilder(cmd).start();
         return true;
      } catch (Exception e) {
         EvoHelperClient.LOG.warn("Не удалось открыть ссылку в браузере: {}", e.toString());
         return false;
      }
   }

   public static boolean copyReleaseUrl() {
      String url = latestUrl;
      if (!UpdateCore.isAllowedReleaseUrl(url, "JefixSS-D/aihelper")) {
         return false;
      }

      Minecraft.getInstance().keyboardHandler.setClipboard(url);
      return true;
   }

   private static void notifyUpdateAvailable(UpdateCore.ReleaseInfo release) {
      onClientThread(() -> Toasts.add(Toasts.Kind.LEARNING, "Доступен EvoHelper " + release.version(), "Откройте Настройки -> Общие для ссылки.", -10504961));
      MutableComponent msg = Component.literal("Доступно обновление EvoHelper " + release.version() + " (у вас " + currentVersion + "). ")
         .withColor(6272255);
      if (UpdateCore.isAllowedReleaseUrl(release.htmlUrl(), "JefixSS-D/aihelper")) {
         Style link = Style.EMPTY
            .withClickEvent(new OpenUrl(URI.create(release.htmlUrl())))
            .withHoverEvent(new ShowText(Component.literal("Открыть релиз: " + release.htmlUrl())))
            .withColor(7268256)
            .withUnderlined(true);
         msg.append(Component.literal("[открыть релиз]").withStyle(link));
      }

      queueChat(msg);
      Tg.updateNotice(
         "Доступно обновление EvoHelper v" + release.version(), "Можно скачать прямо из Telegram кнопкой ниже или открыть релиз.", release.jarAsset() != null
      );
   }

   private static void notifyStaged(UpdateCore.ReleaseInfo release) {
      onClientThread(() -> Toasts.add(Toasts.Kind.LEARNING, "EvoHelper " + release.version() + " готов", "SHA-256 OK. Закройте игру для установки.", -11152260));
      queueChat(
         Component.literal(
               "EvoHelper " + release.version() + " скачан и проверен (SHA-256 OK). Полностью закройте и снова запустите Minecraft для замены файла."
            )
            .withColor(7268256)
      );
      Tg.updateNotice("EvoHelper v" + release.version() + " готов к установке", "SHA-256 проверен. Полностью закройте и снова запустите Minecraft.", false);
   }

   public static void clearPendingChat() {
      PENDING_CHAT.set(null);
   }

   /**
    * В чат мод не пишет НИЧЕГО: сообщения об обновлении идут тостом в углу и в лог.
    * Метод оставлен, чтобы не переписывать все вызовы, и теперь означает «показать тост».
    */
   private static void queueChat(Component msg) {
      String text = msg == null ? "" : msg.getString();
      EvoHelperClient.LOG.info("EvoHelper: {}", text);
      onClientThread(() -> Toasts.add(Toasts.Kind.LEARNING, "EvoHelper", text, -11152260));
   }

   private static void onClientThread(Runnable r) {
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc != null) {
            mc.execute(r);
         }
      } catch (Exception var2) {
      }
   }

   private static void safeDeletePendingFiles(UpdateCore.PendingUpdate pending) {
      try {
         Files.deleteIfExists(pendingFile());
         if (pending != null && UpdateCore.isInstallableModJarName(pending.file())) {
            Path staged = safeChild(updatesDir(), pending.file());
            if (staged != null) {
               Files.deleteIfExists(staged);
            }
         }
      } catch (IOException var2) {
      }
   }

   private static Path safeChild(Path baseDir, String fileName) {
      if (baseDir != null && fileName != null && !fileName.isBlank()) {
         String checked = fileName.endsWith(".part") ? fileName.substring(0, fileName.length() - 5) : fileName;
         if (!UpdateCore.isSafeJarName(checked)) {
            return null;
         }

         Path normBase = baseDir.toAbsolutePath().normalize();
         Path resolved = normBase.resolve(fileName).normalize();
         return normBase.equals(resolved.getParent()) ? resolved : null;
      } else {
         return null;
      }
   }

   private static HttpResponse<byte[]> getWithSafeRedirects(String startUrl, Duration timeout, long maxBytes, String accept) throws Exception {
      String current = startUrl;

      for (int hop = 0; hop <= 5; hop++) {
         if (!UpdateCore.isAllowedDownloadUrl(current)) {
            throw new IOException("запрещённый URL обновления: " + current);
         }

         HttpRequest req = HttpRequest.newBuilder(URI.create(current))
            .timeout(timeout)
            .header("Accept", accept)
            .header("User-Agent", "aihelper-fabric-mod/" + currentVersion)
            .header("X-GitHub-Api-Version", "2022-11-28")
            .GET()
            .build();
         HttpResponse<InputStream> raw = HTTP.send(req, BodyHandlers.ofInputStream());
         int code = raw.statusCode();
         if (!isRedirect(code)) {
            byte[] body = readCapped((InputStream)raw.body(), maxBytes);
            return new Updater.SimpleBytesResponse(raw, body);
         }

         InputStream ignored = (InputStream)raw.body();
         if (ignored != null) {
            ignored.close();
         }

         String loc = (String)raw.headers().firstValue("Location").orElse("");
         if (loc.isBlank()) {
            throw new IOException("пустой Location при перенаправлении");
         }

         current = URI.create(current).resolve(loc).toString();
      }

      throw new IOException("слишком много перенаправлений");
   }

   private static void downloadFileWithSafeRedirects(String startUrl, Path dest, Duration timeout, long maxBytes) throws Exception {
      String current = startUrl;

      for (int hop = 0; hop <= 5; hop++) {
         if (!UpdateCore.isAllowedDownloadUrl(current)) {
            throw new IOException("запрещённый URL загрузки: " + current);
         }

         HttpRequest req = HttpRequest.newBuilder(URI.create(current))
            .timeout(timeout)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "aihelper-fabric-mod/" + currentVersion)
            .GET()
            .build();
         HttpResponse<InputStream> raw = HTTP.send(req, BodyHandlers.ofInputStream());
         int code = raw.statusCode();
         if (!isRedirect(code)) {
            if (code / 100 != 2) {
               InputStream ignored = (InputStream)raw.body();
               if (ignored != null) {
                  ignored.close();
               }

               throw new IOException("HTTP " + code + " при скачивании JAR");
            }

            long len = raw.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (len > maxBytes) {
               InputStream ignored = (InputStream)raw.body();
               if (ignored != null) {
                  ignored.close();
               }

               throw new IOException("файл превышает лимит " + maxBytes + " байт");
            }

            copyCapped((InputStream)raw.body(), dest, maxBytes);
            return;
         }

         InputStream ignored = (InputStream)raw.body();
         if (ignored != null) {
            ignored.close();
         }

         String loc = (String)raw.headers().firstValue("Location").orElse("");
         if (loc.isBlank()) {
            throw new IOException("пустой Location при перенаправлении");
         }

         current = URI.create(current).resolve(loc).toString();
      }

      throw new IOException("слишком много перенаправлений при скачивании JAR");
   }

   private static boolean isRedirect(int code) {
      return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
   }

   private static byte[] readCapped(InputStream in, long maxBytes) throws IOException {
      InputStream src = in;

      byte[] var9;
      try {
         ByteArrayOutputStream out = new ByteArrayOutputStream();

         try {
            byte[] buf = new byte[8192];
            long total = 0L;

            int n;
            while ((n = src.read(buf)) >= 0) {
               total += n;
               if (total > maxBytes) {
                  throw new IOException("ответ превышает лимит " + maxBytes + " байт");
               }

               out.write(buf, 0, n);
            }

            var9 = out.toByteArray();
         } catch (Throwable var12) {
            try {
               out.close();
            } catch (Throwable var11) {
               var12.addSuppressed(var11);
            }

            throw var12;
         }

         out.close();
      } catch (Throwable var13) {
         if (src != null) {
            try {
               src.close();
            } catch (Throwable var10) {
               var13.addSuppressed(var10);
            }
         }

         throw var13;
      }

      if (src != null) {
         src.close();
      }

      return var9;
   }

   private static void copyCapped(InputStream in, Path dest, long maxBytes) throws IOException {
      InputStream src = in;

      try {
         OutputStream out = Files.newOutputStream(dest, new OpenOption[0]);

         try {
            byte[] buf = new byte[16384];
            long total = 0L;

            int n;
            while ((n = src.read(buf)) >= 0) {
               total += n;
               if (total > maxBytes) {
                  throw new IOException("файл превышает лимит " + maxBytes + " байт");
               }

               out.write(buf, 0, n);
            }
         } catch (Throwable var12) {
            if (out != null) {
               try {
                  out.close();
               } catch (Throwable var11) {
                  var12.addSuppressed(var11);
               }
            }

            throw var12;
         }

         if (out != null) {
            out.close();
         }
      } catch (Throwable var13) {
         if (src != null) {
            try {
               src.close();
            } catch (Throwable var10) {
               var13.addSuppressed(var10);
            }
         }

         throw var13;
      }

      if (src != null) {
         src.close();
      }
   }

   private static String friendlyError(Exception e) {
      String msg = e.getMessage();
      if (msg != null && !msg.isBlank()) {
         msg = msg.replaceAll("\\s+", " ").trim();
         return msg.length() > 100 ? msg.substring(0, 100) + "..." : msg;
      } else {
         return e.getClass().getSimpleName();
      }
   }

   private record SimpleBytesResponse(HttpResponse<InputStream> raw, byte[] body) implements HttpResponse<byte[]> {
      public int statusCode() {
         return this.raw.statusCode();
      }

      public HttpRequest request() {
         return this.raw.request();
      }

      public Optional<HttpResponse<byte[]>> previousResponse() {
         return Optional.empty();
      }

      public HttpHeaders headers() {
         return this.raw.headers();
      }

      public Optional<SSLSession> sslSession() {
         return this.raw.sslSession();
      }

      public URI uri() {
         return this.raw.uri();
      }

      public Version version() {
         return this.raw.version();
      }
   }

   public enum State {
      IDLE,
      CHECKING,
      UP_TO_DATE,
      UPDATE_AVAILABLE,
      DOWNLOADING,
      STAGED,
      ERROR;
   }
}
