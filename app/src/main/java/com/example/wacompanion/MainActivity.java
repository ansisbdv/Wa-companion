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
    // attente (oui/non), chips proposées et phrases incomprises.
    // Tout reste local, borné, sans contenu WhatsApp.
    private static final String WA_BOT_CHAT = "wa_bot_chat";
    private static final String WA_BOT_PENDING = "wa_bot_pending";
    private static final String WA_BOT_CHIPS = "wa_bot_chips";
    private static final String WA_BOT_UNKNOWN = "wa_bot_unknown";
    private static final String WA_BOT_VARIANT = "wa_bot_variant";
    private static final int BOT_BG = Color.rgb(16, 12, 34);
    private static final int BOT_SURFACE = Color.rgb(34, 27, 64);
    private static final int BOT_ACCENT = Color.rgb(0, 229, 255);
    private static final long REFRESH_INTERVAL_MS = 1000L;
    private static final int REQUEST_IMPORT_FILE = 4101;
    private static final int REQUEST_PICK_PHONE = 4102;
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
    private String lastConversationSignature = "";
    private EditText conversationReplyField;
    private ScrollView botScrollView;
    private View botChatCardView;
    private EditText botCommandInputView;
    private String botDraftText = "";
    private boolean botFocusInput = false;
    private ScrollView conversationBubbleScroll;
    // Écran « Nouvelle conversation » (1.7) : démarrer un échange
    // via WhatsApp, sans attendre une notification entrante.
    private boolean newConversationOpen = false;
    private int newConversationReturnTab = 0;
    private EditText newConvNumberInput;
    private EditText newConvMessageInput;
    private String newConvNumberDraft = "";
    private String newConvMessageDraft = "";

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private String lastRenderedSnapshot = "";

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
        super.onPause();
        refreshHandler.removeCallbacks(autoRefreshTask);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        refreshHandler.removeCallbacks(autoRefreshTask);
    }

    private void refreshIfChanged() {
        ArrayList<NotificationItem> items = loadNotifications();

        String query = "";
        if (searchInput != null) {
            query = normalizeForSearch(searchInput.getText().toString());
        }

        StringBuilder snapshotBuilder = new StringBuilder();
        snapshotBuilder.append(query).append("|");
        snapshotBuilder.append(currentFilter).append("|");
        snapshotBuilder.append(accentColor).append("|");
        snapshotBuilder.append(discreetMode).append("|");
        snapshotBuilder.append(snapshotStateString()).append("|");

        for (NotificationItem item : items) {
            snapshotBuilder.append(item.key).append("|");
            snapshotBuilder.append(item.contact).append("|");
            snapshotBuilder.append(item.message).append("|");
            snapshotBuilder.append(item.time).append("|");
            snapshotBuilder.append(
                    WhatsAppNotificationListener.canReply(item.key)
            ).append(";");
        }

        String snapshot = snapshotBuilder.toString();
        if (snapshot.equals(lastRenderedSnapshot)) {
            return;
        }

        lastRenderedSnapshot = snapshot;
        displayNotifications();
        if (currentTab == 1) {
            rebuildBotView();
        }
        refreshOpenConversationIfNeeded(items);
    }

    // État local sans les brouillons : taper une réponse ne doit pas
    // déclencher une reconstruction à chaque caractère.
    private String snapshotStateString() {
        try {
            JSONObject all = loadConversationState();
            java.util.Iterator<String> keys = all.keys();
            while (keys.hasNext()) {
                JSONObject state = all.optJSONObject(keys.next());
                if (state != null) {
                    state.remove("draft");
                }
            }
            return all.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private String conversationSignature(Conversation conversation) {
        StringBuilder builder = new StringBuilder();
        builder.append(displayName(conversation)).append("|");
        builder.append(conversation.pinned).append("|");
        builder.append(conversation.archived).append("|");
        builder.append(accentColor).append("|");
        builder.append(discreetMode).append("|");
        for (int i = 0; i < conversation.items.size(); i++) {
            NotificationItem item = conversation.items.get(i);
            builder.append(item.key).append("|");
            builder.append(item.message).append("|");
            builder.append(item.time).append("|");
            builder.append(
                    WhatsAppNotificationListener.canReply(item.key)
            ).append(";");
        }
        return builder.toString();
    }

    // Nouveau message pendant que la conversation est ouverte :
    // on reconstruit les bulles sans perdre saisie ni focus.
    private void refreshOpenConversationIfNeeded(
            ArrayList<NotificationItem> items) {
        if (openConversationKey == null) {
            return;
        }
        ArrayList<Conversation> conversations = buildConversations(items);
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
                .equals(lastConversationSignature)) {
            return;
        }
        String preservedText = conversationReplyField == null
                ? null : conversationReplyField.getText().toString();
        boolean hadFocus = conversationReplyField != null
                && conversationReplyField.hasFocus();
        boolean wasAtBottom = true;
        int scrollY = 0;
        if (conversationBubbleScroll != null
                && conversationBubbleScroll.getChildCount() > 0) {
            scrollY = conversationBubbleScroll.getScrollY();
            int contentHeight =
                    conversationBubbleScroll.getChildAt(0).getHeight();
            int visibleBottom = scrollY
                    + conversationBubbleScroll.getHeight();
            wasAtBottom = contentHeight - visibleBottom < dp(80);
        }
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
                lastRenderedSnapshot = "";
                refreshIfChanged();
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

    // WA-Bot : mini IA locale faite de règles, visible dans l'app.
    // Elle analyse uniquement les compteurs déjà présents sur le
    // téléphone et n'envoie aucune donnée sur internet.
    private void rebuildBotView() {
        if (botTabContainer == null) {
            return;
        }
        if (botCommandInputView != null
                && botCommandInputView.hasFocus()) {
            botFocusInput = true;
        }
        botTabContainer.removeAllViews();

        ArrayList<NotificationItem> items = loadNotifications();
        ArrayList<Conversation> conversations = buildConversations(items);

        int todoCount = 0;
        int groupCount = 0;
        int archivedCount = 0;
        int pinnedCount = 0;
        int localReplies = 0;
        int bigBubbles = 0;
        Conversation oldestTodo = null;
        for (int i = 0; i < conversations.size(); i++) {
            Conversation conversation = conversations.get(i);
            if (conversation.todo && !conversation.archived) {
                todoCount++;
                if (oldestTodo == null
                        || conversation.latest.time
                                < oldestTodo.latest.time) {
                    oldestTodo = conversation;
                }
            }
            if (isGroup(conversation)) groupCount++;
            if (conversation.archived) archivedCount++;
            if (conversation.pinned) pinnedCount++;
        }
        for (int i = 0; i < items.size(); i++) {
            NotificationItem item = items.get(i);
            if (isOwn(item)) localReplies++;
            if (item.message.length() > 500
                    || countLines(item.message) >= 4) {
                bigBubbles++;
            }
        }
        final int duplicateCount = countExactDuplicates(items);
        boolean permissionEnabled = hasNotificationAccess();
        long autoBackupTime = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getLong(AUTO_BACKUP_TIME, 0);

        String observation = "Analyse locale : " + conversations.size()
                + " conversations, " + todoCount + " à répondre, "
                + duplicateCount + " doublon(s), "
                + bigBubbles + " grosse(s) bulle(s).";
        logBotObservation(observation);

        ScrollView scroll = new ScrollView(this);
        botScrollView = scroll;
        scroll.setBackgroundColor(BOT_BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BOT_BG);
        page.setPadding(dp(16), dp(16), dp(16), dp(28));
        scroll.addView(page);
        botTabContainer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout hero = botCard();
        LinearLayout heroRow = new LinearLayout(this);
        heroRow.setOrientation(LinearLayout.HORIZONTAL);
        heroRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView avatar = makeText("🤖", 48, Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable avatarBg = new GradientDrawable();
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setColor(Color.rgb(124, 77, 255));
        avatar.setBackground(avatarBg);
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(
                dp(96), dp(96));
        avatarLp.rightMargin = dp(14);
        heroRow.addView(avatar, avatarLp);

        LinearLayout heroText = new LinearLayout(this);
        heroText.setOrientation(LinearLayout.VERTICAL);
        heroText.addView(makeText("WA-Bot", 32, TEXT_PRIMARY, true));
        heroText.addView(makeText(
                botMood(permissionEnabled, todoCount, duplicateCount),
                15, BOT_ACCENT, true));
        heroText.addView(makeText(
                "Mini IA faite de code, avec un seul but : "
                        + "améliorer WA Companion.",
                13, TEXT_SECONDARY, false));
        heroRow.addView(heroText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(heroRow);
        add(hero, makeText(
                "WA-Bot réfléchit en local, sur ton téléphone. "
                        + "Aucune conversation n'est envoyée sur internet.",
                12, TEXT_SECONDARY, false), 0);
        add(page, hero, 16);
        add(page, buildBotChatCard(todoCount, duplicateCount), 16);

        int healthScore = botHealthScore(permissionEnabled, todoCount,
                duplicateCount, bigBubbles, autoBackupTime);
        int botXp = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(WA_BOT_XP, 0);
        int botLevel = botXp / 50 + 1;
        LinearLayout dashboard = botCard();
        add(dashboard, makeText(
                "Tableau de bord WA-Bot", 16, TEXT_PRIMARY, true), 8);
        add(dashboard, makeText(
                "Santé de l'app : " + healthScore + "/100",
                26, BOT_ACCENT, true), 6);
        add(dashboard, makeText(
                healthScore >= 85
                        ? "État excellent. Je surveille, tu respires."
                        : healthScore >= 60
                                ? "État correct, avec quelques réglages "
                                        + "à faire ci-dessous."
                                : "État à améliorer : suis mes actions "
                                        + "priorisées, je te guide.",
                13, TEXT_SECONDARY, false), 8);
        add(dashboard, makeText(
                "Niveau WA-Bot : " + botLevel + " • " + botXp
                        + " XP • encore " + (50 - (botXp % 50))
                        + " XP avant le niveau " + (botLevel + 1),
                14, TEXT_PRIMARY, true), 0);
        add(page, dashboard, 16);

        LinearLayout analysis = botCard();
        add(analysis, makeText(
                "Mon analyse du moment", 16, TEXT_PRIMARY, true), 8);
        add(analysis, makeText(
                "• " + conversations.size() + " conversations locales, "
                        + items.size() + " éléments mémorisés\n"
                        + "• " + todoCount + " à répondre • "
                        + groupCount + " groupe(s)\n"
                        + "• " + pinnedCount + " épinglée(s) • "
                        + archivedCount + " archivée(s)\n"
                        + "• " + localReplies + " réponses envoyées "
                        + "depuis WA Companion\n"
                        + "• " + duplicateCount + " doublon(s) évident(s) • "
                        + bigBubbles + " grosse(s) bulle(s)\n"
                        + "• Version installée : "
                        + installedVersionName() + "\n"
                        + "• Sauvegarde automatique : "
                        + (autoBackupTime > 0
                                ? formatFullTime(autoBackupTime)
                                : "pas encore faite"),
                14, TEXT_SECONDARY, false), 0);
        if (oldestTodo != null) {
            String who = discreetMode
                    ? "une conversation masquée"
                    : displayName(oldestTodo);
            add(analysis, makeText(
                    "Plus ancienne attente : " + who + ", depuis le "
                            + formatFullTime(oldestTodo.latest.time) + ".",
                    13, accentColor, true), 0);
        }
        add(page, analysis, 16);

        LinearLayout adviceCard = botCard();
        add(adviceCard, makeText(
                "Conseil de WA-Bot", 16, TEXT_PRIMARY, true), 8);
        add(adviceCard, makeText(currentBotAdvice(), 14,
                TEXT_SECONDARY, false), 12);
        adviceCard.addView(botButton(
                "Demander un autre conseil à WA-Bot", true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        SharedPreferences prefs = getSharedPreferences(
                                PREFS, MODE_PRIVATE);
                        int next = prefs.getInt(WA_BOT_ADVICE_INDEX, 0) + 1;
                        prefs.edit().putInt(WA_BOT_ADVICE_INDEX, next)
                                .apply();
                        gainBotXp(2);
                        logBotObservation(
                                "Conseil demandé par Vioue.");
                        setBotResponse("💡 " + currentBotAdvice());
                        botFocusInput = true;
                        rebuildBotView();
                    }
                }), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(page, adviceCard, 16);


        LinearLayout ideas = botCard();
        add(ideas, makeText(
                "Mes idées pour améliorer ton usage", 16,
                TEXT_PRIMARY, true), 4);
        add(ideas, makeText(
                "Je propose, tu décides. Chaque bouton fait "
                        + "vraiment l'action annoncée.",
                12, TEXT_SECONDARY, false), 12);

        if (!permissionEnabled) {
            addBotSuggestion(ideas,
                    "Je ne peux pas lire les nouvelles notifications.",
                    "Active l'accès aux notifications pour que je puisse "
                            + "travailler avec des données fraîches.",
                    "Activer l'accès", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openNotificationSettings();
                        }
                    });
        }
        if (todoCount > 0) {
            addBotSuggestion(ideas,
                    "Tu as " + todoCount + " conversation(s) à répondre.",
                    "Commence par la plus ancienne, puis archive ce qui "
                            + "est terminé pour garder la liste claire.",
                    "Voir les conversations à répondre",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            currentFilter = "todo";
                            switchTab(0);
                            lastRenderedSnapshot = "";
                            refreshIfChanged();
                        }
                    });
        }
        if (duplicateCount > 0) {
            addBotSuggestion(ideas,
                    "J'ai repéré " + duplicateCount
                            + " doublon(s) évident(s).",
                    "Ce sont des éléments strictement identiques. "
                            + "Je peux les retirer de l'historique local, "
                            + "sans toucher à WhatsApp.",
                    "Nettoyer les doublons",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            confirmCleanDuplicates();
                        }
                    });
        }
        if (bigBubbles > 0) {
            addBotSuggestion(ideas,
                    bigBubbles + " grosse(s) bulle(s) multi-lignes "
                            + "rendent la relecture plus lourde.",
                    "C'est souvent WhatsApp qui regroupe plusieurs "
                            + "messages dans une seule notification. "
                            + "Une prochaine amélioration pourra les "
                            + "séparer en bulles distinctes.",
                    "Voir les groupes", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            currentFilter = "groups";
                            switchTab(0);
                            lastRenderedSnapshot = "";
                            refreshIfChanged();
                        }
                    });
        }
        if (groupCount > 0 && pinnedCount == 0) {
            addBotSuggestion(ideas,
                    "Tu suis " + groupCount + " groupe(s), "
                            + "mais rien n'est épinglé.",
                    "Épingle les conversations importantes avec un "
                            + "appui long : elles resteront en haut.",
                    "Voir les groupes", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            currentFilter = "groups";
                            switchTab(0);
                            lastRenderedSnapshot = "";
                            refreshIfChanged();
                        }
                    });
        }
        if (!discreetMode) {
            addBotSuggestion(ideas,
                    "Les aperçus de messages sont visibles.",
                    "Le mode discret masque les aperçus quand "
                            + "quelqu'un regarde ton écran.",
                    "Activer le mode discret",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            getSharedPreferences(PREFS, MODE_PRIVATE)
                                    .edit()
                                    .putBoolean("discreet_mode", true)
                                    .apply();
                            discreetMode = true;
                            logBotObservation(
                                    "Mode discret activé sur mon conseil.");
                            recreate();
                        }
                    });
        }
        addBotSuggestion(ideas,
                "Une nouvelle version peut déjà m'améliorer.",
                "Je peux vérifier tout de suite si une mise à jour "
                        + "de WA Companion est disponible.",
                "Vérifier les mises à jour",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        checkForUpdate();
                    }
                });
        addBotSuggestion(ideas,
                "Garde une copie de ta mémoire locale.",
                "La sauvegarde automatique protège l'app, mais un "
                        + "export dans tes notes protège aussi en cas "
                        + "de désinstallation.",
                "Exporter ma mémoire locale",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        exportLocalMemory();
                    }
                });
        add(page, ideas, 16);

        LinearLayout groupCard = botCard();
        add(groupCard, makeText(
                "Actions puissantes", 16, TEXT_PRIMARY, true), 6);
        add(groupCard, makeText(
                "Actions groupées locales, toujours avec confirmation "
                        + "quand elles modifient ton historique.",
                12, TEXT_SECONDARY, false), 12);
        addBotSuggestion(groupCard,
                "Tout marquer comme lu",
                "Les badges À répondre disparaissent localement. "
                        + "WhatsApp n'est pas modifié.",
                "Marquer toutes les conversations comme lues",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmBotGroupAction("read");
                    }
                });
        addBotSuggestion(groupCard,
                "Archiver les anciennes conversations lues",
                "Archive localement les conversations sans attente, "
                        + "non épinglées, inactives depuis plus de 7 jours.",
                "Archiver les anciennes conversations lues",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmBotGroupAction("archive");
                    }
                });
        addBotSuggestion(groupCard,
                "Nettoyer les doublons exacts",
                "Retire uniquement les éléments strictement identiques "
                        + "de l'historique local.",
                "Supprimer les doublons exacts",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmCleanDuplicates();
                    }
                });
        add(page, groupCard, 16);

        LinearLayout journal = botCard();
        add(journal, makeText(
                "Journal de WA-Bot", 16, TEXT_PRIMARY, true), 8);
        ArrayList<String> entries = loadBotJournal();
        if (entries.isEmpty()) {
            add(journal, makeText(
                    "Je viens de naître. Mes observations "
                            + "apparaîtront ici.",
                    13, TEXT_SECONDARY, false), 0);
        } else {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < entries.size(); i++) {
                if (i > 0) text.append("\n");
                text.append("• ").append(entries.get(i));
            }
            add(journal, makeText(text.toString(), 13,
                    TEXT_SECONDARY, false), 0);
        }
        add(journal, makeText(
                "Mon journal ne contient que des compteurs et des "
                        + "libellés génériques, jamais le contenu "
                        + "de tes messages.",
                12, TEXT_SECONDARY, false), 0);
        add(page, journal, 0);

        if (botFocusInput) {
            botFocusInput = false;
            final ScrollView scrollRef = botScrollView;
            final View chatRef = botChatCardView;
            final EditText inputRef = botCommandInputView;
            if (scrollRef != null && chatRef != null) {
                scrollRef.post(new Runnable() {
                    @Override
                    public void run() {
                        scrollRef.smoothScrollTo(0,
                                Math.max(0, chatRef.getTop() - dp(8)));
                        if (inputRef != null) {
                            inputRef.requestFocus();
                            inputRef.setSelection(
                                    inputRef.getText().length());
                        }
                    }
                });
            }
        }
    }

    // ---------- Conversation WA-Bot en bulles ----------
    private LinearLayout buildBotChatCard(int todoCount,
                                          int duplicateCount) {
        LinearLayout card = botCard();
        botChatCardView = card;
        add(card, makeText("Discute avec WA-Bot", 16,
                TEXT_PRIMARY, true), 4);
        add(card, makeText(
                "Parle-moi normalement, en français : "
                        + "« qui attend depuis le plus longtemps ? », "
                        + "« fais un résumé », « cherche maman », "
                        + "« raconte une blague »...",
                12, TEXT_SECONDARY, false), 12);

        JSONArray chat = loadBotChat();
        if (chat.length() == 0) {
            appendBotChat("bot", "Salut Vioue ! 🤖 Moi c'est WA-Bot, "
                    + "la mini IA locale de WA Companion. Demande-moi "
                    + "un résumé, qui attend une réponse, un conseil, "
                    + "ou écris « que sais-tu faire ? ».");
            chat = loadBotChat();
        }
        int first = Math.max(0, chat.length() - 30);
        for (int i = first; i < chat.length(); i++) {
            JSONObject entry = chat.optJSONObject(i);
            if (entry == null) continue;
            boolean fromUser = "user".equals(entry.optString("who", ""));
            String text = entry.optString("text", "");
            if (text.isEmpty()) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(fromUser ? Gravity.END : Gravity.START);
            TextView bubble = makeText(
                    (fromUser ? "" : "🤖 ") + text, 14,
                    fromUser ? Color.BLACK : TEXT_PRIMARY, false);
            bubble.setPadding(dp(12), dp(9), dp(12), dp(9));
            bubble.setBackground(roundBox(
                    fromUser ? BOT_ACCENT : BOT_BG, 16));
            LinearLayout.LayoutParams bubbleLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            if (fromUser) {
                bubbleLp.leftMargin = dp(48);
            } else {
                bubbleLp.rightMargin = dp(48);
            }
            row.addView(bubble, bubbleLp);
            add(card, row, 8);
        }

        // Chips de suggestions tapables (contextuelles ou de repli).
        ArrayList<String> chips = loadBotChips();
        if (chips.isEmpty()) {
            if (todoCount > 0) {
                chips.add("Qui attend depuis le plus longtemps ?");
            }
            if (duplicateCount > 0) {
                chips.add("Combien de doublons ?");
            }
            chips.add("Fais-moi un résumé");
            chips.add("Santé de l'app");
            chips.add("Un conseil");
            chips.add("Que sais-tu faire ?");
            chips.add("Raconte une blague");
        }
        HorizontalScrollView chipsScroll =
                new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipsRow = new LinearLayout(this);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < chips.size(); i++) {
            final String chipText = chips.get(i);
            TextView chip = makeText(chipText, 13, BOT_ACCENT, true);
            chip.setPadding(dp(14), dp(10), dp(14), dp(10));
            chip.setMinHeight(dp(48));
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(roundBox(BOT_BG, 18));
            chip.setContentDescription("Demander à WA-Bot : " + chipText);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runBotCommand(chipText);
                }
            });
            LinearLayout.LayoutParams chipLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            chipLp.rightMargin = dp(8);
            chipsRow.addView(chip, chipLp);
        }
        chipsScroll.addView(chipsRow);
        add(card, chipsScroll, 10);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText commandInput = new EditText(this);
        botCommandInputView = commandInput;
        commandInput.setSingleLine(true);
        commandInput.setHint("Écris à WA-Bot...");
        commandInput.setTextColor(TEXT_PRIMARY);
        commandInput.setHintTextColor(TEXT_SECONDARY);
        commandInput.setBackground(roundBox(BOT_BG, 14));
        commandInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        commandInput.setMinHeight(dp(48));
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
        Button send = botButton("Envoyer", true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        runBotCommand(commandInput.getText().toString());
                    }
                });
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        sendLp.leftMargin = dp(8);
        inputRow.addView(send, sendLp);
        add(card, inputRow, 0);
        return card;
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
            int first = Math.max(0, chat.length() - 60);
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

    private ArrayList<String> loadBotChips() {
        ArrayList<String> chips = new ArrayList<String>();
        try {
            JSONArray saved = new JSONArray(
                    getSharedPreferences(PREFS, MODE_PRIVATE)
                            .getString(WA_BOT_CHIPS, "[]"));
            for (int i = 0; i < saved.length() && chips.size() < 5; i++) {
                String chip = saved.optString(i, "");
                if (!chip.isEmpty()) chips.add(chip);
            }
        } catch (Exception e) {
            // Chips facultatives.
        }
        return chips;
    }

    private void saveBotChips(String[] chips) {
        try {
            JSONArray saved = new JSONArray();
            if (chips != null) {
                for (int i = 0; i < chips.length; i++) {
                    saved.put(chips[i]);
                }
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(WA_BOT_CHIPS, saved.toString())
                    .apply();
        } catch (Exception e) {
            // Chips facultatives.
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
            botSay("D'accord, je te demande confirmation avant "
                    + "de retirer les doublons.");
            confirmCleanDuplicates();
            return true;
        }
        if ("read".equals(action)) {
            botSay("D'accord, confirmation d'abord, ensuite je "
                    + "marque tout comme lu.");
            confirmBotGroupAction("read");
            return true;
        }
        if ("archive".equals(action)) {
            botSay("D'accord, confirmation d'abord, ensuite "
                    + "j'archive les anciennes conversations lues.");
            confirmBotGroupAction("archive");
            return true;
        }
        if ("todo".equals(action)) {
            openBotFilter("todo",
                    "Je t'ouvre les conversations à répondre.");
            return true;
        }
        if ("update".equals(action)) {
            botSay("Je vérifie si une nouvelle version est "
                    + "disponible.");
            checkForUpdate();
            return true;
        }
        if ("export".equals(action)) {
            botSay("Je t'ouvre l'export de ta mémoire locale, "
                    + "à garder dans tes notes.");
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
            botSay(pickBot(
                    "Je t'écoute, Vioue. Écris-moi quelque chose, "
                            + "par exemple « fais un résumé ».",
                    "Dis-moi tout : un résumé, un conseil, "
                            + "une blague ?"));
            return;
        }
        appendBotChat("user", raw);
        gainBotXp(1);
        saveBotChips(null);
        int[] counts = botCounts();
        String pending = botPending();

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
                botSay(pickBot(
                        "Pas de souci, on laisse ça pour plus tard.",
                        "Compris, je ne touche à rien. "
                                + "Autre chose ?"));
                return;
            }
            if (executeBotPending(pending)) {
                return;
            }
        }
        setBotPending("");

        // Salutations et petite conversation.
        if (hasAny(command, "bonjour", "bonsoir", "salut", "coucou",
                "hello", "wesh") || botWord(command, "yo")
                || botWord(command, "hey")) {
            String extra = counts[2] > 0
                    ? " Tu as " + pluralBot(counts[2],
                            "conversation à répondre",
                            "conversations à répondre") + "."
                    : " Tout est à jour de ton côté.";
            botSay(pickBot(
                    "Salut Vioue ! 🤖" + extra,
                    "Bonjour Vioue ! Prêt à améliorer WA Companion ?"
                            + extra,
                    "Coucou ! Je veille sur tes conversations."
                            + extra));
            return;
        }
        if (hasAny(command, "ca va", "comment vas tu",
                "comment tu vas", "la forme", "tu vas bien",
                "quoi de beau")) {
            botSay(counts[2] >= 5
                    ? "Je suis un peu débordé : " + counts[2]
                            + " conversations attendent une réponse. "
                            + "Mais je tiens le coup, Vioue !"
                    : pickBot(
                            "Je vais très bien, merci ! Mes circuits "
                                    + "sont au vert et ta santé d'app "
                                    + "est à " + botHealthNow(counts)
                                    + "/100.",
                            "Au top ! Et toi, Vioue ? Je peux te "
                                    + "faire un résumé si tu veux."));
            return;
        }
        if (hasAny(command, "merci", "super merci", "genial merci")) {
            botSay(pickBot(
                    "Avec plaisir, Vioue ! C'est pour ça que "
                            + "j'existe. 🤖",
                    "De rien ! Tu me fais gagner de l'XP à chaque "
                            + "conseil suivi.",
                    "Merci à toi de me faire confiance."));
            return;
        }
        if (hasAny(command, "au revoir", "bonne nuit", "a plus",
                "a demain", "bye", "je pars", "bonne journee")) {
            botSay(pickBot(
                    "À bientôt Vioue ! Je continue de veiller sur "
                            + "tes conversations. 🤖",
                    "Bonne continuation ! Reviens quand tu veux, "
                            + "je ne dors jamais vraiment."));
            return;
        }
        if (hasAny(command, "blague", "fais moi rire", "rigole",
                "drole", "humour")) {
            botSay(pickBot(
                    "Pourquoi les robots ne prennent-ils jamais "
                            + "de café ? Parce qu'ils préfèrent les "
                            + "mises à jour. ☕🤖",
                    "Que dit un message WhatsApp à un autre ? "
                            + "« On se retrouve dans les notifications. »",
                    "Pourquoi WA-Bot ne se perd-il jamais ? "
                            + "Parce qu'il suit toujours le fil... "
                            + "de discussion.",
                    "Quel est le comble pour une mini IA locale ? "
                            + "Avoir peur de sortir de l'application."));
            return;
        }
        if (hasAny(command, "qui es tu", "ton nom", "tu t appelles",
                "c est quoi ton nom", "presente toi")) {
            botSay("Je suis WA-Bot 🤖, la mini IA faite de code "
                    + "que tu as nommée. Je vis dans WA Companion, "
                    + "je réfléchis en local sur ton téléphone et "
                    + "mon but est d'améliorer l'application.");
            return;
        }
        if (hasAny(command, "vraie ia", "vrai ia", "intelligence "
                + "artificielle", "chatgpt", "tu es intelligent",
                "tu reflechis vraiment")) {
            botSay("Honnêtement ? Je suis une mini IA par règles : "
                    + "du code Java qui observe tes compteurs, "
                    + "comprend tes phrases et décide quoi proposer. "
                    + "Pas de gros modèle, pas de serveur, aucune "
                    + "conversation envoyée sur internet. Petit, "
                    + "mais 100 % à toi.");
            return;
        }
        if (hasAny(command, "pourquoi tu existes", "ton but",
                "a quoi tu sers", "ta mission", "pourquoi tu es la")) {
            botSay("Mon but est simple, Vioue : améliorer "
                    + "WA Companion en permanence et t'aider à ne "
                    + "rien laisser traîner — réponses en attente, "
                    + "doublons, sauvegardes, mises à jour.");
            return;
        }
        if (hasAny(command, "qui t a cree", "qui t a fait",
                "ton createur", "qui t a programme")) {
            botSay("C'est toi qui m'as demandé, Vioue, et Muse "
                    + "m'a codé dans WA Companion. Tu m'as même "
                    + "choisi mon nom : WA-Bot. 🤖");
            return;
        }
        if (hasAny(command, "ton age", "quel age", "tu as quel age")) {
            botSay("Je suis né avec la version 1.5 de WA Companion, "
                    + "le 24 décembre 2026. Je grandis à chaque "
                    + "mise à jour — et à chaque conseil que tu suis.");
            return;
        }
        if (hasAny(command, "tu dors", "tu es fatigue", "fatigue")) {
            botSay("Jamais fatigué : je veille sur tes notifications "
                    + "même quand tu dors. Toi, en revanche, pense "
                    + "à te reposer, Vioue.");
            return;
        }
        if (hasAny(command, "meteo", "quel temps", "il pleut")) {
            botSay("Je n'ai pas accès à la météo : je vis en local, "
                    + "sans internet. En revanche je connais par "
                    + "cœur l'état de tes conversations !");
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
            botSay("Je suis niveau " + (xp / 50 + 1) + " avec " + xp
                    + " XP. Encore " + (50 - (xp % 50))
                    + " XP avant le niveau " + (xp / 50 + 2)
                    + ". Suis mes conseils pour me faire grandir !");
            return;
        }

        // Aide et capacités.
        if (hasAny(command, "que sais tu faire", "tu sais faire quoi",
                "tes capacites", "tes fonctions", "commandes",
                "aide", "help", "que peux tu faire",
                "tu peux faire quoi")) {
            botSay("Je sais discuter et agir, en local :\n"
                    + "• « fais un résumé », « qui attend depuis le "
                    + "plus longtemps ? »\n"
                    + "• « combien de groupes / archivées / "
                    + "épinglées / à répondre ? »\n"
                    + "• « cherche <mot> », « ouvre les groupes », "
                    + "« ouvre WhatsApp »\n"
                    + "• « nouvelle conversation » pour écrire à "
                    + "quelqu'un sans attendre une notification\n"
                    + "• « nettoie les doublons », « tout marquer "
                    + "lu », « archive les anciennes »\n"
                    + "• « sauvegarde », « mise à jour », « active "
                    + "le mode discret »\n"
                    + "• « santé de l'app », « un conseil », "
                    + "« une idée d'amélioration », « blague »\n"
                    + "Parle-moi normalement, je comprends les "
                    + "formulations courantes.");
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
            setBotResponse("Je t'ouvre l'écran Nouvelle "
                    + "conversation : choisis un contact ou tape un "
                    + "numéro, et WhatsApp s'ouvrira avec la "
                    + "conversation prête.");
            showNewConversationScreen();
            return;
        }

        // Idées d'amélioration de l'application.
        if (hasAny(command, "ameliore", "amelioration", "idee",
                "nouvelle fonction", "fonctionnalite",
                "quoi de neuf a venir", "prochaine version")) {
            String idea = pickBot(
                    "Séparer les grosses bulles multi-lignes en "
                            + "messages distincts, pour relire les "
                            + "groupes sans pavés.",
                    "Des rappels doux « à répondre plus tard » "
                            + "pour les conversations importantes.",
                    "Un widget « À répondre » sur l'écran "
                            + "d'accueil, avec le compteur exact.",
                    "Exporter une discussion en texte propre, "
                            + "à garder ou partager.",
                    "Des séparateurs de dates dans les bulles : "
                            + "Aujourd'hui, Hier, puis la date.",
                    "Tes propres modèles de réponse, en plus des "
                            + "modèles intégrés.");
            setBotPending("advice");
            botSay("💡 Idée d'amélioration : " + idea
                    + " C'est dans la feuille de route de "
                    + "WA Companion. Tu veux aussi un conseil "
                    + "d'usage tout de suite ?");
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
                botSay("Chercher quoi, Vioue ? Écris par exemple "
                        + "« cherche maman » ou « cherche merci ».");
                return;
            }
            setBotResponse("Je cherche « " + term
                    + " » dans tes conversations.");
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
            botSay("J'ouvre WhatsApp. Reviens me voir après !");
            openWhatsApp();
            return;
        }
        if (hasAny(command, "parametres", "reglages", "options")
                && wantsOpen && !hasAny(command, "notification")) {
            setBotResponse("Je t'ouvre les Paramètres.");
            switchTab(2);
            return;
        }
        if (hasAny(command, "messages", "discussions", "accueil",
                "liste") && wantsOpen
                && !hasAny(command, "groupe", "archive", "epingle",
                        "repondre", "attente")) {
            openBotFilter("all",
                    "Je t'ouvre tes conversations.");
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
                    botSay("Le mode discret est déjà désactivé, "
                            + "les aperçus sont visibles.");
                } else {
                    setDiscreetFromBot(false, "Mode discret "
                            + "désactivé : les aperçus reviennent.");
                }
                return;
            }
            if (hasAny(command, "active", "mets", "allume", "on",
                    "masque", "cache")) {
                if (discreetMode) {
                    botSay("Le mode discret est déjà activé : "
                            + "les aperçus sont masqués.");
                } else {
                    setDiscreetFromBot(true, "Mode discret activé : "
                            + "les aperçus sont masqués. Parfait "
                            + "quand quelqu'un regarde ton écran.");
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
                        ? "L'autorisation est déjà activée, mais je "
                                + "t'ouvre les réglages pour vérifier."
                        : "Je t'ouvre les réglages Android : active "
                                + "WA Companion dans l'accès aux "
                                + "notifications.");
                openNotificationSettings();
            } else {
                botSay(enabled
                        ? "Oui, l'accès aux notifications est activé : "
                                + "je reçois les nouvelles "
                                + "notifications WhatsApp."
                        : "Non, l'accès aux notifications est "
                                + "désactivé : je suis aveugle. Dis "
                                + "« ouvre les réglages » et je t'y "
                                + "emmène.");
            }
            return;
        }

        // Mise à jour et version.
        if (hasAny(command, "mise a jour", "mettre a jour", "maj",
                "nouvelle version", "update", "derniere version")) {
            botSay(pickBot(
                    "Je vérifie si une nouvelle version de "
                            + "WA Companion est disponible.",
                    "Un instant, je regarde si je peux grandir "
                            + "avec une mise à jour."));
            checkForUpdate();
            return;
        }
        if (hasAny(command, "version", "quelle version")) {
            setBotPending("update");
            botSay("Tu es en version " + installedVersionName()
                    + " de WA Companion. Tu veux que je vérifie "
                    + "s'il existe plus récent ?");
            return;
        }

        // Sauvegarde : état, action, export.
        if (hasAny(command, "sauvegarde", "sauvegarder", "backup",
                "export", "exporter", "copie de secours")) {
            long backupTime = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getLong(AUTO_BACKUP_TIME, 0);
            if (hasAny(command, "export", "partage", "notes",
                    "envoie")) {
                botSay("Je t'ouvre l'export de ta mémoire locale, "
                        + "à garder dans tes notes.");
                exportLocalMemory();
                return;
            }
            if (hasAny(command, "quand", "derniere", "etat",
                    "est ce que", "existe")) {
                setBotPending("export");
                botSay(backupTime > 0
                        ? "Dernière sauvegarde automatique : "
                                + formatFullTime(backupTime)
                                + ". Elle protège l'app ; un export "
                                + "dans tes notes protège aussi en "
                                + "cas de désinstallation. Tu veux "
                                + "que je lance l'export ?"
                        : "Aucune sauvegarde automatique pour le "
                                + "moment. Dis « fais une sauvegarde » "
                                + "et je m'en occupe.");
                return;
            }
            saveAutoBackup();
            gainBotXp(5);
            setBotPending("export");
            botSay("Sauvegarde automatique faite à l'instant. ✅ "
                    + "Tu veux aussi l'export à garder dans "
                    + "tes notes ?");
            return;
        }

        // Actions groupées (confirmation avant modification).
        if (hasAny(command, "tout lu", "tout marquer lu",
                "marquer tout lu", "marque tout comme lu",
                "tout est lu", "zero attente")) {
            if (counts[2] == 0) {
                botSay("Rien à marquer : aucune conversation "
                        + "n'attend de réponse. Beau travail, Vioue !");
            } else {
                botSay("Je te demande confirmation avant de marquer "
                        + "les " + counts[2] + " conversations "
                        + "à répondre comme lues.");
                confirmBotGroupAction("read");
            }
            return;
        }
        if (hasAny(command, "archive les anciennes",
                "archiver les anciennes", "archive les vieilles",
                "archiver", "menage des archives")) {
            botSay("Je te demande confirmation avant d'archiver "
                    + "les anciennes conversations lues, non "
                    + "épinglées, inactives depuis plus de 7 jours.");
            confirmBotGroupAction("archive");
            return;
        }
        if (hasAny(command, "nettoie", "nettoyer", "menage",
                "supprime les doublons", "enleve les doublons",
                "retire les doublons", "clean")) {
            if (counts[8] == 0) {
                botSay("J'ai vérifié : aucun doublon évident. "
                        + "Ton historique est propre. ✨");
            } else {
                botSay("J'ai repéré " + pluralBot(counts[8],
                        "doublon évident", "doublons évidents")
                        + ". Confirmation d'abord, ensuite je "
                        + "nettoie l'historique local.");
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
                botSay(pickBot(
                        "Personne n'attend, Vioue. Tout est à jour !",
                        "Aucune attente en cours. Tu es à jour."));
            } else {
                String who = discreetMode
                        ? "une conversation masquée (mode discret)"
                        : displayName(oldest);
                setBotPending("todo");
                botSay("C'est " + who + ", en attente depuis le "
                        + formatFullTime(oldest.latest.time)
                        + ". Au total, " + pluralBot(counts[2],
                                "conversation attend",
                                "conversations attendent")
                        + " une réponse. Tu veux que je t'ouvre "
                        + "la liste à répondre ?");
            }
            return;
        }

        // Résumé de la situation / de la journée.
        if (hasAny(command, "resume", "bilan", "situation",
                "quoi de neuf", "des nouvelles", "journee",
                "recap", "point sur", "comment ca se passe")) {
            Conversation oldest = oldestTodoConversation();
            StringBuilder text = new StringBuilder();
            text.append("Voici ton résumé, Vioue :\n");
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
                    ? "État excellent. Je surveille, tu respires."
                    : score >= 60
                            ? "État correct : " + counts[2]
                                    + " à répondre, " + counts[8]
                                    + " doublon(s), " + counts[7]
                                    + " grosse(s) bulle(s)."
                            : "État à améliorer : autorisation, "
                                    + "réponses en attente ou doublons "
                                    + "pèsent sur le score.";
            if (counts[8] > 0) {
                setBotPending("clean");
                detail += " Tu veux que je nettoie les doublons ?";
            } else if (counts[2] > 0) {
                setBotPending("todo");
                detail += " Tu veux voir les conversations "
                        + "à répondre ?";
            }
            botSay("Santé de l'app : " + score + "/100. " + detail);
            return;
        }

        // Doublons et grosses bulles (état).
        if (hasAny(command, "doublon")) {
            if (counts[8] == 0) {
                botSay("Aucun doublon évident dans ton historique "
                        + "local. Tout est propre. ✨");
            } else {
                setBotPending("clean");
                botSay("J'ai repéré " + pluralBot(counts[8],
                        "doublon évident", "doublons évidents")
                        + " : des éléments strictement identiques. "
                        + "Tu veux que je les nettoie ?");
            }
            return;
        }
        if (hasAny(command, "grosse bulle", "grosses bulles",
                "pave", "multi lignes", "multiligne")) {
            botSay(counts[7] == 0
                    ? "Aucune grosse bulle multi-lignes pour le "
                            + "moment, la relecture est légère."
                    : "Il y a " + pluralBot(counts[7],
                            "grosse bulle multi-lignes",
                            "grosses bulles multi-lignes")
                            + ". C'est WhatsApp qui regroupe "
                            + "plusieurs messages dans une seule "
                            + "notification ; les séparer est dans "
                            + "mes idées d'amélioration.");
            return;
        }

        // Mémoire / stockage.
        if (hasAny(command, "memoire", "stockage", "place",
                "capacite", "limite", "plein")) {
            int percent = counts[1] * 100 / 500;
            botSay("Ma mémoire locale contient " + counts[1]
                    + " éléments sur 500 (" + percent + " %). "
                    + "Quand elle approche la limite, les plus "
                    + "anciens éléments sortent en premier.");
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
                botSay("Tu suis " + pluralBot(counts[3], "groupe",
                        "groupes") + " dans WA Companion.");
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
                    botSay("Aucune conversation à répondre. "
                            + "Tout est à jour, Vioue !");
                } else if (wantsOpen || !asksCount) {
                    openBotFilter("todo", "Je t'ouvre les "
                            + pluralBot(counts[2],
                                    "conversation à répondre",
                                    "conversations à répondre") + ".");
                } else {
                    setBotPending("todo");
                    botSay("Tu as " + pluralBot(counts[2],
                            "conversation à répondre",
                            "conversations à répondre")
                            + ". Tu veux que je te les montre ?");
                }
                return;
            }
            if (hasAny(command, "conversation", "discussion",
                    "contact") || asksCount) {
                botSay("Tu as " + pluralBot(counts[0],
                        "conversation locale",
                        "conversations locales") + ", "
                        + counts[1] + " éléments mémorisés, "
                        + counts[2] + " à répondre, "
                        + counts[3] + " groupe(s). Version "
                        + installedVersionName() + ".");
                return;
            }
        }

        // Repli intelligent : reformuler, proposer des chips proches,
        // journaliser la phrase localement pour apprendre.
        logBotUnknown(raw);
        String[] chips;
        if (hasAny(command, "conv", "discut", "parle", "ecri")) {
            chips = new String[]{"Fais-moi un résumé",
                    "Qui attend depuis le plus longtemps ?",
                    "Combien de conversations ?"};
        } else if (hasAny(command, "app", "telephone", "reglage",
                "option")) {
            chips = new String[]{"Santé de l'app",
                    "Vérifier les mises à jour",
                    "Active le mode discret"};
        } else if (hasAny(command, "toi", "tu", "bot", "robot")) {
            chips = new String[]{"Qui es-tu ?",
                    "Que sais-tu faire ?", "Raconte une blague"};
        } else {
            chips = new String[]{"Fais-moi un résumé",
                    "Que sais-tu faire ?", "Un conseil"};
        }
        saveBotChips(chips);
        String echo = raw.length() > 60
                ? raw.substring(0, 60) + "…" : raw;
        botSay(pickBot(
                "Hmm, « " + echo + " » — je ne suis pas sûr de "
                        + "comprendre. Je note ta phrase localement "
                        + "pour apprendre. En attendant, touche une "
                        + "suggestion ci-dessous ou reformule "
                        + "simplement.",
                "Je n'ai pas encore appris ça, Vioue : « " + echo
                        + " ». Je le journalise en local pour "
                        + "m'améliorer. Essaie une des suggestions "
                        + "ci-dessous."));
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

    private LinearLayout botCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(roundBox(BOT_SURFACE, 20));
        return card;
    }

    private Button botButton(String text, boolean primary,
                             View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(primary ? Color.BLACK : TEXT_PRIMARY);
        button.setTextSize(14);
        button.setTypeface(null, primary
                ? Typeface.BOLD : Typeface.NORMAL);
        button.setAllCaps(false);
        button.setBackground(roundBox(
                primary ? BOT_ACCENT : BOT_BG, 12));
        button.setOnClickListener(listener);
        return button;
    }

    private void addBotSuggestion(LinearLayout parent, String title,
                                  String detail, String buttonText,
                                  View.OnClickListener listener) {
        add(parent, makeText(title, 14, TEXT_PRIMARY, true), 4);
        add(parent, makeText(detail, 13, TEXT_SECONDARY, false), 8);
        parent.addView(botButton(buttonText, false, listener),
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        add(parent, makeText("", 4, TEXT_SECONDARY, false), 10);
    }

    private String botMood(boolean permissionEnabled, int todoCount,
                           int duplicateCount) {
        if (!permissionEnabled) {
            return "Je suis aveugle sans l'accès aux notifications.";
        }
        if (duplicateCount > 0) {
            return "J'ai repéré du ménage à faire.";
        }
        if (todoCount >= 5) {
            return "Beaucoup de réponses en attente, on s'y met ?";
        }
        if (todoCount > 0) {
            return "Quelques réponses en attente, rien de méchant.";
        }
        return "Tout est à jour, je veille tranquillement.";
    }

    private String currentBotAdvice() {
        String[] advice = new String[]{
                "Épingle tes conversations importantes : elles restent "
                        + "en haut même quand un groupe parle beaucoup.",
                "Archive une conversation terminée au lieu de la "
                        + "supprimer : tu gardes la mémoire, sans le bruit.",
                "Réponds depuis WA Companion quand tu veux garder "
                        + "ta réponse dans la bulle locale.",
                "Le filtre À répondre est ton meilleur ami le matin : "
                        + "il montre seulement ce qui attend.",
                "Renomme localement un groupe au nom flou pour le "
                        + "retrouver plus vite dans la recherche.",
                "Exporte ta mémoire de temps en temps dans tes notes : "
                        + "c'est ton filet de sécurité.",
                "Le mode discret est parfait dans les transports ou "
                        + "en classe.",
                "Une suggestion de WA-Bot ne fait rien toute seule : "
                        + "c'est toujours toi qui touches le bouton."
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

    private ArrayList<String> loadBotJournal() {
        ArrayList<String> entries = new ArrayList<String>();
        try {
            JSONArray journal = new JSONArray(
                    getSharedPreferences(PREFS, MODE_PRIVATE)
                            .getString(WA_BOT_JOURNAL, "[]"));
            for (int i = 0; i < journal.length(); i++) {
                String entry = journal.optString(i, "");
                if (!entry.isEmpty()) entries.add(entry);
            }
        } catch (Exception e) {
            // Journal illisible : on repart de zéro visuellement.
        }
        return entries;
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
                        + "Les 500 derniers éléments de conversation sont conservés localement. "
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
                        + "tes conversations locales, à garder pour toi.",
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
        return backup;
    }

    // Copie de secours interne, mise à jour à chaque démarrage et
    // juste avant le téléchargement d'une mise à jour.
    private void saveAutoBackup() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            JSONArray history = new JSONArray(prefs.getString(HISTORY, "[]"));
            if (history.length() == 0) {
                return;
            }
            prefs.edit()
                    .putString(AUTO_BACKUP, buildBackupJson().toString())
                    .putLong(AUTO_BACKUP_TIME, System.currentTimeMillis())
                    .apply();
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
            if (savedHistory == null || savedHistory.length() == 0) {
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
        } catch (Exception e) {
            // Restauration silencieuse : l'import manuel reste possible.
        }
    }

    private void downloadUpdate(final String apkUrl) {
        saveAutoBackup();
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
        if (notificationList == null) {
            return;
        }

        notificationList.removeAllViews();
        ArrayList<NotificationItem> items = loadNotifications();
        ArrayList<Conversation> conversations = buildConversations(items);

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
        final NotificationItem replyTarget = findReplyTarget(conversation);
        final boolean canReplyNow = replyTarget != null;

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
        titleCol.addView(makeText(
                conversation.items.size()
                        + " élément(s) local(aux) • notifications et réponses de l'app",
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

        for (int i = conversation.items.size() - 1; i >= 0; i--) {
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

        final ScrollView bubbleScroll = new ScrollView(this);
        conversationBubbleScroll = bubbleScroll;
        bubbleScroll.addView(bubbles);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.bottomMargin = dp(12);
        container.addView(bubbleScroll, scrollLp);
        bubbleScroll.post(new Runnable() {
            @Override
            public void run() {
                if (scrollToBottom) {
                    bubbleScroll.fullScroll(View.FOCUS_DOWN);
                } else {
                    bubbleScroll.scrollTo(0, preservedScrollY);
                }
            }
        });

        if (canReplyNow) {
            HorizontalScrollView templatesScroll = new HorizontalScrollView(this);
            templatesScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout templates = new LinearLayout(this);
            templates.setOrientation(LinearLayout.HORIZONTAL);
            templatesScroll.addView(templates);

            final EditText replyField = new EditText(this);
            conversationReplyField = replyField;
            replyField.setHint("Écris ta réponse...");
            replyField.setEnabled(true);
            replyField.setFocusable(true);
            replyField.setFocusableInTouchMode(true);
            replyField.setHintTextColor(TEXT_SECONDARY);
            replyField.setTextColor(TEXT_PRIMARY);
            replyField.setTextSize(15);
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
            replyField.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateState(conversation, "draft",
                            s == null ? "" : s.toString());
                }

                @Override
                public void afterTextChanged(Editable s) {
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
            sendCircle.setContentDescription("Envoyer la réponse");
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
                    boolean sent = WhatsAppNotificationListener.sendReply(
                            MainActivity.this, replyTarget.key, text);
                    Toast.makeText(MainActivity.this,
                            sent ? "Réponse transmise à WhatsApp."
                                    : "Notification expirée, ouvre WhatsApp.",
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
                                        "", true, true, 0);
                                break;
                            }
                        }
                    }
                }
            });
            replyRow.addView(sendCircle, new LinearLayout.LayoutParams(
                    dp(48), dp(48)));
            add(container, replyRow, 12);
        } else {
            conversationReplyField = null;
            TextView expiredNote = makeText(
                    "Notification fermée — passe sur WhatsApp pour répondre.",
                    12, TEXT_SECONDARY, false);
            expiredNote.setGravity(Gravity.CENTER);
            add(container, expiredNote, 12);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        TextView openBtn = makeText("Ouvrir WhatsApp", 14, Color.BLACK, true);
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        openBtn.setBackground(roundBox(accentColor, 12));
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openWhatsApp(conversation.packageName);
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
        openConversationKey = null;
        lastConversationSignature = "";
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
            if (normalizeForSearch(conversation.items.get(i).message)
                    .contains(query)) {
                return true;
            }
        }
        return false;
    }

    private NotificationItem findReplyTarget(Conversation conversation) {
        for (int i = 0; i < conversation.items.size(); i++) {
            NotificationItem item = conversation.items.get(i);
            if (WhatsAppNotificationListener.canReply(item.key)) {
                return item;
            }
        }
        return null;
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

    private JSONObject loadConversationState() {
        try {
            String data = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getString(CONVERSATION_STATE, "{}");
            return new JSONObject(data == null ? "{}" : data);
        } catch (JSONException e) {
            return new JSONObject();
        }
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
        try {
            JSONObject all = loadConversationState();
            JSONObject state = all.optJSONObject(conversation.key);
            if (state == null) {
                state = new JSONObject();
            }
            state.put(key, value);
            all.put(conversation.key, state);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(CONVERSATION_STATE, all.toString())
                    .apply();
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
        while (items.size() > 500) {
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
        ArrayList<NotificationItem> items = new ArrayList<>();
        boolean historyChanged = false;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String data = prefs.getString(HISTORY, "[]");
        if (data == null) data = "[]";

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

        getSharedPreferences(PREFS, MODE_PRIVATE)
                .edit()
                .putString(HISTORY, array.toString())
                .apply();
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
    }

    private static class NotificationItem {
        String key = "";
        String contact = "WhatsApp";
        String message = "";
        long time = 0;
        String packageName = "com.whatsapp";
    }
}
