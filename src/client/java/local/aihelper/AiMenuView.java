package local.aihelper;

import com.mojang.blaze3d.platform.InputConstants.Type;
import local.aihelper.evo.ClanAnalyst;
import local.aihelper.evo.ClanBase;
import local.aihelper.evo.ClanChecker;
import local.aihelper.evo.ClanPlayer;
import local.aihelper.evo.ClanPresence;
import local.aihelper.evo.ClanShare;
import local.aihelper.evo.ClanTimers;
import local.aihelper.evo.EvoConfig;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class AiMenuView {
   private static final int WHITE = -920071;
   private static final int GREY = -6642248;
   private static final int DIM = -10194810;
   private static final int[][] THEMES = new int[][]{
      {-14326805, -12877066, -10443270, -15260352},
      {-8635667, -7117067, -3885571, -14345666},
      {-15681151, -13315175, -9508937, -15847643},
      {-2024120, -770210, -154449, -12970460},
      {-1419252, -429290, -148876, -13230318}
   };
   private static final String[] THEME_NAMES = new String[]{"Синий", "Фиолетовый", "Зелёный", "Розовый", "Оранжевый"};
   private static final int GREEN = -13315175;
   private static final int RED = -298619;
   private static final int YELLOW = -278748;
   private static final int PANEL = -99478244;
   private static final int PANEL_BOT = -99741417;
   private static final int SIDE = -16052717;
   private static final int CARD = -15065302;
   private static final int CARD_HOVER = -14472648;
   private static final int BORDER = -13946302;
   private static final int BORDER_HI = -12892837;
   private static final int SIDEBAR = 92;
   private static final int HEADER = 30;
   public static final int LOGICAL_W = 470;
   public static final int LOGICAL_H = 290;
   private final UiInput.Factory inputFactory;
   private final Runnable onCloseAction;
   private UiInput aiPromptBox;
   private UiInput baseSearch;
   private UiInput editNick;
   private UiInput editClan;
   private UiInput editLevel;
   private UiInput editNote;
   private UiInput shareOut;
   private UiInput shareIn;
   private UiInput deviceNameBox;
   private String shareOutText = "";
   private String shareInText = "";
   private String shareResult = "";
   private String editTarget = "";
   private String baseSearchText = "";
   private String statsClan = "";
   private boolean baseByClan = true;
   private final Consumer<UiInput> onFocusAction;
   private final boolean overlayMode;
   private int screenW = 470;
   private int screenH = 290;
   private UiCanvas lastCanvas;
   private UiInput focusedInput;
   private final List<AiMenuView.Hit> hits = new ArrayList();
   private static AiMenuView.Tab tab = AiMenuView.Tab.OVERVIEW;
   private static AiMenuView.AiSub aiSub = AiMenuView.AiSub.KEYS;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int vx;
   private int vy;
   private int vw;
   private int vh;
   private final float[] scroll = new float[AiMenuView.Tab.values().length];
   private final float[] target = new float[AiMenuView.Tab.values().length];
   private int contentHeight;
   private boolean stickChat = true;
   private boolean onlyQuestions = false;
   private boolean dragging = false;
   private boolean binding = false;
   private boolean bindingRestore = false;
   private UiInput logSearch;
   private UiInput teachQ;
   private UiInput teachA;
   private UiInput ask;
   private UiInput search;
   private UiInput aiName;
   private UiInput aiKey;
   private UiInput aiBase;
   private UiInput aiModel;
   private UiInput aiEffort;
   private UiInput cmdA;
   private UiInput cmdM;
   private UiInput ignore;
   private UiInput authUrlBox;
   private UiInput authPassBox;
   private UiInput authAdminBox;
   private UiInput authNewPassBox;
   private String logSearchText = "";
   private String searchText = "";
   private boolean showReleaseNotes = false;
   private boolean showLockOwner = false;
   private boolean showAuthSecrets = false;
   private boolean authRevokeAllOnChange = true;
   private boolean confirmAuthRevokeAll = false;
   private final List<AiMenuView.MaskRect> maskedBoxes = new ArrayList();
   private static Config.Provider editing;
   private Config.Provider confirmDelete;
   private final Map<String, String> testResults = new HashMap();
   private String editingQuestion;
   private String confirmPair;
   private boolean confirmReset;
   private int section;
   private final Map<String, Float> anim = new HashMap();
   private float indicator = -1.0F;
   private float frameDelta;
   private String askText = "";
   private boolean stickAssist = true;
   private boolean stickEditor = true;
   private String askEditText = "";
   private UiInput askEdit;
   private UiInput entryEdit;
   private UiInput tgToken;
   private UiInput tgChat;
   private ChatListener.Entry editEntry;
   private UiInput reviewSource;
   private UiInput reviewEdit;
   private Review.Item reviewEditing;
   private int reviewFilter;
   private UiInput reviewSearch;
   private String reviewSearchText = "";
   private int reviewLimit = 30;
   private boolean confirmClearReview;
   private UiInput promptName;
   private UiInput promptText;
   private UiInput filterBox;
   private UiInput ignorePhraseBox;
   private UiInput autoMsgBox;
   private UiInput autoCdBox;
   private UiInput autoGlobalCdBox;
   private Config.AutoMessage editingAutoMsg;
   private Config.AutoMessage confirmDeleteAutoMsg;
   private int filterViewTab = 0;
   private static Config.Prompt editingPrompt;
   private Config.Prompt confirmDeletePrompt;
   private int logFilter;
   private boolean confirmSendSure;
   private AiMenuView.Menu popup;
   private final List<AiMenuView.Hit> rhits = new ArrayList();
   private double clickX;
   private double clickY;
   private String tgResult = "";
   private final Map<String, List<String>> wrapCache = new HashMap();
   private UiInput clanSearch;
   private UiInput statsCmdBox;
   private UiInput ignoreNicksBox;
   private UiInput timerNameBox;
   private UiInput repoBox;
   private String clanSearchText = "";
   private String teachQText = "";
   private String teachAText = "";
   private String flash = "";
   private int flashColor = -13315175;
   private long flashUntil = 0L;
   private int entryEditY;
   private int baseView;
   private List<BaseCheck.Issue> issues;
   private static final String[][] PRESETS = new String[][]{
      {"Z.AI", "https://api.z.ai/api/paas/v4", "glm-4.7-flash", ""},
      {"Groq", "https://api.groq.com/openai/v1", "openai/gpt-oss-120b", "low"},
      {"Cloudflare", "https://api.cloudflare.com/client/v4/accounts/ID_АККАУНТА/ai/v1", "@cf/mistralai/mistral-small-3.1-24b-instruct", ""},
      {"NVIDIA", "https://integrate.api.nvidia.com/v1", "", ""},
      {"OpenRouter", "https://openrouter.ai/api/v1", "openrouter/free", ""},
      {"Свой", "", "", ""}
   };

   public AiMenuView(UiInput.Factory inputFactory, Runnable onCloseAction, Consumer<UiInput> onFocusAction, boolean overlayMode) {
      this.inputFactory = inputFactory;
      this.onCloseAction = onCloseAction;
      this.onFocusAction = onFocusAction;
      this.overlayMode = overlayMode;
   }

   public int panelX() {
      return this.px;
   }

   public int panelY() {
      return this.py;
   }

   public int panelW() {
      return this.pw;
   }

   public int panelH() {
      return this.ph;
   }

   public int viewY() {
      return this.vy;
   }

   public int viewH() {
      return this.vh;
   }

   public UiInput focusedInput() {
      return this.focusedInput;
   }

   public void clearFocus() {
      this.setFocused(null);
   }

   private void setFocused(UiInput b) {
      if (this.focusedInput != null && this.focusedInput != b) {
         this.focusedInput.setFocused(false);
      }

      this.focusedInput = b;
      if (b != null) {
         b.setFocused(true);
      }

      if (this.onFocusAction != null) {
         this.onFocusAction.accept(b);
      }
   }

   public boolean isHeaderDragArea(double mx, double my) {
      return my >= this.py && my < this.py + 30 && mx >= this.px + 92 && mx < this.px + this.pw - 26;
   }

   private void updateLayout(int width, int height) {
      if (this.overlayMode) {
         this.pw = width;
         this.ph = height;
         this.px = 0;
         this.py = 0;
      } else {
         this.pw = Math.min(width - 12, 470);
         this.ph = Math.min(height - 12, 290);
         this.px = (width - this.pw) / 2;
         this.py = (height - this.ph) / 2;
      }

      this.vx = this.px + 92 + 8;
      this.vy = this.py + 30 + 4;
      this.vw = Math.max(120, this.pw - 92 - 20);
      this.vh = Math.max(80, this.ph - 30 - 20);
   }

   public void resize(int width, int height) {
      if (width != this.screenW || height != this.screenH) {
         this.screenW = width;
         this.screenH = height;
         this.updateLayout(width, height);
         this.wrapCache.clear();
      }
   }

   public void init(int width, int height) {
      this.screenW = width;
      this.screenH = height;
      this.updateLayout(width, height);
      Config cfg = Config.get();
      this.wrapCache.clear();
      this.logSearch = this.box("поиск по нику, вопросу или ответу", 120, this.logSearchText, v -> this.logSearchText = v);
      this.authUrlBox = this.box("https://...", 256, AuthManager.serverUrl(), v -> {});
      this.authPassBox = this.box("общий пароль", 128, "", v -> {});
      this.authAdminBox = this.box("ключ владельца", 200, AuthManager.adminToken(), v -> {});
      this.authNewPassBox = this.box("новый общий пароль (от 6 символов)", 128, "", v -> {});
      this.teachQ = this.box("вопрос игрока", 1000, this.teachQText, v -> this.teachQText = v);
      this.teachA = this.box("правильный ответ", 1000, this.teachAText, v -> this.teachAText = v);
      this.ask = this.box("напишите ИИ и нажмите Enter", 2000, this.askText, v -> this.askText = v);
      this.search = this.box("поиск по вопросам и ответам", 200, this.searchText, v -> this.searchText = v);
      this.aiName = this.box("название", 40, "", v -> {
         if (editing != null) {
            editing.name = v;
         }
      });
      this.aiKey = this.box("API-ключ", 400, "", v -> {
         if (editing != null) {
            editing.key = v.trim();
         }
      });
      this.aiBase = this.box("адрес API (без /chat/completions)", 300, "", v -> {
         if (editing != null) {
            editing.base = v.trim();
         }
      });
      this.aiModel = this.box("модель", 120, "", v -> {
         if (editing != null) {
            editing.model = v.trim();
         }
      });
      this.aiEffort = this.box("пусто, low, medium, high или none", 20, "", v -> {
         if (editing != null) {
            editing.effort = v.trim();
         }
      });
      this.askEdit = this.box("что поменять в базе? Enter - отправить", 2000, this.askEditText, v -> this.askEditText = v);
      this.entryEdit = this.box("ваш ответ", 240, "", v -> {});
      this.tgToken = this.box("токен бота от @BotFather", 100, cfg.tg_token, v -> cfg.tg_token = v.trim());
      this.tgChat = this.box("ваш ID (бот напишет его на /start)", 30, cfg.tg_chat, v -> cfg.tg_chat = v.trim());
      this.reviewSource = this.box("название источника", 30, "", v -> {});
      this.reviewSearch = this.box("поиск по вопросам и ответам", 200, this.reviewSearchText, v -> {
         this.reviewSearchText = v;
         this.reviewLimit = 30;
      });
      this.reviewEdit = this.box("свой вариант ответа", 400, "", v -> {});
      this.promptName = this.box("название набора", 60, "", v -> {
         if (editingPrompt != null) {
            editingPrompt.name = v;
         }
      });
      this.promptText = this.box("вставьте или напишите инструкцию", 8000, "", v -> {
         if (editingPrompt != null) {
            editingPrompt.text = v;
         }
      });
      this.filterBox = this.box("инструкция для фильтра", 3000, cfg.filter_prompt, v -> cfg.filter_prompt = v);
      this.ignorePhraseBox = this.box("напр. какой некст босс? (Enter — добавить)", 300, "", v -> {});
      this.clanSearch = this.box("поиск по нику или клану", 32, this.clanSearchText, v -> this.clanSearchText = v);
      this.statsCmdBox = this.box("statistics {nick}", 120, EvoConfig.get().stats_command, v -> {
         if (v != null && v.contains("{nick}")) {
            EvoConfig.get().stats_command = v.trim();
            EvoConfig.save();
         }
      });
      this.ignoreNicksBox = this.box("Ник1, Ник2", 400, String.join(", ", EvoConfig.get().ignore_nicks), v -> {
         EvoConfig.get().ignore_nicks = new ArrayList<>(
            Arrays.stream(v.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList()
         );
         EvoConfig.save();
      });
      this.timerNameBox = this.box("название таймера", 32, "", v -> {});
      this.aiPromptBox = this.box("свой промт для ИИ", 2000, EvoConfig.get().ai_prompt, v -> {
         EvoConfig.get().ai_prompt = v == null ? "" : v;
         EvoConfig.save();
      });
      this.baseSearch = this.box("поиск по нику или клану", 32, this.baseSearchText, v -> this.baseSearchText = v);
      this.editNick = this.box("ник", 16, "", v -> {});
      this.editClan = this.box("клан", 24, "", v -> {});
      this.editLevel = this.box("уровень", 4, "1", v -> {});
      this.editNote = this.box("заметка", 64, "", v -> {});
      this.shareOut = this.box("код для передачи", 400000, this.shareOutText, v -> this.shareOutText = v);
      this.shareIn = this.box("вставьте код от другого игрока", 400000, this.shareInText, v -> this.shareInText = v);
      this.deviceNameBox = this.box("имя устройства", 32, ClanShare.deviceName(), v -> {
         if (v != null && !v.isBlank()) {
            EvoConfig.get().device_name = v.trim();
            EvoConfig.save();
         }
      });
      this.repoBox = this.box("JefixSS-D/EvoHelper", 80, Config.get().update_repo, v -> {
         if (v != null && !v.isBlank()) {
            Config.get().update_repo = v.trim();
            Config.save();
         }
      });
      this.autoMsgBox = this.box("текст сообщения или /команда (Enter — добавить)", 250, "", v -> {});
      this.autoCdBox = this.box("0", 6, "0", v -> {});
      this.autoGlobalCdBox = this.box("180", 6, String.valueOf(cfg.autosend_interval_sec), v -> {});
      this.editPrompt(editingPrompt);
      this.cmdA = this.box("a {nick} {answer}", 120, cfg.command, v -> {
         if (!v.isBlank()) {
            cfg.command = v;
         }
      });
      this.cmdM = this.box("m {nick} {answer}", 120, cfg.command_local, v -> cfg.command_local = v);
      this.ignore = this.box(
         "Ник1, Ник2",
         500,
         String.join(", ", cfg.ignore_nicks),
         v -> cfg.ignore_nicks = new ArrayList(Arrays.stream(v.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList())
      );
      this.edit(editing);
   }

   private void edit(Config.Provider p) {
      editing = null;
      if (p != null) {
         this.aiName.setValue(p.name);
         this.aiKey.setValue(p.key);
         this.aiBase.setValue(p.base);
         this.aiModel.setValue(p.model);
         this.aiEffort.setValue(p.effort);
      }

      editing = p;
   }

   private UiInput box(String hint, int max, String value, Consumer<String> onChange) {
      UiInput b = this.inputFactory.create(hint, max, value == null ? "" : value, onChange);
      b.setVisible(false);
      return b;
   }

   private void editPrompt(Config.Prompt pr) {
      editingPrompt = null;
      if (pr != null) {
         this.promptName.setValue(pr.name);
         this.promptText.setValue(pr.text);
      }

      editingPrompt = pr;
   }

   private void setTab(AiMenuView.Tab t) {
      this.popup = null;
      tab = t;
      this.binding = false;
      this.bindingRestore = false;
      this.setFocused(null);
   }

   public void removed() {
      this.binding = false;
      this.bindingRestore = false;
      Config.save();
   }

   public void render(UiCanvas g, int mx, int my, float delta) {
      this.render(g, mx, my, delta, null);
   }

   public void render(UiCanvas g, int mx, int my, float delta, Runnable nativeWidgetsPass) {
      this.lastCanvas = g;
      this.hits.clear();
      this.rhits.clear();
      this.maskedBoxes.clear();
      Config cfg = Config.get();
      int i = tab.ordinal();
      rounded(g, this.px, this.py, this.pw, this.ph, -99478244);
      g.fillGradient(this.px + 2, this.py + 2, this.pw - 4, this.ph - 4, -99478244, -99741417);
      g.roundedOutline(this.px, this.py, this.pw, this.ph, -12892837);
      if (AuthManager.isLocked()) {
         for (UiInput b : this.allBoxes()) {
            b.setVisible(false);
         }

         this.drawLockScreen(g, mx, my);
         if (nativeWidgetsPass != null) {
            nativeWidgetsPass.run();
         }

         this.renderVirtualInputs(g);
         this.drawMasks(g);
         if (!this.flash.isEmpty() && System.currentTimeMillis() < this.flashUntil) {
            this.text(g, g.plainSubstrByWidth(this.flash, this.pw - 24), this.px + 12, this.py + this.ph - 12, this.flashColor);
         }
      } else {
         g.fillGradient(this.px + 2, this.py + 2, 90, this.ph - 4, -16052717, -16184303);
         g.fillGradient(this.px + 92, this.py + 1, this.pw - 92 - 2, 29, -15262682, -99478244);
         g.fill(this.px + 92, this.py + 1, this.px + 92 + 1, this.py + this.ph - 1, -13946302);
         g.fill(this.px + 1, this.py + 30 - 1, this.px + 92, this.py + 30, -13946302);
         rounded(g, this.px + 8, this.py + 8, 14, 14, selected());
         g.roundedOutline(this.px + 8, this.py + 8, 14, 14, accent());
         this.text(g, "✦", this.px + 11, this.py + 11, accentText());
         this.text(g, "EvoHelper", this.px + 26, this.py + 11, -920071);
         this.frameDelta = delta;
         float wanted = this.py + 30 + 4 + tab.ordinal() * 12;
         this.indicator = this.indicator < 0.0F ? wanted : this.indicator + (wanted - this.indicator) * Math.min(1.0F, delta * 0.7F);
         rounded(g, this.px + 6, Math.round(this.indicator), 80, 12, selected());
         g.roundedOutline(this.px + 6, Math.round(this.indicator), 80, 12, accent() & 16777215 | 1140850688);
         rounded(g, this.px + 7, Math.round(this.indicator) + 2, 2, 8, accent());
         int ty = this.py + 30 + 4;

         for (AiMenuView.Tab t : AiMenuView.Tab.values()) {
            boolean on = t == tab;
            if (!on && over(mx, my, this.px + 6, ty, 80, 12)) {
               rounded(g, this.px + 6, ty, 80, 12, -15065302);
            }

            this.text(g, t.title, this.px + 14, ty + 2, on ? accentText() : -6642248);
            if (t == AiMenuView.Tab.CHECK && ClanChecker.running()) {
               rounded(g, this.px + 92 - 15, ty + 3, 5, 5, -278748);
            }

            if (t == AiMenuView.Tab.STATS && ClanAnalyst.running(this.statsClan)) {
               rounded(g, this.px + 92 - 15, ty + 3, 5, 5, -278748);
            }

            if (t == AiMenuView.Tab.SETTINGS && (Updater.hasStaged() || Updater.hasUpdate())) {
               rounded(g, this.px + 92 - 15, ty + 3, 5, 5, Updater.hasStaged() ? -13315175 : -278748);
            }

            this.hits.add(new AiMenuView.Hit(this.px + 6, ty, 80, 12, () -> this.setTab(t)));
            ty += 12;
         }

         boolean dndHover = over(mx, my, this.px + 6, this.py + this.ph - 34, 80, 14);
         rounded(g, this.px + 6, this.py + this.ph - 34, 80, 14, cfg.dnd ? (dndHover ? -12439528 : -13884908) : (dndHover ? -14472648 : -15065302));
         g.roundedOutline(this.px + 6, this.py + this.ph - 34, 80, 14, cfg.dnd ? -278748 : -13946302);
         this.text(g, cfg.dnd ? "● тихо (DND)" : "● звук вкл", this.px + 11, this.py + this.ph - 31, cfg.dnd ? -278748 : -6642248);
         this.hits.add(new AiMenuView.Hit(this.px + 6, this.py + this.ph - 34, 80, 14, () -> {
            cfg.dnd = !cfg.dnd;
            Config.save();
            this.flash(cfg.dnd ? "Режим «Не беспокоить» включён" : "Звук и уведомления включены", cfg.dnd ? -278748 : -13315175);
         }));
         boolean dsActive = DiscordGuard.isSharing();
         this.text(
            g,
            dsActive ? "● демка" : (!cfg.enabled ? "● выключен" : (cfg.auto() ? "● авто" : "● подсказки")),
            this.px + 10,
            this.py + this.ph - 16,
            dsActive ? -298619 : (!cfg.enabled ? -298619 : (cfg.auto() ? -278748 : -13315175))
         );
         this.text(g, tab.title, this.vx, this.py + 11, -920071);
         String verLabel = (this.overlayMode ? (StealthOverlay.isWdaVerified() ? "● WDA  " : "● !  ") : "") + "v" + Updater.currentVersion();
         int verColor = this.overlayMode ? (StealthOverlay.isWdaVerified() ? -13315175 : -278748) : -10194810;
         this.text(g, verLabel, this.px + this.pw - 28 - g.width(verLabel), this.py + 11, verColor);
         g.fill(this.px + 92 + 1, this.py + 30 - 1, this.px + this.pw - 1, this.py + 30, -13946302);
         g.fill(this.px + 92 + 1, this.py + 30 - 1, this.px + 92 + 60, this.py + 30, accent());
         boolean xHover = over(mx, my, this.px + this.pw - 23, this.py + 7, 16, 16);
         rounded(g, this.px + this.pw - 23, this.py + 7, 16, 16, xHover ? -8446677 : -15065302);
         g.roundedOutline(this.px + this.pw - 23, this.py + 7, 16, 16, xHover ? -298619 : -13946302);
         this.text(g, "×", this.px + this.pw - 23 + (16 - g.width("×")) / 2, this.py + 11, xHover ? -1 : -6642248);
         this.hits.add(new AiMenuView.Hit(this.px + this.pw - 23, this.py + 7, 16, 16, this.onCloseAction));
         float max = Math.max(0, this.contentHeight - this.vh);
         if (tab == AiMenuView.Tab.AI && this.stickAssist) {
            this.target[i] = max;
         }

         this.target[i] = Math.max(0.0F, Math.min(max, this.target[i]));
         this.scroll[i] = this.scroll[i] + (this.target[i] - this.scroll[i]) * Math.min(1.0F, delta * 0.6F);
         if (Math.abs(this.target[i] - this.scroll[i]) < 0.6F) {
            this.scroll[i] = this.target[i];
         }

         if (tab != AiMenuView.Tab.AI) {
            this.editEntry = null;
         }

         for (UiInput b : this.allBoxes()) {
            b.setVisible(false);
         }

         g.enableScissor(this.vx, this.vy, this.vx + this.vw + 8, this.vy + this.vh);
         int top = this.vy - Math.round(this.scroll[i]);
         int mouseY = my >= this.vy && my < this.vy + this.vh ? my : -1000;

         int bottom = switch (tab) {
            case OVERVIEW -> this.drawEvoOverview(g, top, mx, mouseY);
            case AI -> this.drawEvoAI(g, top, mx, mouseY);
            case CLANS -> this.drawEvoClans(g, top, mx, mouseY);
            case BASE -> this.drawEvoBase(g, top, mx, mouseY);
            case EDITOR -> this.drawEvoEditor(g, top, mx, mouseY);
            case SHARE -> this.drawEvoShare(g, top, mx, mouseY);
            case STATS -> this.drawEvoStats(g, top, mx, mouseY);
            case CHECK -> this.drawEvoCheck(g, top, mx, mouseY);
            case HIGHLIGHT -> this.drawEvoHighlight(g, top, mx, mouseY);
            case TIMERS -> this.drawEvoTimers(g, top, mx, mouseY);
            case SETTINGS -> this.drawSettings(g, top, mx, mouseY);
         };
         this.contentHeight = bottom - top;
         if (nativeWidgetsPass != null) {
            nativeWidgetsPass.run();
         }

         this.renderVirtualInputs(g);
         this.drawMasks(g);
         g.disableScissor();
         this.drawPopup(g, mx, my);
         if (this.contentHeight > this.vh) {
            int sx = this.px + this.pw - 8;
            int thumb = Math.max(16, this.vh * this.vh / this.contentHeight);
            int off = Math.round((this.vh - thumb) * Math.min(1.0F, this.scroll[i] / Math.max(1, this.contentHeight - this.vh)));
            g.fill(sx, this.vy, sx + 3, this.vy + this.vh, -15065302);
            g.fill(sx, this.vy + off, sx + 3, this.vy + off + thumb, this.dragging ? accent() : -10194810);
         }

         if (!this.flash.isEmpty() && System.currentTimeMillis() < this.flashUntil) {
            this.text(g, g.plainSubstrByWidth(this.flash, this.vw), this.vx, this.py + this.ph - 12, this.flashColor);
         }

         if (this.overlayMode) {
            int rx = this.px + this.pw - 3;
            int ry = this.py + this.ph - 3;
            boolean gripHover = mx >= this.px + this.pw - 12 && my >= this.py + this.ph - 12;
            int gripColor = gripHover ? accentText() : -12892837;
            g.fill(rx - 2, ry - 2, rx, ry, gripColor);
            g.fill(rx - 5, ry - 2, rx - 3, ry, gripColor);
            g.fill(rx - 2, ry - 5, rx, ry - 3, gripColor);
            g.fill(rx - 8, ry - 2, rx - 6, ry, gripColor);
            g.fill(rx - 5, ry - 5, rx - 3, ry - 3, gripColor);
            g.fill(rx - 2, ry - 8, rx, ry - 6, gripColor);
         }
      }
   }

   private int drawLog(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      List<ChatListener.Entry> list = ChatListener.LOG;
      if (list.isEmpty()) {
         y = this.paragraph(
            g,
            "Вопросов пока нет. Когда игрок задаст вопрос в чате, он появится здесь вместе с ответом ИИ. Если вопросы не ловятся, откройте вкладку «Чат».",
            y,
            -6642248
         );
         if (cfg.providers.stream().noneMatch(p -> p.on && !p.key.isBlank())) {
            y = this.paragraph(g, "Нет нейросети с ключом: вкладка «Нейросети».", y + 6, -298619);
         } else if (Knowledge.size() < 80) {
            y = this.paragraph(g, "База знаний пуста: вкладка «Обучение».", y + 6, -278748);
         }

         return y;
      } else {
         int clearW = btnW(g, "Очистить всё", 80);
         this.button(g, "Очистить всё", this.vx + this.vw - clearW, y, clearW, 14, mx, my, false, ChatListener::clearLog);
         String[] chips = new String[]{"Все", "Уверен на 100%", "Проверить"};
         int[] chipMinW = new int[]{38, 92, 66};
         int cx = this.vx;

         for (int c = 0; c < 3; c++) {
            int n = c;
            int cw = btnW(g, chips[c], chipMinW[c]);
            this.button(g, chips[c], cx, y, cw, 14, mx, my, this.logFilter == c, () -> {
               this.logFilter = n;
               this.confirmSendSure = false;
            });
            cx += cw + 3;
         }

         y += 20;
         boolean hasLogQuery = !this.logSearchText.isBlank();
         int searchW = hasLogQuery ? this.vw - 20 : this.vw;
         rounded(g, this.vx, y, searchW, 18, this.logSearch.isFocused() ? accent() : -13946302);
         rounded(g, this.vx + 1, y + 1, searchW - 2, 16, -16052717);
         this.logSearch.setX(this.vx + 6);
         this.logSearch.setY(y + 5);
         this.logSearch.setWidth(searchW - 12);
         this.logSearch.setVisible(y + 18 > this.vy && y < this.vy + this.vh);
         this.clickable(this.vx, y, searchW, 18, () -> this.setFocused(this.logSearch));
         if (hasLogQuery) {
            this.button(g, "×", this.vx + this.vw - 17, y + 1, 16, 16, mx, my, false, () -> this.logSearch.setValue(""));
         }

         y += 22;
         if (this.logFilter == 1) {
            int sure = ChatListener.sureReady().size();
            y = this.paragraph(g, "Ответы, в которых ИИ уверен: взяты из базы или помечены уверенными. Не отправленных: " + sure, y, -6642248) + 2;
            if (sure > 0) {
               this.button(
                  g,
                  this.confirmSendSure ? "Точно отправить " + Math.min(10, sure) + "?" : "Отправить все уверенные (" + Math.min(10, sure) + ")",
                  this.vx,
                  y,
                  190,
                  15,
                  mx,
                  my,
                  this.confirmSendSure,
                  () -> {
                     if (!this.confirmSendSure) {
                        this.confirmSendSure = true;
                     } else {
                        this.confirmSendSure = false;
                        this.flash("Отправляю по одному, с паузой: " + ChatListener.sendSure(10), -13315175);
                     }
                  }
               );
               y += 20;
            }
         }

         String query = this.logSearchText.trim().toLowerCase(Locale.ROOT);
         int shown = 0;

         for (int idx = list.size() - 1; idx >= 0; idx--) {
            ChatListener.Entry e = (ChatListener.Entry)list.get(idx);
            boolean sure = e.status == ChatListener.Status.READY && (e.fast || e.confident);
            boolean problem = e.status == ChatListener.Status.NO_ANSWER
               || e.status == ChatListener.Status.ERROR
               || e.status == ChatListener.Status.BLOCKED
               || e.status == ChatListener.Status.READY && !sure;
            if ((this.logFilter != 1 || sure) && (this.logFilter != 2 || problem) && (query.isEmpty() || matchesLog(e, query))) {
               y = this.drawEntry(g, e, y, mx, my) + 5;
               shown++;
            }
         }

         if (shown == 0) {
            y = this.paragraph(g, query.isEmpty() ? "В этом фильтре пока нет вопросов." : "По запросу ничего не найдено.", y, -10194810);
         }

         return y;
      }
   }

   private static boolean matchesLog(ChatListener.Entry e, String query) {
      if (e.nick.toLowerCase(Locale.ROOT).contains(query)) {
         return true;
      }

      for (String n : e.nicks) {
         if (n.toLowerCase(Locale.ROOT).contains(query)) {
            return true;
         }
      }

      if (e.question.toLowerCase(Locale.ROOT).contains(query)) {
         return true;
      } else if (e.answer.toLowerCase(Locale.ROOT).contains(query)) {
         return true;
      } else {
         return e.error.toLowerCase(Locale.ROOT).contains(query) ? true : e.model.toLowerCase(Locale.ROOT).contains(query);
      }
   }

   private int drawEntry(UiCanvas g, ChatListener.Entry e, int y, int mx, int my) {
      String body;
      int color;
      switch (e.status) {
         case READY:
         case SENT:
            body = e.answer;
            color = e.status == ChatListener.Status.SENT ? -13315175 : -920071;
            break;
         case ERROR:
            body = "ошибка: " + e.error;
            color = -298619;
            break;
         case BLOCKED:
            body = e.status.label + ": " + (e.answer.isEmpty() ? e.error : e.answer);
            color = -278748;
            break;
         case NO_ANSWER:
            body = e.error.isEmpty() ? e.status.label : e.error;
            color = e.error.isEmpty() ? -6642248 : -278748;
            break;
         default:
            body = e.status.label;
            color = -6642248;
      }

      boolean busy = e.status == ChatListener.Status.THINKING || e.status == ChatListener.Status.QUEUED;
      boolean editMode = e == this.editEntry;
      int inner = this.vw - 16;
      List<String> question = this.wrap(e.question, inner, Integer.MAX_VALUE);
      List<String> answer = editMode ? List.of() : this.wrap(body, inner, Integer.MAX_VALUE);
      List<AiMenuView.Btn> btns = new ArrayList();
      if (editMode) {
         btns.add(new AiMenuView.Btn("Сохранить", btnW(g, "Сохранить", 58), true, () -> this.saveEntry(e, false)));
         btns.add(new AiMenuView.Btn("Сохранить и в базу", btnW(g, "Сохранить и в базу", 104), false, () -> this.saveEntry(e, true)));
         btns.add(new AiMenuView.Btn("Отмена", btnW(g, "Отмена", 44), false, () -> this.editEntry = null));
      } else {
         if (!e.commands().isEmpty() && e.status != ChatListener.Status.ERROR) {
            btns.add(new AiMenuView.Btn("Отправить", btnW(g, "Отправить", 56), true, () -> {
               ChatListener.sendNow(e);
               this.flash("Отправлено в игру", -13315175);
            }));
            btns.add(new AiMenuView.Btn("Копия", btnW(g, "Копия", 38), false, () -> {
               ChatListener.copy(e);
               this.flash("Скопировано в буфер обмена", -13315175);
            }));
         }

         if (!busy) {
            btns.add(new AiMenuView.Btn("Изменить", btnW(g, "Изменить", 52), false, () -> this.startEdit(e)));
         }

         if (e.status == ChatListener.Status.READY || e.status == ChatListener.Status.SENT) {
            String okLabel = e.rating > 0 ? "Верно!" : "Верно";
            btns.add(new AiMenuView.Btn(okLabel, btnW(g, okLabel, 42), e.rating > 0, () -> {
               if (e.rating == 0) {
                  Stats.rated(e.question, true);
               }

               e.rating = 1;
            }));
            String badLabel = e.rating < 0 ? "Неверно!" : "Неверно";
            btns.add(new AiMenuView.Btn(badLabel, btnW(g, badLabel, 50), e.rating < 0, () -> {
               if (e.rating == 0) {
                  Stats.rated(e.question, false);
               }

               e.rating = -1;
               this.startEdit(e);
               this.flash("Впишите правильный ответ и сохраните его в базу", -278748);
            }));
         }

         btns.add(new AiMenuView.Btn("Обучить", btnW(g, "Обучить", 48), false, () -> this.teachFrom(e.question, e.answer)));
         if (!busy) {
            btns.add(new AiMenuView.Btn("Обновить", btnW(g, "Обновить", 50), false, () -> ChatListener.regenerate(e)));
         }

         btns.add(new AiMenuView.Btn("Это не вопрос", btnW(g, "Это не вопрос", 76), false, () -> {
            boolean added = ChatListener.markNotQuestion(e);
            this.flash(added ? "Добавлено в фильтр и убрано из списка" : "Уже в фильтре — убрано из списка", added ? -13315175 : -278748);
         }));
      }

      int rows = 1;
      int rx = 0;

      for (AiMenuView.Btn b : btns) {
         if (rx > 0 && rx + b.w() > inner) {
            rows++;
            rx = 0;
         }

         rx += b.w() + 3;
      }

      String modelInfo = "";
      if (!e.model.isEmpty()) {
         modelInfo = e.model;
         if (e.latencyMs > 0L) {
            modelInfo = modelInfo + " · " + String.format(Locale.ROOT, "%.1f с", new Object[]{e.latencyMs / 1000.0});
         }
      }

      int extraMeta = modelInfo.isEmpty() ? 0 : 10;
      int h = 17 + extraMeta + question.size() * 10 + 3 + answer.size() * 10 + 4 + rows * 17 + 5 + (editMode ? 25 : 0);
      rounded(g, this.vx, y, this.vw, h, -15065302);
      g.fill(this.vx, y + 4, this.vx + 2, y + h - 4, color == -920071 ? accent() : color);
      int ly = y + 6;
      String who = e.nicks.size() > 1 ? e.nick + " и ещё " + (e.nicks.size() - 1) : e.nick;
      String mark = e.status != ChatListener.Status.READY && e.status != ChatListener.Status.SENT
         ? ""
         : (e.fast ? "  · из базы" : (e.confident ? "  · уверен" : "  · не уверен"));
      this.text(
         g, g.plainSubstrByWidth(who + (e.local ? "  (/m)" : "  (/a)") + (e.count > 1 ? "  x" + e.count : ""), inner - 70), this.vx + 8, ly, accentText()
      );
      if (!mark.isEmpty()) {
         String m = mark.substring(4);
         this.text(g, m, this.vx + this.vw - 10 - g.width(m), ly, e.fast ? accentText() : (e.confident ? -13315175 : -278748));
      }

      ly += 11;
      if (!modelInfo.isEmpty()) {
         this.text(g, g.plainSubstrByWidth(modelInfo, inner), this.vx + 8, ly, -10194810);
         ly += 10;
      }

      for (String line : question) {
         this.text(g, line, this.vx + 8, ly, -6642248);
         ly += 10;
      }

      ly += 3;

      for (String line : answer) {
         this.text(g, line, this.vx + 8, ly, color);
         ly += 10;
      }

      if (editMode) {
         this.entryEditY = ly;
         rounded(g, this.vx + 8, ly, inner, 18, this.entryEdit.isFocused() ? accent() : -13946302);
         rounded(g, this.vx + 9, ly + 1, inner - 2, 16, -16052717);
         this.entryEdit.setX(this.vx + 14);
         this.entryEdit.setY(ly + 5);
         this.entryEdit.setWidth(inner - 12);
         this.entryEdit.setVisible(ly + 18 > this.vy && ly < this.vy + this.vh);
         this.clickable(this.vx + 8, ly, inner, 18, () -> this.setFocused(this.entryEdit));
         ly += 25;
      }

      ly += 4;
      int bx = this.vx + 8;

      for (AiMenuView.Btn b : btns) {
         if (bx > this.vx + 8 && bx + b.w() > this.vx + 8 + inner) {
            bx = this.vx + 8;
            ly += 17;
         }

         this.button(g, b.label(), bx, ly, b.w(), 14, mx, my, b.hi(), b.action());
         bx += b.w() + 3;
      }

      return y + h;
   }

   private void startEdit(ChatListener.Entry e) {
      this.editEntry = e;
      this.entryEdit.setValue(e.answer);
   }

   private void saveEntry(ChatListener.Entry e, boolean toBase) {
      String text = this.entryEdit.getValue().trim();
      if (!ChatListener.setAnswer(e, text)) {
         this.flash("Пустой ответ или некорректный ник", -298619);
      } else {
         if (toBase) {
            try {
               if (Knowledge.set(e.question, e.answer)) {
                  Stats.learned();
               }

               this.flash("Сохранено и записано в базу", -13315175);
            } catch (IOException ex) {
               this.flash("Ответ сохранён, но база не записалась", -298619);
            }
         } else {
            this.flash("Ответ изменён: нажмите «Отправить»", -13315175);
         }

         this.editEntry = null;
      }
   }

   private int drawChat(UiCanvas g, int y, int mx, int my) {
      this.button(
         g,
         this.onlyQuestions ? "Только вопросы" : "Все строки",
         this.vx,
         y,
         96,
         14,
         mx,
         my,
         this.onlyQuestions,
         () -> this.onlyQuestions = !this.onlyQuestions
      );
      this.button(g, "Вниз", this.vx + 100, y, 40, 14, mx, my, this.stickChat, () -> this.stickChat = true);
      this.button(g, "Очистить", this.vx + this.vw - 62, y, 62, 14, mx, my, false, ChatListener.RAW::clear);
      y += 20;
      if (ChatListener.RAW.isEmpty()) {
         return this.paragraph(g, "Пока пусто - напишите что-нибудь в чат.", y, -6642248);
      }

      Iterator<ChatListener.RawLine> it = ChatListener.RAW.descendingIterator();

      while (it.hasNext()) {
         ChatListener.RawLine r = (ChatListener.RawLine)it.next();
         if (!this.onlyQuestions || r.question()) {
            List<String> lines = (List<String>)this.wrapCache.computeIfAbsent(r.text(), t -> this.wrap(t, this.vw - 14, Integer.MAX_VALUE));
            int h = lines.size() * 10 + 4;
            boolean hover = over(mx, my, this.vx, y, this.vw, h);
            if (hover) {
               rounded(g, this.vx, y, this.vw, h, -14472648);
            }

            g.fill(this.vx + 2, y + 2, this.vx + 4, y + h - 2, r.nick() == null ? -10194810 : (r.question() ? -13315175 : -278748));
            int ly = y + 3;

            for (String line : lines) {
               this.text(g, line, this.vx + 9, ly, r.nick() == null ? -6642248 : -920071);
               ly += 10;
            }

            this.clickable(this.vx, y, this.vw, h, () -> this.teachFrom(r.message(), this.teachAText));
            this.rightClickable(this.vx, y, this.vw, h, () -> this.popup = new AiMenuView.Menu((int)this.clickX, (int)this.clickY, r));
            y += h + 1;
         }
      }

      return y;
   }

   private void rightClickable(int x, int y, int w, int h, Runnable action) {
      int top = Math.max(y, this.vy);
      int bottom = Math.min(y + h, this.vy + this.vh);
      if (bottom > top) {
         this.rhits.add(new AiMenuView.Hit(x, top, w, bottom - top, action));
      }
   }

   private void drawPopup(UiCanvas g, int mx, int my) {
      if (this.popup != null) {
         ChatListener.RawLine r = this.popup.line();
         String[] labels = new String[]{"Добавить ответ", "Это вопрос: ответить", "Это не вопрос, пропускать такие", "Игнорировать ник", "Копировать текст"};
         Runnable[] actions = new Runnable[]{() -> this.teachFrom(r.message(), ""), () -> {
            ChatListener.manualQuestion(r);
            this.flash("Отправлено ИИ, смотрите вкладку «Вопросы»", -13315175);
         }, () -> {
            ChatListener.ignorePhrase(r.message());
            this.flash("Похожие сообщения будут пропускаться", -13315175);
         }, () -> {
            if (r.nick() != null && !Config.get().ignore_nicks.contains(r.nick())) {
               Config.get().ignore_nicks.add(r.nick());
            }

            this.ignore.setValue(String.join(", ", Config.get().ignore_nicks));
            this.flash("Ник в игноре: " + r.nick(), -13315175);
         }, () -> {
            this.copyClip(r.message());
            this.flash("Скопировано", -13315175);
         }};
         int n = r.nick() == null ? labels.length - 2 : labels.length;
         int w = 176;
         int h = n * 14 + 6;
         int x = Math.min(this.popup.x(), this.screenW - w - 4);
         int y = Math.min(this.popup.y(), this.screenH - h - 4);
         g.nextStratum();
         rounded(g, x - 1, y - 1, w + 2, h + 2, -13946302);
         rounded(g, x, y, w, h, -16052717);

         for (int i = 0; i < n; i++) {
            int idx = i == 3 && r.nick() == null ? 4 : i;
            int iy = y + 3 + i * 14;
            boolean hover = over(mx, my, x, iy, w, 14);
            if (hover) {
               rounded(g, x + 2, iy, w - 4, 14, selected());
            }

            this.text(g, labels[idx], x + 8, iy + 3, hover ? accentText() : -920071);
            Runnable action = actions[idx];
            this.hits.add(new AiMenuView.Hit(x, iy, w, 14, () -> {
               this.popup = null;
               action.run();
            }));
         }
      }
   }

   private void teachFrom(String question, String answer) {
      this.editingQuestion = null;
      this.teachQ.setValue(question);
      this.teachA.setValue(answer);
      this.setTab(AiMenuView.Tab.OVERVIEW);
      this.flash("Исправьте ответ и нажмите «Добавить в базу»", -278748);
   }

   private int drawChoice(UiCanvas g, Learner.Proposal p, int y, int mx, int my) {
      List<String> head = new ArrayList(this.wrap(p.source(), this.vw - 16, Integer.MAX_VALUE));
      head.addAll(this.wrap("Ваш ответ: " + p.answer(), this.vw - 16, Integer.MAX_VALUE));
      int h = head.size() * 10 + p.options().size() * 17 + 26;
      rounded(g, this.vx, y, this.vw, h, -15065302);
      g.fill(this.vx, y + 4, this.vx + 2, y + h - 4, -278748);
      int ly = y + 6;

      for (String line : head) {
         this.text(g, line, this.vx + 8, ly, -920071);
         ly += 10;
      }

      for (String option : p.options()) {
         this.button(g, g.plainSubstrByWidth(option, this.vw - 24), this.vx + 8, ly + 3, this.vw - 16, 14, mx, my, false, () -> {
            try {
               if (Knowledge.set(option, p.answer())) {
                  Stats.learned();
               }

               Learner.PENDING.remove(p);
               this.flash("Записано для: " + option, -13315175);
            } catch (IOException e) {
               this.flash("Ошибка: " + e.getMessage(), -298619);
            }
         });
         ly += 17;
      }

      this.button(g, "Другой вопрос", this.vx + 8, ly + 3, 90, 14, mx, my, false, () -> {
         this.teachFrom("", p.answer());
         Learner.PENDING.remove(p);
      });
      this.button(g, "Отклонить", this.vx + 102, ly + 3, 66, 14, mx, my, false, () -> Learner.PENDING.remove(p));
      return y + h + 4;
   }

   private int drawAssist(UiCanvas g, int y, int mx, int my, Assistant.Mode mode) {
      boolean editor = mode == Assistant.Mode.EDITOR;
      if (editor) {
         this.button(g, "Отменить правку базы", this.vx, y, 130, 14, mx, my, false, () -> {
            try {
               this.flash(Knowledge.undo() ? "Последняя правка отменена" : "Отменять нечего", -13315175);
            } catch (IOException e) {
               this.flash("Ошибка: " + e.getMessage(), -298619);
            }
         });
      }

      this.button(g, "Очистить чат", this.vx + this.vw - 82, y, 82, 14, mx, my, false, Assistant.history(mode)::clear);
      y += 20;
      if (Assistant.history(mode).isEmpty()) {
         y = this.paragraph(
               g,
               editor
                  ? "Редактор меняет базу и правила. Например: «добавь, что жетоны тратятся на шахтёров» или «ответ про питомцев: слота три». Правки сразу записываются, их можно отменить."
                  : "Просто общайтесь: спросите что-нибудь про сервер, попросите совет. База здесь не меняется.",
               y,
               -6642248
            )
            + 4;
      }

      for (Assistant.Message m : Assistant.history(mode)) {
         List<String> lines = new ArrayList();

         for (String part : m.text().split("\n")) {
            lines.addAll(this.wrap(part, this.vw - 16, Integer.MAX_VALUE));
         }

         int h = lines.size() * 10 + 8;
         rounded(g, this.vx, y, this.vw, h, m.mine() ? selected() : -15065302);
         int ly = y + 5;

         for (String line : lines) {
            this.text(g, line, this.vx + 8, ly, m.mine() ? accentText() : -920071);
            ly += 10;
         }

         y += h + 4;
      }

      if (Assistant.thinking(mode)) {
         y = this.paragraph(g, "думаю...", y, -6642248);
      }

      y = this.field(g, "Сообщение", editor ? this.askEdit : this.ask, y);
      this.button(g, "Отправить", this.vx + this.vw - 70, y - 4, 70, 14, mx, my, true, () -> this.sendToAssistant(mode));
      return y + 12;
   }

   private void sendToAssistant(Assistant.Mode mode) {
      boolean editor = mode == Assistant.Mode.EDITOR;
      String text = editor ? this.askEditText : this.askText;
      if (!Assistant.thinking(mode) && !text.isBlank()) {
         Assistant.send(mode, text.trim());
         (editor ? this.askEdit : this.ask).setValue("");
         if (editor) {
            this.stickEditor = true;
         } else {
            this.stickAssist = true;
         }
      }
   }

   private int gapTools(UiCanvas g, int y, int mx, int my) {
      int third = (this.vw - 8) / 3;
      this.button(g, "Без ответа", this.vx, y, third, 15, mx, my, true, () -> this.exportQuestions(false));
      this.button(g, "Вся база + вопросы", this.vx + third + 4, y, third, 15, mx, my, false, () -> this.exportQuestions(true));
      this.button(g, "Очистить", this.vx + 2 * (third + 4), y, third, 15, mx, my, false, () -> {
         Gaps.clear();
         this.flash("Список пробелов очищен", -13315175);
      });
      y += 19;
      int half = (this.vw - 4) / 2;
      this.button(g, "Импорт из буфера", this.vx, y, half, 15, mx, my, false, () -> this.importAnswers(true));
      this.button(g, "Импорт из import.txt", this.vx + half + 4, y, half, 15, mx, my, false, () -> this.importAnswers(false));
      y += 19;
      this.button(g, "Выбрать ответы из буфера (окно сравнения)", this.vx, y, this.vw, 15, mx, my, true, () -> {
         int n = QuestionsIO.reviewClipboard("Импорт " + Review.nextImportNumber());
         this.setTab(AiMenuView.Tab.OVERVIEW);
         this.flash(n == 0 ? "Нечего сравнивать: нет пар или всё уже так же в базе" : "Открыто окно выбора: вопросов " + n, n == 0 ? -278748 : -13315175);
      });
      return y + 21;
   }

   private void exportQuestions(boolean full) {
      try {
         int n = QuestionsIO.export(full);
         if (n == 0) {
            this.flash("Подходящих вопросов нет", -278748);
            return;
         }

         QuestionsIO.open(QuestionsIO.exportFile());
         this.flash("Вопросов в файле: " + n + ". Внизу промпт для DeepSeek.", -13315175);
      } catch (IOException e) {
         this.flash("Ошибка: " + e.getMessage(), -298619);
      }
   }

   private void importAnswers(boolean clipboard) {
      try {
         int n = clipboard ? QuestionsIO.importFromClipboard() : QuestionsIO.importFromFile();
         if (n < 0) {
            this.flash("Нет файла import.txt в config/aihelper", -278748);
         } else if (n == 0) {
            this.flash("Не нашёл пар «В: / О:» с ответом", -278748);
         } else {
            this.flash("Добавлено в базу: " + n + ". «Отменить правку» вернёт всё.", -13315175);
         }
      } catch (Exception e) {
         this.flash("Ошибка: " + e.getMessage(), -298619);
      }
   }

   private int drawGaps(UiCanvas g, int y, int mx, int my) {
      List<Gaps.Gap> list = Gaps.top();
      if (list.isEmpty()) {
         y = this.gapTools(g, y, mx, my);
         return this.paragraph(
            g, "Пока всё закрыто: на все вопросы в базе были ответы. Сюда попадают вопросы без ответа, чаще всего задаваемые сверху.", y, -6642248
         );
      }

      y = this.gapTools(g, y, mx, my);
      y = this.paragraph(g, "Эти вопросы игроки задавали, а ответа в базе нет. Чем выше, тем чаще.", y, -6642248) + 3;

      for (Gaps.Gap gap : list.subList(0, Math.min(40, list.size()))) {
         List<String> lines = this.wrap(gap.question, this.vw - 70, Integer.MAX_VALUE);
         int h = lines.size() * 10 + 28;
         rounded(g, this.vx, y, this.vw, h, -15065302);
         rounded(g, this.vx + this.vw - 44, y + 6, 38, 16, selected());
         String n = "x" + gap.count;
         this.text(g, n, this.vx + this.vw - 25 - g.width(n) / 2, y + 10, accentText());
         int ly = y + 6;

         for (String line : lines) {
            this.text(g, line, this.vx + 8, ly, -920071);
            ly += 10;
         }

         this.button(g, "Ответить", this.vx + 8, ly + 4, 58, 14, mx, my, true, () -> this.teachFrom(gap.question, ""));
         this.button(g, "Убрать", this.vx + 70, ly + 4, 48, 14, mx, my, false, () -> Gaps.remove(gap.question));
         y += h + 4;
      }

      return y;
   }

   private int drawTeach(UiCanvas g, int y, int mx, int my) {
      y = this.field(g, "Вопрос игрока", this.teachQ, y);
      y = this.field(g, "Правильный ответ", this.teachA, y);
      int half = (this.vw - 4) / 2;
      this.button(g, "Добавить в базу", this.vx, y, half, 16, mx, my, true, this::addToBase);
      this.button(g, "Очистить поля", this.vx + half + 4, y, half, 16, mx, my, false, () -> {
         this.editingQuestion = null;
         this.teachQ.setValue("");
         this.teachA.setValue("");
      });
      y += 20;
      this.button(g, "Открыть файл базы", this.vx, y, half, 16, mx, my, false, () -> {
         Knowledge.openInEditor();
         this.flash("Файл knowledge.txt открывается в блокноте", -13315175);
      });
      this.button(g, "Перезагрузить базу", this.vx + half + 4, y, half, 16, mx, my, false, () -> {
         Knowledge.load();
         this.flash("База перезагружена", -13315175);
      });
      y += 24;
      y = this.paragraph(
         g, "В базе: " + Knowledge.entries() + " пар В/О, " + Knowledge.size() + " символов (лимит " + Config.get().knowledge_max_chars + ")", y, -6642248
      );
      y += 6;
      if (!Learner.PENDING.isEmpty()) {
         y = this.paragraph(g, "Ждут вашего решения: " + Learner.PENDING.size(), y, -278748) + 2;
      }

      if (Learner.PENDING.size() > 1) {
         this.button(g, "Отклонить все (" + Learner.PENDING.size() + ")", this.vx, y, 130, 14, mx, my, false, () -> {
            Learner.PENDING.clear();
            this.flash("Все предложения отклонены", -13315175);
         });
         y += 18;
      }

      for (Learner.Proposal p : new ArrayList<>(Learner.PENDING)) {
         if (!p.options().isEmpty()) {
            y = this.drawChoice(g, p, y, mx, my);
         } else {
            boolean noQuestion = p.question().isEmpty();
            List<String> lines = new ArrayList(this.wrap(noQuestion ? "Вопрос не найден" : "В: " + p.question(), this.vw - 16, Integer.MAX_VALUE));
            lines.addAll(this.wrap("О: " + p.answer(), this.vw - 16, Integer.MAX_VALUE));
            lines.addAll(this.wrap(p.source(), this.vw - 16, Integer.MAX_VALUE));
            int h = lines.size() * 10 + 28;
            rounded(g, this.vx, y, this.vw, h, -15065302);
            int ly = y + 6;

            for (String line : lines) {
               this.text(g, line, this.vx + 8, ly, -920071);
               ly += 10;
            }

            int bx = this.vx + 8;
            if (!noQuestion) {
               this.button(g, "Добавить", bx, ly + 3, 60, 14, mx, my, true, () -> {
                  try {
                     if (Knowledge.set(p.question(), p.answer())) {
                        Stats.learned();
                     }

                     Learner.PENDING.remove(p);
                     this.flash("Добавлено в базу", -13315175);
                  } catch (IOException e) {
                     this.flash("Ошибка: " + e.getMessage(), -298619);
                  }
               });
               bx += 64;
            }

            this.button(g, noQuestion ? "Указать вопрос" : "Изменить", bx, ly + 3, 90, 14, mx, my, noQuestion, () -> {
               this.teachFrom(p.question(), p.answer());
               Learner.PENDING.remove(p);
               this.flash(noQuestion ? "Впишите вопрос или кликните строку во вкладке «Чат»" : "Поправьте и добавьте", -13315175);
            });
            this.button(g, "Отклонить", bx + 94, ly + 3, 66, 14, mx, my, false, () -> Learner.PENDING.remove(p));
            y += h + 4;
         }
      }

      return y;
   }

   private void addToBase() {
      String q = this.teachQText.trim();
      String a = this.teachAText.trim();
      if (!q.isEmpty() && !a.isEmpty()) {
         try {
            if (this.editingQuestion != null && !this.editingQuestion.equals(q)) {
               Knowledge.delete(this.editingQuestion);
            }

            if (Knowledge.set(q, a)) {
               Stats.learned();
            }

            this.editingQuestion = null;
            this.teachQ.setValue("");
            this.teachA.setValue("");
            this.flash("Добавлено в базу знаний", -13315175);
         } catch (IOException ex) {
            this.flash("Не удалось записать файл базы", -298619);
         }
      } else {
         this.flash("Заполните и вопрос, и ответ", -298619);
      }
   }

   private int drawBase(UiCanvas g, int y, int mx, int my) {
      String[] views = new String[]{"Записи", "Проверка", "Вики"};
      int w = (this.vw - 8) / 3;

      for (int i = 0; i < 3; i++) {
         int n = i;
         this.button(g, views[i], this.vx + i * (w + 4), y, w, 15, mx, my, this.baseView == i, () -> this.baseView = n);
      }

      y += 21;
      if (this.baseView == 1) {
         return this.drawCheck(g, y, mx, my);
      } else {
         return this.baseView == 2 ? this.drawWiki(g, y, mx, my) : this.drawRecords(g, y, mx, my);
      }
   }

   private int drawCheck(UiCanvas g, int y, int mx, int my) {
      this.button(g, "Проверить базу", this.vx, y, 110, 15, mx, my, true, () -> this.issues = BaseCheck.run());
      y += 21;
      if (this.issues == null) {
         return this.paragraph(
            g, "Ищет повторы вопросов, противоречащие ответы и ответы длиннее лимита " + Config.get().max_answer_chars + " символов.", y, -6642248
         );
      }

      if (this.issues.isEmpty()) {
         return this.paragraph(g, "Проблем не найдено.", y, -13315175);
      }

      y = this.paragraph(g, "Найдено: " + this.issues.size(), y, -278748) + 2;

      for (BaseCheck.Issue issue : new ArrayList<>(this.issues)) {
         List<String> q = this.wrap(issue.q(), this.vw - 16, Integer.MAX_VALUE);
         List<String> d = this.wrap(issue.describe(), this.vw - 16, Integer.MAX_VALUE);
         int h = (q.size() + d.size()) * 10 + 30;
         rounded(g, this.vx, y, this.vw, h, -15065302);
         int ly = y + 6;

         for (String line : q) {
            this.text(g, line, this.vx + 8, ly, accentText());
            ly += 10;
         }

         for (String line : d) {
            this.text(g, line, this.vx + 8, ly, -6642248);
            ly += 10;
         }

         int bx = this.vx + 8;
         this.button(g, "Править", bx, ly + 4, 52, 14, mx, my, false, () -> {
            this.teachFrom(issue.q(), issue.a());
            this.editingQuestion = issue.q();
         });
         bx += 56;
         if (issue.type() == BaseCheck.Type.TOO_LONG) {
            this.button(g, "Сократить ИИ", bx, ly + 4, 76, 14, mx, my, true, () -> {
               BaseCheck.shorten(issue.q(), issue.a());
               this.flash("Сокращаю, результат придёт в «Обучение»", -13315175);
            });
         } else if (issue.type() == BaseCheck.Type.DUPLICATE) {
            this.button(g, "Оставить второй", bx, ly + 4, 86, 14, mx, my, true, () -> {
               try {
                  Knowledge.set(issue.q(), issue.otherA());
                  this.issues = BaseCheck.run();
                  this.flash("Остался один вариант", -13315175);
               } catch (IOException e) {
                  this.flash("Ошибка: " + e.getMessage(), -298619);
               }
            });
         } else {
            this.button(g, "Править второй", bx, ly + 4, 84, 14, mx, my, false, () -> {
               this.teachFrom(issue.otherQ(), issue.otherA());
               this.editingQuestion = issue.otherQ();
            });
         }

         y += h + 4;
      }

      return y;
   }

   private int drawWiki(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      y = this.paragraph(g, "Работа идёт по вашим вопросам, а не по страницам наугад. Всё попадает в «Обучение» на подтверждение.", y, -6642248) + 3;
      int half = (this.vw - 4) / 2;
      if (Wiki.running) {
         this.button(g, "Остановить", this.vx, y, this.vw, 15, mx, my, false, Wiki::cancel);
      } else {
         this.button(g, "Ответы на вопросы без ответа", this.vx, y, half, 15, mx, my, true, () -> {
            Config.save();
            Wiki.start(Wiki.Mode.GAPS);
         });
         this.button(g, "Проверить 60 записей базы", this.vx + half + 4, y, half, 15, mx, my, false, () -> {
            Config.save();
            Wiki.start(Wiki.Mode.BASE);
         });
      }

      y += 21;
      y = this.paragraph(g, "Состояние: " + Wiki.status, y, Wiki.running ? -278748 : -6642248) + 4;
      y = this.paragraph(
            g,
            "Слева мод ищет в вики ответы на вопросы игроков, которых нет в базе. Справа сверяет записи базы с вики, следующий запуск продолжит с того же места (сейчас с записи "
               + cfg.wiki_cursor
               + ").",
            y,
            -10194810
         )
         + 4;
      return this.paragraph(g, "Страниц в списке: " + cfg.wiki_urls.size() + ". Список меняется в config.json (wiki_urls).", y, -10194810);
   }

   private int drawRecords(UiCanvas g, int y, int mx, int my) {
      y = this.field(g, "Поиск", this.search, y);
      List<String[]> all = Knowledge.pairs();
      String needle = this.searchText.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
      List<String[]> found = all.stream()
         .filter(px -> needle.isEmpty() || (px[0] + " " + px[1]).toLowerCase(Locale.ROOT).replace('ё', 'е').contains(needle))
         .toList();
      this.text(g, "Найдено " + found.size() + " из " + all.size(), this.vx, y + 3, -6642248);
      this.button(g, "Отменить правку", this.vx + this.vw - 100, y, 100, 14, mx, my, false, () -> {
         try {
            this.flash(Knowledge.undo() ? "Последняя правка отменена" : "Отменять нечего", -13315175);
         } catch (IOException e) {
            this.flash("Ошибка: " + e.getMessage(), -298619);
         }
      });
      y += 20;

      for (String[] p : found.subList(0, Math.min(40, found.size()))) {
         List<String> q = this.wrap(p[0], this.vw - 16, Integer.MAX_VALUE);
         List<String> a = this.wrap(p[1], this.vw - 16, Integer.MAX_VALUE);
         int h = (q.size() + a.size()) * 10 + 30;
         rounded(g, this.vx, y, this.vw, h, over(mx, my, this.vx, y, this.vw, h) ? -14472648 : -15065302);
         int ly = y + 6;

         for (String line : q) {
            this.text(g, line, this.vx + 8, ly, accentText());
            ly += 10;
         }

         for (String line : a) {
            this.text(g, line, this.vx + 8, ly, -920071);
            ly += 10;
         }

         this.button(g, "Изменить", this.vx + 8, ly + 4, 60, 14, mx, my, false, () -> {
            this.teachFrom(p[0], p[1]);
            this.editingQuestion = p[0];
         });
         boolean sure = p[0].equals(this.confirmPair);
         this.button(g, sure ? "Точно удалить?" : "Удалить", this.vx + 72, ly + 4, sure ? 92 : 56, 14, mx, my, sure, () -> {
            if (!sure) {
               this.confirmPair = p[0];
            } else {
               try {
                  Knowledge.delete(p[0]);
                  this.flash("Удалено", -13315175);
               } catch (IOException e) {
                  this.flash("Ошибка: " + e.getMessage(), -298619);
               }

               this.confirmPair = null;
            }
         });
         y += h + 4;
      }

      if (found.size() > 40) {
         y = this.paragraph(g, "Показаны первые 40. Уточните поиск.", y, -10194810);
      }

      return y;
   }

   private int drawAis(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      y = this.paragraph(g, "Добавить:", y, -6642248);
      int third = (this.vw - 8) / 3;

      for (int i = 0; i < PRESETS.length; i++) {
         String[] pr = PRESETS[i];
         this.button(g, "+ " + pr[0], this.vx + i % 3 * (third + 4), y + i / 3 * 18, third, 15, mx, my, false, () -> {
            Config.Provider px = new Config.Provider(pr[0], "", pr[1], pr[2], pr[3]);
            cfg.providers.add(px);
            this.edit(px);
            this.flash("Добавлено. Вставьте ключ и нажмите «Проверить».", -13315175);
         });
      }

      y += 42;
      if (cfg.providers.isEmpty()) {
         return this.paragraph(g, "Пока нет ни одной нейросети.", y, -278748);
      }

      for (int i = 0; i < cfg.providers.size(); i++) {
         Config.Provider p = (Config.Provider)cfg.providers.get(i);
         int index = i;
         long cooldownSec = AiClient.cooldownRemainingSec(p.id);
         String result = (String)this.testResults.getOrDefault(p.id, "");
         List<String> lines = result.isEmpty() ? List.of() : this.wrap(result, this.vw - 16, Integer.MAX_VALUE);
         int cooldownH = cooldownSec > 0L ? 11 : 0;
         int h = 46 + cooldownH + lines.size() * 10;
         rounded(g, this.vx, y, this.vw, h, p == editing ? selected() : -15065302);
         g.fill(this.vx, y + 4, this.vx + 2, y + h - 4, !p.on ? -10194810 : (cooldownSec > 0L ? -278748 : (p.key.isBlank() ? -278748 : -13315175)));
         this.text(g, g.plainSubstrByWidth(i + 1 + ". " + p.name, this.vw - 56), this.vx + 8, y + 6, p.on ? -920071 : -6642248);
         this.text(g, g.plainSubstrByWidth((p.key.isBlank() ? "нет ключа" : p.model) + "  ·  " + roleName(p.role), this.vw - 56), this.vx + 8, y + 17, -6642248);
         this.switchAt(g, "ai" + p.id, p.on, this.vx + this.vw - 30, y + 8);
         this.clickable(this.vx + this.vw - 34, y + 4, 30, 18, () -> p.on = !p.on);
         int ly = y + 29;
         if (cooldownSec > 0L) {
            this.text(g, "Пауза после HTTP 429: ещё " + cooldownSec + " с", this.vx + 8, ly, -278748);
            ly += 11;
         }

         for (String line : lines) {
            this.text(g, line, this.vx + 8, ly, result.startsWith("Работает") ? -13315175 : (result.startsWith("Проверяю") ? -6642248 : -298619));
            ly += 10;
         }

         int by = y + h - 17;
         this.button(g, p == editing ? "Свернуть" : "Настроить", this.vx + 8, by, 62, 14, mx, my, p == editing, () -> this.edit(p == editing ? null : p));
         this.button(g, "Проверить", this.vx + 73, by, 62, 14, mx, my, false, () -> this.test(p));
         this.button(g, "▲", this.vx + 138, by, 14, 14, mx, my, false, () -> this.move(index, -1));
         this.button(g, "▼", this.vx + 155, by, 14, 14, mx, my, false, () -> this.move(index, 1));
         boolean sure = p == this.confirmDelete;
         this.button(g, sure ? "Точно?" : "Удалить", this.vx + 172, by, 50, 14, mx, my, sure, () -> {
            if (!sure) {
               this.confirmDelete = p;
            } else {
               if (editing == p) {
                  this.edit(null);
               }

               cfg.providers.remove(p);
               this.confirmDelete = null;
            }
         });
         y += h + 4;
         if (p == editing) {
            y = this.field(g, "Название", this.aiName, y);
            y = this.field(g, "API-ключ", this.aiKey, y);
            y = this.field(g, "Адрес API", this.aiBase, y);
            y = this.field(g, "Модель", this.aiModel, y);
            y = this.field(g, "reasoning_effort (если не уверены - пусто)", this.aiEffort, y);
            this.button(
               g, "Роль: " + roleName(p.role) + " (нажмите, чтобы сменить)", this.vx, y - 4, this.vw, 15, mx, my, p.role != 0, () -> p.role = (p.role + 1) % 3
            );
            y += 18;
         }
      }

      return this.paragraph(g, "Ключи лежат в config/aihelper/config.json - никому не показывайте.", y + 4, -10194810);
   }

   private static String roleName(int role) {
      return role == 1 ? "только фильтр" : (role == 2 ? "ответы и фильтр" : "ответы");
   }

   private void move(int index, int delta) {
      List<Config.Provider> list = Config.get().providers;
      int to = index + delta;
      if (to >= 0 && to < list.size()) {
         Collections.swap(list, index, to);
      }
   }

   private void test(Config.Provider p) {
      if (!p.key.isBlank() && p.on) {
         Config.save();
         this.testResults.put(p.id, "Проверяю...");
         long start = System.currentTimeMillis();
         AiClient.test(p.id, "Отвечай одним коротким словом.", "Скажи: работает")
            .whenComplete(
               (raw, err) -> Minecraft.getInstance()
                  .execute(
                     () -> {
                        Throwable t = err != null && err.getCause() != null ? err.getCause() : err;
                        this.testResults
                           .put(p.id, err != null ? "Ошибка: " + t.getMessage() : "Работает, ответ за " + (System.currentTimeMillis() - start) / 1000.0 + " с");
                     }
                  )
            );
      } else {
         this.testResults.put(p.id, !p.on ? "Сначала включите эту нейросеть" : "Сначала вставьте ключ");
      }
   }

   private int drawReview(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      y = this.paragraph(
            g,
            "Выберите, какой ответ оставить. Варианты приходят из базы, из импортов (DeepSeek, GPT и другие) и от ИИ. Ничего не пишется в базу, пока вы не нажмёте «Применить».",
            y,
            -6642248
         )
         + 3;
      y = this.field(g, "Название источника для следующего импорта (например DeepSeek или GPT)", this.reviewSource, y);
      int half = (this.vw - 4) / 2;
      this.button(g, "+ Из буфера", this.vx, y - 4, half, 15, mx, my, true, () -> this.addFromReview(true));
      this.button(g, "+ Из import.txt", this.vx + half + 4, y - 4, half, 15, mx, my, false, () -> this.addFromReview(false));
      y += 18;
      int third = (this.vw - 8) / 3;
      this.button(g, "Вся база (" + Knowledge.entries() + ")", this.vx, y - 4, third, 15, mx, my, false, () -> {
         int n = Review.loadBase();
         this.flash(n == 0 ? "Вся база уже в окне" : "Загружено вопросов: " + n, n == 0 ? -278748 : -13315175);
      });
      this.button(g, "Ответы ИИ из чата", this.vx + third + 4, y - 4, third, 15, mx, my, false, () -> {
         int n = Review.addAiAnswers();
         this.flash(n == 0 ? "Новых ответов ИИ нет" : "Добавлено ответов ИИ: " + n, n == 0 ? -278748 : -13315175);
      });
      this.button(g, "Предложения (" + Learner.PENDING.size() + ")", this.vx + 2 * (third + 4), y - 4, third, 15, mx, my, false, () -> {
         int n = Review.addProposals();
         this.flash(n == 0 ? "Предложений с вопросом нет" : "Перенесено из «Обучения»: " + n, n == 0 ? -278748 : -13315175);
      });
      y += 18;
      int selected = Review.selectedCount();
      this.button(g, "Применить выбранные (" + selected + ")", this.vx, y, half, 15, mx, my, selected > 0, () -> {
         try {
            int n = Review.apply();
            this.flash(n == 0 ? "В базе уже так же" : "Записано в базу: " + n + ". «Отменить правку» вернёт всё.", n == 0 ? -278748 : -13315175);
         } catch (IOException e) {
            this.flash("Ошибка: " + e.getMessage(), -298619);
         }
      });
      this.button(g, this.confirmClearReview ? "Точно очистить?" : "Очистить окно", this.vx + half + 4, y, half, 15, mx, my, this.confirmClearReview, () -> {
         if (this.confirmClearReview) {
            Review.clear();
            this.reviewEditing = null;
         }

         this.confirmClearReview = !this.confirmClearReview;
      });
      y += 21;
      String[] chips = new String[]{"Все", "Есть выбор", "Новые вопросы"};
      int[] chipW = new int[]{38, 74, 88};
      int cx = this.vx;

      for (int c = 0; c < 3; c++) {
         int n = c;
         this.button(g, chips[c], cx, y, chipW[c], 14, mx, my, this.reviewFilter == c, () -> {
            this.reviewFilter = n;
            this.reviewLimit = 30;
         });
         cx += chipW[c] + 3;
      }

      y += 20;
      y = this.field(g, "Поиск", this.reviewSearch, y);
      if (Review.ITEMS.isEmpty()) {
         return this.paragraph(
            g,
            "Окно пустое. «Вся база» кладёт сюда все текущие ответы, чтобы к любому вопросу можно было добавить варианты. Или нажмите «+ Из буфера» с ответами нейросети в формате «В: / О:». Один вопрос можно прислать несколько раз с разными «О:», все ответы станут вариантами.",
            y,
            -278748
         );
      }

      String needle = Knowledge.normalize(this.reviewSearchText);
      List<Review.Item> shown = new ArrayList();
      Iterator var14 = Review.ITEMS.iterator();

      while (true) {
         Review.Item item;
         while (true) {
            if (!var14.hasNext()) {
               y = this.paragraph(
                     g,
                     "Показано " + Math.min(this.reviewLimit, shown.size()) + " из " + shown.size() + " (всего в окне " + Review.ITEMS.size() + ")",
                     y,
                     -6642248
                  )
                  + 2;

               for (Review.Item itemx : shown.subList(0, Math.min(this.reviewLimit, shown.size()))) {
                  y = this.drawReviewItem(g, itemx, y, mx, my, cfg.max_answer_chars) + 5;
               }

               if (shown.size() > this.reviewLimit) {
                  this.button(g, "Показать ещё 30", this.vx, y, 110, 15, mx, my, false, () -> this.reviewLimit += 30);
                  y += 20;
               }

               return y;
            }

            item = (Review.Item)var14.next();
            boolean hasBase = ((Review.Variant)item.variants.get(0)).base();
            if ((this.reviewFilter != 1 || item.variants.size() >= 2) && (this.reviewFilter != 2 || !hasBase)) {
               if (needle.isEmpty()) {
                  break;
               }

               StringBuilder all = new StringBuilder(item.question);

               for (Review.Variant v : item.variants) {
                  all.append(' ').append(v.text());
               }

               if (Knowledge.normalize(all.toString()).contains(needle)) {
                  break;
               }
            }
         }

         shown.add(item);
      }
   }

   private int drawReviewItem(UiCanvas g, Review.Item item, int y, int mx, int my, int max) {
      int inner = this.vw - 16;
      List<String> qLines = this.wrap(item.question, inner, Integer.MAX_VALUE);
      List<List<String>> lines = new ArrayList();
      int h = 8 + qLines.size() * 10 + 4;

      for (Review.Variant v : item.variants) {
         List<String> l = this.wrap(v.text(), inner - 18, Integer.MAX_VALUE);
         lines.add(l);
         h += 12 + l.size() * 10 + 6;
      }

      boolean editing = item == this.reviewEditing;
      h += 20 + (editing ? 25 : 0);
      rounded(g, this.vx, y, this.vw, h, -15065302);
      int ly = y + 6;

      for (String line : qLines) {
         this.text(g, line, this.vx + 8, ly, accentText());
         ly += 10;
      }

      ly += 4;

      for (int k = 0; k < item.variants.size(); k++) {
         Review.Variant v = (Review.Variant)item.variants.get(k);
         List<String> l = (List<String>)lines.get(k);
         int rowH = 12 + l.size() * 10 + 4;
         boolean on = item.selected == k;
         boolean hover = over(mx, my, this.vx + 4, ly, this.vw - 8, rowH);
         rounded(g, this.vx + 4, ly, this.vw - 8, rowH, on ? selected() : (hover ? -14472648 : -16052717));
         rounded(g, this.vx + 9, ly + 4, 8, 8, on ? accent() : -13946302);
         if (on) {
            rounded(g, this.vx + 11, ly + 6, 4, 4, -1);
         }

         String len = v.text().length() + " симв.";
         this.text(g, g.plainSubstrByWidth(v.source(), inner - 70), this.vx + 22, ly + 4, v.base() ? -6642248 : accentText());
         this.text(g, len, this.vx + this.vw - 12 - g.width(len), ly + 4, v.text().length() > max ? -298619 : -10194810);
         int ty = ly + 14;

         for (String line : l) {
            this.text(g, line, this.vx + 22, ty, -920071);
            ty += 10;
         }

         int idx = k;
         this.clickable(this.vx + 4, ly, this.vw - 8, rowH, () -> item.selected = idx);
         ly += rowH + 2;
      }

      if (editing) {
         rounded(g, this.vx + 8, ly, inner, 18, this.reviewEdit.isFocused() ? accent() : -13946302);
         rounded(g, this.vx + 9, ly + 1, inner - 2, 16, -16052717);
         this.reviewEdit.setX(this.vx + 14);
         this.reviewEdit.setY(ly + 5);
         this.reviewEdit.setWidth(inner - 12);
         this.reviewEdit.setVisible(ly + 18 > this.vy && ly < this.vy + this.vh);
         this.clickable(this.vx + 8, ly, inner, 18, () -> this.setFocused(this.reviewEdit));
         ly += 25;
      }

      int bx = this.vx + 8;
      if (editing) {
         int saveW = btnW(g, "Сохранить вариант", 88);
         this.button(g, "Сохранить вариант", bx, ly + 2, saveW, 14, mx, my, true, () -> {
            Review.addCustom(item, this.reviewEdit.getValue());
            this.reviewEditing = null;
         });
         this.button(g, "Отмена", bx + saveW + 4, ly + 2, btnW(g, "Отмена", 48), 14, mx, my, false, () -> this.reviewEditing = null);
      } else {
         this.button(g, "Изменить", bx, ly + 2, 50, 14, mx, my, false, () -> {
            this.reviewEditing = item;
            Review.Variant c = item.chosen() != null ? item.chosen() : (Review.Variant)item.variants.get(0);
            this.reviewEdit.setValue(c.text());
         });
         bx += 54;
         if (item.generating) {
            this.text(g, "ИИ пишет...", bx, ly + 5, -6642248);
         } else {
            this.button(g, "Короче", bx, ly + 2, 40, 14, mx, my, false, () -> this.generateVariant(item, "short"));
            this.button(g, "Подробнее", bx + 43, ly + 2, 56, 14, mx, my, false, () -> this.generateVariant(item, "long"));
            this.button(g, "Иначе", bx + 102, ly + 2, 38, 14, mx, my, false, () -> this.generateVariant(item, "other"));
            bx += 144;
         }

         boolean skip = item.selected < 0;
         this.button(g, skip ? "Пропущено" : "Пропустить", bx, ly + 2, 62, 14, mx, my, skip, () -> item.selected = skip ? 0 : -1);
      }

      return y + h;
   }

   private void generateVariant(Review.Item item, String style) {
      Review.generate(item, style, msg -> this.flash(msg, msg.startsWith("Ошибка") ? -298619 : -13315175));
   }

   private void addFromReview(boolean clipboard) {
      String name = this.reviewSource.getValue().isBlank() ? "Импорт " + Review.nextImportNumber() : this.reviewSource.getValue().trim();

      try {
         int n = clipboard ? QuestionsIO.reviewClipboard(name) : QuestionsIO.reviewFile(name);
         if (n < 0) {
            this.flash("Нет файла import.txt в config/aihelper", -278748);
         } else if (n == 0) {
            this.flash("Новых вариантов нет: нет пар «В: / О:» или в базе уже так же", -278748);
         } else {
            this.flash("Добавлено вопросов: " + n + " (источник «" + name + "»)", -13315175);
            this.reviewSource.setValue("");
         }
      } catch (Exception e) {
         this.flash("Ошибка: " + e.getMessage(), -298619);
      }
   }


   private int drawAutoSend(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      int total = cfg.autosend_messages.size();
      int active = AutoSender.activeCount();
      int third = (this.vw - 8) / 3;
      String[] kn = new String[]{"Включено", "Общий КД", "Отправлено"};
      String[] kv = new String[]{active + " / " + total, AutoSender.formatDuration(cfg.autosend_interval_sec), Integer.toString(AutoSender.sentCount())};
      int[] kc = new int[]{active > 0 ? -13315175 : -6642248, accentText(), -920071};

      for (int i = 0; i < 3; i++) {
         int x = this.vx + i * (third + 4);
         rounded(g, x, y, third, 30, -15065302);
         this.text(g, kv[i], x + 7, y + 6, kc[i]);
         this.text(g, g.plainSubstrByWidth(kn[i], third - 10), x + 7, y + 18, -6642248);
      }

      y += 35;
      String status = AutoSender.statusLine();
      String last = AutoSender.lastSentText();
      int statusH = last.isEmpty() ? 38 : 49;
      rounded(g, this.vx, y, this.vw, statusH, -15065302);
      g.fill(this.vx, y + 4, this.vx + 2, y + statusH - 4, cfg.autosend_enabled ? -13315175 : -12892837);
      this.text(
         g,
         g.plainSubstrByWidth((cfg.autosend_enabled ? "● " : "○ ") + "Статус: " + status, this.vw - 16),
         this.vx + 8,
         y + 6,
         cfg.autosend_enabled ? -13315175 : -6642248
      );
      if (!last.isEmpty()) {
         this.text(g, g.plainSubstrByWidth("Последнее: " + last, this.vw - 16), this.vx + 8, y + 17, -10194810);
      }

      int btnY = y + (last.isEmpty() ? 19 : 30);
      String toggleLabel = cfg.autosend_enabled ? "Выключить" : "Включить";
      int toggleW = btnW(g, toggleLabel, 72);
      this.button(g, toggleLabel, this.vx + 8, btnY, toggleW, 14, mx, my, !cfg.autosend_enabled, () -> {
         cfg.autosend_enabled = !cfg.autosend_enabled;
         if (cfg.autosend_enabled) {
            this.autoGlobalCdBox.setValue(String.valueOf(cfg.autosend_interval_sec));
            AutoSender.resetTimers();
            this.flash(active == 0 ? "Включено — добавьте или включите сообщение" : "Автоотправка включена", -13315175);
         } else {
            this.flash("Автоотправка выключена", -278748);
         }

         Config.save();
      });
      int sendNowW = btnW(g, "Отправить сейчас", 104);
      this.button(g, "Отправить сейчас", this.vx + 8 + toggleW + 4, btnY, sendNowW, 14, mx, my, false, () -> {
         if (AutoSender.sendNextNow()) {
            this.flash("Сообщение отправлено", -13315175);
         } else {
            this.flash("Нет включённых сообщений или нет подключения", -278748);
         }
      });
      y += statusH + 5;
      int modeX = this.vx + 8;
      int modeY = y + 45;
      int wSeq = btnW(g, "По очереди", 66);
      int wRnd = btnW(g, "Случайно", 58);
      int wInd = btnW(g, "Свой КД", 54);
      String pauseLabel = "Только с ботом";
      int wPause = btnW(g, pauseLabel, 84);
      boolean wrapPause = modeX + wSeq + 3 + wRnd + 3 + wInd + 6 + wPause > this.vx + this.vw - 6;
      int modeCardH = wrapPause ? 84 : 66;
      rounded(g, this.vx, y, this.vw, modeCardH, -15065302);
      this.text(g, "Общий КД (сек, 5–86400):", this.vx + 8, y + 7, -6642248);
      int cdInputX = this.vx + this.vw - 126;
      int cdInputW = 54;
      rounded(g, cdInputX, y + 4, cdInputW, 16, this.autoGlobalCdBox.isFocused() ? accent() : -13946302);
      rounded(g, cdInputX + 1, y + 5, cdInputW - 2, 14, -16052717);
      this.autoGlobalCdBox.setX(cdInputX + 4);
      this.autoGlobalCdBox.setY(y + 8);
      this.autoGlobalCdBox.setWidth(cdInputW - 8);
      this.autoGlobalCdBox.setVisible(y + 20 > this.vy && y < this.vy + this.vh);
      this.clickable(cdInputX, y + 4, cdInputW, 16, () -> this.setFocused(this.autoGlobalCdBox));
      int applyW = btnW(g, "Задать", 58);
      this.button(g, "Задать", this.vx + this.vw - applyW - 6, y + 5, applyW, 14, mx, my, true, this::saveAutoGlobalCd);
      int[] presetSec = new int[]{30, 60, 180, 300, 600, 900};
      String[] presetLabel = new String[]{"30с", "1м", "3м", "5м", "10м", "15м"};
      int px = this.vx + 8;

      for (int i = 0; i < presetSec.length; i++) {
         int sec = presetSec[i];
         int pwBtn = btnW(g, presetLabel[i], 28);
         this.button(g, presetLabel[i], px, y + 25, pwBtn, 14, mx, my, cfg.autosend_interval_sec == sec, () -> {
            cfg.autosend_interval_sec = sec;
            this.autoGlobalCdBox.setValue(String.valueOf(sec));
            AutoSender.resetTimers();
            Config.save();
            this.flash("Общий КД: " + AutoSender.formatDuration(sec), -13315175);
         });
         px += pwBtn + 3;
      }

      this.button(g, "По очереди", modeX, modeY, wSeq, 14, mx, my, !cfg.autosend_per_message && !cfg.autosend_random, () -> {
         cfg.autosend_per_message = false;
         cfg.autosend_random = false;
         AutoSender.resetTimers();
         Config.save();
      });
      modeX += wSeq + 3;
      this.button(g, "Случайно", modeX, modeY, wRnd, 14, mx, my, !cfg.autosend_per_message && cfg.autosend_random, () -> {
         cfg.autosend_per_message = false;
         cfg.autosend_random = true;
         AutoSender.resetTimers();
         Config.save();
      });
      modeX += wRnd + 3;
      this.button(g, "Свой КД", modeX, modeY, wInd, 14, mx, my, cfg.autosend_per_message, () -> {
         cfg.autosend_per_message = true;
         AutoSender.resetTimers();
         Config.save();
      });
      int pauseX = wrapPause ? this.vx + 8 : modeX + wInd + 6;
      int pauseY = wrapPause ? modeY + 19 : modeY;
      this.button(g, pauseLabel, pauseX, pauseY, wPause, 14, mx, my, cfg.autosend_require_bot, () -> {
         cfg.autosend_require_bot = !cfg.autosend_require_bot;
         Config.save();
      });
      y += modeCardH + 5;
      boolean editingOne = this.editingAutoMsg != null && cfg.autosend_messages.contains(this.editingAutoMsg);
      if (!editingOne) {
         this.editingAutoMsg = null;
      }

      this.text(g, editingOne ? "Редактирование сообщения:" : "Добавить сообщение (или /команду):", this.vx, y, editingOne ? accentText() : -6642248);
      y += 11;
      rounded(g, this.vx, y, this.vw, 18, this.autoMsgBox.isFocused() ? accent() : -13946302);
      rounded(g, this.vx + 1, y + 1, this.vw - 2, 16, -16052717);
      this.autoMsgBox.setX(this.vx + 6);
      this.autoMsgBox.setY(y + 5);
      this.autoMsgBox.setWidth(this.vw - 12);
      this.autoMsgBox.setVisible(y + 18 > this.vy && y < this.vy + this.vh);
      this.clickable(this.vx, y, this.vw, 18, () -> this.setFocused(this.autoMsgBox));
      y += 22;
      this.text(g, "Свой КД (сек, 0 = общий):", this.vx, y + 4, -10194810);
      int ownCdX = this.vx + 132;
      int ownCdW = 48;
      rounded(g, ownCdX, y, ownCdW, 16, this.autoCdBox.isFocused() ? accent() : -13946302);
      rounded(g, ownCdX + 1, y + 1, ownCdW - 2, 14, -16052717);
      this.autoCdBox.setX(ownCdX + 4);
      this.autoCdBox.setY(y + 4);
      this.autoCdBox.setWidth(ownCdW - 8);
      this.autoCdBox.setVisible(y + 16 > this.vy && y < this.vy + this.vh);
      this.clickable(ownCdX, y, ownCdW, 16, () -> this.setFocused(this.autoCdBox));
      int actX = ownCdX + ownCdW + 6;
      String saveLabel = editingOne ? "Сохранить" : "Добавить";
      int saveBtnW = btnW(g, saveLabel, 66);
      this.button(g, saveLabel, actX, y + 1, saveBtnW, 14, mx, my, true, this::submitAutoMsg);
      if (editingOne) {
         this.button(g, "Отмена", actX + saveBtnW + 4, y + 1, btnW(g, "Отмена", 50), 14, mx, my, false, () -> {
            this.editingAutoMsg = null;
            this.autoMsgBox.setValue("");
            this.autoCdBox.setValue("0");
         });
      }

      y += 22;
      this.text(g, "Список сообщений (" + total + "):", this.vx, y, -6642248);
      y += 12;
      if (total == 0) {
         return this.paragraph(g, "Пока пусто. Введите любое сообщение (например: !Идёт набор или /spawn), выберите КД и нажмите «Добавить».", y, -10194810)
            + 4;
      }

      for (int i = 0; i < cfg.autosend_messages.size(); i++) {
         Config.AutoMessage m = (Config.AutoMessage)cfg.autosend_messages.get(i);
         int index = i;
         String cleanText = AutoSender.clean(m.text);
         boolean isCmd = cleanText.startsWith("/");
         boolean isEditing = m == this.editingAutoMsg;
         List<String> lines = this.wrap(m.text, this.vw - 16, 4);
         int cardH = 17 + lines.size() * 10 + 4 + 14 + 6;
         rounded(g, this.vx, y, this.vw, cardH, -15065302);
         g.fill(this.vx, y + 4, this.vx + 2, y + cardH - 4, isEditing ? accent() : (m.on ? -13315175 : -13946302));
         String kind = isCmd ? "[команда]" : "[чат]";
         String cdInfo = m.cooldown_sec >= 5
            ? "свой КД " + AutoSender.formatDuration(m.cooldown_sec)
            : "общий " + AutoSender.formatDuration(cfg.autosend_interval_sec);
         long rem = AutoSender.nextInSec(m);
         if (rem >= 0L) {
            cdInfo = cdInfo + " · через " + AutoSender.formatDuration(rem);
         }

         this.text(g, kind + "  " + cdInfo, this.vx + 8, y + 5, isCmd ? accentText() : -10194810);
         String stateTag = m.on ? "вкл" : "выкл";
         this.text(g, stateTag, this.vx + this.vw - 10 - g.width(stateTag), y + 5, m.on ? -13315175 : -6642248);
         int ly = y + 16;

         for (String line : lines) {
            this.text(g, line, this.vx + 8, ly, m.on ? -920071 : -6642248);
            ly += 10;
         }

         ly += 3;
         int bx = this.vx + 8;
         String onBtn = m.on ? "Выкл" : "Вкл";
         int wOn = btnW(g, onBtn, 36);
         this.button(g, onBtn, bx, ly, wOn, 14, mx, my, !m.on, () -> {
            m.on = !m.on;
            AutoSender.resetTimers();
            Config.save();
         });
         bx += wOn + 3;
         int wSend = btnW(g, "Отпр.", 42);
         this.button(g, "Отпр.", bx, ly, wSend, 14, mx, my, false, () -> {
            if (AutoSender.sendNow(m)) {
               this.flash("Отправлено", -13315175);
            } else {
               this.flash("Нет подключения к серверу", -278748);
            }
         });
         bx += wSend + 3;
         int wEd = btnW(g, "Изм.", 38);
         this.button(g, "Изм.", bx, ly, wEd, 14, mx, my, isEditing, () -> {
            this.editingAutoMsg = m;
            this.autoMsgBox.setValue(m.text);
            this.autoCdBox.setValue(String.valueOf(m.cooldown_sec));
            this.setFocused(this.autoMsgBox);
         });
         bx += wEd + 3;
         this.button(g, "▲", bx, ly, 15, 14, mx, my, false, () -> {
            if (index > 0) {
               cfg.autosend_messages.set(index, (Config.AutoMessage)cfg.autosend_messages.get(index - 1));
               cfg.autosend_messages.set(index - 1, m);
               Config.save();
            }
         });
         bx += 18;
         this.button(g, "▼", bx, ly, 15, 14, mx, my, false, () -> {
            if (index < cfg.autosend_messages.size() - 1) {
               cfg.autosend_messages.set(index, (Config.AutoMessage)cfg.autosend_messages.get(index + 1));
               cfg.autosend_messages.set(index + 1, m);
               Config.save();
            }
         });
         bx += 18;
         boolean sure = this.confirmDeleteAutoMsg == m;
         String delLabel = sure ? "Точно?" : "Удалить";
         int wDel = btnW(g, delLabel, 50);
         this.button(g, delLabel, bx, ly, wDel, 14, mx, my, sure, () -> {
            if (this.confirmDeleteAutoMsg == m) {
               cfg.autosend_messages.remove(m);
               if (this.editingAutoMsg == m) {
                  this.editingAutoMsg = null;
               }

               this.confirmDeleteAutoMsg = null;
               AutoSender.resetTimers();
               Config.save();
               this.flash("Удалено", -278748);
            } else {
               this.confirmDeleteAutoMsg = m;
            }
         });
         y += cardH + 4;
      }

      return this.paragraph(
            g, "Подсказка: в режиме «Свой КД» у каждого сообщения работает его отдельный таймер (если указан > 0, иначе общий).", y + 2, -10194810
         )
         + 4;
   }

   private void saveAutoGlobalCd() {
      int sec = parseCdSec(this.autoGlobalCdBox.getValue(), false);
      if (sec < 5) {
         this.flash("Укажите число от 5 до 86400 секунд", -278748);
      } else {
         Config.get().autosend_interval_sec = sec;
         this.autoGlobalCdBox.setValue(String.valueOf(sec));
         AutoSender.resetTimers();
         Config.save();
         this.flash("Общий КД: " + AutoSender.formatDuration(sec), -13315175);
      }
   }

   private void submitAutoMsg() {
      String raw = AutoSender.clean(this.autoMsgBox.getValue());
      if (raw.isEmpty()) {
         this.flash("Введите текст сообщения", -278748);
      } else {
         int cd = parseCdSec(this.autoCdBox.getValue(), true);
         if (cd < 0) {
            this.flash("КД должен быть 0 или 5–86400 сек", -278748);
         } else {
            Config cfg = Config.get();
            if (this.editingAutoMsg != null && cfg.autosend_messages.contains(this.editingAutoMsg)) {
               this.editingAutoMsg.text = raw;
               this.editingAutoMsg.cooldown_sec = cd;
               this.editingAutoMsg = null;
               this.flash("Сообщение обновлено", -13315175);
            } else {
               cfg.autosend_messages.add(new Config.AutoMessage(raw, cd));
               this.flash("Сообщение добавлено", -13315175);
            }

            this.autoMsgBox.setValue("");
            this.autoCdBox.setValue("0");
            AutoSender.resetTimers();
            Config.save();
         }
      }
   }

   private static int parseCdSec(String s, boolean allowZero) {
      if (s == null) {
         return allowZero ? 0 : -1;
      }

      String t = s.trim();
      if (t.isEmpty()) {
         return allowZero ? 0 : -1;
      }

      try {
         int v = Integer.parseInt(t);
         if (allowZero && v == 0) {
            return 0;
         } else {
            return v >= 5 && v <= 86400 ? v : -1;
         }
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   private int drawFilter(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      Stats.Data d = Stats.get();
      List<Filter.Event> events = Filter.events();
      long totalFlow = Math.max(1L, d.questions + d.filtered);
      long filterPct = Math.round(d.filtered * 100.0 / totalFlow);
      int third = (this.vw - 8) / 3;
      String[] kn = new String[]{"Добавлено фраз", "Отсеяно всего", "Доля отсева"};
      String[] kv = new String[]{Integer.toString(cfg.ignored_phrases.size()), Long.toString(d.filtered), filterPct + "%"};
      int[] kc = new int[]{accentText(), -13315175, -278748};

      for (int i = 0; i < 3; i++) {
         int x = this.vx + i * (third + 4);
         rounded(g, x, y, third, 30, -15065302);
         this.text(g, kv[i], x + 7, y + 6, kc[i]);
         this.text(g, g.plainSubstrByWidth(kn[i], third - 10), x + 7, y + 18, -6642248);
      }

      y += 34;
      rounded(g, this.vx, y, this.vw, 16, -15065302);
      String breakdown = "Фразы: " + d.filteredPhrase + "  ·  ИИ: " + d.filteredAi + "  ·  Реклама: " + d.filteredAd + "  ·  Вручную: " + d.filteredManual;
      this.text(g, g.plainSubstrByWidth(breakdown, this.vw - 14), this.vx + 7, y + 4, -6642248);
      y += 20;
      int addBtnW = 62;
      int addInputW = this.vw - addBtnW - 4;
      rounded(g, this.vx, y, addInputW, 18, this.ignorePhraseBox.isFocused() ? accent() : -13946302);
      rounded(g, this.vx + 1, y + 1, addInputW - 2, 16, -16052717);
      this.ignorePhraseBox.setX(this.vx + 6);
      this.ignorePhraseBox.setY(y + 5);
      this.ignorePhraseBox.setWidth(addInputW - 12);
      this.ignorePhraseBox.setVisible(y + 18 > this.vy && y < this.vy + this.vh);
      this.clickable(this.vx, y, addInputW, 18, () -> this.setFocused(this.ignorePhraseBox));
      this.button(g, "Добавить", this.vx + addInputW + 4, y, addBtnW, 18, mx, my, true, this::addIgnorePhraseFromBox);
      y += 22;
      y = this.toggle(g, "Отсеивать и внутри длинных сообщений", cfg.filter_phrase_contains, y, mx, my, () -> {
         cfg.filter_phrase_contains = !cfg.filter_phrase_contains;
         Config.save();
      });
      String[] chips = new String[]{"Всё", "Правила (" + cfg.ignored_phrases.size() + ")", "Отсеянные (" + events.size() + ")"};
      int cw = (this.vw - 8) / 3;

      for (int c = 0; c < 3; c++) {
         int idx = c;
         this.button(g, chips[c], this.vx + c * (cw + 4), y, cw, 15, mx, my, this.filterViewTab == c, () -> this.filterViewTab = idx);
      }

      y += 20;
      if (this.filterViewTab == 0 || this.filterViewTab == 1) {
         rounded(g, this.vx, y, this.vw, 18, -15065302);
         this.text(g, "Добавленные правила (" + cfg.ignored_phrases.size() + ")", this.vx + 8, y + 5, accentText());
         if (!cfg.ignored_phrases.isEmpty()) {
            this.button(g, "Очистить все", this.vx + this.vw - 76, y + 2, 72, 14, mx, my, false, () -> {
               cfg.ignored_phrases.clear();
               Config.save();
               this.flash("Список фраз очищен", -278748);
            });
         }

         y += 21;
         if (cfg.ignored_phrases.isEmpty()) {
            y = this.paragraph(g, "Пока нет фраз. Добавьте сверху (например: какой некст босс?) или жмите «Это не вопрос» на карточках.", y, -10194810) + 4;
         } else {
            for (int idx = 0; idx < cfg.ignored_phrases.size(); idx++) {
               int removeIdx = idx;
               String phrase = (String)cfg.ignored_phrases.get(idx);
               boolean isRe = Filter.isRegexRule(phrase);
               boolean validRe = !isRe || Filter.isValidRule(phrase);
               int hitsCount = Stats.ruleHits(phrase);
               String hitLabel = hitsCount > 0 ? "×" + hitsCount : "0";
               rounded(g, this.vx, y, this.vw, 17, -15065302);
               int hitW = g.width(hitLabel) + 8;
               this.text(g, g.plainSubstrByWidth(phrase, this.vw - 32 - hitW), this.vx + 7, y + 5, !validRe ? -298619 : (isRe ? accentText() : -920071));
               this.text(g, hitLabel, this.vx + this.vw - 22 - hitW, y + 5, hitsCount > 0 ? -13315175 : -10194810);
               this.button(g, "×", this.vx + this.vw - 18, y + 2, 16, 13, mx, my, false, () -> {
                  ChatListener.removeIgnoredPhrase(removeIdx);
                  this.flash("Фраза удалена из фильтра", -6642248);
               });
               y += 19;
            }

            y += 4;
         }
      }

      if (this.filterViewTab == 0 || this.filterViewTab == 2) {
         rounded(g, this.vx, y, this.vw, 18, -15065302);
         this.text(g, "Отсеянные сообщения (" + events.size() + ")", this.vx + 8, y + 5, accentText());
         if (!events.isEmpty()) {
            this.button(g, "Очистить", this.vx + this.vw - 60, y + 2, 56, 14, mx, my, false, () -> {
               Filter.clearEvents();
               this.flash("Журнал отсеянных очищен", -6642248);
            });
         }

         y += 21;
         if (events.isEmpty()) {
            y = this.paragraph(
                  g,
                  "За эту сессию пока ничего не отсеяно. Здесь появятся все сообщения, остановленные фразами, ИИ-фильтром, анти-рекламой и кнопкой «Это не вопрос».",
                  y,
                  -10194810
               )
               + 4;
         } else {
            DateTimeFormatter tf = DateTimeFormatter.ofPattern("HH:mm:ss");

            for (Filter.Event ev : events) {
               String timeStr = Instant.ofEpochMilli(ev.time()).atZone(ZoneId.systemDefault()).toLocalTime().format(tf);

               int srcColor = switch (ev.source()) {
                  case PHRASE -> accentText();
                  case AI -> -278748;
                  case AD -> -290244;
                  case MANUAL -> -298619;
               };
               List<String> msgLines = this.wrap(ev.text(), this.vw - 16, 4);
               boolean hasRule = ev.source() == Filter.Source.PHRASE && !ev.detail().isBlank();
               int h = 16 + msgLines.size() * 10 + (hasRule ? 10 : 0) + 19 + 4;
               rounded(g, this.vx, y, this.vw, h, -15065302);
               g.fill(this.vx, y + 4, this.vx + 2, y + h - 4, srcColor);
               int ly = y + 5;
               String head = timeStr + "  " + (ev.local() ? "[L] " : "[G] ") + (ev.nick().isEmpty() ? "—" : ev.nick());
               this.text(g, g.plainSubstrByWidth(head, this.vw - 76), this.vx + 8, ly, -6642248);
               String tag = "[" + ev.source().label + "]";
               this.text(g, tag, this.vx + this.vw - 7 - g.width(tag), ly, srcColor);
               ly += 10;

               for (String ml : msgLines) {
                  this.text(g, ml, this.vx + 8, ly, -920071);
                  ly += 10;
               }

               if (hasRule) {
                  this.text(g, g.plainSubstrByWidth("Правило: " + ev.detail(), this.vw - 16), this.vx + 8, ly, -10194810);
                  ly += 10;
               }

               this.button(g, "Это вопрос!", this.vx + 8, ly + 2, 70, 14, mx, my, true, () -> {
                  ChatListener.restoreFilteredQuestion(ev);
                  this.flash("Возвращено в обработку", -13315175);
               });
               if (hasRule) {
                  String matchKey = Filter.ruleKey(ev.detail());
                  this.button(g, "Убрать правило", this.vx + 82, ly + 2, 86, 14, mx, my, false, () -> {
                     for (int ri = 0; ri < cfg.ignored_phrases.size(); ri++) {
                        if (Filter.ruleKey((String)cfg.ignored_phrases.get(ri)).equals(matchKey)) {
                           ChatListener.removeIgnoredPhrase(ri);
                           this.flash("Правило удалено из фильтра", -278748);
                           break;
                        }
                     }
                  });
               }

               y += h + 3;
            }
         }
      }

      return y + 8;
   }

   private void addIgnorePhraseFromBox() {
      String raw = this.ignorePhraseBox.getValue();
      if (raw != null && !raw.isBlank()) {
         int added = 0;
         int skippedDup = 0;
         int invalid = 0;

         for (String line : raw.split("\\r?\\n")) {
            String s = line.strip();
            if (!s.isEmpty()) {
               if (!Filter.isValidRule(s)) {
                  invalid++;
               } else if (ChatListener.ignorePhrase(s)) {
                  added++;
               } else {
                  skippedDup++;
               }
            }
         }

         if (added > 0) {
            this.ignorePhraseBox.setValue("");
            this.flash("Добавлено в фильтр: " + added + (invalid > 0 ? " (ошибок: " + invalid + ")" : ""), -13315175);
         } else if (invalid > 0) {
            this.flash("Некорректная фраза или регулярка re:", -298619);
         } else if (skippedDup > 0) {
            this.ignorePhraseBox.setValue("");
            this.flash("Такая фраза уже есть в фильтре", -278748);
         }
      } else {
         this.flash("Введите фразу или re:регулярку", -278748);
      }
   }

   private int drawStats(UiCanvas g, int y, int mx, int my) {
      Stats.Data d = Stats.get();
      long sureTotal = d.fast + d.confident;
      String[] names = new String[]{"Вопросов", "Ответов", "Отправлено", "Без ответа", "Ошибок", "Выучено", "Уверен (100%)", "Из базы", "Отсеял фильтр"};
      long[] values = new long[]{d.questions, d.answered, d.sent, d.noAnswer, d.errors, d.learned, sureTotal, d.fast, d.filtered};
      int[] colors = new int[]{accentText(), -13315175, -13315175, -278748, -298619, accentText(), -13773633, -13315175, accentText()};
      int third = (this.vw - 8) / 3;

      for (int i = 0; i < 9; i++) {
         int x = this.vx + i % 3 * (third + 4);
         int cy = y + i / 3 * 34;
         rounded(g, x, cy, third, 30, -15065302);
         this.text(g, Long.toString(values[i]), x + 7, cy + 6, colors[i]);
         this.text(g, g.plainSubstrByWidth(names[i], third - 10), x + 7, cy + 18, -6642248);
      }

      y += 106;
      long qBase = Math.max(1L, d.questions);
      long aBase = Math.max(1L, d.answered);
      long flowBase = Math.max(1L, d.questions + d.filtered);
      long rBase = Math.max(1L, d.ratedGood + d.ratedBad);
      long covPct = Math.round(d.answered * 100.0 / qBase);
      long confPct = d.answered > 0L ? Math.round(sureTotal * 100.0 / aBase) : 0L;
      long filtPct = Math.round(d.filtered * 100.0 / flowBase);
      long ratePct = d.ratedGood + d.ratedBad > 0L ? Math.round(d.ratedGood * 100.0 / rBase) : 0L;
      rounded(g, this.vx, y, this.vw, 86, -15065302);
      int barW = this.vw - 16;
      int by = y + 6;
      by = this.statBar(
         g,
         "Покрытие ответами: " + covPct + "% (нет ответа: " + d.noAnswer + ", ошибок: " + d.errors + ")",
         this.vx + 8,
         by,
         barW,
         d.answered,
         d.noAnswer,
         d.errors,
         Math.max(1L, d.answered + d.noAnswer + d.errors),
         -13315175,
         -278748,
         -298619
      );
      by = this.statBar(
         g,
         "Уверенность ответов: " + confPct + "% (база: " + d.fast + ", [+]: " + d.confident + ", [?]: " + d.uncertain + ")",
         this.vx + 8,
         by,
         barW,
         d.fast,
         d.confident,
         d.uncertain,
         Math.max(1L, sureTotal + d.uncertain),
         -13315175,
         -13773633,
         -278748
      );
      by = this.statBar(
         g,
         "Отсев шума: "
            + filtPct
            + "% (фразы: "
            + d.filteredPhrase
            + ", ИИ: "
            + d.filteredAi
            + ", рекл.: "
            + d.filteredAd
            + ", ручн.: "
            + d.filteredManual
            + ")",
         this.vx + 8,
         by,
         barW,
         d.filteredPhrase,
         d.filteredAi,
         d.filteredAd + d.filteredManual,
         flowBase,
         accent(),
         -278748,
         -298619
      );
      this.statBar(
         g,
         "Оценки: " + d.ratedGood + " верно / " + d.ratedBad + " неверно" + (d.ratedGood + d.ratedBad > 0L ? " (" + ratePct + "%)" : ""),
         this.vx + 8,
         by,
         barW,
         d.ratedGood,
         0L,
         d.ratedBad,
         rBase,
         -13315175,
         -13315175,
         -298619
      );
      y += 92;
      List<Stats.QSummary> sureList = Stats.sureQuestions(8);
      rounded(g, this.vx, y, this.vw, 18, -15065302);
      this.text(g, "Уверен на 100% (" + Stats.sureQuestionsCount() + ")", this.vx + 8, y + 5, -13773633);
      this.button(g, "В базу", this.vx + this.vw - 52, y + 2, 48, 14, mx, my, false, () -> this.setTab(AiMenuView.Tab.BASE));
      y += 21;
      if (sureList.isEmpty()) {
         y = this.paragraph(g, "Пока нет накопленных уверенных вопросов — они появятся после первых ответов из базы или с меткой [+].", y, -10194810) + 4;
      } else {
         for (Stats.QSummary qs : sureList) {
            boolean fromBase = qs.fast() > 0;
            String badge = fromBase ? "БАЗА 100%" : "УВЕРЕН";
            String meta = "отв. " + qs.ok() + (qs.sent() > 0 ? " · отпр. " + qs.sent() : "");
            rounded(g, this.vx, y, this.vw, 24, -15065302);
            g.fill(this.vx, y + 3, this.vx + 2, y + 21, fromBase ? -13315175 : -13773633);
            this.text(g, badge, this.vx + this.vw - 6 - g.width(badge), y + 4, fromBase ? -13315175 : -13773633);
            this.text(g, g.plainSubstrByWidth(qs.question(), this.vw - 22 - g.width(badge)), this.vx + 8, y + 4, -920071);
            this.text(g, meta, this.vx + 8, y + 14, -6642248);
            y += 27;
         }

         y += 3;
      }

      List<Stats.QSummary> missList = Stats.missedQuestions(8);
      rounded(g, this.vx, y, this.vw, 18, -15065302);
      this.text(g, "Нет ответа — пробелы базы (" + missList.size() + ")", this.vx + 8, y + 5, -278748);
      this.button(g, "Пробелы", this.vx + this.vw - 58, y + 2, 54, 14, mx, my, false, () -> this.setTab(AiMenuView.Tab.OVERVIEW));
      y += 21;
      if (missList.isEmpty()) {
         y = this.paragraph(g, "Отлично — вопросов без ответа пока не зафиксировано!", y, -10194810) + 4;
      } else {
         for (Stats.QSummary qs : missList) {
            String badge = "×" + qs.miss();
            rounded(g, this.vx, y, this.vw, 17, -15065302);
            g.fill(this.vx, y + 3, this.vx + 2, y + 14, -278748);
            this.text(g, badge, this.vx + this.vw - 7 - g.width(badge), y + 5, -278748);
            this.text(g, g.plainSubstrByWidth(qs.question(), this.vw - 24 - g.width(badge)), this.vx + 8, y + 5, -920071);
            y += 19;
         }

         y += 3;
      }

      Map<String, Stats.Ai> ais = Stats.ais();
      if (!ais.isEmpty()) {
         y = this.paragraph(g, "Нейросети:", y, -6642248) + 2;
      }

      long most = ais.values().stream().mapToLong(a -> a.ok + a.fail).max().orElse(1L);

      for (Entry<String, Stats.Ai> e : ais.entrySet()) {
         Stats.Ai a = (Stats.Ai)e.getValue();
         long total = Math.max(1L, a.ok + a.fail);
         long okPct = Math.round(a.ok * 100.0 / total);
         rounded(g, this.vx, y, this.vw, 38, -15065302);
         this.text(g, g.plainSubstrByWidth((String)e.getKey(), this.vw - 44), this.vx + 8, y + 5, -920071);
         String pctTxt = okPct + "%";
         this.text(g, pctTxt, this.vx + this.vw - 8 - g.width(pctTxt), y + 5, okPct >= 90L ? -13315175 : (okPct >= 60L ? -278748 : -298619));
         String info = "успешно "
            + a.ok
            + ", ошибок "
            + a.fail
            + (a.ok > 0L ? ", в среднем " + Math.round((double)a.totalMs / a.ok / 100.0) / 10.0 + " с" : "");
         this.text(g, g.plainSubstrByWidth(info, this.vw - 16), this.vx + 8, y + 17, -6642248);
         int bar = (int)((this.vw - 16) * total / Math.max(1L, most));
         int good = (int)(bar * a.ok / total);
         g.fill(this.vx + 8, y + 30, this.vx + 8 + good, y + 33, -13315175);
         g.fill(this.vx + 8 + good, y + 30, this.vx + 8 + bar, y + 33, -298619);
         y += 42;
      }

      y = this.paragraph(g, "Вопросов по часам суток:", y, -6642248) + 2;
      long maxHour = 1L;

      for (long hv : d.hours) {
         maxHour = Math.max(maxHour, hv);
      }

      int bw = Math.max(2, (this.vw - 4) / 24);
      rounded(g, this.vx, y, this.vw, 54, -15065302);

      for (int hr = 0; hr < 24; hr++) {
         int bh = (int)(34L * d.hours[hr] / maxHour);
         int bx = this.vx + 4 + hr * bw;
         g.fill(bx, y + 40 - bh, bx + bw - 1, y + 40, d.hours[hr] == maxHour ? accent() : -10194810);
         if (hr % 6 == 0) {
            this.text(g, Integer.toString(hr), bx, y + 43, -6642248);
         }
      }

      y += 60;
      List<Entry<String, Integer>> top = Stats.topQuestions(8);
      if (!top.isEmpty()) {
         y = this.paragraph(g, "Чаще всего спрашивали:", y, -6642248) + 2;
      }

      for (Entry<String, Integer> e : top) {
         List<String> lines = this.wrap((String)e.getKey(), this.vw - 50, Integer.MAX_VALUE);
         int th = lines.size() * 10 + 8;
         rounded(g, this.vx, y, this.vw, th, -15065302);
         this.text(g, "x" + e.getValue(), this.vx + 6, y + 4, accentText());
         int ly = y + 4;

         for (String line : lines) {
            this.text(g, line, this.vx + 40, ly, -920071);
            ly += 10;
         }

         y += th + 3;
      }

      y += 4;
      this.button(g, this.confirmReset ? "Точно сбросить?" : "Сбросить статистику", this.vx, y + 2, 120, 14, mx, my, this.confirmReset, () -> {
         if (this.confirmReset) {
            Stats.reset();
         }

         this.confirmReset = !this.confirmReset;
      });
      return y + 20;
   }

   private int statBar(UiCanvas g, String label, int x, int y, int w, long a, long b, long c, long denom, int ca, int cb, int cc) {
      this.text(g, g.plainSubstrByWidth(label, w), x, y, -6642248);
      int by = y + 10;
      g.fill(x, by, x + w, by + 4, -15723492);
      long total = Math.max(1L, denom);
      int wa = (int)Math.min(w, w * a / total);
      int wb = (int)Math.min(w - wa, w * b / total);
      int wc = (int)Math.min(w - wa - wb, w * c / total);
      if (wa > 0) {
         g.fill(x, by, x + wa, by + 4, ca);
      }

      if (wb > 0) {
         g.fill(x + wa, by, x + wa + wb, by + 4, cb);
      }

      if (wc > 0) {
         g.fill(x + wa + wb, by, x + wa + wb + wc, by + 4, cc);
      }

      return y + 19;
   }

   private int drawSettings(UiCanvas g, int y, int mx, int my) {
      Config cfg = Config.get();
      String[] sections = new String[]{"Общие", "Ответы", "Увед.", "Вид"};
      int w = (this.vw - 12) / 4;

      for (int i = 0; i < 4; i++) {
         int n = i;
         this.button(g, sections[i], this.vx + i * (w + 4), y, w, 15, mx, my, this.section == i, () -> this.section = n);
      }

      y += 21;

      return switch (this.section) {
         case 0 -> {
            y = this.toggle(g, "Бот включён", cfg.enabled, y, mx, my, () -> cfg.enabled = !cfg.enabled);
            y = this.toggle(
               g,
               "Скрывать меню на демке (Windows)",
               cfg.hide_on_capture,
               y,
               mx,
               my,
               () -> {
                  cfg.hide_on_capture = !cfg.hide_on_capture;
                  if (cfg.hide_on_capture && (!cfg.stealth_only_on_share || DiscordGuard.isSharing())) {
                     Toasts.clear();
                  }

                  this.flash(
                     cfg.hide_on_capture
                        ? (
                           cfg.stealth_only_on_share
                              ? "Включено: вне демки обычное меню, на демке — скрытое окно WDA"
                              : "Включено: всегда открывать скрытое окно WDA"
                        )
                        : "Скрытие на демке выключено (обычное меню в игре)",
                     cfg.hide_on_capture ? -13315175 : -6642248
                  );
                  Config.save();
               }
            );
            if (cfg.hide_on_capture) {
               y = this.toggle(
                  g,
                  "Скрытое окно только на демке",
                  cfg.stealth_only_on_share,
                  y,
                  mx,
                  my,
                  () -> {
                     cfg.stealth_only_on_share = !cfg.stealth_only_on_share;
                     if (!cfg.stealth_only_on_share) {
                        Toasts.clear();
                     }

                     Config.save();
                     this.flash(
                        cfg.stealth_only_on_share ? "Вне демки будет обычное меню в игре, на демке — скрытое WDA" : "Всегда будет открываться скрытое окно WDA",
                        -13315175
                     );
                  }
               );
            }

            y = this.toggle(
               g,
               "Авто-скрытие при демке в Discord",
               cfg.auto_hide_on_discord_share,
               y,
               mx,
               my,
               () -> {
                  cfg.auto_hide_on_discord_share = !cfg.auto_hide_on_discord_share;
                  Config.save();
                  this.flash(
                     cfg.auto_hide_on_discord_share
                        ? "При запуске демки в Discord окно и [AI]-сообщения скроются сами"
                        : "Авто-скрытие при демке в Discord выключено",
                     cfg.auto_hide_on_discord_share ? -13315175 : -6642248
                  );
               }
            );
            y = this.toggle(
               g,
               "Авто-скрытие при OBS (запись/стрим)",
               cfg.auto_hide_on_obs,
               y,
               mx,
               my,
               () -> {
                  cfg.auto_hide_on_obs = !cfg.auto_hide_on_obs;
                  Config.save();
                  this.flash(
                     cfg.auto_hide_on_obs ? "При записи, стриме, камере или повторе в OBS защита включится сама" : "Авто-скрытие при OBS выключено",
                     cfg.auto_hide_on_obs ? -13315175 : -6642248
                  );
               }
            );
            if (cfg.auto_hide_on_discord_share || cfg.auto_hide_on_obs || cfg.auto_hide_on_any_capture) {
               boolean ds = DiscordGuard.isSharing();
               boolean wdaKept = cfg.keep_stealth_overlay_on_share && StealthOverlay.isOpen() && StealthOverlay.isWdaVerified();
               y = this.paragraph(
                     g,
                     ds
                        ? "Захват: ● АКТИВЕН ("
                           + DiscordGuard.source()
                           + ") — [AI]-сообщения скрыты"
                           + (wdaKept ? ", скрытое окно WDA открыто только для вас." : ".")
                        : "Discord / OBS: не обнаружены (логи Discord и OBS Studio, ConsentStore и окна Discord).",
                     y,
                     ds ? -298619 : -10194810
                  )
                  + 2;
               y = this.toggle(
                  g,
                  "Оставлять скрытое окно при демке (WDA)",
                  cfg.keep_stealth_overlay_on_share,
                  y,
                  mx,
                  my,
                  () -> {
                     cfg.keep_stealth_overlay_on_share = !cfg.keep_stealth_overlay_on_share;
                     Config.save();
                     this.flash(
                        cfg.keep_stealth_overlay_on_share
                           ? "При демке окно WDA останется у вас (на демке и в OBS его не видно)"
                           : "При демке окно будет закрываться полностью",
                        cfg.keep_stealth_overlay_on_share ? -13315175 : -6642248
                     );
                  }
               );
               y = this.toggle(
                  g,
                  "Авто-возврат чата и окна после демки",
                  cfg.auto_restore_after_share,
                  y,
                  mx,
                  my,
                  () -> {
                     cfg.auto_restore_after_share = !cfg.auto_restore_after_share;
                     Config.save();
                     this.flash(
                        cfg.auto_restore_after_share ? "После выключения демки/OBS сообщения и окно вернутся сами" : "После демки возврат только вручную",
                        cfg.auto_restore_after_share ? -13315175 : -6642248
                     );
                  }
               );
               y = this.toggle(
                  g,
                  "Скрывать также при браузере / Zoom",
                  cfg.auto_hide_on_any_capture,
                  y,
                  mx,
                  my,
                  () -> {
                     cfg.auto_hide_on_any_capture = !cfg.auto_hide_on_any_capture;
                     Config.save();
                     this.flash(
                        cfg.auto_hide_on_any_capture
                           ? "Авто-скрытие включено также для браузеров, Streamlabs, Zoom/Teams"
                           : "Браузеры/Zoom выключены (Discord и OBS работают отдельно)",
                        cfg.auto_hide_on_any_capture ? -13315175 : -6642248
                     );
                  }
               );
               this.button(g, "Диагностика демки / OBS (в лог)", this.vx, y, 178, 15, mx, my, false, () -> {
                  String d = DiscordGuard.logDiagnosticsNow();
                  this.flash("Записано в latest.log (" + (d.length() > 48 ? d.substring(0, 48) + "…" : d) + ")", -13315175);
               });
               y += 19;
            }

            if (cfg.hide_on_capture) {
               y = this.paragraph(
                     g,
                     "Статус скрытия: "
                        + WinCapture.lastStatus()
                        + ". Работает и при демке ВСЕГО экрана, и при OBS (оконный/безрамочный режим). Размер скрытого окна меняется за края и углы (сохраняется само).",
                     y,
                     -10194810
                  )
                  + 2;
               if (!this.overlayMode && StealthOverlay.isSupported()) {
                  this.button(g, "Открыть скрытое окно", this.vx, y, 138, 15, mx, my, true, () -> StealthOverlay.openOverlay(Minecraft.getInstance()));
                  y += 19;
               } else if (this.overlayMode) {
                  this.button(g, "Открыть в окне игры", this.vx, y, 138, 15, mx, my, false, StealthOverlay::openInGameMenu);
                  y += 19;
               }
            }

            rounded(g, this.vx, y, this.vw, 20, -15065302);
            this.text(g, "Кнопка возврата", this.vx + 8, y + 6, -920071);
            String rKey = this.bindingRestore ? "нажмите..." : Keys.restoreKeyLabel();
            this.button(g, "Сброс", this.vx + this.vw - 44, y + 3, 40, 14, mx, my, false, () -> {
               cfg.restore_key = -1;
               this.bindingRestore = false;
               Config.save();
               this.flash("Кнопка возврата: PageUp + PageDown", -13315175);
            });
            this.button(g, rKey, this.vx + this.vw - 156, y + 3, 108, 14, mx, my, this.bindingRestore, () -> {
               this.binding = false;
               this.bindingRestore = true;
            });
            y += 23;
            this.button(g, "Вырубить мод и очистить чат", this.vx, y, this.vw, 17, mx, my, true, PanicMode::activate);
            y += 20;
            int savedMsg = PanicMode.savedMessageCount();
            String restoreMsgLabel = savedMsg > 0 ? "Вернуть сообщения (" + savedMsg + ")" : "Вернуть сообщения";
            this.button(g, restoreMsgLabel, this.vx, y, this.vw, 16, mx, my, savedMsg > 0, () -> {
               Minecraft mcInst = Minecraft.getInstance();
               if (mcInst != null && !mcInst.isSameThread()) {
                  mcInst.execute(() -> {
                     int nx = PanicMode.restoreSavedMessages();
                     this.flash(nx > 0 ? "Возвращено сообщений в чат: " + savedMsg : "Нет скрытых сообщений для возврата", nx > 0 ? -13315175 : -6642248);
                  });
               } else {
                  int n = PanicMode.restoreSavedMessages();
                  this.flash(n > 0 ? "Возвращено сообщений в чат: " + savedMsg : "Нет скрытых сообщений для возврата", n > 0 ? -13315175 : -6642248);
               }
            });
            y += 19;
            y = this.paragraph(
                  g,
                  "Выключает мод, закрывает меню, скрывает кнопку ✦ AI, отключает "
                     + Keys.open.getTranslatedKeyMessage().getString()
                     + " и прячет прошлые [AI]-сообщения из чата. Вернуть меню: "
                     + Keys.restoreKeyLabel()
                     + ", вернуть сообщения — кнопкой выше.",
                  y,
                  -10194810
               )
               + 2;
            y = this.toggle(g, "Сообщения мода в чате", cfg.chat_messages, y, mx, my, () -> {
               cfg.chat_messages = !cfg.chat_messages;
               Config.save();
            });
            y = this.toggle(g, "Отвечать только на вопросы", cfg.only_questions, y, mx, my, () -> cfg.only_questions = !cfg.only_questions);
            y = this.toggle(g, "Учиться на моих ответах", cfg.learn_own, y, mx, my, () -> cfg.learn_own = !cfg.learn_own);
            y = this.toggle(g, "Следить за ответами игроков", cfg.learn_players, y, mx, my, () -> cfg.learn_players = !cfg.learn_players);
            y = this.field(g, "Не отвечать никам (через запятую)", this.ignore, y);
            rounded(g, this.vx, y, this.vw, 20, -15065302);
            this.text(g, "Фраз в фильтре: " + cfg.ignored_phrases.size(), this.vx + 8, y + 6, -920071);
            this.button(g, "Открыть", this.vx + this.vw - 134, y + 3, 66, 14, mx, my, true, () -> this.setTab(AiMenuView.Tab.SETTINGS));
            this.button(g, "Очистить", this.vx + this.vw - 64, y + 3, 60, 14, mx, my, false, () -> {
               cfg.ignored_phrases.clear();
               Config.save();
               this.flash("Список фраз очищен", -278748);
            });
            y += 23;
            int half = (this.vw - 4) / 2;
            this.button(g, "Создать копию", this.vx, y, half, 16, mx, my, false, () -> {
               try {
                  this.flash("Копия: " + Backup.create().getFileName(), -13315175);
               } catch (IOException e) {
                  this.flash("Ошибка: " + e.getMessage(), -298619);
               }
            });
            this.button(g, "Восстановить", this.vx + half + 4, y, half, 16, mx, my, false, () -> {
               try {
                  String name = Backup.restoreLatest();
                  this.flash(name == null ? "Копий пока нет" : "Восстановлено из " + name + ", ключи сохранены", name == null ? -278748 : -13315175);
               } catch (Exception e) {
                  this.flash("Ошибка: " + e.getMessage(), -298619);
               }
            });
            y += 20;
            y = this.paragraph(g, "Копия: база, статистика и настройки без ключей. Папка config/aihelper/backups.", y, -10194810);
            y += 8;
            g.fill(this.vx, y, this.vx + this.vw, y + 1, -13946302);
            y += 8;
            this.text(g, "Обновления (GitHub Releases) · v" + Updater.currentVersion(), this.vx, y, accentText());
            y += 14;
            y = this.toggle(g, "Проверять обновления при запуске", cfg.update_check, y, mx, my, () -> {
               cfg.update_check = !cfg.update_check;
               Config.save();
            });
            int uhalf = (this.vw - 4) / 2;
            this.button(g, "Только уведомлять", this.vx, y, uhalf, 16, mx, my, !cfg.autoUpdate(), () -> {
               cfg.update_mode = "notify";
               Config.save();
               this.flash("Режим обновлений: только уведомлять", -13315175);
            });
            this.button(g, "Автообновление", this.vx + uhalf + 4, y, uhalf, 16, mx, my, cfg.autoUpdate(), () -> {
               cfg.update_mode = "auto";
               Config.save();
               this.flash("Автообновление: JAR проверяется по SHA-256 и ставится при перезапуске", -278748);
               if (Updater.hasUpdate() && !Updater.hasStaged() && !Updater.busy()) {
                  Updater.downloadStaged();
               }
            });
            y += 20;

            int statusColor = switch (Updater.state()) {
               case STAGED, UP_TO_DATE -> -13315175;
               case UPDATE_AVAILABLE, DOWNLOADING -> -278748;
               case ERROR -> -298619;
               default -> -6642248;
            };
            y = this.paragraph(g, "Статус: " + Updater.status(), y, statusColor) + 3;
            this.button(g, Updater.busy() ? "Проверяю..." : "Проверить сейчас", this.vx, y, uhalf, 16, mx, my, false, () -> {
               if (!Updater.busy()) {
                  Updater.checkNow(cfg.autoUpdate());
               }
            });
            if (Updater.hasStaged()) {
               this.button(g, "Отменить подготовку", this.vx + uhalf + 4, y, uhalf, 16, mx, my, false, () -> {
                  Updater.cancelStaged();
                  this.flash("Подготовка обновления отменена", -278748);
               });
            } else if (Updater.hasUpdate() && !Updater.busy()) {
               this.button(g, "Подготовить обновление", this.vx + uhalf + 4, y, uhalf, 16, mx, my, true, Updater::downloadStaged);
            }

            y += 20;
            if (!Updater.latestUrl().isEmpty()) {
               this.button(g, "Открыть релиз", this.vx, y, uhalf, 15, mx, my, true, () -> {
                  if (!Updater.openReleasePage()) {
                     this.flash("Не удалось открыть браузер — ссылка скопирована", -278748);
                  }

                  Updater.copyReleaseUrl();
               });
               this.button(g, "Копировать ссылку", this.vx + uhalf + 4, y, uhalf, 15, mx, my, false, () -> {
                  if (Updater.copyReleaseUrl()) {
                     this.flash("Ссылка на релиз скопирована", -13315175);
                  }
               });
               y += 19;
            }

            if (!Updater.latestNotes().isEmpty() && (Updater.hasUpdate() || Updater.hasStaged())) {
               String notesLabel = this.showReleaseNotes ? "Скрыть «Что нового» ▲" : "Что нового в v" + Updater.latestVersion() + " ▼";
               this.button(g, notesLabel, this.vx, y, this.vw, 15, mx, my, false, () -> this.showReleaseNotes = !this.showReleaseNotes);
               y += 19;
               if (this.showReleaseNotes) {
                  List<String> noteLines = new ArrayList();

                  for (String nl : Updater.latestNotes().split("\n")) {
                     if (nl.isEmpty()) {
                        noteLines.add("");
                     } else {
                        noteLines.addAll(this.wrap(nl, this.vw - 14, Integer.MAX_VALUE));
                     }
                  }

                  int boxH = noteLines.size() * 10 + 10;
                  rounded(g, this.vx, y, this.vw, boxH, -15065302);
                  int ny = y + 5;

                  for (String line : noteLines) {
                     if (!line.isEmpty()) {
                        this.text(g, line, this.vx + 7, ny, -6642248);
                     }

                     ny += 10;
                  }

                  y += boxH + 4;
               }
            }

            yield this.paragraph(
               g,
               "Скачанный JAR никогда не запускается автоматически: после проверки SHA-256 замена выполняется безопасно после закрытия Minecraft (с резервной копией в config/aihelper/updates/rollback). На GitHub не отправляются ключи, конфиг и чат.",
               y,
               -10194810
            );
         }
         case 1 -> {
            y = this.toggle(g, "Авто-отправка без проверки", cfg.auto(), y, mx, my, () -> {
               cfg.mode = cfg.auto() ? "suggest" : "auto";
               if (cfg.auto()) {
                  this.flash("Авто: ответы уходят без вашей проверки!", -278748);
               }
            });
            y = this.toggle(g, "Размышления (умнее, но дольше)", cfg.thinking, y, mx, my, () -> cfg.thinking = !cfg.thinking);
            y = this.toggle(g, "Авто только когда ИИ уверен", cfg.auto_only_confident, y, mx, my, () -> cfg.auto_only_confident = !cfg.auto_only_confident);
            y = this.toggle(g, "Быстрый ответ из базы без ИИ", cfg.fast_answer, y, mx, my, () -> cfg.fast_answer = !cfg.fast_answer);
            y = this.stepper(
               g,
               "Совпадение для быстрого",
               cfg.fast_threshold + "%",
               y,
               mx,
               my,
               d -> cfg.fast_threshold = Math.max(60, Math.min(100, cfg.fast_threshold + d * 5))
            );
            y = this.toggle(g, "Игнорировать рекламу", cfg.ignore_ads, y, mx, my, () -> cfg.ignore_ads = !cfg.ignore_ads);
            y = this.toggle(g, "Защита от «админ сказал»", cfg.suspicious_guard, y, mx, my, () -> cfg.suspicious_guard = !cfg.suspicious_guard);
            y = this.stepper(
               g,
               "Длина ответа",
               cfg.max_answer_chars + " симв.",
               y,
               mx,
               my,
               d -> cfg.max_answer_chars = Math.max(40, Math.min(240, cfg.max_answer_chars + d * 20))
            );
            y = this.stepper(
               g,
               "Записей базы на вопрос",
               cfg.prompt_records + "",
               y,
               mx,
               my,
               d -> cfg.prompt_records = Math.max(5, Math.min(100, cfg.prompt_records + d * 5))
            );
            y = this.stepper(g, "Контекст чата для ИИ", cfg.chat_context_lines == 0 ? "выкл" : cfg.chat_context_lines + " сообщ.", y, mx, my, d -> {
               cfg.chat_context_lines = Math.max(0, Math.min(25, cfg.chat_context_lines + d));
               Config.save();
            });
            y = this.stepper(
               g,
               "Вопросов в запросе",
               cfg.batch_size == 0 ? "авто" : cfg.batch_size + "",
               y,
               mx,
               my,
               d -> cfg.batch_size = Math.max(0, Math.min(3, cfg.batch_size + d))
            );
            y = this.stepper(g, "Ждать ответа", cfg.timeout_sec + " с", y, mx, my, d -> cfg.timeout_sec = Math.max(10, Math.min(300, cfg.timeout_sec + d * 10)));
            y = this.stepper(
               g,
               "Пауза на игрока",
               cfg.cooldown_per_player_sec + " с",
               y,
               mx,
               my,
               d -> cfg.cooldown_per_player_sec = Math.max(0, Math.min(600, cfg.cooldown_per_player_sec + d * 5))
            );
            y = this.stepper(
               g,
               "Авто-ответов в минуту",
               cfg.auto_max_per_minute + "",
               y,
               mx,
               my,
               d -> cfg.auto_max_per_minute = Math.max(1, Math.min(20, cfg.auto_max_per_minute + d))
            );
            y = this.field(g, "Команда для глобального чата", this.cmdA, y);
            yield this.field(g, "Команда для локального чата", this.cmdM, y);
         }
         case 2 -> {
            y = this.toggle(g, "Режим «Не беспокоить» (DND)", cfg.dnd, y, mx, my, () -> {
               cfg.dnd = !cfg.dnd;
               Config.save();
            });
            y = this.toggle(g, "Уведомления", cfg.notifications, y, mx, my, () -> cfg.notifications = !cfg.notifications);
            y = this.toggle(g, "Новый вопрос", cfg.notify_questions, y, mx, my, () -> cfg.notify_questions = !cfg.notify_questions);
            y = this.toggle(g, "Нет ответа и очередь", cfg.notify_problems, y, mx, my, () -> cfg.notify_problems = !cfg.notify_problems);
            y = this.toggle(g, "Ошибки API", cfg.notify_errors, y, mx, my, () -> cfg.notify_errors = !cfg.notify_errors);
            y = this.toggle(g, "Обучение", cfg.notify_learning, y, mx, my, () -> cfg.notify_learning = !cfg.notify_learning);
            y = this.toggle(g, "Звук", cfg.sound, y, mx, my, () -> cfg.sound = !cfg.sound);
            y = this.toggle(g, "Звук на новый вопрос", cfg.sound_questions, y, mx, my, () -> cfg.sound_questions = !cfg.sound_questions);
            y = this.toggle(g, "Звук на готовый ответ", cfg.sound_ready, y, mx, my, () -> cfg.sound_ready = !cfg.sound_ready);
            y = this.toggle(g, "Звук на проблемы и ошибки", cfg.sound_problems, y, mx, my, () -> cfg.sound_problems = !cfg.sound_problems);
            y = this.stepper(
               g,
               "Стиль звука",
               Sounds.STYLE_NAMES[Math.floorMod(cfg.sound_style, Sounds.STYLE_NAMES.length)],
               y,
               mx,
               my,
               d -> cfg.sound_style = Math.floorMod(cfg.sound_style + d, Sounds.STYLE_NAMES.length)
            );
            y = this.stepper(g, "Громкость", cfg.sound_volume + "%", y, mx, my, d -> cfg.sound_volume = Math.max(0, Math.min(150, cfg.sound_volume + d * 10)));
            int qW = (this.vw - 9) / 4;
            this.button(g, "Вопрос", this.vx, y, qW, 14, mx, my, false, () -> Sounds.playPreview(Sounds.Kind.QUESTION));
            this.button(g, "Готов", this.vx + qW + 3, y, qW, 14, mx, my, false, () -> Sounds.playPreview(Sounds.Kind.READY));
            this.button(g, "Проблема", this.vx + 2 * (qW + 3), y, qW, 14, mx, my, false, () -> Sounds.playPreview(Sounds.Kind.PROBLEM));
            this.button(g, "Ошибка", this.vx + 3 * (qW + 3), y, qW, 14, mx, my, false, () -> Sounds.playPreview(Sounds.Kind.ERROR));
            y += 18;
            String[] corners = new String[]{"справа сверху", "слева сверху", "справа снизу", "слева снизу"};
            y = this.stepper(
               g, "Где показывать", corners[Math.floorMod(cfg.toast_corner, 4)], y, mx, my, d -> cfg.toast_corner = Math.floorMod(cfg.toast_corner + d, 4)
            );
            this.button(
               g,
               "Показать пример",
               this.vx,
               y,
               100,
               14,
               mx,
               my,
               false,
               () -> Toasts.add(Toasts.Kind.LEARNING, "Пример", "Так выглядит уведомление.", accentText())
            );
            yield y + 18;
         }
         default -> {
            y = this.stepper(
               g, "Цвет", THEME_NAMES[Math.floorMod(cfg.accent, THEMES.length)], y, mx, my, d -> cfg.accent = Math.floorMod(cfg.accent + d, THEMES.length)
            );
            rounded(g, this.vx, y, this.vw, 20, -15065302);
            this.text(g, "Клавиша меню", this.vx + 8, y + 6, -920071);
            String key = this.binding ? "нажмите..." : Keys.open.getTranslatedKeyMessage().getString();
            this.button(g, key, this.vx + this.vw - 92, y + 3, 88, 14, mx, my, this.binding, () -> this.binding = true);
            yield y + 23;
         }
      };
   }

   private List<UiInput> allBoxes() {
      return List.of(
         new UiInput[]{
            this.logSearch,
            this.authUrlBox,
            this.authPassBox,
            this.authAdminBox,
            this.authNewPassBox,
            this.reviewSource,
            this.reviewEdit,
            this.reviewSearch,
            this.promptName,
            this.promptText,
            this.filterBox,
            this.ignorePhraseBox,
            this.autoMsgBox,
            this.autoCdBox,
            this.autoGlobalCdBox,
            this.askEdit,
            this.entryEdit,
            this.tgToken,
            this.tgChat,
            this.teachQ,
            this.teachA,
            this.ask,
            this.search,
            this.aiName,
            this.aiKey,
            this.aiBase,
            this.aiModel,
            this.aiEffort,
            this.cmdA,
            this.cmdM,
            this.ignore,
            this.clanSearch,
            this.statsCmdBox,
            this.ignoreNicksBox,
            this.timerNameBox,
            this.repoBox,
            this.aiPromptBox,
            this.baseSearch,
            this.editNick,
            this.editClan,
            this.editLevel,
            this.editNote,
            this.shareOut,
            this.shareIn,
            this.deviceNameBox
         }
      );
   }

   private void submitUnlock() {
      String pwText = this.authPassBox.getValue();
      if (!AuthManager.busy()) {
         AuthManager.unlock(pwText, msg -> {
            if (AuthManager.isUnlocked()) {
               this.authPassBox.setValue("");
               this.flash(msg, -13315175);
            } else {
               this.flash(msg, -298619);
            }
         });
      }
   }

   private void drawMasks(UiCanvas g) {
      if (!this.showAuthSecrets && !this.maskedBoxes.isEmpty()) {
         g.nextStratum();
         boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;

         for (AiMenuView.MaskRect m : this.maskedBoxes) {
            if (!m.box().isVirtual() && !m.value().isEmpty()) {
               g.fill(m.x(), m.y() - 1, m.x() + m.w(), m.y() + 10, -16052717);
               String stars = "*".repeat(Math.min(44, m.value().length()));
               String shown = g.plainSubstrByWidth(stars, Math.max(8, m.w() - 6));
               this.text(g, shown, m.x(), m.y(), -920071);
               if (m.focused() && blink) {
                  int cx = m.x() + g.width(shown);
                  g.fill(cx, m.y(), cx + 1, m.y() + 8, -920071);
               }
            }
         }
      }
   }

   private int secretField(UiCanvas g, String label, UiInput b, int x, int w, int y, int mx, int my, boolean clipped) {
      this.text(g, label, x, y, -6642248);
      String eye = this.showAuthSecrets ? "Скрыть" : "Показать";
      int ew = Math.max(46, g.width(eye) + 8);
      this.button(g, eye, x + w - ew, y - 2, ew, 11, mx, my, this.showAuthSecrets, () -> this.showAuthSecrets = !this.showAuthSecrets);
      y += 11;
      rounded(g, x, y, w, 18, b.isFocused() ? accent() : -13946302);
      rounded(g, x + 1, y + 1, w - 2, 16, -16052717);
      b.setX(x + 6);
      b.setY(y + 5);
      b.setWidth(w - 12);
      boolean vis = !clipped || y + 18 > this.vy && y < this.vy + this.vh;
      b.setVisible(vis);
      if (vis) {
         this.maskedBoxes.add(new AiMenuView.MaskRect(b, x + 6, y + 5, w - 12, b.getValue(), b.isFocused()));
      }

      this.hits.add(new AiMenuView.Hit(x, y, w, 18, () -> this.setFocused(b)));
      return y + 23;
   }

   private void drawLockScreen(UiCanvas g, int mx, int my) {
      g.fillGradient(this.px + 2, this.py + 2, this.pw - 4, 28, -15262682, -99478244);
      rounded(g, this.px + 10, this.py + 8, 14, 14, -13228014);
      g.roundedOutline(this.px + 10, this.py + 8, 14, 14, -278748);
      this.text(g, "✦", this.px + 13, this.py + 11, -278748);
      this.text(g, "EvoHelper · v" + Updater.currentVersion(), this.px + 29, this.py + 11, -920071);
      g.fill(this.px + 1, this.py + 30 - 1, this.px + this.pw - 1, this.py + 30, -13946302);
      g.fill(this.px + 1, this.py + 30 - 1, this.px + 120, this.py + 30, -278748);
      boolean xHover = over(mx, my, this.px + this.pw - 23, this.py + 7, 16, 16);
      rounded(g, this.px + this.pw - 23, this.py + 7, 16, 16, xHover ? -8446677 : -15065302);
      g.roundedOutline(this.px + this.pw - 23, this.py + 7, 16, 16, xHover ? -298619 : -13946302);
      this.text(g, "×", this.px + this.pw - 23 + (16 - g.width("×")) / 2, this.py + 11, xHover ? -1 : -6642248);
      this.hits.add(new AiMenuView.Hit(this.px + this.pw - 23, this.py + 7, 16, 16, this.onCloseAction));
      int cw = Math.min(310, this.pw - 40);
      int x = this.px + (this.pw - cw) / 2;
      int y = this.py + 30 + 14;
      int iconX = this.px + this.pw / 2 - 6;
      g.fill(iconX + 2, y, iconX + 10, y + 2, -278748);
      g.fill(iconX + 2, y + 2, iconX + 4, y + 6, -278748);
      g.fill(iconX + 8, y + 2, iconX + 10, y + 6, -278748);
      rounded(g, iconX, y + 6, 12, 9, -278748);
      g.fill(iconX + 5, y + 9, iconX + 7, y + 12, -99478244);
      y += 20;
      String title = "Требуется пароль устройства";
      this.text(g, title, this.px + (this.pw - g.width(title)) / 2, y, -920071);
      y += 13;
      int stColor = AuthManager.busy() ? -6642248 : ("banned".equals(AuthManager.lastReason()) ? -298619 : -278748);

      for (String line : this.wrap(AuthManager.status(), cw, 2)) {
         this.text(g, line, this.px + (this.pw - g.width(line)) / 2, y, stColor);
         y += 10;
      }

      y += 6;
      if (!this.showLockOwner) {
         y = this.secretField(g, "Общий пароль", this.authPassBox, x, cw, y, mx, my, false);
         int half = (cw - 6) / 2;
         this.button(g, AuthManager.busy() ? "Проверяю..." : "Разблокировать", x, y, half, 17, mx, my, true, this::submitUnlock);
         this.button(
            g,
            "Проверить снова",
            x + half + 6,
            y,
            half,
            17,
            mx,
            my,
            false,
            () -> AuthManager.checkNow(msg -> this.flash(msg, AuthManager.isUnlocked() ? -13315175 : -278748))
         );
         y += 23;
      } else {
         y = this.secretField(g, "Ключ владельца", this.authAdminBox, x, cw, y, mx, my, false);
         this.button(
            g,
            AuthManager.busy() ? "Проверяю..." : "Войти как владелец",
            x,
            y,
            cw,
            16,
            mx,
            my,
            true,
            () -> AuthManager.verifyOwner(this.authAdminBox.getValue(), msg -> this.flash(msg, AuthManager.isOwnerVerified() ? -13315175 : -298619))
         );
         y += 21;
         if (AuthManager.isOwnerVerified()) {
            y = this.secretField(g, "Новый общий пароль для всех устройств", this.authNewPassBox, x, cw, y, mx, my, false);
            this.button(
               g,
               "Задать общий пароль",
               x,
               y,
               cw,
               16,
               mx,
               my,
               true,
               () -> AuthManager.changePassword(this.authNewPassBox.getValue(), this.authRevokeAllOnChange, msg -> {
                  this.flash(msg, -13315175);
                  this.authNewPassBox.setValue("");
               })
            );
            y += 21;
         }
      }

      rounded(g, x, y, cw, 22, -15065302);
      this.text(g, "ID: " + AuthManager.shortHwid(), x + 7, y + 7, -6642248);
      this.button(g, "Копировать ID", x + cw - 96, y + 4, 92, 14, mx, my, false, () -> {
         this.copyClip(AuthManager.hwid());
         this.flash("ID устройства скопирован в буфер", -13315175);
      });
      y += 28;
      int small = (cw - 6) / 2;
      this.button(
         g,
         this.showLockOwner ? "← К вводу пароля" : "Я владелец (задать пароль)",
         x,
         y,
         cw - small / 2,
         14,
         mx,
         my,
         this.showLockOwner,
         () -> this.showLockOwner = !this.showLockOwner
      );
      this.button(g, "Обновить", x + cw - small / 2 + 4, y, small / 2 - 4, 14, mx, my, false, () -> AuthManager.checkNow(null));
   }

   private int drawAuthSettings(UiCanvas g, int y, int mx, int my) {
      AuthManager.State st = AuthManager.state();

      int stCol = switch (st) {
         case UNLOCKED -> -13315175;
         case OFFLINE_GRACE -> -278748;
         case LOCKED -> -298619;
         default -> -6642248;
      };

      String stName = switch (st) {
         case UNLOCKED -> "Подтверждено";
         case OFFLINE_GRACE -> "Льготный офлайн (до 24 ч)";
         case LOCKED -> "Заблокировано";
         case CHECKING -> "Проверка...";
         case NOT_CONFIGURED -> "Не настроено";
      };
      rounded(g, this.vx, y, this.vw, 28, -15065302);
      g.fill(this.vx, y + 4, this.vx + 2, y + 24, stCol);
      this.text(g, "Доступ: " + stName, this.vx + 8, y + 5, stCol);
      this.text(g, g.plainSubstrByWidth(AuthManager.status(), this.vw - 16), this.vx + 8, y + 16, -6642248);
      y += 33;
      rounded(g, this.vx, y, this.vw, 20, -15065302);
      this.text(g, "Мой ID: " + AuthManager.shortHwid(), this.vx + 8, y + 6, -920071);
      this.button(g, "Копировать ID", this.vx + this.vw - 98, y + 3, 94, 14, mx, my, false, () -> {
         this.copyClip(AuthManager.hwid());
         this.flash("ID устройства скопирован", -13315175);
      });
      y += 24;
      if (AuthManager.isEnforced()) {
         y = this.paragraph(g, "Доступ контролируется сервером защиты.", y, -10194810) + 3;
      } else {
         y = this.field(g, "Адрес сервера (HTTPS)", this.authUrlBox, y);
         int half = (this.vw - 4) / 2;
         this.button(g, "Применить URL", this.vx, y, half, 15, mx, my, false, () -> {
            AuthManager.setCustomServerUrl(this.authUrlBox.getValue());
            this.flash(AuthManager.status(), AuthManager.serverUrl().isEmpty() ? -6642248 : -13315175);
         });
         this.button(g, "Отключить URL", this.vx + half + 4, y, half, 15, mx, my, false, () -> {
            this.authUrlBox.setValue("");
            AuthManager.setCustomServerUrl("");
            this.flash("Локальный URL очищен", -6642248);
         });
         y += 20;
      }

      if (!AuthManager.serverUrl().isEmpty()) {
         int half = (this.vw - 4) / 2;
         this.button(
            g,
            AuthManager.busy() ? "Проверяю..." : "Проверить доступ",
            this.vx,
            y,
            half,
            15,
            mx,
            my,
            false,
            () -> AuthManager.checkNow(msg -> this.flash(msg, AuthManager.isUnlocked() ? -13315175 : -278748))
         );
         this.button(g, "Сбросить вход на этом ПК", this.vx + half + 4, y, half, 15, mx, my, false, () -> {
            AuthManager.forgetDevice();
            this.flash("Вход сброшен — требуется пароль", -278748);
         });
         y += 21;
      }

      g.fill(this.vx, y, this.vx + this.vw, y + 1, -13946302);
      y += 8;
      this.text(g, "Панель владельца", this.vx, y, accentText());
      y += 14;
      y = this.secretField(g, "Ключ владельца (хранится только локально в auth.json)", this.authAdminBox, this.vx, this.vw, y, mx, my, true);
      int half = (this.vw - 4) / 2;
      this.button(
         g,
         AuthManager.busy() ? "Проверяю..." : "Войти как владелец",
         this.vx,
         y,
         half,
         15,
         mx,
         my,
         true,
         () -> AuthManager.verifyOwner(this.authAdminBox.getValue(), msg -> this.flash(msg, AuthManager.isOwnerVerified() ? -13315175 : -298619))
      );
      this.button(g, "Забыть ключ", this.vx + half + 4, y, half, 15, mx, my, false, () -> {
         this.authAdminBox.setValue("");
         AuthManager.forgetOwner();
         this.flash("Админ-ключ удалён с этого ПК", -6642248);
      });
      y += 20;
      if (!AuthManager.ownerStatus().isEmpty()) {
         y = this.paragraph(g, AuthManager.ownerStatus(), y, AuthManager.isOwnerVerified() ? -13315175 : -278748) + 2;
      }

      if (AuthManager.isOwnerVerified()) {
         y += 4;
         y = this.paragraph(g, "Пароль задан: " + (AuthManager.passwordSet() ? "да" : "нет"), y, -6642248) + 2;
         y = this.secretField(g, "Новый общий пароль для всех копий мода (от 6 символов)", this.authNewPassBox, this.vx, this.vw, y, mx, my, true);
         y = this.toggle(
            g, "Сбросить остальные устройства при смене", this.authRevokeAllOnChange, y, mx, my, () -> this.authRevokeAllOnChange = !this.authRevokeAllOnChange
         );
         this.button(g, "Сохранить общий пароль", this.vx, y, half, 16, mx, my, true, () -> {
            String np = this.authNewPassBox.getValue();
            AuthManager.changePassword(np, this.authRevokeAllOnChange, msg -> {
               this.flash(msg, -13315175);
               if (np.length() >= 6) {
                  this.authNewPassBox.setValue("");
               }
            });
         });
         this.button(
            g,
            this.confirmAuthRevokeAll ? "Точно сбросить все?" : "Сбросить все устройства",
            this.vx + half + 4,
            y,
            half,
            16,
            mx,
            my,
            this.confirmAuthRevokeAll,
            () -> {
               if (!this.confirmAuthRevokeAll) {
                  this.confirmAuthRevokeAll = true;
               } else {
                  this.confirmAuthRevokeAll = false;
                  AuthManager.revokeAll(msg -> this.flash(msg, -278748));
               }
            }
         );
         y += 22;
         this.button(g, "Обновить список устройств", this.vx, y, this.vw, 15, mx, my, false, () -> AuthManager.refreshDevices(msg -> this.flash(msg, -6642248)));
         y += 20;
         List<AuthCore.DeviceEntry> list = AuthManager.devices();
         if (list.isEmpty()) {
            y = this.paragraph(g, "Список устройств пока пуст.", y, -10194810);
         }

         for (AuthCore.DeviceEntry d : list) {
            int dh = d.isOwner() ? 28 : 42;
            rounded(g, this.vx, y, this.vw, dh, -15065302);
            int col = d.banned() ? -298619 : (d.isOwner() ? accentText() : (d.active() ? -13315175 : -278748));
            g.fill(this.vx, y + 4, this.vx + 2, y + dh - 4, col);
            String tag = d.isOwner() ? "владелец" : (d.banned() ? "бан" : (d.active() ? "активно" : "нужен пароль"));
            this.text(g, g.plainSubstrByWidth(d.label() + (d.version().isEmpty() ? "" : " · v" + d.version()), this.vw - 92), this.vx + 8, y + 5, -920071);
            this.text(g, tag, this.vx + this.vw - 8 - g.width(tag), y + 5, col);
            this.text(g, AuthCore.shortHwid(d.hwid()), this.vx + 8, y + 16, -10194810);
            if (!d.isOwner()) {
               int bw = 72;
               this.button(g, "Отозвать", this.vx + 8, y + 26, bw, 13, mx, my, false, () -> AuthManager.revokeDevice(d.hwid(), msg -> this.flash(msg, -278748)));
               this.button(
                  g,
                  d.banned() ? "Разбан" : "Бан",
                  this.vx + 8 + bw + 4,
                  y + 26,
                  56,
                  13,
                  mx,
                  my,
                  !d.banned(),
                  () -> AuthManager.banDevice(d.hwid(), !d.banned(), msg -> this.flash(msg, d.banned() ? -13315175 : -298619))
               );
            }

            y += dh + 4;
         }
      } else {
         y = this.paragraph(g, "Для смены пароля и управления доступом войдите с ключом владельца.", y, -10194810);
      }

      return y;
   }

   private int stepper(UiCanvas g, String label, String value, int y, int mx, int my, IntConsumer change) {
      rounded(g, this.vx, y, this.vw, 20, -15065302);
      this.text(g, g.plainSubstrByWidth(label, this.vw - 130), this.vx + 8, y + 6, -920071);
      this.button(g, "-", this.vx + this.vw - 116, y + 3, 14, 14, mx, my, false, () -> change.accept(-1));
      String shown = g.plainSubstrByWidth(value, 78);
      this.text(g, shown, this.vx + this.vw - 60 - g.width(shown) / 2, y + 6, accentText());
      this.button(g, "+", this.vx + this.vw - 18, y + 3, 14, 14, mx, my, false, () -> change.accept(1));
      return y + 23;
   }

   private void switchAt(UiCanvas g, String id, boolean on, int x, int y) {
      float goal = on ? 1.0F : 0.0F;
      float now = (Float)this.anim.getOrDefault(id, goal);
      now += (goal - now) * Math.min(1.0F, this.frameDelta * 0.6F);
      this.anim.put(id, now);
      rounded(g, x, y, 22, 10, on ? accent() : -14011838);
      g.roundedOutline(x, y, 22, 10, on ? accentHover() : -12892837);
      rounded(g, x + 1 + Math.round(now * 12.0F), y + 1, 8, 8, -460036);
   }

   public static int[] themeColors() {
      return THEMES[Math.floorMod(Config.get().accent, THEMES.length)];
   }

   private static int accent() {
      return themeColors()[0];
   }

   private static int accentHover() {
      return themeColors()[1];
   }

   private static int accentText() {
      return themeColors()[2];
   }

   private static int selected() {
      return themeColors()[3];
   }

   private int field(UiCanvas g, String label, UiInput b, int y) {
      this.text(g, label, this.vx, y, -6642248);
      y += 11;
      rounded(g, this.vx, y, this.vw, 18, b.isFocused() ? accent() : -13946302);
      rounded(g, this.vx + 1, y + 1, this.vw - 2, 16, -16052717);
      b.setX(this.vx + 6);
      b.setY(y + 5);
      b.setWidth(this.vw - 12);
      b.setVisible(y + 18 > this.vy && y < this.vy + this.vh);
      this.clickable(this.vx, y, this.vw, 18, () -> this.setFocused(b));
      return y + 24;
   }

   private int toggle(UiCanvas g, String label, boolean on, int y, int mx, int my, Runnable action) {
      boolean hov = over(mx, my, this.vx, y, this.vw, 20);
      rounded(g, this.vx, y, this.vw, 20, hov ? -14472648 : -15065302);
      g.roundedOutline(this.vx, y, this.vw, 20, hov ? -12892837 : -13946302);
      this.text(g, label, this.vx + 8, y + 6, -920071);
      this.switchAt(g, label, on, this.vx + this.vw - 30, y + 5);
      this.clickable(this.vx, y, this.vw, 20, action);
      return y + 23;
   }

   private void flash(String msg, int color) {
      this.flash = msg;
      this.flashColor = color;
      this.flashUntil = System.currentTimeMillis() + 4000L;
   }

   private void copyClip(String s) {
      if (this.lastCanvas != null) {
         this.lastCanvas.setClipboard(s);
      } else {
         Minecraft.getInstance().keyboardHandler.setClipboard(s);
      }
   }

   private String pasteClip() {
      return this.lastCanvas != null ? this.lastCanvas.getClipboard() : Minecraft.getInstance().keyboardHandler.getClipboard();
   }

   private void text(UiCanvas g, String s, int x, int y, int color) {
      g.text(s, x, y, color);
   }

   private void renderVirtualInputs(UiCanvas g) {
      for (UiInput b : this.allBoxes()) {
         if (b.isVirtual() && b.isVisible()) {
            boolean masked = !this.showAuthSecrets && this.isMaskedBox(b);
            b.render(g, masked);
         }
      }
   }

   private boolean isMaskedBox(UiInput b) {
      for (AiMenuView.MaskRect m : this.maskedBoxes) {
         if (m.box() == b) {
            return true;
         }
      }

      return false;
   }

   private int paragraph(UiCanvas g, String s, int y, int color) {
      for (String line : this.wrap(s, this.vw, Integer.MAX_VALUE)) {
         this.text(g, line, this.vx, y, color);
         y += 11;
      }

      return y;
   }

   private static boolean over(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   private static void rounded(UiCanvas g, int x, int y, int w, int h, int color) {
      g.rounded(x, y, w, h, color);
   }

   private void clickable(int x, int y, int w, int h, Runnable action) {
      int top = Math.max(y, this.vy);
      int bottom = Math.min(y + h, this.vy + this.vh);
      if (bottom > top) {
         this.hits.add(new AiMenuView.Hit(x, top, w, bottom - top, action));
      }
   }

   private static int btnW(UiCanvas g, String label, int minW) {
      return Math.max(minW, g.width(label) + 12);
   }

   private void button(UiCanvas g, String label, int x, int y, int w, int h, int mx, int my, boolean highlighted, Runnable action) {
      boolean hover = over(mx, my, x, y, w, h);
      rounded(g, x, y, w, h, highlighted ? (hover ? accentHover() : accent()) : (hover ? -14472648 : -14538698));
      g.roundedOutline(x, y, w, h, highlighted ? (hover ? 1728053247 : 872415231) : (hover ? -12892837 : -13946302));
      String shown = g.plainSubstrByWidth(label, w - 4);
      this.text(g, shown, x + (w - g.width(shown)) / 2, y + (h - 8) / 2 + 1, highlighted ? -1 : -920071);
      if (y >= this.py + 30 && !AuthManager.isLocked()) {
         this.clickable(x, y, w, h, action);
      } else {
         this.hits.add(new AiMenuView.Hit(x, y, w, h, action));
      }
   }

   private List<String> wrap(String s, int width, int maxLines) {
      UiCanvas g = this.lastCanvas;
      List<String> out = new ArrayList();
      StringBuilder cur = new StringBuilder();

      for (String word : s.split(" ")) {
         String test = cur.isEmpty() ? word : cur + " " + word;
         if (g.width(test) <= width) {
            cur = new StringBuilder(test);
         } else {
            if (!cur.isEmpty()) {
               out.add(cur.toString());
            }

            cur = new StringBuilder(g.width(word) <= width ? word : g.plainSubstrByWidth(word, width));
         }
      }

      if (!cur.isEmpty()) {
         out.add(cur.toString());
      }

      if (out.size() > maxLines) {
         out = new ArrayList(out.subList(0, maxLines));
         String last = (String)out.get(maxLines - 1);
         out.set(maxLines - 1, g.plainSubstrByWidth(last, width - g.width("...")) + "...");
      }

      return out;
   }

   public boolean mouseClicked(double mx, double my, int button) {
      if (button == 1) {
         this.clickX = mx;
         this.clickY = my;
         AiMenuView.Menu open = this.popup;
         this.popup = null;

         for (int i = this.rhits.size() - 1; i >= 0; i--) {
            AiMenuView.Hit h = (AiMenuView.Hit)this.rhits.get(i);
            if (over(mx, my, h.x(), h.y(), h.w(), h.h())) {
               h.action().run();
               return true;
            }
         }

         return open != null;
      } else {
         if (button == 0) {
            AiMenuView.Menu open = this.popup;
            if (this.contentHeight > this.vh && over(mx, my, this.px + this.pw - 10, this.vy, 8, this.vh)) {
               this.dragging = true;
               this.dragTo(my);
               return true;
            }

            for (int i = this.hits.size() - 1; i >= 0; i--) {
               AiMenuView.Hit h = (AiMenuView.Hit)this.hits.get(i);
               if (over(mx, my, h.x(), h.y(), h.w(), h.h())) {
                  this.setFocused(null);
                  h.action().run();
                  if (this.popup == open) {
                     this.popup = null;
                  }

                  return true;
               }
            }

            this.setFocused(null);
            if (open != null) {
               this.popup = null;
               return true;
            }
         }

         return false;
      }
   }

   public boolean mouseDragged(double my) {
      if (this.dragging) {
         this.dragTo(my);
         return true;
      } else {
         return false;
      }
   }

   public void mouseReleased() {
      this.dragging = false;
   }

   private void dragTo(double my) {
      int i = tab.ordinal();
      float max = Math.max(0, this.contentHeight - this.vh);
      float f = (float)Math.max(0.0, Math.min(1.0, (my - this.vy) / this.vh));
      this.target[i] = this.scroll[i] = f * max;
      if (tab == AiMenuView.Tab.AI) {
         this.stickAssist = f > 0.97F;
      }
   }

   public boolean mouseScrolled(double vertical) {
      this.popup = null;
      int i = tab.ordinal();
      float max = Math.max(0, this.contentHeight - this.vh);
      this.target[i] = (float)Math.max(0.0, Math.min(max, this.target[i] - vertical * 24.0));
      if (tab == AiMenuView.Tab.AI) {
         this.stickAssist = this.target[i] >= max - 1.0F;
      }

      return true;
   }

   public boolean keyPressed(int glfwKey, boolean isEscape, boolean matchesOpenKey) {
      if (this.bindingRestore) {
         if (!isEscape && glfwKey > 0) {
            Config.get().restore_key = glfwKey;
            Config.save();
            this.flash("Кнопка возврата: " + Keys.restoreKeyLabel(), -13315175);
         }

         this.bindingRestore = false;
         return true;
      } else if (this.binding) {
         if (!isEscape && glfwKey > 0) {
            Keys.open.setKey(Type.KEYSYM.getOrCreate(glfwKey));
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
            this.flash("Клавиша сохранена", -13315175);
         }

         this.binding = false;
         return true;
      } else {
         boolean enter = glfwKey == 257 || glfwKey == 335;
         if (enter && this.focusedInput == this.authPassBox) {
            this.submitUnlock();
            return true;
         }

         if (enter && this.focusedInput == this.ask) {
            this.sendToAssistant(Assistant.Mode.CHAT);
            return true;
         }

         if (enter && this.focusedInput == this.askEdit) {
            this.sendToAssistant(Assistant.Mode.EDITOR);
            return true;
         }

         if (enter && this.focusedInput == this.entryEdit && this.editEntry != null) {
            this.saveEntry(this.editEntry, false);
            return true;
         }

         if (enter && this.focusedInput == this.ignorePhraseBox) {
            this.addIgnorePhraseFromBox();
            return true;
         }

         if (!enter || this.focusedInput != this.autoMsgBox && this.focusedInput != this.autoCdBox) {
            if (enter && this.focusedInput == this.autoGlobalCdBox) {
               this.saveAutoGlobalCd();
               return true;
            } else if (!Config.get().safe_mode && this.focusedInput == null && matchesOpenKey) {
               this.onCloseAction.run();
               return true;
            } else {
               return false;
            }
         } else {
            this.submitAutoMsg();
            return true;
         }
      }
   }

   public boolean onAwtKey(int awtKeyCode, boolean ctrl, boolean shift) {
      return this.focusedInput != null && this.focusedInput.isVirtual() ? this.focusedInput.onKey(awtKeyCode, ctrl, shift, this.lastCanvas) : false;
   }

   public void charTyped(char ch) {
      if (this.focusedInput != null && this.focusedInput.isVirtual()) {
         this.focusedInput.onChar(ch);
      }
   }

   public boolean isBinding() {
      return this.binding || this.bindingRestore;
   }

   private record Btn(String label, int w, boolean hi, Runnable action) {
   }

   private record Hit(int x, int y, int w, int h, Runnable action) {
   }

   private record MaskRect(UiInput box, int x, int y, int w, String value, boolean focused) {
   }

   private record Menu(int x, int y, ChatListener.RawLine line) {
   }


   // ================================================================== EvoChat
   // Кланы из чата, проверка клана через меню /statistics, подсветка и таймеры.
   // Всё это — вкладки той же оболочки AiHelper (тот же сайдбар, карточки и ввод).

   /** Кнопки в строку с переносом. */
   /** "1 ч 20 мин" из секунд. */
   private String evoHm(long seconds) {
      long mins = seconds / 60L;
      if (mins <= 0L) return "—";
      if (mins < 60L) return mins + " мин";
      return (mins / 60L) + " ч " + (mins % 60L) + " мин";
   }

   private int evoButtons(UiCanvas g, int y, int mx, int my, String[] labels, Runnable[] actions) {
      int x = this.vx;
      int lineY = y;

      for (int i = 0; i < labels.length; i++) {
         String label = labels[i];
         int w = Math.max(58, g.width(label) + 14);
         if (x + w > this.vx + this.vw) {
            x = this.vx;
            lineY += 18;
         }

         this.button(g, label, x, lineY, w, 15, mx, my, false, actions[i]);
         x += w + 4;
      }

      return lineY + 19;
   }

   /** Строка игрока: ник, клан, уровень, метки и кнопки действий. */
   private int evoPlayerRow(UiCanvas g, ClanPlayer p, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      boolean hov = over(mx, my, this.vx, y, this.vw, 16);
      if (hov) {
         rounded(g, this.vx, y, this.vw, 16, -14472648);
      }

      rounded(g, this.vx + 3, y + 4, 3, 8, cfg.colorFor(p.nick, p.clan, 255));
      this.text(g, p.nick, this.vx + 10, y + 4, -920071);
      if (p.hasClan()) {
         this.text(g, "[" + p.clan + "]", this.vx + 14 + g.width(p.nick), y + 4, EvoConfig.parseHex(cfg.clanColorHex(p.clan), -11714561));
      }

      String right = (p.level > 0 ? "ур." + p.level + " " : "") + (p.verified ? "✓" : (p.online ? "●" : ""));
      if (!right.isBlank()) {
         this.text(g, right, this.vx + this.vw - 8 - g.width(right), y + 4, p.verified ? -13315175 : -6642248);
      }

      this.clickable(this.vx, y, this.vw - 62, 16, () -> ClanChecker.start(List.of(p.nick)));
      this.button(g, "≠", this.vx + this.vw - 58, y + 2, 14, 13, mx, my, false, () -> {
         if (cfg.isEnemy(p.nick)) {
            cfg.enemies.removeIf(n -> n.equalsIgnoreCase(p.nick));
         } else {
            cfg.friends.removeIf(n -> n.equalsIgnoreCase(p.nick));
            cfg.enemies.add(p.nick);
         }

         EvoConfig.save();
      });
      this.button(g, "✓", this.vx + this.vw - 42, y + 2, 14, 13, mx, my, false, () -> {
         if (cfg.isFriend(p.nick)) {
            cfg.friends.removeIf(n -> n.equalsIgnoreCase(p.nick));
         } else {
            cfg.enemies.removeIf(n -> n.equalsIgnoreCase(p.nick));
            cfg.friends.add(p.nick);
         }

         EvoConfig.save();
      });
      this.button(g, "–", this.vx + this.vw - 26, y + 2, 14, 13, mx, my, false, () -> {
         ClanBase.remove(p.nick);
         this.flash(p.nick + " удалён из базы", -278748);
      });
      return y + 17;
   }

   /** Вкладка «Кланы»: список кланов, цвет, состав, быстрые действия. */
   private int drawEvoClans(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      y = this.paragraph(
         g,
         "Игроки и кланы собираются из чата: мод читает ник и [клан] рядом с ним. "
            + "Клик по строке выбирает клан, клик по цветному квадрату меняет цвет клана.",
         y,
         -6642248
      );
      y = this.field(g, "Поиск по нику или клану", this.clanSearch, y);
      Map<String, Integer> clans = ClanBase.clans();
      this.text(g, "Кланы (" + clans.size() + ")", this.vx, y, accentText());
      y += 12;
      if (clans.isEmpty()) {
         return this.paragraph(g, "Пока пусто — дождитесь сообщений игроков в чате. Формат: «Ник [Клан]: текст».", y, -10194810);
      } else {
         for (Entry<String, Integer> e : clans.entrySet()) {
            String clan = (String)e.getKey();
            boolean selected = clan.equalsIgnoreCase(cfg.selected_clan);
            boolean hov = over(mx, my, this.vx, y, this.vw, 16);
            if (hov || selected) {
               rounded(g, this.vx, y, this.vw, 16, hov ? -14472648 : -15065302);
            }

            rounded(g, this.vx + 4, y + 4, 8, 8, EvoConfig.parseHex(cfg.clanColorHex(clan), -11714561));
            this.text(g, clan, this.vx + 16, y + 4, selected ? accentText() : -920071);
            String right = e.getValue() + " чел.";
            this.text(g, right, this.vx + this.vw - 8 - g.width(right), y + 4, -6642248);
            this.clickable(this.vx, y, this.vw, 16, () -> {
               cfg.selected_clan = selected ? "" : clan;
               EvoConfig.save();
               this.flash(selected ? "Клан снят с выбора" : "Выбран клан " + clan, -13315175);
            });
            this.clickable(this.vx + 2, y + 2, 12, 12, () -> {
               String next = EvoConfig.nextColor(cfg.clanColorHex(clan));
               cfg.clan_colors.put(clan, next);
               EvoConfig.save();
               this.flash("Цвет клана " + clan + ": " + next, -13315175);
            });
            y += 17;
         }

         String clan = cfg.selected_clan;
         if (clan == null || clan.isBlank()) {
            y = this.paragraph(g, "Выберите клан, чтобы проверить его, увидеть состав и повесить на него цвет.", y + 4, -10194810);
         } else {
            List<ClanPlayer> players = ClanBase.clan(clan);
            y += 6;
            this.text(g, "Состав " + clan + " (" + players.size() + ")", this.vx, y, accentText());
            y += 12;
            y = this.evoButtons(
               g,
               y,
               mx,
               my,
               new String[]{"Проверить клан", "Скопировать", "Врагами"},
               new Runnable[]{
                  ClanChecker::startSelected,
                  () -> {
                     this.copyClip(ClanBase.roster(clan));
                     this.flash("Состав скопирован", -13315175);
                  },
                  () -> {
                     for (ClanPlayer p : players) {
                        if (!cfg.isEnemy(p.nick)) {
                           cfg.enemies.add(p.nick);
                        }
                     }

                     EvoConfig.save();
                     this.flash("Клан " + clan + " добавлен во враги", -298619);
                  }
               }
            );
            String filter = this.clanSearchText == null ? "" : this.clanSearchText.toLowerCase(Locale.ROOT);

            for (ClanPlayer p : players) {
               if (!filter.isBlank() && !p.nick.toLowerCase(Locale.ROOT).contains(filter)) {
                  continue;
               }

               y = this.evoPlayerRow(g, p, y, mx, my);
            }
         }

         y += 6;
         y = this.field(g, "Игнорировать ники (через запятую)", this.ignoreNicksBox, y);
         y = this.paragraph(g, "Эти ники не попадают в базу и не подсвечиваются.", y, -10194810);
         return y;
      }
   }

   /** Вкладка «Проверка»: /statistics по очереди, сверка клана с базой. */
   private int drawEvoCheck(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      y = this.paragraph(
         g,
         "Мод по очереди отправляет команду статистики, ждёт открывшееся меню и читает из него ник, клан и уровень. "
            + "Клан сравнивается с базой: не совпало — запись обновляется и приходит уведомление.",
         y,
         -6642248
      );
      y = this.field(g, "Команда статистики ({nick} — ник игрока)", this.statsCmdBox, y);
      y = this.stepper(
         g,
         "Таймаут меню, сек",
         String.valueOf(cfg.stats_timeout_sec),
         y,
         mx,
         my,
         d -> {
            cfg.stats_timeout_sec = Math.max(2, Math.min(30, cfg.stats_timeout_sec + d));
            EvoConfig.save();
         }
      );
      y = this.stepper(
         g,
         "Пауза между запросами, мс",
         String.valueOf(cfg.check_delay_ms),
         y,
         mx,
         my,
         d -> {
            cfg.check_delay_ms = Math.max(200, Math.min(5000, cfg.check_delay_ms + d * 100));
            EvoConfig.save();
         }
      );
      boolean recheck = cfg.clan_recheck;
      y = this.toggle(g, "Перепроверять клан по меню", recheck, y, mx, my, () -> {
         cfg.clan_recheck = !recheck;
         EvoConfig.save();
      });
      boolean report = cfg.report_mismatch;
      y = this.toggle(g, "Сообщать о расхождениях", report, y, mx, my, () -> {
         cfg.report_mismatch = !report;
         EvoConfig.save();
      });
      y += 4;
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Проверить клан", "Проверить всех", "Стоп"},
         new Runnable[]{
            ClanChecker::startSelected,
            () -> ClanChecker.start(ClanBase.all().stream().map(p -> p.nick).toList()),
            ClanChecker::stop
         }
      );
      this.text(g, "Статус: " + ClanChecker.status(), this.vx, y, ClanChecker.running() ? -278748 : -6642248);
      y += 12;
      this.text(
         g,
         "Клан для проверки: " + (cfg.selected_clan == null || cfg.selected_clan.isBlank() ? "вся база" : cfg.selected_clan),
         this.vx,
         y,
         -6642248
      );
      y += 12;
      this.text(g, "Результаты (" + ClanChecker.results().size() + ")", this.vx, y, accentText());
      y += 12;
      if (ClanChecker.results().isEmpty()) {
         y = this.paragraph(g, "Пока пусто. Запустите проверку — результаты появятся здесь.", y, -10194810);
      } else {
         int shown = 0;

         for (ClanChecker.Result r : ClanChecker.results()) {
            int color = !r.answered() ? -6642248 : (r.mismatch() ? -298619 : -13315175);
            this.text(g, g.plainSubstrByWidth(r.text(), this.vw), this.vx, y, color);
            y += 11;
            if (++shown >= 40) {
               break;
            }
         }
      }

      y += 8;
      this.text(g, "Обновления мода", this.vx, y, accentText());
      y += 12;
      y = this.field(g, "Репозиторий релизов (owner/repo)", this.repoBox, y);
      y = this.paragraph(
         g,
         "Версия " + Updater.currentVersion()
            + (Updater.latestVersion().isBlank() ? "" : " → " + Updater.latestVersion())
            + ". "
            + Updater.status(),
         y,
         -6642248
      );
      return this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Проверить", "Скачать", "Страница релиза"},
         new Runnable[]{
            () -> Updater.checkNow(false),
            Updater::downloadStaged,
            () -> {
               if (!Updater.openReleasePage()) {
                  this.flash("Не удалось открыть страницу релиза", -298619);
               }
            }
         }
      );
   }

   /** Вкладка «Подсветка»: цвета кланов, враги/союзники и паник-мод. */
   private int drawEvoHighlight(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      boolean on = cfg.highlight;
      y = this.toggle(g, "Подсветка включена", on, y, mx, my, () -> {
         cfg.highlight = !on;
         EvoConfig.save();
      });
      boolean players = cfg.highlight_players;
      y = this.toggle(g, "Рамка вокруг модели игрока", players, y, mx, my, () -> {
         cfg.highlight_players = !players;
         EvoConfig.save();
      });
      y = this.paragraph(
         g,
         "Сквозь стены нельзя: рамка всегда рисуется с тестом глубины, за блоком игрока не видно. Опции нет.",
         y,
         -6642248
      );
      y = this.stepper(
         g,
         "Прозрачность, %",
         String.valueOf(cfg.highlight_alpha),
         y,
         mx,
         my,
         d -> {
            cfg.highlight_alpha = Math.max(0, Math.min(100, cfg.highlight_alpha + d * 5));
            EvoConfig.save();
         }
      );
      y = this.stepper(
         g,
         "Радиус, блоков (0 = весь мир)",
         String.valueOf(cfg.highlight_range),
         y,
         mx,
         my,
         d -> {
            cfg.highlight_range = Math.max(0, Math.min(256, cfg.highlight_range + d * 8));
            EvoConfig.save();
         }
      );
      String clan = cfg.selected_clan;
      if (clan != null && !clan.isBlank()) {
         this.text(g, "Цвет клана " + clan, this.vx, y, accentText());
         y += 12;
         String current = EvoConfig.toHex(EvoConfig.parseHex(cfg.clanColorHex(clan), -11714561));
         int x = this.vx;

         for (String hex : EvoConfig.PALETTE) {
            rounded(g, x, y, 12, 12, EvoConfig.parseHex(hex, -11714561));
            if (current.equalsIgnoreCase(hex)) {
               g.roundedOutline(x - 1, y - 1, 14, 14, -1);
            }

            this.clickable(x, y, 14, 14, () -> {
               cfg.clan_colors.put(clan, hex);
               EvoConfig.save();
               this.flash("Цвет клана " + clan + " → " + hex, -13315175);
            });
            x += 16;
            if (x > this.vx + this.vw - 16) {
               x = this.vx;
               y += 16;
            }
         }

         y += 18;
      } else {
         y = this.paragraph(g, "Выберите клан во вкладке «Кланы» — здесь появится палитра его цвета.", y, -10194810);
      }

      y = this.paragraph(g, "Врагов: " + cfg.enemies.size() + " · союзников: " + cfg.friends.size()
         + ". Людей помечайте кнопками ≠ / ✓ в списке игроков.", y, -6642248);
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Очистить врагов", "Очистить союзников"},
         new Runnable[]{
            () -> {
               cfg.enemies.clear();
               EvoConfig.save();
               this.flash("Список врагов очищен", -13315175);
            },
            () -> {
               cfg.friends.clear();
               EvoConfig.save();
               this.flash("Список союзников очищен", -13315175);
            }
         }
      );
      y += 4;
      boolean panic = Config.get().safe_mode;
      y = this.toggle(g, "Паник-мод: скрыть всё (меню остаётся на клавише)", panic, y, mx, my, () -> {
         if (Config.get().safe_mode) {
            PanicMode.restore(Minecraft.getInstance());
         } else {
            PanicMode.activate();
         }
      });
      return this.paragraph(
         g,
         panic
            ? "Паник-мод включён: подсветка, парсинг и проверки выключены. Меню открывается по клавише J."
            : "Паник-мод выключает подсветку, парсинг чата и проверки, но меню по клавише J остаётся.",
         y,
         panic ? -298619 : -10194810
      );
   }

   /** Под-вкладки раздела «ИИ». */
   private enum AiSub {
      KEYS("Ключи"),
      PROMPT("Промт"),
      CHAT("Чат"),
      SETUP("Настройки");

      final String title;

      AiSub(String title) {
         this.title = title;
      }
   }

   /** Раздел «ИИ»: ключи, промт, чат и настройки в одном месте. */
   private int drawEvoAI(UiCanvas g, int y, int mx, int my) {
      AiSub[] subs = AiSub.values();
      int w = (this.vw - (subs.length - 1) * 4) / subs.length;
      for (int i = 0; i < subs.length; i++) {
         AiSub sub = subs[i];
         this.button(g, sub.title, this.vx + i * (w + 4), y, w, 15, mx, my, aiSub == sub, () -> aiSub = sub);
      }
      y += 21;
      return switch (aiSub) {
         case KEYS -> this.drawAis(g, y, mx, my);
         case PROMPT -> this.drawEvoPrompt(g, y, mx, my);
         case CHAT -> this.drawAssist(g, y, mx, my, Assistant.Mode.CHAT);
         case SETUP -> this.drawEvoAiSetup(g, y, mx, my);
      };
   }

   /** Окно своего промта. */
   private int drawEvoPrompt(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      y = this.paragraph(
         g,
         "Твой промт добавляется к инструкции нейросети — и в чате, и в разборе кланов. Пусто = встроенные правила.",
         y,
         GREY
      );
      y = this.field(g, "Промт", this.aiPromptBox, y);
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Аналитик кланов", "Тактик", "Кратко", "Очистить"},
         new Runnable[]{
            () -> this.setPrompt("""
               Ты аналитик кланов в Minecraft. Смотри на часы активности, среднее время в сети,
               частоту проверок и совпадение клана. Вывод: когда клан активен, сколько их обычно
               в сети, кто выпадает, когда заходить и чего избегать. Только факты из данных.
               """),
            () -> this.setPrompt("""
               Ты разбираешь клан как противник. По активности и составу предложи тактику:
               время захода, порядок целей, где ловить по одному, когда отступать.
               Коротко, пунктами, без общих слов.
               """),
            () -> this.setPrompt("Отвечай кратко: 5 пунктов максимум, без вступлений и без повторов вопроса."),
            () -> this.setPrompt("")
         }
      );
      y += 4;
      if (cfg.ai_prompt == null || cfg.ai_prompt.isBlank()) {
         y = this.paragraph(g, "Сейчас работают встроенные правила: активность по часам, слабые часы, тактика.", y, DIM);
      } else {
         this.text(g, "Сейчас в работе:", this.vx, y, accentText());
         y += 11;

         for (String line : this.wrap(cfg.ai_prompt, this.vw, 12)) {
            this.text(g, line, this.vx, y, WHITE);
            y += 10;
         }

         y += 2;
      }

      return this.paragraph(g, "Промт хранится в config/aihelper/evo.json и уходит только в твою нейросеть.", y, DIM);
   }

   private void setPrompt(String text) {
      EvoConfig.get().ai_prompt = text;
      EvoConfig.save();
      this.aiPromptBox.setValue(text == null ? "" : text);
      this.flash(text == null || text.isBlank() ? "Промт очищен (встроенные правила)" : "Промт сохранён", -13315175);
   }

   /** Настройки ИИ и сбора статистики. */
   private int drawEvoAiSetup(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      y = this.toggle(g, "Передавать ИИ базу кланов (факты вместо догадок)", cfg.ai_use_clans, y, mx, my, () -> {
         cfg.ai_use_clans = !cfg.ai_use_clans;
         EvoConfig.save();
      });
      y = this.toggle(g, "Сначала думать, потом отвечать", cfg.ai_think, y, mx, my, () -> {
         cfg.ai_think = !cfg.ai_think;
         EvoConfig.save();
      });
      y = this.toggle(g, "Отвечать кратко", cfg.ai_short, y, mx, my, () -> {
         cfg.ai_short = !cfg.ai_short;
         EvoConfig.save();
      });
      y = this.stepper(g, "Лимит разбора, символов", String.valueOf(cfg.ai_max_chars), y, mx, my, d -> {
         cfg.ai_max_chars = Math.max(200, Math.min(6000, cfg.ai_max_chars + d * 200));
         EvoConfig.save();
      });
      y = this.stepper(g, "Снимать присутствие каждые, сек", String.valueOf(cfg.presence_scan_sec), y, mx, my, d -> {
         cfg.presence_scan_sec = Math.max(2, Math.min(60, cfg.presence_scan_sec + d * 1));
         EvoConfig.save();
      });
      y += 4;
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Сбросить разборы", "Сбросить статистику"},
         new Runnable[]{
            () -> {
               cfg.clan_tactics.clear();
               EvoConfig.save();
               this.flash("Разборы кланов удалены", -13315175);
            },
            () -> {
               ClanPresence.reset("");
               this.flash("Статистика присутствия обнулена", -13315175);
            }
         }
      );
      return this.paragraph(g, "Ключи и модели — в окне «Ключи». Присутствие считается по таб-листу и проверкам.", y + 4, DIM);
   }

   /** «База»: все игроки списком, поиск, сортировка, экспорт. */
   private int drawEvoBase(UiCanvas g, int y, int mx, int my) {
      y = this.field(g, "Поиск по нику или клану", this.baseSearch, y);
      int w3 = (this.vw - 8) / 3;
      this.button(g, this.baseByClan ? "Сортировка: клан" : "Сортировка: онлайн", this.vx, y, w3, 15, mx, my, false, () -> this.baseByClan = !this.baseByClan);
      this.button(g, "Экспорт", this.vx + w3 + 4, y, w3, 15, mx, my, false, () -> {
         this.copyClip(ClanBase.exportClans());
         this.flash("Список кланов скопирован", -13315175);
      });
      this.button(g, "Очистить базу", this.vx + 2 * (w3 + 4), y, w3, 15, mx, my, false, () -> {
         ClanBase.clear();
         this.flash("База очищена", -298619);
      });
      y += 21;
      String query = this.baseSearchText == null ? "" : this.baseSearchText.trim().toLowerCase(Locale.ROOT);
      List<ClanPlayer> list = new ArrayList<>();
      for (ClanPlayer p : ClanBase.all()) {
         if (query.isEmpty()
            || p.nick.toLowerCase(Locale.ROOT).contains(query)
            || (p.clan != null && p.clan.toLowerCase(Locale.ROOT).contains(query))) {
            list.add(p);
         }
      }
      if (this.baseByClan) {
         list.sort((a, b) -> {
            int c = a.clanOrDash().compareToIgnoreCase(b.clanOrDash());
            return c != 0 ? c : a.nick.compareToIgnoreCase(b.nick);
         });
      } else {
         list.sort((a, b) -> Long.compare(b.onlineSeconds, a.onlineSeconds));
      }
      this.text(g, "Записей: " + list.size() + " из " + ClanBase.all().size(), this.vx, y, GREY);
      y += 12;
      if (list.isEmpty()) {
         return this.paragraph(g, "Пусто. Игроки появляются из чата, проверок и редактора.", y, DIM);
      }
      int shown = 0;

      for (ClanPlayer p : list) {
         if (shown++ >= 60) {
            this.paragraph(g, "…и ещё " + (list.size() - 60) + " записей — уточните поиск", y, DIM);
            break;
         }
         rounded(g, this.vx, y, this.vw, 28, -15065302);
         this.text(g, g.plainSubstrByWidth(p.nick, this.vw - 130), this.vx + 7, y + 5, p.online ? -13315175 : WHITE);
         String line2 = p.clanOrDash() + " · ур." + p.level + " · " + p.onlineText() + " · проверок " + p.checks + " · " + p.lastSeenText();
         this.text(g, g.plainSubstrByWidth(line2, this.vw - 130), this.vx + 7, y + 16, GREY);
         this.button(g, "Править", this.vx + this.vw - 118, y + 7, 56, 14, mx, my, false, () -> this.loadEditor(p));
         this.button(g, "Удалить", this.vx + this.vw - 59, y + 7, 52, 14, mx, my, false, () -> {
            ClanBase.remove(p.nick);
            this.flash("Удалён: " + p.nick, -298619);
         });
         y += 31;
      }

      return y;
   }

   /** «Редактор»: ручная правка записи. */
   private int drawEvoEditor(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      y = this.paragraph(g, "Ручная правка базы: ник, клан, уровень, заметка. Пустой ник — новая запись.", y, GREY);
      y = this.field(g, "Ник", this.editNick, y);
      y = this.field(g, "Клан (пусто — без клана)", this.editClan, y);
      y = this.field(g, "Уровень", this.editLevel, y);
      y = this.field(g, "Заметка", this.editNote, y);
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Сохранить", "Новая", "Удалить", "Враг", "Союзник"},
         new Runnable[]{
            this::saveEditor,
            () -> {
               this.editTarget = "";
               this.editNick.setValue("");
               this.editClan.setValue("");
               this.editLevel.setValue("1");
               this.editNote.setValue("");
               this.flash("Новая запись", -6642248);
            },
            () -> {
               String nick = this.editNick.getValue().trim();
               if (nick.isEmpty()) {
                  this.flash("Укажите ник", -278748);
               } else {
                  ClanBase.remove(nick);
                  this.flash("Удалён: " + nick, -298619);
               }
            },
            () -> this.toggleMark(cfg.enemies, "врага"),
            () -> this.toggleMark(cfg.friends, "союзника")
         }
      );
      y += 6;
      String nick = this.editNick.getValue().trim();
      ClanPlayer p = nick.isEmpty() ? null : ClanBase.get(nick);
      if (p == null) {
         return this.paragraph(g, "Запись не выбрана. Можно набить ник и нажать «Сохранить» — создам.", y, DIM);
      }
      rounded(g, this.vx, y, this.vw, 58, -15065302);
      this.text(g, p.nick + (p.verified ? "  ✓ клан подтверждён" : ""), this.vx + 8, y + 6, accentText());
      this.text(g, "Клан: " + p.clanOrDash() + " · ур." + p.level + " · источник: " + p.source, this.vx + 8, y + 17, WHITE);
      this.text(g, "В сети: " + p.onlineText() + " · проверок " + p.checks + " · " + p.lastSeenText(), this.vx + 8, y + 27, GREY);
      this.text(g, "Лучшие часы: " + p.bestHours(), this.vx + 8, y + 37, GREY);
      this.text(
         g,
         (cfg.enemies.contains(p.nick) ? "враг" : "") + (cfg.friends.contains(p.nick) ? "  союзник" : ""),
         this.vx + 8,
         y + 47,
         -278748
      );
      y += 64;
      return this.paragraph(g, "Значения из меню статистики перезапишут ручные — так и задумано.", y, DIM);
   }

   private void loadEditor(ClanPlayer p) {
      this.editTarget = p.nick;
      this.editNick.setValue(p.nick);
      this.editClan.setValue(p.clan == null ? "" : p.clan);
      this.editLevel.setValue(String.valueOf(p.level));
      this.editNote.setValue(p.note == null ? "" : p.note);
      this.setTab(AiMenuView.Tab.EDITOR);
   }

   private void saveEditor() {
      String nick = this.editNick.getValue().trim();
      if (nick.isEmpty()) {
         this.flash("Укажите ник", -278748);
         return;
      }
      String clan = this.editClan.getValue().trim();
      int level = 1;
      try {
         level = Integer.parseInt(this.editLevel.getValue().trim());
      } catch (Exception ignored) {
      }
      ClanPlayer p = ClanBase.see(nick, clan, Math.max(1, level), "вручную");
      if (p != null) {
         p.note = this.editNote.getValue().trim();
         p.verified = false;
      }
      ClanBase.requestSave();
      this.editTarget = nick;
      this.flash("Сохранено: " + nick + (clan.isBlank() ? "" : " → " + clan), -13315175);
   }

   private void toggleMark(List<String> list, String what) {
      String nick = this.editNick.getValue().trim();
      if (nick.isEmpty()) {
         this.flash("Укажите ник", -278748);
         return;
      }
      if (list.remove(nick)) {
         this.flash(nick + " больше не " + what, -6642248);
      } else {
         list.add(nick);
         this.flash(nick + " отмечен как " + what, -13315175);
      }
      EvoConfig.save();
   }

   /** «Статистика»: клан, активность по часам и разбор от ИИ. */
   private int drawEvoStats(UiCanvas g, int y, int mx, int my) {
      Map<String, Integer> clans = ClanBase.clans();
      List<Entry<String, Integer>> top = new ArrayList<>(clans.entrySet());
      top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
      this.text(g, "Клан", this.vx, y, GREY);
      y += 12;
      int x = this.vx;
      int rowH = 15;

      for (int i = 0; i <= top.size() && i <= 9; i++) {
         String name = i == 0 ? "" : top.get(i - 1).getKey();
         String label = i == 0 ? "вся база" : name + " " + top.get(i - 1).getValue();
         int w = Math.max(56, g.width(label) + 12);
         if (x + w > this.vx + this.vw) {
            x = this.vx;
            y += rowH + 3;
         }
         this.button(g, label, x, y, w, rowH, mx, my, name.equalsIgnoreCase(this.statsClan), () -> this.statsClan = name);
         x += w + 4;
      }
      y += rowH + 8;
      String clan = this.statsClan;
      String title = ClanAnalyst.shortName(clan);
      int players = ClanPresence.players(clan).size();
      long[] hours = ClanPresence.hourTotals(clan);
      long total = 0L;
      long peak = 0L;
      int peakHour = -1;

      for (int i = 0; i < 24; i++) {
         total += hours[i];
         if (hours[i] > peak) {
            peak = hours[i];
            peakHour = i;
         }
      }

      rounded(g, this.vx, y, this.vw, 46, -15065302);
      this.text(g, title + " · игроков " + players + " · в сети сейчас " + ClanPresence.onlineCount(clan), this.vx + 8, y + 6, accentText());
      this.text(g, "Суммарно в сети: " + this.evoHm(total) + " · проверок: " + ClanPresence.totalChecks(clan), this.vx + 8, y + 17, WHITE);
      this.text(
         g,
         "Средний интервал проверки: " + ClanPresence.intervalText(ClanPresence.avgCheckIntervalSec(clan))
            + " · видели: " + ClanPresence.agoText(ClanPresence.lastSeenAny(clan)),
         this.vx + 8,
         y + 27,
         GREY
      );
      this.text(
         g,
         peakHour < 0 ? "Активность: пока нет данных" : "Пик: " + ClanPresence.hourRange(peakHour) + " (" + this.evoHm(peak) + ")",
         this.vx + 8,
         y + 37,
         peakHour < 0 ? DIM : -13315175
      );
      y += 52;
      int bars = 24;
      int bw = Math.max(4, (this.vw - 12) / bars);
      int base = y + 30;
      this.text(g, "Активность по часам", this.vx, y - 8, GREY);

      for (int i = 0; i < bars; i++) {
         int h = peak <= 0L ? 1 : Math.max(1, Math.round((float) hours[i] / (float) peak * 28.0F));
         int bx = this.vx + i * bw;
         rounded(g, bx, base - h, bw - 1, h, i == peakHour ? accent() : -14538698);
      }
      this.text(g, "00", this.vx, base + 3, DIM);
      this.text(g, "12", this.vx + this.vw / 2 - 4, base + 3, DIM);
      this.text(g, "23", this.vx + this.vw - 8, base + 3, DIM);
      y = base + 14;
      String result = ClanAnalyst.result(clan);
      String error = ClanAnalyst.error(clan);
      boolean busy = ClanAnalyst.running(clan);
      this.button(g, busy ? "ИИ думает..." : "Разобрать через ИИ", this.vx, y, 140, 16, mx, my, !busy, () -> {
         if (!busy) ClanAnalyst.analyze(clan);
      });
      this.button(g, "Скопировать", this.vx + 144, y, 82, 16, mx, my, false, () -> {
         this.copyClip(ClanPresence.report(clan));
         this.flash("Отчёт скопирован", -13315175);
      });
      this.button(g, "Сброс", this.vx + 230, y, 54, 16, mx, my, false, () -> {
         ClanAnalyst.clear(clan);
         ClanPresence.reset(clan);
         this.flash("Статистика клана обнулена", -298619);
      });
      y += 22;
      if (!error.isEmpty()) {
         y = this.paragraph(g, error, y, -298619);
      }
      if (result.isEmpty()) {
         return this.paragraph(
            g,
            busy
               ? "Отправил данные нейросети, жду разбор."
               : "Разбора пока нет. Кнопка выше отдаёт ИИ факты: часы активности, время в сети, частоту проверок, состав.",
            y,
            DIM
         );
      }
      rounded(g, this.vx, y, this.vw, 1, -13946302);
      y += 6;
      for (String line : this.wrap(result, this.vw, 200)) {
         this.text(g, line, this.vx, y, WHITE);
         y += 10;
      }
      return this.paragraph(g, "Активность в сети: " + ClanPresence.agoText(ClanPresence.lastSeenAny(clan)), y + 2, DIM);
   }

   /** «Обмен»: передать базу другому игроку и принять чужую. */
   private int drawEvoShare(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      String id = ClanShare.deviceId();
      String name = ClanShare.deviceName();
      rounded(g, this.vx, y, this.vw, 40, -15065302);
      this.text(g, "Моё устройство", this.vx + 8, y + 6, accentText());
      this.text(g, "ID: " + id, this.vx + 8, y + 17, WHITE);
      this.text(g, g.plainSubstrByWidth("Имя: " + name + " · записей в базе: " + ClanBase.all().size(), this.vw - 16), this.vx + 8, y + 27, GREY);
      y += 46;
      y = this.field(g, "Имя устройства (так тебя увидят другие)", this.deviceNameBox, y);
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Копировать ID", "Собрать код: вся база", "Собрать код: клан"},
         new Runnable[]{
            () -> {
               this.copyClip(id);
               this.flash("ID скопирован: " + id, -13315175);
            },
            () -> this.buildShare(""),
            () -> {
               String clan = cfg.selected_clan;
               if (clan == null || clan.isBlank()) {
                  this.flash("Сначала выберите клан во вкладке «Кланы»", -278748);
               } else {
                  this.buildShare(clan);
               }
            }
         }
      );
      y += 4;
      y = this.paragraph(g, "Код собирается у тебя на компьютере и никуда не уходит. Скинь его в ЛС/дискорд — второй игрок вставит ниже и получит базу.", y, DIM);
      if (this.shareOutText != null && !this.shareOutText.isBlank()) {
         rounded(g, this.vx, y, this.vw, 26, -15065302);
         this.text(g, "Готов код: " + this.shareOutText.length() + " символов", this.vx + 8, y + 5, -13315175);
         this.text(g, "Скопирован в буфер обмена — вставляй куда угодно", this.vx + 8, y + 16, GREY);
         this.button(g, "Скопировать", this.vx + this.vw - 82, y + 5, 76, 15, mx, my, false, () -> {
            this.copyClip(this.shareOutText);
            this.flash("Код скопирован", -13315175);
         });
         y += 32;
      }
      y = this.field(g, "Код для передачи", this.shareOut, y);
      this.text(g, "Принять чужую базу", this.vx, y + 2, accentText());
      y += 14;
      y = this.field(g, "Вставьте код от игрока (Ctrl+V)", this.shareIn, y);
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Импортировать", "Очистить поле"},
         new Runnable[]{
            () -> {
               ClanShare.Result r = ClanShare.importCode(this.shareInText);
               this.shareResult = r.message();
               this.flash(r.message(), r.ok() ? -13315175 : -298619);
               if (r.ok()) this.shareIn.setValue("");
            },
            () -> {
               this.shareIn.setValue("");
               this.shareResult = "";
            }
         }
      );
      if (this.shareResult != null && !this.shareResult.isBlank()) {
         y = this.paragraph(g, this.shareResult, y, this.shareResult.startsWith("Принято") ? -13315175 : -298619);
      }
      y = this.toggle(g, "Передавать статистику присутствия", cfg.share_presence, y, mx, my, () -> {
         cfg.share_presence = !cfg.share_presence;
         EvoConfig.save();
      });
      y = this.toggle(g, "Передавать заметки", cfg.share_notes, y, mx, my, () -> {
         cfg.share_notes = !cfg.share_notes;
         EvoConfig.save();
      });
      y += 4;
      this.text(g, "Журнал обменов", this.vx, y, GREY);
      y += 12;
      if (cfg.shares == null || cfg.shares.isEmpty()) {
         return this.paragraph(g, "Пока пусто.", y, DIM);
      }
      int i = 0;

      for (EvoConfig.Share sh : new ArrayList<>(cfg.shares)) {
         if (i++ >= 8) break;
         String line = ("in".equals(sh.dir) ? "получено от " : "отдано · ") + sh.name + " · " + sh.players + " записей · " + ClanPresence.agoText(sh.at);
         this.text(g, g.plainSubstrByWidth(line, this.vw), this.vx, y, "in".equals(sh.dir) ? WHITE : GREY);
         y += 10;
      }

      return y;
   }

   /** Сборка кода и копирование в буфер. */
   private void buildShare(String clan) {
      String code = ClanShare.export(clan);
      this.shareOutText = code;
      this.shareOut.setValue(code);
      this.copyClip(code);
      this.flash("Код собран: " + code.length() + " символов, скопирован", -13315175);
   }

   /** Дашборд: сводка по моду и быстрые переходы. */
   private int drawEvoOverview(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      boolean panic = Config.get().safe_mode;
      String ver = Updater.currentVersion();
      int total = ClanBase.all().size();
      int clans = ClanBase.clans().size();
      int checked = ClanChecker.done();
      int all = ClanChecker.total();
      int bad = ClanChecker.mismatches();
      int timers = ClanTimers.runningCount();
      int enemies = cfg.enemies.size();
      boolean working = ClanChecker.running();
      rounded(g, this.vx, y, this.vw, 44, -15065302);
      this.text(g, "EvoHelper · v" + ver, this.vx + 10, y + 8, -920071);
      String state = panic ? "паник-мод: всё выключено" : (cfg.active() ? "работает" : "выключено в настройках");
      this.text(g, state, this.vx + 10, y + 20, panic ? -298619 : (cfg.active() ? -13315175 : -6642248));
      this.text(g, "игроков " + total + " · кланов " + clans, this.vx + 10, y + 31, -6642248);
      String up = Updater.hasStaged() ? "обновление скачано" : (Updater.hasUpdate() ? "есть новая версия" : "версия свежая");
      this.text(g, up, this.vx + this.vw - 10 - g.width(up), y + 8, Updater.hasUpdate() || Updater.hasStaged() ? -278748 : -6642248);
      y += 50;
      int tw = (this.vw - 8) / 2;
      int th = 34;
      String[][] tiles = new String[][]{
         {"Проверка", working ? checked + " / " + all : "не идёт", bad > 0 ? "расхождений: " + bad : "всё совпадает"},
         {"Таймеры", timers > 0 ? timers + " активных" : "нет активных", "врагов: " + enemies},
      };
      for (int t = 0; t < tiles.length; t++) {
         int tx = this.vx + t * (tw + 8);
         rounded(g, tx, y, tw, th, -15065302);
         this.text(g, tiles[t][0], tx + 8, y + 6, accentText());
         this.text(g, g.plainSubstrByWidth(tiles[t][1], tw - 16), tx + 8, y + 18, -920071);
         this.text(g, g.plainSubstrByWidth(tiles[t][2], tw - 16), tx + 8, y + 26, bad > 0 && t == 0 ? -278748 : -6642248);
      }
      y += th + 10;
      this.text(g, "Быстрый переход", this.vx, y, -6642248);
      y += 12;
      int bw = (this.vw - 8) / 3;
      int row = y;
      this.button(g, "Кланы", this.vx, row, bw, 16, mx, my, false, () -> this.setTab(AiMenuView.Tab.CLANS));
      this.button(g, "ИИ", this.vx + bw + 4, row, bw, 16, mx, my, false, () -> this.setTab(AiMenuView.Tab.AI));
      this.button(g, "Статистика", this.vx + 2 * (bw + 4), row, bw, 16, mx, my, false, () -> this.setTab(AiMenuView.Tab.STATS));
      row += 20;
      this.button(g, "Проверка", this.vx, row, bw, 16, mx, my, false, () -> this.setTab(AiMenuView.Tab.CHECK));
      this.button(g, "Подсветка", this.vx + bw + 4, row, bw, 16, mx, my, false, () -> this.setTab(AiMenuView.Tab.HIGHLIGHT));
      this.button(g, "Таймеры", this.vx + 2 * (bw + 4), row, bw, 16, mx, my, false, () -> this.setTab(AiMenuView.Tab.TIMERS));
      y = row + 24;
      y = this.toggle(g, "Паник-мод (скрыть всё, меню остаётся на J)", panic, y, mx, my, () -> {
         if (Config.get().safe_mode) {
            PanicMode.restore(Minecraft.getInstance());
         } else {
            PanicMode.activate();
         }
      });
      y = this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Проверить обновления", "Страница релиза"},
         new Runnable[]{
            () -> Updater.checkNow(false),
            () -> Updater.openReleasePage()
         }
      );
      y += 4;
      java.util.List<ClanChecker.Result> res = ClanChecker.results();
      if (res.isEmpty()) {
         y = this.paragraph(g, "Проверка ещё не запускалась: «Проверка» → «Проверить выбранный клан».", y, -6642248);
      } else {
         for (ClanChecker.Result r : res.subList(Math.max(0, res.size() - 4), res.size())) {
            y = this.paragraph(g, r.text(), y, r.mismatch() ? -278748 : -6642248);
         }
      }
      return this.paragraph(g, "Клавиши: J — меню, F6 — паник-мод. Подсветка сквозь стены запрещена.", y, -10194810);
   }

   /** Вкладка «Таймеры»: обратный отсчёт ивентов. */
   private int drawEvoTimers(UiCanvas g, int y, int mx, int my) {
      EvoConfig cfg = EvoConfig.get();
      boolean on = cfg.timers;
      y = this.toggle(g, "Таймеры включены", on, y, mx, my, () -> {
         cfg.timers = !on;
         EvoConfig.save();
      });
      y += 2;
      List<EvoConfig.Timer> timers = ClanTimers.list();

      for (EvoConfig.Timer t : timers) {
         boolean hov = over(mx, my, this.vx, y, this.vw, 16);
         if (hov) {
            rounded(g, this.vx, y, this.vw, 16, -14472648);
         }

         rounded(g, this.vx + 3, y + 4, 3, 8, EvoConfig.parseHex(t.color, -52224));
         this.text(g, t.name, this.vx + 10, y + 4, -920071);
         this.text(g, ClanTimers.text(t), this.vx + this.vw - 132, y + 4, t.running ? -13315175 : -6642248);
         this.button(g, t.running ? "■" : "▶", this.vx + this.vw - 96, y + 2, 14, 13, mx, my, false, () -> {
            if (t.running) {
               ClanTimers.stop(t);
            } else {
               ClanTimers.start(t);
            }
         });
         this.button(g, "-1м", this.vx + this.vw - 78, y + 2, 22, 13, mx, my, false, () -> {
            t.minutes = Math.max(1, t.minutes - 1);
            EvoConfig.save();
         });
         this.button(g, "+1м", this.vx + this.vw - 52, y + 2, 22, 13, mx, my, false, () -> {
            t.minutes = Math.min(600, t.minutes + 1);
            EvoConfig.save();
         });
         this.button(g, "–", this.vx + this.vw - 26, y + 2, 16, 13, mx, my, false, () -> {
            ClanTimers.remove(t);
            this.flash("Таймер удалён", -278748);
         });
         y += 17;
      }

      y += 4;
      y = this.field(g, "Название нового таймера", this.timerNameBox, y);
      return this.evoButtons(
         g,
         y,
         mx,
         my,
         new String[]{"Добавить таймер на 30 мин"},
         new Runnable[]{
            () -> {
               String name = this.timerNameBox.getValue();
               if (name == null || name.isBlank()) {
                  name = "Ивент";
               }

               ClanTimers.add(name.trim(), 30);
               this.timerNameBox.setValue("");
               this.flash("Таймер «" + name.trim() + "» добавлен", -13315175);
            }
         }
      );
   }


   private enum Tab {
      OVERVIEW("Обзор"),
      AI("ИИ"),
      CLANS("Кланы"),
      BASE("База"),
      EDITOR("Редактор"),
      SHARE("Обмен"),
      STATS("Статистика"),
      CHECK("Проверка"),
      HIGHLIGHT("Подсветка"),
      TIMERS("Таймеры"),
      SETTINGS("Настройки");

      final String title;

      Tab(String title) {
         this.title = title;
      }
   }
}
