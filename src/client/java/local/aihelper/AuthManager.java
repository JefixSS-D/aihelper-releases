package local.aihelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpRequest.Builder;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.minecraft.client.Minecraft;

public final class AuthManager {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(Redirect.NEVER).build();
   private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "aihelper-auth");
      t.setDaemon(true);
      return t;
   });
   private static AuthManager.LocalAuth data = new AuthManager.LocalAuth();
   private static volatile String bakedUrl = "";
   private static volatile String hwid = "";
   private static volatile String label = "PC";
   private static volatile AuthManager.State state = AuthManager.State.NOT_CONFIGURED;
   private static volatile String status = "Защита не настроена";
   private static volatile String lastReason = "";
   private static volatile boolean busy = false;
   private static volatile boolean ownerVerified = false;
   private static volatile boolean passwordSet = true;
   private static volatile int serverEpoch = 1;
   private static volatile String passwordUpdatedAt = "";
   private static volatile List<AuthCore.DeviceEntry> devices = List.of();
   private static volatile String ownerStatus = "";

   private AuthManager() {
   }

   public static synchronized void init() {
      bakedUrl = readBakedUrl();
      hwid = computeLocalHwid();
      label = computeLocalLabel();
      load();
      String url = serverUrl();
      if (url.isEmpty()) {
         state = AuthManager.State.NOT_CONFIGURED;
         status = "Защита не настроена";
      } else if (!AuthCore.isAllowedAuthUrl(url)) {
         state = AuthManager.State.LOCKED;
         status = "Некорректный адрес сервера защиты (нужен HTTPS)";
      } else {
         boolean hasLocalGrant = hwid.equals(data.approvedHwid) && AuthCore.isValidToken(data.deviceToken);
         if (!hasLocalGrant) {
            data.deviceToken = "";
            data.approvedHwid = "";
            data.lastVerifiedMs = 0L;
         }

         if (hasLocalGrant && AuthCore.isOfflineGraceValid(data.lastVerifiedMs, System.currentTimeMillis())) {
            state = AuthManager.State.OFFLINE_GRACE;
            status = "Проверка устройства...";
         } else {
            state = AuthManager.State.LOCKED;
            status = "Проверка устройства...";
         }

         checkNow(null);
      }
   }

   public static boolean isEnforced() {
      return !bakedUrl.isEmpty();
   }

   public static String serverUrl() {
      return !bakedUrl.isEmpty() ? bakedUrl : AuthCore.normalizeUrl(data.serverUrl);
   }

   public static String hwid() {
      return hwid;
   }

   public static String shortHwid() {
      return AuthCore.shortHwid(hwid);
   }

   public static String adminToken() {
      return data.adminToken == null ? "" : data.adminToken;
   }

   public static AuthManager.State state() {
      return state;
   }

   public static String status() {
      return status;
   }

   public static String lastReason() {
      return lastReason;
   }

   public static boolean busy() {
      return busy;
   }

   public static boolean isOwnerVerified() {
      return ownerVerified;
   }

   public static boolean passwordSet() {
      return passwordSet;
   }

   public static int serverEpoch() {
      return serverEpoch;
   }

   public static String passwordUpdatedAt() {
      return passwordUpdatedAt;
   }

   public static List<AuthCore.DeviceEntry> devices() {
      return devices;
   }

   public static String ownerStatus() {
      return ownerStatus;
   }

   public static boolean isLocked() {
      return state == AuthManager.State.LOCKED;
   }

   public static boolean isUnlocked() {
      return state == AuthManager.State.NOT_CONFIGURED || state == AuthManager.State.UNLOCKED || state == AuthManager.State.OFFLINE_GRACE;
   }

   public static synchronized void setCustomServerUrl(String raw) {
      if (!isEnforced()) {
         String norm = AuthCore.normalizeUrl(raw);
         if (!norm.isEmpty() && !AuthCore.isAllowedAuthUrl(norm)) {
            status = "Адрес должен начинаться с https://";
         } else {
            data.serverUrl = norm;
            data.deviceToken = "";
            data.approvedHwid = "";
            data.lastVerifiedMs = 0L;
            ownerVerified = false;
            devices = List.of();
            save();
            if (norm.isEmpty()) {
               state = AuthManager.State.NOT_CONFIGURED;
               status = "Защита выключена";
            } else {
               state = AuthManager.State.LOCKED;
               status = "Проверка нового сервера...";
               checkNow(null);
            }
         }
      }
   }

   public static synchronized void setAdminToken(String raw) {
      data.adminToken = raw == null ? "" : raw.trim();
      ownerVerified = false;
      save();
   }

   public static synchronized void forgetDevice() {
      data.deviceToken = "";
      data.approvedHwid = "";
      data.lastVerifiedMs = 0L;
      save();
      if (!serverUrl().isEmpty()) {
         state = AuthManager.State.LOCKED;
         lastReason = "unregistered";
         status = "Вход на этом ПК сброшен — введите пароль";
      }
   }

   public static synchronized void forgetOwner() {
      data.adminToken = "";
      ownerVerified = false;
      devices = List.of();
      ownerStatus = "";
      save();
   }

   public static void checkNow(Consumer<String> done) {
      String url = serverUrl();
      if (url.isEmpty()) {
         state = AuthManager.State.NOT_CONFIGURED;
         status = "Защита не настроена";
         finishCallback(done, status);
      } else if (!AuthCore.isAllowedAuthUrl(url)) {
         state = AuthManager.State.LOCKED;
         status = "Некорректный URL сервера защиты";
         finishCallback(done, status);
      } else {
         busy = true;
         CompletableFuture.runAsync(() -> {
            label64: {
               try {
                  JsonObject body = new JsonObject();
                  body.addProperty("hwid", hwid);
                  body.addProperty("token", hwid.equals(data.approvedHwid) ? data.deviceToken : "");
                  body.addProperty("label", label);
                  body.addProperty("version", Updater.currentVersion());
                  HttpResponse<String> resp = post(url + "/check", body.toString(), data.adminToken, null);
                  AuthCore.CheckResult r = AuthCore.parseCheck((String)resp.body());
                  if (r.ok() || resp.statusCode() < 500) {
                     passwordSet = r.passwordSet();
                     serverEpoch = r.epoch();
                     lastReason = r.reason();
                     if (r.owner()) {
                        ownerVerified = true;
                        ownerStatus = "Владелец подтверждён";
                     }

                     if (r.approved()) {
                        state = AuthManager.State.UNLOCKED;
                        data.lastEpoch = r.epoch();
                        data.lastVerifiedMs = System.currentTimeMillis();
                        save();
                        status = "Устройство подтверждено";
                     } else {
                        state = AuthManager.State.LOCKED;
                        data.deviceToken = "";
                        data.approvedHwid = "";
                        data.lastVerifiedMs = 0L;
                        save();
                        status = AuthCore.reasonLabel(r.reason());
                     }
                     break label64;
                  }

                  handleOfflineError("Ошибка сервера (" + resp.statusCode() + ")");
                  finishCallback(done, status);
               } catch (Exception e) {
                  handleOfflineError("Нет связи с сервером защиты");
                  break label64;
               } finally {
                  busy = false;
               }

               return;
            }

            finishCallback(done, status);
         }, POOL);
      }
   }

   private static void handleOfflineError(String msg) {
      boolean canGrace = hwid.equals(data.approvedHwid)
         && AuthCore.isValidToken(data.deviceToken)
         && AuthCore.isOfflineGraceValid(data.lastVerifiedMs, System.currentTimeMillis());
      if (canGrace) {
         state = AuthManager.State.OFFLINE_GRACE;
         status = msg + " — временный офлайн-доступ (до 24 ч)";
      } else {
         state = AuthManager.State.LOCKED;
         status = msg;
      }
   }

   public static void unlock(String password, Consumer<String> done) {
      String url = serverUrl();
      if (url.isEmpty() || !AuthCore.isAllowedAuthUrl(url)) {
         finishCallback(done, "Не настроен адрес сервера защиты");
      } else if (password != null && !password.isEmpty()) {
         busy = true;
         CompletableFuture.runAsync(() -> {
            try {
               JsonObject body = new JsonObject();
               body.addProperty("hwid", hwid);
               body.addProperty("password", password);
               body.addProperty("label", label);
               body.addProperty("version", Updater.currentVersion());
               HttpResponse<String> resp = post(url + "/unlock", body.toString(), null, null);
               AuthCore.UnlockResult r = AuthCore.parseUnlock((String)resp.body());
               if (r.approved() && AuthCore.isValidToken(r.token())) {
                  data.deviceToken = r.token().toLowerCase(Locale.ROOT);
                  data.approvedHwid = hwid;
                  data.lastEpoch = r.epoch();
                  data.lastVerifiedMs = System.currentTimeMillis();
                  serverEpoch = r.epoch();
                  passwordSet = true;
                  lastReason = "ok";
                  state = AuthManager.State.UNLOCKED;
                  save();
                  status = "Доступ разрешён — устройство запомнено";
               } else {
                  String err = AuthCore.reasonLabel(r.error());
                  if ("wrong_password".equals(r.error()) && r.remaining() >= 0) {
                     err = err + " (осталось попыток: " + r.remaining() + ")";
                  }

                  status = err;
               }
            } catch (Exception e) {
               status = "Ошибка сети при проверке пароля";
            } finally {
               busy = false;
            }

            finishCallback(done, status);
         }, POOL);
      } else {
         finishCallback(done, "Введите пароль");
      }
   }

   public static void verifyOwner(String token, Consumer<String> done) {
      String url = serverUrl();
      if (!url.isEmpty() && AuthCore.isAllowedAuthUrl(url)) {
         String cleanTok = token == null ? "" : token.trim();
         if (cleanTok.isEmpty()) {
            ownerStatus = "Введите ключ владельца";
            finishCallback(done, ownerStatus);
         } else {
            data.adminToken = cleanTok;
            save();
            busy = true;
            CompletableFuture.runAsync(() -> {
               try {
                  HttpResponse<String> resp = post(url + "/admin/status", "{}", cleanTok, hwid);
                  AuthCore.AdminStatus st = AuthCore.parseAdminStatus((String)resp.body());
                  if (st.ok()) {
                     ownerVerified = true;
                     passwordSet = st.passwordSet();
                     serverEpoch = st.epoch();
                     passwordUpdatedAt = st.updatedAt();
                     ownerStatus = "Владелец подтверждён · устройств: " + st.deviceCount() + (st.passwordSet() ? "" : " · пароль ещё не задан!");
                     refreshDevicesInternal(url, cleanTok);
                  } else {
                     ownerVerified = false;
                     ownerStatus = AuthCore.reasonLabel(st.error());
                  }
               } catch (Exception e) {
                  ownerVerified = false;
                  ownerStatus = "Ошибка сети при проверке владельца";
               } finally {
                  busy = false;
               }

               finishCallback(done, ownerStatus);
            }, POOL);
         }
      } else {
         ownerStatus = "Сначала укажите адрес сервера защиты";
         finishCallback(done, ownerStatus);
      }
   }

   public static void changePassword(String newPassword, boolean revokeAll, Consumer<String> done) {
      String url = serverUrl();
      String tok = adminToken();
      if (AuthCore.isAllowedAuthUrl(url) && !tok.isEmpty()) {
         if (newPassword != null && newPassword.length() >= 6 && newPassword.length() <= 128) {
            busy = true;
            CompletableFuture.runAsync(() -> {
               try {
                  JsonObject body = new JsonObject();
                  body.addProperty("newPassword", newPassword);
                  body.addProperty("revokeAll", revokeAll);
                  HttpResponse<String> resp = post(url + "/admin/password", body.toString(), tok, hwid);
                  AuthCore.AdminStatus st = AuthCore.parseAdminStatus((String)resp.body());
                  if (st.ok()) {
                     passwordSet = true;
                     serverEpoch = st.epoch();
                     passwordUpdatedAt = st.updatedAt();
                     ownerVerified = true;
                     ownerStatus = revokeAll ? "Пароль обновлён, все остальные устройства сброшены" : "Пароль обновлён (одобренные устройства сохранены)";
                     refreshDevicesInternal(url, tok);
                  } else {
                     ownerStatus = AuthCore.reasonLabel(st.error());
                  }
               } catch (Exception e) {
                  ownerStatus = "Ошибка сети при смене пароля";
               } finally {
                  busy = false;
               }

               finishCallback(done, ownerStatus);
            }, POOL);
         } else {
            ownerStatus = AuthCore.reasonLabel("weak_password");
            finishCallback(done, ownerStatus);
         }
      } else {
         finishCallback(done, "Сначала подтвердите вход владельца");
      }
   }

   public static void revokeAll(Consumer<String> done) {
      String url = serverUrl();
      String tok = adminToken();
      if (AuthCore.isAllowedAuthUrl(url) && !tok.isEmpty()) {
         busy = true;
         CompletableFuture.runAsync(() -> {
            try {
               HttpResponse<String> resp = post(url + "/admin/revoke-all", "{}", tok, hwid);
               AuthCore.AdminStatus st = AuthCore.parseAdminStatus((String)resp.body());
               if (st.ok()) {
                  serverEpoch = st.epoch();
                  ownerStatus = "Все остальные устройства сброшены (нужен пароль)";
                  refreshDevicesInternal(url, tok);
               } else {
                  ownerStatus = AuthCore.reasonLabel(st.error());
               }
            } catch (Exception e) {
               ownerStatus = "Ошибка сети при сбросе устройств";
            } finally {
               busy = false;
            }

            finishCallback(done, ownerStatus);
         }, POOL);
      } else {
         finishCallback(done, "Сначала подтвердите вход владельца");
      }
   }

   public static void refreshDevices(Consumer<String> done) {
      String url = serverUrl();
      String tok = adminToken();
      if (AuthCore.isAllowedAuthUrl(url) && !tok.isEmpty()) {
         busy = true;
         CompletableFuture.runAsync(() -> {
            try {
               String msg = refreshDevicesInternal(url, tok);
               ownerStatus = msg;
            } finally {
               busy = false;
            }

            finishCallback(done, ownerStatus);
         }, POOL);
      } else {
         finishCallback(done, "Сначала подтвердите вход владельца");
      }
   }

   private static String refreshDevicesInternal(String url, String tok) {
      try {
         HttpResponse<String> resp = post(url + "/admin/devices", "{}", tok, hwid);
         AuthCore.DevicesResult r = AuthCore.parseDevices((String)resp.body());
         if (r.ok()) {
            serverEpoch = r.epoch();
            devices = r.devices();
            return "Устройств в списке: " + devices.size();
         } else {
            return AuthCore.reasonLabel(r.error());
         }
      } catch (Exception e) {
         return "Не удалось загрузить список устройств";
      }
   }

   public static void revokeDevice(String targetHwid, Consumer<String> done) {
      adminDeviceAction("/admin/device/revoke", targetHwid, null, "Доступ устройства отозван", done);
   }

   public static void banDevice(String targetHwid, boolean banned, Consumer<String> done) {
      adminDeviceAction("/admin/device/ban", targetHwid, banned, banned ? "Устройство заблокировано" : "Блокировка снята", done);
   }

   private static void adminDeviceAction(String path, String targetHwid, Boolean banned, String okMsg, Consumer<String> done) {
      String url = serverUrl();
      String tok = adminToken();
      if (AuthCore.isAllowedAuthUrl(url) && !tok.isEmpty()) {
         busy = true;
         CompletableFuture.runAsync(() -> {
            try {
               JsonObject body = new JsonObject();
               body.addProperty("hwid", targetHwid);
               if (banned != null) {
                  body.addProperty("banned", banned);
               }

               HttpResponse<String> resp = post(url + path, body.toString(), tok, hwid);
               AuthCore.AdminStatus st = AuthCore.parseAdminStatus((String)resp.body());
               if (st.ok()) {
                  refreshDevicesInternal(url, tok);
                  ownerStatus = okMsg;
               } else {
                  ownerStatus = AuthCore.reasonLabel(st.error());
               }
            } catch (Exception e) {
               ownerStatus = "Ошибка сети";
            } finally {
               busy = false;
            }

            finishCallback(done, ownerStatus);
         }, POOL);
      } else {
         finishCallback(done, "Сначала подтвердите вход владельца");
      }
   }

   private static HttpResponse<String> post(String fullUrl, String jsonBody, String adminTok, String ownerHwid) throws Exception {
      Builder b = HttpRequest.newBuilder(URI.create(fullUrl))
         .timeout(Duration.ofSeconds(10L))
         .header("Content-Type", "application/json; charset=utf-8")
         .header("Accept", "application/json")
         .POST(BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
      if (adminTok != null && !adminTok.isBlank()) {
         b.header("X-Admin-Token", adminTok.trim());
      }

      if (ownerHwid != null && !ownerHwid.isBlank()) {
         b.header("X-Owner-Hwid", ownerHwid.trim());
      }

      return HTTP.send(b.build(), BodyHandlers.ofString(StandardCharsets.UTF_8));
   }

   private static void finishCallback(Consumer<String> done, String msg) {
      if (done != null) {
         try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
               mc.execute(() -> done.accept(msg));
            } else {
               done.accept(msg);
            }
         } catch (Exception var3) {
         }
      }
   }

   private static Path file() {
      return Config.dir().resolve("auth.json");
   }

   private static synchronized void load() {
      try {
         Path f = file();
         if (!Files.exists(f, new LinkOption[0])) {
            return;
         }

         AuthManager.LocalAuth loaded = (AuthManager.LocalAuth)GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), AuthManager.LocalAuth.class);
         if (loaded != null) {
            data = loaded;
         }

         if (data.serverUrl == null) {
            data.serverUrl = "";
         }

         if (data.deviceToken == null) {
            data.deviceToken = "";
         }

         if (data.approvedHwid == null) {
            data.approvedHwid = "";
         }

         if (data.adminToken == null) {
            data.adminToken = "";
         }
      } catch (Exception e) {
         AiHelperClient.LOG.warn("Не удалось прочитать auth.json: {}", e.toString());
      }
   }

   private static synchronized void save() {
      try {
         Files.createDirectories(Config.dir(), new FileAttribute[0]);
         Path tmp = Config.dir().resolve("auth.tmp");
         Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8, new OpenOption[0]);
         Files.move(tmp, file(), new CopyOption[]{StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE});
      } catch (Exception e) {
         try {
            Files.move(Config.dir().resolve("auth.tmp"), file(), new CopyOption[]{StandardCopyOption.REPLACE_EXISTING});
         } catch (Exception var2) {
         }
      }
   }

   private static String readBakedUrl() {
      try {
         Optional<ModContainer> opt = FabricLoader.getInstance().getModContainer("aihelper");
         if (opt.isEmpty()) {
            return "";
         }

         CustomValue custom = ((ModContainer)opt.get()).getMetadata().getCustomValue("aihelper_auth_url");
         if (custom == null) {
            return "";
         }

         String raw = custom.getAsString();
         return AuthCore.isAllowedAuthUrl(raw) ? AuthCore.normalizeUrl(raw) : "";
      } catch (Exception e) {
         return "";
      }
   }

   private static String computeLocalHwid() {
      String os = System.getProperty("os.name", "");
      String arch = System.getProperty("os.arch", "");
      String user = System.getProperty("user.name", "");
      String machineId = readMachineId(os.toLowerCase(Locale.ROOT));
      String host = computeLocalLabel();
      return AuthCore.computeHwid(os, arch, user, machineId, host);
   }

   private static String computeLocalLabel() {
      String env = System.getenv("COMPUTERNAME");
      if (env == null || env.isBlank()) {
         env = System.getenv("HOSTNAME");
      }

      if (env == null || env.isBlank()) {
         try {
            env = InetAddress.getLocalHost().getHostName();
         } catch (Exception e) {
            env = System.getProperty("user.name", "PC");
         }
      }

      return AuthCore.sanitizeLabel(env);
   }

   private static String readMachineId(String osLower) {
      try {
         if (osLower.contains("linux")) {
            for (String path : new String[]{"/etc/machine-id", "/var/lib/dbus/machine-id"}) {
               Path p = Path.of(path, new String[0]);
               if (Files.isReadable(p)) {
                  String val = Files.readString(p, StandardCharsets.UTF_8).trim();
                  if (!val.isEmpty()) {
                     return val;
                  }
               }
            }
         } else if (osLower.contains("win")) {
            String out = runShort("reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid");

            for (String line : out.split("\n")) {
               if (line.contains("MachineGuid")) {
                  String[] parts = line.trim().split("\\s+");
                  if (parts.length >= 3) {
                     return parts[parts.length - 1].trim();
                  }
               }
            }
         } else if (osLower.contains("mac")) {
            String out = runShort("ioreg", "-rd1", "-c", "IOPlatformExpertDevice");

            for (String line : out.split("\n")) {
               if (line.contains("IOPlatformUUID")) {
                  int q1 = line.indexOf(34, line.indexOf(61));
                  int q2 = q1 >= 0 ? line.indexOf(34, q1 + 1) : -1;
                  if (q1 >= 0 && q2 > q1) {
                     return line.substring(q1 + 1, q2).trim();
                  }
               }
            }
         }
      } catch (Exception var8) {
      }

      return "";
   }

   private static String runShort(String... cmd) {
      try {
         Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
         if (!p.waitFor(3L, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            return "";
         } else {
            return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
         }
      } catch (Exception e) {
         return "";
      }
   }

   private static final class LocalAuth {
      String serverUrl = "";
      String deviceToken = "";
      String approvedHwid = "";
      String adminToken = "";
      int lastEpoch = 1;
      long lastVerifiedMs = 0L;
   }

   public enum State {
      NOT_CONFIGURED,
      CHECKING,
      UNLOCKED,
      OFFLINE_GRACE,
      LOCKED;
   }
}
