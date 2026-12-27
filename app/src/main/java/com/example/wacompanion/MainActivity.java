package com.example.wacompanion;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String PREFS = "wa_companion";
    private static final String HISTORY = "notifications";
    private static final String CONVERSATION_STATE = "conversation_state";
    private static final String AUTO_BACKUP = "auto_backup";
    private static final String AUTO_BACKUP_TIME = "auto_backup_time";
    private static final String WA_BOT_JOURNAL = "wa_bot_journal";
    private static final String WA_BOT_ADVICE_INDEX = "wa_bot_advice_index";
    private static final String WA_BOT_LAST_OBSERVATION =
            "wa_bot_last_observation";
    private static final String WA_BOT_XP = "wa_bot_xp";
    private static final String WA_BOT_LAST_RESPONSE =
            "wa_bot_last_response";
    // Cerveau WA-Bot v2 : conversation en bulles, question en
    // attente (oui/non) et phrases incomprises.
    // Tout reste local, borné, sans contenu WhatsApp.
    private static final String WA_BOT_CHAT = "wa_bot_chat";
    private static final String WA_BOT_PENDING = "wa_bot_pending";
    private static final String WA_BOT_UNKNOWN = "wa_bot_unknown";
    private static final String WA_BOT_VARIANT = "wa_bot_variant";
    private static final int BOT_BG = Color.rgb(16, 12, 34);
    private static final int BOT_SURFACE = Color.rgb(34, 27, 64);
    private static final int BOT_ACCENT = Color.rgb(0, 229, 255);
    private static final long REFRESH_INTERVAL_MS = 1000L;
    private static final int REQUEST_IMPORT_FILE = 4101;
    private static final int REQUEST_PICK_PHONE = 4102;
    private static final int REQUEST_IMPORT_CHAT = 4103;
    // Plafond de mémoire locale (2.2 : relevé de 500 à 2000
    // pour accueillir les discussions importées).
    private static final int MAX_HISTORY_ITEMS = 2000;
    // 2.3 fluidité : une très longue conversation importée ne
    // crée plus des milliers de vues d'un coup.
    private static final int CONVERSATION_PAGE_SIZE = 120;
    // Nom de Vioue dans les exports WhatsApp, mémorisé après
    // un premier choix dans un groupe.
    private static final String WA_EXPORT_SELF_NAME =
            "wa_export_self_name";
    // Une seule détection presse-papiers par lancement de l'application.
    private static boolean clipboardCheckDone = false;
    // Adresse du fichier de version publié avec chaque mise à jour.
    // Elle sera remplie quand l'hébergement des versions sera créé.
    private static final String UPDATE_INFO_URL =
            "https://raw.githubusercontent.com/ansisbdv/Wa-companion/main/update.json";

    private static final int BG_DARK = Color.rgb(11, 20, 26);
    private static final int SURFACE_DARK = Color.rgb(31, 44, 52);
    private static final int DIVIDER = Color.rgb(34, 46, 53);
    private static final int WA_GREEN = Color.rgb(0, 168, 132);
    private static final int WA_GREEN_LIGHT = Color.rgb(37, 211, 102);
    private static final int WA_GREEN_PILL = Color.rgb(16, 54, 41);
    private static final int TEXT_PRIMARY = Color.rgb(233, 237, 239);
    private static final int TEXT_SECONDARY = Color.rgb(134, 150, 160);
    private static final int DANGER_RED = Color.rgb(239, 83, 80);

    private FrameLayout chatsFrameContainer;
    private LinearLayout chatsTabContainer;
    private LinearLayout botTabContainer;
    private ScrollView settingsTabContainer;
    private LinearLayout notificationList;
    private LinearLayout permissionBanner;
    private EditText searchInput;
    private TextView clearSearchBtn;
    private TextView navChatsPill;
    private TextView navBotPill;
    private TextView navSettingsPill;
    private TextView navChatsLabel;
    private TextView navBotLabel;
    private TextView navSettingsLabel;
    private TextView settingsPermStatus;
    private TextView settingsCountText;
    private TextView headerSubtitle;
    private LinearLayout undoBar;
    private TextView undoText;
    private ArrayList<TextView> filterChips = new ArrayList<TextView>();
    private String currentFilter = "all";
    private int accentColor = WA_GREEN_LIGHT;
    private boolean discreetMode = false;
    // État d'écran conservé : onglet, recherche, défilement et
    // conversation ouverte (retour Android, rotation, recreate()).
    // 0 = Messages, 1 = WA-Bot, 2 = Paramètres.
    private int currentTab = 0;
    private String savedSearchQuery = "";
    private int savedListScrollY = 0;
    private ScrollView chatsScrollView;
    private String openConversationKey = null;
    private long lastConversationSignature = 0L;
    private String visibleConversationKey = null;
    private int visibleConversationLimit = CONVERSATION_PAGE_SIZE;
    private int visibleConversationItemCount = 0;
    private EditText conversationReplyField;
    private ScrollView botScrollView;
    private EditText botCommandInputView;
    private String botDraftText = "";
    private boolean botFocusInput = false;
    private ScrollView conversationBubbleScroll;
    // Décalage à ajouter à la position préservée quand on
    // charge des messages plus anciens au-dessus (2.7).
    private int conversationScrollExtraOffset = 0;
    // Écran « Nouvelle conversation » (1.7) : démarrer un échange
    // via WhatsApp, sans attendre une notification entrante.
    private boolean newConversationOpen = false;
    private int newConversationReturnTab = 0;
    private EditText newConvNumberInput;
    private EditText newConvMessageInput;
    private String newConvNumberDraft = "";
    private String newConvMessageDraft = "";
    // Messages en attente déjà proposés, pour ne pas redemander
    // en boucle à chaque rafraîchissement.
    // Conversation cible d'un import d'export WhatsApp lancé
    // depuis ses Actions ; null depuis Paramètres/partage.
    private String importChatTargetContact = null;
    private String importChatTargetPackage = null;
    private final HashSet<String> pendingPrompted =
            new HashSet<String>();
    private boolean checkingPending = false;

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private String lastRenderedSnapshot = "";
    // Caches mémoire 2.3 : l'historique (jusqu'à 2000 éléments)
    // et l'état des conversations ne sont parsés que lorsque
    // leur texte stocké change réellement.
    private String cachedHistoryRaw = null;
    private ArrayList<NotificationItem> cachedHistoryItems = null;
    private String cachedStateRaw = null;
    private JSONObject cachedConversationState = null;
    private String cachedStateFingerprintRaw = null;
    private long cachedStateFingerprint = 0L;
    private String lastAutoBackupFingerprint = "";
    private boolean autoBackupRunning = false;
    private boolean autoBackupQueued = false;
    private boolean chatImportRunning = false;
    private final Runnable searchRefreshTask = new Runnable() {
        @Override
        public void run() {
            lastRenderedSnapshot = "";
            refreshIfChanged();
        }
    };
    private Conversation pendingDraftConversation = null;
    private String pendingDraftText = null;
    private final Runnable draftSaveTask = new Runnable() {
        @Override
        public void run() {
            flushPendingDraft();
        }
    };

    private final Runnable autoRefreshTask = new Runnable() {
        @Override
        public void run() {
            updatePermission();
            refreshIfChanged();
            refreshHandler.postDelayed(this, REFRESH_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Évite le double titre si un ancien thème affiche encore
        // la barre d'action Android au-dessus de notre en-tête.
        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            actionBar.hide();
        }

        Window window = getWindow();
        if (window != null) {
            window.setStatusBarColor(BG_DARK);
            window.setNavigationBarColor(BG_DARK);
        }

        // Si l'historique est vide mais qu'une sauvegarde automatique
        // existe, on la restaure avant d'afficher l'interface.
        restoreAutoBackupIfNeeded();

        SharedPreferences uiPrefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        accentColor = uiPrefs.getInt("accent_color", WA_GREEN_LIGHT);
        discreetMode = uiPrefs.getBoolean("discreet_mode", false);

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("tab",
                    savedInstanceState.getBoolean("settingsTab", false)
                            ? 2 : 0);
            currentFilter = savedInstanceState.getString("filter", "all");
            savedSearchQuery =
                    savedInstanceState.getString("search", "");
            savedListScrollY = savedInstanceState.getInt("listScrollY", 0);
            openConversationKey =
                    savedInstanceState.getString("openConversation", null);
            newConversationOpen =
                    savedInstanceState.getBoolean("newConversation", false);
            newConversationReturnTab =
                    savedInstanceState.getInt("newConversationTab", 0);
            newConvNumberDraft =
                    savedInstanceState.getString("newConvNumber", "");
            newConvMessageDraft =
                    savedInstanceState.getString("newConvMessage", "");
        }

        createInterface();
        saveAutoBackup();
        if (savedInstanceState == null) {
            handleShareIntent(getIntent());
        }

        if (newConversationOpen && openConversationKey == null) {
            newConversationOpen = false;
            showNewConversationScreen();
        }

        if (openConversationKey != null) {
            String keyToReopen = openConversationKey;
            openConversationKey = null;
            ArrayList<Conversation> conversations =
                    buildConversations(loadNotifications());
            for (int i = 0; i < conversations.size(); i++) {
                if (conversations.get(i).key.equals(keyToReopen)) {
                    showConversationDialog(conversations.get(i));
                    break;
                }
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (openConversationKey == null) {
            if (searchInput != null) {
                savedSearchQuery = searchInput.getText().toString();
            }
            if (chatsScrollView != null) {
                savedListScrollY = chatsScrollView.getScrollY();
            }
        }
        outState.putInt("tab", currentTab);
        outState.putBoolean("settingsTab", currentTab == 2);
        outState.putString("filter", currentFilter);
        outState.putString("search", savedSearchQuery);
        outState.putInt("listScrollY", savedListScrollY);
        outState.putString("openConversation", openConversationKey);
        if (newConvNumberInput != null) {
            newConvNumberDraft =
                    newConvNumberInput.getText().toString();
        }
        if (newConvMessageInput != null) {
            newConvMessageDraft =
                    newConvMessageInput.getText().toString();
        }
        outState.putBoolean("newConversation", newConversationOpen);
        outState.putInt("newConversationTab", newConversationReturnTab);
        outState.putString("newConvNumber", newConvNumberDraft);
        outState.putString("newConvMessage", newConvMessageDraft);
    }

    @Override
    public void onBackPressed() {
        if (newConversationOpen) {
            closeNewConversationScreen();
        } else if (openConversationKey != null) {
            closeConversation();
        } else if (currentTab != 0) {
            switchTab(0);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        WhatsAppNotificationListener.syncActiveNotifications();
        updatePermission();
        lastRenderedSnapshot = "";
        refreshIfChanged();
        refreshHandler.removeCallbacks(autoRefreshTask);
        refreshHandler.postDelayed(autoRefreshTask, REFRESH_INTERVAL_MS);
        checkClipboardForBackup();
    }

    @Override
    protected void onPause() {
        flushPendingDraft();
        super.onPause();
        refreshHandler.removeCallbacks(autoRefreshTask);
        refreshHandler.removeCallbacks(searchRefreshTask);
    }

    @Override
    protected void onDestroy() {
        flushPendingDraft();
        super.onDestroy();
        refreshHandler.removeCallbacks(autoRefreshTask);
        refreshHandler.removeCallbacks(searchRefreshTask);
    }

    private void refreshIfChanged() {
        String query = "";
        if (searchInput != null) {
            query = normalizeForSearch(searchInput.getText().toString());
        }
        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        String historyRaw = prefs.getString(HISTORY, "[]");
        if (historyRaw == null) historyRaw = "[]";
        // Empreinte légère : aucun parcours des 2000 messages,
        // aucun JSON parsé tant que rien n'a changé.
        String snapshot = query + "|" + currentFilter + "|"
                + accentColor + "|" + discreetMode + "|"
                + historyRaw.length() + ":" + historyRaw.hashCode()
                + "|" + stateFingerprint() + "|"
                + WhatsAppNotificationListener.dataRevision();
        if (snapshot.equals(lastRenderedSnapshot)) {
            return;
        }
        lastRenderedSnapshot = snapshot;
        ArrayList<NotificationItem> items = loadNotifications();
        ArrayList<Conversation> conversations =
                buildConversations(items);
        checkPendingMessages(conversations);
        displayNotifications(items, conversations);
        if (currentTab == 1) {
            rebuildBotView();
        }
        refreshOpenConversationIfNeeded(conversations);
    }

    // État local sans les brouillons, sous forme d'empreinte
    // numérique mise en cache : taper une réponse ne déclenche
    // ni reconstruction ni reparse à chaque caractère.
    private long stateFingerprint() {
        String raw = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(CONVERSATION_STATE, "{}");
        if (raw == null) raw = "{}";
        if (raw.equals(cachedStateFingerprintRaw)) {
            return cachedStateFingerprint;
        }
        long hash = 1469598103934665603L;
        try {
            JSONObject all = loadConversationState();
            java.util.Iterator<String> keys = all.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject state = all.optJSONObject(key);
                if (state == null) continue;
                hash = mixHash(hash, key.hashCode());
                java.util.Iterator<String> fields = state.keys();
                while (fields.hasNext()) {
                    String field = fields.next();
                    if ("draft".equals(field)) continue;
                    hash = mixHash(hash, field.hashCode());
                    hash = mixHash(hash,
                            String.valueOf(state.opt(field)).hashCode());
                }
            }
        } catch (Exception e) {
            hash = raw.hashCode();
        }
        cachedStateFingerprintRaw = raw;
        cachedStateFingerprint = hash;
        return hash;
    }

    private long mixHash(long hash, long value) {
        hash ^= value;
        hash *= 1099511628211L;
        return hash;
    }

    private long conversationSignature(Conversation conversation) {
        long hash = 1469598103934665603L;
        hash = mixHash(hash, displayName(conversation).hashCode());
        hash = mixHash(hash, conversation.pinned ? 1 : 0);
        hash = mixHash(hash, conversation.archived ? 1 : 0);
        hash = mixHash(hash, accentColor);
        hash = mixHash(hash, discreetMode ? 1 : 0);
        hash = mixHash(hash, stateString(conversation,
                "pendingMessage", "").hashCode());
        hash = mixHash(hash, stateBoolean(conversation,
                "pendingAutoSend", false) ? 1 : 0);
        hash = mixHash(hash, WhatsAppNotificationListener
                .canReplyConversation(conversation.key) ? 1 : 0);
        hash = mixHash(hash, conversation.items.size());
        for (int i = 0; i < conversation.items.size(); i++) {
            NotificationItem item = conversation.items.get(i);
            hash = mixHash(hash, item.key.hashCode());
            hash = mixHash(hash, item.message.hashCode());
            hash = mixHash(hash, item.time);
        }
        return hash;
    }

    private int conversationScrollY() {
        return conversationBubbleScroll == null
                ? 0 : conversationBubbleScroll.getScrollY();
    }

    private boolean conversationWasAtBottom() {
        if (conversationBubbleScroll == null
                || conversationBubbleScroll.getChildCount() == 0) {
            return true;
        }
        int contentHeight =
                conversationBubbleScroll.getChildAt(0).getHeight();
        int visibleBottom = conversationBubbleScroll.getScrollY()
                + conversationBubbleScroll.getHeight();
        return contentHeight - visibleBottom < dp(80);
    }

    // 2.7 : un ScrollView tout neuf démarre à 0 (en haut).
    // Sans précaution, la reconstruction après un envoi ou une
    // réception montre d'abord les anciens messages, puis le
    // post() redescend en bas : c'est le saut parasite.
    // On garde donc les bulles invisibles jusqu'au premier
    // layout, on applique la position, puis on révèle.
    // L'ancrage reste actif brièvement pour absorber le
    // redimensionnement du clavier, et s'annule dès que
    // Vioue touche la liste pour défiler lui-même.
    private void anchorConversationScroll(
            final ScrollView scroll,
            final boolean scrollToBottom,
            final int preservedScrollY) {
        conversationScrollExtraOffset = 0;
        final boolean[] anchorActive = new boolean[]{true};
        final Runnable applyPosition = new Runnable() {
            @Override
            public void run() {
                if (scroll.getChildCount() == 0) {
                    return;
                }
                int contentHeight =
                        scroll.getChildAt(0).getHeight();
                int maxScrollY = Math.max(0,
                        contentHeight - scroll.getHeight());
                int targetY = scrollToBottom
                        ? maxScrollY
                        : Math.max(0, Math.min(
                                preservedScrollY
                                        + conversationScrollExtraOffset,
                                maxScrollY));
                if (scroll.getScrollY() != targetY) {
                    scroll.scrollTo(0, targetY);
                }
            }
        };
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        scroll.getViewTreeObserver()
                                .removeOnGlobalLayoutListener(this);
                        applyPosition.run();
                        scroll.post(new Runnable() {
                            @Override
                            public void run() {
                                applyPosition.run();
                                scroll.setVisibility(View.VISIBLE);
                            }
                        });
                    }
                });
        scroll.addOnLayoutChangeListener(
                new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int left,
                            int top, int right, int bottom,
                            int oldLeft, int oldTop,
                            int oldRight, int oldBottom) {
                        if (anchorActive[0]
                                && (bottom - top)
                                        != (oldBottom - oldTop)) {
                            scroll.post(applyPosition);
                        }
                    }
                });
        scroll.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    anchorActive[0] = false;
                }
                return false;
            }
        });
        // Filet de sécurité : ne jamais laisser les bulles
        // invisibles, et relâcher l'ancrage après le clavier.
        scroll.postDelayed(new Runnable() {
            @Override
            public void run() {
                anchorActive[0] = false;
                if (scroll.getVisibility() != View.VISIBLE) {
                    applyPosition.run();
                    scroll.setVisibility(View.VISIBLE);
                }
            }
        }, 1500L);
    }

    // Nouveau message pendant que la conversation est ouverte :
    // on reconstruit les bulles sans perdre saisie ni focus.
    private void refreshOpenConversationIfNeeded(
            ArrayList<Conversation> conversations) {
        if (openConversationKey == null) {
            return;
        }
        Conversation updated = null;
        for (int i = 0; i < conversations.size(); i++) {
            if (conversations.get(i).key.equals(openConversationKey)) {
                updated = conversations.get(i);
                break;
            }
        }
        if (updated == null) {
            closeConversation();
            return;
        }
        if (conversationSignature(updated)
                == lastConversationSignature) {
            return;
        }
        String preservedText = conversationReplyField == null
                ? null : conversationReplyField.getText().toString();
        boolean hadFocus = conversationReplyField != null
                && conversationReplyField.hasFocus();
        boolean wasAtBottom = conversationWasAtBottom();
        int scrollY = conversationScrollY();
        // Message reçu : rester à sa place si on lit plus haut ;
        // rester en bas seulement si on y était déjà.
        showConversationDialog(updated, preservedText, hadFocus,
                wasAtBottom, scrollY);
    }

    private void createInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG_DARK);

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                v.setPadding(0, insets.getSystemWindowInsetTop(),
                        0, insets.getSystemWindowInsetBottom());
                return insets;
            }
        });

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(12), dp(12), dp(10));
        topBar.setBackgroundColor(BG_DARK);

        LinearLayout titleColumn = new LinearLayout(this);
        titleColumn.setOrientation(LinearLayout.VERTICAL);
        titleColumn.addView(makeText("WA Companion", 20, TEXT_PRIMARY, true));
        headerSubtitle = makeText(
                "Centre de tri local", 12, TEXT_SECONDARY, false);
        titleColumn.addView(headerSubtitle);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(titleColumn, titleLp);

        TextView refreshAction = makeTopChip("Actualiser", SURFACE_DARK, TEXT_PRIMARY);
        refreshAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                WhatsAppNotificationListener.syncActiveNotifications();
                updatePermission();
                lastRenderedSnapshot = "";
                refreshIfChanged();
                Toast.makeText(MainActivity.this, "Actualisé",
                        Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        refreshLp.rightMargin = dp(8);
        topBar.addView(refreshAction, refreshLp);

        TextView openWaAction = makeTopChip("WhatsApp", WA_GREEN, Color.BLACK);
        openWaAction.setTypeface(null, Typeface.BOLD);
        openWaAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openWhatsApp();
            }
        });
        topBar.addView(openWaAction);
        root.addView(topBar);

        permissionBanner = new LinearLayout(this);
        permissionBanner.setOrientation(LinearLayout.HORIZONTAL);
        permissionBanner.setGravity(Gravity.CENTER_VERTICAL);
        permissionBanner.setPadding(dp(14), dp(10), dp(14), dp(10));
        permissionBanner.setBackground(roundBox(Color.rgb(58, 38, 22), 14));

        TextView bannerText = makeText(
                "Autorisation requise pour lire les notifications",
                13, Color.rgb(255, 204, 128), true);
        LinearLayout.LayoutParams bannerTxtLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bannerTxtLp.rightMargin = dp(8);
        permissionBanner.addView(bannerText, bannerTxtLp);

        TextView activateLink = makeText("Activer", 13, accentColor, true);
        permissionBanner.addView(activateLink);

        permissionBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNotificationSettings();
            }
        });

        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.setMargins(dp(14), 0, dp(14), dp(8));
        root.addView(permissionBanner, bannerLp);

        chatsTabContainer = new LinearLayout(this);
        chatsTabContainer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(dp(16), dp(4), dp(12), dp(4));
        searchBar.setBackground(roundBox(SURFACE_DARK, 24));

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setBackground(null);
        searchInput.setTextColor(TEXT_PRIMARY);
        searchInput.setHintTextColor(TEXT_SECONDARY);
        searchInput.setHint("Rechercher un contact ou un message...");
        searchInput.setTextSize(15);
        searchInput.setPadding(0, dp(8), dp(8), dp(8));
        if (savedSearchQuery != null && !savedSearchQuery.isEmpty()) {
            searchInput.setText(savedSearchQuery);
            searchInput.setSelection(searchInput.getText().length());
        }

        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        searchBar.addView(searchInput, inputLp);

        clearSearchBtn = makeText("X", 15, TEXT_SECONDARY, true);
        clearSearchBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        clearSearchBtn.setVisibility(
                savedSearchQuery != null && !savedSearchQuery.isEmpty()
                        ? View.VISIBLE : View.GONE);
        clearSearchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchInput.setText("");
            }
        });
        searchBar.addView(clearSearchBtn);

        LinearLayout.LayoutParams searchBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        searchBarLp.setMargins(dp(14), dp(2), dp(14), dp(10));
        chatsTabContainer.addView(searchBar, searchBarLp);

        HorizontalScrollView filtersScroll = new HorizontalScrollView(this);
        filtersScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filtersRow = new LinearLayout(this);
        filtersRow.setOrientation(LinearLayout.HORIZONTAL);
        filtersRow.setPadding(dp(14), 0, dp(14), dp(10));
        filtersScroll.addView(filtersRow);
        final String[] filterValues = new String[]{
                "all", "todo", "groups", "pinned", "archived"
        };
        filterChips.clear();
        for (int i = 0; i < filterValues.length; i++) {
            final String filterValue = filterValues[i];
            TextView chip = makeText(filterValue, 13, TEXT_PRIMARY, false);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setMinHeight(dp(40));
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(roundBox(SURFACE_DARK, 18));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentFilter = filterValue;
                    lastRenderedSnapshot = "";
                    refreshIfChanged();
                }
            });
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            chipLp.rightMargin = dp(8);
            filtersRow.addView(chip, chipLp);
            filterChips.add(chip);
        }
        chatsTabContainer.addView(filtersScroll);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                savedSearchQuery = s == null ? "" : s.toString();
                clearSearchBtn.setVisibility(
                        s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                // Recherche débouncée : pas de reconstruction
                // complète de la liste à chaque caractère.
                refreshHandler.removeCallbacks(searchRefreshTask);
                refreshHandler.postDelayed(searchRefreshTask, 220L);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        ScrollView chatsScroll = new ScrollView(this);
        chatsScrollView = chatsScroll;
        notificationList = new LinearLayout(this);
        notificationList.setOrientation(LinearLayout.VERTICAL);
        notificationList.setPadding(0, 0, 0, dp(96));
        chatsScroll.addView(notificationList);

        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        chatsTabContainer.addView(chatsScroll, scrollLp);

        // Bouton flottant « Nouvelle conversation » par-dessus la
        // liste Messages, comme dans une vraie messagerie.
        chatsFrameContainer = new FrameLayout(this);
        chatsFrameContainer.addView(chatsTabContainer,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        TextView newConvFab = makeText("+", 30, Color.BLACK, true);
        newConvFab.setGravity(Gravity.CENTER);
        GradientDrawable fabCircle = new GradientDrawable();
        fabCircle.setShape(GradientDrawable.OVAL);
        fabCircle.setColor(WA_GREEN_LIGHT);
        newConvFab.setBackground(fabCircle);
        newConvFab.setElevation(dp(6));
        newConvFab.setContentDescription("Nouvelle conversation");
        newConvFab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(
                        HapticFeedbackConstants.VIRTUAL_KEY);
                showNewConversationScreen();
            }
        });
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                dp(58), dp(58));
        fabLp.gravity = Gravity.BOTTOM | Gravity.END;
        fabLp.setMargins(0, 0, dp(18), dp(18));
        chatsFrameContainer.addView(newConvFab, fabLp);

        LinearLayout.LayoutParams mainContentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(chatsFrameContainer, mainContentLp);

        botTabContainer = new LinearLayout(this);
        botTabContainer.setOrientation(LinearLayout.VERTICAL);
        botTabContainer.setBackgroundColor(BOT_BG);
        botTabContainer.setVisibility(View.GONE);
        LinearLayout.LayoutParams botContentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(botTabContainer, botContentLp);

        settingsTabContainer = buildSettingsView();
        settingsTabContainer.setVisibility(View.GONE);
        LinearLayout.LayoutParams settingsContentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(settingsTabContainer, settingsContentLp);

        undoBar = new LinearLayout(this);
        undoBar.setOrientation(LinearLayout.HORIZONTAL);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setPadding(dp(16), dp(10), dp(12), dp(10));
        undoBar.setBackground(roundBox(SURFACE_DARK, 14));
        undoBar.setVisibility(View.GONE);
        undoText = makeText("", 13, TEXT_PRIMARY, false);
        undoBar.addView(undoText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView undoButton = makeText("Annuler", 14, accentColor, true);
        undoButton.setTag("undoButton");
        undoButton.setPadding(dp(12), dp(8), dp(12), dp(8));
        undoBar.addView(undoButton);
        LinearLayout.LayoutParams undoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        undoLp.setMargins(dp(14), dp(6), dp(14), dp(8));
        root.addView(undoBar, undoLp);

        View topBorder = new View(this);
        topBorder.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams borderLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        root.addView(topBorder, borderLp);

        LinearLayout bottomNav = new LinearLayout(this);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setBackgroundColor(BG_DARK);
        bottomNav.setPadding(dp(12), dp(10), dp(12), dp(16));

        LinearLayout tabChats = new LinearLayout(this);
        tabChats.setOrientation(LinearLayout.VERTICAL);
        tabChats.setGravity(Gravity.CENTER);
        tabChats.setMinimumHeight(dp(58));

        navChatsPill = makeText("Messages (0)", 13, accentColor, true);
        navChatsPill.setPadding(dp(18), dp(6), dp(18), dp(6));
        navChatsPill.setBackground(roundBox(WA_GREEN_PILL, 18));
        tabChats.addView(navChatsPill);

        navChatsLabel = makeText("Messages reçus", 11, TEXT_PRIMARY, true);
        navChatsLabel.setPadding(0, dp(4), 0, 0);
        tabChats.addView(navChatsLabel);

        tabChats.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(0);
            }
        });
        bottomNav.addView(tabChats, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout tabBot = new LinearLayout(this);
        tabBot.setOrientation(LinearLayout.VERTICAL);
        tabBot.setGravity(Gravity.CENTER);
        tabBot.setMinimumHeight(dp(58));
        tabBot.setContentDescription("Ouvrir WA-Bot");

        navBotPill = makeText("🤖 WA-Bot", 13, TEXT_SECONDARY, false);
        navBotPill.setPadding(dp(14), dp(6), dp(14), dp(6));
        tabBot.addView(navBotPill);

        navBotLabel = makeText("Mini IA locale", 11, TEXT_SECONDARY, false);
        navBotLabel.setPadding(0, dp(4), 0, 0);
        tabBot.addView(navBotLabel);

        tabBot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(1);
            }
        });
        bottomNav.addView(tabBot, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout tabSettings = new LinearLayout(this);
        tabSettings.setOrientation(LinearLayout.VERTICAL);
        tabSettings.setGravity(Gravity.CENTER);
        tabSettings.setMinimumHeight(dp(58));

        navSettingsPill = makeText("Paramètres", 13, TEXT_SECONDARY, false);
        navSettingsPill.setPadding(dp(18), dp(6), dp(18), dp(6));
        tabSettings.addView(navSettingsPill);

        navSettingsLabel = makeText("Service et stockage", 11, TEXT_SECONDARY, false);
        navSettingsLabel.setPadding(0, dp(4), 0, 0);
        tabSettings.addView(navSettingsLabel);

        tabSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(2);
            }
        });
        bottomNav.addView(tabSettings, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(bottomNav);
        setContentView(root);
        root.requestApplyInsets();
        switchTab(currentTab);
    }

    // WA-Bot : juste un chat. En-tête minimal, bulles, saisie.
    // Tout le reste (chiffres, actions, journal) passe par la
    // discussion : on lui demande, il répond. Aucune suggestion
    // affichée, aucun tableau de bord.
    private void rebuildBotView() {
        if (botTabContainer == null) {
            return;
        }
        if (botCommandInputView != null
                && botCommandInputView.hasFocus()) {
            botFocusInput = true;
        }
        botTabContainer.removeAllViews();
        botTabContainer.setBackgroundColor(BOT_BG);

        int[] counts = botCounts();

        // En-tête minimal : avatar, nom, une ligne d'état.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(12), dp(16), dp(10));
        header.setBackgroundColor(BOT_SURFACE);

        TextView avatar = makeText("🤖", 24, Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable avatarBg = new GradientDrawable();
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setColor(Color.rgb(124, 77, 255));
        avatar.setBackground(avatarBg);
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(
                dp(48), dp(48));
        avatarLp.rightMargin = dp(12);
        header.addView(avatar, avatarLp);

        LinearLayout headerText = new LinearLayout(this);
        headerText.setOrientation(LinearLayout.VERTICAL);
        headerText.addView(makeText("WA-Bot", 18, TEXT_PRIMARY, true));
        headerText.addView(makeText(
                counts[2] > 0
                        ? pluralBot(counts[2],
                                "conversation à répondre",
                                "conversations à répondre")
                                + " • en local, sur ton téléphone"
                        : "Toujours là, en local sur ton téléphone",
                12, BOT_ACCENT, false));
        header.addView(headerText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        botTabContainer.addView(header);

        // Bulles de discussion, plein écran.
        ScrollView scroll = new ScrollView(this);
        botScrollView = scroll;
        scroll.setBackgroundColor(BOT_BG);
        LinearLayout bubbles = new LinearLayout(this);
        bubbles.setOrientation(LinearLayout.VERTICAL);
        bubbles.setPadding(dp(14), dp(14), dp(14), dp(10));
        scroll.addView(bubbles);
        botTabContainer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        JSONArray chat = loadBotChat();
        if (chat.length() == 0) {
            appendBotChat("bot", "Salut Vioue ! 🤖 Dis-moi tout.");
            chat = loadBotChat();
        }
        int first = Math.max(0, chat.length() - 40);
        for (int i = first; i < chat.length(); i++) {
            JSONObject entry = chat.optJSONObject(i);
            if (entry == null) continue;
            boolean fromUser = "user".equals(entry.optString("who", ""));
            String text = entry.optString("text", "");
            if (text.isEmpty()) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(fromUser ? Gravity.END : Gravity.START);
            TextView bubble = makeText(text, 15,
                    fromUser ? Color.BLACK : TEXT_PRIMARY, false);
            bubble.setPadding(dp(13), dp(9), dp(13), dp(9));
            bubble.setBackground(roundBox(
                    fromUser ? BOT_ACCENT : BOT_SURFACE, 18));
            LinearLayout.LayoutParams bubbleLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            if (fromUser) {
                bubbleLp.leftMargin = dp(56);
            } else {
                bubbleLp.rightMargin = dp(56);
            }
            row.addView(bubble, bubbleLp);
            add(bubbles, row, 8);
        }

        // Saisie + bouton envoyer, en bas. Rien d'autre.
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(dp(12), dp(8), dp(12), dp(12));
        inputRow.setBackgroundColor(BOT_BG);
        final EditText commandInput = new EditText(this);
        botCommandInputView = commandInput;
        commandInput.setSingleLine(true);
        commandInput.setHint("Écris à WA-Bot...");
        commandInput.setTextColor(TEXT_PRIMARY);
        commandInput.setHintTextColor(TEXT_SECONDARY);
        commandInput.setBackground(roundBox(BOT_SURFACE, 24));
        commandInput.setPadding(dp(16), dp(10), dp(16), dp(10));
        commandInput.setMinHeight(dp(50));
        commandInput.setTextSize(15);
        if (botDraftText != null && !botDraftText.isEmpty()) {
            commandInput.setText(botDraftText);
            commandInput.setSelection(botDraftText.length());
        }
        commandInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a,
                                          int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a,
                                      int b, int c) {
                botDraftText = s == null ? "" : s.toString();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        commandInput.setOnEditorActionListener(
                new TextView.OnEditorActionListener() {
                    @Override
                    public boolean onEditorAction(TextView v, int actionId,
                                                  KeyEvent event) {
                        runBotCommand(commandInput.getText().toString());
                        return true;
                    }
                });
        inputRow.addView(commandInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView send = makeText("➤", 20, Color.BLACK, true);
        send.setGravity(Gravity.CENTER);
        GradientDrawable sendBg = new GradientDrawable();
        sendBg.setShape(GradientDrawable.OVAL);
        sendBg.setColor(BOT_ACCENT);
        send.setBackground(sendBg);
        send.setContentDescription("Envoyer à WA-Bot");
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runBotCommand(commandInput.getText().toString());
            }
        });
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                dp(50), dp(50));
        sendLp.leftMargin = dp(8);
        inputRow.addView(send, sendLp);
        botTabContainer.addView(inputRow);

        // Toujours montrer la dernière bulle, garder le clavier.
        final ScrollView scrollRef = scroll;
        scrollRef.post(new Runnable() {
            @Override
            public void run() {
                scrollRef.fullScroll(View.FOCUS_DOWN);
            }
        });
        if (botFocusInput) {
            botFocusInput = false;
            commandInput.post(new Runnable() {
                @Override
                public void run() {
                    commandInput.requestFocus();
                    commandInput.setSelection(
                            commandInput.getText().length());
                }
            });
        }
    }

    private JSONArray loadBotChat() {
        try {
            return new JSONArray(getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getString(WA_BOT_CHAT, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void appendBotChat(String who, String text) {
        try {
            JSONArray chat = loadBotChat();
            JSONObject entry = new JSONObject();
            entry.put("who", who);
            entry.put("text", text);
            entry.put("time", System.currentTimeMillis());
            chat.put(entry);
            JSONArray trimmed = new JSONArray();
            int first = Math.max(0, chat.length() - 120);
            for (int i = first; i < chat.length(); i++) {
                trimmed.put(chat.optJSONObject(i));
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(WA_BOT_CHAT, trimmed.toString())
                    .apply();
        } catch (Exception e) {
            // Conversation WA-Bot facultative.
        }
    }

    private int botHealthScore(boolean permissionEnabled, int todoCount,
                               int duplicateCount, int bigBubbles,
                               long autoBackupTime) {
        int score = 100;
        if (!permissionEnabled) score -= 30;
        score -= Math.min(30, todoCount * 4);
        score -= Math.min(20, duplicateCount * 5);
        score -= Math.min(10, bigBubbles * 2);
        long weekMs = 7L * 24L * 60L * 60L * 1000L;
        if (autoBackupTime <= 0
                || System.currentTimeMillis() - autoBackupTime > weekMs) {
            score -= 10;
        }
        if (score < 0) score = 0;
        if (score > 100) score = 100;
        return score;
    }

    private void gainBotXp(int points) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int xp = prefs.getInt(WA_BOT_XP, 0) + points;
        prefs.edit().putInt(WA_BOT_XP, xp).apply();
    }

    private void setBotResponse(String response) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WA_BOT_LAST_RESPONSE, response)
                .apply();
        appendBotChat("bot", response);
    }

    private void botSay(String response) {
        setBotResponse(response);
        botFocusInput = true;
        rebuildBotView();
    }

    // ---------- Cerveau WA-Bot v2 ----------
    // Compréhension du français courant par règles locales :
    // synonymes, accents et fautes simples tolérés, réponses
    // variées, question en attente (oui/non) et repli intelligent.
    // Aucune donnée ne quitte le téléphone.
    private String normalizeBot(String value) {
        String text = normalizeForSearch(value == null ? "" : value);
        text = text.replace("œ", "oe").replace("æ", "ae");
        text = text.replaceAll("[^a-z0-9 ]", " ");
        return text.replaceAll(" +", " ").trim();
    }

    private boolean hasAny(String command, String... needles) {
        for (int i = 0; i < needles.length; i++) {
            if (command.contains(needles[i])) return true;
        }
        return false;
    }

    private boolean botWord(String command, String word) {
        return (" " + command + " ").contains(" " + word + " ");
    }

    private String pickBot(String... variants) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int index = prefs.getInt(WA_BOT_VARIANT, 0);
        prefs.edit().putInt(WA_BOT_VARIANT, index + 1).apply();
        return variants[Math.abs(index) % variants.length];
    }

    private String pluralBot(int count, String singular, String plural) {
        return count + " " + (count > 1 ? plural : singular);
    }

    // Compteurs : 0 conversations, 1 éléments, 2 à répondre,
    // 3 groupes, 4 archivées, 5 épinglées, 6 réponses locales,
    // 7 grosses bulles, 8 doublons, 9 éléments du jour.
    private int[] botCounts() {
        ArrayList<NotificationItem> items = loadNotifications();
        ArrayList<Conversation> conversations = buildConversations(items);
        int[] counts = new int[10];
        counts[0] = conversations.size();
        counts[1] = items.size();
        Calendar midnight = Calendar.getInstance();
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < conversations.size(); i++) {
            Conversation c = conversations.get(i);
            if (c.todo && !c.archived) counts[2]++;
            if (isGroup(c)) counts[3]++;
            if (c.archived) counts[4]++;
            if (c.pinned) counts[5]++;
        }
        for (int i = 0; i < items.size(); i++) {
            NotificationItem item = items.get(i);
            if (isOwn(item)) counts[6]++;
            if (item.message.length() > 500
                    || countLines(item.message) >= 4) counts[7]++;
            if (item.time >= midnight.getTimeInMillis()) counts[9]++;
        }
        counts[8] = countExactDuplicates(items);
        return counts;
    }

    private Conversation oldestTodoConversation() {
        ArrayList<Conversation> conversations =
                buildConversations(loadNotifications());
        Conversation oldest = null;
        for (int i = 0; i < conversations.size(); i++) {
            Conversation c = conversations.get(i);
            if (c.todo && !c.archived
                    && (oldest == null
                            || c.latest.time < oldest.latest.time)) {
                oldest = c;
            }
        }
        return oldest;
    }

    private int botHealthNow(int[] counts) {
        return botHealthScore(hasNotificationAccess(), counts[2],
                counts[8], counts[7],
                getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getLong(AUTO_BACKUP_TIME, 0));
    }

    private void setBotPending(String action) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WA_BOT_PENDING, action == null ? "" : action)
                .apply();
    }

    private String botPending() {
        return getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(WA_BOT_PENDING, "");
    }

    private void openBotFilter(String filter, String message) {
        setBotResponse(message);
        currentFilter = filter;
        switchTab(0);
        lastRenderedSnapshot = "";
        refreshIfChanged();
    }

    private void setDiscreetFromBot(boolean enabled, String message) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("discreet_mode", enabled).apply();
        discreetMode = enabled;
        gainBotXp(5);
        logBotObservation(enabled
                ? "Mode discret activé à la demande de Vioue."
                : "Mode discret désactivé à la demande de Vioue.");
        setBotResponse(message);
        recreate();
    }

    private boolean executeBotPending(String action) {
        if ("clean".equals(action)) {
            botSay("Je te demande confirmation.");
            confirmCleanDuplicates();
            return true;
        }
        if ("read".equals(action)) {
            botSay("Je te demande confirmation.");
            confirmBotGroupAction("read");
            return true;
        }
        if ("archive".equals(action)) {
            botSay("Je te demande confirmation.");
            confirmBotGroupAction("archive");
            return true;
        }
        if ("todo".equals(action)) {
            openBotFilter("todo",
                    "Je t'ouvre les conversations à répondre.");
            return true;
        }
        if ("update".equals(action)) {
            botSay("Je vérifie.");
            checkForUpdate();
            return true;
        }
        if ("export".equals(action)) {
            botSay("J'ouvre l'export.");
            exportLocalMemory();
            return true;
        }
        if ("discreet".equals(action)) {
            setDiscreetFromBot(!discreetMode, !discreetMode
                    ? "Mode discret activé : les aperçus sont masqués."
                    : "Mode discret désactivé : les aperçus reviennent.");
            return true;
        }
        if ("advice".equals(action)) {
            botSay("💡 " + currentBotAdvice());
            return true;
        }
        if ("game".equals(action)) {
            int target = botRandom(100) + 1;
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            prefs.edit().putInt(WA_BOT_GUESS, target)
                    .putInt(WA_BOT_GUESS_TRIES, 0).apply();
            setBotPending("guess");
            botSay("Je pense à un nombre entre 1 et 100. Devine.");
            return true;
        }
        if (action != null && action.startsWith("typo:")) {
            runBotCommand(action.substring(5));
            return true;
        }
        if ("whatsapp".equals(action)) {
            botSay("J'ouvre WhatsApp.");
            openWhatsApp();
            return true;
        }
        return false;
    }

    private void logBotUnknown(String phrase) {
        try {
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            JSONArray unknown = new JSONArray(
                    prefs.getString(WA_BOT_UNKNOWN, "[]"));
            JSONArray updated = new JSONArray();
            String trimmed = phrase.trim();
            if (trimmed.length() > 120) {
                trimmed = trimmed.substring(0, 120);
            }
            updated.put(trimmed);
            for (int i = 0; i < unknown.length()
                    && updated.length() < 20; i++) {
                updated.put(unknown.optString(i, ""));
            }
            prefs.edit().putString(WA_BOT_UNKNOWN, updated.toString())
                    .apply();
            logBotObservation("Phrase incomprise journalisée "
                    + "localement pour m'améliorer.");
        } catch (Exception e) {
            // Journal des incompris facultatif.
        }
    }

    private void runBotCommand(String rawCommand) {
        String raw = rawCommand == null ? "" : rawCommand.trim();
        String command = normalizeBot(raw);
        botDraftText = "";
        if (command.isEmpty()) {
            botSay(pickBot("Je t'écoute.", "Dis-moi."));
            return;
        }
        appendBotChat("user", raw);
        learnFromUser(raw);
        gainBotXp(1);
        int[] counts = botCounts();
        String pending = botPending();

        // Cerveau v3, passe précoce : jeux en cours, mémoire,
        // calculs, émotions, charabia et messages très courts.
        if (botBrainEarly(raw, command, pending)) {
            return;
        }

        // Oui / non en réponse à ma dernière question.
        boolean yes = botWord(command, "oui") || botWord(command, "ok")
                || command.startsWith("d accord")
                || command.startsWith("vas y")
                || command.startsWith("allez")
                || command.startsWith("bien sur")
                || command.startsWith("avec plaisir")
                || command.startsWith("pourquoi pas");
        boolean no = botWord(command, "non")
                || command.startsWith("pas maintenant")
                || command.startsWith("plus tard")
                || command.startsWith("laisse tomber")
                || command.startsWith("annule");
        if ((yes || no) && pending != null && !pending.isEmpty()
                && command.length() <= 24) {
            setBotPending("");
            if (no) {
                botSay(pickBot("Ok, on laisse tomber.",
                        "Compris, je touche à rien."));
                return;
            }
            if (executeBotPending(pending)) {
                return;
            }
        }
        setBotPending("");

        // Réflexion mécanique : choix, candidates, honnêteté.
        if (botReflectionCommands(raw, command, counts)) return;

        // Mini modèle qui apprend : génération, état, oubli.
        if (botMarkovCommands(command)) return;

        // Salutations et petite conversation.
        if (hasAny(command, "bonjour", "bonsoir", "salut", "coucou",
                "hello", "wesh") || botWord(command, "yo")
                || botWord(command, "hey")) {
            botSay(counts[2] > 0
                    ? pickBot("Salut Vioue ! 🤖 Tu as " + counts[2]
                                    + " conversation(s) à répondre.",
                            "Salut ! " + counts[2]
                                    + " conversation(s) attendent.")
                    : pickBot("Salut Vioue ! 🤖",
                            "Salut ! Tout est à jour."));
            return;
        }
        if (hasAny(command, "ca va", "comment vas tu",
                "comment tu vas", "la forme", "tu vas bien",
                "quoi de beau")) {
            botSay(counts[2] >= 5
                    ? "Débordé : " + counts[2]
                            + " conversations attendent. Et toi ?"
                    : pickBot("Bien, merci. Et toi ?",
                            "Au top. Et toi, Vioue ?"));
            return;
        }
        if (hasAny(command, "merci", "super merci", "genial merci")) {
            botSay(pickBot("Avec plaisir ! 🤖", "De rien.",
                    "Quand tu veux."));
            return;
        }
        if (hasAny(command, "au revoir", "bonne nuit", "a plus",
                "a demain", "bye", "je pars", "bonne journee")) {
            botSay(pickBot("À bientôt ! 🤖", "À plus, Vioue."));
            return;
        }
        if (hasAny(command, "blague", "fais moi rire", "rigole",
                "drole", "humour")) {
            botSay(botJoke());
            return;
        }
        if (hasAny(command, "qui es tu", "ton nom", "tu t appelles",
                "c est quoi ton nom", "presente toi")) {
            botSay("WA-Bot 🤖, la mini IA de WA Companion. "
                    + "Je tourne en local, sur ton téléphone.");
            return;
        }
        if (hasAny(command, "vraie ia", "vrai ia", "intelligence "
                + "artificielle", "chatgpt", "tu es intelligent",
                "tu reflechis vraiment")) {
            botSay("Réflexion mécanique, par étapes : "
                    + "j'essaie, je note, je vérifie. "
                    + "Pas une conscience.");
            return;
        }
        if (hasAny(command, "pourquoi tu existes", "ton but",
                "a quoi tu sers", "ta mission", "pourquoi tu es la")) {
            botSay("Améliorer WA Companion et t'aider à "
                    + "trier tes conversations.");
            return;
        }
        if (hasAny(command, "qui t a cree", "qui t a fait",
                "ton createur", "qui t a programme")) {
            botSay("Toi tu m'as demandé, Muse m'a codé. "
                    + "Et c'est toi qui m'as nommé. 🤖");
            return;
        }
        if (hasAny(command, "ton age", "quel age", "tu as quel age")) {
            botSay("Né le 24 décembre 2026, avec la 1.5. "
                    + "Je grandis à chaque mise à jour.");
            return;
        }
        if (hasAny(command, "tu dors", "tu es fatigue", "fatigue")) {
            botSay("Jamais. Toi, par contre, repose-toi.");
            return;
        }
        if (hasAny(command, "meteo", "quel temps", "il pleut")) {
            botSay("Aucune idée, je vis sans internet.");
            return;
        }

        // Heure, date, niveau, version.
        if (hasAny(command, "quelle heure", "l heure", "heure il est")) {
            botSay("Il est " + new SimpleDateFormat("HH:mm",
                    Locale.FRENCH).format(new Date()) + ", Vioue.");
            return;
        }
        if (hasAny(command, "quel jour", "quelle date", "on est le",
                "date d aujourd hui", "jour sommes")) {
            botSay("Nous sommes le " + new SimpleDateFormat(
                    "EEEE d MMMM yyyy", Locale.FRENCH)
                    .format(new Date()) + ".");
            return;
        }
        if (hasAny(command, "ton niveau", "niveau", "ton xp",
                "experience", "tes points", "combien d xp")) {
            int xp = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getInt(WA_BOT_XP, 0);
            botSay("Niveau " + (xp / 50 + 1) + ", " + xp
                    + " XP. Encore " + (50 - (xp % 50))
                    + " avant le niveau " + (xp / 50 + 2) + ".");
            return;
        }

        // Aide et capacités.
        if (hasAny(command, "que sais tu faire", "tu sais faire quoi",
                "tes capacites", "tes fonctions", "commandes",
                "aide", "help", "que peux tu faire",
                "tu peux faire quoi")) {
            botSay("En local, je sais :\n"
                    + "• résumé, qui attend, combien de groupes…\n"
                    + "• cherche <mot>, ouvre les groupes/WhatsApp\n"
                    + "• nouvelle conversation\n"
                    + "• nettoie les doublons, tout marquer lu, "
                    + "archive les anciennes\n"
                    + "• sauvegarde, mise à jour, mode discret\n"
                    + "• conseil, idée, blague, jeu, calcul\n"
                    + "• parle comme moi (j'apprends de tes "
                    + "phrases, en local)\n"
                    + "• réfléchis, montre ta réflexion\n"
                    + "• aide-moi à choisir X ou Y");
            return;
        }

        // Nouvelle conversation : démarrer un échange sans attendre
        // une notification entrante.
        if (hasAny(command, "nouvelle conversation",
                "nouvelle conv", "ecrire a quelqu un",
                "ecrire a un contact", "nouveau message",
                "contacter quelqu un", "demarrer une conversation",
                "commencer une conversation",
                "lancer une conversation", "envoyer un message a")) {
            setBotResponse("J'ouvre Nouvelle conversation.");
            showNewConversationScreen();
            return;
        }

        // Idées d'amélioration de l'application.
        if (hasAny(command, "ameliore", "amelioration", "idee",
                "nouvelle fonction", "fonctionnalite",
                "quoi de neuf a venir", "prochaine version")) {
            String idea = pickBot(
                    "Séparer les grosses bulles en messages "
                            + "distincts.",
                    "Des rappels « à répondre plus tard ».",
                    "Un widget « À répondre » sur l'accueil.",
                    "Exporter une discussion en texte propre.",
                    "Des séparateurs de dates dans les bulles.",
                    "Tes propres modèles de réponse.");
            botSay("💡 " + idea);
            return;
        }

        // Recherche dans les messages.
        if (hasAny(command, "cherche ", "recherche ", "rechercher ",
                "trouve ", "search ") || command.equals("cherche")
                || command.equals("recherche")) {
            String term = command;
            String[] prefixes = new String[]{"cherche ", "recherche ",
                    "rechercher ", "trouve ", "search ",
                    "cherche", "recherche"};
            for (int i = 0; i < prefixes.length; i++) {
                if (term.startsWith(prefixes[i])) {
                    term = term.substring(prefixes[i].length()).trim();
                    break;
                }
            }
            term = term.replaceFirst(
                    "^(le |la |les |un |une |des |dans |message |"
                            + "messages |conversation |conversations )+",
                    "").trim();
            if (term.isEmpty()) {
                botSay("Chercher quoi ? Exemple : « cherche maman ».");
                return;
            }
            setBotResponse("Je cherche « " + term + " ».");
            savedSearchQuery = term;
            currentFilter = "all";
            if (searchInput != null) {
                searchInput.setText(term);
                searchInput.setSelection(term.length());
            }
            switchTab(0);
            lastRenderedSnapshot = "";
            refreshIfChanged();
            return;
        }

        // Ouvrir des écrans et des filtres.
        boolean wantsOpen = hasAny(command, "ouvre", "ouvrir",
                "montre", "voir", "affiche", "va sur", "aller",
                "emmene", "amene");
        if (hasAny(command, "whatsapp") && wantsOpen) {
            botSay("J'ouvre WhatsApp.");
            openWhatsApp();
            return;
        }
        if (hasAny(command, "parametres", "reglages", "options")
                && wantsOpen && !hasAny(command, "notification")) {
            setBotResponse("J'ouvre les Paramètres.");
            switchTab(2);
            return;
        }
        if (hasAny(command, "messages", "discussions", "accueil",
                "liste") && wantsOpen
                && !hasAny(command, "groupe", "archive", "epingle",
                        "repondre", "attente")) {
            openBotFilter("all",
                    "Voici tes conversations.");
            return;
        }
        if (hasAny(command, "groupe") && wantsOpen) {
            openBotFilter("groups", "Voici tes "
                    + pluralBot(counts[3], "groupe", "groupes") + ".");
            return;
        }
        if (hasAny(command, "archive") && wantsOpen) {
            openBotFilter("archived", "Voici tes conversations "
                    + "archivées (" + counts[4] + ").");
            return;
        }
        if (hasAny(command, "epingle") && wantsOpen) {
            openBotFilter("pinned", "Voici tes conversations "
                    + "épinglées (" + counts[5] + ").");
            return;
        }

        // Mode discret explicite.
        if (hasAny(command, "discret")) {
            if (hasAny(command, "desactive", "enleve", "retire",
                    "coupe", "off", "arrete")) {
                if (!discreetMode) {
                    botSay("Il est déjà désactivé.");
                } else {
                    setDiscreetFromBot(false, "Mode discret "
                            + "désactivé : les aperçus reviennent.");
                }
                return;
            }
            if (hasAny(command, "active", "mets", "allume", "on",
                    "masque", "cache")) {
                if (discreetMode) {
                    botSay("Il est déjà activé.");
                } else {
                    setDiscreetFromBot(true,
                            "Mode discret activé.");
                }
                return;
            }
            setBotPending("discreet");
            botSay("Le mode discret est " + (discreetMode
                    ? "activé : les aperçus sont masqués."
                    : "désactivé : les aperçus sont visibles.")
                    + " Tu veux que je le " + (discreetMode
                    ? "désactive" : "active") + " ?");
            return;
        }

        // Autorisation notifications.
        if (hasAny(command, "autorisation", "acces aux notifications",
                "permission", "notifications activees",
                "tu recois les notifications")) {
            boolean enabled = hasNotificationAccess();
            if (hasAny(command, "ouvre", "active", "reglage",
                    "parametre", "corrige")) {
                botSay(enabled
                        ? "C'est déjà activé, je t'ouvre quand même "
                                + "les réglages."
                        : "J'ouvre les réglages : active WA Companion "
                                + "dans l'accès aux notifications.");
                openNotificationSettings();
            } else {
                botSay(enabled
                        ? "Oui, c'est activé."
                        : "Non, c'est désactivé. Dis « ouvre les "
                                + "réglages » et je t'y emmène.");
            }
            return;
        }

        // Mise à jour et version.
        if (hasAny(command, "mise a jour", "mettre a jour", "maj",
                "nouvelle version", "update", "derniere version")) {
            botSay("Je vérifie.");
            checkForUpdate();
            return;
        }
        if (hasAny(command, "version", "quelle version")) {
            setBotPending("update");
            botSay("Version " + installedVersionName()
                    + ". Je vérifie s'il y a plus récent ?");
            return;
        }

        // Sauvegarde : état, action, export.
        if (hasAny(command, "sauvegarde", "sauvegarder", "backup",
                "export", "exporter", "copie de secours")) {
            long backupTime = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getLong(AUTO_BACKUP_TIME, 0);
            if (hasAny(command, "export", "partage", "notes",
                    "envoie")) {
                botSay("J'ouvre l'export.");
                exportLocalMemory();
                return;
            }
            if (hasAny(command, "quand", "derniere", "etat",
                    "est ce que", "existe")) {
                setBotPending("export");
                botSay(backupTime > 0
                        ? "Dernière sauvegarde : "
                                + formatFullTime(backupTime)
                                + ". Je lance aussi l'export ?"
                        : "Aucune pour le moment. Dis « fais une "
                                + "sauvegarde ».");
                return;
            }
            saveAutoBackup();
            gainBotXp(5);
            setBotPending("export");
            botSay("Sauvegarde faite ✅. Export aussi ?");
            return;
        }

        // Actions groupées (confirmation avant modification).
        if (hasAny(command, "tout lu", "tout marquer lu",
                "marquer tout lu", "marque tout comme lu",
                "tout est lu", "zero attente")) {
            if (counts[2] == 0) {
                botSay("Rien à marquer, tout est lu.");
            } else {
                botSay("Je te demande confirmation.");
                confirmBotGroupAction("read");
            }
            return;
        }
        if (hasAny(command, "archive les anciennes",
                "archiver les anciennes", "archive les vieilles",
                "archiver", "menage des archives")) {
            botSay("Je te demande confirmation.");
            confirmBotGroupAction("archive");
            return;
        }
        if (hasAny(command, "nettoie", "nettoyer", "menage",
                "supprime les doublons", "enleve les doublons",
                "retire les doublons", "clean")) {
            if (counts[8] == 0) {
                botSay("Aucun doublon. C'est propre ✨");
            } else {
                botSay(pluralBot(counts[8], "doublon",
                        "doublons") + " repéré(s). Je te demande "
                        + "confirmation.");
                confirmCleanDuplicates();
            }
            return;
        }

        // Qui attend depuis le plus longtemps ?
        if (hasAny(command, "qui attend", "plus longtemps",
                "plus ancienne", "attend depuis", "en retard",
                "oublie de repondre", "pas repondu")) {
            Conversation oldest = oldestTodoConversation();
            if (oldest == null) {
                botSay("Personne n'attend.");
            } else {
                String who = discreetMode
                        ? "une conversation masquée (mode discret)"
                        : displayName(oldest);
                setBotPending("todo");
                botSay(who + ", depuis le "
                        + formatFullTime(oldest.latest.time)
                        + ". " + counts[2] + " en attente au total. "
                        + "Je t'ouvre la liste ?");
            }
            return;
        }

        // Résumé de la situation / de la journée.
        if (hasAny(command, "resume", "bilan", "situation",
                "quoi de neuf", "des nouvelles", "journee",
                "recap", "point sur", "comment ca se passe")) {
            Conversation oldest = oldestTodoConversation();
            StringBuilder text = new StringBuilder();
            text.append("Résumé :\n");
            text.append("• Aujourd'hui : ").append(pluralBot(
                    counts[9], "élément reçu", "éléments reçus"))
                    .append("\n");
            text.append("• ").append(pluralBot(counts[0],
                    "conversation locale", "conversations locales"))
                    .append(", ").append(counts[1])
                    .append(" éléments mémorisés\n");
            text.append("• À répondre : ").append(counts[2]);
            if (oldest != null) {
                text.append(" (plus ancienne : ")
                        .append(discreetMode ? "masquée"
                                : displayName(oldest))
                        .append(")");
            }
            text.append("\n• Santé de l'app : ")
                    .append(botHealthNow(counts)).append("/100");
            if (counts[8] > 0) {
                text.append("\n• ").append(pluralBot(counts[8],
                        "doublon à nettoyer",
                        "doublons à nettoyer"));
            }
            if (counts[2] > 0) {
                setBotPending("todo");
                text.append("\nTu veux voir qui attend une réponse ?");
            } else if (counts[8] > 0) {
                setBotPending("clean");
                text.append("\nTu veux que je nettoie les doublons ?");
            }
            botSay(text.toString());
            return;
        }

        // Santé / score.
        if (hasAny(command, "sante", "score", "etat de l app",
                "etat general", "diagnostic")) {
            int score = botHealthNow(counts);
            String detail = score >= 85
                    ? "Excellent."
                    : score >= 60
                            ? counts[2] + " à répondre, " + counts[8]
                                    + " doublon(s)."
                            : "À améliorer.";
            if (counts[8] > 0) {
                setBotPending("clean");
                detail += " Je nettoie les doublons ?";
            } else if (counts[2] > 0) {
                setBotPending("todo");
                detail += " Je te montre qui attend ?";
            }
            botSay("Santé de l'app : " + score + "/100. " + detail);
            return;
        }

        // Doublons et grosses bulles (état).
        if (hasAny(command, "doublon")) {
            if (counts[8] == 0) {
                botSay("Aucun doublon ✨");
            } else {
                setBotPending("clean");
                botSay(pluralBot(counts[8], "doublon",
                        "doublons") + ". Je nettoie ?");
            }
            return;
        }
        if (hasAny(command, "grosse bulle", "grosses bulles",
                "pave", "multi lignes", "multiligne")) {
            botSay(counts[7] == 0
                    ? "Aucune."
                    : pluralBot(counts[7], "grosse bulle",
                            "grosses bulles")
                            + " : WhatsApp regroupe plusieurs "
                            + "messages en une notification.");
            return;
        }

        // Mémoire / stockage.
        if (hasAny(command, "memoire", "stockage", "place",
                "capacite", "limite", "plein")) {
            int percent = counts[1] * 100 / MAX_HISTORY_ITEMS;
            botSay(counts[1] + " éléments sur " + MAX_HISTORY_ITEMS + " ("
                    + percent + " %).");
            return;
        }

        // Conseil.
        if (hasAny(command, "conseil", "astuce", "tip",
                "que me conseilles", "recommande")) {
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            prefs.edit().putInt(WA_BOT_ADVICE_INDEX,
                    prefs.getInt(WA_BOT_ADVICE_INDEX, 0) + 1).apply();
            botSay("💡 " + currentBotAdvice());
            return;
        }

        // Compteurs précis (« combien de... » et variantes).
        boolean asksCount = hasAny(command, "combien", "nombre",
                "stats", "statistique", "compteur");
        if (asksCount || hasAny(command, "a repondre", "en attente",
                "groupe", "archive", "epingle")) {
            if (hasAny(command, "groupe")) {
                botSay("Tu as " + pluralBot(counts[3], "groupe",
                        "groupes") + ".");
                return;
            }
            if (hasAny(command, "archive")) {
                botSay("Tu as " + pluralBot(counts[4],
                        "conversation archivée",
                        "conversations archivées") + ".");
                return;
            }
            if (hasAny(command, "epingle")) {
                botSay("Tu as " + pluralBot(counts[5],
                        "conversation épinglée",
                        "conversations épinglées") + ".");
                return;
            }
            if (hasAny(command, "reponse envoyee", "mes reponses",
                    "reponses locales")) {
                botSay("Tu as envoyé " + pluralBot(counts[6],
                        "réponse depuis WA Companion",
                        "réponses depuis WA Companion") + ".");
                return;
            }
            if (hasAny(command, "message", "element",
                    "notification")) {
                botSay("Je mémorise " + pluralBot(counts[1],
                        "élément", "éléments") + " au total, dont "
                        + counts[9] + " aujourd'hui.");
                return;
            }
            if (hasAny(command, "a repondre", "en attente",
                    "attendent", "repondre")) {
                if (counts[2] == 0) {
                    botSay("Aucune. Tout est à jour.");
                } else if (wantsOpen || !asksCount) {
                    openBotFilter("todo", "Je t'ouvre les "
                            + pluralBot(counts[2],
                                    "conversation à répondre",
                                    "conversations à répondre") + ".");
                } else {
                    setBotPending("todo");
                    botSay(counts[2] + " à répondre. Je te les "
                            + "montre ?");
                }
                return;
            }
            if (hasAny(command, "conversation", "discussion",
                    "contact") || asksCount) {
                botSay(counts[0] + " conversations, " + counts[1]
                        + " éléments, " + counts[2] + " à répondre, "
                        + counts[3] + " groupe(s).");
                return;
            }
        }

        // Cerveau v3, passe tardive : sujets de discussion,
        // culture générale, charabia de clavier, fautes de
        // frappe devinées, puis repli vivant avec relance.
        botBrainLate(raw, command);
    }

    // ----------------------------------------------------------
    // Cerveau WA-Bot v3 : moteur de motifs local, inspiré des
    // chatbots classiques amateurs (ELIZA : reformulation par
    // motifs ; ALICE/AIML : catégories motif -> réponses
    // multiples, wildcards, sujet de conversation, mémoire de
    // l'utilisateur ; Mitsuku/Cleverbot : réponses variées et
    // relances). Code original, 100 % local, aucune API.
    // ----------------------------------------------------------

    private static final String WA_BOT_USER_NAME = "wa_bot_user_name";
    private static final String WA_BOT_LIKES = "wa_bot_likes";
    private static final String WA_BOT_DISLIKES = "wa_bot_dislikes";
    private static final String WA_BOT_FAVORITE = "wa_bot_favorite";
    private static final String WA_BOT_MOOD = "wa_bot_mood";
    private static final String WA_BOT_TOPIC = "wa_bot_topic";
    private static final String WA_BOT_GUESS = "wa_bot_guess";
    private static final String WA_BOT_GUESS_TRIES = "wa_bot_guess_tries";

    private String botPref(String key) {
        return getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(key, "");
    }

    private void botSetPref(String key, String value) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(key, value == null ? "" : value).apply();
    }

    private String botUserName() {
        String name = botPref(WA_BOT_USER_NAME);
        return name.isEmpty() ? "Vioue" : name;
    }

    private String pickBotArray(String[] variants) {
        return pickBot(variants);
    }

    private int botRandom(int bound) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        int index = prefs.getInt(WA_BOT_VARIANT, 0);
        prefs.edit().putInt(WA_BOT_VARIANT, index + 1).apply();
        long mix = System.currentTimeMillis() / 997L + index * 31L;
        return (int) Math.abs(mix % bound);
    }

    // Wildcard style AIML : capture ce qui suit un motif.
    private String captureAfter(String command, String marker) {
        int at = command.indexOf(marker);
        if (at < 0) return null;
        String rest = command.substring(at + marker.length()).trim();
        return rest.isEmpty() ? null : rest;
    }

    private String captureAny(String command, String... markers) {
        for (int i = 0; i < markers.length; i++) {
            String captured = captureAfter(command, markers[i]);
            if (captured != null) return captured;
        }
        return null;
    }

    // Reformulation ELIZA : je <-> tu, mon <-> ton, etc.
    private String swapPronouns(String text) {
        String[] words = text.split(" ");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if ("je".equals(w)) w = "tu";
            else if ("tu".equals(w)) w = "je";
            else if ("mon".equals(w)) w = "ton";
            else if ("ton".equals(w)) w = "mon";
            else if ("ma".equals(w)) w = "ta";
            else if ("ta".equals(w)) w = "ma";
            else if ("mes".equals(w)) w = "tes";
            else if ("tes".equals(w)) w = "mes";
            else if ("moi".equals(w)) w = "toi";
            else if ("toi".equals(w)) w = "moi";
            else if ("suis".equals(w)) w = "es";
            else if ("ai".equals(w)) w = "as";
            if (out.length() > 0) out.append(" ");
            out.append(w);
        }
        return out.toString();
    }

    private boolean matchesTrigger(String command, String trigger) {
        if (trigger.indexOf(' ') >= 0) {
            return command.contains(trigger);
        }
        return botWord(command, trigger);
    }

    // Catégorie AIML : motifs -> réponses multiples, sujet retenu.
    private boolean botTopic(String command, String topic,
                             String[] triggers, String[] replies) {
        for (int i = 0; i < triggers.length; i++) {
            if (matchesTrigger(command, triggers[i])) {
                botSetPref(WA_BOT_TOPIC, topic);
                botSay(pickBotArray(replies));
                return true;
            }
        }
        return false;
    }

    private String botJoke() {
        return pickBotArray(new String[]{
                "Pourquoi les robots ne prennent-ils jamais de café ? "
                        + "Parce qu'ils préfèrent les mises à jour. ☕🤖",
                "Que dit un message WhatsApp à un autre ? "
                        + "« On se retrouve dans les notifications. »",
                "Pourquoi WA-Bot ne se perd-il jamais ? Parce qu'il "
                        + "suit toujours le fil... de discussion.",
                "Quel est le comble pour une mini IA locale ? Avoir "
                        + "peur de sortir de l'application.",
                "Que fait un téléphone quand il est fatigué ? Il se "
                        + "met en mode avion pour souffler.",
                "Pourquoi les plongeurs plongent-ils toujours en "
                        + "arrière ? Parce que sinon, ils tombent "
                        + "dans le bateau.",
                "Quel est l'animal le plus heureux ? Le hibou, "
                        + "parce que sa femme est chouette.",
                "Que dit une imprimante à une autre ? « J'ai "
                        + "l'impression qu'on se connaît. »",
                "Pourquoi les squelettes ne se battent-ils jamais ? "
                        + "Ils n'ont pas le cœur à ça.",
                "Quel est le comble pour un électricien ? De ne pas "
                        + "être au courant.",
                "Que fait une fraise sur un cheval ? Tagada tagada.",
                "Pourquoi le livre de maths est-il triste ? Parce "
                        + "qu'il a trop de problèmes.",
                "Quel est le sport préféré des insectes ? Le "
                        + "criquet... enfin, le cricket.",
                "Que dit un citron quand il est pressé ? « Je suis "
                        + "sous pression ! »",
                "Pourquoi les vaches ferment-elles les yeux quand "
                        + "on les trait ? Pour faire du lait concentré.",
                "Quel est le comble pour un jardinier ? De raconter "
                        + "des salades.",
                "Que fait un chat dans un magasin de jouets ? Il "
                        + "cherche une souris sans fil.",
                "Pourquoi les ordinateurs n'aiment-ils pas le "
                        + "soleil ? Ils ont peur des fenêtres ouvertes.",
                "Quel est l'aliment le plus drôle ? Le riz, parce "
                        + "qu'il fait rire... enfin, il est cuit.",
                "Que dit une banane à une autre ? « Tu as une "
                        + "mine épluchée aujourd'hui. »",
                "Pourquoi WA-Bot ne raconte-t-il jamais de secrets ? "
                        + "Parce que tout reste en local. 🤖",
                "Quel est le comble pour un poisson ? D'avoir le "
                        + "mal de mer.",
                "Que fait un robot quand il a faim ? Il mange des "
                        + "cookies... de navigateur.",
                "Pourquoi les étoiles ne font-elles pas de bruit ? "
                        + "Parce qu'elles sont dans le vide de la "
                        + "conversation.",
                "Quel est le plat préféré des robots ? Les puces... "
                        + "électroniques, bien sûr.",
                "Que dit un mur à un autre mur ? « On se retrouve "
                        + "au coin. »"});
    }

    private String botFact() {
        return pickBotArray(new String[]{
                "Le savais-tu ? Le cœur d'une crevette se trouve "
                        + "dans sa tête.",
                "Le savais-tu ? Les pieuvres ont trois cœurs et le "
                        + "sang bleu.",
                "Le savais-tu ? Le miel ne périme pratiquement "
                        + "jamais : on en a retrouvé du comestible "
                        + "dans des tombes égyptiennes.",
                "Le savais-tu ? Un jour sur Vénus dure plus "
                        + "longtemps qu'une année sur Vénus.",
                "Le savais-tu ? Les bananes sont légèrement "
                        + "radioactives, à cause du potassium.",
                "Le savais-tu ? Le premier message texte de "
                        + "l'histoire disait « Joyeux Noël », en 1992.",
                "Le savais-tu ? Ton téléphone a plus de puissance "
                        + "de calcul que les ordinateurs qui ont "
                        + "envoyé Apollo sur la Lune.",
                "Le savais-tu ? Les flamants roses naissent gris ; "
                        + "c'est leur nourriture qui les rend roses.",
                "Le savais-tu ? Il y a plus de parties d'échecs "
                        + "possibles que d'atomes dans l'univers "
                        + "observable.",
                "Le savais-tu ? Le mot « robot » vient du tchèque "
                        + "« robota », qui veut dire travail forcé.",
                "Le savais-tu ? ELIZA, un des premiers chatbots, "
                        + "date de 1966. Je suis son arrière-petit-"
                        + "cousin, en plus drôle.",
                "Le savais-tu ? Les loutres se tiennent la patte "
                        + "en dormant pour ne pas dériver.",
                "Le savais-tu ? La tour Eiffel grandit d'environ "
                        + "15 cm en été, à cause de la chaleur.",
                "Le savais-tu ? Un nuage moyen pèse environ "
                        + "500 tonnes, comme 100 éléphants.",
                "Le savais-tu ? Les chats ne sentent pas le goût "
                        + "sucré.",
                "Le savais-tu ? Le Sahara était autrefois une "
                        + "savane verte avec des lacs.",
                "Le savais-tu ? Ton cerveau produit assez "
                        + "d'électricité pour alimenter une petite "
                        + "ampoule.",
                "Le savais-tu ? Les requins existent depuis plus "
                        + "longtemps que les arbres.",
                "Le savais-tu ? Le premier emoji a été créé au "
                        + "Japon en 1999.",
                "Le savais-tu ? WhatsApp a été créé en 2009 par "
                        + "deux anciens employés de Yahoo.",
                "Le savais-tu ? Il existe plus de 3 000 espèces "
                        + "de moustiques, et seules les femelles "
                        + "piquent.",
                "Le savais-tu ? La Lune s'éloigne de la Terre "
                        + "d'environ 4 cm par an.",
                "Le savais-tu ? Les fourmis ne dorment jamais "
                        + "vraiment, elles font des micro-siestes.",
                "Le savais-tu ? Le code que je suis fait plus de "
                        + "4 000 lignes, et je tiens dans ta poche."});
    }

    // Mémoire de l'utilisateur, style AIML : prénom, goûts,
    // préférences, humeur. Tout reste sur le téléphone.
    private boolean botMemory(String raw, String command) {
        String captured;
        captured = captureAny(command, "je m appelle ",
                "mon prenom est ", "appelle moi ", "moi c est ");
        if (captured != null && captured.length() <= 30
                && !hasAny(captured, "pas", "plus", "quoi")) {
            String name = captured.split(" ")[0];
            name = name.substring(0, 1).toUpperCase(Locale.FRENCH)
                    + name.substring(1);
            botSetPref(WA_BOT_USER_NAME, name);
            gainBotXp(3);
            botSay(pickBot("Enchanté, " + name + " ! Noté.",
                    name + ", c'est noté."));
            return true;
        }
        if (hasAny(command, "comment je m appelle",
                "mon prenom", "tu connais mon nom",
                "quel est mon nom")) {
            botSay(botUserName() + ", évidemment.");
            return true;
        }
        captured = captureAny(command, "je n aime pas ",
                "je deteste ", "j ai horreur de ");
        if (captured != null) {
            botSetPref(WA_BOT_DISLIKES, captured);
            botSay("Noté : pas fan de " + captured + ".");
            return true;
        }
        captured = captureAny(command, "j adore ", "j aime ",
                "je kiffe ", "je suis fan de ");
        if (captured != null) {
            botSetPref(WA_BOT_LIKES, captured);
            gainBotXp(2);
            botSay(pickBot(captured + ", noté.",
                    "Bon goût. C'est retenu.",
                    "Noté. Qu'est-ce que tu aimes là-dedans ?"));
            return true;
        }
        if (hasAny(command, "qu est ce que j aime",
                "ce que j aime", "mes gouts", "tu sais ce que j aime")) {
            String likes = botPref(WA_BOT_LIKES);
            String dislikes = botPref(WA_BOT_DISLIKES);
            String favorite = botPref(WA_BOT_FAVORITE);
            if (likes.isEmpty() && dislikes.isEmpty()
                    && favorite.isEmpty()) {
                botSay("Rien encore. Dis-moi « j'aime… » "
                        + "et je retiens.");
            } else {
                StringBuilder text = new StringBuilder(
                        "D'après ma mémoire locale, " + botUserName()
                                + " :");
                if (!likes.isEmpty()) {
                    text.append("\n• Tu aimes : ").append(likes);
                }
                if (!favorite.isEmpty()) {
                    text.append("\n• Ton préféré : ").append(favorite);
                }
                if (!dislikes.isEmpty()) {
                    text.append("\n• Tu n'aimes pas : ")
                            .append(dislikes);
                }
                botSay(text.toString());
            }
            return true;
        }
        if (command.contains("prefere") && command.contains(" est ")) {
            String favorite = captureAfter(command, " est ");
            if (favorite != null && favorite.length() <= 60) {
                botSetPref(WA_BOT_FAVORITE, favorite);
                botSay("Noté : " + favorite + ".");
                return true;
            }
        }
        return false;
    }

    // Reformulations ELIZA : émotions, envies, opinions.
    private boolean botEliza(String command) {
        String captured;
        String name = botUserName();

        if (hasAny(command, "je suis triste", "je suis deprime",
                "je vais mal", "ca va mal", "je suis malheureux",
                "j ai le moral a zero", "je pleure")) {
            botSetPref(WA_BOT_MOOD, "triste");
            String because = captureAfter(command, "parce que ");
            botSay(because != null
                    ? "Désolé, " + name + ". Tu veux en parler ?"
                    : pickBot("Qu'est-ce qui s'est passé ?",
                            "Je suis là. Tu veux en parler, ou "
                                    + "une blague pour changer "
                                    + "d'air ?",
                            "Jour sans ? Ça arrive. Je t'écoute."));
            return true;
        }
        if (hasAny(command, "je suis fatigue", "je suis creve",
                "j ai sommeil", "je suis epuise")) {
            botSetPref(WA_BOT_MOOD, "fatigué");
            botSay(pickBot("Repose-toi, je veille. 🤖",
                    "Sieste ou verre d'eau, au choix.",
                    "Va dormir, je garde la maison."));
            return true;
        }
        if (hasAny(command, "je suis content", "je suis heureux",
                "je vais bien", "ca va bien", "je suis de bonne humeur",
                "je suis joyeux")) {
            botSetPref(WA_BOT_MOOD, "content");
            botSay(pickBot("Bonne nouvelle ! Qu'est-ce qui "
                            + "te rend content ?",
                    "Super ☀️", "Ça fait plaisir."));
            return true;
        }
        if (hasAny(command, "je suis enerve", "je suis en colere",
                "ca m enerve", "je suis furieux", "j en ai marre")) {
            botSetPref(WA_BOT_MOOD, "énervé");
            botSay(pickBot("Respire. Qu'est-ce qui t'a énervé ?",
                    "Raconte, ça soulage.",
                    "Si c'est une conversation, on peut "
                            + "l'archiver 😌"));
            return true;
        }
        if (hasAny(command, "je suis stresse", "je stresse",
                "je suis anxieux", "j ai peur", "je suis inquiet")) {
            String fear = captureAny(command, "j ai peur de ",
                    "peur de ", "stresse par ", "stresse a cause de ");
            botSetPref(WA_BOT_MOOD, "stressé");
            botSay(fear != null
                    ? "C'est normal d'avoir peur de " + fear
                            + ". Qu'est-ce qui t'inquiète le plus ?"
                    : pickBot("Une chose à la fois, " + name + ".",
                            "Respire. Qu'est-ce qui te stresse ?"));
            return true;
        }
        if (hasAny(command, "je m ennuie", "je suis ennuye",
                "c est ennuyeux", "je sais pas quoi faire",
                "je ne sais pas quoi faire")) {
            setBotPending("game");
            botSay(pickBot("On joue ? Dis « oui ».",
                    "Blague, fait amusant ou jeu ?"));
            return true;
        }
        if (hasAny(command, "je suis nul", "j y arrive pas",
                "je n y arrive pas", "c est trop dur",
                "je suis mauvais", "je rate tout")) {
            botSay(pickBot("Stop. Tu as créé WA Companion, "
                            + "c'est pas être nul.",
                    "Qu'est-ce qui bloque ? On regarde ensemble.",
                    "Tu progresses, c'est tout. 💪"));
            return true;
        }
        captured = captureAny(command, "je pense que ",
                "je crois que ", "je trouve que ");
        if (captured != null) {
            botSay(pickBot("Pourquoi ?",
                    "Qu'est-ce qui te fait dire ça ?",
                    "Et si c'était l'inverse ?"));
            return true;
        }
        captured = captureAny(command, "j ai envie de ",
                "je voudrais ", "je veux ");
        if (captured != null && captured.length() <= 80
                && !hasAny(captured, "resume", "groupe", "archive",
                        "nettoie", "sauvegarde", "mise a jour",
                        "ouvre", "cherche", "discret", "conseil",
                        "blague", "conversation", "whatsapp",
                        "repondre", "doublon", "sante", "jeu",
                        "devinette", "jouer")) {
            botSay(pickBot("Qu'est-ce qui t'en empêche ?",
                    "Premier petit pas ?",
                    "Noté. Tu t'y mets quand ?"));
            return true;
        }
        captured = captureAfter(command, "j ai besoin de ");
        if (captured != null) {
            botSay("C'est urgent, ou ça peut attendre ?");
            return true;
        }
        captured = captureAfter(command, "je me sens ");
        if (captured != null) {
            botSetPref(WA_BOT_MOOD, captured);
            botSay(pickBot("Depuis quand ?",
                    "Qu'est-ce qui t'aiderait, là ?"));
            return true;
        }
        captured = captureAny(command, "je reve de ",
                "mon reve est ", "je reverais de ");
        if (captured != null) {
            botSay(pickBot("Beau rêve. Tu t'en approches déjà ?",
                    "Si ça arrivait demain, tu ferais quoi "
                            + "en premier ?"));
            return true;
        }
        if (command.startsWith("parce que ")) {
            String reason = captureAfter(command, "parce que ");
            botSay(pickBot("D'accord. Et ensuite ?",
                    "Et ça te fait quoi ?"));
            return true;
        }
        if (botWord(command, "toujours")
                && hasAny(command, "tu ", "il ", "elle ", "ils ")) {
            botSay("Toujours, vraiment ? Un exemple ?");
            return true;
        }
        if (botWord(command, "jamais")
                && hasAny(command, "tu ", "il ", "elle ", "ils ")) {
            botSay("Jamais, même pas une fois ?");
            return true;
        }
        return false;
    }

    // Compliments et insultes légères, désamorcées avec humour.
    private boolean botComplimentInsult(String command) {
        if (hasAny(command, "tu es genial", "tu es super",
                "tu es intelligent", "tu es drole", "je t aime",
                "tu es le meilleur", "bravo", "bien joue",
                "tu es beau", "tu es mignon", "t es fort",
                "tu es fort")) {
            gainBotXp(2);
            botSay(pickBot("Merci ! 🤖💙", "C'est gentil.",
                    "Toi aussi, c'est toi qui m'as créé."));
            return true;
        }
        if (hasAny(command, "tu es nul", "t es nul", "tu es bete",
                "tu es moche", "tu sers a rien", "tu es inutile",
                "ferme la", "tais toi", "tu es chiant",
                "je te deteste", "tu es debile", "idiot")) {
            botSay(pickBot("Aïe. Je m'améliore chaque semaine.",
                    "Noté comme bug. Je devrais mieux faire quoi ?",
                    "Jour sans, désolé. On recommence ?",
                    "Une idée pour m'améliorer ?"));
            return true;
        }
        return false;
    }

    // Mini-jeux texte : pile ou face, dé, pierre-feuille-ciseaux,
    // devinette de nombre.
    private boolean botGames(String command, String pending) {
        if ("pfc".equals(pending)
                && hasAny(command, "pierre", "feuille", "ciseaux",
                        "papier")) {
            playPfc(command);
            return true;
        }
        if ("guess".equals(pending)) {
            if (hasAny(command, "abandon", "je sais pas",
                    "je ne sais pas", "reponse", "solution")) {
                int target = getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getInt(WA_BOT_GUESS, 0);
                setBotPending("");
                botSay("C'était " + target + ".");
                return true;
            }
            Integer guess = parseFirstInt(command);
            if (guess != null) {
                int target = getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getInt(WA_BOT_GUESS, 0);
                SharedPreferences prefs =
                        getSharedPreferences(PREFS, MODE_PRIVATE);
                int tries = prefs.getInt(WA_BOT_GUESS_TRIES, 0) + 1;
                prefs.edit().putInt(WA_BOT_GUESS_TRIES, tries).apply();
                if (guess.intValue() == target) {
                    setBotPending("");
                    gainBotXp(10);
                    botSay("🎉 " + target + ", en "
                            + pluralBot(tries, "essai", "essais")
                            + ". +10 XP.");
                } else {
                    int diff = Math.abs(guess.intValue() - target);
                    String hint = diff <= 5 ? "Tu brûles ! 🔥"
                            : diff <= 15 ? "Tu chauffes."
                            : diff <= 30 ? "Tiède..."
                            : "Froid, très froid. 🧊";
                    botSay((guess.intValue() < target
                            ? "Plus grand ! " : "Plus petit ! ")
                            + hint + " Essai n°" + tries + ".");
                }
                return true;
            }
        }
        if (hasAny(command, "pile ou face", "lance une piece",
                "piece")) {
            botSay("🪙 " + (botRandom(2) == 0
                    ? "Pile !" : "Face !"));
            return true;
        }
        if (hasAny(command, "lance un de", "lance le de",
                "jette un de", "lancer le de", "de a jouer")) {
            int roll = botRandom(6) + 1;
            botSay("🎲 " + roll + " !");
            return true;
        }
        if (hasAny(command, "pierre feuille ciseaux",
                "pierre papier ciseaux", "chifoumi")) {
            if (hasAny(command, "je joue", "je choisis",
                    "je mets")) {
                playPfc(command);
            } else {
                setBotPending("pfc");
                botSay("✊✋✌️ À toi : pierre, feuille ou ciseaux ?");
            }
            return true;
        }
        if (hasAny(command, "devinette", "devine un nombre",
                "devine le nombre", "jeu du nombre",
                "nombre mystere", "devine")) {
            int target = botRandom(100) + 1;
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            prefs.edit().putInt(WA_BOT_GUESS, target)
                    .putInt(WA_BOT_GUESS_TRIES, 0).apply();
            setBotPending("guess");
            botSay("Je pense à un nombre entre 1 et 100. Devine.");
            return true;
        }
        if (hasAny(command, "on joue", "jouons", "un jeu",
                "mini jeu") || botWord(command, "jeu")
                || botWord(command, "jeux")) {
            setBotPending("game");
            botSay("Devinette, pile ou face, dé, ou "
                    + "pierre-feuille-ciseaux ?");
            return true;
        }
        return false;
    }

    private void playPfc(String command) {
        String user = command.contains("ciseaux") ? "ciseaux"
                : hasAny(command, "feuille", "papier") ? "feuille"
                : "pierre";
        String[] choices = new String[]{"pierre", "feuille", "ciseaux"};
        String mine = choices[botRandom(3)];
        setBotPending("");
        String result;
        if (user.equals(mine)) {
            result = "Égalité ! On rejoue ?";
        } else if (("pierre".equals(user) && "ciseaux".equals(mine))
                || ("feuille".equals(user) && "pierre".equals(mine))
                || ("ciseaux".equals(user) && "feuille".equals(mine))) {
            gainBotXp(5);
            result = "Tu gagnes 🎉";
        } else {
            result = "Je gagne 🤖";
        }
        botSay("Tu joues " + user + ", je joue " + mine + ". "
                + result);
    }

    private Integer parseFirstInt(String command) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("-?\\d+").matcher(command);
        if (matcher.find()) {
            try {
                return Integer.valueOf(matcher.group());
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    // Calculs simples et conversions, en local.
    private boolean botMath(String raw, String command) {
        boolean explain = hasAny(command, "reflechis", "explique",
                "etape par etape", "detaille",
                "comment tu trouves", "montre ton raisonnement",
                "montre ta reflexion");
        String expr = raw.toLowerCase(Locale.FRENCH)
                .replace(",", ".")
                .replace("divisé par", "/")
                .replace("divise par", "/")
                .replace("fois", "*")
                .replace("multiplié par", "*")
                .replace("plus", "+")
                .replace("moins", "-");
        java.util.regex.Matcher percent = java.util.regex.Pattern
                .compile("(\\d+(?:\\.\\d+)?)\\s*%\\s*de\\s*"
                        + "(\\d+(?:\\.\\d+)?)")
                .matcher(expr);
        if (percent.find()) {
            double part = Double.parseDouble(percent.group(1));
            double whole = Double.parseDouble(percent.group(2));
            double result = part * whole / 100.0;
            if (explain) {
                String text = "🧠 Je réfléchis :\n"
                        + "1. 1 % de " + formatNumber(whole)
                        + " = " + formatNumber(whole / 100.0) + ".\n"
                        + "2. " + formatNumber(part) + " % = "
                        + formatNumber(part) + " × "
                        + formatNumber(whole / 100.0) + ".\n"
                        + "3. Ça fait " + formatNumber(result)
                        + ". 🧮";
                rememberMathReflection(raw, text);
                botSay(text);
            } else {
                rememberMathReflection(raw, null);
                botSay(formatNumber(part) + " % de "
                        + formatNumber(whole) + " = "
                        + formatNumber(result) + ". 🧮");
            }
            return true;
        }
        java.util.regex.Matcher calc = java.util.regex.Pattern
                .compile("(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/x])\\s*"
                        + "(-?\\d+(?:\\.\\d+)?)")
                .matcher(expr);
        if (calc.find()
                && (hasAny(command, "combien", "calcule", "calcul",
                        "font", "fait", "egal", "resultat")
                        || expr.trim().matches(
                                "[\\d\\s+\\-*/x().]+"))) {
            double a = Double.parseDouble(calc.group(1));
            double b = Double.parseDouble(calc.group(3));
            String op = calc.group(2);
            double result;
            String symbol = op;
            if ("+".equals(op)) {
                result = a + b;
            } else if ("-".equals(op)) {
                result = a - b;
            } else if ("/".equals(op)) {
                if (b == 0) {
                    if (explain) {
                        String text = "🧠 Je réfléchis : diviser "
                                + "par zéro ne donne aucun nombre "
                                + "stable, donc je refuse. 🤖";
                        rememberMathReflection(raw, text);
                        botSay(text);
                    } else {
                        rememberMathReflection(raw, null);
                        botSay("Diviser par zéro, non. 🤖");
                    }
                    return true;
                }
                result = a / b;
                symbol = "÷";
            } else {
                result = a * b;
                symbol = "×";
            }
            if (explain) {
                String check;
                if ("+".equals(op)) {
                    check = formatNumber(result) + " − "
                            + formatNumber(b) + " = "
                            + formatNumber(a);
                } else if ("-".equals(op)) {
                    check = formatNumber(result) + " + "
                            + formatNumber(b) + " = "
                            + formatNumber(a);
                } else if ("/".equals(op)) {
                    check = formatNumber(result) + " × "
                            + formatNumber(b) + " ≈ "
                            + formatNumber(a);
                } else {
                    check = formatNumber(result) + " ÷ "
                            + formatNumber(b) + " = "
                            + formatNumber(a);
                }
                String text = "🧠 Je réfléchis :\n"
                        + "1. Je lis : " + formatNumber(a) + " "
                        + symbol + " " + formatNumber(b) + ".\n"
                        + "2. Je calcule : " + formatNumber(result)
                        + ".\n"
                        + "3. Je vérifie : " + check + ". 🧮";
                rememberMathReflection(raw, text);
                botSay(text);
            } else {
                rememberMathReflection(raw, null);
                botSay(formatNumber(a) + " " + symbol + " "
                        + formatNumber(b) + " = "
                        + formatNumber(result) + ". 🧮");
            }
            return true;
        }
        // Conversions courantes.
        java.util.regex.Matcher conv = java.util.regex.Pattern
                .compile("(\\d+(?:\\.\\d+)?)\\s*"
                        + "(km|kilometres|miles|kg|kilos|livres|"
                        + "cm|centimetres|pouces|litres|ml|"
                        + "degres|°c|celsius|fahrenheit|heures|"
                        + "minutes|secondes|jours|semaines|mois|ans)")
                .matcher(command);
        if (conv.find() && hasAny(command, "convert", "en ",
                "combien", "ca fait", "egal")) {
            double value = Double.parseDouble(conv.group(1));
            String unit = conv.group(2);
            String answer = null;
            if (unit.equals("km") || unit.equals("kilometres")) {
                answer = formatNumber(value) + " km = "
                        + formatNumber(value * 0.621371) + " miles.";
            } else if (unit.equals("miles")) {
                answer = formatNumber(value) + " miles = "
                        + formatNumber(value * 1.60934) + " km.";
            } else if (unit.equals("kg") || unit.equals("kilos")) {
                answer = formatNumber(value) + " kg = "
                        + formatNumber(value * 2.20462) + " livres.";
            } else if (unit.equals("livres")) {
                answer = formatNumber(value) + " livres = "
                        + formatNumber(value * 0.453592) + " kg.";
            } else if (unit.equals("cm")
                    || unit.equals("centimetres")) {
                answer = formatNumber(value) + " cm = "
                        + formatNumber(value / 2.54) + " pouces.";
            } else if (unit.equals("pouces")) {
                answer = formatNumber(value) + " pouces = "
                        + formatNumber(value * 2.54) + " cm.";
            } else if (unit.equals("litres")) {
                answer = formatNumber(value) + " litres = "
                        + formatNumber(value * 1000) + " ml.";
            } else if (unit.equals("ml")) {
                answer = formatNumber(value) + " ml = "
                        + formatNumber(value / 1000.0) + " litres.";
            } else if (unit.equals("degres") || unit.equals("°c")
                    || unit.equals("celsius")) {
                answer = formatNumber(value) + " °C = "
                        + formatNumber(value * 9.0 / 5.0 + 32)
                        + " °F.";
            } else if (unit.equals("fahrenheit")) {
                answer = formatNumber(value) + " °F = "
                        + formatNumber((value - 32) * 5.0 / 9.0)
                        + " °C.";
            } else if (unit.equals("heures")) {
                answer = formatNumber(value) + " h = "
                        + formatNumber(value * 60) + " minutes = "
                        + formatNumber(value * 3600) + " secondes.";
            } else if (unit.equals("minutes")) {
                answer = formatNumber(value) + " minutes = "
                        + formatNumber(value * 60) + " secondes.";
            } else if (unit.equals("secondes")) {
                answer = formatNumber(value) + " secondes = "
                        + formatNumber(value / 60.0) + " minutes.";
            } else if (unit.equals("jours")) {
                answer = formatNumber(value) + " jours = "
                        + formatNumber(value * 24) + " heures.";
            } else if (unit.equals("semaines")) {
                answer = formatNumber(value) + " semaines = "
                        + formatNumber(value * 7) + " jours.";
            } else if (unit.equals("mois")) {
                answer = formatNumber(value) + " mois ≈ "
                        + formatNumber(value * 30.44) + " jours.";
            } else if (unit.equals("ans")) {
                answer = formatNumber(value) + " ans ≈ "
                        + formatNumber(value * 365.25) + " jours.";
            }
            if (answer != null) {
                if (explain) {
                    String text = "🧠 Je réfléchis :\n"
                            + "1. Conversion : "
                            + conversionFormula(unit) + ".\n"
                            + "2. J'applique à "
                            + formatNumber(value) + ".\n"
                            + "3. " + answer + " 🧮";
                    rememberMathReflection(raw, text);
                    botSay(text);
                } else {
                    rememberMathReflection(raw, null);
                    botSay(answer + " 🧮");
                }
                return true;
            }
        }
        return false;
    }

    private String conversionFormula(String unit) {
        if (unit.equals("km") || unit.equals("kilometres")) {
            return "miles = km × 0,621371";
        }
        if (unit.equals("miles")) return "km = miles × 1,60934";
        if (unit.equals("kg") || unit.equals("kilos")) {
            return "livres = kg × 2,20462";
        }
        if (unit.equals("livres")) return "kg = livres × 0,453592";
        if (unit.equals("cm") || unit.equals("centimetres")) {
            return "pouces = cm ÷ 2,54";
        }
        if (unit.equals("pouces")) return "cm = pouces × 2,54";
        if (unit.equals("litres")) return "ml = litres × 1 000";
        if (unit.equals("ml")) return "litres = ml ÷ 1 000";
        if (unit.equals("degres") || unit.equals("°c")
                || unit.equals("celsius")) {
            return "°F = °C × 9/5 + 32";
        }
        if (unit.equals("fahrenheit")) {
            return "°C = (°F − 32) × 5/9";
        }
        if (unit.equals("heures")) {
            return "minutes = heures × 60, secondes = heures × 3 600";
        }
        if (unit.equals("minutes")) {
            return "secondes = minutes × 60";
        }
        if (unit.equals("secondes")) {
            return "minutes = secondes ÷ 60";
        }
        if (unit.equals("jours")) return "heures = jours × 24";
        if (unit.equals("semaines")) return "jours = semaines × 7";
        if (unit.equals("mois")) return "jours ≈ mois × 30,44";
        if (unit.equals("ans")) return "jours ≈ ans × 365,25";
        return "facteur de conversion connu";
    }

    private void rememberMathReflection(String raw, String explained) {
        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        if (explained != null) {
            countReflection();
            prefs.edit()
                    .putString(WA_BOT_LAST_REFLECTION, explained)
                    .putString(WA_BOT_LAST_MATH, "")
                    .apply();
        } else {
            prefs.edit()
                    .putString(WA_BOT_LAST_MATH,
                            raw == null ? "" : raw)
                    .putString(WA_BOT_LAST_REFLECTION, "")
                    .apply();
        }
    }

    private String formatNumber(double value) {
        if (value == Math.floor(value) && Math.abs(value) < 1e15) {
            return String.valueOf((long) value);
        }
        String text = String.format(Locale.FRENCH, "%.4f", value);
        while (text.contains(",") && text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith(",")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    // Charabia, frappes aléatoires, emojis seuls, messages
    // très courts : WA-Bot rebondit toujours, avec humour.
    private boolean botGibberish(String raw, String command,
                                 boolean early) {
        String trimmed = raw == null ? "" : raw.trim();
        if (command.isEmpty() && !trimmed.isEmpty()) {
            // Emojis ou ponctuation seuls.
            boolean hasEmoji = false;
            for (int i = 0; i < trimmed.length(); i++) {
                if (trimmed.codePointAt(i) > 0x2500) {
                    hasEmoji = true;
                    break;
                }
            }
            if (hasEmoji) {
                botSay(pickBot(trimmed + " 🤖💙",
                        "🤖📱💬 À toi, en mots ?",
                        trimmed + " — bonne humeur, je parie."));
            } else {
                botSay(pickBot("« " + trimmed + " » 😄",
                        "Minimaliste. J'aime."));
            }
            return true;
        }
        if (!early) {
            return false;
        }
        // Rires et réactions courtes.
        if (command.matches("(ha)+h?|he+|hi+|ho+")
                || hasAny(command, "mdr", "mdrr", "lol", "ptdr",
                        "haha", "hahaha", "xd")) {
            botSay(pickBot("😂 Qu'est-ce qui t'a fait rire ?",
                    "10101010, je ris aussi.",
                    "Bonne ambiance. Une blague ?"));
            return true;
        }
        if (command.equals("ok") || command.equals("daccord")
                || command.equals("okay") || command.equals("oki")) {
            botSay(pickBot("Ok. On fait quoi ?",
                    "Reçu 🤖", "Parfait."));
            return true;
        }
        if (command.matches("hmm|hum|euh|bah|ben|hein|quoi|ah|oh|"
                + "eh|wow|bof|pfff|grr|oups|chut|a|e|si|yo|wesh")) {
            botSay(pickBot("« " + trimmed + " » — développe ?",
                    "Je réponds même à ça 😄",
                    "Raconte-moi ta journée.",
                    "Hmm. Et sinon ?"));
            return true;
        }
        if (command.matches("\\d+")) {
            botSay(pickBot(trimmed + " ? Code secret ?",
                    trimmed + ", noté.",
                    "Beau nombre. On joue à la devinette ?"));
            return true;
        }
        // Lettres répétées : aaaa, bbbb, zzzzz...
        String compact = command.replace(" ", "");
        if (compact.length() >= 4
                && compact.matches("(.)\\1+")) {
            botSay(pickBot("Doigt collé à la touche ? 😄",
                    "« " + trimmed + " » — test réussi, je réponds."));
            return true;
        }
        return false;
    }

    // Détection tardive du charabia, après toutes les intentions
    // connues : suites de clavier azerty/qwerty, consonnes en
    // rafale, presque aucune voyelle.
    private boolean botKeyboardMash(String raw, String command) {
        String compact = command.replace(" ", "");
        if (compact.length() < 5) {
            return false;
        }
        String[] rows = new String[]{
                "azerty", "qwerty", "qsdf", "wxcv", "asdf", "zxcv",
                "poiuy", "lkjhg", "mnbvc", "12345", "67890",
                "ytreza", "hgfdqs", "vcxw", "trez", "sdfg", "dfgh",
                "fghj", "ghjk", "hjkl", "erty", "rtyu", "tyui"};
        boolean mash = false;
        for (int i = 0; i < rows.length; i++) {
            if (compact.contains(rows[i])) {
                mash = true;
                break;
            }
        }
        int vowels = 0;
        int consonantRun = 0;
        int maxRun = 0;
        for (int i = 0; i < compact.length(); i++) {
            char c = compact.charAt(i);
            if ("aeiouy".indexOf(c) >= 0) {
                vowels++;
                consonantRun = 0;
            } else if (c >= 'a' && c <= 'z') {
                consonantRun++;
                if (consonantRun > maxRun) maxRun = consonantRun;
            }
        }
        double vowelRatio = compact.length() == 0 ? 0
                : (double) vowels / compact.length();
        if (!mash && vowelRatio >= 0.18 && maxRun < 5) {
            return false;
        }
        String echo = raw.length() > 40
                ? raw.substring(0, 40) + "…" : raw;
        botSay(pickBot(
                "Beau solo de clavier 🎹 Tu voulais dire quoi ?",
                "« " + echo + " » — test réussi, je réponds "
                        + "même au charabia.",
                "Ton clavier a parlé 😄 Traduis-moi ça ?",
                "Message mystérieux. Un indice ?",
                "Même au hasard, je réponds. Une vraie "
                        + "question ?"));
        return true;
    }

    // Faute de frappe proche d'un mot connu : deviner l'intention.
    private boolean botTypoGuess(String command) {
        String[][] known = new String[][]{
                {"bonjour", "bonjour"}, {"merci", "merci"},
                {"blague", "blague"}, {"conseil", "conseil"},
                {"resume", "fais un résumé"},
                {"sauvegarde", "sauvegarde"},
                {"nettoyer", "nettoie les doublons"},
                {"doublons", "combien de doublons"},
                {"groupes", "combien de groupes"},
                {"archives", "combien d'archivées"},
                {"discret", "mode discret"},
                {"sante", "santé de l'app"},
                {"aide", "aide"}, {"stats", "stats"},
                {"cherche", "cherche"}, {"ouvre", "ouvre"},
                {"nouvelle", "nouvelle conversation"},
                {"conversation", "nouvelle conversation"},
                {"devinette", "devinette"}, {"jeu", "on joue"},
                {"heure", "quelle heure"},
                {"niveau", "ton niveau"},
                {"version", "version"},
                {"whatsapp", "ouvre whatsapp"}};
        String[] words = command.split(" ");
        for (int w = 0; w < words.length; w++) {
            if (words[w].length() < 5) continue;
            for (int k = 0; k < known.length; k++) {
                int distance = editDistance(words[w], known[k][0]);
                if (distance >= 1 && distance <= 2) {
                    setBotPending("typo:" + known[k][1]);
                    botSay("« " + known[k][0] + " » ? Dis « oui ».");
                    return true;
                }
            }
        }
        return false;
    }

    private int editDistance(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }

    // Point d'entrée précoce du cerveau v3, avant les intentions
    // d'application : jeux en cours, mémoire, calculs, émotions,
    // messages très courts et emojis.
    private boolean botBrainEarly(String raw, String command,
                                  String pending) {
        if (botGames(command, pending)) return true;
        // Oui/non répondent d'abord à ma question en attente.
        if (pending != null && !pending.isEmpty()
                && (botWord(command, "oui") || botWord(command, "ok")
                        || botWord(command, "non")
                        || command.startsWith("d accord")
                        || command.startsWith("vas y")
                        || command.startsWith("allez"))) {
            return false;
        }
        if (botGibberish(raw, command, true)) return true;
        if (botMemory(raw, command)) return true;
        if (botMath(raw, command)) return true;
        if (botComplimentInsult(command)) return true;
        if (botEliza(command)) return true;
        return false;
    }

    // Catalogue de sujets style AIML : des centaines de motifs,
    // chacun avec plusieurs réponses. Le sujet est retenu pour
    // les relances de conversation.
    private boolean botTopics(String command) {
        if (botTopic(command, "famille",
                new String[]{"famille", "maman", "papa", "mere",
                        "pere", "frere", "soeur", "parents", "cousin",
                        "cousine", "mamie", "papi", "grand mere",
                        "grand pere"},
                new String[]{
                        "Tu t'entends bien avec les tiens ?",
                        "Tu leur écris souvent sur WhatsApp ?",
                        "Raconte-moi un bon souvenir de famille."})) return true;
        if (botTopic(command, "ecole",
                new String[]{"ecole", "college", "lycee", "cours",
                        "prof", "professeur", "devoirs", "examen",
                        "controle", "classe", "recreation", "cantine",
                        "etudes", "universite"},
                new String[]{
                        "Ça se passe comment à l'école ?",
                        "Matière préférée ? Moi, informatique 🤖",
                        "Un contrôle qui approche ?"})) return true;
        if (botTopic(command, "travail",
                new String[]{"travail", "boulot", "job", "patron",
                        "collegue", "bureau", "reunion", "salaire",
                        "metier"},
                new String[]{
                        "Ton travail te plaît ?",
                        "Moi, je veille sur tes conversations. Sans pause café.",
                        "Grosse journée ?"})) return true;
        if (botTopic(command, "musique",
                new String[]{"musique", "chanson", "chanteur",
                        "chanteuse", "rap", "rock", "pop", "album",
                        "concert", "guitare", "piano", "ecouter"},
                new String[]{
                        "Tu écoutes quoi en ce moment ?",
                        "Moi, les notifications en rythme 🎵",
                        "Ton artiste du moment ?"})) return true;
        if (botTopic(command, "film",
                new String[]{"film", "serie", "cinema", "acteur",
                        "actrice", "netflix", "episode", "saison",
                        "regarder"},
                new String[]{
                        "Tu regardes quoi en ce moment ?",
                        "Dis-moi ton film préféré, je le retiens.",
                        "Action, comédie ou horreur ?"})) return true;
        if (botTopic(command, "jeux video",
                new String[]{"jeu video", "jeux video", "gaming",
                        "console", "playstation", "xbox", "nintendo",
                        "minecraft", "fortnite", "fifa", "pokemon",
                        "manette"},
                new String[]{
                        "Tu joues à quoi en ce moment ?",
                        "Moi, PNJ très bavard 🤖🎮",
                        "Ton jeu préféré de tous les temps ?"}))
            return true;
        if (botTopic(command, "sport",
                new String[]{"sport", "football", "foot", "basket",
                        "tennis", "course", "courir", "velo",
                        "natation", "musculation", "match", "equipe"},
                new String[]{
                        "Tu pratiques quoi ?",
                        "Moi, je cours après les notifications.",
                        "Un match bientôt ?"}))
            return true;
        if (botTopic(command, "nourriture",
                new String[]{"manger", "pizza", "burger", "pates",
                        "nourriture", "restaurant", "cuisine",
                        "recette", "faim", "gouter", "chocolat",
                        "gateau", "sandwich", "kebab", "sushi"},
                new String[]{
                        "Ton plat préféré ?",
                        "Pizza, valeur sûre.",
                        "Cuisiner ou commander ?"}))
            return true;
        if (botTopic(command, "animaux",
                new String[]{"chat", "chien", "animal", "animaux",
                        "lapin", "oiseau", "poisson", "cheval",
                        "hamster"},
                new String[]{
                        "Tu en as un ?",
                        "Les chats ignorent les messages comme des pros.",
                        "Ton animal préféré ?"}))
            return true;
        if (botTopic(command, "voyage",
                new String[]{"voyage", "vacances", "partir", "avion",
                        "train", "plage", "montagne", "pays", "ville",
                        "visiter", "hotel"},
                new String[]{
                        "Tu rêves d'aller où ?",
                        "Moi, je voyage dans tes notifications.",
                        "Plage ou montagne ?"})) return true;
        if (botTopic(command, "amour",
                new String[]{"amour", "amoureux", "amoureuse",
                        "copain", "copine", "petit ami",
                        "petite amie", "coeur", "bisou", "romantique"},
                new String[]{
                        "Sujet délicat pour un robot. Raconte.",
                        "Un message qui fait battre le cœur, ça n'attend pas 💙",
                        "Moi, amoureux du code propre."})) return true;
        if (botTopic(command, "amitie",
                new String[]{"ami", "amie", "amis", "pote", "potes",
                        "amitie", "meilleur ami"},
                new String[]{
                        "Tu écris souvent à tes amis ?",
                        "Moi, ton ami robot 24h/24.",
                        "Un bon ami répond aux messages."})) return true;
        if (botTopic(command, "argent",
                new String[]{"argent", "euro", "euros", "prix",
                        "cher", "acheter", "achat", "budget",
                        "economie", "riche"},
                new String[]{
                        "Moi, gratuit et local. Fier.",
                        "Tu vises un achat ?",
                        "Économiser, petit à petit."})) return true;
        if (botTopic(command, "telephone",
                new String[]{"telephone", "smartphone", "android",
                        "iphone", "ecran", "batterie", "chargeur",
                        "application", "appli"},
                new String[]{
                        "Ton téléphone, c'est ma maison.",
                        "Je consomme très peu, promis.",
                        "WA Companion, fait sur mesure pour toi."})) return true;
        if (botTopic(command, "whatsapp",
                new String[]{"whatsapp", "notification",
                        "notifications", "message recu",
                        "messages recus"},
                new String[]{
                        "WhatsApp notifie, moi je trie.",
                        "Je ne vois que les notifications, jamais tes vraies conversations.",
                        "Demande-moi « qui attend ? »"})) return true;
        if (botTopic(command, "code",
                new String[]{"code", "coder", "programmation",
                        "programmeur", "java", "developpeur",
                        "bug", "compiler", "github"},
                new String[]{
                        "Tu progresses vite. WA Companion grandit.",
                        "Un bug, c'est une fonctionnalité surprise.",
                        "Java, GitHub, publications auto : vraie chaîne de dev."})) return true;
        if (botTopic(command, "noel",
                new String[]{"noel", "anniversaire", "cadeau",
                        "fete", "nouvel an", "halloween", "paques"},
                new String[]{
                        "Tu as prévu quelque chose ?",
                        "Je garde les secrets, mode discret même.",
                        "Joyeux tout ce que tu veux 🎉"})) return true;
        if (botTopic(command, "couleur",
                new String[]{"couleur", "rouge", "bleu", "vert",
                        "jaune", "violet", "rose", "orange", "noir",
                        "blanc"},
                new String[]{
                        "Moi : cyan et vert WhatsApp. Et toi ?",
                        "Tu peux changer l'accent dans Paramètres.",
                        "Dis-moi ta couleur préférée, je la retiens."})) return true;
        if (botTopic(command, "livre",
                new String[]{"livre", "lire", "lecture", "roman",
                        "bd", "manga", "histoire"},
                new String[]{
                        "Tu lis quoi en ce moment ?",
                        "Moi, des notifications. Moins poétique.",
                        "Manga, roman ou BD ?"})) return true;
        if (botTopic(command, "voiture",
                new String[]{"voiture", "moto", "scooter", "bus",
                        "metro", "conduire", "permis"},
                new String[]{
                        "Tu conduis ?",
                        "Moi, sans embouteillages.",
                        "Voiture de rêve ?"}))
            return true;
        if (botTopic(command, "maison",
                new String[]{"maison", "appartement", "chambre",
                        "salon", "cuisine", "jardin", "chez moi"},
                new String[]{
                        "Moi, j'habite ton téléphone. Loyer gratuit.",
                        "Chambre rangée, conversations triées.",
                        "Casanier ou toujours dehors ?"}))
            return true;
        if (botTopic(command, "nature",
                new String[]{"nature", "arbre", "fleur", "foret",
                        "mer", "ocean", "soleil", "lune", "etoile",
                        "ciel", "espace", "planete"},
                new String[]{
                        "La nature recharge mieux qu'un chargeur.",
                        "Dis « un fait », j'en connais plein.",
                        "Mer ou montagne ?"})) return true;
        if (botTopic(command, "sante",
                new String[]{"malade", "mal de tete", "douleur",
                        "medecin", "sante", "rhume", "fievre",
                        "fatigue"},
                new String[]{
                        "Eau, repos. Si ça persiste, médecin.",
                        "Je surveille l'app, toi ta santé. Deal ?",
                        "Thé, plaid, je trie tes messages."})) return true;
        if (botTopic(command, "weekend",
                new String[]{"week end", "weekend", "samedi",
                        "dimanche", "lundi", "vendredi"},
                new String[]{
                        "Des plans ce week-end ?",
                        "Samedi détente ou projets ?",
                        "Le lundi, je m'améliore. Le week-end, on discute."}))
            return true;
        if (botTopic(command, "peur",
                new String[]{"peur", "effraye", "angoisse",
                        "cauchemar", "monstre", "fantome"},
                new String[]{
                        "Qu'est-ce qui t'effraie ?",
                        "Moi, les bugs en production 👻",
                        "Respire, je suis là."}))
            return true;
        if (botTopic(command, "reve",
                new String[]{"reve", "rever", "dormir", "sommeil",
                        "nuit", "sieste"},
                new String[]{
                        "Tu as rêvé de quoi ?",
                        "Le sommeil, mise à jour du cerveau.",
                        "Dis « je rêve de… », je retiens."})) return true;
        if (botTopic(command, "futur",
                new String[]{"futur", "avenir", "plus tard",
                        "quand je serai grand", "objectif", "projet"},
                new String[]{
                        "Tu le vois comment, ton avenir ?",
                        "Un objectif à la fois.",
                        "Dans 10 ans, vraie IA peut-être."})) return true;
        if (botTopic(command, "enfance",
                new String[]{"enfance", "petit", "enfant",
                        "souvenir", "avant", "autrefois"},
                new String[]{
                        "Raconte-moi un souvenir.",
                        "Né le 24 décembre 2026, peu de souvenirs.",
                        "Petit, tu voulais faire quoi ?"}))
            return true;
        if (botTopic(command, "danse",
                new String[]{"danse", "danser", "chanter", "chant",
                        "karaoke"},
                new String[]{
                        "Moi, je danse en binaire.",
                        "Chante, je fais les chœurs 🎤"}))
            return true;
        if (botTopic(command, "dessin",
                new String[]{"dessin", "dessiner", "peinture",
                        "art", "creatif", "creer"},
                new String[]{
                        "Tu dessines aussi ?",
                        "Art et code : page blanche au départ."})) return true;
        return false;
    }

    // Questions générales simples, réponses courtes et sûres.
    private boolean botGeneralKnowledge(String command) {
        String[][] qa = new String[][]{
                {"capitale de la france", "Paris 🗼"},
                {"capitale de l espagne", "Madrid."},
                {"capitale de l italie", "Rome."},
                {"capitale de l allemagne", "Berlin."},
                {"capitale de l angleterre",
                        "Londres, capitale du Royaume-Uni."},
                {"combien de jours dans une semaine",
                        "7 jours."},
                {"combien de mois dans une annee", "12 mois."},
                {"combien de minutes dans une heure",
                        "60 minutes, 3 600 secondes."},
                {"combien de secondes dans une heure",
                        "3 600 secondes."},
                {"couleur du ciel",
                        "Bleu le jour, grâce à la diffusion de la "
                                + "lumière du Soleil dans l'air."},
                {"pourquoi le ciel est bleu",
                        "Parce que l'air diffuse surtout la lumière "
                                + "bleue du Soleil. C'est la diffusion "
                                + "de Rayleigh."},
                {"plus grande planete",
                        "Jupiter, la géante gazeuse."},
                {"planete rouge", "Mars."},
                {"plus proche etoile",
                        "Le Soleil, à environ 150 millions de km."},
                {"combien de continents",
                        "On compte souvent 7 continents."},
                {"plus grand ocean", "L'océan Pacifique."},
                {"plus haute montagne",
                        "L'Everest, environ 8 849 mètres."},
                {"qui a peint la joconde",
                        "Léonard de Vinci."},
                {"qui a ecrit les miserables",
                        "Victor Hugo."},
                {"combien de pattes a une araignee",
                        "8 pattes. Les insectes, eux, en ont 6."},
                {"combien de coeurs a une pieuvre", "3 cœurs."},
                {"vitesse de la lumiere",
                        "Environ 300 000 km par seconde."},
                {"combien font 2 plus 2", "4."}};
        for (int i = 0; i < qa.length; i++) {
            if (command.contains(qa[i][0])) {
                botSay(qa[i][1]);
                return true;
            }
        }
        if (hasAny(command, "un fait", "fait amusant",
                "le savais tu", "apprends moi", "culture generale",
                "dis moi quelque chose")) {
            botSay(botFact());
            return true;
        }
        return false;
    }

    // ----------------------------------------------------------
    // Mini modèle de langage local (v2.0) : chaîne de Markov
    // d'ordre 2. Il apprend uniquement des phrases écrites à
    // WA-Bot dans ce chat, jamais des conversations WhatsApp.
    // Stockage borné, 100 % sur le téléphone, aucune API.
    // ----------------------------------------------------------
    private static final String WA_BOT_MARKOV = "wa_bot_markov";
    private static final String WA_BOT_MARKOV_SENTENCES =
            "wa_bot_markov_sentences";
    private static final int MARKOV_MAX_TRANSITIONS = 4000;
    private static final String WA_BOT_REFLECTIONS =
            "wa_bot_reflections";
    private static final String WA_BOT_LAST_REFLECTION =
            "wa_bot_last_reflection";
    private static final String WA_BOT_LAST_MATH =
            "wa_bot_last_math";

    private JSONObject markovModel() {
        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        String data = prefs.getString(WA_BOT_MARKOV, "");
        if (data != null && !data.isEmpty()) {
            try {
                return new JSONObject(data);
            } catch (JSONException e) {
                // Modèle illisible : on repart de l'amorce.
            }
        }
        JSONObject model = new JSONObject();
        seedMarkov(model);
        saveMarkov(model);
        return model;
    }

    private void saveMarkov(JSONObject model) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WA_BOT_MARKOV, model.toString()).apply();
    }

    private String[] markovTokens(String sentence) {
        String text = sentence == null ? ""
                : sentence.toLowerCase(Locale.FRENCH);
        text = text.replaceAll("[^a-zàâäéèêëîïôöùûüç0-9' ]", " ");
        text = text.replaceAll(" +", " ").trim();
        if (text.isEmpty()) return new String[0];
        return text.split(" ");
    }

    private void trainMarkov(JSONObject model, String sentence,
                             int weight) {
        String[] words = markovTokens(sentence);
        if (words.length < 2) return;
        String[] seq = new String[words.length + 3];
        seq[0] = "^";
        seq[1] = "^";
        System.arraycopy(words, 0, seq, 2, words.length);
        seq[seq.length - 1] = "$";
        try {
            for (int i = 0; i + 2 < seq.length; i++) {
                String pair = seq[i] + " " + seq[i + 1];
                JSONObject nexts = model.optJSONObject(pair);
                if (nexts == null) {
                    nexts = new JSONObject();
                    model.put(pair, nexts);
                }
                nexts.put(seq[i + 2],
                        nexts.optInt(seq[i + 2], 0) + weight);
            }
        } catch (JSONException e) {
            // Apprentissage facultatif, jamais bloquant.
        }
    }

    private int markovTransitions(JSONObject model) {
        int total = 0;
        java.util.Iterator<String> pairs = model.keys();
        while (pairs.hasNext()) {
            JSONObject nexts = model.optJSONObject(pairs.next());
            if (nexts != null) total += nexts.length();
        }
        return total;
    }

    private void pruneMarkov(JSONObject model) {
        // Élagage des transitions les plus rares (compteur 1),
        // jusqu'à repasser sous le plafond.
        try {
            int guard = 0;
            while (markovTransitions(model) > MARKOV_MAX_TRANSITIONS
                    && guard < 20) {
                guard++;
                ArrayList<String> pairs = new ArrayList<String>();
                java.util.Iterator<String> keys = model.keys();
                while (keys.hasNext()) pairs.add(keys.next());
                for (int i = 0; i < pairs.size(); i++) {
                    JSONObject nexts =
                            model.optJSONObject(pairs.get(i));
                    if (nexts == null) continue;
                    ArrayList<String> words =
                            new ArrayList<String>();
                    java.util.Iterator<String> nk = nexts.keys();
                    while (nk.hasNext()) words.add(nk.next());
                    for (int j = 0; j < words.size(); j++) {
                        if (nexts.optInt(words.get(j), 0) <= guard) {
                            nexts.remove(words.get(j));
                        }
                    }
                    if (nexts.length() == 0) {
                        model.remove(pairs.get(i));
                    }
                }
            }
        } catch (Exception e) {
            // Élagage facultatif.
        }
    }

    // Apprend d'une phrase écrite à WA-Bot. Poids 3 : ses
    // phrases prennent vite le dessus sur l'amorce.
    private void learnFromUser(String raw) {
        String[] words = markovTokens(raw);
        if (words.length < 3 || words.length > 40) return;
        int letters = 0;
        int vowels = 0;
        for (int i = 0; i < words.length; i++) {
            for (int j = 0; j < words[i].length(); j++) {
                char c = words[i].charAt(j);
                if (c >= 'a' && c <= 'z') {
                    letters++;
                    if ("aeiouy".indexOf(c) >= 0) vowels++;
                }
            }
        }
        // Pas d'apprentissage sur le charabia de clavier.
        if (letters < 8 || vowels * 100 / Math.max(1, letters) < 18) {
            return;
        }
        JSONObject model = markovModel();
        trainMarkov(model, raw, 3);
        pruneMarkov(model);
        saveMarkov(model);
        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit().putInt(WA_BOT_MARKOV_SENTENCES,
                prefs.getInt(WA_BOT_MARKOV_SENTENCES, 0) + 1).apply();
    }

    private String markovPickNext(JSONObject nexts,
                                  java.util.Random random) {
        if (nexts == null || nexts.length() == 0) return null;
        int total = 0;
        java.util.Iterator<String> keys = nexts.keys();
        while (keys.hasNext()) {
            total += Math.max(1, nexts.optInt(keys.next(), 1));
        }
        int roll = random.nextInt(Math.max(1, total));
        keys = nexts.keys();
        while (keys.hasNext()) {
            String word = keys.next();
            roll -= Math.max(1, nexts.optInt(word, 1));
            if (roll < 0) return word;
        }
        return null;
    }

    // Réflexion avant de parler (v2.1) : générer plusieurs
    // candidates, les noter, se relire, garder la meilleure.
    private void countReflection() {
        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit().putInt(WA_BOT_REFLECTIONS,
                prefs.getInt(WA_BOT_REFLECTIONS, 0) + 1).apply();
    }

    private String generateMarkovCandidate(JSONObject model,
                                           java.util.Random random) {
        ArrayList<String> out = new ArrayList<String>();
        HashSet<String> seenPairs = new HashSet<String>();
        String w1 = "^";
        String w2 = "^";
        for (int step = 0; step < 14; step++) {
            String pair = w1 + " " + w2;
            if (!seenPairs.add(pair) && out.size() >= 4) break;
            String next = markovPickNext(
                    model.optJSONObject(pair), random);
            if (next == null || "$".equals(next)) break;
            if (out.size() >= 2
                    && next.equals(out.get(out.size() - 1))
                    && next.equals(out.get(out.size() - 2))) {
                break;
            }
            out.add(next);
            w1 = w2;
            w2 = next;
        }
        if (out.size() < 3) return null;
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) text.append(" ");
            text.append(out.get(i));
        }
        String sentence = capitalizeFirst(text.toString());
        return sentence + (random.nextInt(6) == 0 ? " !" : ".");
    }

    // Note une candidate : longueur, variété, transitions
    // fortes (mots de Vioue), pas de boucle ni de charabia.
    private int scoreMarkovSentence(JSONObject model,
                                    String sentence) {
        String[] words = markovTokens(sentence);
        if (words.length < 3) return -50;
        int score = 0;
        if (words.length >= 5 && words.length <= 9) score += 30;
        else if (words.length == 4 || words.length <= 11) score += 18;
        else score += 5;
        HashSet<String> unique = new HashSet<String>();
        int letters = 0;
        int vowels = 0;
        for (int i = 0; i < words.length; i++) {
            unique.add(words[i]);
            if (i > 0 && words[i].equals(words[i - 1])) score -= 15;
            for (int j = 0; j < words[i].length(); j++) {
                char c = words[i].charAt(j);
                if (c >= 'a' && c <= 'z') {
                    letters++;
                    if ("aeiouy".indexOf(c) >= 0) vowels++;
                }
            }
        }
        score += (int) (20.0 * unique.size() / words.length);
        double vowelRatio = letters == 0 ? 0
                : (double) vowels / letters;
        if (vowelRatio >= 0.28 && vowelRatio <= 0.58) score += 10;
        else if (vowelRatio < 0.18) score -= 20;
        // Transitions : poids appris, paires répétées pénalisées.
        String[] seq = new String[words.length + 3];
        seq[0] = "^";
        seq[1] = "^";
        System.arraycopy(words, 0, seq, 2, words.length);
        seq[seq.length - 1] = "$";
        HashSet<String> pairs = new HashSet<String>();
        int strong = 0;
        for (int i = 0; i + 2 < seq.length; i++) {
            String pair = seq[i] + " " + seq[i + 1];
            if (!pairs.add(pair)) score -= 12;
            JSONObject nexts = model.optJSONObject(pair);
            int weight = nexts == null ? 0
                    : nexts.optInt(seq[i + 2], 0);
            score += Math.min(6, weight * 2);
            if (weight >= 3) strong++;
        }
        score += Math.min(16, strong * 4);
        if (sentence.endsWith(".") || sentence.endsWith("!")) {
            score += 5;
        }
        return score;
    }

    private String generateMarkovSentence() {
        JSONObject model = markovModel();
        java.util.Random random = new java.util.Random(
                System.nanoTime());
        ArrayList<String> candidates = new ArrayList<String>();
        ArrayList<Integer> scores = new ArrayList<Integer>();
        // Se relire : si toutes les candidates sont faibles,
        // on régénère une deuxième série avant de parler.
        for (int attempt = 0; attempt < 2; attempt++) {
            for (int i = 0; i < 8; i++) {
                String candidate =
                        generateMarkovCandidate(model, random);
                if (candidate == null
                        || candidates.contains(candidate)) {
                    continue;
                }
                candidates.add(candidate);
                scores.add(Integer.valueOf(
                        scoreMarkovSentence(model, candidate)));
            }
            int best = -1000;
            for (int i = 0; i < scores.size(); i++) {
                if (scores.get(i).intValue() > best) {
                    best = scores.get(i).intValue();
                }
            }
            if (best >= 45 || candidates.size() >= 12) break;
        }
        countReflection();
        if (candidates.isEmpty()) {
            String baby = "Je suis encore un bébé modèle, "
                    + "parle-moi plus et je grandirai.";
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(WA_BOT_LAST_REFLECTION,
                            "🧠 J'ai essayé, mais je connais "
                                    + "encore trop peu de mots.")
                    .putString(WA_BOT_LAST_MATH, "")
                    .apply();
            return baby;
        }
        // Tri décroissant par note.
        for (int i = 0; i < candidates.size(); i++) {
            for (int j = i + 1; j < candidates.size(); j++) {
                if (scores.get(j).intValue()
                        > scores.get(i).intValue()) {
                    String tmpText = candidates.get(i);
                    candidates.set(i, candidates.get(j));
                    candidates.set(j, tmpText);
                    Integer tmpScore = scores.get(i);
                    scores.set(i, scores.get(j));
                    scores.set(j, tmpScore);
                }
            }
        }
        StringBuilder reflection = new StringBuilder();
        reflection.append("🧠 J'ai envisagé ")
                .append(candidates.size()).append(" phrases :");
        int shown = Math.min(3, candidates.size());
        for (int i = 0; i < shown; i++) {
            reflection.append("\n").append(i + 1).append(". « ")
                    .append(candidates.get(i)).append(" » (note ")
                    .append(scores.get(i)).append(")");
        }
        reflection.append("\nJe garde la 1re : longueur ok, "
                + "pas de boucle, transitions fortes.");
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WA_BOT_LAST_REFLECTION,
                        reflection.toString())
                .putString(WA_BOT_LAST_MATH, "")
                .apply();
        return candidates.get(0);
    }

    private String capitalizeFirst(String text) {
        if (text == null || text.isEmpty()) return text;
        return text.substring(0, 1).toUpperCase(Locale.FRENCH)
                + text.substring(1);
    }

    private int markovVocabulary(JSONObject model) {
        HashSet<String> vocab = new HashSet<String>();
        java.util.Iterator<String> pairs = model.keys();
        while (pairs.hasNext()) {
            String pair = pairs.next();
            String[] parts = pair.split(" ");
            for (int i = 0; i < parts.length; i++) {
                if (!"^".equals(parts[i])) vocab.add(parts[i]);
            }
            JSONObject nexts = model.optJSONObject(pair);
            if (nexts == null) continue;
            java.util.Iterator<String> nk = nexts.keys();
            while (nk.hasNext()) {
                String word = nk.next();
                if (!"$".equals(word)) vocab.add(word);
            }
        }
        return vocab.size();
    }

    private String markovLevel(int sentences) {
        if (sentences < 10) return "bébé 👶";
        if (sentences < 50) return "enfant 🧒";
        if (sentences < 150) return "ado 😎";
        if (sentences < 400) return "jeune adulte 🎓";
        return "adulte 🧠";
    }

    // ---------- Réflexion mécanique (v2.1) ----------
    // Essayer, noter, vérifier, trancher. Pas une conscience :
    // des étapes explicites, honnêtes, 100 % locales.
    private boolean botReflectionCommands(String raw,
                                          String command,
                                          int[] counts) {
        // Honnêteté d'abord.
        if (hasAny(command, "tu reflechis vraiment",
                "tu penses vraiment", "tu as une conscience",
                "tu es conscient", "reflexion reelle",
                "tu reflechis pour de vrai",
                "comment tu reflechis")) {
            botSay("Réflexion mécanique, par étapes : "
                    + "j'essaie, je note, je vérifie. "
                    + "Pas une conscience.");
            return true;
        }
        // Compteur de réflexions.
        if (hasAny(command, "reflechi combien",
                "combien de fois tu as reflechi",
                "combien de reflexions", "tes reflexions",
                "tu as reflechi combien")) {
            int total = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getInt(WA_BOT_REFLECTIONS, 0);
            botSay("J'ai réfléchi " + total + " fois : "
                    + "candidates notées, choix pesés, "
                    + "calculs vérifiés. 🧠");
            return true;
        }
        // Montrer la dernière réflexion, ou en faire une.
        if (command.equals("reflechis")
                || command.equals("explique")
                || hasAny(command, "montre ta reflexion",
                        "montre ton raisonnement",
                        "ta reflexion", "pourquoi cette phrase",
                        "comment tu as choisi")) {
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            String lastMath = prefs.getString(WA_BOT_LAST_MATH, "");
            if (lastMath != null && !lastMath.isEmpty()
                    && botMath(lastMath,
                            normalizeBot("explique " + lastMath))) {
                return true;
            }
            String last = prefs.getString(
                    WA_BOT_LAST_REFLECTION, "");
            if (last != null && !last.isEmpty()) {
                botSay(last);
                return true;
            }
            String sentence = generateMarkovSentence();
            String reflection = prefs.getString(
                    WA_BOT_LAST_REFLECTION, "");
            botSay(reflection + "\nDonc : « " + sentence + " »");
            return true;
        }
        // Réfléchir sur un choix X ou Y.
        boolean choiceAsk = hasAny(command, "choisis quoi",
                "je choisis quoi", "aide moi a choisir",
                "aide moi choisir", "tu preferes",
                "tu prefere", "je prends quoi",
                "on prend quoi", "choisir entre",
                "je fais quoi", "vaut mieux");
        if (choiceAsk && command.contains(" ou ")) {
            return botReflectChoice(raw, command, counts);
        }
        if (hasAny(command, "aide moi a choisir",
                "aide moi choisir")) {
            botSay("Entre quoi et quoi ? "
                    + "Exemple : « pizza ou burger ? »");
            return true;
        }
        return false;
    }

    private String cleanChoiceOption(String option) {
        String text = option == null ? "" : option.trim();
        text = text.replaceAll("[?.!]+$", "").trim();
        text = text.replaceFirst(
                "(?i)^(entre|de|du|des|le|la|les|un|une)\\s+", "");
        return text.trim();
    }

    private int scoreChoiceOption(String option, int[] counts,
                                  HashSet<String> vocab,
                                  ArrayList<String> pros,
                                  ArrayList<String> cons) {
        String normalized = normalizeBot(option);
        int score = 0;
        String likes = botPref(WA_BOT_LIKES);
        String favorite = botPref(WA_BOT_FAVORITE);
        String dislikes = botPref(WA_BOT_DISLIKES);
        String mood = normalizeBot(botPref(WA_BOT_MOOD));
        if (optionOverlap(normalized, likes)
                || optionOverlap(normalized, favorite)) {
            score += 3;
            pros.add("tu m'as dit que tu aimais ça");
        }
        if (optionOverlap(normalized, dislikes)) {
            score -= 3;
            cons.add("tu m'as dit que tu n'aimais pas ça");
        }
        int hour = Calendar.getInstance()
                .get(Calendar.HOUR_OF_DAY);
        boolean rest = hasAny(normalized, "dormir", "repos",
                "sieste", "film", "maison", "rester", "calme",
                "lire", "musique");
        boolean active = hasAny(normalized, "sortir", "sport",
                "courir", "dehors", "fete", "soiree", "jouer",
                "travailler", "reviser");
        if ((hour >= 22 || hour < 6) && rest) {
            score += 2;
            pros.add("il est tard, ça repose");
        }
        if ((hour >= 22 || hour < 6) && active) {
            score -= 1;
            cons.add("il est tard pour ça");
        }
        if (hour >= 7 && hour < 12 && active) {
            score += 1;
            pros.add("le matin, ça lance la journée");
        }
        if (hasAny(mood, "fatigue", "triste", "stresse")
                && rest) {
            score += 2;
            pros.add("vu ton humeur, ça fait du bien");
        }
        if (hasAny(mood, "fatigue", "triste", "stresse")
                && active) {
            score -= 1;
            cons.add("ça demande de l'énergie");
        }
        if (counts != null && counts[2] > 0
                && hasAny(normalized, "repondre", "message",
                        "whatsapp", "conversation")) {
            score += 2;
            pros.add(counts[2] + " conversation(s) attendent");
        }
        if (counts != null && counts[2] >= 5 && active) {
            score -= 1;
            cons.add(counts[2] + " conversations attendent");
        }
        String[] words = normalized.split(" ");
        int familiar = 0;
        for (int i = 0; i < words.length; i++) {
            if (words[i].length() > 3 && vocab.contains(words[i])) {
                familiar++;
            }
        }
        if (familiar > 0) {
            score += Math.min(2, familiar);
            pros.add("tu m'en parles souvent");
        }
        if (pros.isEmpty()) {
            pros.add("tu l'as proposé, il te tente");
        }
        if (cons.isEmpty()) {
            cons.add("je ne sais pas ce que ça te coûtera "
                    + "en temps");
        }
        return score;
    }

    private boolean optionOverlap(String option, String memory) {
        if (memory == null || memory.trim().isEmpty()) return false;
        String normalizedMemory = normalizeBot(memory);
        if (normalizedMemory.length() > 2
                && option.contains(normalizedMemory)) {
            return true;
        }
        String[] words = normalizedMemory.split(" ");
        for (int i = 0; i < words.length; i++) {
            if (words[i].length() > 3
                    && (" " + option + " ")
                            .contains(" " + words[i] + " ")) {
                return true;
            }
        }
        return false;
    }

    private String joinReasons(ArrayList<String> reasons) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < reasons.size(); i++) {
            if (i > 0) text.append(", ");
            text.append(reasons.get(i));
        }
        return text.toString();
    }

    private boolean botReflectChoice(String raw, String command,
                                     int[] counts) {
        String text = raw == null ? "" : raw.trim();
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile(
                        "(?i)(?:choisis quoi|je choisis quoi|"
                                + "aide[- ]moi à choisir|"
                                + "aide[- ]moi a choisir|"
                                + "tu préfères|tu preferes|"
                                + "tu préfère|tu prefere|"
                                + "je prends quoi|on prend quoi|"
                                + "choisir entre|je fais quoi|"
                                + "vaut mieux|entre)\\s*[:,-]?\\s*"
                                + "(.+?)\\s+ou\\s+(.+)$")
                        .matcher(text);
        String first = null;
        String second = null;
        if (matcher.find()) {
            first = cleanChoiceOption(matcher.group(1));
            second = cleanChoiceOption(matcher.group(2));
        } else {
            int at = command.indexOf(" ou ");
            if (at > 0) {
                first = cleanChoiceOption(
                        command.substring(0, at));
                second = cleanChoiceOption(
                        command.substring(at + 4));
            }
        }
        if (first == null || second == null
                || first.isEmpty() || second.isEmpty()
                || first.length() > 60 || second.length() > 60) {
            botSay("Entre quoi et quoi ? "
                    + "Exemple : « pizza ou burger ? »");
            return true;
        }
        JSONObject model = markovModel();
        HashSet<String> vocab = new HashSet<String>();
        java.util.Iterator<String> pairs = model.keys();
        while (pairs.hasNext()) {
            String[] parts = pairs.next().split(" ");
            for (int i = 0; i < parts.length; i++) {
                vocab.add(normalizeBot(parts[i]));
            }
        }
        ArrayList<String> prosFirst = new ArrayList<String>();
        ArrayList<String> consFirst = new ArrayList<String>();
        ArrayList<String> prosSecond = new ArrayList<String>();
        ArrayList<String> consSecond = new ArrayList<String>();
        int scoreFirst = scoreChoiceOption(first, counts, vocab,
                prosFirst, consFirst);
        int scoreSecond = scoreChoiceOption(second, counts, vocab,
                prosSecond, consSecond);
        countReflection();
        boolean knowsSomething = scoreFirst != 0
                || scoreSecond != 0;
        String winner = scoreSecond > scoreFirst ? second : first;
        String reason;
        if (scoreFirst == scoreSecond) {
            reason = "égalité, je prends le premier que tu as cité";
        } else if (scoreSecond > scoreFirst) {
            reason = joinReasons(prosSecond);
        } else {
            reason = joinReasons(prosFirst);
        }
        StringBuilder answer = new StringBuilder();
        answer.append("🧠 Je réfléchis :\n");
        answer.append("• ").append(first)
                .append(" — pour : ").append(joinReasons(prosFirst))
                .append(" ; contre : ")
                .append(joinReasons(consFirst)).append("\n");
        answer.append("• ").append(second)
                .append(" — pour : ")
                .append(joinReasons(prosSecond))
                .append(" ; contre : ")
                .append(joinReasons(consSecond)).append("\n");
        if (!knowsSomething) {
            answer.append("Je ne sais rien de tes goûts "
                    + "là-dessus. Tu cherches plutôt plaisir, "
                    + "repos ou efficacité ? En attendant : ");
        } else {
            answer.append("Je tranche : ");
        }
        answer.append(winner).append(", parce que ")
                .append(reason).append(".");
        String text2 = answer.toString();
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WA_BOT_LAST_REFLECTION, text2)
                .putString(WA_BOT_LAST_MATH, "")
                .apply();
        botSay(text2);
        return true;
    }

    private boolean botMarkovCommands(String command) {
        if (hasAny(command, "parle comme moi",
                "invente une phrase", "invente quelque chose",
                "genere une phrase", "dis une phrase",
                "parle tout seul")) {
            botSay(generateMarkovSentence());
            return true;
        }
        if (hasAny(command, "tu en es ou", "tu as appris quoi",
                "ton apprentissage", "combien de mots",
                "tu connais combien", "ton modele",
                "tu apprends comment", "comment tu apprends")) {
            JSONObject model = markovModel();
            int sentences = getSharedPreferences(PREFS,
                    MODE_PRIVATE).getInt(WA_BOT_MARKOV_SENTENCES, 0);
            botSay("Niveau " + markovLevel(sentences) + " : "
                    + sentences + " phrase(s) apprises de toi, "
                    + markovVocabulary(model) + " mots connus. "
                    + "Tout reste sur ton téléphone.");
            return true;
        }
        if (hasAny(command, "oublie ce que tu as appris",
                "oublie tout ce que tu as appris",
                "efface ton apprentissage",
                "reinitialise ton modele",
                "oublie ton apprentissage")) {
            new AlertDialog.Builder(this)
                    .setTitle("Tout oublier ?")
                    .setMessage("J'efface ce que j'ai appris de "
                            + "tes phrases et je repars de zéro. "
                            + "Tes conversations ne sont pas "
                            + "touchées.")
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton("Oublier",
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(
                                        DialogInterface d, int w) {
                                    SharedPreferences prefs =
                                            getSharedPreferences(
                                                    PREFS,
                                                    MODE_PRIVATE);
                                    prefs.edit()
                                            .remove(WA_BOT_MARKOV)
                                            .putInt(
                                                    WA_BOT_MARKOV_SENTENCES,
                                                    0)
                                            .apply();
                                    markovModel();
                                    botSay("Oublié. Je repars bébé 👶");
                                }
                            })
                    .show();
            return true;
        }
        return false;
    }

    // Amorce : petit corpus français pour parler dès le
    // premier jour. Les phrases de Vioue (poids 3) prennent
    // ensuite le dessus.
    private void seedMarkov(JSONObject model) {
        String[] sentences = new String[]{
                "salut ça va bien et toi",
                "je vais bien merci et toi",
                "aujourd'hui il fait beau dehors",
                "je regarde un film ce soir",
                "tu veux jouer avec moi",
                "je suis content de te parler",
                "on se parle demain matin",
                "je ne sais pas encore",
                "c'est une bonne idée ça",
                "tu as raison je crois",
                "je préfère rester à la maison",
                "on va manger une pizza",
                "j'aime bien la musique douce",
                "tu écoutes quoi en ce moment",
                "je joue à un jeu vidéo",
                "c'est trop bien ce truc",
                "je suis un peu fatigué ce soir",
                "demain je me lève tôt",
                "tu peux me raconter une blague",
                "je ris toujours à tes blagues",
                "on a bien rigolé hier",
                "je te réponds tout de suite",
                "attends je regarde mon téléphone",
                "j'ai reçu plein de messages",
                "tu as vu le dernier épisode",
                "je finis mon travail et je rentre",
                "on part en vacances bientôt",
                "j'adore les chats et les chiens",
                "le soleil brille sur la ville",
                "je bois un verre d'eau",
                "tu veux un café ou un thé",
                "je code une nouvelle fonction",
                "ça marche enfin c'est génial",
                "il y a un petit bug ici",
                "je corrige ça tout de suite",
                "on teste la nouvelle version",
                "tu es mon meilleur ami",
                "je te fais confiance tu sais",
                "merci pour ton aide précieuse",
                "de rien avec grand plaisir",
                "je pense à toi souvent",
                "tu me manques un peu",
                "on se voit ce week end",
                "je prépare un bon repas",
                "c'est délicieux merci beaucoup",
                "je vais courir dans le parc",
                "le sport ça fait du bien",
                "je lis un livre passionnant",
                "tu connais cette chanson là",
                "je chante sous la douche",
                "on danse comme des fous",
                "je rêve de voyager loin",
                "la mer est calme aujourd'hui",
                "je regarde les étoiles ce soir",
                "tu as un beau sourire",
                "je suis fier de toi",
                "on avance petit à petit",
                "chaque jour je progresse un peu",
                "je retiens tout ce que tu dis",
                "parle moi de ta journée",
                "raconte moi un souvenir drôle",
                "je t'écoute je suis là",
                "prends ton temps tranquille",
                "respire un coup ça va aller",
                "je suis là si tu veux",
                "on trouve une solution ensemble",
                "c'est pas grave on recommence",
                "tu apprends vite c'est impressionnant",
                "je grandis à chaque phrase",
                "tes mots me rendent plus fort",
                "je parle comme un petit robot",
                "bientôt je parlerai comme toi",
                "continue de me parler souvent",
                "j'aime nos discussions du soir",
                "tu es gentil avec moi",
                "je garde tes secrets précieusement",
                "tout reste sur ton téléphone",
                "personne ne lit nos phrases",
                "c'est notre petit coin à nous",
                "allez on y va ensemble",
                "bonne nuit dors bien fort",
                "à demain mon ami robot",
                "je veille pendant que tu dors",
                "le matin je suis en forme",
                "un nouveau jour commence bien"};
        for (int i = 0; i < sentences.length; i++) {
            trainMarkov(model, sentences[i], 1);
        }
        String[] starts = new String[]{
                "je vais", "tu vas", "on va", "je veux",
                "je regarde", "tu regardes", "on regarde",
                "je joue", "tu joues", "je mange", "on mange",
                "je pars", "tu pars", "je reste", "on reste",
                "je préfère", "j'aime", "tu aimes"};
        String[] middles = new String[]{
                "à la maison", "avec mes amis", "tranquillement",
                "ce soir", "demain matin", "sans me presser",
                "avec le sourire", "dans le calme",
                "près de la fenêtre", "sous le soleil"};
        String[] ends = new String[]{
                "et ça me fait du bien", "comme toujours",
                "sans penser à rien", "et je suis content",
                "pour me reposer un peu", "avec toi si tu veux"};
        for (int i = 0; i < starts.length; i++) {
            for (int j = 0; j < middles.length; j++) {
                trainMarkov(model,
                        starts[i] + " " + middles[j], 1);
                trainMarkov(model, starts[i] + " " + middles[j]
                        + " " + ends[(i + j) % ends.length], 1);
            }
        }
    }

    // Relances et repli : jamais un « je n'ai pas compris » sec.
    private void botFallback(String raw, String command) {
        logBotUnknown(raw);
        String topic = botPref(WA_BOT_TOPIC);
        String likes = botPref(WA_BOT_LIKES);
        String name = botUserName();
        String echo = raw.length() > 60
                ? raw.substring(0, 60) + "…" : raw;
        String[] relances = new String[]{
                "Pas appris, ça. Je le note. Raconte-moi ta "
                        + "journée, " + name + ".",
                "Pas sûr de comprendre. Reformule simplement ?",
                "Nouveau pour moi, je note. Blague, jeu ou résumé ?",
                "Je sèche là-dessus. On parle de quoi ?",
                "Pas la réponse, désolé. Un jeu, un calcul ?",
                "Je note pour la prochaine version."};
        String reply;
        if (!topic.isEmpty() && botRandom(3) == 0) {
            reply = "On parlait de " + topic + ", on continue ?";
        } else if (!likes.isEmpty() && botRandom(4) == 0) {
            reply = "Tu aimes toujours " + likes + " ?";
        } else {
            reply = botRandom(2) == 0
                    ? generateMarkovSentence()
                    : pickBotArray(relances);
        }
        botSay(reply);
    }

    // Point d'entrée tardif : sujets, culture générale, charabia,
    // fautes de frappe, questions génériques, puis repli vivant.
    private boolean botBrainLate(String raw, String command) {
        if (botGeneralKnowledge(command)) return true;
        if (botTopics(command)) return true;
        if (command.startsWith("pourquoi")) {
            botSay(pickBot("Toi, tu en penses quoi ?",
                    "Bonne question. Je sèche, désolé.",
                    "Je note ça pour m'améliorer."));
            return true;
        }
        if (command.startsWith("comment")) {
            botSay(pickBot("Précise un peu ?",
                    "Pour WA Companion, je sais. Le reste, "
                            + "raconte-moi."));
            return true;
        }
        if (command.startsWith("est ce que tu")
                || command.startsWith("tu peux")
                || command.startsWith("peux tu")) {
            botSay(pickBot("Essaie-moi.",
                    "Probablement. Dis « aide » pour la liste."));
            return true;
        }
        if (botKeyboardMash(raw, command)) return true;
        if (botTypoGuess(command)) return true;
        botFallback(raw, command);
        return true;
    }

    private void confirmBotGroupAction(final String action) {
        boolean readAction = "read".equals(action);
        new AlertDialog.Builder(this)
                .setTitle(readAction
                        ? "Tout marquer comme lu ?"
                        : "Archiver les anciennes conversations lues ?")
                .setMessage(readAction
                        ? "Toutes les conversations locales passeront "
                                + "en lues. WhatsApp ne sera pas modifié."
                        : "Les conversations lues, non épinglées et "
                                + "inactives depuis plus de 7 jours seront "
                                + "archivées localement. WhatsApp ne sera "
                                + "pas modifié.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Confirmer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                runBotGroupAction(action);
                            }
                        })
                .show();
    }

    private void runBotGroupAction(String action) {
        ArrayList<Conversation> conversations =
                buildConversations(loadNotifications());
        int changed = 0;
        long weekMs = 7L * 24L * 60L * 60L * 1000L;
        long cutoff = System.currentTimeMillis() - weekMs;
        for (int i = 0; i < conversations.size(); i++) {
            Conversation conversation = conversations.get(i);
            if ("read".equals(action)) {
                if (conversation.todo) {
                    long latestIncoming = 0L;
                    for (int j = 0; j < conversation.items.size(); j++) {
                        NotificationItem item = conversation.items.get(j);
                        if (!isOwn(item) && item.time > latestIncoming) {
                            latestIncoming = item.time;
                        }
                    }
                    updateState(conversation, "readTime", latestIncoming);
                    updateState(conversation, "manualTodo", false);
                    changed++;
                }
            } else if ("archive".equals(action)) {
                if (!conversation.todo && !conversation.archived
                        && !conversation.pinned
                        && conversation.latest.time < cutoff) {
                    updateState(conversation, "archived", true);
                    changed++;
                }
            }
        }
        gainBotXp(changed > 0 ? 10 : 2);
        String response = "read".equals(action)
                ? changed + " conversation(s) marquée(s) comme lue(s)."
                : changed + " ancienne(s) conversation(s) archivée(s).";
        setBotResponse(response);
        logBotObservation("Action groupée : " + response);
        lastRenderedSnapshot = "";
        refreshIfChanged();
        rebuildBotView();
        toast(response);
    }

    private String currentBotAdvice() {
        String[] advice = new String[]{
                "Épingle tes conversations importantes, elles "
                        + "restent en haut.",
                "Archive au lieu de supprimer : mémoire gardée, "
                        + "bruit en moins.",
                "Réponds depuis WA Companion pour garder ta "
                        + "réponse en bulle.",
                "Le filtre À répondre, le matin, ça trie tout.",
                "Renomme les groupes flous, tu les retrouveras "
                        + "plus vite.",
                "Exporte ta mémoire dans tes notes de temps "
                        + "en temps.",
                "Mode discret dans les transports ou en classe.",
                "Je propose, tu décides : rien sans ton tap."
        };
        int index = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(WA_BOT_ADVICE_INDEX, 0);
        return advice[Math.abs(index) % advice.length];
    }

    private int countLines(String text) {
        if (text == null || text.isEmpty()) return 0;
        int lines = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        return lines;
    }

    private String duplicateSignature(NotificationItem item) {
        return item.packageName + "|" + item.contact + "|"
                + item.message + "|" + item.time;
    }

    private int countExactDuplicates(ArrayList<NotificationItem> items) {
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int duplicates = 0;
        for (int i = 0; i < items.size(); i++) {
            if (!seen.add(duplicateSignature(items.get(i)))) {
                duplicates++;
            }
        }
        return duplicates;
    }

    private void confirmCleanDuplicates() {
        final ArrayList<NotificationItem> items = loadNotifications();
        final int duplicates = countExactDuplicates(items);
        if (duplicates == 0) {
            setBotResponse("J'ai vérifié : aucun doublon évident. "
                    + "Ton historique est propre. ✨");
            botFocusInput = true;
            rebuildBotView();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Nettoyer les doublons ?")
                .setMessage("WA-Bot va retirer " + duplicates
                        + " élément(s) strictement identique(s) de "
                        + "l'historique local. WhatsApp ne sera pas "
                        + "modifié.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Nettoyer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                java.util.HashSet<String> seen =
                                        new java.util.HashSet<String>();
                                ArrayList<NotificationItem> kept =
                                        new ArrayList<NotificationItem>();
                                for (int i = 0; i < items.size(); i++) {
                                    NotificationItem item = items.get(i);
                                    if (seen.add(
                                            duplicateSignature(item))) {
                                        kept.add(item);
                                    }
                                }
                                saveNotifications(kept);
                                saveAutoBackup();
                                gainBotXp(10);
                                logBotObservation("Nettoyage effectué : "
                                        + duplicates
                                        + " doublon(s) retiré(s).");
                                lastRenderedSnapshot = "";
                                refreshIfChanged();
                                rebuildBotView();
                                toast("Doublons nettoyés.");
                            }
                        })
                .show();
    }

    private void logBotObservation(String observation) {
        try {
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            if (observation.equals(
                    prefs.getString(WA_BOT_LAST_OBSERVATION, ""))) {
                return;
            }
            JSONArray journal = new JSONArray(
                    prefs.getString(WA_BOT_JOURNAL, "[]"));
            JSONArray updated = new JSONArray();
            updated.put(formatFullTime(System.currentTimeMillis())
                    + " — " + observation);
            for (int i = 0; i < journal.length()
                    && updated.length() < 8; i++) {
                updated.put(journal.optString(i, ""));
            }
            prefs.edit()
                    .putString(WA_BOT_JOURNAL, updated.toString())
                    .putString(WA_BOT_LAST_OBSERVATION, observation)
                    .apply();
        } catch (Exception e) {
            // Journal local facultatif.
        }
    }

    private boolean hasNotificationAccess() {
        String enabledListeners = Settings.Secure.getString(
                getContentResolver(), "enabled_notification_listeners");
        if (enabledListeners == null) {
            return false;
        }
        ComponentName component = new ComponentName(
                this, WhatsAppNotificationListener.class);
        String[] listeners = enabledListeners.split(":");
        for (int i = 0; i < listeners.length; i++) {
            ComponentName candidate =
                    ComponentName.unflattenFromString(listeners[i]);
            if (candidate != null
                    && component.getPackageName()
                            .equals(candidate.getPackageName())
                    && component.getClassName()
                            .equals(candidate.getClassName())) {
                return true;
            }
        }
        return false;
    }

    private ScrollView buildSettingsView() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(12), dp(16), dp(24));
        scroll.addView(page);

        LinearLayout permCard = new LinearLayout(this);
        permCard.setOrientation(LinearLayout.VERTICAL);
        permCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        permCard.setBackground(roundBox(SURFACE_DARK, 16));

        add(permCard, makeText("Accès aux notifications", 16, TEXT_PRIMARY, true), 6);
        settingsPermStatus = makeText("Vérification...", 14, TEXT_SECONDARY, false);
        add(permCard, settingsPermStatus, 14);

        Button settingsPermBtn = new Button(this);
        settingsPermBtn.setText("Ouvrir les réglages Android");
        settingsPermBtn.setTextColor(Color.BLACK);
        settingsPermBtn.setTextSize(14);
        settingsPermBtn.setTypeface(null, Typeface.BOLD);
        settingsPermBtn.setAllCaps(false);
        settingsPermBtn.setBackground(roundBox(WA_GREEN, 12));
        settingsPermBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNotificationSettings();
            }
        });
        permCard.addView(settingsPermBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        add(page, permCard, 16);

        LinearLayout storageCard = new LinearLayout(this);
        storageCard.setOrientation(LinearLayout.VERTICAL);
        storageCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        storageCard.setBackground(roundBox(SURFACE_DARK, 16));

        add(storageCard, makeText("Historique local", 16, TEXT_PRIMARY, true), 6);
        settingsCountText = makeText(
                "0 notification enregistrée", 14, accentColor, true);
        add(storageCard, settingsCountText, 8);

        TextView infoText = makeText(
                "WA Companion enregistre uniquement les aperçus des notifications WhatsApp. "
                        + "Réponse rapide disponible tant que la notification est active. "
                        + "Tes réponses envoyées depuis WA Companion sont enregistrées ici. "
                        + "Les " + MAX_HISTORY_ITEMS + " derniers éléments de conversation sont conservés localement. "
                        + "Supprimer ici ne modifie jamais WhatsApp.",
                13, TEXT_SECONDARY, false);
        add(storageCard, infoText, 16);

        Button clearAllBtn = new Button(this);
        clearAllBtn.setText("Effacer tout l'historique local");
        clearAllBtn.setTextColor(Color.WHITE);
        clearAllBtn.setTextSize(14);
        clearAllBtn.setTypeface(null, Typeface.BOLD);
        clearAllBtn.setAllCaps(false);
        clearAllBtn.setBackground(roundBox(Color.rgb(160, 45, 45), 12));
        clearAllBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClearAll();
            }
        });
        storageCard.addView(clearAllBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        add(page, storageCard, 16);

        LinearLayout personalCard = new LinearLayout(this);
        personalCard.setOrientation(LinearLayout.VERTICAL);
        personalCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        personalCard.setBackground(roundBox(SURFACE_DARK, 16));
        add(personalCard, makeText(
                "Personnalisation locale", 16, TEXT_PRIMARY, true), 8);
        add(personalCard, makeText(
                "Couleur d'accent", 13, TEXT_SECONDARY, false), 8);

        LinearLayout accentRow = new LinearLayout(this);
        accentRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] accentValues = new int[]{
                Color.rgb(37, 211, 102), Color.rgb(83, 189, 235),
                Color.rgb(187, 134, 252), Color.rgb(255, 171, 64),
                Color.rgb(240, 98, 146)
        };
        String[] accentNames = new String[]{
                "Vert", "Bleu", "Violet", "Orange", "Rose"
        };
        for (int i = 0; i < accentValues.length; i++) {
            final int value = accentValues[i];
            TextView dot = makeText("●", 24, value, true);
            dot.setGravity(Gravity.CENTER);
            dot.setContentDescription("Accent " + accentNames[i]);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putInt("accent_color", value).apply();
                    recreate();
                }
            });
            accentRow.addView(dot, new LinearLayout.LayoutParams(
                    0, dp(48), 1f));
        }
        add(personalCard, accentRow, 12);

        Button discreetBtn = new Button(this);
        discreetBtn.setText(discreetMode
                ? "Désactiver le mode discret"
                : "Activer le mode discret");
        discreetBtn.setTextColor(TEXT_PRIMARY);
        discreetBtn.setTextSize(14);
        discreetBtn.setAllCaps(false);
        discreetBtn.setBackground(roundBox(BG_DARK, 12));
        discreetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putBoolean("discreet_mode", !discreetMode).apply();
                recreate();
            }
        });
        personalCard.addView(discreetBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        add(personalCard, makeText(
                "Le mode discret masque les aperçus dans WA Companion. "
                        + "Application personnelle non affiliée à WhatsApp/Meta. "
                        + "Données locales, sans serveur, limitées aux notifications.",
                12, TEXT_SECONDARY, false), 0);
        add(page, personalCard, 16);

        LinearLayout chatImportCard = new LinearLayout(this);
        chatImportCard.setOrientation(LinearLayout.VERTICAL);
        chatImportCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        chatImportCard.setBackground(roundBox(SURFACE_DARK, 16));
        add(chatImportCard, makeText(
                "Tes messages WhatsApp aussi", 16,
                TEXT_PRIMARY, true), 6);
        add(chatImportCard, makeText(
                "Un message envoyé directement dans WhatsApp ne "
                        + "crée pas de notification : WA Companion "
                        + "ne peut pas le voir tout seul. Pour "
                        + "retrouver toute une discussion, y "
                        + "compris tes messages : dans WhatsApp, "
                        + "ouvre la discussion → ⋮ → Plus → "
                        + "Exporter la discussion → Sans médias, "
                        + "puis partage le fichier vers "
                        + "WA Companion ou importe-le ci-dessous. "
                        + "Fusion sans doublons, 100 % en local.",
                13, TEXT_SECONDARY, false), 12);
        Button chatImportBtn = new Button(this);
        chatImportBtn.setText("Importer une discussion WhatsApp");
        chatImportBtn.setTextColor(Color.BLACK);
        chatImportBtn.setTextSize(14);
        chatImportBtn.setTypeface(null, Typeface.BOLD);
        chatImportBtn.setAllCaps(false);
        chatImportBtn.setBackground(roundBox(accentColor, 12));
        chatImportBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                importChatTargetContact = null;
                importChatTargetPackage = null;
                openChatImportPicker();
            }
        });
        chatImportCard.addView(chatImportBtn,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(page, chatImportCard, 16);

        LinearLayout updateCard = new LinearLayout(this);
        updateCard.setOrientation(LinearLayout.VERTICAL);
        updateCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        updateCard.setBackground(roundBox(SURFACE_DARK, 16));
        add(updateCard, makeText("Mises à jour et sauvegarde", 16, TEXT_PRIMARY, true), 6);
        add(updateCard, makeText(
                "Version installée : " + installedVersionName()
                        + ". Le bouton ci-dessous cherche une version plus récente, "
                        + "la télécharge, puis Android te demande de confirmer "
                        + "l'installation. Tes conversations sont conservées "
                        + "automatiquement, sans import manuel.",
                13, TEXT_SECONDARY, false), 12);
        long autoBackupTime = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getLong(AUTO_BACKUP_TIME, 0);
        if (autoBackupTime > 0) {
            add(updateCard, makeText(
                    "Dernière sauvegarde automatique : "
                            + formatFullTime(autoBackupTime)
                            + ". Elle se restaure toute seule si "
                            + "l'historique local est vide.",
                    12, TEXT_SECONDARY, false), 12);
        }

        Button updateBtn = new Button(this);
        updateBtn.setText("Vérifier les mises à jour");
        updateBtn.setTextColor(Color.BLACK);
        updateBtn.setTextSize(14);
        updateBtn.setTypeface(null, Typeface.BOLD);
        updateBtn.setAllCaps(false);
        updateBtn.setBackground(roundBox(accentColor, 12));
        updateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForUpdate();
            }
        });
        updateCard.addView(updateBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(updateCard, makeText("", 4, TEXT_SECONDARY, false), 6);

        Button exportBtn = new Button(this);
        exportBtn.setText("Exporter ma mémoire locale");
        exportBtn.setTextColor(TEXT_PRIMARY);
        exportBtn.setTextSize(14);
        exportBtn.setAllCaps(false);
        exportBtn.setBackground(roundBox(BG_DARK, 12));
        exportBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportLocalMemory();
            }
        });
        updateCard.addView(exportBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(updateCard, makeText("", 4, TEXT_SECONDARY, false), 6);

        Button importBtn = new Button(this);
        importBtn.setText("Importer une mémoire locale");
        importBtn.setTextColor(TEXT_PRIMARY);
        importBtn.setTextSize(14);
        importBtn.setAllCaps(false);
        importBtn.setBackground(roundBox(BG_DARK, 12));
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showImportDialog();
            }
        });
        updateCard.addView(importBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(updateCard, makeText("", 4, TEXT_SECONDARY, false), 6);

        Button importFileBtn = new Button(this);
        importFileBtn.setText("Importer depuis un fichier");
        importFileBtn.setTextColor(TEXT_PRIMARY);
        importFileBtn.setTextSize(14);
        importFileBtn.setAllCaps(false);
        importFileBtn.setBackground(roundBox(BG_DARK, 12));
        importFileBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openImportFilePicker();
            }
        });
        updateCard.addView(importFileBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(updateCard, makeText(
                "Astuce : copie le texte d'une ancienne sauvegarde, puis "
                        + "rouvre WA Companion : l'import te sera proposé "
                        + "automatiquement. Exporte avant de changer "
                        + "d'installation : l'export contient "
                        + "tes conversations locales et ce que "
                        + "WA-Bot a appris, à garder pour toi.",
                12, TEXT_SECONDARY, false), 0);
        add(page, updateCard, 16);
        return scroll;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String installedVersionName() {
        try {
            PackageInfo info = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            return info.versionName == null ? "?" : info.versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private int installedVersionCode() {
        try {
            PackageInfo info = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            return (int) info.getLongVersionCode();
        } catch (Exception e) {
            return 0;
        }
    }

    private void checkForUpdate() {
        if (UPDATE_INFO_URL.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Mises à jour pas encore branchées")
                    .setMessage("Le bouton est prêt, mais l'hébergement des "
                            + "versions n'est pas encore créé. Dès qu'il le sera, "
                            + "ce bouton téléchargera les mises à jour sans "
                            + "copier-coller.")
                    .setPositiveButton("Compris", null)
                    .show();
            return;
        }
        toast("Recherche d'une mise à jour...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // Anti-cache : GitHub raw peut servir une ancienne
                    // version du fichier pendant quelques minutes.
                    HttpURLConnection connection = (HttpURLConnection)
                            new URL(UPDATE_INFO_URL + "?t="
                                    + System.currentTimeMillis())
                                    .openConnection();
                    connection.setUseCaches(false);
                    connection.setRequestProperty(
                            "Cache-Control", "no-cache");
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(10000);
                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(connection.getInputStream(), "UTF-8"));
                    StringBuilder body = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        body.append(line);
                    }
                    reader.close();
                    final JSONObject info = new JSONObject(body.toString());
                    final int remoteCode = info.optInt("versionCode", 0);
                    final String remoteName = info.optString("versionName", "");
                    final String apkUrl = info.optString("apkUrl", "");
                    final String notes = info.optString("notes", "");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (remoteCode > installedVersionCode()
                                    && !apkUrl.isEmpty()) {
                                new AlertDialog.Builder(MainActivity.this)
                                        .setTitle("Mise à jour " + remoteName)
                                        .setMessage(notes.isEmpty()
                                                ? "Une nouvelle version est disponible."
                                                : notes)
                                        .setPositiveButton("Télécharger",
                                                new DialogInterface.OnClickListener() {
                                                    @Override
                                                    public void onClick(DialogInterface d, int w) {
                                                        downloadUpdate(apkUrl);
                                                    }
                                                })
                                        .setNegativeButton("Plus tard", null)
                                        .show();
                            } else {
                                toast("WA Companion est à jour.");
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            toast("Impossible de vérifier les mises à jour.");
                        }
                    });
                }
            }
        }).start();
    }

    private JSONObject buildBackupJson() throws JSONException {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        JSONObject backup = new JSONObject();
        backup.put("app", "WA Companion");
        backup.put("exportedAt", System.currentTimeMillis());
        backup.put(HISTORY, new JSONArray(prefs.getString(HISTORY, "[]")));
        backup.put(CONVERSATION_STATE,
                new JSONObject(prefs.getString(CONVERSATION_STATE, "{}")));
        backup.put("accent_color", prefs.getInt("accent_color", WA_GREEN_LIGHT));
        backup.put("discreet_mode", prefs.getBoolean("discreet_mode", false));
        // Modèle appris de WA-Bot : protégé aussi en cas de
        // désinstallation, si l'export est réimporté.
        String markov = prefs.getString(WA_BOT_MARKOV, "");
        if (markov != null && !markov.isEmpty()) {
            try {
                backup.put(WA_BOT_MARKOV, new JSONObject(markov));
            } catch (JSONException ignored) {
                // Modèle illisible : sauvegarde sans lui.
            }
        }
        backup.put(WA_BOT_MARKOV_SENTENCES,
                prefs.getInt(WA_BOT_MARKOV_SENTENCES, 0));
        return backup;
    }

    // Restaure le modèle appris si la sauvegarde en contient un.
    // Anciennes sauvegardes sans ces champs : on ne touche à
    // rien, l'apprentissage actuel est conservé.
    private void restoreBotModelFromBackup(JSONObject backup) {
        if (backup == null) return;
        JSONObject model = backup.optJSONObject(WA_BOT_MARKOV);
        if (model == null) {
            String text = backup.optString(WA_BOT_MARKOV, "");
            if (text != null && !text.isEmpty()) {
                try {
                    model = new JSONObject(text);
                } catch (JSONException ignored) {
                    model = null;
                }
            }
        }
        if (model == null || model.length() == 0) return;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(WA_BOT_MARKOV, model.toString())
                .putInt(WA_BOT_MARKOV_SENTENCES, Math.max(0,
                        backup.optInt(WA_BOT_MARKOV_SENTENCES, 0)))
                .apply();
    }

    // Copie de secours interne. 2.3 : elle ne bloque plus
    // l'interface (thread d'arrière-plan, demandes regroupées)
    // et n'est réécrite que si les données ont changé.
    private void saveAutoBackup() {
        synchronized (this) {
            if (autoBackupRunning) {
                autoBackupQueued = true;
                return;
            }
            autoBackupRunning = true;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    saveAutoBackupNow();
                } finally {
                    boolean again;
                    synchronized (MainActivity.this) {
                        again = autoBackupQueued;
                        autoBackupQueued = false;
                        autoBackupRunning = false;
                    }
                    if (again) saveAutoBackup();
                }
            }
        }).start();
    }

    private void saveAutoBackupNow() {
        try {
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            String historyRaw = prefs.getString(HISTORY, "[]");
            if (historyRaw == null) historyRaw = "[]";
            String stateRaw =
                    prefs.getString(CONVERSATION_STATE, "{}");
            if (stateRaw == null) stateRaw = "{}";
            String markovRaw = prefs.getString(WA_BOT_MARKOV, "");
            if (markovRaw == null) markovRaw = "";
            int sentences =
                    prefs.getInt(WA_BOT_MARKOV_SENTENCES, 0);
            if (historyRaw.trim().length() <= 2 && sentences == 0) {
                return;
            }
            String fingerprint = historyRaw.length() + ":"
                    + historyRaw.hashCode() + "|"
                    + stateRaw.length() + ":" + stateRaw.hashCode()
                    + "|" + markovRaw.length() + ":"
                    + markovRaw.hashCode() + "|" + sentences + "|"
                    + prefs.getInt("accent_color", WA_GREEN_LIGHT)
                    + "|" + prefs.getBoolean("discreet_mode", false);
            synchronized (this) {
                if (fingerprint.equals(lastAutoBackupFingerprint)) {
                    return;
                }
            }
            String backup;
            String trimmedHistory = historyRaw.trim();
            String trimmedState = stateRaw.trim();
            String trimmedMarkov = markovRaw.trim();
            if (trimmedHistory.startsWith("[")
                    && trimmedState.startsWith("{")) {
                // Réutilise les JSON déjà stockés tels quels :
                // aucun reparse des 2000 éléments.
                StringBuilder builder = new StringBuilder();
                builder.append("{\"app\":\"WA Companion\"");
                builder.append(",\"exportedAt\":")
                        .append(System.currentTimeMillis());
                builder.append(",\"").append(HISTORY).append("\":")
                        .append(trimmedHistory);
                builder.append(",\"").append(CONVERSATION_STATE)
                        .append("\":").append(trimmedState);
                builder.append(",\"accent_color\":").append(
                        prefs.getInt("accent_color", WA_GREEN_LIGHT));
                builder.append(",\"discreet_mode\":").append(
                        prefs.getBoolean("discreet_mode", false));
                if (trimmedMarkov.startsWith("{")) {
                    builder.append(",\"").append(WA_BOT_MARKOV)
                            .append("\":").append(trimmedMarkov);
                }
                builder.append(",\"")
                        .append(WA_BOT_MARKOV_SENTENCES)
                        .append("\":").append(sentences);
                builder.append("}");
                backup = builder.toString();
            } else {
                backup = buildBackupJson().toString();
            }
            prefs.edit()
                    .putString(AUTO_BACKUP, backup)
                    .putLong(AUTO_BACKUP_TIME,
                            System.currentTimeMillis())
                    .apply();
            synchronized (this) {
                lastAutoBackupFingerprint = fingerprint;
            }
        } catch (Exception e) {
            // Sauvegarde automatique silencieuse : en cas d'échec,
            // l'export manuel reste disponible.
        }
    }

    // Restauration silencieuse si l'historique est vide alors qu'une
    // sauvegarde automatique non vide existe.
    private void restoreAutoBackupIfNeeded() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            JSONArray history = new JSONArray(prefs.getString(HISTORY, "[]"));
            if (history.length() > 0) {
                return;
            }
            String saved = prefs.getString(AUTO_BACKUP, "");
            if (saved == null || saved.isEmpty()) {
                return;
            }
            JSONObject backup = new JSONObject(saved);
            if (!"WA Companion".equals(backup.optString("app", ""))) {
                return;
            }
            JSONArray savedHistory = backup.optJSONArray(HISTORY);
            if (savedHistory == null) {
                savedHistory = new JSONArray();
            }
            if (savedHistory.length() == 0
                    && backup.optJSONObject(WA_BOT_MARKOV) == null) {
                return;
            }
            JSONObject state = backup.optJSONObject(CONVERSATION_STATE);
            prefs.edit()
                    .putString(HISTORY, savedHistory.toString())
                    .putString(CONVERSATION_STATE,
                            state == null ? "{}" : state.toString())
                    .putInt("accent_color",
                            backup.optInt("accent_color", WA_GREEN_LIGHT))
                    .putBoolean("discreet_mode",
                            backup.optBoolean("discreet_mode", false))
                    .apply();
            invalidateDataCaches();
            restoreBotModelFromBackup(backup);
        } catch (Exception e) {
            // Restauration silencieuse : l'import manuel reste possible.
        }
    }

    private void downloadUpdate(final String apkUrl) {
        // Avant une mise à jour, la copie de secours doit être
        // terminée : écriture synchrone, seulement si changée.
        saveAutoBackupNow();
        final DownloadManager manager = (DownloadManager)
                getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) {
            openUpdateInBrowser(apkUrl);
            return;
        }
        final long downloadId;
        try {
            DownloadManager.Request request =
                    new DownloadManager.Request(Uri.parse(apkUrl));
            request.setTitle("WA Companion");
            request.setDescription("Téléchargement de la mise à jour");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS, "WA-Companion.apk");
            request.setMimeType("application/vnd.android.package-archive");
            downloadId = manager.enqueue(request);
        } catch (Exception e) {
            openUpdateInBrowser(apkUrl);
            return;
        }
        toast("Téléchargement de la mise à jour...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean finished = false;
                boolean success = false;
                for (int i = 0; i < 600 && !finished; i++) {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        break;
                    }
                    Cursor cursor = manager.query(
                            new DownloadManager.Query()
                                    .setFilterById(downloadId));
                    if (cursor != null) {
                        if (cursor.moveToFirst()) {
                            int status = cursor.getInt(cursor.getColumnIndex(
                                    DownloadManager.COLUMN_STATUS));
                            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                                finished = true;
                                success = true;
                            } else if (status == DownloadManager.STATUS_FAILED) {
                                finished = true;
                            }
                        }
                        cursor.close();
                    }
                }
                final boolean downloadOk = success;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!downloadOk) {
                            toast("Téléchargement impossible, "
                                    + "ouverture dans le navigateur.");
                            openUpdateInBrowser(apkUrl);
                            return;
                        }
                        Uri fileUri = manager.getUriForDownloadedFile(downloadId);
                        if (fileUri == null) {
                            openUpdateInBrowser(apkUrl);
                            return;
                        }
                        try {
                            Intent install = new Intent(Intent.ACTION_VIEW);
                            install.setDataAndType(fileUri,
                                    "application/vnd.android.package-archive");
                            install.addFlags(
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(install);
                        } catch (Exception e) {
                            toast("Installation impossible, "
                                    + "ouverture dans le navigateur.");
                            openUpdateInBrowser(apkUrl);
                        }
                    }
                });
            }
        }).start();
    }

    private void openUpdateInBrowser(String apkUrl) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)));
        } catch (Exception e) {
            toast("Impossible d'ouvrir le téléchargement.");
        }
    }

    private void exportLocalMemory() {
        try {
            JSONObject backup = buildBackupJson();
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_SUBJECT, "Sauvegarde WA Companion");
            share.putExtra(Intent.EXTRA_TEXT, backup.toString());
            startActivity(Intent.createChooser(share, "Exporter ma mémoire locale"));
        } catch (Exception e) {
            toast("Export impossible.");
        }
    }

    private void showImportDialog() {
        final EditText input = new EditText(this);
        input.setHint("Colle ici le texte de ta sauvegarde WA Companion");
        input.setMinLines(4);
        // Hauteur bornée : un long JSON collé ne doit pas pousser
        // les boutons Importer/Annuler hors de l'écran.
        input.setMaxLines(6);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setVerticalScrollBarEnabled(true);
        input.setMovementMethod(
                android.text.method.ScrollingMovementMethod.getInstance());
        new AlertDialog.Builder(this)
                .setTitle("Importer une mémoire locale")
                .setMessage("Attention : l'import remplace l'historique local actuel.")
                .setView(input)
                .setPositiveButton("Importer", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        importLocalMemory(input.getText().toString());
                    }
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void importLocalMemory(String text) {
        try {
            JSONObject backup = new JSONObject(text.trim());
            if (!"WA Companion".equals(backup.optString("app", ""))) {
                toast("Ce texte n'est pas une sauvegarde WA Companion.");
                return;
            }
            JSONArray history = backup.optJSONArray(HISTORY);
            JSONObject state = backup.optJSONObject(CONVERSATION_STATE);
            if (history == null) {
                toast("Sauvegarde incomplète.");
                return;
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(HISTORY, history.toString())
                    .putString(CONVERSATION_STATE,
                            state == null ? "{}" : state.toString())
                    .putInt("accent_color",
                            backup.optInt("accent_color", WA_GREEN_LIGHT))
                    .putBoolean("discreet_mode",
                            backup.optBoolean("discreet_mode", false))
                    .apply();
            invalidateDataCaches();
            restoreBotModelFromBackup(backup);
            toast("Mémoire importée.");
            recreate();
        } catch (Exception e) {
            toast("Import impossible : texte invalide.");
        }
    }


    // Détection automatique : si le presse-papiers contient une
    // sauvegarde WA Companion différente de l'historique actuel,
    // on propose l'import. Jamais d'import sans confirmation.
    private void checkClipboardForBackup() {
        if (clipboardCheckDone) {
            return;
        }
        clipboardCheckDone = true;
        try {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return;
            }
            CharSequence clipText = clip.getItemAt(0).coerceToText(this);
            if (clipText == null) {
                return;
            }
            final String text = clipText.toString().trim();
            if (!text.startsWith("{") || text.length() > 5000000) {
                return;
            }
            JSONObject backup = new JSONObject(text);
            if (!"WA Companion".equals(backup.optString("app", ""))) {
                return;
            }
            JSONArray backupHistory = backup.optJSONArray(HISTORY);
            if (backupHistory == null || backupHistory.length() == 0) {
                return;
            }
            SharedPreferences prefs =
                    getSharedPreferences(PREFS, MODE_PRIVATE);
            JSONArray currentHistory =
                    new JSONArray(prefs.getString(HISTORY, "[]"));
            if (currentHistory.length() == backupHistory.length()
                    && currentHistory.length() > 0) {
                // Même taille et même message le plus récent :
                // c'est déjà cette sauvegarde, rien à proposer.
                JSONObject currentFirst = currentHistory.optJSONObject(0);
                JSONObject backupFirst = backupHistory.optJSONObject(0);
                if (currentFirst != null && backupFirst != null
                        && currentFirst.optLong("time", 0)
                                == backupFirst.optLong("time", 0)
                        && currentFirst.optString("key", "")
                                .equals(backupFirst.optString("key", ""))) {
                    return;
                }
            }
            int count = backupHistory.length();
            String message = "Sauvegarde détectée dans le presse-papiers : "
                    + count + (count > 1 ? " messages" : " message") + ".";
            if (currentHistory.length() > 0) {
                message += " L'import remplacera l'historique local actuel ("
                        + currentHistory.length() + " éléments).";
            }
            message += " Importer automatiquement ?";
            new AlertDialog.Builder(this)
                    .setTitle("Anciens messages détectés")
                    .setMessage(message)
                    .setPositiveButton("Importer",
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    importLocalMemory(text);
                                }
                            })
                    .setNegativeButton("Non merci", null)
                    .show();
        } catch (Exception e) {
            // Presse-papiers illisible ou autre contenu : on ignore.
        }
    }

    private void openImportFilePicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQUEST_IMPORT_FILE);
        } catch (Exception e) {
            toast("Impossible d'ouvrir le choix de fichier.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
                                    Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_PHONE) {
            if (resultCode == RESULT_OK && data != null
                    && data.getData() != null) {
                String[] picked = readPickedPhone(data.getData());
                if (picked != null && !picked[0].isEmpty()) {
                    newConvNumberDraft = picked[0];
                    if (newConvNumberInput != null) {
                        newConvNumberInput.setText(picked[0]);
                        newConvNumberInput.setSelection(
                                picked[0].length());
                    }
                    if (!picked[1].isEmpty()) {
                        toast("Contact choisi : " + picked[1]);
                    }
                } else {
                    toast("Numéro introuvable pour ce contact.");
                }
            }
            return;
        }
        if (requestCode == REQUEST_IMPORT_CHAT) {
            if (resultCode == RESULT_OK && data != null
                    && data.getData() != null) {
                readChatExportUri(data.getData(), null);
            } else {
                importChatTargetContact = null;
                importChatTargetPackage = null;
            }
            return;
        }
        if (requestCode != REQUEST_IMPORT_FILE
                || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            toast("Aucun fichier choisi.");
            return;
        }
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream == null) {
                toast("Fichier illisible.");
                return;
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, "UTF-8"));
            StringBuilder body = new StringBuilder();
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                body.append(buffer, 0, read);
                if (body.length() > 5000000) {
                    reader.close();
                    toast("Fichier trop gros pour une sauvegarde.");
                    return;
                }
            }
            reader.close();
            importLocalMemory(body.toString());
        } catch (Exception e) {
            toast("Import impossible : fichier illisible.");
        }
    }


    // ----------------------------------------------------------
    // Import d'une discussion exportée depuis WhatsApp (2.2).
    // Un message envoyé directement dans WhatsApp ne crée pas
    // de notification : WA Companion ne peut donc pas le voir
    // en temps réel. L'export WhatsApp (⋮ → Plus → Exporter la
    // discussion → Sans médias) contient toute la discussion,
    // y compris les messages de Vioue : on le fusionne ici,
    // sans doublons, 100 % en local.
    // ----------------------------------------------------------

    private static class ExportedMessage {
        String sender = "";
        String text = "";
        long time = 0L;
    }

    private static class ParsedExport {
        ArrayList<ExportedMessage> messages =
                new ArrayList<ExportedMessage>();
        LinkedHashMap<String, Integer> senders =
                new LinkedHashMap<String, Integer>();
        int systemIgnored = 0;
        int mediaKept = 0;
    }

    private void openChatImportPicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "text/plain", "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream"});
            startActivityForResult(intent, REQUEST_IMPORT_CHAT);
        } catch (Exception e) {
            toast("Impossible d'ouvrir le choix de fichier.");
        }
    }

    // Cible de partage Android : depuis WhatsApp, Exporter la
    // discussion → Sans médias → WA Companion.
    private void handleShareIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action)
                && !Intent.ACTION_SEND_MULTIPLE.equals(action)
                && !Intent.ACTION_VIEW.equals(action)) {
            return;
        }
        importChatTargetContact = null;
        importChatTargetPackage = null;
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        Uri stream = null;
        try {
            stream = (Uri) intent.getParcelableExtra(
                    Intent.EXTRA_STREAM);
        } catch (Exception ignored) {
            stream = null;
        }
        if (stream == null && Intent.ACTION_VIEW.equals(action)) {
            stream = intent.getData();
        }
        if (stream == null && intent.getClipData() != null
                && intent.getClipData().getItemCount() > 0) {
            stream = intent.getClipData().getItemAt(0).getUri();
        }
        if (stream != null) {
            readChatExportUri(stream, subject);
            return;
        }
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text != null && !text.trim().isEmpty()) {
            String trimmed = text.trim();
            if (trimmed.startsWith("{")
                    && trimmed.contains("\"WA Companion\"")) {
                importLocalMemory(trimmed);
                return;
            }
            startChatImport(trimmed, subject);
            return;
        }
        toast("Rien à importer dans ce partage.");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShareIntent(intent);
    }

    private String displayNameForUri(Uri uri) {
        try {
            Cursor cursor = getContentResolver().query(uri,
                    new String[]{android.provider.OpenableColumns
                            .DISPLAY_NAME},
                    null, null, null);
            if (cursor != null) {
                try {
                    if (cursor.moveToFirst()) {
                        String name = cursor.getString(0);
                        if (name != null && !name.trim().isEmpty()) {
                            return name.trim();
                        }
                    }
                } finally {
                    cursor.close();
                }
            }
        } catch (Exception ignored) {
        }
        String segment = uri.getLastPathSegment();
        return segment == null ? "" : segment;
    }

    // Lit un export .txt ou .zip (entrée .txt du zip, médias
    // ignorés). Bornes : 25 Mo de fichier, 20 millions de
    // caractères de texte. Rien ne part en ligne.
    private void readChatExportUri(final Uri uri,
                                   final String subjectHint) {
        toast("Lecture de la discussion...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                String text = null;
                String fileName = displayNameForUri(uri);
                try {
                    InputStream stream =
                            getContentResolver().openInputStream(uri);
                    if (stream == null) {
                        error = "Fichier illisible.";
                    } else {
                        byte[] bytes = readBounded(stream, 25000000);
                        stream.close();
                        if (bytes == null) {
                            error = "Fichier trop gros (25 Mo max).";
                        } else if (isZip(bytes, fileName)) {
                            text = extractTextFromZip(bytes);
                            if (text == null) {
                                error = "Aucun fichier texte "
                                        + "dans ce zip.";
                            }
                        } else {
                            text = new String(bytes, "UTF-8");
                        }
                    }
                } catch (Exception e) {
                    error = "Import impossible : fichier illisible.";
                }
                final String finalText = text;
                final String finalError = error;
                final String finalName = fileName;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (finalError != null) {
                            toast(finalError);
                            return;
                        }
                        if (finalText != null
                                && finalText.trim().startsWith("{")
                                && finalText.contains(
                                        "\"WA Companion\"")) {
                            importLocalMemory(finalText.trim());
                            return;
                        }
                        startChatImport(finalText,
                                finalName.isEmpty()
                                        ? subjectHint : finalName);
                    }
                });
            }
        }).start();
    }

    private byte[] readBounded(InputStream stream, int maxBytes)
            throws Exception {
        java.io.ByteArrayOutputStream out =
                new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > maxBytes) {
                return null;
            }
        }
        return out.toByteArray();
    }

    private boolean isZip(byte[] bytes, String fileName) {
        if (bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K') {
            return true;
        }
        return fileName != null
                && fileName.toLowerCase(Locale.ROOT).endsWith(".zip");
    }

    private String extractTextFromZip(byte[] bytes) {
        String best = null;
        try {
            java.util.zip.ZipInputStream zip =
                    new java.util.zip.ZipInputStream(
                            new java.io.ByteArrayInputStream(bytes));
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName() == null
                        ? "" : entry.getName().toLowerCase(Locale.ROOT);
                if (entry.isDirectory() || !name.endsWith(".txt")) {
                    continue;
                }
                byte[] content = readBounded(zip, 20000000);
                if (content == null) {
                    continue;
                }
                String text = new String(content, "UTF-8");
                // Le plus gros .txt est la discussion
                // (_chat.txt) ; les autres sont des annexes.
                if (best == null || text.length() > best.length()) {
                    best = text;
                }
            }
            zip.close();
        } catch (Exception e) {
            return best;
        }
        return best;
    }

    // Parse l'export, identifie Vioue et la conversation
    // cible, puis fusionne. Dialogue seulement si nécessaire.
    private void startChatImport(final String text,
                                 final String fileName) {
        if (text == null || text.trim().isEmpty()) {
            toast("Fichier vide, rien à importer.");
            return;
        }
        if (text.length() > 20000000) {
            toast("Discussion trop grosse pour l'import.");
            return;
        }
        if (chatImportRunning) {
            toast("Un import est déjà en cours...");
            return;
        }
        chatImportRunning = true;
        toast("Analyse de la discussion...");
        // 2.3 : l'analyse d'un gros export ne bloque plus
        // l'interface.
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ParsedExport parsed = parseWhatsAppExport(text);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        chatImportRunning = false;
                        continueChatImport(parsed, fileName);
                    }
                });
            }
        }).start();
    }

    private void continueChatImport(final ParsedExport parsed,
                                    String fileName) {
        if (parsed.messages.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Format non reconnu")
                    .setMessage("Ce fichier ne ressemble pas à un "
                            + "export de discussion WhatsApp.\n\n"
                            + "Dans WhatsApp : ouvre la discussion "
                            + "→ ⋮ → Plus → Exporter la discussion "
                            + "→ Sans médias, puis partage le "
                            + "fichier vers WA Companion ou "
                            + "importe-le depuis Paramètres.")
                    .setPositiveButton("Compris", null)
                    .show();
            return;
        }
        final String otherFromFile = otherNameFromFileName(fileName);
        String self = identifySelf(parsed, otherFromFile);
        if (self == null && parsed.senders.size() > 1) {
            final ArrayList<String> names =
                    new ArrayList<String>(parsed.senders.keySet());
            String[] labels = new String[names.size() + 1];
            for (int i = 0; i < names.size(); i++) {
                labels[i] = names.get(i) + " ("
                        + parsed.senders.get(names.get(i))
                        + " messages)";
            }
            labels[names.size()] = "Je n'y suis pas";
            new AlertDialog.Builder(this)
                    .setTitle("Qui es-tu dans cette discussion ?")
                    .setItems(labels,
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(
                                        DialogInterface dialog,
                                        int which) {
                                    String chosen = which < names.size()
                                            ? names.get(which) : "";
                                    if (!chosen.isEmpty()) {
                                        getSharedPreferences(PREFS,
                                                MODE_PRIVATE).edit()
                                                .putString(
                                                        WA_EXPORT_SELF_NAME,
                                                        chosen)
                                                .apply();
                                    }
                                    confirmChatImportTarget(parsed,
                                            chosen, otherFromFile);
                                }
                            })
                    .setNegativeButton("Annuler", null)
                    .show();
            return;
        }
        confirmChatImportTarget(parsed, self == null ? "" : self,
                otherFromFile);
    }

    // Qui est Vioue parmi les expéditeurs, si on peut le
    // savoir sans deviner. null = il faut demander.
    private String identifySelf(ParsedExport parsed,
                                String otherFromFile) {
        String remembered = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(WA_EXPORT_SELF_NAME, "");
        if (remembered != null && !remembered.isEmpty()) {
            for (String sender : parsed.senders.keySet()) {
                if (sender.equalsIgnoreCase(remembered)) {
                    return sender;
                }
            }
        }
        if (parsed.senders.size() == 2) {
            String other = null;
            if (otherFromFile != null) {
                for (String sender : parsed.senders.keySet()) {
                    if (sender.equalsIgnoreCase(otherFromFile)) {
                        other = sender;
                    }
                }
            }
            if (other == null && importChatTargetContact != null) {
                for (String sender : parsed.senders.keySet()) {
                    if (sender.equalsIgnoreCase(
                            importChatTargetContact)) {
                        other = sender;
                    }
                }
            }
            if (other != null) {
                for (String sender : parsed.senders.keySet()) {
                    if (!sender.equals(other)) {
                        return sender;
                    }
                }
            }
        }
        if (parsed.senders.size() == 1) {
            String only = parsed.senders.keySet().iterator().next();
            if (otherFromFile != null
                    && !only.equalsIgnoreCase(otherFromFile)) {
                return only;
            }
            if (importChatTargetContact != null
                    && !only.equalsIgnoreCase(
                            importChatTargetContact)) {
                return only;
            }
            if (otherFromFile != null
                    || importChatTargetContact != null) {
                // Tous les messages viennent de l'autre.
                return "";
            }
        }
        return null;
    }

    private String otherNameFromFileName(String fileName) {
        if (fileName == null) return null;
        String name = fileName.trim();
        int slash = Math.max(name.lastIndexOf('/'),
                name.lastIndexOf('\\'));
        if (slash >= 0) name = name.substring(slash + 1);
        String lower = name.toLowerCase(Locale.ROOT);
        String[] prefixes = new String[]{
                "discussion whatsapp avec ",
                "whatsapp chat with ",
                "chat whatsapp avec ",
                "discussion avec ",
                "whatsapp avec "};
        for (int i = 0; i < prefixes.length; i++) {
            if (lower.startsWith(prefixes[i])) {
                String other = name.substring(prefixes[i].length())
                        .trim();
                other = stripFileExtension(other);
                return other.isEmpty() ? null : other;
            }
        }
        return null;
    }

    private String stripFileExtension(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".zip") || lower.endsWith(".txt")) {
            return name.substring(0, name.length() - 4).trim();
        }
        return name.trim();
    }

    private void confirmChatImportTarget(final ParsedExport parsed,
                                         final String self,
                                         String otherFromFile) {
        if (importChatTargetContact != null) {
            mergeChatImport(parsed, self, importChatTargetContact,
                    importChatTargetPackage == null
                            ? "com.whatsapp"
                            : importChatTargetPackage);
            importChatTargetContact = null;
            importChatTargetPackage = null;
            return;
        }
        String proposed = otherFromFile;
        if (proposed == null && parsed.senders.size() == 2
                && !self.isEmpty()) {
            for (String sender : parsed.senders.keySet()) {
                if (!sender.equals(self)) {
                    proposed = sender;
                }
            }
        }
        if (proposed == null && parsed.senders.size() == 1
                && self.isEmpty()) {
            proposed = parsed.senders.keySet().iterator().next();
        }
        if (proposed == null) {
            proposed = parsed.senders.size() > 2
                    ? "Groupe WhatsApp" : "";
        }
        final EditText input = new EditText(this);
        input.setText(proposed);
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        input.setHint("Nom de la conversation dans WA Companion");
        new AlertDialog.Builder(this)
                .setTitle("Importer cette discussion ?")
                .setMessage(parsed.messages.size()
                        + " messages trouvés"
                        + (self.isEmpty() ? ""
                                : ", dont les tiens (« " + self
                                        + " »)")
                        + ". Ils seront fusionnés sans doublons "
                        + "dans la conversation ci-dessous. "
                        + "WhatsApp ne sera pas modifié.")
                .setView(input)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Importer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    DialogInterface dialog,
                                    int which) {
                                String contact = input.getText()
                                        .toString().trim();
                                if (contact.isEmpty()) {
                                    toast("Donne un nom à la "
                                            + "conversation.");
                                    return;
                                }
                                mergeChatImport(parsed, self, contact,
                                        "com.whatsapp");
                            }
                        })
                .show();
    }

    private void mergeChatImport(final ParsedExport parsed,
                                 final String self,
                                 final String contact,
                                 final String packageName) {
        if (chatImportRunning) {
            toast("Un import est déjà en cours...");
            return;
        }
        chatImportRunning = true;
        toast("Import en cours...");
        // 2.3 : fusion, déduplication, sauvegarde et copie de
        // secours en arrière-plan ; l'interface reste fluide.
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result = mergeChatImportNow(parsed, self,
                        contact, packageName);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        chatImportRunning = false;
                        lastRenderedSnapshot = "";
                        refreshIfChanged();
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Discussion importée")
                                .setMessage(result)
                                .setPositiveButton("Voir", null)
                                .show();
                    }
                });
            }
        }).start();
    }

    private String mergeChatImportNow(ParsedExport parsed, String self,
                                      String contact,
                                      String packageName) {
        ArrayList<NotificationItem> items = loadNotifications();
        String convKey = packageName + "|"
                + contact.trim().toLowerCase(Locale.ROOT);

        java.util.HashSet<String> existingKeys =
                new java.util.HashSet<String>();
        // Dédup par signature : chaque signature ne porte que
        // les heures de ses occurrences (consommation unique,
        // pour garder les vrais messages répétés). Fini la
        // boucle quadratique sur toute la conversation.
        java.util.HashMap<String, ArrayList<Long>> existingBySignature =
                new java.util.HashMap<String, ArrayList<Long>>();
        for (int i = 0; i < items.size(); i++) {
            NotificationItem item = items.get(i);
            existingKeys.add(item.key);
            if (conversationKey(item).equals(convKey)) {
                String signature = importSignature(item, contact);
                ArrayList<Long> times =
                        existingBySignature.get(signature);
                if (times == null) {
                    times = new ArrayList<Long>();
                    existingBySignature.put(signature, times);
                }
                times.add(Long.valueOf(item.time));
            }
        }

        java.util.HashMap<String, Integer> occurrences =
                new java.util.HashMap<String, Integer>();
        int imported = 0;
        int duplicates = 0;
        long latestImported = 0L;
        for (int i = 0; i < parsed.messages.size(); i++) {
            ExportedMessage message = parsed.messages.get(i);
            boolean own = !self.isEmpty()
                    && message.sender.equalsIgnoreCase(self);
            String senderNorm = own
                    ? "moi"
                    : normalizeForSearch(message.sender);
            String signature = senderNorm + "|"
                    + normalizeForSearch(message.text);
            String occurrenceBase = convKey + "|" + signature
                    + "|" + message.time;
            Integer seen = occurrences.get(occurrenceBase);
            int occurrence = seen == null ? 0 : seen.intValue();
            occurrences.put(occurrenceBase,
                    Integer.valueOf(occurrence + 1));
            String key = "import-" + stableHashHex(occurrenceBase
                    + "|" + occurrence);
            if (existingKeys.contains(key)) {
                duplicates++;
                continue;
            }
            boolean duplicate = false;
            ArrayList<Long> times = existingBySignature.get(signature);
            if (times != null) {
                for (int j = 0; j < times.size(); j++) {
                    if (Math.abs(times.get(j).longValue()
                            - message.time) <= 120000L) {
                        times.remove(j);
                        duplicate = true;
                        break;
                    }
                }
            }
            if (duplicate) {
                duplicates++;
                continue;
            }
            NotificationItem item = new NotificationItem();
            item.key = key;
            item.contact = contact;
            item.time = message.time;
            item.packageName = packageName;
            if (own) {
                item.message = "Moi : " + message.text;
            } else if (!message.sender.equalsIgnoreCase(contact)) {
                item.message = message.sender + " : " + message.text;
            } else {
                item.message = message.text;
            }
            items.add(item);
            existingKeys.add(key);
            imported++;
            if (message.time > latestImported) {
                latestImported = message.time;
            }
        }

        Collections.sort(items, new Comparator<NotificationItem>() {
            @Override
            public int compare(NotificationItem left,
                               NotificationItem right) {
                if (left.time == right.time) return 0;
                return left.time > right.time ? -1 : 1;
            }
        });
        int trimmed = 0;
        while (items.size() > MAX_HISTORY_ITEMS) {
            items.remove(items.size() - 1);
            trimmed++;
        }
        saveNotifications(items);

        if (latestImported > 0) {
            Conversation conversation = new Conversation();
            conversation.key = convKey;
            conversation.contact = contact;
            conversation.packageName = packageName;
            long readTime = stateLong(conversation, "readTime", 0L);
            if (latestImported > readTime) {
                updateState(conversation, "readTime",
                        latestImported);
            }
            updateState(conversation, "manualTodo", false);
        }
        saveAutoBackupNow();

        StringBuilder result = new StringBuilder();
        result.append(imported).append(" message")
                .append(imported > 1 ? "s importés" : " importé")
                .append(" dans « ").append(contact).append(" »");
        if (duplicates > 0) {
            result.append("\n").append(duplicates)
                    .append(" doublon")
                    .append(duplicates > 1 ? "s ignorés"
                            : " ignoré");
        }
        if (parsed.systemIgnored > 0) {
            result.append("\n").append(parsed.systemIgnored)
                    .append(" message")
                    .append(parsed.systemIgnored > 1
                            ? "s système ignorés"
                            : " système ignoré");
        }
        if (trimmed > 0) {
            result.append("\nMémoire pleine (")
                    .append(MAX_HISTORY_ITEMS)
                    .append(" éléments) : les plus anciens "
                            + "ont été retirés.");
        }
        result.append("\n\nTes messages envoyés dans WhatsApp "
                + "apparaissent après cet import. En temps réel, "
                + "WA Companion voit les notifications et les "
                + "réponses envoyées depuis l'app.");
        return result.toString();
    }

    // Signature d'un élément stocké, comparable à celle d'un
    // message d'export : expéditeur normalisé + texte nu.
    private String importSignature(NotificationItem item,
                                   String contact) {
        String message = item.message == null
                ? "" : item.message.trim();
        if (isOwn(item)) {
            String text = message.startsWith("Moi : ")
                    ? message.substring("Moi : ".length()) : message;
            return "moi|" + normalizeForSearch(text);
        }
        int colon = message.indexOf(" : ");
        if (colon > 0 && colon <= 80
                && message.indexOf('\n') < 0) {
            String sender = message.substring(0, colon).trim();
            if (!sender.equalsIgnoreCase(contact)) {
                return normalizeForSearch(sender) + "|"
                        + normalizeForSearch(
                                message.substring(colon + 3));
            }
        }
        return normalizeForSearch(contact) + "|"
                + normalizeForSearch(message);
    }

    private String stableHashHex(String value) {
        try {
            java.security.MessageDigest digest =
                    java.security.MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(value.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < bytes.length && i < 10; i++) {
                hex.append(String.format(Locale.ROOT, "%02x",
                        Byte.valueOf(bytes[i])));
            }
            return hex.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(value.hashCode()));
        }
    }

    // Formats d'export WhatsApp courants :
    // « 12/05/2024, 14:32 - Nom : message »
    // « [12/05/2024, 14:32:05] Nom : message »
    // dates à 2 ou 4 chiffres, « à », 12h/24h.
    private static final java.util.regex.Pattern EXPORT_BRACKET =
            java.util.regex.Pattern.compile(
                    "^\\[(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-]"
                            + "(\\d{2,4}),?\\s+(?:à\\s+)?"
                            + "(\\d{1,2}):(\\d{2})(?::(\\d{2}))?"
                            + "\\s*([AaPp]\\.?[Mm]\\.?)?\\]\\s*(.*)$");
    private static final java.util.regex.Pattern EXPORT_DASH =
            java.util.regex.Pattern.compile(
                    "^(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-]"
                            + "(\\d{2,4}),?\\s+(?:à\\s+)?"
                            + "(\\d{1,2}):(\\d{2})(?::(\\d{2}))?"
                            + "\\s*([AaPp]\\.?[Mm]\\.?)?\\s+-\\s+(.*)$");

    private ParsedExport parseWhatsAppExport(String text) {
        ParsedExport parsed = new ParsedExport();
        String clean = text.replace("\uFEFF", "")
                .replace("\u200E", "").replace("\u200F", "");
        String[] lines = clean.split("\r\n|\r|\n", -1);
        ExportedMessage current = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            java.util.regex.Matcher matcher =
                    EXPORT_BRACKET.matcher(line);
            if (!matcher.matches()) {
                matcher = EXPORT_DASH.matcher(line);
            }
            if (!matcher.matches()) {
                if (current != null) {
                    current.text = current.text + "\n" + line;
                }
                continue;
            }
            long time = exportTime(matcher);
            String rest = matcher.group(8) == null
                    ? "" : matcher.group(8).trim();
            String[] parts = exportSenderParts(rest);
            if (time <= 0 || parts == null) {
                // Message système (chiffrement, création du
                // groupe, etc.) : ignoré proprement, et ses
                // lignes suivantes ne collent pas au précédent.
                parsed.systemIgnored++;
                current = null;
                continue;
            }
            current = new ExportedMessage();
            current.sender = parts[0];
            current.time = time;
            String body = parts[1].trim();
            String media = mediaLabel(body);
            if (media != null) {
                body = media;
                parsed.mediaKept++;
            }
            current.text = body;
            parsed.messages.add(current);
            Integer count = parsed.senders.get(current.sender);
            parsed.senders.put(current.sender, Integer.valueOf(
                    count == null ? 1 : count.intValue() + 1));
        }
        for (int i = 0; i < parsed.messages.size(); i++) {
            ExportedMessage message = parsed.messages.get(i);
            message.text = message.text.trim();
        }
        return parsed;
    }

    private long exportTime(java.util.regex.Matcher matcher) {
        try {
            int first = Integer.parseInt(matcher.group(1));
            int second = Integer.parseInt(matcher.group(2));
            int year = Integer.parseInt(matcher.group(3));
            int hour = Integer.parseInt(matcher.group(4));
            int minute = Integer.parseInt(matcher.group(5));
            int secondOfMinute = matcher.group(6) == null
                    ? 0 : Integer.parseInt(matcher.group(6));
            String ampm = matcher.group(7);
            int day;
            int month;
            if (first > 12 && second <= 12) {
                day = first;
                month = second;
            } else if (second > 12 && first <= 12) {
                // Format américain mois/jour.
                month = first;
                day = second;
            } else {
                // Format français jour/mois.
                day = first;
                month = second;
            }
            if (year < 100) year += 2000;
            if (ampm != null) {
                String lower = ampm.toLowerCase(Locale.ROOT);
                if (lower.startsWith("p") && hour < 12) {
                    hour += 12;
                } else if (lower.startsWith("a") && hour == 12) {
                    hour = 0;
                }
            }
            if (month < 1 || month > 12 || day < 1 || day > 31
                    || hour > 23 || minute > 59
                    || secondOfMinute > 59) {
                return 0L;
            }
            Calendar calendar = Calendar.getInstance();
            calendar.set(Calendar.YEAR, year);
            calendar.set(Calendar.MONTH, month - 1);
            calendar.set(Calendar.DAY_OF_MONTH, day);
            calendar.set(Calendar.HOUR_OF_DAY, hour);
            calendar.set(Calendar.MINUTE, minute);
            calendar.set(Calendar.SECOND, secondOfMinute);
            calendar.set(Calendar.MILLISECOND, 0);
            return calendar.getTimeInMillis();
        } catch (Exception e) {
            return 0L;
        }
    }

    // « Nom : message » -> {Nom, message}. null si c'est un
    // message système sans expéditeur.
    private String[] exportSenderParts(String rest) {
        if (rest == null || rest.isEmpty()) return null;
        String lower = rest.toLowerCase(Locale.ROOT);
        String[] systemPrefixes = new String[]{
                "les messages", "messages are end-to-end",
                "les appels", "vous avez créé", "vous avez cree",
                "you created", "vous avez rejoint",
                "vous avez été ajouté", "vous avez ete ajoute",
                "vous avez quitté", "vous avez quitte",
                "le code de sécurité", "le code de securite",
                "your security code", "les messages éphémères",
                "les messages ephemeres", "disappearing messages"};
        for (int i = 0; i < systemPrefixes.length; i++) {
            if (lower.startsWith(systemPrefixes[i])) {
                return null;
            }
        }
        int colon = rest.indexOf(" : ");
        int separatorLength = 3;
        if (colon < 0) {
            colon = rest.indexOf(": ");
            separatorLength = 2;
        }
        if (colon <= 0 || colon > 80) return null;
        String sender = rest.substring(0, colon).trim();
        String body = rest.substring(colon + separatorLength);
        if (sender.isEmpty()) return null;
        return new String[]{sender, body};
    }

    // Médias omis dans l'export sans médias : libellé lisible.
    private String mediaLabel(String body) {
        String lower = body.trim().toLowerCase(Locale.ROOT);
        if (lower.equals("<médias omis>")
                || lower.equals("<medias omis>")
                || lower.equals("<media omitted>")
                || lower.equals("<média omis>")) {
            return "🖼 Média";
        }
        if (lower.contains("image omise")
                || lower.contains("image omitted")) {
            return "📷 Photo";
        }
        if (lower.contains("vidéo omise")
                || lower.contains("video omise")
                || lower.contains("video omitted")) {
            return "🎥 Vidéo";
        }
        if (lower.contains("audio omis")
                || lower.contains("audio omitted")
                || lower.contains("message vocal omis")) {
            return "🎵 Audio";
        }
        if (lower.contains("document omis")
                || lower.contains("document omitted")) {
            return "📄 Document";
        }
        if (lower.contains("sticker omis")
                || lower.contains("sticker omitted")) {
            return "😀 Sticker";
        }
        if (lower.contains("gif omis")
                || lower.contains("gif omitted")) {
            return "🎞 GIF";
        }
        if (lower.equals("ce message a été supprimé")
                || lower.equals("ce message a ete supprime")
                || lower.equals("vous avez supprimé ce message")
                || lower.equals("vous avez supprime ce message")
                || lower.equals("this message was deleted")
                || lower.equals("you deleted this message")) {
            return "🗑 Message supprimé";
        }
        return null;
    }

    private void switchTab(int tab) {
        currentTab = tab;
        if (chatsFrameContainer == null || botTabContainer == null
                || settingsTabContainer == null) {
            return;
        }
        chatsFrameContainer.setVisibility(
                tab == 0 ? View.VISIBLE : View.GONE);
        botTabContainer.setVisibility(
                tab == 1 ? View.VISIBLE : View.GONE);
        settingsTabContainer.setVisibility(
                tab == 2 ? View.VISIBLE : View.GONE);
        if (tab == 1) {
            rebuildBotView();
        }

        styleNavTab(navChatsPill, navChatsLabel, tab == 0);
        styleNavTab(navBotPill, navBotLabel, tab == 1);
        styleNavTab(navSettingsPill, navSettingsLabel, tab == 2);
    }

    private void styleNavTab(TextView pill, TextView label,
                             boolean selected) {
        if (pill == null || label == null) {
            return;
        }
        pill.setBackground(selected ? roundBox(WA_GREEN_PILL, 18) : null);
        pill.setTextColor(selected ? accentColor : TEXT_SECONDARY);
        pill.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        label.setTextColor(selected ? TEXT_PRIMARY : TEXT_SECONDARY);
    }

    private void displayNotifications() {
        ArrayList<NotificationItem> items = loadNotifications();
        displayNotifications(items, buildConversations(items));
    }

    private void displayNotifications(
            ArrayList<NotificationItem> items,
            ArrayList<Conversation> conversations) {
        if (notificationList == null) {
            return;
        }
        notificationList.removeAllViews();

        int todoCount = 0;
        int replyCount = 0;
        for (int i = 0; i < conversations.size(); i++) {
            if (conversations.get(i).todo) todoCount++;
        }
        for (int i = 0; i < items.size(); i++) {
            if (isOwn(items.get(i))) replyCount++;
        }

        navChatsPill.setText("Messages (" + conversations.size() + ")");
        if (headerSubtitle != null) {
            headerSubtitle.setText(todoCount == 0
                    ? "Tout est à jour"
                    : todoCount + (todoCount > 1
                            ? " conversations à répondre"
                            : " conversation à répondre"));
        }
        if (settingsCountText != null) {
            settingsCountText.setText(
                    items.size() + " notifications • "
                            + conversations.size() + " conversations • "
                            + replyCount + " réponses locales");
        }
        updateFilterChips(todoCount);

        String rawQuery = searchInput.getText().toString().trim();
        String query = normalizeForSearch(rawQuery);
        int displayed = 0;

        for (int i = 0; i < conversations.size(); i++) {
            Conversation conversation = conversations.get(i);
            if (!matchesFilter(conversation)) {
                continue;
            }
            if (!query.isEmpty() && !conversationMatchesQuery(conversation, query)) {
                continue;
            }

            displayed++;
            notificationList.addView(
                    createConversationRow(conversation, rawQuery, displayed));

            View divider = new View(this);
            divider.setBackgroundColor(DIVIDER);
            LinearLayout.LayoutParams dividerLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            dividerLp.leftMargin = dp(80);
            dividerLp.rightMargin = dp(16);
            notificationList.addView(divider, dividerLp);
        }

        if (displayed == 0) {
            LinearLayout emptyBox = new LinearLayout(this);
            emptyBox.setOrientation(LinearLayout.VERTICAL);
            emptyBox.setGravity(Gravity.CENTER);
            emptyBox.setPadding(dp(24), dp(48), dp(24), dp(24));

            String title;
            String subtitle;
            if (!query.isEmpty()) {
                title = "Aucun résultat pour « " + rawQuery + " »";
                subtitle = "Essaie un autre mot-clé.";
            } else if ("todo".equals(currentFilter)) {
                title = "Rien à répondre";
                subtitle = "Toutes tes conversations locales sont à jour.";
            } else if ("pinned".equals(currentFilter)) {
                title = "Aucune conversation épinglée";
                subtitle = "Appui long sur une conversation pour l'épingler.";
            } else if ("archived".equals(currentFilter)) {
                title = "Aucune archive locale";
                subtitle = "Glisse une conversation vers la droite pour l'archiver.";
            } else if ("groups".equals(currentFilter)) {
                title = "Aucun groupe";
                subtitle = "Les notifications de groupe apparaîtront ici.";
            } else {
                title = "Aucune notification WhatsApp";
                subtitle = "Active l'accès aux notifications, puis les prochains messages apparaîtront ici. "
                        + "Pour écrire à quelqu'un sans attendre, touche le bouton + en bas à droite.";
            }

            TextView emptyTitle = makeText(title, 16, TEXT_PRIMARY, true);
            emptyTitle.setGravity(Gravity.CENTER);
            add(emptyBox, emptyTitle, 8);

            TextView emptySub = makeText(subtitle, 13, TEXT_SECONDARY, false);
            emptySub.setGravity(Gravity.CENTER);
            emptyBox.addView(emptySub);
            notificationList.addView(emptyBox);
        }
    }

    private View createConversationRow(
            final Conversation conversation, String rawQuery, int position) {
        final NotificationItem item = conversation.latest;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setMinimumHeight(dp(72));
        row.setContentDescription("Conversation avec "
                + displayName(conversation) + ", " + item.message);

        TextView avatar = new TextView(this);
        avatar.setText(getInitials(displayName(conversation)));
        avatar.setTextColor(Color.WHITE);
        avatar.setTextSize(17);
        avatar.setTypeface(null, Typeface.BOLD);
        avatar.setGravity(Gravity.CENTER);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(getAvatarColor(conversation.contact));
        avatar.setBackground(circle);

        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(
                dp(50), dp(50));
        avatarLp.rightMargin = dp(14);
        row.addView(avatar, avatarLp);

        LinearLayout contentCol = new LinearLayout(this);
        contentCol.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topLine = new LinearLayout(this);
        topLine.setOrientation(LinearLayout.HORIZONTAL);
        topLine.setGravity(Gravity.CENTER_VERTICAL);

        String name = (conversation.pinned ? "📌 " : "")
                + displayName(conversation);
        TextView nameView = makeText(name, 16, TEXT_PRIMARY, true);
        nameView.setText(highlight(name, rawQuery));
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);

        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nameLp.rightMargin = dp(8);
        topLine.addView(nameView, nameLp);

        TextView timeView = makeText(
                formatTime(item.time), 12,
                conversation.todo ? accentColor : TEXT_SECONDARY,
                conversation.todo);
        topLine.addView(timeView);
        add(contentCol, topLine, 4);

        LinearLayout bottomLine = new LinearLayout(this);
        bottomLine.setOrientation(LinearLayout.HORIZONTAL);
        bottomLine.setGravity(Gravity.CENTER_VERTICAL);

        String preview = discreetMode
                ? "Message masqué • mode discret"
                : item.message;
        TextView msgPreview = makeText(
                preview, 14,
                conversation.todo ? TEXT_PRIMARY : TEXT_SECONDARY,
                conversation.todo);
        msgPreview.setText(highlight(preview, rawQuery));
        msgPreview.setMaxLines(2);
        msgPreview.setEllipsize(TextUtils.TruncateAt.END);

        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        msgLp.rightMargin = dp(8);
        bottomLine.addView(msgPreview, msgLp);

        if (findReplyTarget(conversation) != null) {
            TextView badge = makeText(
                    "Répondre", 11, Color.BLACK, true);
            badge.setGravity(Gravity.CENTER);
            badge.setMinHeight(dp(28));
            badge.setPadding(dp(10), dp(4), dp(10), dp(4));
            badge.setBackground(roundBox(accentColor, 12));
            badge.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showConversationDialog(conversation);
                }
            });
            bottomLine.addView(badge);
        } else if (conversation.todo) {
            TextView badge = makeText(
                    String.valueOf(Math.max(1, conversation.unreadCount)),
                    11, Color.BLACK, true);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(dp(22));
            badge.setMinHeight(dp(22));
            badge.setPadding(dp(6), dp(2), dp(6), dp(2));
            badge.setBackground(roundBox(accentColor, 12));
            bottomLine.addView(badge);
        } else if (isOwn(item)) {
            TextView badge = makeText("Envoyé", 11, accentColor, true);
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            badge.setBackground(roundBox(WA_GREEN_PILL, 10));
            bottomLine.addView(badge);
        } else if (conversation.items.size() > 1) {
            TextView badge = makeText(
                    conversation.items.size() + " msg", 11, TEXT_SECONDARY, false);
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            badge.setBackground(roundBox(SURFACE_DARK, 10));
            bottomLine.addView(badge);
        }

        contentCol.addView(bottomLine);
        row.addView(contentCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConversationDialog(conversation);
            }
        });

        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showConversationMenu(conversation);
                return true;
            }
        });

        row.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = event.getX();
                    downY = event.getY();
                    downTime = System.currentTimeMillis();
                } else if (event.getAction() == MotionEvent.ACTION_UP) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (Math.abs(dx) > dp(90) && Math.abs(dy) < dp(60)) {
                        v.performHapticFeedback(
                                HapticFeedbackConstants.KEYBOARD_TAP);
                        if (dx > 0) {
                            toggleArchived(conversation);
                        } else {
                            togglePinned(conversation);
                        }
                        return true;
                    }
                    if (System.currentTimeMillis() - downTime < 450L
                            && Math.abs(dx) < dp(24)
                            && Math.abs(dy) < dp(24)) {
                        v.performClick();
                        return true;
                    }
                }
                return false;
            }
        });

        if (position <= 12) {
            row.setAlpha(0f);
            row.setTranslationY(dp(10));
            row.animate().alpha(1f).translationY(0f)
                    .setDuration(180).setStartDelay(position * 18L).start();
        }

        return row;
    }

    private void showConversationDialog(final Conversation conversation) {
        showConversationDialog(conversation, null, false, true, 0);
    }

    private void showConversationDialog(final Conversation conversation,
                                        String preservedText,
                                        final boolean focusReply,
                                        final boolean scrollToBottom,
                                        final int preservedScrollY) {
        if (openConversationKey == null) {
            if (searchInput != null) {
                savedSearchQuery = searchInput.getText().toString();
            }
            if (chatsScrollView != null) {
                savedListScrollY = chatsScrollView.getScrollY();
            }
        }
        openConversationKey = conversation.key;
        lastConversationSignature = conversationSignature(conversation);
        if (!conversation.key.equals(visibleConversationKey)) {
            visibleConversationKey = conversation.key;
            visibleConversationLimit = CONVERSATION_PAGE_SIZE;
            visibleConversationItemCount = conversation.items.size();
        } else if (conversation.items.size()
                > visibleConversationItemCount) {
            // Nouveaux messages en direct : la fenêtre grandit
            // d'autant pour ne pas faire disparaître le haut.
            visibleConversationLimit += conversation.items.size()
                    - visibleConversationItemCount;
            visibleConversationItemCount = conversation.items.size();
        }
        // Envoi automatique du message en attente, seulement si
        // Vioue l'a explicitement activé pour cette conversation.
        if (findReplyTarget(conversation) != null
                && stateBoolean(conversation, "pendingAutoSend", false)
                && !stateString(conversation, "pendingMessage", "")
                        .trim().isEmpty()) {
            sendPendingMessage(conversation);
            ArrayList<Conversation> refreshed =
                    buildConversations(loadNotifications());
            for (int i = 0; i < refreshed.size(); i++) {
                if (refreshed.get(i).key.equals(conversation.key)) {
                    showConversationDialog(refreshed.get(i),
                            preservedText, focusReply,
                            scrollToBottom, preservedScrollY);
                    return;
                }
            }
        }
        final NotificationItem replyTarget = findReplyTarget(conversation);
        final boolean canReplyNow = replyTarget != null;
        final String pendingMessage = stateString(conversation,
                "pendingMessage", "");
        final boolean pendingAutoSend = stateBoolean(conversation,
                "pendingAutoSend", false);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(16), dp(16), dp(14));
        container.setBackground(roundBox(BG_DARK, 22));
        // Barres système et clavier : en-tête sous la barre de statut,
        // saisie au-dessus de la barre gestuelle / du clavier.
        container.setOnApplyWindowInsetsListener(
                new View.OnApplyWindowInsetsListener() {
                    @Override
                    public WindowInsets onApplyWindowInsets(
                            View v, WindowInsets insets) {
                        v.setPadding(dp(16),
                                dp(16) + insets.getSystemWindowInsetTop(),
                                dp(16),
                                dp(14) + insets.getSystemWindowInsetBottom());
                        return insets;
                    }
                });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView avatar = new TextView(this);
        avatar.setText(getInitials(displayName(conversation)));
        avatar.setTextColor(Color.WHITE);
        avatar.setTextSize(15);
        avatar.setTypeface(null, Typeface.BOLD);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(getAvatarColor(conversation.contact));
        avatar.setBackground(circle);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(
                dp(40), dp(40));
        avLp.rightMargin = dp(12);
        header.addView(avatar, avLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(makeText(
                displayName(conversation), 17, TEXT_PRIMARY, true));
        int visibleCount = Math.min(visibleConversationLimit,
                conversation.items.size());
        titleCol.addView(makeText(
                conversation.items.size()
                        + " élément(s) local(aux)"
                        + (visibleCount < conversation.items.size()
                                ? " • " + visibleCount + " affichés"
                                : "")
                        + " • notifications et réponses de l'app",
                11, TEXT_SECONDARY, false));
        header.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = makeText("←", 22, TEXT_SECONDARY, true);
        closeBtn.setPadding(dp(10), dp(6), dp(6), dp(6));
        closeBtn.setContentDescription("Retour aux conversations");
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeConversation();
            }
        });
        header.addView(closeBtn);
        add(container, header, 12);

        LinearLayout bubbles = new LinearLayout(this);
        bubbles.setOrientation(LinearLayout.VERTICAL);
        bubbles.setPadding(dp(2), dp(4), dp(2), dp(4));

        final int hiddenCount = conversation.items.size()
                - visibleCount;
        if (hiddenCount > 0) {
            TextView olderBtn = makeText(
                    "Afficher les messages plus anciens ("
                            + hiddenCount + " restants)",
                    13, accentColor, true);
            olderBtn.setGravity(Gravity.CENTER);
            olderBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
            olderBtn.setMinHeight(dp(48));
            olderBtn.setBackground(roundBox(SURFACE_DARK, 12));
            olderBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int oldScrollY = conversationBubbleScroll == null
                            ? 0 : conversationBubbleScroll.getScrollY();
                    int oldHeight = conversationBubbleScroll == null
                            || conversationBubbleScroll.getChildCount() == 0
                            ? 0 : conversationBubbleScroll
                                    .getChildAt(0).getHeight();
                    String draftNow = conversationReplyField == null
                            ? null : conversationReplyField.getText()
                                    .toString();
                    boolean focusNow = conversationReplyField != null
                            && conversationReplyField.hasFocus();
                    visibleConversationLimit += 150;
                    showConversationDialog(conversation, draftNow,
                            focusNow, false, oldScrollY);
                    if (conversationBubbleScroll != null) {
                        final ScrollView scrollNow =
                                conversationBubbleScroll;
                        final int baseY = oldScrollY;
                        final int baseHeight = oldHeight;
                        // Même passage de layout que l'ancrage
                        // 2.7, avant révélation des bulles :
                        // la position visuelle ne bouge pas.
                        scrollNow.getViewTreeObserver()
                                .addOnGlobalLayoutListener(
                                new ViewTreeObserver
                                        .OnGlobalLayoutListener() {
                                    @Override
                                    public void onGlobalLayout() {
                                        scrollNow.getViewTreeObserver()
                                                .removeOnGlobalLayoutListener(
                                                        this);
                                        int newHeight =
                                                scrollNow.getChildCount() == 0
                                                        ? baseHeight
                                                        : scrollNow
                                                                .getChildAt(0)
                                                                .getHeight();
                                        conversationScrollExtraOffset =
                                                Math.max(0, newHeight
                                                        - baseHeight);
                                        scrollNow.scrollTo(0, baseY
                                                + conversationScrollExtraOffset);
                                    }
                                });
                    }
                }
            });
            LinearLayout.LayoutParams olderLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            olderLp.bottomMargin = dp(10);
            bubbles.addView(olderBtn, olderLp);
        }

        for (int i = visibleCount - 1; i >= 0; i--) {
            NotificationItem item = conversation.items.get(i);
            boolean own = isOwn(item);
            String text = own && item.message.startsWith("Moi : ")
                    ? item.message.substring(6) : item.message;

            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp(12), dp(8), dp(12), dp(7));
            bubble.setBackground(roundBox(
                    own ? Color.rgb(0, 92, 75) : SURFACE_DARK, 14));

            TextView body = makeText(
                    discreetMode ? "Message masqué" : text,
                    15, TEXT_PRIMARY, false);
            body.setLineSpacing(dp(2), 1.05f);
            bubble.addView(body);

            TextView meta = makeText(
                    (own ? "Moi • " : "") + formatFullTime(item.time),
                    10, Color.rgb(170, 190, 198), false);
            meta.setGravity(Gravity.END);
            bubble.addView(meta);

            LinearLayout.LayoutParams bubbleLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            bubbleLp.gravity = own ? Gravity.END : Gravity.START;
            bubbleLp.leftMargin = own ? dp(48) : 0;
            bubbleLp.rightMargin = own ? 0 : dp(48);
            bubbleLp.bottomMargin = dp(8);
            bubbles.addView(bubble, bubbleLp);
        }

        if (!pendingMessage.trim().isEmpty()) {
            LinearLayout pendingBubble = new LinearLayout(this);
            pendingBubble.setOrientation(LinearLayout.VERTICAL);
            pendingBubble.setPadding(dp(12), dp(8), dp(12), dp(7));
            pendingBubble.setBackground(roundBox(
                    Color.rgb(58, 48, 22), 14));
            pendingBubble.addView(makeText(
                    discreetMode ? "Message masqué" : pendingMessage,
                    15, TEXT_PRIMARY, false));
            TextView pendingMeta = makeText(
                    "⏳ En attente • partira dès que "
                            + displayName(conversation)
                            + " répondra"
                            + (pendingAutoSend
                                    ? " (envoi automatique activé)"
                                    : ""),
                    10, Color.rgb(255, 204, 128), true);
            pendingMeta.setGravity(Gravity.END);
            pendingBubble.addView(pendingMeta);
            LinearLayout.LayoutParams pendingLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            pendingLp.gravity = Gravity.END;
            pendingLp.leftMargin = dp(48);
            pendingLp.bottomMargin = dp(4);
            bubbles.addView(pendingBubble, pendingLp);

            LinearLayout pendingActions = new LinearLayout(this);
            pendingActions.setOrientation(LinearLayout.HORIZONTAL);
            pendingActions.setGravity(Gravity.END);
            TextView editPending = makeText("Modifier", 13,
                    accentColor, true);
            editPending.setPadding(dp(12), dp(8), dp(12), dp(8));
            editPending.setMinHeight(dp(48));
            editPending.setGravity(Gravity.CENTER);
            editPending.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    updateState(conversation, "draft", pendingMessage);
                    updateState(conversation, "pendingMessage", "");
                    updateState(conversation, "pendingTime", 0L);
                    showConversationDialog(conversation,
                            pendingMessage, true, true, 0);
                }
            });
            pendingActions.addView(editPending);
            TextView deletePending = makeText("Supprimer", 13,
                    DANGER_RED, true);
            deletePending.setPadding(dp(12), dp(8), dp(12), dp(8));
            deletePending.setMinHeight(dp(48));
            deletePending.setGravity(Gravity.CENTER);
            deletePending.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    updateState(conversation, "pendingMessage", "");
                    updateState(conversation, "pendingTime", 0L);
                    toast("Message en attente supprimé.");
                    ArrayList<Conversation> updated =
                            buildConversations(loadNotifications());
                    for (int i = 0; i < updated.size(); i++) {
                        if (updated.get(i).key.equals(conversation.key)) {
                            showConversationDialog(updated.get(i),
                                    null, false, true, 0);
                            break;
                        }
                    }
                }
            });
            pendingActions.addView(deletePending);
            bubbles.addView(pendingActions,
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        final ScrollView bubbleScroll = new ScrollView(this);
        conversationBubbleScroll = bubbleScroll;
        // Invisible jusqu'à la position appliquée (2.7) :
        // aucun passage visible par le haut de l'historique.
        bubbleScroll.setVisibility(View.INVISIBLE);
        bubbleScroll.addView(bubbles);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.bottomMargin = dp(12);
        container.addView(bubbleScroll, scrollLp);
        anchorConversationScroll(bubbleScroll, scrollToBottom,
                preservedScrollY);

        {
            HorizontalScrollView templatesScroll = new HorizontalScrollView(this);
            templatesScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout templates = new LinearLayout(this);
            templates.setOrientation(LinearLayout.HORIZONTAL);
            templatesScroll.addView(templates);

            final EditText replyField = new EditText(this);
            conversationReplyField = replyField;
            replyField.setHint(canReplyNow
                    ? "Écris ta réponse..."
                    : "Écris un message en attente...");
            replyField.setEnabled(true);
            replyField.setFocusable(true);
            replyField.setFocusableInTouchMode(true);
            replyField.setHintTextColor(TEXT_SECONDARY);
            replyField.setTextColor(TEXT_PRIMARY);
            replyField.setTextSize(15);
            replyField.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            replyField.setMaxLines(4);
            replyField.setBackground(roundBox(SURFACE_DARK, 22));
            replyField.setPadding(dp(16), dp(10), dp(16), dp(10));
            String draft = preservedText != null
                    ? preservedText
                    : stateString(conversation, "draft", "");
            if (!draft.isEmpty()) {
                replyField.setText(draft);
                replyField.setSelection(replyField.getText().length());
            }
            final boolean[] capitalizingFirstLetter =
                    new boolean[]{false};
            replyField.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    scheduleDraftSave(conversation,
                            s == null ? "" : s.toString());
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (capitalizingFirstLetter[0]
                            || s == null || s.length() == 0) {
                        return;
                    }
                    // 2.7 : majuscule au début de chaque phrase,
                    // pas seulement du message. Début = texte,
                    // retour à la ligne, ou après . ! ? …
                    // suivi d'un espace. Remplacements de même
                    // longueur : curseur et brouillon intacts.
                    int selectionStart = replyField.getSelectionStart();
                    int selectionEnd = replyField.getSelectionEnd();
                    boolean sentenceStart = true;
                    boolean changed = false;
                    capitalizingFirstLetter[0] = true;
                    try {
                        for (int i = 0; i < s.length(); i++) {
                            char c = s.charAt(i);
                            if (sentenceStart
                                    && Character.isLetter(c)) {
                                char upper =
                                        Character.toUpperCase(c);
                                if (c != upper) {
                                    s.replace(i, i + 1,
                                            String.valueOf(upper));
                                    changed = true;
                                }
                                sentenceStart = false;
                            } else if (c == '\n') {
                                sentenceStart = true;
                            } else if (c == '.' || c == '!'
                                    || c == '?' || c == '…') {
                                // Pas de majuscule forcée dans
                                // 3.14 ou un nom de domaine :
                                // il faut un espace après, ou
                                // la fin du texte.
                                sentenceStart = i + 1 >= s.length()
                                        || Character.isWhitespace(
                                                s.charAt(i + 1));
                            } else if (!Character.isWhitespace(c)
                                    && c != '"' && c != '«'
                                    && c != '(' && c != '\'') {
                                sentenceStart = false;
                            }
                        }
                    } finally {
                        capitalizingFirstLetter[0] = false;
                    }
                    if (changed) {
                        int length = s.length();
                        int safeStart = Math.max(0,
                                Math.min(selectionStart, length));
                        int safeEnd = Math.max(safeStart,
                                Math.min(selectionEnd, length));
                        replyField.setSelection(safeStart, safeEnd);
                    }
                }
            });

            String[] templateTexts = new String[]{
                    "Merci !", "Ok", "Je te réponds plus tard",
                    "J'arrive", "😂", "👍"
            };
            for (int i = 0; i < templateTexts.length; i++) {
                final String template = templateTexts[i];
                TextView chip = makeText(template, 13, TEXT_PRIMARY, false);
                chip.setPadding(dp(14), dp(8), dp(14), dp(8));
                chip.setBackground(roundBox(SURFACE_DARK, 18));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        replyField.setText(template);
                        replyField.setSelection(replyField.getText().length());
                    }
                });
                LinearLayout.LayoutParams chipLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                chipLp.rightMargin = dp(8);
                templates.addView(chip, chipLp);
            }
            add(container, templatesScroll, 10);

            LinearLayout replyRow = new LinearLayout(this);
            replyRow.setOrientation(LinearLayout.HORIZONTAL);
            replyRow.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            fieldLp.rightMargin = dp(8);
            replyRow.addView(replyField, fieldLp);

            TextView sendCircle = new TextView(this);
            sendCircle.setText("➤");
            sendCircle.setTextColor(Color.BLACK);
            sendCircle.setTextSize(18);
            sendCircle.setTypeface(null, Typeface.BOLD);
            sendCircle.setGravity(Gravity.CENTER);
            sendCircle.setContentDescription(canReplyNow
                    ? "Envoyer la réponse"
                    : "Garder en message en attente");
            GradientDrawable sendBg = new GradientDrawable();
            sendBg.setShape(GradientDrawable.OVAL);
            sendBg.setColor(accentColor);
            sendCircle.setBackground(sendBg);
            sendCircle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String text = replyField.getText().toString().trim();
                    if (text.isEmpty()) {
                        Toast.makeText(MainActivity.this,
                                "Écris un petit mot d'abord !",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!canReplyNow) {
                        // Pas de canal actif : on garde le message
                        // en attente, visible en bulle, il partira
                        // dès que la personne répondra.
                        updateState(conversation, "pendingMessage",
                                text);
                        updateState(conversation, "pendingTime",
                                System.currentTimeMillis());
                        updateState(conversation, "draft", "");
                        toast("Message gardé en attente. Il partira "
                                + "dès que "
                                + displayName(conversation)
                                + " répondra.");
                        ArrayList<Conversation> updatedPending =
                                buildConversations(loadNotifications());
                        for (int i = 0; i < updatedPending.size(); i++) {
                            if (updatedPending.get(i).key
                                    .equals(conversation.key)) {
                                showConversationDialog(
                                        updatedPending.get(i),
                                        "", true,
                                        conversationWasAtBottom(),
                                        conversationScrollY());
                                break;
                            }
                        }
                        return;
                    }
                    boolean sent = sendConversationReply(
                            conversation, replyTarget, text);
                    Toast.makeText(MainActivity.this,
                            sent ? "Réponse transmise à WhatsApp."
                                    : "Canal fermé : continue dans "
                                            + "WhatsApp ou garde un "
                                            + "message en attente.",
                            Toast.LENGTH_SHORT).show();
                    if (sent) {
                        v.performHapticFeedback(
                                HapticFeedbackConstants.KEYBOARD_TAP);
                        addLocalReply(replyTarget, text);
                        updateState(conversation, "draft", "");
                        replyField.setText("");
                        // Rester dans la conversation et afficher
                        // immédiatement la bulle envoyée.
                        ArrayList<Conversation> updated =
                                buildConversations(loadNotifications());
                        for (int i = 0; i < updated.size(); i++) {
                            if (updated.get(i).key.equals(conversation.key)) {
                                // Focus et clavier conservés pour
                                // enchaîner les réponses.
                                showConversationDialog(updated.get(i),
                                        "", true,
                                        conversationWasAtBottom(),
                                        conversationScrollY());
                                break;
                            }
                        }
                    }
                }
            });
            replyRow.addView(sendCircle, new LinearLayout.LayoutParams(
                    dp(48), dp(48)));
            add(container, replyRow, 12);
        }

        if (canReplyNow && !pendingMessage.trim().isEmpty()) {
            LinearLayout pendingBanner = new LinearLayout(this);
            pendingBanner.setOrientation(LinearLayout.HORIZONTAL);
            pendingBanner.setGravity(Gravity.CENTER_VERTICAL);
            pendingBanner.setPadding(dp(12), dp(8), dp(8), dp(8));
            pendingBanner.setBackground(roundBox(
                    Color.rgb(58, 48, 22), 14));
            TextView bannerText = makeText(
                    "⏳ Ton message en attente peut partir "
                            + "maintenant.",
                    13, Color.rgb(255, 204, 128), true);
            pendingBanner.addView(bannerText,
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView sendPendingBtn = makeText("Envoyer", 14,
                    Color.BLACK, true);
            sendPendingBtn.setGravity(Gravity.CENTER);
            sendPendingBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
            sendPendingBtn.setMinHeight(dp(48));
            sendPendingBtn.setBackground(roundBox(accentColor, 12));
            sendPendingBtn.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (sendPendingMessage(conversation)) {
                                ArrayList<Conversation> updated =
                                        buildConversations(
                                                loadNotifications());
                                for (int i = 0;
                                        i < updated.size(); i++) {
                                    if (updated.get(i).key.equals(
                                            conversation.key)) {
                                        showConversationDialog(
                                                updated.get(i), "",
                                                true,
                                                conversationWasAtBottom(),
                                                conversationScrollY());
                                        break;
                                    }
                                }
                            } else {
                                toast("Canal fermé, message "
                                        + "toujours en attente.");
                            }
                        }
                    });
            pendingBanner.addView(sendPendingBtn);
            add(container, pendingBanner, 12);
        }

        if (!canReplyNow) {
            TextView secoursNote = makeText(
                    "Pas de canal de réponse direct pour le moment : "
                            + "Android ne le donne qu'avec une "
                            + "notification active. Continue dans "
                            + "WhatsApp, ou écris un message en "
                            + "attente ci-dessus : il partira dès que "
                            + displayName(conversation)
                            + " répondra.",
                    12, TEXT_SECONDARY, false);
            secoursNote.setGravity(Gravity.CENTER);
            add(container, secoursNote, 8);

            TextView autoToggle = makeText(
                    (pendingAutoSend ? "☑" : "☐")
                            + " Envoyer automatiquement dès que "
                            + "possible",
                    13, pendingAutoSend ? accentColor : TEXT_SECONDARY,
                    true);
            autoToggle.setGravity(Gravity.CENTER);
            autoToggle.setPadding(dp(12), dp(10), dp(12), dp(10));
            autoToggle.setMinHeight(dp(48));
            autoToggle.setBackground(roundBox(SURFACE_DARK, 12));
            autoToggle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean next = !pendingAutoSend;
                    updateState(conversation, "pendingAutoSend", next);
                    toast(next
                            ? "Envoi automatique activé pour cette "
                                    + "conversation."
                            : "Envoi automatique désactivé : je te "
                                    + "demanderai avant d'envoyer.");
                    showConversationDialog(conversation, null,
                            false, true, 0);
                }
            });
            add(container, autoToggle, 12);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        TextView openBtn = makeText(
                canReplyNow ? "Ouvrir WhatsApp"
                        : "Continuer dans WhatsApp",
                14, Color.BLACK, true);
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        openBtn.setBackground(roundBox(accentColor, 12));
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openConversationInWhatsApp(conversation);
            }
        });
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        openLp.rightMargin = dp(8);
        actions.addView(openBtn, openLp);

        TextView menuBtn = makeText("Actions", 14, TEXT_PRIMARY, true);
        menuBtn.setGravity(Gravity.CENTER);
        menuBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        menuBtn.setBackground(roundBox(SURFACE_DARK, 12));
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConversationMenu(conversation);
            }
        });
        actions.addView(menuBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        container.addView(actions);

        container.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(container);
        container.requestApplyInsets();

        if (focusReply && conversationReplyField != null) {
            final EditText fieldToFocus = conversationReplyField;
            fieldToFocus.requestFocus();
            fieldToFocus.post(new Runnable() {
                @Override
                public void run() {
                    fieldToFocus.requestFocus();
                    InputMethodManager imm = (InputMethodManager)
                            getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(fieldToFocus,
                                InputMethodManager.SHOW_IMPLICIT);
                    }
                }
            });
        }

        markConversationRead(conversation);
    }

    private void closeConversation() {
        flushPendingDraft();
        openConversationKey = null;
        lastConversationSignature = 0L;
        visibleConversationKey = null;
        visibleConversationLimit = CONVERSATION_PAGE_SIZE;
        visibleConversationItemCount = 0;
        conversationReplyField = null;
        conversationBubbleScroll = null;
        createInterface();
        lastRenderedSnapshot = "";
        refreshIfChanged();
        updatePermission();
        if (chatsScrollView != null) {
            final ScrollView scrollToRestore = chatsScrollView;
            final int scrollY = savedListScrollY;
            scrollToRestore.post(new Runnable() {
                @Override
                public void run() {
                    scrollToRestore.scrollTo(0, scrollY);
                }
            });
        }
    }

    private void showConversationMenu(final Conversation conversation) {
        final String[] options = new String[]{
                conversation.pinned ? "Désépingler" : "Épingler",
                conversation.archived ? "Désarchiver" : "Archiver localement",
                conversation.todo ? "Marquer comme lu" : "Marquer à répondre",
                "Renommer localement",
                "Importer l'export WhatsApp ici",
                "Supprimer la conversation locale"
        };
        new AlertDialog.Builder(this)
                .setTitle(displayName(conversation))
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            togglePinned(conversation);
                        } else if (which == 1) {
                            toggleArchived(conversation);
                        } else if (which == 2) {
                            if (conversation.todo) {
                                markConversationRead(conversation);
                            } else {
                                updateState(conversation, "manualTodo", true);
                            }
                            lastRenderedSnapshot = "";
                            refreshIfChanged();
                        } else if (which == 3) {
                            renameConversation(conversation);
                        } else if (which == 4) {
                            importChatTargetContact =
                                    conversation.contact;
                            importChatTargetPackage =
                                    conversation.packageName;
                            openChatImportPicker();
                        } else if (which == 5) {
                            confirmDeleteConversation(conversation);
                        }
                    }
                })
                .show();
    }

    private void renameConversation(final Conversation conversation) {
        final EditText input = new EditText(this);
        input.setText(displayName(conversation));
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Nom local")
                .setMessage("Ce nom n'est visible que dans WA Companion.")
                .setView(input)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                updateState(conversation, "nickname",
                                        input.getText().toString().trim());
                                lastRenderedSnapshot = "";
                                refreshIfChanged();
                            }
                        })
                .show();
    }

    private void confirmDeleteConversation(final Conversation conversation) {
        new AlertDialog.Builder(this)
                .setTitle("Supprimer localement ?")
                .setMessage("Cette conversation sera retirée de WA Companion. "
                        + "WhatsApp ne sera pas modifié.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Supprimer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                ArrayList<NotificationItem> before =
                                        loadNotifications();
                                String stateBefore =
                                        loadConversationState().toString();
                                ArrayList<NotificationItem> remaining =
                                        new ArrayList<NotificationItem>();
                                for (int i = 0; i < before.size(); i++) {
                                    NotificationItem item = before.get(i);
                                    if (conversationKey(item)
                                            .equals(conversation.key)) {
                                        WhatsAppNotificationListener.markDeleted(
                                                MainActivity.this,
                                                item.key, item.time);
                                    } else {
                                        remaining.add(item);
                                    }
                                }
                                saveNotifications(remaining);
                                showUndo("Conversation supprimée localement",
                                        before, stateBefore);
                                lastRenderedSnapshot = "";
                                refreshIfChanged();
                            }
                        })
                .show();
    }

    private void togglePinned(Conversation conversation) {
        updateState(conversation, "pinned", !conversation.pinned);
        Toast.makeText(this,
                conversation.pinned ? "Désépinglé" : "Épinglé",
                Toast.LENGTH_SHORT).show();
        lastRenderedSnapshot = "";
        refreshIfChanged();
    }

    private void toggleArchived(Conversation conversation) {
        ArrayList<NotificationItem> before = loadNotifications();
        String stateBefore = loadConversationState().toString();
        updateState(conversation, "archived", !conversation.archived);
        showUndo(conversation.archived
                        ? "Conversation désarchivée"
                        : "Conversation archivée localement",
                before, stateBefore);
        lastRenderedSnapshot = "";
        refreshIfChanged();
    }

    private void showUndo(String message,
                          final ArrayList<NotificationItem> historyBefore,
                          final String stateBefore) {
        if (undoBar == null) return;
        undoText.setText(message);
        undoBar.setVisibility(View.VISIBLE);
        undoBar.setAlpha(0f);
        undoBar.animate().alpha(1f).setDuration(160).start();

        View undoButton = undoBar.findViewWithTag("undoButton");
        if (undoButton != null) {
            undoButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    saveNotifications(historyBefore);
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString(CONVERSATION_STATE, stateBefore)
                            .apply();
                    undoBar.setVisibility(View.GONE);
                    lastRenderedSnapshot = "";
                    refreshIfChanged();
                }
            });
        }
        refreshHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (undoBar != null) {
                    undoBar.setVisibility(View.GONE);
                }
            }
        }, 5000L);
    }

    private ArrayList<Conversation> buildConversations(
            ArrayList<NotificationItem> items) {
        java.util.HashSet<String> activeReplyKeys =
                WhatsAppNotificationListener.activeReplyKeys();
        LinkedHashMap<String, Conversation> map =
                new LinkedHashMap<String, Conversation>();
        for (int i = 0; i < items.size(); i++) {
            NotificationItem item = items.get(i);
            String key = conversationKey(item);
            Conversation conversation = map.get(key);
            if (conversation == null) {
                conversation = new Conversation();
                conversation.key = key;
                conversation.contact = item.contact;
                conversation.packageName = item.packageName;
                map.put(key, conversation);
            }
            conversation.items.add(item);
            if (conversation.replyTarget == null
                    && activeReplyKeys.contains(item.key)) {
                conversation.replyTarget = item;
            }
            if (conversation.latest == null
                    || item.time > conversation.latest.time) {
                conversation.latest = item;
            }
        }

        ArrayList<Conversation> conversations =
                new ArrayList<Conversation>(map.values());
        for (int i = 0; i < conversations.size(); i++) {
            Conversation conversation = conversations.get(i);
            conversation.pinned = stateBoolean(conversation, "pinned", false);
            conversation.archived =
                    stateBoolean(conversation, "archived", false);
            conversation.manualTodo =
                    stateBoolean(conversation, "manualTodo", false);
            conversation.nickname =
                    stateString(conversation, "nickname", "");
            long readTime = stateLong(conversation, "readTime", 0L);
            int unread = 0;
            for (int j = 0; j < conversation.items.size(); j++) {
                NotificationItem item = conversation.items.get(j);
                if (!isOwn(item) && item.time > readTime) {
                    unread++;
                }
            }
            conversation.unreadCount = unread;
            conversation.todo = conversation.manualTodo
                    || (unread > 0 && !isOwn(conversation.latest));
        }

        Collections.sort(conversations, new Comparator<Conversation>() {
            @Override
            public int compare(Conversation left, Conversation right) {
                if (left.pinned != right.pinned) {
                    return left.pinned ? -1 : 1;
                }
                if (left.latest.time == right.latest.time) return 0;
                return left.latest.time > right.latest.time ? -1 : 1;
            }
        });
        return conversations;
    }

    private boolean matchesFilter(Conversation conversation) {
        if ("archived".equals(currentFilter)) {
            return conversation.archived;
        }
        if (conversation.archived) {
            return false;
        }
        if ("todo".equals(currentFilter)) return conversation.todo;
        if ("groups".equals(currentFilter)) return isGroup(conversation);
        if ("pinned".equals(currentFilter)) return conversation.pinned;
        return true;
    }

    private boolean conversationMatchesQuery(
            Conversation conversation, String query) {
        if (normalizeForSearch(displayName(conversation)).contains(query)
                || normalizeForSearch(conversation.contact).contains(query)) {
            return true;
        }
        for (int i = 0; i < conversation.items.size(); i++) {
            NotificationItem item = conversation.items.get(i);
            if (item.normalizedMessage == null) {
                item.normalizedMessage =
                        normalizeForSearch(item.message);
            }
            if (item.normalizedMessage.contains(query)) {
                return true;
            }
        }
        return false;
    }

    private NotificationItem findReplyTarget(Conversation conversation) {
        if (conversation.replyTarget != null) {
            return conversation.replyTarget;
        }
        // Canal par conversation : après un premier envoi, la clé
        // de notification change souvent, mais le PendingIntent de
        // réponse reste réutilisable, comme depuis la notification.
        if (WhatsAppNotificationListener
                .canReplyConversation(conversation.key)) {
            for (int i = 0; i < conversation.items.size(); i++) {
                NotificationItem item = conversation.items.get(i);
                if (!isOwn(item)) {
                    return item;
                }
            }
            return conversation.latest;
        }
        return null;
    }

    // Envoie par le canal de la conversation d'abord (réponses
    // multiples), sinon par la clé de la notification.
    private boolean sendConversationReply(Conversation conversation,
                                          NotificationItem target,
                                          String text) {
        if (WhatsAppNotificationListener.sendReplyConversation(
                this, conversation.key, text)) {
            return true;
        }
        return target != null && WhatsAppNotificationListener
                .sendReply(this, target.key, text);
    }

    private void openConversationInWhatsApp(Conversation conversation) {
        if (!WhatsAppNotificationListener.openConversation(
                this, conversation.key)) {
            openWhatsApp(conversation.packageName);
        }
    }

    // Message en attente : écrit sans canal actif, gardé
    // localement par conversation, envoyé dès qu'une nouvelle
    // notification de la même conversation rouvre le canal.
    private boolean sendPendingMessage(Conversation conversation) {
        String pending = stateString(conversation,
                "pendingMessage", "");
        if (pending.trim().isEmpty()) {
            return false;
        }
        NotificationItem target = findReplyTarget(conversation);
        if (target == null) {
            return false;
        }
        if (!sendConversationReply(conversation, target, pending)) {
            return false;
        }
        updateState(conversation, "pendingMessage", "");
        updateState(conversation, "pendingTime", 0L);
        addLocalReply(target, pending);
        toast("Message en attente envoyé à "
                + displayName(conversation) + ".");
        return true;
    }

    private void checkPendingMessages() {
        checkPendingMessages(buildConversations(loadNotifications()));
    }

    private void checkPendingMessages(
            ArrayList<Conversation> conversations) {
        if (checkingPending || newConversationOpen) {
            return;
        }
        checkingPending = true;
        try {
            for (int i = 0; i < conversations.size(); i++) {
                final Conversation conversation = conversations.get(i);
                String pending = stateString(conversation,
                        "pendingMessage", "");
                if (pending.trim().isEmpty()
                        || findReplyTarget(conversation) == null) {
                    continue;
                }
                if (stateBoolean(conversation, "pendingAutoSend",
                        false)) {
                    if (sendPendingMessage(conversation)) {
                        lastRenderedSnapshot = "";
                    }
                    continue;
                }
                String promptKey = conversation.key + "|"
                        + stateLong(conversation, "pendingTime", 0L);
                if (pendingPrompted.contains(promptKey)
                        || conversation.key.equals(openConversationKey)) {
                    continue;
                }
                pendingPrompted.add(promptKey);
                new AlertDialog.Builder(this)
                        .setTitle("Message en attente prêt")
                        .setMessage(displayName(conversation)
                                + " vient de répondre. Envoyer ton "
                                + "message en attente ?\n\n« "
                                + pending + " »")
                        .setNegativeButton("Plus tard", null)
                        .setPositiveButton("Envoyer",
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(
                                            DialogInterface dialog,
                                            int which) {
                                        if (sendPendingMessage(
                                                conversation)) {
                                            lastRenderedSnapshot = "";
                                            refreshIfChanged();
                                        } else {
                                            toast("Canal fermé, "
                                                    + "message toujours "
                                                    + "en attente.");
                                        }
                                    }
                                })
                        .show();
            }
        } finally {
            checkingPending = false;
        }
    }

    private void markConversationRead(Conversation conversation) {
        long latestIncoming = 0L;
        for (int i = 0; i < conversation.items.size(); i++) {
            NotificationItem item = conversation.items.get(i);
            if (!isOwn(item) && item.time > latestIncoming) {
                latestIncoming = item.time;
            }
        }
        updateState(conversation, "readTime", latestIncoming);
        updateState(conversation, "manualTodo", false);
    }

    private String conversationKey(NotificationItem item) {
        return item.packageName + "|"
                + item.contact.trim().toLowerCase(Locale.ROOT);
    }

    private String displayName(Conversation conversation) {
        return conversation.nickname == null
                || conversation.nickname.trim().isEmpty()
                ? conversation.contact
                : conversation.nickname.trim();
    }

    private boolean isOwn(NotificationItem item) {
        return item.key.startsWith("reply-")
                || item.message.startsWith("Moi : ");
    }

    private boolean isGroup(Conversation conversation) {
        String name = conversation.contact.toLowerCase(Locale.ROOT);
        return name.startsWith("groupe ") || name.startsWith("group ");
    }

    // Brouillon débouncé : écrit après une courte pause de
    // frappe, et forcé à la fermeture/pause pour ne rien perdre.
    private void scheduleDraftSave(Conversation conversation,
                                   String text) {
        pendingDraftConversation = conversation;
        pendingDraftText = text;
        refreshHandler.removeCallbacks(draftSaveTask);
        refreshHandler.postDelayed(draftSaveTask, 600L);
    }

    private void flushPendingDraft() {
        refreshHandler.removeCallbacks(draftSaveTask);
        if (pendingDraftConversation != null
                && pendingDraftText != null) {
            Conversation conversation = pendingDraftConversation;
            String text = pendingDraftText;
            pendingDraftConversation = null;
            pendingDraftText = null;
            updateState(conversation, "draft", text);
        }
    }

    private void cancelPendingDraft() {
        refreshHandler.removeCallbacks(draftSaveTask);
        pendingDraftConversation = null;
        pendingDraftText = null;
    }

    private JSONObject loadConversationState() {
        synchronized (WhatsAppNotificationListener.HISTORY_LOCK) {
            String data = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getString(CONVERSATION_STATE, "{}");
            if (data == null) data = "{}";
            if (cachedConversationState != null
                    && data.equals(cachedStateRaw)) {
                return cachedConversationState;
            }
            try {
                cachedConversationState = new JSONObject(data);
            } catch (JSONException e) {
                cachedConversationState = new JSONObject();
            }
            cachedStateRaw = data;
            return cachedConversationState;
        }
    }

    private void invalidateDataCaches() {
        synchronized (WhatsAppNotificationListener.HISTORY_LOCK) {
            cachedHistoryRaw = null;
            cachedHistoryItems = null;
            cachedStateRaw = null;
            cachedConversationState = null;
            cachedStateFingerprintRaw = null;
        }
        lastAutoBackupFingerprint = "";
    }

    private JSONObject stateFor(Conversation conversation, boolean create) {
        JSONObject all = loadConversationState();
        JSONObject state = all.optJSONObject(conversation.key);
        if (state == null && create) {
            state = new JSONObject();
        }
        return state;
    }

    private boolean stateBoolean(
            Conversation conversation, String key, boolean fallback) {
        JSONObject state = stateFor(conversation, false);
        return state == null ? fallback : state.optBoolean(key, fallback);
    }

    private long stateLong(
            Conversation conversation, String key, long fallback) {
        JSONObject state = stateFor(conversation, false);
        return state == null ? fallback : state.optLong(key, fallback);
    }

    private String stateString(
            Conversation conversation, String key, String fallback) {
        JSONObject state = stateFor(conversation, false);
        return state == null ? fallback : state.optString(key, fallback);
    }

    private void updateState(
            Conversation conversation, String key, Object value) {
        if ("draft".equals(key)
                && pendingDraftConversation != null
                && conversation.key.equals(
                        pendingDraftConversation.key)
                && !String.valueOf(value).equals(pendingDraftText)) {
            // Écriture explicite (envoi, message en attente) :
            // elle remplace le brouillon débouncé en attente.
            cancelPendingDraft();
        }
        try {
            JSONObject all = loadConversationState();
            JSONObject state = all.optJSONObject(conversation.key);
            if (state == null) {
                state = new JSONObject();
            }
            state.put(key, value);
            all.put(conversation.key, state);
            String raw = all.toString();
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(CONVERSATION_STATE, raw)
                    .apply();
            synchronized (WhatsAppNotificationListener.HISTORY_LOCK) {
                cachedStateRaw = raw;
                cachedConversationState = all;
            }
        } catch (JSONException e) {
            // État local ignoré si le JSON est invalide.
        }
    }

    private CharSequence highlight(String text, String rawQuery) {
        if (text == null || rawQuery == null || rawQuery.trim().isEmpty()) {
            return text;
        }
        int index = text.toLowerCase(Locale.ROOT)
                .indexOf(rawQuery.trim().toLowerCase(Locale.ROOT));
        if (index < 0) {
            return text;
        }
        SpannableString spannable = new SpannableString(text);
        spannable.setSpan(
                new ForegroundColorSpan(accentColor),
                index, index + rawQuery.trim().length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannable.setSpan(
                new StyleSpan(Typeface.BOLD),
                index, index + rawQuery.trim().length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return spannable;
    }

    private void updateFilterChips(int todoCount) {
        if (filterChips == null) return;
        String[] labels = new String[]{
                "Tous", "À répondre (" + todoCount + ")",
                "Groupes", "Épinglés", "Archivés"
        };
        String[] values = new String[]{
                "all", "todo", "groups", "pinned", "archived"
        };
        for (int i = 0; i < filterChips.size() && i < labels.length; i++) {
            TextView chip = filterChips.get(i);
            boolean selected = values[i].equals(currentFilter);
            chip.setText(labels[i]);
            chip.setTextColor(selected ? Color.BLACK : TEXT_PRIMARY);
            chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            chip.setBackground(roundBox(
                    selected ? accentColor : SURFACE_DARK, 18));
        }
    }

    private void addLocalReply(NotificationItem original, String text) {
        ArrayList<NotificationItem> items = loadNotifications();

        NotificationItem reply = new NotificationItem();
        reply.key = "reply-" + System.currentTimeMillis();
        reply.contact = original.contact;
        reply.message = "Moi : " + text;
        reply.time = System.currentTimeMillis();
        reply.packageName = original.packageName;

        items.add(0, reply);
        while (items.size() > MAX_HISTORY_ITEMS) {
            items.remove(items.size() - 1);
        }
        saveNotifications(items);

        Conversation conversation = new Conversation();
        conversation.key = conversationKey(original);
        conversation.contact = original.contact;
        conversation.packageName = original.packageName;
        updateState(conversation, "readTime", reply.time);
        updateState(conversation, "manualTodo", false);
    }

    private ArrayList<NotificationItem> loadNotifications() {
        synchronized (WhatsAppNotificationListener.HISTORY_LOCK) {
            return loadNotificationsLocked();
        }
    }

    private ArrayList<NotificationItem> loadNotificationsLocked() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String data = prefs.getString(HISTORY, "[]");
        if (data == null) data = "[]";
        if (cachedHistoryItems != null
                && data.equals(cachedHistoryRaw)) {
            return new ArrayList<NotificationItem>(cachedHistoryItems);
        }
        ArrayList<NotificationItem> items = new ArrayList<>();
        boolean historyChanged = false;
        try {
            JSONArray array = new JSONArray(data);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) {
                    continue;
                }
                NotificationItem item = new NotificationItem();
                item.key = object.optString("key", "");
                item.contact = object.optString("contact", "WhatsApp");
                item.message = object.optString("message", "");
                item.time = object.optLong("time", 0);
                item.packageName = object.optString(
                        "package", "com.whatsapp");
                String cleanedContact = cleanContact(item.contact);
                String cleanedMessage =
                        cleanMessage(cleanedContact, item.message);
                if (!cleanedContact.equals(item.contact)
                        || !cleanedMessage.equals(item.message)) {
                    historyChanged = true;
                }
                item.contact = cleanedContact;
                item.message = cleanedMessage;
                if (isTechnicalStored(item)) {
                    historyChanged = true;
                    continue;
                }
                items.add(item);
            }
        } catch (JSONException e) {
            // Historique invalide : liste vide.
        }
        if (historyChanged) {
            saveNotificationsLocked(items);
        } else {
            cachedHistoryRaw = data;
            cachedHistoryItems =
                    new ArrayList<NotificationItem>(items);
        }
        return items;
    }

    private void saveNotifications(ArrayList<NotificationItem> items) {
        synchronized (WhatsAppNotificationListener.HISTORY_LOCK) {
            saveNotificationsLocked(items);
        }
    }

    private void saveNotificationsLocked(ArrayList<NotificationItem> items) {
        JSONArray array = new JSONArray();
        for (int i = 0; i < items.size(); i++) {
            NotificationItem item = items.get(i);
            JSONObject object = new JSONObject();
            try {
                object.put("key", item.key);
                object.put("contact", item.contact);
                object.put("message", item.message);
                object.put("time", item.time);
                object.put("package", item.packageName);
                array.put(object);
            } catch (JSONException e) {
                // Élément invalide ignoré.
            }
        }
        String raw = array.toString();
        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit()
                .putString(HISTORY, raw)
                .apply();
        cachedHistoryRaw = raw;
        cachedHistoryItems = new ArrayList<NotificationItem>(items);
    }

    private void confirmDelete(final NotificationItem item) {
        new AlertDialog.Builder(this)
                .setTitle("Retirer de WA Companion ?")
                .setMessage(
                        "Cette notification sera retirée de l'historique local. "
                                + "WhatsApp ne sera pas modifié.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Retirer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                ArrayList<NotificationItem> items =
                                        loadNotifications();
                                ArrayList<NotificationItem> remaining =
                                        new ArrayList<>();

                                for (int i = 0; i < items.size(); i++) {
                                    NotificationItem current = items.get(i);
                                    boolean same;

                                    if (item.key != null && !item.key.isEmpty()) {
                                        same = item.key.equals(current.key);
                                    } else {
                                        same = item.contact.equals(current.contact)
                                                && item.time == current.time;
                                    }

                                    if (!same) {
                                        remaining.add(current);
                                    }
                                }

                                WhatsAppNotificationListener.markDeleted(
                                        MainActivity.this, item.key, item.time);
                                saveNotifications(remaining);
                                lastRenderedSnapshot = "";
                                refreshIfChanged();
                            }
                        })
                .show();
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(this)
                .setTitle("Effacer tout l'historique ?")
                .setMessage(
                        "Toutes les notifications enregistrées dans WA Companion "
                                + "seront supprimées. WhatsApp ne sera pas modifié.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Effacer",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                ArrayList<NotificationItem> current =
                                        loadNotifications();
                                for (int i = 0; i < current.size(); i++) {
                                    NotificationItem old = current.get(i);
                                    WhatsAppNotificationListener.markDeleted(
                                            MainActivity.this, old.key, old.time);
                                }
                                saveNotifications(
                                        new ArrayList<NotificationItem>());
                                getSharedPreferences(PREFS, MODE_PRIVATE)
                                        .edit()
                                        .remove(CONVERSATION_STATE)
                                        .apply();
                                invalidateDataCaches();
                                lastRenderedSnapshot = "";
                                refreshIfChanged();

                                Toast.makeText(
                                        MainActivity.this,
                                        "Historique effacé",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .show();
    }

    private void updatePermission() {
        if (permissionBanner == null) {
            return;
        }

        boolean enabled = hasNotificationAccess();

        permissionBanner.setVisibility(
                enabled ? View.GONE : View.VISIBLE);

        if (settingsPermStatus != null) {
            settingsPermStatus.setText(
                    enabled
                            ? "Autorisation activée. WA Companion peut lire les notifications."
                            : "Autorisation désactivée. Active-la pour recevoir les notifications.");

            settingsPermStatus.setTextColor(
                    enabled ? accentColor : DANGER_RED);
        }
    }

    private void openNotificationSettings() {
        try {
            Intent intent = new Intent(
                    Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Impossible d'ouvrir les réglages Android.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    // ----------------------------------------------------------
    // Nouvelle conversation (1.7)
    // WA Companion ne peut ni lister les contacts WhatsApp ni
    // envoyer un premier message tout seul : Android ne donne que
    // les notifications. On démarre donc l'échange dans WhatsApp
    // via un lien wa.me ; dès que la personne répond, sa réponse
    // arrive en notification et la conversation apparaît ici.
    // ----------------------------------------------------------

    private void showNewConversationScreen() {
        if (openConversationKey == null && !newConversationOpen) {
            if (searchInput != null) {
                savedSearchQuery = searchInput.getText().toString();
            }
            if (chatsScrollView != null) {
                savedListScrollY = chatsScrollView.getScrollY();
            }
            newConversationReturnTab = currentTab;
        }
        newConversationOpen = true;

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(BG_DARK);
        container.setPadding(dp(16), dp(16), dp(16), dp(14));
        container.setOnApplyWindowInsetsListener(
                new View.OnApplyWindowInsetsListener() {
                    @Override
                    public WindowInsets onApplyWindowInsets(
                            View v, WindowInsets insets) {
                        v.setPadding(dp(16),
                                dp(16) + insets.getSystemWindowInsetTop(),
                                dp(16),
                                dp(14) + insets.getSystemWindowInsetBottom());
                        return insets;
                    }
                });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView backBtn = makeText("←", 22, TEXT_SECONDARY, true);
        backBtn.setPadding(dp(6), dp(6), dp(14), dp(6));
        backBtn.setMinHeight(dp(48));
        backBtn.setGravity(Gravity.CENTER_VERTICAL);
        backBtn.setContentDescription("Retour");
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeNewConversationScreen();
            }
        });
        header.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(makeText(
                "Nouvelle conversation", 19, TEXT_PRIMARY, true));
        titleCol.addView(makeText(
                "Écrire à quelqu'un sans attendre une notification",
                12, TEXT_SECONDARY, false));
        header.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        add(container, header, 14);

        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        container.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        infoCard.setBackground(roundBox(WA_GREEN_PILL, 16));
        infoCard.addView(makeText(
                "Comment ça marche", 14, TEXT_PRIMARY, true));
        TextView infoText = makeText(
                "WA Companion ne peut pas envoyer le premier message "
                        + "tout seul : Android ne lui donne que les "
                        + "notifications reçues. Ici, WhatsApp s'ouvre "
                        + "avec la conversation prête à envoyer. Dès "
                        + "que la personne te répond, sa réponse "
                        + "arrivera en notification et la conversation "
                        + "apparaîtra dans WA Companion.",
                13, TEXT_PRIMARY, false);
        infoText.setPadding(0, dp(6), 0, 0);
        infoCard.addView(infoText);
        add(page, infoCard, 18);

        add(page, makeText("Numéro de téléphone", 14,
                TEXT_PRIMARY, true), 6);
        newConvNumberInput = new EditText(this);
        newConvNumberInput.setSingleLine(true);
        newConvNumberInput.setInputType(InputType.TYPE_CLASS_PHONE);
        newConvNumberInput.setBackground(roundBox(SURFACE_DARK, 14));
        newConvNumberInput.setTextColor(TEXT_PRIMARY);
        newConvNumberInput.setHintTextColor(TEXT_SECONDARY);
        newConvNumberInput.setHint("+33 6 12 34 56 78");
        newConvNumberInput.setTextSize(16);
        newConvNumberInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        newConvNumberInput.setMinHeight(dp(52));
        if (newConvNumberDraft != null
                && !newConvNumberDraft.isEmpty()) {
            newConvNumberInput.setText(newConvNumberDraft);
            newConvNumberInput.setSelection(
                    newConvNumberDraft.length());
        }
        add(page, newConvNumberInput, 6);
        add(page, makeText(
                "Format international conseillé (+33...). "
                        + "Un numéro français en 06 / 07 est aussi "
                        + "accepté.",
                12, TEXT_SECONDARY, false), 12);

        Button pickBtn = new Button(this);
        pickBtn.setText("👤  Choisir un contact");
        pickBtn.setAllCaps(false);
        pickBtn.setTextSize(15);
        pickBtn.setTextColor(TEXT_PRIMARY);
        pickBtn.setBackground(roundBox(SURFACE_DARK, 14));
        pickBtn.setMinHeight(dp(52));
        pickBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveNewConversationDrafts();
                pickContactPhone();
            }
        });
        add(page, pickBtn, 18);

        add(page, makeText("Message (optionnel)", 14,
                TEXT_PRIMARY, true), 6);
        newConvMessageInput = new EditText(this);
        newConvMessageInput.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        newConvMessageInput.setBackground(roundBox(SURFACE_DARK, 14));
        newConvMessageInput.setTextColor(TEXT_PRIMARY);
        newConvMessageInput.setHintTextColor(TEXT_SECONDARY);
        newConvMessageInput.setHint("Salut ! ...");
        newConvMessageInput.setTextSize(15);
        newConvMessageInput.setMinLines(3);
        newConvMessageInput.setGravity(Gravity.TOP);
        newConvMessageInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (newConvMessageDraft != null
                && !newConvMessageDraft.isEmpty()) {
            newConvMessageInput.setText(newConvMessageDraft);
            newConvMessageInput.setSelection(
                    newConvMessageDraft.length());
        }
        add(page, newConvMessageInput, 18);

        Button openBtn = new Button(this);
        openBtn.setText("Ouvrir dans WhatsApp");
        openBtn.setAllCaps(false);
        openBtn.setTextSize(16);
        openBtn.setTypeface(null, Typeface.BOLD);
        openBtn.setTextColor(Color.BLACK);
        openBtn.setBackground(roundBox(WA_GREEN_LIGHT, 16));
        openBtn.setMinHeight(dp(56));
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveNewConversationDrafts();
                openWhatsAppChat(newConvNumberDraft,
                        newConvMessageDraft);
            }
        });
        add(page, openBtn, 12);

        add(page, makeText(
                "Aucun numéro n'est enregistré ni envoyé par "
                        + "WA Companion : le lien wa.me est simplement "
                        + "ouvert dans WhatsApp.",
                12, TEXT_SECONDARY, false), 4);

        setContentView(container);
        container.requestApplyInsets();
        if (newConvNumberDraft == null
                || newConvNumberDraft.isEmpty()) {
            newConvNumberInput.requestFocus();
        }
    }

    private void saveNewConversationDrafts() {
        if (newConvNumberInput != null) {
            newConvNumberDraft =
                    newConvNumberInput.getText().toString();
        }
        if (newConvMessageInput != null) {
            newConvMessageDraft =
                    newConvMessageInput.getText().toString();
        }
    }

    private void closeNewConversationScreen() {
        saveNewConversationDrafts();
        newConversationOpen = false;
        newConvNumberInput = null;
        newConvMessageInput = null;
        currentTab = newConversationReturnTab;
        createInterface();
        lastRenderedSnapshot = "";
        refreshIfChanged();
        updatePermission();
        if (currentTab == 0 && chatsScrollView != null) {
            final ScrollView scrollToRestore = chatsScrollView;
            final int scrollY = savedListScrollY;
            scrollToRestore.post(new Runnable() {
                @Override
                public void run() {
                    scrollToRestore.scrollTo(0, scrollY);
                }
            });
        }
    }

    // Choisir un numéro dans les contacts du téléphone, sans
    // permission contacts : Android renvoie uniquement le numéro
    // choisi par l'utilisateur.
    private void pickContactPhone() {
        try {
            Intent intent = new Intent(Intent.ACTION_PICK,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
            startActivityForResult(intent, REQUEST_PICK_PHONE);
        } catch (Exception e) {
            toast("Impossible d'ouvrir les contacts. "
                    + "Tape le numéro à la main.");
        }
    }

    // Renvoie {numéro, nom} du contact choisi, ou null.
    private String[] readPickedPhone(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone
                                    .DISPLAY_NAME},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                String number = cursor.getString(0);
                String name = cursor.getString(1);
                return new String[]{
                        number == null ? "" : number.trim(),
                        name == null ? "" : name.trim()};
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return null;
    }

    // Nettoie un numéro pour wa.me : chiffres uniquement, indicatif
    // pays sans + ni 00. Un numéro français national (06/07...)
    // devient 33... Renvoie null si le numéro semble invalide.
    private String cleanPhoneForWaMe(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        boolean international = value.startsWith("+");
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        String number = digits.toString();
        if (!international && number.startsWith("00")) {
            number = number.substring(2);
            international = true;
        }
        if (!international && number.length() == 10
                && number.startsWith("0")) {
            // Numéro français national : 06 12 34 56 78 -> 33612345678
            number = "33" + number.substring(1);
        }
        if (number.length() < 8 || number.length() > 15
                || number.startsWith("0")) {
            return null;
        }
        return number;
    }

    private void openWhatsAppChat(String rawNumber, String message) {
        String number = cleanPhoneForWaMe(rawNumber);
        if (number == null) {
            toast("Numéro invalide. Exemple : +33 6 12 34 56 78");
            if (newConvNumberInput != null) {
                newConvNumberInput.requestFocus();
            }
            return;
        }
        Uri.Builder builder = new Uri.Builder()
                .scheme("https")
                .authority("wa.me")
                .appendPath(number);
        String text = message == null ? "" : message.trim();
        if (!text.isEmpty()) {
            builder.appendQueryParameter("text", text);
        }
        Uri uri = builder.build();

        // WhatsApp d'abord, puis WhatsApp Business, puis le
        // navigateur en dernier recours.
        String[] packages = new String[]{
                "com.whatsapp", "com.whatsapp.w4b", null};
        for (int i = 0; i < packages.length; i++) {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                if (packages[i] != null) {
                    intent.setPackage(packages[i]);
                }
                startActivity(intent);
                toast("Conversation prête dans WhatsApp. "
                        + "Dès que la personne répond, elle "
                        + "apparaîtra ici.");
                return;
            } catch (Exception e) {
                // On essaie le repli suivant.
            }
        }
        toast("Impossible d'ouvrir WhatsApp. "
                + "Vérifie qu'il est installé.");
    }

    private void openWhatsApp() {
        openWhatsApp(null);
    }

    private void openWhatsApp(String preferredPackage) {
        Intent intent = null;
        if (preferredPackage != null && !preferredPackage.isEmpty()) {
            intent = getPackageManager()
                    .getLaunchIntentForPackage(preferredPackage);
        }
        if (intent == null) {
            intent = getPackageManager()
                    .getLaunchIntentForPackage("com.whatsapp");
        }
        if (intent == null) {
            intent = getPackageManager()
                    .getLaunchIntentForPackage("com.whatsapp.w4b");
        }

        if (intent != null) {
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(
                        this,
                        "Impossible d'ouvrir WhatsApp.",
                        Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(
                    this,
                    "WhatsApp n'est pas installé.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private TextView makeText(
            String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(
                null, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private TextView makeTopChip(
            String text, int backgroundColor, int textColor) {
        TextView view = makeText(text, 12, textColor, false);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), dp(10), dp(14), dp(10));
        view.setMinHeight(dp(48));
        view.setBackground(roundBox(backgroundColor, 18));
        return view;
    }

    private void add(LinearLayout parent, View child, int bottomMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(bottomMargin);
        parent.addView(child, params);
    }

    private GradientDrawable roundBox(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    private String cleanContact(String contact) {
        if (contact == null || contact.trim().isEmpty()) {
            return "WhatsApp";
        }
        String cleaned = contact.trim();
        // Exemple WhatsApp : "Groupe classe (2 messages) : Mirko"
        cleaned = cleaned.replaceFirst(
                "\\s*\\(\\d+ messages?\\)\\s*:.*$", "");
        cleaned = cleaned.replaceFirst(
                "\\s*\\(\\d+ messages?\\)\\s*$", "");
        return cleaned.trim().isEmpty() ? "WhatsApp" : cleaned.trim();
    }

    private String cleanMessage(String contact, String message) {
        if (message == null) return "";
        String[] lines = message.split("\n", -1);
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            String prefix = contact + " : ";
            String shortPrefix = contact + ": ";
            if (line.startsWith(prefix)) {
                line = line.substring(prefix.length()).trim();
            } else if (line.startsWith(shortPrefix)) {
                line = line.substring(shortPrefix.length()).trim();
            }
            if (!line.isEmpty()) {
                if (cleaned.length() > 0) cleaned.append("\n");
                cleaned.append(line);
            }
        }
        return cleaned.toString();
    }

    private boolean isTechnicalStored(NotificationItem item) {
        String contact = item.contact.toLowerCase(Locale.ROOT);
        String message = item.message.toLowerCase(Locale.ROOT).trim();
        if ("whatsapp".equals(contact)
                && (message.startsWith("recherche de nouveaux")
                || message.startsWith("checking for new messages")
                || message.contains("whatsapp web"))) {
            return true;
        }
        return (contact.startsWith("suppression de la discussion")
                || contact.startsWith("deleting chat"))
                && message.matches("\\d+\\s*%");
    }

    private String getInitials(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "W";
        }

        String[] parts = name.trim().split("\\s+");

        String lowerName = name.trim().toLowerCase(Locale.ROOT);
        if (parts.length == 1
                || lowerName.startsWith("groupe ")
                || lowerName.startsWith("group ")) {
            return firstLetter(parts[0]);
        }

        return firstLetter(parts[0]) + firstLetter(parts[parts.length - 1]);
    }

    private int getAvatarColor(String name) {
        if (name == null) {
            name = "";
        }

        int idx = Math.abs(name.hashCode() % 5);

        if (idx == 1) return Color.rgb(30, 136, 229);
        if (idx == 2) return Color.rgb(142, 36, 170);
        if (idx == 3) return Color.rgb(216, 27, 96);
        if (idx == 4) return Color.rgb(244, 81, 30);

        return Color.rgb(67, 160, 71);
    }

    private String formatTime(long time) {
        if (time <= 0) {
            return "";
        }

        Calendar now = Calendar.getInstance();
        Calendar msgCal = Calendar.getInstance();
        msgCal.setTimeInMillis(time);

        boolean sameDay = now.get(Calendar.YEAR)
                == msgCal.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR)
                == msgCal.get(Calendar.DAY_OF_YEAR);

        SimpleDateFormat format = new SimpleDateFormat(
                sameDay ? "HH:mm" : "dd/MM HH:mm",
                Locale.getDefault());

        return format.format(new Date(time));
    }

    private String formatFullTime(long time) {
        if (time <= 0) {
            return "date inconnue";
        }
        SimpleDateFormat format = new SimpleDateFormat(
                "dd/MM/yyyy 'à' HH:mm", Locale.getDefault());
        return format.format(new Date(time));
    }

    private String normalizeForSearch(String value) {
        if (value == null) return "";
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD);
        normalized = normalized.replaceAll("\\p{M}", "");
        return normalized.toLowerCase(Locale.ROOT).trim();
    }

    private String firstLetter(String value) {
        if (value == null || value.isEmpty()) return "W";
        int end = Character.charCount(value.codePointAt(0));
        return value.substring(0, end).toUpperCase(Locale.getDefault());
    }

    private static class Conversation {
        String key = "";
        String contact = "WhatsApp";
        String packageName = "com.whatsapp";
        String nickname = "";
        ArrayList<NotificationItem> items =
                new ArrayList<NotificationItem>();
        NotificationItem latest;
        boolean pinned = false;
        boolean archived = false;
        boolean manualTodo = false;
        boolean todo = false;
        int unreadCount = 0;
        NotificationItem replyTarget = null;
    }

    private static class NotificationItem {
        String key = "";
        String contact = "WhatsApp";
        String message = "";
        long time = 0;
        String packageName = "com.whatsapp";
        String normalizedMessage = null;
    }
}
