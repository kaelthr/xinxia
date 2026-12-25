package com.kaelthr.xinxia;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String PREFS = "settings";
    private static final String TAG = "XinxiaUi";
    private static final int SUMMARY_BATCH = 40;
    private static final int SEARCH_BATCH = 80;
    private static final int PAGE_SIZE = 100;

    private int listLimit = PAGE_SIZE;
    private String lastListKey = "";
    private boolean hasMore = false;
    private View loadMoreFooter;

    private NotificationStore store;
    private NotificationAdapter adapter;
    private final Set<Long> selectedIds = new HashSet<>();
    private boolean selecting = false;
    private Set<Long> aiResultIds = null;
    private View selectionBar;
    private TextView selectionCount;
    private TextView searchHint;
    private ListView listView;
    private EditText search;
    private TextView btnApp;
    private TextView newCount;
    private TextView unreadCount;
    private TextView totalCount;
    private TextView banner;
    private TextView empty;
    private LinearLayout pageNotifications;
    private LinearLayout pageTodo;
    private View pageSettings;
    private TextView btnCategory;
    private ListView todoList;
    private TextView todoEmpty;
    private TextView todoTabOpen;
    private TextView todoTabDone;
    private View btnAddTodo;
    private View btnAiTodo;
    private TodoAdapter todoAdapter;
    private boolean todoShowDone = false;
    private TextView accessStatus;
    private TextView aiSettingsStatus;
    private TextView cleanupStatus;
    private TextView trashStatus;
    private TextView trashKeepStatus;
    private TextView autoTodoStatus;
    private TextView settingsSummaryNotify;
    private TextView settingsSummaryBackground;
    private TextView settingsSummaryAi;
    private TextView settingsSummaryData;
    private TextView settingsSummaryTheme;
    private TextView btnUnread;
    private TextView btnPinned;
    private ImageView btnFilter;
    private boolean onlyUnread = false;
    private boolean onlyPinned = false;
    private TextView pinRulesStatus;
    private TextView themeStatus;
    private TextView batteryStatus;
    private TextView spamFilterStatus;
    private String selectedCategory = null;
    private String expandedGroupKey = null;
    private Dialog aiLoadingDialog;
    private Dialog detailDialog;
    private TextView aiLoadingText;
    private boolean aiBusy = false;
    private View tabNotify;
    private View tabSaved;
    private View tabSettings;
    private View tabIndicator;
    private ImageView iconNotify;
    private ImageView iconSaved;
    private ImageView iconSettings;
    private TextView labelNotify;
    private TextView labelSaved;
    private TextView labelSettings;
    private int currentTab = 0;
    private static String pendingSettingsSubpage;
    private static long ignoreThemeConfigUntil = 0;
    private static boolean pendingThemeTransition = false;
    private static boolean pendingThemeOldDark = false;
    private static int pendingRestoreTab = -1;
    private static android.graphics.Bitmap pendingThemeSnapshot = null;
    private boolean currentDark = false;
    private SharedPreferences prefs;
    private final List<Dialog> glassDialogs = new ArrayList<>();
    private int glassDialogDepth = 0;
    private final List<NotificationStore.AppEntry> appEntries = new ArrayList<>();
    private String selectedPkg = null;
    private long lastSeen;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver refreshReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refresh();
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemePrefs.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        View contentRoot = findViewById(android.R.id.content);
        boolean themeTransition = pendingThemeTransition;
        pendingThemeTransition = false;
        currentDark = ThemePrefs.isDark(this);
        if (!themeTransition) {
            contentRoot.setAlpha(0f);
            contentRoot.setTranslationY(dp(8));
            contentRoot.animate().alpha(1f).translationY(0f).setDuration(340)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            final ThemeWaveView wave = new ThemeWaveView(this, pendingThemeOldDark, pendingThemeSnapshot);
            pendingThemeSnapshot = null;
            ((ViewGroup) contentRoot).addView(wave, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            wave.post(new Runnable() {
                @Override
                public void run() {
                    wave.start();
                }
            });
        }
        applySystemBars();
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        View root = findViewById(R.id.root);
        int statusBarHeight = 0;
        int sbResId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (sbResId > 0) {
            statusBarHeight = getResources().getDimensionPixelSize(sbResId);
        }
        root.setPadding(root.getPaddingLeft(), root.getPaddingTop() + statusBarHeight,
                root.getPaddingRight(), root.getPaddingBottom());
        store = new NotificationStore(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.contains("last_seen")) {
            prefs.edit().putLong("last_seen", System.currentTimeMillis()).apply();
        }
        lastSeen = prefs.getLong("last_seen", 0L);
        cleanupMissedTodos();

        listView = findViewById(R.id.list);
        selectionBar = findViewById(R.id.selection_bar);
        selectionCount = findViewById(R.id.selection_count);
        searchHint = findViewById(R.id.search_hint);
        empty = findViewById(R.id.empty);
        search = findViewById(R.id.search);
        btnApp = findViewById(R.id.btn_app);
        btnCategory = findViewById(R.id.btn_category);
        newCount = findViewById(R.id.new_count);
        unreadCount = findViewById(R.id.unread_count);
        totalCount = findViewById(R.id.total_count);
        banner = findViewById(R.id.banner);
        pageNotifications = findViewById(R.id.page_notifications);
        pageTodo = findViewById(R.id.page_todo);
        pageSettings = findViewById(R.id.page_settings);
        todoList = findViewById(R.id.todo_list);
        todoEmpty = findViewById(R.id.todo_empty);
        todoTabOpen = findViewById(R.id.todo_tab_open);
        todoTabDone = findViewById(R.id.todo_tab_done);
        btnAddTodo = findViewById(R.id.btn_add_todo);
        btnAiTodo = findViewById(R.id.btn_ai_todo);
        accessStatus = findViewById(R.id.access_status);
        aiSettingsStatus = findViewById(R.id.ai_settings_status);
        cleanupStatus = findViewById(R.id.cleanup_status);
        trashStatus = findViewById(R.id.trash_status);
        trashKeepStatus = findViewById(R.id.trash_keep_status);
        autoTodoStatus = findViewById(R.id.auto_todo_status);
        btnUnread = findViewById(R.id.btn_unread);
        btnPinned = findViewById(R.id.btn_pinned);
        btnFilter = findViewById(R.id.btn_filter);
        pinRulesStatus = findViewById(R.id.pin_rules_status);
        themeStatus = findViewById(R.id.theme_status);
        batteryStatus = findViewById(R.id.battery_status);
        spamFilterStatus = findViewById(R.id.spam_filter_status);
        tabNotify = findViewById(R.id.tab_notify);
        tabSaved = findViewById(R.id.tab_saved);
        tabSettings = findViewById(R.id.tab_settings);
        tabIndicator = findViewById(R.id.tab_indicator);
        iconNotify = findViewById(R.id.tab_icon_notify);
        iconSaved = findViewById(R.id.tab_icon_saved);
        iconSettings = findViewById(R.id.tab_icon_settings);
        labelNotify = findViewById(R.id.tab_label_notify);
        labelSaved = findViewById(R.id.tab_label_saved);
        labelSettings = findViewById(R.id.tab_label_settings);
        tabNotify.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(0);
            }
        });
        tabSaved.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(1);
            }
        });
        tabSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(2);
            }
        });

        adapter = new NotificationAdapter(this);
        adapter.setOnSelectionCircleListener(new NotificationAdapter.OnSelectionCircleListener() {
            @Override
            public void onSelectionCircle(NotificationStore.Item item) {
                if (!item.child && item.groupCount > 1) {
                    selectGroup(item);
                } else {
                    toggleSelection(item.id);
                }
            }
        });
        loadMoreFooter = new TextView(this);
        ((TextView) loadMoreFooter).setText("加载更多");
        ((TextView) loadMoreFooter).setGravity(Gravity.CENTER);
        ((TextView) loadMoreFooter).setTextSize(13f);
        ((TextView) loadMoreFooter).setTextColor(getColor(R.color.accent));
        loadMoreFooter.setPadding(dp(12), dp(18), dp(12), dp(20));
        loadMoreFooter.setVisibility(View.GONE);
        loadMoreFooter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadMore();
            }
        });
        listView.addFooterView(loadMoreFooter, null, false);
        listView.setAdapter(adapter);
        listView.setEmptyView(empty);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
            }

            @Override
            public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                if (!hasMore || selecting || adapter.getCount() == 0) {
                    return;
                }
                if (view.getLastVisiblePosition() >= adapter.getCount() - 3
                        && adapter.getCount() > view.getChildCount()) {
                    loadMore();
                }
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                NotificationStore.Item it = (NotificationStore.Item) adapter.getItem(position);
                if (it == null) {
                    return;
                }
                if (selecting) {
                    if (!it.child && it.groupCount > 1) {
                        expandedGroupKey = it.expanded ? null : it.groupKey;
                        applyList();
                    } else {
                        toggleSelection(it.id);
                    }
                } else if (it.child) {
                    showItem(it);
                } else if (it.groupCount > 1) {
                    expandedGroupKey = it.expanded ? null : it.groupKey;
                    applyList();
                } else {
                    showItem(it);
                }
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                NotificationStore.Item it = (NotificationStore.Item) adapter.getItem(position);
                if (it != null) {
                    if (selecting) {
                        if (!it.child && it.groupCount > 1) {
                            expandedGroupKey = it.expanded ? null : it.groupKey;
                            applyList();
                        } else {
                            toggleSelection(it.id);
                        }
                    } else if (!it.child && it.groupCount > 1) {
                        selecting = true;
                        selectedIds.clear();
                        applyList();
                        updateSelectionUi();
                    } else {
                        enterSelection(it.id);
                    }
                }
                return true;
            }
        });
        findViewById(R.id.btn_sel_pin).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pinSelected();
            }
        });
        findViewById(R.id.btn_sel_unpin).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                unpinSelected();
            }
        });
        findViewById(R.id.btn_sel_delete).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeleteSelected();
            }
        });
        findViewById(R.id.btn_sel_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitSelection();
            }
        });
        addPressAnimation(findViewById(R.id.btn_sel_pin));
        addPressAnimation(findViewById(R.id.btn_sel_unpin));
        addPressAnimation(findViewById(R.id.btn_sel_delete));
        addPressAnimation(findViewById(R.id.btn_sel_cancel));

        todoAdapter = new TodoAdapter(this);
        todoAdapter.setOnTodoActionListener(new TodoAdapter.OnTodoActionListener() {
            @Override
            public void onToggle(NotificationStore.Item item) {
                store.setTodoDone(item.id, !item.todoDone);
                refreshTodo();
            }

            @Override
            public void onOpen(NotificationStore.Item item) {
                showTodoDetail(item);
            }
        });
        todoList.setAdapter(todoAdapter);
        todoList.setEmptyView(todoEmpty);
        todoList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                NotificationStore.Item it = (NotificationStore.Item) todoAdapter.getItem(position);
                if (it != null) {
                    showTodoDetail(it);
                }
                return true;
            }
        });
        todoTabOpen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                todoShowDone = false;
                refreshTodo();
            }
        });
        todoTabDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                todoShowDone = true;
                refreshTodo();
            }
        });
        btnAddTodo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddTodoDialog();
            }
        });
        addPressAnimation(todoTabOpen);
        addPressAnimation(todoTabDone);
        addPressAnimation(btnAddTodo);
        addPressAnimation(btnAiTodo);
        btnAiTodo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkMessagesForTodos();
            }
        });
        banner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAccessSettings();
            }
        });
        findViewById(R.id.btn_mark_all).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (store.unreadCount() == 0) {
                    return;
                }
                store.markAllRead();
                refresh();
            }
        });
        findViewById(R.id.btn_ai_summary).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAiSummary();
            }
        });
        btnApp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppSheet();
            }
        });
        btnCategory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCategorySheet();
            }
        });
        addPressAnimation(findViewById(R.id.btn_ai_summary));
        addPressAnimation(findViewById(R.id.btn_mark_all));
        addPressAnimation(btnApp);
        addPressAnimation(btnCategory);
        addPressAnimation(btnUnread);
        addPressAnimation(btnPinned);
        addPressAnimation(btnFilter);
        btnFilter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFilterSheetNew();
            }
        });
        btnUnread.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onlyUnread = !onlyUnread;
                updateFilterUi();
                applyList();
            }
        });
        btnPinned.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onlyPinned = !onlyPinned;
                updateFilterUi();
                applyList();
            }
        });
        addPressAnimation(tabNotify);
        addPressAnimation(tabSaved);
        addPressAnimation(tabSettings);
        addPressAnimation(findViewById(R.id.row_access));
        addPressAnimation(findViewById(R.id.row_theme));
        addPressAnimation(findViewById(R.id.row_battery));
        addPressAnimation(findViewById(R.id.row_background));
        addPressAnimation(findViewById(R.id.row_exclude));
        addPressAnimation(findViewById(R.id.row_pin_rules));
        addPressAnimation(findViewById(R.id.row_spam_filter));
        addPressAnimation(findViewById(R.id.row_ai_settings));
        addPressAnimation(findViewById(R.id.row_ai_classify));
        addPressAnimation(findViewById(R.id.row_auto_todo));
        addPressAnimation(findViewById(R.id.row_trash));
        addPressAnimation(findViewById(R.id.row_trash_keep));
        addPressAnimation(findViewById(R.id.row_cleanup));
        addPressAnimation(findViewById(R.id.row_clear));
        findViewById(R.id.row_auto_todo).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAutoTodoDialog();
            }
        });
        findViewById(R.id.row_trash).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTrashDialog();
            }
        });
        findViewById(R.id.row_trash_keep).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTrashKeepDialog();
            }
        });
        findViewById(R.id.row_cleanup).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCleanupDialog();
            }
        });
        findViewById(R.id.row_access).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAccessSettings();
            }
        });
        findViewById(R.id.row_exclude).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExcludeDialog();
            }
        });
        findViewById(R.id.row_pin_rules).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPinRulesDialog();
            }
        });
        findViewById(R.id.row_spam_filter).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSpamFilterDialog();
            }
        });
        findViewById(R.id.row_theme).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showThemeDialog();
            }
        });
        findViewById(R.id.row_battery).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openBatterySettings();
            }
        });
        findViewById(R.id.row_background).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openBackgroundSettings();
            }
        });
        findViewById(R.id.row_ai_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAiSettingsDialog();
            }
        });
        findViewById(R.id.row_ai_classify).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAiClassify();
            }
        });
        findViewById(R.id.row_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClear();
            }
        });
        buildSettingsSummary();

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                aiResultIds = null;
                refresh();
            }
        });
        findViewById(R.id.btn_search_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                aiResultIds = null;
                if (search.getText() != null && search.getText().length() > 0) {
                    search.setText("");
                } else {
                    refresh();
                }
            }
        });
        addPressAnimation(findViewById(R.id.btn_search_clear));
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    String q = v.getText() == null ? "" : v.getText().toString().trim();
                    if (q.isEmpty()) {
                        return true;
                    }
                    if (!aiBusy && !isUiGone() && ensureAiReady()) {
                        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                        if (imm != null) {
                            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                        }
                        performAiSearch(q);
                    }
                    return true;
                }
                return false;
            }
        });
        updateAppButton();
        updateCategoryButton();
        store.recomputeActionNeeded();
        applyPinRules();
        selectTab(0);
        if (pendingSettingsSubpage != null) {
            String page = pendingSettingsSubpage;
            pendingSettingsSubpage = null;
            selectTab(2);
            if ("appearance".equals(page)) {
                if (themeTransition) {
                    contentRoot.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed()) {
                                showAppearanceSettingsPage();
                            }
                        }
                    }, ThemeWaveView.DURATION + 40);
                } else {
                    showAppearanceSettingsPage();
                }
            }
        } else if (pendingRestoreTab >= 0) {
            int tab = pendingRestoreTab;
            pendingRestoreTab = -1;
            selectTab(tab);
        }
    }

    private void selectTab(int tab) {
        if (tab != 0 && selecting) {
            exitSelection();
        }
        int oldTab = currentTab;
        currentTab = tab;
        boolean showList = tab == 0;
        pageNotifications.setVisibility(showList ? View.VISIBLE : View.GONE);
        pageTodo.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);
        updateTabStyles();
        boolean animate = tab != oldTab;
        moveTabIndicator(tab, animate);
        if (animate) {
            View target = showList ? pageNotifications : (tab == 1 ? pageTodo : pageSettings);
            if (target != null) {
                int direction = tab > oldTab ? 1 : -1;
                target.animate().cancel();
                target.setAlpha(0f);
                target.setTranslationX(direction * dp(28));
                target.animate().alpha(1f).translationX(0f)
                        .setDuration(260)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }
        }
        if (showList) {
            refresh();
        } else if (tab == 1) {
            refreshTodo();
        } else if (tab == 2) {
            updateSettingsUi();
        }
    }

    private void moveTabIndicator(final int tab, final boolean animate) {
        if (tabIndicator == null) {
            return;
        }
        View parent = (View) tabIndicator.getParent();
        if (parent == null) {
            return;
        }
        int innerWidth = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
        if (innerWidth <= 0) {
            parent.post(new Runnable() {
                @Override
                public void run() {
                    moveTabIndicator(tab, false);
                }
            });
            return;
        }
        int tabWidth = innerWidth / 3;
        int indicatorWidth = Math.max(1, tabWidth - dp(12));
        ViewGroup.LayoutParams lp = tabIndicator.getLayoutParams();
        if (lp.width != indicatorWidth) {
            lp.width = indicatorWidth;
            tabIndicator.setLayoutParams(lp);
        }
        float target = tabWidth * tab + (tabWidth - indicatorWidth) / 2f;
        tabIndicator.animate().cancel();
        if (animate) {
            tabIndicator.animate()
                    .translationX(target)
                    .setDuration(460)
                    .setInterpolator(new OvershootInterpolator(1.5f))
                    .start();
        } else {
            tabIndicator.setTranslationX(target);
        }
    }

    private void addPressAnimation(final View view) {
        if (view == null) {
            return;
        }
        view.setDefaultFocusHighlightEnabled(false);
        view.setClipToOutline(true);
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!v.isEnabled()) {
                    return false;
                }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.animate().cancel();
                        v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().cancel();
                        v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                        break;
                }
                return false;
            }
        });
    }

    private void updateSettingsUi() {
        if (accessStatus != null) {
            accessStatus.setText(isAccessEnabled() ? "已开启" : "未开启，点这里开启");
        }
        if (aiSettingsStatus != null) {
            aiSettingsStatus.setText(AiClient.isConfigured(this) ? "已配置" : "未配置，点这里填写");
        }
        if (cleanupStatus != null) {
            cleanupStatus.setText(CleanupRules.label(this));
        }
        if (trashStatus != null) {
            int count = store.trashCount();
            trashStatus.setText(count == 0 ? "空" : count + " 条 · 保留 " + TrashRules.label(this));
        }
        if (trashKeepStatus != null) {
            trashKeepStatus.setText(TrashRules.label(this));
        }
        if (autoTodoStatus != null) {
            boolean enabled = prefs.getBoolean("ai_todo_auto", false);
            int excludedCount = prefs.getStringSet("ai_todo_auto_excluded",
                    Collections.<String>emptySet()).size();
            autoTodoStatus.setText(enabled
                    ? "已开启" + (excludedCount > 0 ? " · 排除 " + excludedCount + " 个 App" : "") + " · 会消耗 token"
                    : "关闭 · 新通知自动判断会消耗 token");
        }
        if (pinRulesStatus != null) {
            int count = PinRules.keywords(this).size();
            pinRulesStatus.setText(count == 0 ? "未设置" : count + " 条关键词");
        }
        if (themeStatus != null) {
            String mode = ThemePrefs.mode(this);
            themeStatus.setText(ThemePrefs.SYSTEM.equals(mode) ? "跟随系统"
                    : (ThemePrefs.DARK.equals(mode) ? "黑暗" : "明亮"));
        }
        if (batteryStatus != null) {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            boolean ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            batteryStatus.setText(ignoring ? "已允许" : "未设置，点这里设置");
        }
        if (spamFilterStatus != null) {
            int kw = SpamFilter.keywords(this).size();
            int count = SpamFilter.filteredCount(this);
            spamFilterStatus.setText(kw == 0 ? "未设置" : kw + " 条关键词 · 已过滤 " + count + " 条");
        }
        updateSettingsSummary();
    }

    private void buildSettingsSummary() {
        ScrollView scroll = findViewById(R.id.page_settings);
        if (scroll == null || scroll.getChildCount() == 0) {
            return;
        }
        View first = scroll.getChildAt(0);
        if (!(first instanceof LinearLayout)) {
            return;
        }
        LinearLayout legacy = (LinearLayout) first;
        for (int i = 0; i < legacy.getChildCount(); i++) {
            legacy.getChildAt(i).setVisibility(View.GONE);
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("设置");
        title.setTextSize(36f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(getColor(R.color.text));
        title.setLetterSpacing(-0.03f);
        title.setPadding(0, dp(8), 0, 0);
        box.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("管理通知、后台、AI 与数据");
        subtitle.setTextSize(12.5f);
        subtitle.setTextColor(getColor(R.color.muted));
        subtitle.setPadding(0, dp(6), 0, dp(4));
        box.addView(subtitle);

        settingsSummaryNotify = addSettingsSummaryCard(box, "通知", "",
                Color.parseColor("#3F79F6"), new Runnable() {
                    @Override
                    public void run() {
                        showNotifySettingsPage();
                    }
                });
        settingsSummaryBackground = addSettingsSummaryCard(box, "后台", "",
                Color.parseColor("#20A0A0"), new Runnable() {
                    @Override
                    public void run() {
                        showBackgroundSettingsPage();
                    }
                });
        settingsSummaryAi = addSettingsSummaryCard(box, "AI 自动化", "",
                Color.parseColor("#7C66EB"), new Runnable() {
                    @Override
                    public void run() {
                        showAiSettingsPage();
                    }
                });
        settingsSummaryTheme = addSettingsSummaryCard(box, "外观", "",
                Color.parseColor("#E08B3E"), new Runnable() {
                    @Override
                    public void run() {
                        showAppearanceSettingsPage();
                    }
                });
        settingsSummaryData = addSettingsSummaryCard(box, "数据与清理", "",
                Color.parseColor("#20A57C"), new Runnable() {
                    @Override
                    public void run() {
                        showDataSettingsPage();
                    }
                });
        addSettingsSummaryCard(box, "关于信匣", "隐私 · 协议 · 声明",
                Color.parseColor("#64748B"), new Runnable() {
                    @Override
                    public void run() {
                        showAboutPage();
                    }
                });

        TextView note = new TextView(this);
        note.setText("通知记录只保存在本机；AI 功能按需联网");
        note.setTextSize(11f);
        note.setTextColor(getColor(R.color.muted));
        note.setPadding(0, dp(18), 0, dp(4));
        box.addView(note);

        legacy.addView(box, 0, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        updateSettingsSummary();
    }

    private TextView addSettingsSummaryCard(LinearLayout parent, String title,
                                             String summary, int color,
                                             final Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setClickable(true);
        card.setFocusable(true);
        card.setPadding(dp(14), dp(14), dp(12), dp(14));
        card.setElevation(dp(1));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        card.setLayoutParams(clp);
        addPressAnimation(card);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });

        LinearLayout textBox = new LinearLayout(this);
        textBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(textBox, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(15.5f);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setTextColor(getColor(R.color.text));
        textBox.addView(titleView);

        TextView summaryView = new TextView(this);
        summaryView.setText(summary);
        summaryView.setTextSize(12.5f);
        summaryView.setTextColor(getColor(R.color.muted));
        summaryView.setPadding(0, dp(3), 0, 0);
        textBox.addView(summaryView);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(22f);
        arrow.setTextColor(getColor(R.color.muted));
        arrow.setPadding(dp(8), 0, 0, 0);
        card.addView(arrow);

        parent.addView(card);
        return summaryView;
    }

    private void updateSettingsSummary() {
        if (settingsSummaryNotify != null) {
            settingsSummaryNotify.setText(isAccessEnabled()
                    ? "通知已开启 · 权限正常" : "通知未开启 · 点此开启");
        }
        if (settingsSummaryBackground != null) {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            boolean ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            settingsSummaryBackground.setText(ignoring
                    ? "后台已允许 · 电池优化" : "后台待设置 · 电池优化");
        }
        if (settingsSummaryAi != null) {
            boolean configured = AiClient.isConfigured(this);
            boolean auto = prefs.getBoolean("ai_todo_auto", false);
            settingsSummaryAi.setText((configured ? "AI 已配置" : "AI 未配置")
                    + " · " + (auto ? "自动待办开" : "自动待办关"));
        }
        if (settingsSummaryData != null) {
            settingsSummaryData.setText("回收站 " + store.trashCount()
                    + " 条 · 自动清理 " + CleanupRules.label(this));
        }
        if (settingsSummaryTheme != null) {
            String mode = ThemePrefs.mode(this);
            settingsSummaryTheme.setText(ThemePrefs.SYSTEM.equals(mode) ? "跟随系统"
                    : (ThemePrefs.DARK.equals(mode) ? "黑暗" : "明亮"));
        }
    }

    private String appVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.1.6";
        }
    }

    private void showNotifySettingsPage() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = settingsPageBox("通知权限、记录范围与过滤规则");
        final Set<String> excluded = prefs.getStringSet("excluded", Collections.<String>emptySet());
        int pinCount = PinRules.keywords(this).size();
        int spamCount = SpamFilter.keywords(this).size();
        addSettingsPageRow(box, holder, "通知使用权",
                isAccessEnabled() ? "已开启" : "未开启", new Runnable() {
                    @Override
                    public void run() {
                        openAccessSettings();
                    }
                }, false);
        addSettingsPageRow(box, holder, "记录范围",
                excluded.isEmpty() ? "全部 App" : "已排除 " + excluded.size() + " 个 App",
                new Runnable() {
                    @Override
                    public void run() {
                        showExcludeDialog();
                    }
                }, false);
        addSettingsPageRow(box, holder, "置顶规则",
                pinCount == 0 ? "未设置" : pinCount + " 条关键词", new Runnable() {
                    @Override
                    public void run() {
                        showPinRulesDialog();
                    }
                }, false);
        addSettingsPageRow(box, holder, "垃圾消息过滤",
                spamCount == 0 ? "未设置" : spamCount + " 条关键词", new Runnable() {
                    @Override
                    public void run() {
                        showSpamFilterDialog();
                    }
                }, false);
        showSettingsSubpage("通知", box, holder);
    }

    private void showBackgroundSettingsPage() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = settingsPageBox("保持通知监听在后台运行");
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        final boolean ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        addSettingsPageRow(box, holder, "电池优化",
                ignoring ? "已允许" : "未设置，可能被系统回收", new Runnable() {
                    @Override
                    public void run() {
                        openBatterySettings();
                    }
                }, false);
        addSettingsPageRow(box, holder, "后台运行 / 自启动", "打开应用信息设置", new Runnable() {
            @Override
            public void run() {
                openBackgroundSettings();
            }
        }, false);
        showSettingsSubpage("后台", box, holder);
    }

    private void showAiSettingsPage() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = settingsPageBox("选择哪些 AI 功能参与");
        final boolean configured = AiClient.isConfigured(this);
        final boolean auto = prefs.getBoolean("ai_todo_auto", false);
        addSettingsPageRow(box, holder, "AI 设置",
                configured ? "已配置" : "未配置", new Runnable() {
                    @Override
                    public void run() {
                        showAiSettingsDialog();
                    }
                }, false);
        addSettingsPageRow(box, holder, "AI 自动待办",
                auto ? "已开启 · 会消耗 token" : "关闭 · 会消耗 token", new Runnable() {
                    @Override
                    public void run() {
                        showAutoTodoDialog();
                    }
                }, false);
        addSettingsPageRow(box, holder, "AI 整理分类", "重新整理全部通知", new Runnable() {
            @Override
            public void run() {
                showAiClassify();
            }
        }, false);
        showSettingsSubpage("AI 自动化", box, holder);
    }

    private void showDataSettingsPage() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = settingsPageBox("回收站与清理规则");
        int trashCount = store.trashCount();
        addSettingsPageRow(box, holder, "回收站",
                trashCount == 0 ? "空" : trashCount + " 条 · 保留 " + TrashRules.label(this),
                new Runnable() {
                    @Override
                    public void run() {
                        showTrashDialog();
                    }
                }, false);
        addSettingsPageRow(box, holder, "回收站保留时长", TrashRules.label(this), new Runnable() {
            @Override
            public void run() {
                showTrashKeepDialog();
            }
        }, false);
        addSettingsPageRow(box, holder, "自动清理时长", CleanupRules.label(this), new Runnable() {
            @Override
            public void run() {
                showCleanupDialog();
            }
        }, false);
        addSettingsPageRow(box, holder, "清空全部通知", "会移到回收站，可恢复", new Runnable() {
            @Override
            public void run() {
                confirmClear();
            }
        }, true);
        showSettingsSubpage("数据与清理", box, holder);
    }

    private void showAppearanceSettingsPage() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = settingsPageBox("界面外观");
        String mode = ThemePrefs.mode(this);
        addSettingsPageRow(box, holder, "主题",
                ThemePrefs.SYSTEM.equals(mode) ? "跟随系统"
                        : (ThemePrefs.DARK.equals(mode) ? "黑暗" : "明亮"),
                new Runnable() {
                    @Override
                    public void run() {
                        showThemeDialog();
                    }
                }, false);
        showSettingsSubpage("外观", box, holder);
    }

    private void showAboutPage() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setBackgroundResource(R.drawable.bg_card);
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
        hero.setElevation(dp(1));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        hero.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));

        LinearLayout heroInfo = new LinearLayout(this);
        heroInfo.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hilp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hilp.leftMargin = dp(14);
        hero.addView(heroInfo, hilp);
        TextView name = new TextView(this);
        name.setText("信匣");
        name.setTextSize(26f);
        name.setTypeface(null, Typeface.BOLD);
        name.setTextColor(getColor(R.color.text));
        heroInfo.addView(name);
        TextView version = new TextView(this);
        version.setText(appVersionName());
        version.setTextSize(11.5f);
        version.setTextColor(getColor(R.color.accent));
        version.setBackgroundResource(R.drawable.bg_glass_tint);
        version.setPadding(dp(9), dp(2), dp(9), dp(2));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(4);
        heroInfo.addView(version, vlp);
        TextView tagline = new TextView(this);
        tagline.setText("本地优先的通知归档工具");
        tagline.setTextSize(11.5f);
        tagline.setTextColor(getColor(R.color.muted));
        tagline.setPadding(0, dp(6), 0, 0);
        heroInfo.addView(tagline);
        box.addView(hero, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        addAboutSection(box, "关于应用");
        LinearLayout appGroup = newAboutGroup();
        addAboutRow(appGroup, "版本信息", appVersionName() + " · Android 8.0+", new Runnable() {
            @Override
            public void run() {
                showVersionInfoDialog();
            }
        });
        addAboutRow(appGroup, "更新日志", "查看当前版本的改动", new Runnable() {
            @Override
            public void run() {
                showChangelogDialog();
            }
        });
        addAboutRow(appGroup, "检查更新", "前往 GitHub Releases", new Runnable() {
            @Override
            public void run() {
                openUrl("https://github.com/kaelthr/xinxia/releases");
            }
        });
        box.addView(appGroup, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        addAboutSection(box, "法律与隐私");
        LinearLayout legalGroup = newAboutGroup();
        addAboutRow(legalGroup, "隐私政策", "我们如何收集、使用、保存和保护信息", new Runnable() {
            @Override
            public void run() {
                showPrivacyPolicy();
            }
        });
        addAboutRow(legalGroup, "用户服务协议", "使用信匣前请阅读", new Runnable() {
            @Override
            public void run() {
                showUserAgreement();
            }
        });
        addAboutRow(legalGroup, "个人信息保护说明", "收集清单、使用目的和你的权利", new Runnable() {
            @Override
            public void run() {
                showPersonalInfoGuide();
            }
        });
        addAboutRow(legalGroup, "第三方共享与 AI 服务清单", "哪些第三方可能接触数据", new Runnable() {
            @Override
            public void run() {
                showThirdPartyList();
            }
        });
        addAboutRow(legalGroup, "数据与 AI 说明", "哪些数据会离开本机", new Runnable() {
            @Override
            public void run() {
                showDataAndAiInfo();
            }
        });
        addAboutRow(legalGroup, "权限申请与使用说明", "通知使用权、电池优化、网络等权限用途", new Runnable() {
            @Override
            public void run() {
                showPermissionInfo();
            }
        });
        addAboutRow(legalGroup, "儿童与未成年人保护", "未满 14 周岁的使用说明", new Runnable() {
            @Override
            public void run() {
                showMinorPolicy();
            }
        });
        addAboutRow(legalGroup, "免责声明", "工具按现状提供，不保证零遗漏", new Runnable() {
            @Override
            public void run() {
                showDisclaimer();
            }
        });
        box.addView(legalGroup, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        addAboutSection(box, "开放与支持");
        LinearLayout supportGroup = newAboutGroup();
        addAboutRow(supportGroup, "开源软件许可", "Android 平台组件与 SQLite", new Runnable() {
            @Override
            public void run() {
                showOpenSourceLicenses();
            }
        });
        addAboutRow(supportGroup, "项目主页", "github.com/kaelthr/xinxia", new Runnable() {
            @Override
            public void run() {
                openUrl("https://github.com/kaelthr/xinxia");
            }
        });
        addAboutRow(supportGroup, "问题反馈", "GitHub Issues", new Runnable() {
            @Override
            public void run() {
                openUrl("https://github.com/kaelthr/xinxia/issues");
            }
        });
        addAboutRow(supportGroup, "关于开发者", "个人开发者 Kaelthr · 开源项目", new Runnable() {
            @Override
            public void run() {
                showDeveloperInfo();
            }
        });
        box.addView(supportGroup, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView footer = new TextView(this);
        footer.setText("信匣是本地通知归档工具，不是微信/QQ 官方客户端");
        footer.setTextSize(11f);
        footer.setTextColor(getColor(R.color.muted));
        footer.setPadding(0, dp(16), 0, dp(4));
        box.addView(footer);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                Math.min(dp(560), (int) (getResources().getDisplayMetrics().heightPixels * 0.7f))));
        scroll.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        showGlassDialog("关于信匣", scroll, "关闭", null, false, null);
    }

    private void addAboutSection(LinearLayout box, String title) {
        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(12.5f);
        label.setTypeface(null, Typeface.BOLD);
        label.setTextColor(getColor(R.color.muted));
        label.setPadding(0, dp(16), 0, dp(6));
        box.addView(label);
    }

    private LinearLayout newAboutGroup() {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackgroundResource(R.drawable.bg_card);
        group.setPadding(0, dp(2), 0, dp(2));
        return group;
    }

    private void addAboutRow(LinearLayout group, String title, String summary,
                             final Runnable action) {
        if (group.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(getColor(R.color.divider));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
            dlp.leftMargin = dp(14);
            group.addView(divider, dlp);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(dp(14), dp(11), dp(12), dp(11));
        addPressAnimation(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        row.addView(left, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(14f);
        titleView.setTextColor(getColor(R.color.text));
        left.addView(titleView);
        TextView summaryView = new TextView(this);
        summaryView.setText(summary);
        summaryView.setTextSize(11.5f);
        summaryView.setTextColor(getColor(R.color.muted));
        summaryView.setPadding(0, dp(3), 0, 0);
        left.addView(summaryView);
        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(21f);
        arrow.setTextColor(getColor(R.color.muted));
        row.addView(arrow);
        group.addView(row);
    }

    private void showTextDocument(String title, String text) {
        TextView body = new TextView(this);
        body.setText(text);
        body.setTextSize(13.5f);
        body.setTextColor(getColor(R.color.snippet));
        body.setLineSpacing(dp(4), 1f);
        body.setTextIsSelectable(true);
        body.setPadding(dp(2), dp(2), dp(2), dp(4));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                Math.min(dp(480), (int) (getResources().getDisplayMetrics().heightPixels * 0.6f))));
        scroll.addView(body, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        showGlassDialog(title, scroll, "关闭", null, false, null);
    }

    private void showVersionInfoDialog() {
        String code = "";
        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            code = String.valueOf(info.versionCode);
        } catch (Exception ignored) {
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        hero.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout heroInfo = new LinearLayout(this);
        heroInfo.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hilp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hilp.leftMargin = dp(12);
        hero.addView(heroInfo, hilp);
        TextView name = new TextView(this);
        name.setText("信匣");
        name.setTextSize(24f);
        name.setTypeface(null, Typeface.BOLD);
        name.setTextColor(getColor(R.color.text));
        heroInfo.addView(name);
        TextView version = new TextView(this);
        version.setText(appVersionName() + "（" + code + "）");
        version.setTextSize(11.5f);
        version.setTextColor(getColor(R.color.accent));
        version.setBackgroundResource(R.drawable.bg_glass_tint);
        version.setPadding(dp(9), dp(2), dp(9), dp(2));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(4);
        heroInfo.addView(version, vlp);
        TextView tagline = new TextView(this);
        tagline.setText("本地优先的通知归档工具");
        tagline.setTextSize(11.5f);
        tagline.setTextColor(getColor(R.color.muted));
        tagline.setPadding(0, dp(6), 0, 0);
        heroInfo.addView(tagline);
        box.addView(hero);

        TextView introTitle = new TextView(this);
        introTitle.setText("产品简介");
        introTitle.setTextSize(12f);
        introTitle.setTypeface(null, Typeface.BOLD);
        introTitle.setTextColor(getColor(R.color.muted));
        introTitle.setPadding(0, dp(16), 0, dp(6));
        box.addView(introTitle);
        TextView intro = new TextView(this);
        intro.setText("信匣是一款本地优先的 Android 通知归档工具，用于将系统通知整理为可检索、可回顾、可管理的本地记录；应用支持分页归档、中文搜索、会话合并、回收站和按需使用的 AI 辅助功能，通知记录默认只保存在当前设备");
        intro.setTextSize(13f);
        intro.setTextColor(getColor(R.color.snippet));
        intro.setLineSpacing(dp(4), 1f);
        intro.setPadding(0, 0, 0, dp(10));
        box.addView(intro);

        addVersionInfoRow(box, "应用名称", "信匣");
        addVersionInfoRow(box, "包名", "com.kaelthr.xinxia");
        addVersionInfoRow(box, "版本号", appVersionName());
        addVersionInfoRow(box, "构建号", code);
        addVersionInfoRow(box, "最低系统", "Android 8.0（API 26）");
        addVersionInfoRow(box, "运行方式", "本地归档；AI 功能按需联网");
        addVersionInfoRow(box, "开发者", "Kaelthr");
        showGlassDialog("版本信息", box, "关闭", null, false, null);
    }

    private void addVersionInfoRow(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(7), 0, dp(7));
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextSize(12f);
        labelView.setTextColor(getColor(R.color.muted));
        row.addView(labelView, new LinearLayout.LayoutParams(dp(84),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView valueView = new TextView(this);
        valueView.setText(value);
        valueView.setTextSize(13f);
        valueView.setTextColor(getColor(R.color.text));
        row.addView(valueView, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
    }

    private void showChangelogDialog() {
        showTextDocument("更新日志",
                "1.1.6\n"
                + "· 修复暗色模式下嵌套玻璃弹层过于透明，父弹层文字不再透到子弹层背后\n"
                + "· 嵌套子弹层底色更实，父弹层遮罩加深，普通弹层保持原样\n\n"
                + "1.1.5\n"
                + "· 设置页改为分类摘要卡片，细项进入二级页面\n"
                + "· 通知与后台拆分为独立分类\n"
                + "· 标准 MessagingStyle 多消息通知拆条并去重\n"
                + "· 通知列表分页，展开会话时按需加载全部消息\n"
                + "· 中文搜索改用 SQLite FTS4，旧设备回退 LIKE\n"
                + "· 会话标题始终显示完整消息总数\n"
                + "· 多选时不再重建整个列表\n\n"
                + "1.1.4\n"
                + "· 新增回收站，支持恢复、清空和保留时长设置\n"
                + "· 会话折叠时优先预览置顶消息\n"
                + "· 通知和待办删除后可在保留期内恢复");
    }

    private void showPrivacyPolicy() {
        showTextDocument("隐私政策",
                "更新日期：2026-12-25\n生效日期：2026-12-25\n\n"
                + "导言\n"
                + "信匣（以下简称“本应用”）是一款本地通知归档工具。我们重视你的信息安全和个人信息保护。本政策说明在你使用本应用时，我们如何处理相关信息，以及你享有的权利。请在使用前仔细阅读。\n\n"
                + "一、适用范围\n"
                + "本政策适用于 Android 版信匣客户端。第三方应用、网站、浏览器、GitHub 或你自行配置的 AI 服务商独立处理其自身数据，不适用本政策，请阅读其相应规则。\n\n"
                + "二、我们处理的信息\n"
                + "1. 通知内容：通知使用权开启后，本应用读取系统通知的标题、正文、发送者（通知提供时）、时间、来源 App、分类、置顶状态和待办标记，用于归档、展示和搜索通知历史。\n"
                + "2. 设置与规则：主题、筛选偏好、置顶规则、过滤关键词、回收站保留时长、清理时长、AI 偏好和自动待办开关保存在本机应用设置中。\n"
                + "3. AI 请求：只有你主动配置 AI 服务并触发 AI 总结、分类或自动待办时，相关通知标题、正文、来源 App 和必要的时间信息才会发送给你配置的第三方 AI 服务商。\n"
                + "4. 我们不会主动收集你的账号、手机号、通讯录、短信内容、精确位置、IMEI、设备序列号，也不会读取相机或麦克风内容。\n\n"
                + "三、处理目的与方式\n"
                + "通知内容和设置仅用于提供本地归档、搜索、会话折叠、待办整理和回收站功能；AI 功能仅用于你主动触发的总结、分类和待办判断。我们不会将你的通知内容用于广告画像、个性化推荐或出售给任何第三方。\n\n"
                + "四、保存与保护\n"
                + "通知记录保存在本机应用数据库，设置保存在应用私有存储。应用使用 Android 提供的应用沙箱隔离；API 凭据保存在本机应用私有存储。请你妥善保管设备锁屏密码和系统备份。任何系统都无法保证绝对安全，如设备丢失、系统被破解或应用数据被导出，可能造成数据泄露。\n\n"
                + "五、共享、转让与公开披露\n"
                + "本应用不提供云同步，不接入广告、第三方统计或推送 SDK，不会出售、出租或交易你的个人信息。除以下情形外，我们不会主动向第三方提供你的信息：\n"
                + "1. 你主动使用 AI 功能时，向你所配置的 AI 服务商发送处理所需的通知内容；\n"
                + "2. 你点击项目主页、问题反馈或检查更新时，由浏览器访问 GitHub；\n"
                + "3. 法律法规要求或有权机关依法要求提供。\n\n"
                + "六、你的权利\n"
                + "你可以在应用内查看通知历史、删除单条通知、将通知移入回收站、恢复或永久清空通知、修改筛选和保留时长设置；可以随时关闭通知使用权、停止使用 AI 功能或卸载应用。当前版本未提供账号体系和云端导出；如需行使其他权利或有隐私问题，可通过项目的问题反馈页面联系我们。\n\n"
                + "七、未成年人保护\n"
                + "本应用是通用工具，不专门面向未满 14 周岁的儿童。我们不会主动收集儿童的个人信息。未成年人应在监护人指导下使用；如监护人发现未成年人未经同意使用，可通过清除应用数据或卸载来删除本地记录，并通过问题反馈页面联系我们。\n\n"
                + "八、政策更新与联系我们\n"
                + "本政策可能因功能或法律变化而更新，更新后的版本会在本页面展示，重大变化时会在应用内提示。项目主页：https://github.com/kaelthr/xinxia ；问题反馈：https://github.com/kaelthr/xinxia/issues 。\n\n"
                + "信匣是本地通知归档工具，不是微信、QQ 或任何第三方平台的官方产品。");
    }

    private void showUserAgreement() {
        showTextDocument("用户服务协议",
                "更新日期：2026-12-25\n\n"
                + "欢迎使用信匣。本协议是你与信匣项目之间关于使用本应用的约定。使用本应用即表示你已阅读、理解并同意本协议；如不同意，请停止使用。\n\n"
                + "一、服务内容\n"
                + "信匣提供通知归档、搜索、会话折叠、回收站、提醒和可选的 AI 辅助功能。本应用是本地工具，不是微信、QQ 等第三方平台的官方客户端，也不代表任何第三方平台提供认证或担保。\n\n"
                + "二、使用条件\n"
                + "你需要自行确保设备满足 Android 8.0 及以上版本，并自行授予通知使用权、按系统提示设置电池优化、后台运行或自启动。不同厂商的系统策略可能限制监听服务，导致通知延迟或缺失。\n\n"
                + "三、账号与设备\n"
                + "本应用目前不提供账号、登录或云同步。你的本地数据由你自行管理；设备丢失、系统故障、误删除、卸载或清除数据可能造成记录无法恢复。请在使用前评估是否需要对重要通知另行留存。\n\n"
                + "四、使用规范\n"
                + "你应当合法、正当使用本应用，不得利用本应用侵犯他人隐私、窃取数据、干扰设备或系统、绕过第三方平台的安全限制、批量抓取他人信息或从事其他违法违规活动。\n\n"
                + "五、AI 功能\n"
                + "AI 功能需要你主动配置服务商、接口地址和凭据，并由你决定是否启用。启用后，处理所需的通知内容会发送给第三方服务商，可能产生费用并受其服务条款和隐私政策约束。AI 结果仅供参考，不构成专业意见。\n\n"
                + "六、知识产权\n"
                + "本应用的界面、图标和业务代码为项目自制；Android、Google Play、GitHub、微信、QQ 等名称和商标归各自权利人所有。你不得将本应用冒充为上述平台的官方产品。\n\n"
                + "七、服务变更与终止\n"
                + "应用功能、界面、兼容范围和本协议可能随版本更新而调整。你可以随时停止使用、关闭通知使用权或卸载应用。因系统兼容、维护或不可抗力导致的服务中断，我们将尽力处理，但不承诺服务永不中断。\n\n"
                + "八、违约与责任\n"
                + "如你违反本协议或适用法律，应自行承担相应责任。因你违反本协议给第三方或我们造成损失的，你应依法承担赔偿责任。\n\n"
                + "九、法律适用与争议解决\n"
                + "本协议适用中华人民共和国法律。因本协议产生的争议，双方应先友好协商；协商不成的，按有管辖权的人民法院处理。本协议不排除或限制适用法律赋予消费者的权利。\n\n"
                + "十、其他\n"
                + "本协议部分条款无效不影响其他条款的效力。如有疑问，可通过项目主页的问题反馈页面联系我们：https://github.com/kaelthr/xinxia/issues 。");
    }

    private void showDisclaimer() {
        showTextDocument("免责声明",
                "更新日期：2026-12-25\n\n"
                + "信匣按“现状”和“现有功能”提供。请在充分了解以下限制后使用。\n\n"
                + "一、通知可能不完整\n"
                + "通知可能因为系统回收、通知使用权被关闭、厂商后台限制、应用使用自定义通知布局、消息免打扰、摘要通知、网络异常等原因延迟、丢失或只保留摘要。信匣不能读取或还原第三方应用没有提供给系统的内容，也不能保证与第三方客户端的消息完全一致。\n\n"
                + "二、不保证持续可用\n"
                + "系统升级、第三方应用更换通知方式、权限被系统收回、设备存储不足或应用列表变化，都可能导致功能异常。请定期检查通知使用权和后台设置。\n\n"
                + "三、AI 内容仅供参考\n"
                + "AI 分类、总结、自动待办可能产生错误、遗漏、过时或不合适的结果，不应作为医疗、法律、财务、安全等专业决策的唯一依据。重要事项请以原始通知和权威来源为准。\n\n"
                + "四、第三方服务\n"
                + "你自行配置的 AI 服务商、浏览器、GitHub 等第三方服务的可用性、收费、内容审核和数据处理规则由其提供方决定；信匣不控制、不担保第三方服务，也不对其输出承担责任。\n\n"
                + "五、数据风险\n"
                + "本应用不提供云备份和灾难恢复。误删除、清空回收站、卸载、清除应用数据、设备损坏或系统故障可能导致记录永久丢失。对重要内容，请自行保存备份。\n\n"
                + "六、责任范围\n"
                + "在适用法律允许的范围内，因使用或无法使用本应用造成的间接损失、数据丢失、业务中断或其他风险，由使用者自行承担。免费工具不提供任何形式的明示或默示保证。\n\n"
                + "七、其他\n"
                + "本声明不排除或限制依法不能排除或限制的责任。如本声明与适用法律冲突，以适用法律为准。");
    }

    private void showDataAndAiInfo() {
        showTextDocument("数据与 AI 说明",
                "更新日期：2026-12-25\n\n"
                + "一、本地保存的数据\n"
                + "通知标题、正文、发送者、时间、来源 App、分类、置顶和待办状态保存在本机数据库；回收站消息在保留期内可恢复；主题、筛选、规则和 AI 偏好保存在本机应用设置中。\n\n"
                + "二、什么时候会联网\n"
                + "普通通知归档、搜索、会话折叠、回收站操作不需要联网。只有你配置并触发 AI 总结、AI 分类或 AI 自动待办时，应用才会连接你配置的 AI 服务。\n\n"
                + "三、发送给 AI 的内容\n"
                + "发送内容取决于你触发的功能，通常包括需要处理的通知标题、正文、来源 App 和必要的时间信息；自动待办默认关闭，开启后每条新通知会自动判断，会消耗 token。\n\n"
                + "四、不发送的内容\n"
                + "信匣不会把本地数据库整体上传到自有服务器，也不会出售、出租或用于广告画像。AI 服务商如何保存和处理请求，以其隐私政策为准。\n\n"
                + "五、API 凭据\n"
                + "你填写的 API 地址、密钥和模型选择保存在本机应用私有存储，用于向你所配置的服务商发起请求。请勿在共享设备或不信任的设备上保存自己的密钥，也不要在通知内容中主动写入你希望严格保密的密码或完整证件号码。\n\n"
                + "六、如何清理\n"
                + "你可以在通知列表删除、清空回收站或清除应用数据；卸载应用会移除本地数据及保存的 AI 配置。服务器端由 AI 服务商保存的日志或数据，需要你依据该服务商的规则处理。");
    }

    private void showPermissionInfo() {
        showTextDocument("权限申请与使用说明",
                "更新日期：2026-12-25\n\n"
                + "通知使用权\n"
                + "用途：读取系统通知，生成通知历史。关闭后信匣不再收到新通知；系统可能收回权限。\n\n"
                + "网络访问\n"
                + "用途：调用你主动配置的 AI 服务。普通归档不需要网络。\n\n"
                + "电池优化 / 后台运行 / 自启动\n"
                + "用途：降低系统回收监听服务的概率。不同厂商系统入口不同，允许后仍可能被系统策略限制。\n\n"
                + "应用私有存储\n"
                + "用途：保存通知历史、回收站、规则、主题和 AI 配置。卸载或清除应用数据会删除这些本地数据。\n\n"
                + "临时/系统界面权限\n"
                + "部分系统在粘贴、选择文件或打开外部链接时会弹出系统级对话框；这些由 Android 或系统应用提供，信匣不会因此获得无关权限。\n\n"
                + "不申请的权限\n"
                + "信匣目前不申请通讯录、短信、位置、相机、麦克风等权限，也不读取与通知无关的屏幕内容。");
    }

    private void showOpenSourceLicenses() {
        showTextDocument("开源软件许可",
                "更新日期：2026-12-25\n\n"
                + "本应用基于 Android SDK 构建，使用 Android 系统 API 与系统内置 SQLite 数据库。\n\n"
                + "· Android Open Source Project / Android SDK：Apache License 2.0\n"
                + "· SQLite：Public Domain（公有领域）\n"
                + "· 本应用未内置第三方广告、统计或推送 SDK\n"
                + "· 应用图标、界面与业务代码为本项目自制\n\n"
                + "许可文本参考：\n"
                + "Apache License 2.0：https://www.apache.org/licenses/LICENSE-2.0\n"
                + "SQLite Copyright：https://www.sqlite.org/copyright.html\n\n"
                + "Android、Google Play、GitHub、微信、QQ 等名称和商标归各自权利人所有。本应用与上述公司无关联，也不代表其认可或支持。");
    }

    private void showPersonalInfoGuide() {
        showTextDocument("个人信息保护说明",
                "更新日期：2026-12-25\n\n"
                + "一、处理的信息清单\n"
                + "1. 通知信息：标题、正文、发送者（如有）、时间、来源 App、分类、置顶和待办状态。\n"
                + "2. 设置信息：主题、筛选偏好、记录范围、置顶规则、垃圾过滤关键词、回收站和清理时长、AI 偏好及自动待办开关。\n"
                + "3. AI 配置：服务地址、模型名称和 API 凭据，保存在本机。\n"
                + "4. AI 请求：仅在你触发 AI 总结、分类或自动待办时，发送处理所需的通知内容。\n\n"
                + "二、处理目的\n"
                + "用于通知归档、搜索、会话合并、提醒待办、回收站恢复和用户主动触发的 AI 功能；不用于广告、画像或出售数据。\n\n"
                + "三、保存期限\n"
                + "本地通知按照你设置的清理/回收站规则保存，直至你删除、清空、清除应用数据或卸载；AI 服务商侧的保存期限由其政策决定。\n\n"
                + "四、你的权利\n"
                + "你可以在应用内访问、更正或删除通知，清空回收站，修改设置，关闭权限或卸载应用。当前版本没有账号系统；如对个人信息处理有疑问，请通过 GitHub Issues 联系我们。\n\n"
                + "五、未成年人\n"
                + "未成年人请在监护人指导下使用；本应用不主动收集儿童个人信息。详见《儿童与未成年人保护》。");
    }

    private void showThirdPartyList() {
        showTextDocument("第三方共享与 AI 服务清单",
                "更新日期：2026-12-25\n\n"
                + "一、你自行配置的 AI 服务商\n"
                + "名称：由你填写和选择，信匣不内置默认服务商。\n"
                + "使用场景：AI 总结、AI 分类、AI 自动待办（默认关闭）。\n"
                + "共享信息：处理所需的通知标题、正文、来源 App 和必要的时间信息；具体以你触发的功能为准。\n"
                + "目的：生成总结、分类或待办判断。\n"
                + "控制方式：你可以在 AI 设置中关闭功能或清除配置；服务商如何处理数据以其隐私政策为准。\n\n"
                + "二、GitHub\n"
                + "仅在点击项目主页、问题反馈或检查更新时由浏览器打开；信匣不会自动把通知内容上传到 GitHub。\n\n"
                + "三、Android 系统与设备厂商\n"
                + "通知使用权、电池优化、系统备份等由系统和厂商提供，相关数据处理受其规则约束。\n\n"
                + "四、未接入的第三方\n"
                + "当前版本未内置广告 SDK、第三方统计 SDK 或推送 SDK。如未来引入，会在更新时说明并更新本清单。");
    }

    private void showMinorPolicy() {
        showTextDocument("儿童与未成年人保护",
                "更新日期：2026-12-25\n\n"
                + "一、适用范围\n"
                + "信匣是通用本地通知归档工具，不专门面向未满 14 周岁的儿童，也不以儿童为营销对象。\n\n"
                + "二、信息收集\n"
                + "本应用不提供账号注册，不主动收集姓名、手机号、通讯录、位置、照片或麦克风内容。通知历史仅保存在当前设备。\n\n"
                + "三、未成年人使用\n"
                + "未满 14 周岁的未成年人应在父母或其他监护人指导下使用本应用。监护人应关注其设备上的通知记录和 AI 功能设置，避免在通知内容中写入敏感个人信息。\n\n"
                + "四、监护人的权利\n"
                + "监护人可以通过清除应用数据、卸载应用或关闭通知使用权来删除/停止处理本地数据；如有疑问或需要进一步协助，请通过 GitHub Issues 联系我们。\n\n"
                + "五、变更\n"
                + "如本政策更新，我们会在应用内的关于页面展示最新版本。");
    }

    private void showDeveloperInfo() {
        showTextDocument("关于开发者",
                "信匣由个人开发者 Kaelthr 开发并维护，是本地优先的开源通知归档项目，不是公司产品或第三方平台官方客户端。\n\n"
                + "项目主页：https://github.com/kaelthr/xinxia\n"
                + "问题反馈：https://github.com/kaelthr/xinxia/issues\n"
                + "当前版本：" + appVersionName() + "\n\n"
                + "开发目标：让错过的通知可以被回看、搜索和整理，同时尽量把数据留在本机。AI 能力由用户自行选择服务商；不内置广告，不做云同步。\n\n"
                + "欢迎通过 GitHub Issues 提交问题、建议和兼容性反馈。提交时请勿附带包含密码、验证码、住址等敏感信息的通知原文。");
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "打不开链接", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout settingsPageBox(String subtitle) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView tip = new TextView(this);
        tip.setText(subtitle);
        tip.setTextSize(12f);
        tip.setTextColor(getColor(R.color.muted));
        tip.setPadding(0, 0, 0, dp(10));
        box.addView(tip);
        return box;
    }

    private void addSettingsPageRow(LinearLayout parent, final Dialog[] holder,
                                    String title, String summary,
                                    final Runnable action, boolean danger) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_glass_16);
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(dp(14), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(8);
        row.setLayoutParams(rlp);
        addPressAnimation(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        row.addView(left, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(14f);
        titleView.setTextColor(getColor(danger ? R.color.danger : R.color.text));
        left.addView(titleView);
        TextView summaryView = new TextView(this);
        summaryView.setText(summary);
        summaryView.setTextSize(12f);
        summaryView.setTextColor(getColor(R.color.muted));
        summaryView.setPadding(0, dp(3), 0, 0);
        left.addView(summaryView);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(20f);
        arrow.setTextColor(getColor(R.color.muted));
        row.addView(arrow);
        parent.addView(row);
    }

    private void showSettingsSubpage(String title, LinearLayout box, final Dialog[] holder) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        scroll.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        holder[0] = showGlassDialog(title, scroll, "关闭", null, false, null);
    }

    private void showSpamFilterDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView tip = new TextView(this);
        tip.setText("标题、内容或 App 名包含关键词就不记录\n只作用于之后收到的通知，每行一个关键词");
        tip.setTextSize(12f);
        tip.setTextColor(getColor(R.color.muted));
        tip.setPadding(0, 0, 0, dp(10));
        box.addView(tip);
        final EditText input = new EditText(this);
        input.setText(SpamFilter.raw(this));
        input.setTextSize(14f);
        input.setTextColor(getColor(R.color.text));
        input.setHintTextColor(getColor(R.color.placeholder));
        input.setHint("每行一个关键词");
        input.setBackgroundResource(R.drawable.bg_glass_16);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(5);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        box.addView(input);
        showGlassDialog("垃圾消息过滤", box, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                SpamFilter.save(MainActivity.this, input.getText().toString());
                updateSettingsUi();
            }
        });
    }

    private void openBatterySettings() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } else {
                Intent request = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                request.setData(android.net.Uri.parse("package:" + getPackageName()));
                startActivity(request);
            }
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, "打不开系统设置", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openBackgroundSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "打不开系统设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void applySystemBars() {
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        boolean dark = ThemePrefs.isDark(this);
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        }
    }

    private void showThemeDialog() {
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        final String[] names = {"跟随系统", "明亮", "黑暗"};
        final String[] modes = {ThemePrefs.SYSTEM, ThemePrefs.LIGHT, ThemePrefs.DARK};
        String current = ThemePrefs.mode(this);
        for (int i = 0; i < names.length; i++) {
            final String name = names[i];
            final String mode = modes[i];
            boolean active = current.equals(mode);
            TextView row = new TextView(this);
            row.setText(name);
            row.setTextSize(14f);
            row.setTextColor(getColor(active ? R.color.glass_active_text : R.color.text));
            row.setBackgroundResource(active ? R.drawable.bg_glass_tint : R.drawable.bg_glass_16);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            row.setLayoutParams(rlp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (mode.equals(ThemePrefs.mode(MainActivity.this))) {
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                        return;
                    }
                    pendingThemeOldDark = ThemePrefs.isDark(MainActivity.this);
                    pendingThemeTransition = true;
                    pendingRestoreTab = -1;
                    ThemePrefs.saveMode(MainActivity.this, mode);
                    pendingSettingsSubpage = "appearance";
                    ignoreThemeConfigUntil = android.os.SystemClock.uptimeMillis() + 1500;
                    View contentRoot = findViewById(android.R.id.content);
                    dismissGlassDialogs();
                    final View hook = contentRoot != null ? contentRoot : getWindow().getDecorView();
                    hook.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            recyclePendingThemeSnapshot();
                            pendingThemeSnapshot = captureThemeSnapshot();
                            recreate();
                        }
                    }, 140);
                }
            });
            list.addView(row);
        }
        holder[0] = showGlassDialog("主题", list, null, null, false, null);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (android.os.SystemClock.uptimeMillis() < ignoreThemeConfigUntil) {
            return;
        }
        if (!ThemePrefs.SYSTEM.equals(ThemePrefs.mode(this))) {
            return;
        }
        pendingThemeOldDark = currentDark;
        pendingThemeTransition = true;
        pendingRestoreTab = currentTab;
        pendingSettingsSubpage = null;
        dismissGlassDialogs();
        recyclePendingThemeSnapshot();
        pendingThemeSnapshot = captureThemeSnapshot();
        recreate();
    }

    private void dismissGlassDialogs() {
        for (Dialog d : new ArrayList<>(glassDialogs)) {
            try {
                d.dismiss();
            } catch (Exception ignored) {
            }
        }
        glassDialogs.clear();
        glassDialogDepth = 0;
        View contentRoot = findViewById(android.R.id.content);
        if (contentRoot != null && Build.VERSION.SDK_INT >= 31) {
            contentRoot.setRenderEffect(null);
        }
    }

    private android.graphics.Bitmap captureThemeSnapshot() {
        try {
            View root = findViewById(android.R.id.content);
            if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) {
                return null;
            }
            android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(
                    root.getWidth(), root.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
            root.draw(canvas);
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    private static void recyclePendingThemeSnapshot() {
        if (pendingThemeSnapshot != null && !pendingThemeSnapshot.isRecycled()) {
            pendingThemeSnapshot.recycle();
        }
        pendingThemeSnapshot = null;
    }

    private void updateTabStyles() {
        styleTab(tabNotify, iconNotify, labelNotify, currentTab == 0);
        styleTab(tabSaved, iconSaved, labelSaved, currentTab == 1);
        styleTab(tabSettings, iconSettings, labelSettings, currentTab == 2);
    }

    private void styleTab(View tab, ImageView icon, TextView label, boolean active) {
        int color = getColor(active ? R.color.glass_active_text : R.color.muted);
        icon.setImageTintList(ColorStateList.valueOf(color));
        label.setTextColor(color);
        label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(XinxiaListenerService.ACTION_REFRESH);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(refreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(refreshReceiver, filter);
            }
            receiverRegistered = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (receiverRegistered) {
            try {
                unregisterReceiver(refreshReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
        long now = System.currentTimeMillis();
        prefs.edit().putLong("last_seen", now).apply();
        lastSeen = now;
    }

    @Override
    protected void onDestroy() {
        Log.d(TAG, "onDestroy");
        dismissAiLoading();
        dismissGlassDialogs();
        if (store != null) {
            store.close();
        }
        super.onDestroy();
    }

    private void refresh() {
        rebuildAppList();
        applyList();
        updateHeader();
        updateBanner();
        updateSettingsUi();
        refreshTodo();
    }

    private void refreshTodo() {
        if (todoAdapter == null) {
            return;
        }
        List<NotificationStore.Item> todos = store.queryTodo();
        int done = 0;
        for (NotificationStore.Item item : todos) {
            if (item.todoDone) {
                done++;
            }
        }
        List<NotificationStore.Item> shown = new ArrayList<>();
        for (NotificationStore.Item item : todos) {
            if (item.todoDone == todoShowDone) {
                shown.add(item);
            }
        }
        todoAdapter.setItems(shown);
        todoTabOpen.setText("未完成 " + (todos.size() - done));
        todoTabDone.setText("已完成 " + done);
        styleTodoTab(todoTabOpen, !todoShowDone);
        styleTodoTab(todoTabDone, todoShowDone);
        todoEmpty.setText(todoShowDone
                ? "还没有已完成的待办"
                : "还没有待办\n需要完成的消息会自动出现，也可以点右上角 AI 检查");
    }

    private void styleTodoTab(TextView tab, boolean active) {
        if (tab == null) {
            return;
        }
        tab.setTextColor(getColor(active ? R.color.glass_active_text : R.color.muted));
        if (active) {
            tab.setBackgroundResource(R.drawable.bg_glass_tint);
        } else {
            tab.setBackgroundResource(0);
        }
    }

    private void cleanupMissedTodos() {
        int hours = CleanupRules.hours(this);
        store.purgeExpiredTrash(TrashRules.days(this));
        store.cleanupCompletedTodos(hours);
        store.cleanupOldNotifications(hours);
        AlarmScheduler.scheduleNextMidnight(this);
        AlarmScheduler.scheduleNextHour(this);
    }

    private void showAddTodoDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final EditText title = makeInput("要做什么", "", false);
        box.addView(title);
        final EditText note = new EditText(this);
        note.setTextSize(14f);
        note.setTextColor(getColor(R.color.text));
        note.setHintTextColor(getColor(R.color.placeholder));
        note.setHint("备注（可选）");
        note.setBackgroundResource(R.drawable.bg_glass_16);
        note.setPadding(dp(14), dp(12), dp(14), dp(12));
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setMinLines(2);
        note.setGravity(Gravity.TOP | Gravity.START);
        box.addView(note);
        TextView catLabel = new TextView(this);
        catLabel.setText("分类");
        catLabel.setTextSize(12f);
        catLabel.setTextColor(getColor(R.color.muted));
        catLabel.setPadding(0, dp(10), 0, dp(4));
        box.addView(catLabel);
        final TextView category = new TextView(this);
        category.setTextSize(14f);
        category.setTextColor(getColor(R.color.text));
        category.setBackgroundResource(R.drawable.bg_glass_16);
        category.setPadding(dp(14), dp(12), dp(14), dp(12));
        category.setGravity(Gravity.CENTER_VERTICAL);
        category.setText("其他 ▾");
        final String[] cats = {"其他", "工作", "社交", "账单", "快递", "验证码"};
        final String[] selectedCat = {"其他"};
        category.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int checked = 0;
                for (int i = 0; i < cats.length; i++) {
                    if (cats[i].equals(selectedCat[0])) {
                        checked = i;
                        break;
                    }
                }
                final LinearLayout list = new LinearLayout(MainActivity.this);
                list.setOrientation(LinearLayout.VERTICAL);
                final Dialog[] holder = new Dialog[1];
                for (int i = 0; i < cats.length; i++) {
                    final String cat = cats[i];
                    TextView row = new TextView(MainActivity.this);
                    row.setText(cat);
                    row.setTextSize(14f);
                    row.setTextColor(getColor(R.color.text));
                    row.setBackgroundResource(R.drawable.bg_glass_16);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(14), dp(11), dp(14), dp(11));
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(8);
                    row.setLayoutParams(rlp);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            selectedCat[0] = cat;
                            category.setText(cat + " ▾");
                            if (holder[0] != null) {
                                holder[0].dismiss();
                            }
                        }
                    });
                    list.addView(row);
                }
                holder[0] = showGlassDialog("选择分类", list, null, null, false, null);
            }
        });
        box.addView(category);
        showGlassDialog("添加待办", box, "取消", "添加", false, new Runnable() {
            @Override
            public void run() {
                String t = title.getText().toString().trim();
                if (t.isEmpty()) {
                    return;
                }
                store.addManualTodo(t, note.getText().toString().trim(), selectedCat[0]);
                todoShowDone = false;
                refreshTodo();
            }
        });
    }

    private void checkMessagesForTodos() {
        if (!ensureAiReady() || aiBusy || isUiGone()) {
            return;
        }
        final List<NotificationStore.Item> candidates = new ArrayList<>();
        Set<Long> existingTodos = new HashSet<>();
        for (NotificationStore.Item item : store.queryTodo()) {
            existingTodos.add(item.id);
        }
        List<NotificationStore.Item> all = store.query(null, null, null);
        for (NotificationStore.Item item : all) {
            if (candidates.size() >= 80) {
                break;
            }
            if (existingTodos.contains(item.id) || store.hasAiTodo(item.id)) {
                continue;
            }
            candidates.add(item);
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "没有需要检查的新消息", Toast.LENGTH_SHORT).show();
            return;
        }
        showAiLoading("AI 正在检查消息…");
        String prompt = "你是信匣的待办整理助手，检查下面的通知，找出需要用户之后去办、回复、决定、准备或记住去处理的事项"
                + "（例如约时间、问去不去、提醒带东西、要回复的问题），普通闲聊、广告、验证码、通知类信息不要生成待办"
                + "。不要编造；每条通知最多生成一个待办，最多 5 条。"
                + "只返回 JSON 数组，不要 markdown，不要解释。"
                + "每条格式：{\"id\": 记录编号, \"title\": \"简短待办标题，不要句号\", \"note\": \"来源和上下文\", \"category\": \"工作/社交/账单/快递/其他\"}。"
                + "没有需要处理的就返回 []。\n\n记录：\n" + buildAiTodoContext(candidates);
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (isUiGone()) {
                    return;
                }
                dismissAiLoading();
                if (error != null) {
                    showResultDialog("AI 待办失败", error);
                    return;
                }
                List<String> titles = new ArrayList<>();
                int added = applyAiTodos(text, candidates, titles);
                if (added < 0) {
                    showResultDialog("AI 待办失败", "AI 返回的内容无法解析");
                    return;
                }
                todoShowDone = false;
                refreshTodo();
                if (added == 0) {
                    showResultDialog("AI 检查结果", "没有发现需要处理的待办");
                    return;
                }
                StringBuilder sb = new StringBuilder("已添加 ").append(added).append(" 条待办\n\n");
                for (String title : titles) {
                    sb.append("- ").append(title).append('\n');
                }
                showResultDialog("AI 已生成待办", sb.toString());
            }
        });
    }

    private String buildAiTodoContext(List<NotificationStore.Item> items) {
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            NotificationStore.Item it = items.get(i);
            String label = it.label == null ? it.pkg : it.label;
            String title = it.title == null ? "" : it.title.replace("\n", " ").replace("|", " ");
            String text = it.text == null ? "" : it.text.replace("\n", " ").replace("|", " ");
            if (text.length() > 220) {
                text = text.substring(0, 220) + "…";
            }
            sb.append("[").append(i + 1).append("] ").append(label).append(" | ")
                    .append(title).append(" | ").append(text).append(" | ")
                    .append(fmt.format(new Date(it.postTime))).append('\n');
        }
        return sb.toString();
    }

    private int applyAiTodos(String text, List<NotificationStore.Item> candidates, List<String> titles) {
        String raw = text == null ? "" : text.trim();
        int start = raw.indexOf('[');
        int end = raw.lastIndexOf(']');
        if (start < 0 || end <= start) {
            return -1;
        }
        try {
            JSONArray arr = new JSONArray(raw.substring(start, end + 1));
            Set<Long> used = new HashSet<>();
            for (int i = 0; i < arr.length() && titles.size() < 5; i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                int index = obj.optInt("id", 0);
                if (index < 1 || index > candidates.size()) {
                    continue;
                }
                NotificationStore.Item source = candidates.get(index - 1);
                if (used.contains(source.id)) {
                    continue;
                }
                String title = obj.optString("title", "").trim()
                        .replace("。", "").replace("．", "");
                if (title.isEmpty()) {
                    continue;
                }
                if (title.length() > 80) {
                    title = title.substring(0, 80);
                }
                String note = obj.optString("note", "").trim();
                if (note.isEmpty()) {
                    String label = source.label == null ? source.pkg : source.label;
                    note = "来自 " + label + "：" + (source.text == null ? "" : source.text);
                }
                if (note.length() > 300) {
                    note = note.substring(0, 300);
                }
                String category = obj.optString("category", "").trim();
                if (!"工作".equals(category) && !"社交".equals(category)
                        && !"账单".equals(category) && !"快递".equals(category)) {
                    category = "其他";
                }
                if (store.hasAiTodo(source.id)) {
                    continue;
                }
                long id = store.addAiTodo(source.id, title, note, category);
                if (id != -1) {
                    used.add(source.id);
                    titles.add(title);
                }
            }
            return titles.size();
        } catch (Exception e) {
            return -1;
        }
    }

    private void applyList() {
        String q = search.getText() == null ? "" : search.getText().toString();
        String listKey = selectedPkg + "\u0000" + selectedCategory + "\u0000"
                + onlyUnread + "\u0000" + onlyPinned + "\u0000" + q.trim() + "\u0000"
                + (aiResultIds == null ? "" : aiResultIds.toString());
        if (!listKey.equals(lastListKey)) {
            lastListKey = listKey;
            listLimit = PAGE_SIZE;
        }
        List<NotificationStore.Item> raw;
        boolean aiMode = aiResultIds != null;
        if (aiMode) {
            List<NotificationStore.Item> all = store.query(null, null, null);
            raw = new ArrayList<>();
            for (NotificationStore.Item item : all) {
                if (aiResultIds.contains(item.id)) {
                    raw.add(item);
                }
            }
            hasMore = false;
        } else {
            raw = store.queryPage(selectedPkg, q, selectedCategory,
                    onlyUnread, onlyPinned, listLimit + 1);
            if (raw.size() > listLimit) {
                raw.remove(raw.size() - 1);
                hasMore = true;
            } else {
                hasMore = false;
            }
        }
        List<NotificationStore.Item> items = new ArrayList<>();
        for (NotificationStore.Item item : raw) {
            if (aiMode) {
                if (onlyUnread && item.read) {
                    continue;
                }
                if (onlyPinned && !item.pinned) {
                    continue;
                }
            }
            items.add(item);
        }
        if (!aiMode) {
            Map<String, Integer> totals = store.countConversations(
                    selectedPkg, q, selectedCategory, onlyUnread, onlyPinned);
            items = groupConversations(items, totals);
        }
        adapter.setSearchQuery(q.trim());
        adapter.setItems(items);
        if (loadMoreFooter != null) {
            loadMoreFooter.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        }
        if (selecting) {
            Set<Long> visible = new HashSet<>();
            for (NotificationStore.Item item : items) {
                visible.add(item.id);
            }
            selectedIds.retainAll(visible);
            updateSelectionUi();
        }
        View clearBtn = findViewById(R.id.btn_search_clear);
        if (clearBtn != null) {
            clearBtn.setVisibility((aiResultIds != null || !q.trim().isEmpty())
                    ? View.VISIBLE : View.GONE);
        }
        boolean searchNoResult = !q.trim().isEmpty() && items.isEmpty();
        boolean aiNoResult = aiResultIds != null && items.isEmpty();
        if (searchHint != null) {
            if (!aiNoResult && searchNoResult) {
                searchHint.setText("没有匹配的通知");
                searchHint.setVisibility(View.VISIBLE);
            } else {
                searchHint.setVisibility(View.GONE);
            }
        }
        boolean filtered = aiResultIds != null
                || selectedPkg != null || selectedCategory != null || !q.trim().isEmpty()
                || onlyUnread || onlyPinned;
        empty.setText(aiResultIds != null
                ? (aiNoResult ? "AI 没有找到相关通知" : "")
                : (searchNoResult ? ""
                : (filtered ? "没有匹配的通知" : "还没有记录\n开启通知使用权后，通知会出现在这里")));
        View aiSummary = findViewById(R.id.btn_ai_summary);
        if (aiSummary != null) {
            boolean hasData = !items.isEmpty();
            aiSummary.setEnabled(hasData);
            aiSummary.setAlpha(hasData ? 1f : 0.45f);
        }
        updateFilterUi();
    }

    private void loadMore() {
        if (!hasMore) {
            return;
        }
        listLimit += PAGE_SIZE;
        applyList();
    }

    private List<NotificationStore.Item> groupConversations(List<NotificationStore.Item> items,
                                                            Map<String, Integer> totals) {
        Map<String, List<NotificationStore.Item>> groups = new LinkedHashMap<>();
        for (NotificationStore.Item item : items) {
            String title = item.title == null ? "" : item.title;
            String key = item.pkg + "\u0000" + title;
            List<NotificationStore.Item> group = groups.get(key);
            if (group == null) {
                group = new ArrayList<>();
                groups.put(key, group);
            }
            group.add(item);
        }
        final Map<String, NotificationStore.Item> headers =
                new java.util.HashMap<>();
        for (Map.Entry<String, List<NotificationStore.Item>> entry : groups.entrySet()) {
            List<NotificationStore.Item> group = entry.getValue();
            if (entry.getKey().equals(expandedGroupKey) && !group.isEmpty()) {
                NotificationStore.Item sample = group.get(0);
                String groupTitle = sample.title == null ? "" : sample.title;
                List<NotificationStore.Item> full = store.queryPage(sample.pkg,
                        search.getText() == null ? "" : search.getText().toString(),
                        selectedCategory, onlyUnread, onlyPinned, 0);
                List<NotificationStore.Item> matching = new ArrayList<>();
                for (NotificationStore.Item item : full) {
                    String itemTitle = item.title == null ? "" : item.title;
                    if (itemTitle.equals(groupTitle)) {
                        matching.add(item);
                    }
                }
                if (!matching.isEmpty()) {
                    group = matching;
                    groups.put(entry.getKey(), group);
                }
            }
            NotificationStore.Item latest = group.get(0);
            boolean pinnedAny = false;
            NotificationStore.Item pinnedPreview = null;
            for (NotificationStore.Item item : group) {
                if (item.postTime > latest.postTime) {
                    latest = item;
                }
                pinnedAny = pinnedAny || item.pinned;
                if (item.pinned && (pinnedPreview == null || item.postTime > pinnedPreview.postTime)) {
                    pinnedPreview = item;
                }
            }
            NotificationStore.Item preview = pinnedPreview != null ? pinnedPreview : latest;
            Integer totalCount = totals == null ? null : totals.get(entry.getKey());
            latest.groupCount = totalCount == null ? group.size() : Math.max(group.size(), totalCount);
            long[] memberIds = new long[group.size()];
            for (int i = 0; i < group.size(); i++) {
                memberIds[i] = group.get(i).id;
            }
            latest.groupMemberIds = memberIds;
            latest.groupPinned = pinnedAny;
            latest.groupPreviewText = preview.text;
            latest.groupPreviewCategory = preview.category;
            latest.groupPreviewTime = preview.postTime;
            latest.groupKey = entry.getKey();
            latest.child = false;
            latest.expanded = entry.getKey().equals(expandedGroupKey);
            boolean allSelected = selecting;
            for (NotificationStore.Item item : group) {
                if (!selectedIds.contains(item.id)) {
                    allSelected = false;
                    break;
                }
            }
            latest.groupAllSelected = allSelected;
            headers.put(entry.getKey(), latest);
        }
        List<NotificationStore.Item> headerList = new ArrayList<>(headers.values());
        Collections.sort(headerList, new Comparator<NotificationStore.Item>() {
            @Override
            public int compare(NotificationStore.Item a, NotificationStore.Item b) {
                if (a.groupPinned != b.groupPinned) {
                    return a.groupPinned ? -1 : 1;
                }
                if (a.postTime == b.postTime) {
                    return 0;
                }
                return a.postTime > b.postTime ? -1 : 1;
            }
        });
        List<NotificationStore.Item> out = new ArrayList<>();
        for (NotificationStore.Item header : headerList) {
            out.add(header);
            if (!header.expanded) {
                continue;
            }
            List<NotificationStore.Item> group = groups.get(header.groupKey);
            List<NotificationStore.Item> children = new ArrayList<>();
            for (NotificationStore.Item item : group) {
                NotificationStore.Item child = item.id == header.id ? item.copy() : item;
                child.child = true;
                child.groupCount = 1;
                child.expanded = false;
                children.add(child);
            }
            Collections.sort(children, new Comparator<NotificationStore.Item>() {
                @Override
                public int compare(NotificationStore.Item a, NotificationStore.Item b) {
                    if (a.pinned != b.pinned) {
                        return a.pinned ? -1 : 1;
                    }
                    if (a.postTime == b.postTime) {
                        return 0;
                    }
                    return a.postTime > b.postTime ? -1 : 1;
                }
            });
            out.addAll(children);
        }
        return out;
    }

    private void updateFilterUi() {
        if (btnFilter != null) {
            boolean active = selectedPkg != null || selectedCategory != null || onlyUnread || onlyPinned;
            btnFilter.setImageTintList(ColorStateList.valueOf(
                    getColor(active ? R.color.accent : R.color.muted)));
        }
        if (btnUnread != null) {
            btnUnread.setBackgroundResource(onlyUnread ? R.drawable.bg_glass_tint : R.drawable.bg_glass_pill);
            btnUnread.setTextColor(getColor(onlyUnread ? R.color.glass_active_text : R.color.chip_ink));
            btnUnread.setTypeface(null, onlyUnread ? Typeface.BOLD : Typeface.NORMAL);
        }
        if (btnPinned != null) {
            btnPinned.setBackgroundResource(onlyPinned ? R.drawable.bg_glass_tint : R.drawable.bg_glass_pill);
            btnPinned.setTextColor(getColor(onlyPinned ? R.color.glass_active_text : R.color.chip_ink));
            btnPinned.setTypeface(null, onlyPinned ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private LinearLayout filterGroupRow(String title, String value, boolean chevron,
                                        final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        row.setPadding(dp(14), 0, dp(14), 0);
        row.setBackgroundResource(R.drawable.bg_glass_16);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(8);
        row.setLayoutParams(rowLp);
        row.setClickable(true);
        row.setFocusable(true);

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(15f);
        label.setTextColor(getColor(R.color.text));
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);

        if (value != null) {
            TextView valueView = new TextView(this);
            valueView.setText(value);
            valueView.setTextSize(13f);
            valueView.setTextColor(getColor(R.color.muted));
            row.addView(valueView);
        }

        if (chevron) {
            TextView arrow = new TextView(this);
            arrow.setText("›");
            arrow.setTextSize(20f);
            arrow.setTextColor(getColor(R.color.muted));
            arrow.setPadding(dp(8), 0, 0, 0);
            row.addView(arrow);
        }
        if (action != null) {
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    action.run();
                }
            });
        }
        return row;
    }

    private View filterGroupDivider() {
        View divider = new View(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        divider.setBackgroundColor(getColor(R.color.divider));
        return divider;
    }

    private String appLabel(String pkg) {
        if (pkg == null) {
            return "全部";
        }
        for (NotificationStore.AppEntry entry : appEntries) {
            if (entry.pkg != null && entry.pkg.equals(pkg)
                    && !TextUtils.isEmpty(entry.label)) {
                return entry.label;
            }
        }
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private void showFilterSheetNew() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_sheet);
        root.setPadding(dp(20), dp(10), dp(20), dp(24));

        View handle = new View(this);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(36), dp(5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(8);
        handle.setLayoutParams(hp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        root.addView(handle);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("筛选");
        title.setTextSize(20f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(getColor(R.color.text));
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);
        TextView done = new TextView(this);
        done.setText("完成");
        done.setTextSize(14f);
        done.setTextColor(getColor(R.color.glass_active_text));
        done.setTypeface(null, Typeface.BOLD);
        done.setBackgroundResource(R.drawable.bg_glass_tint);
        done.setPadding(dp(14), dp(8), dp(14), dp(8));
        done.setClickable(true);
        done.setFocusable(true);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        header.addView(done);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(12);
        header.setLayoutParams(hlp);
        root.addView(header);

        TextView rangeLabel = new TextView(this);
        rangeLabel.setText("范围");
        rangeLabel.setTextSize(12f);
        rangeLabel.setTextColor(getColor(R.color.muted));
        rangeLabel.setPadding(dp(4), 0, 0, dp(6));
        root.addView(rangeLabel);

        LinearLayout rangeGroup = new LinearLayout(this);
        rangeGroup.setOrientation(LinearLayout.VERTICAL);
        LinearLayout appRow = filterGroupRow("App",
                selectedPkg == null ? "全部" : appLabel(selectedPkg), true, new Runnable() {
            @Override
            public void run() {
                dialog.dismiss();
                showAppSheet(null, new Runnable() {
                    @Override
                    public void run() {
                        showFilterSheetNew();
                    }
                });
            }
        });
        rangeGroup.addView(appRow);
        LinearLayout categoryRow = filterGroupRow("分类",
                selectedCategory == null ? "全部" : selectedCategory, true, new Runnable() {
            @Override
            public void run() {
                dialog.dismiss();
                showCategorySheet(null, new Runnable() {
                    @Override
                    public void run() {
                        showFilterSheetNew();
                    }
                });
            }
        });
        rangeGroup.addView(categoryRow);
        root.addView(rangeGroup);

        TextView stateLabel = new TextView(this);
        stateLabel.setText("状态");
        stateLabel.setTextSize(12f);
        stateLabel.setTextColor(getColor(R.color.muted));
        stateLabel.setPadding(dp(4), dp(16), 0, dp(6));
        root.addView(stateLabel);

        LinearLayout stateGroup = new LinearLayout(this);
        stateGroup.setOrientation(LinearLayout.VERTICAL);

        final TextView unreadMark = new TextView(this);
        unreadMark.setText(onlyUnread ? "✓" : "");
        unreadMark.setTextSize(18f);
        unreadMark.setTextColor(getColor(R.color.accent));
        LinearLayout unreadRow = filterGroupRow("只看未读", null, false, new Runnable() {
            @Override
            public void run() {
                onlyUnread = !onlyUnread;
                unreadMark.setText(onlyUnread ? "✓" : "");
                updateFilterUi();
                applyList();
            }
        });
        unreadRow.addView(unreadMark);
        stateGroup.addView(unreadRow);

        final TextView pinnedMark = new TextView(this);
        pinnedMark.setText(onlyPinned ? "✓" : "");
        pinnedMark.setTextSize(18f);
        pinnedMark.setTextColor(getColor(R.color.accent));
        LinearLayout pinnedRow = filterGroupRow("只看置顶", null, false, new Runnable() {
            @Override
            public void run() {
                onlyPinned = !onlyPinned;
                pinnedMark.setText(onlyPinned ? "✓" : "");
                updateFilterUi();
                applyList();
            }
        });
        pinnedRow.addView(pinnedMark);
        stateGroup.addView(pinnedRow);
        root.addView(stateGroup);

        TextView reset = new TextView(this);
        reset.setText("清除全部筛选");
        reset.setTextSize(14f);
        reset.setTextColor(getColor(R.color.glass_active_text));
        reset.setBackgroundResource(R.drawable.bg_glass_pill);
        reset.setGravity(Gravity.CENTER);
        reset.setMinimumHeight(dp(48));
        reset.setPadding(dp(16), dp(10), dp(16), dp(10));
        reset.setClickable(true);
        reset.setFocusable(true);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectedPkg = null;
                selectedCategory = null;
                onlyUnread = false;
                onlyPinned = false;
                unreadMark.setText("");
                pinnedMark.setText("");
                updateCategoryButton();
                updateFilterUi();
                applyList();
                dialog.dismiss();
            }
        });
        root.addView(reset);

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        final View contentRoot = findViewById(android.R.id.content);
        if (Build.VERSION.SDK_INT >= 31) {
            contentRoot.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    dp(12), dp(12), android.graphics.Shader.TileMode.CLAMP));
        }
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (Build.VERSION.SDK_INT >= 31) {
                    contentRoot.setRenderEffect(null);
                }
            }
        });
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.35f);
            w.setWindowAnimations(R.style.SheetAnim);
            if (Build.VERSION.SDK_INT >= 31) {
                w.setBackgroundBlurRadius(dp(20));
            }
        }
    }

    private TextView filterSheetRow(String text) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(14f);
        row.setTextColor(getColor(R.color.text));
        row.setBackgroundResource(R.drawable.bg_glass_16);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private void showFilterSheet() {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        TextView app = filterSheetRow("App：" + (selectedPkg == null ? "全部" : selectedPkg));
        app.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                showAppSheet();
            }
        });
        box.addView(app);

        TextView category = filterSheetRow("分类：" + (selectedCategory == null ? "全部" : selectedCategory));
        category.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                showCategorySheet();
            }
        });
        box.addView(category);

        final CheckBox unread = new CheckBox(this);
        unread.setText("只看未读");
        unread.setTextSize(14f);
        unread.setTextColor(getColor(R.color.text));
        unread.setButtonTintList(ColorStateList.valueOf(getColor(R.color.accent)));
        unread.setChecked(onlyUnread);
        unread.setPadding(dp(4), dp(5), dp(4), dp(5));
        unread.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onlyUnread = unread.isChecked();
                updateFilterUi();
                applyList();
            }
        });
        box.addView(unread);

        final CheckBox pinned = new CheckBox(this);
        pinned.setText("只看置顶");
        pinned.setTextSize(14f);
        pinned.setTextColor(getColor(R.color.text));
        pinned.setButtonTintList(ColorStateList.valueOf(getColor(R.color.accent)));
        pinned.setChecked(onlyPinned);
        pinned.setPadding(dp(4), dp(5), dp(4), dp(5));
        pinned.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onlyPinned = pinned.isChecked();
                updateFilterUi();
                applyList();
            }
        });
        box.addView(pinned);

        TextView reset = filterSheetRow("清除全部筛选");
        reset.setTextColor(getColor(R.color.accent));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectedPkg = null;
                selectedCategory = null;
                onlyUnread = false;
                onlyPinned = false;
                updateCategoryButton();
                updateFilterUi();
                applyList();
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
            }
        });
        box.addView(reset);
        holder[0] = showGlassDialog("筛选", box, null, "完成", false, null);
    }

    private void showTrashDialog() {
        List<NotificationStore.Item> trash = store.queryTrash();
        if (trash.isEmpty()) {
            Toast.makeText(this, "回收站是空的", Toast.LENGTH_SHORT).show();
            return;
        }
        final Dialog[] holder = new Dialog[1];
        final Set<Long> selected = new HashSet<>();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView restoreAll = new TextView(this);
        restoreAll.setText("全部恢复");
        restoreAll.setTextSize(13f);
        restoreAll.setTextColor(getColor(R.color.accent));
        restoreAll.setGravity(Gravity.CENTER);
        restoreAll.setPadding(dp(8), dp(8), dp(8), dp(12));
        restoreAll.setClickable(true);
        restoreAll.setFocusable(true);
        restoreAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                store.restoreAllTrash();
                refresh();
            }
        });
        final TextView restoreSelected = new TextView(this);
        restoreSelected.setText("恢复选中 (0)");
        restoreSelected.setTextSize(13f);
        restoreSelected.setTextColor(getColor(R.color.accent));
        restoreSelected.setGravity(Gravity.CENTER);
        restoreSelected.setPadding(dp(8), dp(8), dp(8), dp(12));
        restoreSelected.setAlpha(0.4f);
        restoreSelected.setClickable(true);
        restoreSelected.setFocusable(true);
        restoreSelected.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selected.isEmpty()) {
                    return;
                }
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                for (Long id : new ArrayList<>(selected)) {
                    store.restore(id);
                }
                refresh();
            }
        });
        final TextView deleteSelected = new TextView(this);
        deleteSelected.setText("删除选中 (0)");
        deleteSelected.setTextSize(13f);
        deleteSelected.setTextColor(getColor(R.color.danger));
        deleteSelected.setGravity(Gravity.CENTER);
        deleteSelected.setPadding(dp(8), dp(8), dp(8), dp(12));
        deleteSelected.setAlpha(0.4f);
        deleteSelected.setClickable(true);
        deleteSelected.setFocusable(true);
        deleteSelected.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selected.isEmpty()) {
                    return;
                }
                confirmDeleteSelectedTrash(new ArrayList<>(selected), holder);
            }
        });
        actions.addView(restoreAll, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(restoreSelected, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(deleteSelected, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(actions);
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        for (int i = 0; i < trash.size(); i++) {
            final NotificationStore.Item item = trash.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_glass_16);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(8);
            row.setLayoutParams(rowLp);

            final ImageView check = new ImageView(this);
            LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(dp(26), dp(26));
            checkLp.rightMargin = dp(10);
            check.setLayoutParams(checkLp);
            check.setImageResource(R.drawable.ic_todo_off);
            check.setPadding(dp(2), dp(2), dp(2), dp(2));
            row.addView(check);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView title = new TextView(this);
            String label = TextUtils.isEmpty(item.label) ? item.pkg : item.label;
            title.setText(TextUtils.isEmpty(item.title) ? label : item.title);
            title.setTextSize(14f);
            title.setTextColor(getColor(R.color.text));
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            left.addView(title);

            TextView text = new TextView(this);
            text.setText(item.text == null ? "" : item.text);
            text.setTextSize(12f);
            text.setTextColor(getColor(R.color.snippet));
            text.setMaxLines(2);
            text.setEllipsize(TextUtils.TruncateAt.END);
            left.addView(text);

            TextView meta = new TextView(this);
            meta.setText("删除于 " + fmt.format(new Date(item.deleteTime))
                    + " · " + (item.pkg.equals(NotificationStore.MANUAL_PKG) ? "待办" : label));
            meta.setTextSize(10f);
            meta.setTextColor(getColor(R.color.muted));
            left.addView(meta);
            row.addView(left);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selected.contains(item.id)) {
                        selected.remove(item.id);
                        check.setImageResource(R.drawable.ic_todo_off);
                    } else {
                        selected.add(item.id);
                        check.setImageResource(R.drawable.ic_todo_on);
                    }
                    restoreSelected.setText("恢复选中 (" + selected.size() + ")");
                    deleteSelected.setText("删除选中 (" + selected.size() + ")");
                    restoreSelected.setAlpha(selected.isEmpty() ? 0.4f : 1f);
                    deleteSelected.setAlpha(selected.isEmpty() ? 0.4f : 1f);
                }
            });
            box.addView(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        int h = trash.size() > 5 ? dp(380) : FrameLayout.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, h));
        holder[0] = showGlassDialog("回收站", scroll, null, "清空", true, new Runnable() {
            @Override
            public void run() {
                confirmClearTrash();
            }
        });
    }

    private void confirmDeleteSelectedTrash(final List<Long> ids, final Dialog[] trashHolder) {
        int count = ids == null ? 0 : ids.size();
        if (count == 0) {
            return;
        }
        TextView body = new TextView(this);
        body.setText("选中的 " + count + " 条内容会被永久删除，无法恢复");
        body.setTextSize(14f);
        body.setTextColor(getColor(R.color.snippet));
        showGlassDialog("删除选中的 " + count + " 条？", body, "取消", "永久删除", true, new Runnable() {
            @Override
            public void run() {
                store.purgeTrashSelected(ids);
                if (trashHolder != null && trashHolder[0] != null) {
                    trashHolder[0].dismiss();
                }
                refresh();
            }
        });
    }

    private void confirmClearTrash() {
        int count = store.trashCount();
        TextView body = new TextView(this);
        body.setText("回收站里的 " + count + " 条内容会被永久删除，无法恢复。");
        body.setTextSize(14f);
        body.setTextColor(getColor(R.color.snippet));
        showGlassDialog("清空回收站？", body, "取消", "永久删除", true, new Runnable() {
            @Override
            public void run() {
                store.purgeAllTrash();
                refresh();
            }
        });
    }

    private void showTrashKeepDialog() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        final int[] options = new int[]{1, 7, 30};
        final String[] labels = new String[]{"1 天", "7 天", "30 天"};
        for (int i = 0; i < options.length; i++) {
            final int days = options[i];
            TextView row = new TextView(this);
            row.setText(labels[i]);
            row.setTextSize(14f);
            row.setTextColor(getColor(R.color.text));
            row.setBackgroundResource(R.drawable.bg_glass_16);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    TrashRules.save(MainActivity.this, days);
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    store.purgeExpiredTrash(days);
                    refresh();
                }
            });
            list.addView(row);
        }
        TextView custom = new TextView(this);
        custom.setText("自定义");
        custom.setTextSize(14f);
        custom.setTextColor(getColor(R.color.text));
        custom.setBackgroundResource(R.drawable.bg_glass_16);
        custom.setPadding(dp(14), dp(12), dp(14), dp(12));
        custom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                final EditText input = makeInput("输入天数，1-365", String.valueOf(TrashRules.days(MainActivity.this)), false);
                input.setInputType(InputType.TYPE_CLASS_NUMBER);
                showGlassDialog("自定义保留时长", input, "取消", "保存", false, new Runnable() {
                    @Override
                    public void run() {
                        try {
                            int days = Integer.parseInt(input.getText().toString().trim());
                            if (days < 1 || days > 365) {
                                Toast.makeText(MainActivity.this, "请输入 1-365 天", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            TrashRules.save(MainActivity.this, days);
                            store.purgeExpiredTrash(days);
                            refresh();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this, "请输入 1-365 天", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = dp(8);
        custom.setLayoutParams(cp);
        list.addView(custom);
        holder[0] = showGlassDialog("回收站保留时长", list, null, "关闭", false, null);
    }

    private void showCleanupDialog() {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        final int[] options = new int[]{1, 24, 168};
        final String[] labels = new String[]{"1 小时", "24 小时", "7 天"};
        for (int i = 0; i < options.length; i++) {
            final int hour = options[i];
            TextView row = new TextView(this);
            row.setText(labels[i]);
            row.setTextSize(14f);
            row.setTextColor(getColor(R.color.text));
            row.setBackgroundResource(R.drawable.bg_glass_16);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CleanupRules.save(MainActivity.this, hour);
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    updateSettingsUi();
                }
            });
            list.addView(row);
        }
        TextView custom = new TextView(this);
        custom.setText("自定义");
        custom.setTextSize(14f);
        custom.setTextColor(getColor(R.color.text));
        custom.setBackgroundResource(R.drawable.bg_glass_16);
        custom.setPadding(dp(14), dp(12), dp(14), dp(12));
        custom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                final EditText input = makeInput("输入小时数，1-720", String.valueOf(CleanupRules.hours(MainActivity.this)), false);
                input.setInputType(InputType.TYPE_CLASS_NUMBER);
                showGlassDialog("自定义清理时长", input, "取消", "保存", false, new Runnable() {
                    @Override
                    public void run() {
                        try {
                            int h = Integer.parseInt(input.getText().toString().trim());
                            if (h < 1 || h > 720) {
                                Toast.makeText(MainActivity.this, "请输入 1-720 小时", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            CleanupRules.save(MainActivity.this, h);
                            updateSettingsUi();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this, "请输入 1-720 小时", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = dp(8);
        custom.setLayoutParams(cp);
        list.addView(custom);
        holder[0] = showGlassDialog("自动清理时长", list, null, "关闭", false, null);
    }

    private String autoTodoScopeLabel(Set<String> excluded) {
        return "不检查的 App：" + (excluded.isEmpty() ? "未设置（全部）" : excluded.size() + " 个");
    }

    private void showAutoTodoDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final CheckBox enable = new CheckBox(this);
        enable.setText("开启 AI 自动待办");
        enable.setTextSize(14f);
        enable.setTextColor(getColor(R.color.text));
        enable.setButtonTintList(ColorStateList.valueOf(getColor(R.color.accent)));
        enable.setChecked(prefs.getBoolean("ai_todo_auto", false));
        box.addView(enable);

        TextView tip = new TextView(this);
        tip.setText("每条新通知都会调用 AI 判断是否生成待办，会消耗 token；关闭后只有手动 AI 检查");
        tip.setTextSize(12f);
        tip.setTextColor(getColor(R.color.muted));
        tip.setPadding(0, dp(4), 0, dp(10));
        box.addView(tip);

        final Set<String> excluded = new HashSet<>(
                prefs.getStringSet("ai_todo_auto_excluded", Collections.<String>emptySet()));
        final TextView scope = new TextView(this);
        scope.setText(autoTodoScopeLabel(excluded));
        scope.setTextSize(13f);
        scope.setTextColor(getColor(R.color.text));
        scope.setBackgroundResource(R.drawable.bg_glass_16);
        scope.setPadding(dp(14), dp(11), dp(14), dp(11));
        scope.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAutoTodoScopeDialog(excluded, scope);
            }
        });
        box.addView(scope);

        TextView prefLabel = new TextView(this);
        prefLabel.setText("自动生成偏好（可多选）");
        prefLabel.setTextSize(12f);
        prefLabel.setTextColor(getColor(R.color.muted));
        prefLabel.setPadding(0, dp(12), 0, dp(4));
        box.addView(prefLabel);
        final Set<String> selected = AiTodoOptions.selected(this);
        final List<CheckBox> optionBoxes = new ArrayList<>();
        for (int i = 0; i < AiTodoOptions.KEYS.length; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(AiTodoOptions.LABELS[i]);
            cb.setTextSize(13f);
            cb.setTextColor(getColor(R.color.text));
            cb.setButtonTintList(ColorStateList.valueOf(getColor(R.color.accent)));
            cb.setChecked(selected.contains(AiTodoOptions.KEYS[i]));
            cb.setPadding(0, dp(3), 0, dp(3));
            optionBoxes.add(cb);
            box.addView(cb);
        }

        final Set<String> custom = AiTodoOptions.custom(this);
        final Set<String> customEnabled = AiTodoOptions.customEnabled(this);
        final LinearLayout customList = new LinearLayout(this);
        customList.setOrientation(LinearLayout.VERTICAL);
        box.addView(customList);
        for (String text : custom) {
            addCustomPrefRow(customList, custom, customEnabled, text);
        }
        TextView addCustom = new TextView(this);
        addCustom.setText("＋ 自定义偏好");
        addCustom.setTextSize(13f);
        addCustom.setTextColor(getColor(R.color.accent));
        addCustom.setPadding(dp(4), dp(8), dp(4), dp(8));
        addCustom.setClickable(true);
        addCustom.setFocusable(true);
        addCustom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final EditText input = makeInput("输入自定义偏好", "", false);
                showGlassDialog("自定义偏好", input, "取消", "添加", false, new Runnable() {
                    @Override
                    public void run() {
                        String value = input.getText().toString().trim();
                        if (value.isEmpty()) {
                            return;
                        }
                        if (value.length() > 80) {
                            value = value.substring(0, 80);
                        }
                        if (custom.add(value)) {
                            customEnabled.add(value);
                            addCustomPrefRow(customList, custom, customEnabled, value);
                        }
                    }
                });
            }
        });
        box.addView(addCustom);
        showGlassDialog("AI 自动待办", box, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                if (enable.isChecked() && !AiClient.isConfigured(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "先在 AI 设置里填好接口、模型和密钥", Toast.LENGTH_LONG).show();
                    return;
                }
                Set<String> chosen = new HashSet<>();
                for (int i = 0; i < optionBoxes.size(); i++) {
                    if (optionBoxes.get(i).isChecked()) {
                        chosen.add(AiTodoOptions.KEYS[i]);
                    }
                }
                AiTodoOptions.save(MainActivity.this, chosen);
                AiTodoOptions.saveCustom(MainActivity.this, custom);
                AiTodoOptions.saveCustomEnabled(MainActivity.this, customEnabled);
                prefs.edit().putBoolean("ai_todo_auto", enable.isChecked())
                        .putStringSet("ai_todo_auto_excluded", new HashSet<>(excluded))
                        .apply();
                updateSettingsUi();
            }
        });
    }

    private void addCustomPrefRow(final LinearLayout list, final Set<String> custom,
                                  final Set<String> enabled, final String text) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_glass_16);
        row.setPadding(0, dp(4), dp(6), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);

        CheckBox checkbox = new CheckBox(this);
        checkbox.setButtonTintList(ColorStateList.valueOf(getColor(R.color.accent)));
        checkbox.setChecked(enabled.contains(text));
        checkbox.setPadding(0, 0, 0, 0);
        checkbox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (((CheckBox) v).isChecked()) {
                    enabled.add(text);
                } else {
                    enabled.remove(text);
                }
            }
        });
        row.addView(checkbox);

        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(13f);
        label.setTextColor(getColor(R.color.text));
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);

        TextView remove = new TextView(this);
        remove.setText("×");
        remove.setTextSize(18f);
        remove.setTextColor(getColor(R.color.muted));
        remove.setPadding(dp(8), dp(2), dp(8), dp(2));
        remove.setClickable(true);
        remove.setFocusable(true);
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                custom.remove(text);
                enabled.remove(text);
                list.removeView(row);
            }
        });
        row.addView(remove);
        list.addView(row);
    }

    private void showAutoTodoScopeDialog(final Set<String> excluded, final TextView scope) {
        final List<NotificationStore.AppEntry> apps = loadLauncherApps();
        if (apps.isEmpty()) {
            Toast.makeText(this, "没有找到可选择的 App", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<CheckBox> boxes = new ArrayList<>();
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (NotificationStore.AppEntry app : apps) {
            CheckBox cb = new CheckBox(this);
            cb.setText(app.label);
            cb.setTextSize(14f);
            cb.setTextColor(getColor(R.color.text));
            cb.setButtonTintList(ColorStateList.valueOf(getColor(R.color.accent)));
            cb.setChecked(excluded.contains(app.pkg));
            cb.setPadding(0, dp(5), 0, dp(5));
            boxes.add(cb);
            list.addView(cb);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(list, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        int h = apps.size() > 8 ? dp(360) : FrameLayout.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, h));
        showGlassDialog("不检查的 App", scroll, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                excluded.clear();
                for (int i = 0; i < apps.size(); i++) {
                    if (boxes.get(i).isChecked()) {
                        excluded.add(apps.get(i).pkg);
                    }
                }
                scope.setText(autoTodoScopeLabel(excluded));
            }
        });
    }

    private TextView todoActionButton(String text, int color, final Runnable action) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextSize(12f);
        button.setTextColor(getColor(color));
        button.setGravity(Gravity.CENTER);
        button.setBackgroundResource(R.drawable.bg_glass_16);
        button.setPadding(dp(8), dp(11), dp(8), dp(11));
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (action != null) {
                    action.run();
                }
            }
        });
        return button;
    }

    private void showTodoDetail(final NotificationStore.Item item) {
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        String label = TextUtils.isEmpty(item.label) ? item.pkg : item.label;

        TextView title = new TextView(this);
        title.setText(TextUtils.isEmpty(item.title) ? label : item.title);
        title.setTextSize(20f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(getColor(R.color.text));
        box.addView(title);

        TextView note = new TextView(this);
        note.setText(item.text == null ? "" : item.text);
        note.setTextSize(14f);
        note.setTextColor(getColor(R.color.snippet));
        note.setLineSpacing(dp(3), 1f);
        note.setPadding(0, dp(10), 0, dp(10));
        box.addView(note);

        TextView meta = new TextView(this);
        meta.setText(label + " · " + (TextUtils.isEmpty(item.category) ? "其他" : item.category)
                + " · " + new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(item.postTime)));
        meta.setTextSize(12f);
        meta.setTextColor(getColor(R.color.muted));
        box.addView(meta);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionLp.topMargin = dp(16);
        actions.setLayoutParams(actionLp);

        TextView edit = todoActionButton("编辑", R.color.text, new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                showEditTodoDialog(item);
            }
        });
        TextView delete = todoActionButton("删除", R.color.danger, new Runnable() {
            @Override
            public void run() {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                confirmDeleteTodo(item);
            }
        });
        TextView pinText = todoActionButton(item.pinned ? "取消置顶" : "置顶", R.color.text, new Runnable() {
            @Override
            public void run() {
                store.setPinnedByUser(item.id, !item.pinned);
                refreshTodo();
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        edit.setLayoutParams(new LinearLayout.LayoutParams(lp));
        delete.setLayoutParams(new LinearLayout.LayoutParams(lp));
        pinText.setLayoutParams(new LinearLayout.LayoutParams(lp));
        actions.addView(edit);
        actions.addView(delete);
        actions.addView(pinText);
        box.addView(actions);

        holder[0] = showGlassDialog("待办", box, null, "关闭", false, null);
    }

    private void showEditTodoDialog(final NotificationStore.Item item) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final EditText title = makeInput("标题", item.title == null ? "" : item.title, false);
        box.addView(title);

        final EditText note = new EditText(this);
        note.setTextSize(14f);
        note.setTextColor(getColor(R.color.text));
        note.setHintTextColor(getColor(R.color.placeholder));
        note.setHint("备注");
        note.setText(item.text == null ? "" : item.text);
        note.setBackgroundResource(R.drawable.bg_glass_16);
        note.setPadding(dp(14), dp(12), dp(14), dp(12));
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setMinLines(2);
        note.setGravity(Gravity.TOP | Gravity.START);
        box.addView(note);

        final EditText category = makeInput("分类", item.category == null ? "" : item.category, false);
        box.addView(category);
        showGlassDialog("编辑待办", box, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                String t = title.getText().toString().trim();
                if (t.isEmpty()) {
                    return;
                }
                store.updateTodo(item.id, t, note.getText().toString().trim(),
                        category.getText().toString().trim());
                refreshTodo();
            }
        });
    }

    private void confirmDeleteTodo(final NotificationStore.Item item) {
        TextView message = new TextView(this);
        message.setText("确定删除这条待办？");
        message.setTextSize(14f);
        message.setTextColor(getColor(R.color.snippet));
        showGlassDialog("删除待办", message, "取消", "删除", true, new Runnable() {
            @Override
            public void run() {
                store.delete(item.id);
                refreshTodo();
            }
        });
    }

    private void showConversationDialog(final NotificationStore.Item latest) {
        if (detailDialog != null && detailDialog.isShowing()) {
            return;
        }
        String label = latest.label == null ? latest.pkg : latest.label;
        String title = latest.title == null ? label : latest.title;
        final List<NotificationStore.Item> messages = store.queryConversation(latest.pkg, latest.title);
        if (messages.isEmpty()) {
            showItem(latest);
            return;
        }
        final Dialog[] holder = new Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        for (int i = 0; i < messages.size(); i++) {
            final NotificationStore.Item msg = messages.get(i);
            TextView row = new TextView(this);
            String text = msg.text == null ? "" : msg.text;
            row.setText(fmt.format(new Date(msg.postTime)) + "\n" + text);
            row.setTextSize(14f);
            row.setTextColor(getColor(R.color.text));
            row.setLineSpacing(dp(3), 1f);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackgroundResource(R.drawable.bg_glass_16);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(8);
            row.setLayoutParams(rowLp);
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                            new Runnable() {
                                @Override
                                public void run() {
                                    showItem(msg);
                                }
                            }, 120);
                }
            });
            box.addView(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        int h = messages.size() > 6 ? dp(380) : FrameLayout.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, h));
        holder[0] = showGlassDialog(title + " · " + messages.size() + " 条",
                scroll, null, "关闭", false, null);
        detailDialog = holder[0];
    }

    private void updateCategoryButton() {
        if (btnCategory == null) {
            return;
        }
        boolean active = selectedCategory != null;
        btnCategory.setText(active ? "分类：" + selectedCategory : "分类 ▾");
        btnCategory.setBackgroundResource(active ? R.drawable.bg_glass_tint : R.drawable.bg_glass_pill);
        btnCategory.setTextColor(getColor(active ? R.color.glass_active_text : R.color.chip_ink));
        btnCategory.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void showCategorySheet() {
        showCategorySheet(null);
    }

    private void showCategorySheet(final Runnable afterPick) {
        showCategorySheet(afterPick, null);
    }

    private void showCategorySheet(final Runnable afterPick, final Runnable afterDismiss) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_sheet);
        root.setPadding(dp(16), dp(12), dp(16), dp(18));

        View handle = new View(this);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(38), dp(5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(14);
        handle.setLayoutParams(hp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        root.addView(handle);

        TextView title = new TextView(this);
        title.setText("按分类筛选");
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(getColor(R.color.text));
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("选一个分类，只看这类通知");
        sub.setTextSize(12f);
        sub.setTextColor(getColor(R.color.muted));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        sub.setLayoutParams(subLp);
        root.addView(sub);

        String[] cats = {null, "验证码", "快递", "账单", "工作", "社交", "其他"};
        for (int rowStart = 0; rowStart < cats.length; rowStart += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int i = rowStart; i < Math.min(rowStart + 4, cats.length); i++) {
                final String cat = cats[i];
                boolean active = TextUtils.equals(cat, selectedCategory);
                TextView opt = new TextView(this);
                opt.setText(cat == null ? "全部分类" : cat);
                opt.setTextSize(13f);
                opt.setGravity(Gravity.CENTER);
                opt.setPadding(dp(14), 0, dp(14), 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(40));
                lp.rightMargin = dp(9);
                lp.bottomMargin = dp(9);
                opt.setLayoutParams(lp);
                opt.setBackgroundResource(active ? R.drawable.bg_glass_tint : R.drawable.bg_glass_pill);
                opt.setTextColor(getColor(active ? R.color.glass_active_text : R.color.chip_ink));
                opt.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
                opt.setClickable(true);
                opt.setFocusable(true);
                addPressAnimation(opt);
                opt.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        aiResultIds = null;
                        selectedCategory = cat;
                        updateCategoryButton();
                        applyList();
                        dialog.dismiss();
                        if (afterPick != null) {
                            afterPick.run();
                        }
                    }
                });
                row.addView(opt);
            }
            root.addView(row);
        }
        dialog.setContentView(root);
        if (afterDismiss != null) {
            dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(android.content.DialogInterface d) {
                    afterDismiss.run();
                }
            });
        }
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setWindowAnimations(R.style.SheetAnim);
        }
        dialog.show();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
    }

    private void rebuildAppList() {
        List<NotificationStore.AppEntry> entries = new ArrayList<>();
        entries.add(new NotificationStore.AppEntry(null, "全部 App"));
        entries.addAll(store.apps());
        boolean changed = entries.size() != appEntries.size();
        if (!changed) {
            for (int i = 0; i < entries.size(); i++) {
                NotificationStore.AppEntry a = entries.get(i);
                NotificationStore.AppEntry b = appEntries.get(i);
                if (!TextUtils.equals(a.pkg, b.pkg) || !TextUtils.equals(a.label, b.label)) {
                    changed = true;
                    break;
                }
            }
        }
        if (!changed) {
            return;
        }
        boolean selectedExists = false;
        for (NotificationStore.AppEntry e : entries) {
            if (TextUtils.equals(e.pkg, selectedPkg)) {
                selectedExists = true;
                break;
            }
        }
        if (!selectedExists) {
            selectedPkg = null;
        }
        appEntries.clear();
        appEntries.addAll(entries);
        updateAppButton();
    }

    private void updateAppButton() {
        if (btnApp == null) {
            return;
        }
        boolean active = selectedPkg != null;
        String label = null;
        if (active) {
            for (NotificationStore.AppEntry entry : appEntries) {
                if (TextUtils.equals(entry.pkg, selectedPkg)) {
                    label = entry.label;
                    break;
                }
            }
        }
        if (label == null) {
            active = false;
            selectedPkg = null;
            label = "全部 App";
        }
        btnApp.setText((active ? "App：" + label : label) + " ▾");
        btnApp.setBackgroundResource(active ? R.drawable.bg_glass_tint : R.drawable.bg_glass_pill);
        btnApp.setTextColor(getColor(active ? R.color.glass_active_text : R.color.chip_ink));
        btnApp.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void showAppSheet() {
        showAppSheet(null);
    }

    private void showAppSheet(final Runnable afterPick) {
        showAppSheet(afterPick, null);
    }

    private void showAppSheet(final Runnable afterPick, final Runnable afterDismiss) {
        if (appEntries.isEmpty()) {
            appEntries.add(new NotificationStore.AppEntry(null, "全部 App"));
        }
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_sheet);
        root.setPadding(dp(16), dp(12), dp(16), dp(18));

        View handle = new View(this);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(38), dp(5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(14);
        handle.setLayoutParams(hp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        root.addView(handle);

        TextView title = new TextView(this);
        title.setText("按 App 筛选");
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(getColor(R.color.text));
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("选一个 App，只看它的通知");
        sub.setTextSize(12f);
        sub.setTextColor(getColor(R.color.muted));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        sub.setLayoutParams(subLp);
        root.addView(sub);

        ScrollView scroll = new ScrollView(this);
        int rows = (appEntries.size() + 1) / 2;
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.min(rows, 6) * dp(49) + dp(8));
        scroll.setLayoutParams(scrollLp);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        for (int start = 0; start < appEntries.size(); start += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int c = 0; c < 2; c++) {
                int index = start + c;
                if (index >= appEntries.size()) {
                    View spacer = new View(this);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(40), 1f);
                    slp.rightMargin = dp(8);
                    spacer.setLayoutParams(slp);
                    row.addView(spacer);
                    continue;
                }
                final NotificationStore.AppEntry entry = appEntries.get(index);
                boolean active = TextUtils.equals(entry.pkg, selectedPkg);
                TextView opt = new TextView(this);
                opt.setText(entry.label);
                opt.setTextSize(13f);
                opt.setSingleLine(true);
                opt.setEllipsize(TextUtils.TruncateAt.END);
                opt.setGravity(Gravity.CENTER);
                opt.setPadding(dp(10), 0, dp(10), 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
                lp.rightMargin = dp(8);
                lp.bottomMargin = dp(9);
                opt.setLayoutParams(lp);
                opt.setBackgroundResource(active ? R.drawable.bg_glass_tint : R.drawable.bg_glass_pill);
                opt.setTextColor(getColor(active ? R.color.glass_active_text : R.color.chip_ink));
                opt.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
                opt.setClickable(true);
                opt.setFocusable(true);
                addPressAnimation(opt);
                opt.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        aiResultIds = null;
                        selectedPkg = entry.pkg;
                        updateAppButton();
                        applyList();
                        dialog.dismiss();
                        if (afterPick != null) {
                            afterPick.run();
                        }
                    }
                });
                row.addView(opt);
            }
            content.addView(row);
        }
        scroll.addView(content);
        root.addView(scroll);

        dialog.setContentView(root);
        if (afterDismiss != null) {
            dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(android.content.DialogInterface d) {
                    afterDismiss.run();
                }
            });
        }
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setWindowAnimations(R.style.SheetAnim);
        }
        dialog.show();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
    }

    private void updateHeader() {
        newCount.setText(String.valueOf(store.countSince(lastSeen)));
        int unread = store.unreadCount();
        unreadCount.setText(String.valueOf(unread));
        totalCount.setText(String.valueOf(store.totalCount()));
        View markAll = findViewById(R.id.btn_mark_all);
        if (markAll != null) {
            markAll.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        }
    }

    private boolean isAccessEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(getPackageName() + "/");
    }

    private void updateBanner() {
        banner.setVisibility(isAccessEnabled() ? View.GONE : View.VISIBLE);
    }

    private void openAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception e) {
            Toast.makeText(this, "打不开系统设置", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean ensureAiReady() {
        if (!AiClient.hasNetwork(this)) {
            Toast.makeText(this, "当前没有网络，联网后 AI 功能会自动可用", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (!AiClient.isConfigured(this)) {
            Toast.makeText(this, "先在“AI 设置”里填接口地址、模型和密钥", Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private String buildContext(List<NotificationStore.Item> items, int limit, boolean numbered) {
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (NotificationStore.Item it : items) {
            if (count >= limit) {
                break;
            }
            String label = it.label == null ? it.pkg : it.label;
            String title = it.title == null ? "" : it.title.replace("\n", " ").replace("|", " ");
            String text = it.text == null ? "" : it.text.replace("\n", " ").replace("|", " ");
            if (text.length() > 220) {
                text = text.substring(0, 220) + "…";
            }
            String cat = TextUtils.isEmpty(it.category) ? "" : " | " + it.category;
            if (numbered) {
                sb.append(count + 1).append(" | ");
            } else {
                sb.append("- ");
            }
            sb.append(label).append(" | ").append(title).append(" | ").append(text)
                    .append(" | ").append(fmt.format(new Date(it.postTime))).append(cat).append('\n');
            count++;
        }
        return sb.toString();
    }

    private boolean isUiGone() {
        return isFinishing() || isDestroyed();
    }

    private void showAiLoading(String message) {
        if (isUiGone()) {
            Log.d(TAG, "showAiLoading skipped, ui gone");
            return;
        }
        Log.d(TAG, "showAiLoading " + message);
        aiBusy = true;
        View view = View.inflate(this, R.layout.dialog_ai_loading, null);
        TextView label = view.findViewById(R.id.loading_text);
        if (label != null) {
            label.setText(message);
        }
        aiLoadingText = label;
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(view);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        final View contentRoot = findViewById(android.R.id.content);
        if (Build.VERSION.SDK_INT >= 31) {
            contentRoot.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    dp(12), dp(12), android.graphics.Shader.TileMode.CLAMP));
        }
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (Build.VERSION.SDK_INT >= 31) {
                    contentRoot.setRenderEffect(null);
                }
            }
        });
        aiLoadingDialog = dialog;
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
            w.setWindowAnimations(0);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.42f);
        }
    }

    private void setAiLoadingText(String message) {
        if (aiLoadingText != null) {
            aiLoadingText.setText(message);
        }
    }

    private void dismissAiLoading() {
        Log.d(TAG, "dismissAiLoading");
        aiBusy = false;
        aiLoadingText = null;
        if (aiLoadingDialog != null) {
            try {
                aiLoadingDialog.dismiss();
            } catch (Exception ignored) {
            }
            aiLoadingDialog = null;
        }
    }

    private void showAiSummary() {
        if (!ensureAiReady() || aiBusy) {
            return;
        }
        String q = search.getText() == null ? "" : search.getText().toString();
        List<NotificationStore.Item> current = store.query(selectedPkg, q, selectedCategory);
        List<NotificationStore.Item> unread = new ArrayList<>();
        for (NotificationStore.Item it : current) {
            if (!it.read) {
                unread.add(it);
            }
        }
        final boolean unreadOnly = !unread.isEmpty();
        List<NotificationStore.Item> targets = unreadOnly ? unread : current;
        if (targets.isEmpty()) {
            return;
        }
        showAiLoading("AI 正在总结…");
        if (targets.size() <= SUMMARY_BATCH) {
            requestSummary(targets, unreadOnly);
        } else {
            summarizeBatches(targets, 0, new ArrayList<String>(), unreadOnly);
        }
    }

    private void requestSummary(final List<NotificationStore.Item> targets, final boolean unreadOnly) {
        String prompt = "请把下面的" + (unreadOnly ? "未读通知" : "通知")
                + "整理成最多 5 条中文要点，按重要性排序，不要编造，"
                + "每条以“- ”开头；如果只有一两条，就简短总结。\n\n"
                + buildContext(targets, SUMMARY_BATCH, false);
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                Log.d(TAG, "summary callback uiGone=" + isUiGone() + " error=" + error
                        + " textLen=" + (text == null ? -1 : text.length()));
                if (isUiGone()) {
                    return;
                }
                dismissAiLoading();
                if (error != null) {
                    showResultDialog("AI 总结失败", error);
                } else {
                    showResultDialog(unreadOnly ? "未读总结" : "通知总结", text);
                }
                Log.d(TAG, "summary dialog shown");
            }
        });
    }

    private void summarizeBatches(final List<NotificationStore.Item> targets, final int start,
                                  final List<String> partials, final boolean unreadOnly) {
        if (isUiGone()) {
            return;
        }
        if (start >= targets.size()) {
            mergeSummaries(partials, unreadOnly);
            return;
        }
        int total = (targets.size() + SUMMARY_BATCH - 1) / SUMMARY_BATCH;
        final int batchNo = start / SUMMARY_BATCH + 1;
        setAiLoadingText("AI 正在总结 " + batchNo + "/" + total + "…");
        int end = Math.min(start + SUMMARY_BATCH, targets.size());
        List<NotificationStore.Item> batch = new ArrayList<>(targets.subList(start, end));
        String prompt = "请把下面这批通知压缩成最多 3 条中文要点，按重要性排序，不要编造，"
                + "每条以“- ”开头。\n\n" + buildContext(batch, SUMMARY_BATCH, false);
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (isUiGone()) {
                    return;
                }
                if (error != null) {
                    dismissAiLoading();
                    showResultDialog("AI 总结失败", "第 " + batchNo + "/" + total + " 批失败：" + error);
                    return;
                }
                partials.add(text);
                summarizeBatches(targets, end, partials, unreadOnly);
            }
        });
    }

    private void mergeSummaries(final List<String> partials, final boolean unreadOnly) {
        setAiLoadingText("AI 正在合并总结…");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < partials.size(); i++) {
            sb.append("第 ").append(i + 1).append(" 批：\n").append(partials.get(i)).append("\n\n");
        }
        String prompt = "下面是按批整理的通知摘要，请合并成最多 5 条中文要点，按重要性排序，不要编造，"
                + "每条以“- ”开头。\n\n" + sb;
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (isUiGone()) {
                    return;
                }
                dismissAiLoading();
                if (error != null) {
                    showResultDialog("AI 总结失败", error);
                } else {
                    showResultDialog(unreadOnly ? "未读总结" : "通知总结", text);
                }
            }
        });
    }

    private void performAiSearch(final String q) {
        if (aiBusy || isUiGone()) {
            return;
        }
        List<NotificationStore.Item> all = store.query(null, null, null);
        if (all.isEmpty()) {
            return;
        }
        List<NotificationStore.Item> local = store.query(null, q, null);
        final List<NotificationStore.Item> candidates =
                (local != null && !local.isEmpty() && local.size() < all.size()) ? local : all;
        showAiLoading("AI 正在搜索…");
        if (candidates.size() <= SEARCH_BATCH) {
            requestSearch(q, candidates);
        } else {
            searchBatches(q, candidates, 0, new HashSet<Long>());
        }
    }

    private void requestSearch(final String q, final List<NotificationStore.Item> targets) {
        String prompt = "用户的问题：" + q + "\n\n"
                + "下面是通知记录，每条前面有编号。请只找出与问题相关的记录，"
                + "只输出这些记录的编号，每行一个数字，不要输出其他内容；"
                + "没有相关就只输出“无”，不要编造。\n\n"
                + buildContext(targets, SEARCH_BATCH, true);
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (isUiGone()) {
                    return;
                }
                dismissAiLoading();
                if (error != null) {
                    showResultDialog("AI 搜索失败", error);
                } else {
                    showAiResults(parseAiIds(text, targets));
                }
            }
        });
    }

    private void searchBatches(final String q, final List<NotificationStore.Item> targets,
                               final int start, final Set<Long> found) {
        if (isUiGone()) {
            return;
        }
        if (start >= targets.size()) {
            dismissAiLoading();
            showAiResults(found);
            return;
        }
        int total = (targets.size() + SEARCH_BATCH - 1) / SEARCH_BATCH;
        final int batchNo = start / SEARCH_BATCH + 1;
        setAiLoadingText("AI 正在搜索 " + batchNo + "/" + total + "…");
        int end = Math.min(start + SEARCH_BATCH, targets.size());
        final List<NotificationStore.Item> batch = new ArrayList<>(targets.subList(start, end));
        String prompt = "用户的问题：" + q + "\n\n"
                + "下面是通知记录，每条前面有编号。请只找出与问题相关的记录，"
                + "只输出这些记录的编号，每行一个数字，不要输出其他内容；"
                + "没有相关就只输出“无”，不要编造。\n\n"
                + buildContext(batch, SEARCH_BATCH, true);
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (isUiGone()) {
                    return;
                }
                if (error != null) {
                    dismissAiLoading();
                    showResultDialog("AI 搜索失败", "第 " + batchNo + "/" + total + " 批失败：" + error);
                    return;
                }
                found.addAll(parseAiIds(text, batch));
                searchBatches(q, targets, end, found);
            }
        });
    }

    private Set<Long> parseAiIds(String text, List<NotificationStore.Item> targets) {
        Set<Long> out = new HashSet<>();
        if (text == null || targets == null || targets.isEmpty()) {
            return out;
        }
        String clean = text.replace("。", "").replace("，", ",");
        for (String token : clean.split("[\\r\\n,，;；\\s]+")) {
            String s = token.trim();
            if (s.isEmpty() || "无".equals(s)) {
                continue;
            }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(s);
            if (m.find()) {
                try {
                    int n = Integer.parseInt(m.group(1));
                    if (n >= 1 && n <= targets.size()) {
                        out.add(targets.get(n - 1).id);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return out;
    }

    private void showAiResults(Set<Long> ids) {
        if (isUiGone()) {
            return;
        }
        if (selecting) {
            exitSelection();
        }
        aiResultIds = new HashSet<>(ids);
        selectedPkg = null;
        selectedCategory = null;
        updateAppButton();
        updateCategoryButton();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && search.getWindowToken() != null) {
            imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        }
        refresh();
    }

    private void showAiClassify() {
        if (!ensureAiReady() || aiBusy) {
            return;
        }
        List<NotificationStore.Item> all = store.query(null, null, null);
        if (all.isEmpty()) {
            return;
        }
        showAiLoading("AI 正在整理分类…");
        classifyBatch(all, 0, 0);
    }

    private void classifyBatch(final List<NotificationStore.Item> targets, final int start, final int updatedSoFar) {
        if (isUiGone()) {
            return;
        }
        if (start >= targets.size()) {
            dismissAiLoading();
            refresh();
            return;
        }
        int end = Math.min(start + 40, targets.size());
        final List<NotificationStore.Item> batch = new ArrayList<>(targets.subList(start, end));
        String prompt = "请把下面每条通知分类为：验证码、快递、账单、工作、社交、其他 之一。"
                + "只输出每行“编号|分类”，不要输出别的，不要编造。\n\n"
                + buildContext(batch, 40, true);
        AiClient.completeAsync(this, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (isUiGone()) {
                    return;
                }
                if (error != null) {
                    dismissAiLoading();
                    refresh();
                    if (updatedSoFar > 0) {
                        showResultDialog("AI 分类中断", "已更新 " + updatedSoFar + " 条；后续失败：" + error);
                    } else {
                        showResultDialog("AI 分类失败", error);
                    }
                    return;
                }
                int updated = 0;
                String[] lines = text.split("\\r?\\n");
                for (String line : lines) {
                    line = line.trim();
                    if (line.isEmpty()) {
                        continue;
                    }
                    String[] parts = line.split("\\|");
                    if (parts.length < 2) {
                        continue;
                    }
                    String idxText = parts[0].replaceAll("[^0-9]", "");
                    if (idxText.isEmpty()) {
                        continue;
                    }
                    int idx;
                    try {
                        idx = Integer.parseInt(idxText);
                    } catch (Exception e) {
                        continue;
                    }
                    String cat = parts[1].trim();
                    if (!isAiCategory(cat) || idx < 1 || idx > batch.size()) {
                        continue;
                    }
                    store.updateCategory(batch.get(idx - 1).id, cat);
                    updated++;
                }
                classifyBatch(targets, end, updatedSoFar + updated);
            }
        });
    }

    private boolean isAiCategory(String s) {
        return "验证码".equals(s) || "快递".equals(s) || "账单".equals(s)
                || "工作".equals(s) || "社交".equals(s) || "其他".equals(s);
    }

    private void showAiSettingsDialog() {
        final AiClient.Config cfg = AiClient.getConfig(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView tip = new TextView(this);
        tip.setText("接口需兼容 OpenAI（自动补 /chat/completions）；密钥只保存在本机");
        tip.setTextSize(12f);
        tip.setTextColor(getColor(R.color.muted));
        tip.setPadding(0, 0, 0, dp(10));
        box.addView(tip);
        final EditText url = makeInput("接口地址", cfg.url, false);
        final EditText model = makeInput("模型名", cfg.model, false);
        final EditText key = makeInput("API 密钥", cfg.key, true);
        box.addView(url);
        box.addView(model);
        box.addView(key);
        showGlassDialog("AI 设置", box, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                String u = url.getText().toString().trim();
                String m = model.getText().toString().trim();
                String k = key.getText().toString().trim();
                AiClient.saveConfig(MainActivity.this, u, m, k);
                updateSettingsUi();
            }
        });
    }

    private EditText makeInput(String hint, String value, boolean password) {
        EditText e = new EditText(this);
        e.setTextSize(14f);
        e.setTextColor(getColor(R.color.text));
        e.setHintTextColor(getColor(R.color.placeholder));
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setSingleLine(true);
        e.setBackgroundResource(R.drawable.bg_glass_16);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (password) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        e.setLayoutParams(lp);
        return e;
    }

    private Dialog showGlassDialog(String title, View body, String cancelText, String confirmText,
                                   boolean danger, final Runnable onConfirm) {
        final boolean nested = glassDialogDepth > 0;
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = getLayoutInflater().inflate(R.layout.dialog_glass, null);
        if (nested) {
            view.setBackgroundResource(R.drawable.bg_detail_glass_nested);
        }
        ((TextView) view.findViewById(R.id.glass_title)).setText(title);
        FrameLayout bodyBox = view.findViewById(R.id.glass_body);
        if (body != null) {
            if (body.getLayoutParams() != null) {
                bodyBox.addView(body, body.getLayoutParams());
            } else {
                bodyBox.addView(body);
            }
        }
        TextView cancel = view.findViewById(R.id.glass_cancel);
        TextView confirm = view.findViewById(R.id.glass_confirm);
        if (cancelText == null) {
            cancel.setVisibility(View.GONE);
        } else {
            cancel.setText(cancelText);
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                }
            });
        }
        if (confirmText == null) {
            confirm.setVisibility(View.GONE);
        } else {
            confirm.setText(confirmText);
            if (danger) {
                confirm.setTextColor(getColor(R.color.danger));
                confirm.setBackgroundResource(R.drawable.bg_glass_16);
            }
            confirm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (onConfirm != null) {
                        onConfirm.run();
                    }
                    dialog.dismiss();
                }
            });
        }
        addPressAnimation(cancel);
        addPressAnimation(confirm);
        dialog.setContentView(view);
        dialog.setCanceledOnTouchOutside(true);
        final View contentRoot = findViewById(android.R.id.content);
        if (Build.VERSION.SDK_INT >= 31) {
            contentRoot.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    dp(12), dp(12), android.graphics.Shader.TileMode.CLAMP));
        }
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                glassDialogs.remove(dialog);
                glassDialogDepth = Math.max(0, glassDialogDepth - 1);
                if (glassDialogDepth == 0 && Build.VERSION.SDK_INT >= 31) {
                    contentRoot.setRenderEffect(null);
                }
            }
        });
        glassDialogDepth++;
        glassDialogs.add(dialog);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(nested ? 0.56f : 0.42f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setWindowAnimations(R.style.GlassDialogAnim);
            if (Build.VERSION.SDK_INT >= 31) {
                w.setBackgroundBlurRadius(dp(24));
            }
        }
        return dialog;
    }

    private void showResultDialog(String title, String text) {
        Log.d(TAG, "showResultDialog title=" + title + " uiGone=" + isUiGone());
        String clean = text == null ? "" : text.replace("。", "").replace("．", "");
        TextView tv = new TextView(this);
        tv.setText(clean);
        tv.setTextSize(14f);
        tv.setTextColor(getColor(R.color.snippet));
        tv.setLineSpacing(dp(3), 1f);
        tv.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(tv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        int h = clean.length() > 260 ? dp(360) : FrameLayout.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, h));
        showGlassDialog(title, scroll, null, "关闭", false, null);
    }

    private void showSearchResult(final String query, String text) {
        String clean = text == null ? "" : text.replace("。", "").replace("．", "");
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = getLayoutInflater().inflate(R.layout.dialog_search_result, null);
        TextView queryView = view.findViewById(R.id.search_query);
        TextView textView = view.findViewById(R.id.search_text);
        ScrollView scroll = view.findViewById(R.id.search_scroll);
        queryView.setText("搜索：" + (query == null ? "" : query));
        textView.setText(clean);
        int h = clean.length() > 260 ? dp(320) : LinearLayout.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, h));
        view.findViewById(R.id.search_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        dialog.setContentView(view);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.28f);
            w.setWindowAnimations(R.style.SheetAnim);
        }
    }

    private List<NotificationStore.AppEntry> loadLauncherApps() {
        List<NotificationStore.AppEntry> out = new ArrayList<>();
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = getPackageManager().queryIntentActivities(i, 0);
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : ris) {
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || !seen.add(pkg)) {
                    continue;
                }
                out.add(new NotificationStore.AppEntry(pkg,
                        ri.loadLabel(getPackageManager()).toString()));
            }
        } catch (Exception ignored) {
        }
        Collections.sort(out, new Comparator<NotificationStore.AppEntry>() {
            @Override
            public int compare(NotificationStore.AppEntry a, NotificationStore.AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    private void showExcludeDialog() {
        final List<NotificationStore.AppEntry> apps = loadLauncherApps();
        if (apps.isEmpty()) {
            Toast.makeText(this, "没有找到可选择的 App", Toast.LENGTH_SHORT).show();
            return;
        }
        final Set<String> excluded = new HashSet<>(
                prefs.getStringSet("excluded", Collections.<String>emptySet()));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView tip = new TextView(this);
        tip.setText("关闭开关的 App 不接收消息");
        tip.setTextSize(12f);
        tip.setTextColor(getColor(R.color.muted));
        tip.setPadding(0, 0, 0, dp(10));
        body.addView(tip);
        final EditText appSearch = makeInput("搜索 App", "", false);
        body.addView(appSearch);

        final List<boolean[]> states = new ArrayList<>();
        final List<View> rowViews = new ArrayList<>();
        final List<String> rowLabels = new ArrayList<>();
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < apps.size(); i++) {
            final NotificationStore.AppEntry app = apps.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_glass_16);
            row.setPadding(dp(12), dp(9), dp(10), dp(9));
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(7);
            row.setLayoutParams(rowLp);
            ImageView icon = new ImageView(this);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            icon.setLayoutParams(iconLp);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(app.pkg));
            } catch (Exception e) {
                icon.setImageResource(android.R.drawable.ic_dialog_info);
            }
            TextView name = new TextView(this);
            name.setText(app.label);
            name.setTextSize(14f);
            name.setTextColor(getColor(R.color.text));
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            nameLp.leftMargin = dp(11);
            name.setLayoutParams(nameLp);
            final boolean[] state = {!excluded.contains(app.pkg)};
            final FrameLayout toggle = new FrameLayout(this);
            toggle.setLayoutParams(new LinearLayout.LayoutParams(dp(50), dp(28)));
            toggle.setBackgroundResource(state[0] ? R.drawable.bg_toggle_on : R.drawable.bg_toggle_off);
            final View thumb = new View(this);
            FrameLayout.LayoutParams thumbLp = new FrameLayout.LayoutParams(dp(22), dp(22));
            thumbLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
            thumbLp.leftMargin = dp(3);
            thumb.setLayoutParams(thumbLp);
            thumb.setBackgroundResource(R.drawable.bg_toggle_thumb);
            thumb.setTranslationX(state[0] ? dp(22) : 0f);
            toggle.addView(thumb);
            row.addView(icon);
            row.addView(name);
            row.addView(toggle);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    state[0] = !state[0];
                    toggle.setBackgroundResource(state[0]
                            ? R.drawable.bg_toggle_on : R.drawable.bg_toggle_off);
                    thumb.animate().translationX(state[0] ? dp(22) : 0f)
                            .setDuration(170)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                }
            });
            addPressAnimation(row);
            states.add(state);
            rowViews.add(row);
            rowLabels.add(app.label == null ? "" : app.label.toLowerCase(Locale.getDefault()));
            list.addView(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(list, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        int h = apps.size() > 5 ? dp(330) : LinearLayout.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, h));
        appSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                for (int i = 0; i < rowViews.size(); i++) {
                    rowViews.get(i).setVisibility(
                            rowLabels.get(i).contains(q) ? View.VISIBLE : View.GONE);
                }
            }
        });
        body.addView(scroll);
        showGlassDialog("记录范围", body, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < apps.size(); i++) {
                    if (states.get(i)[0]) {
                        excluded.remove(apps.get(i).pkg);
                    } else {
                        excluded.add(apps.get(i).pkg);
                    }
                }
                prefs.edit().putStringSet("excluded", new HashSet<>(excluded)).apply();
            }
        });
    }

    private void enterSelection(long id) {
        selecting = true;
        selectedIds.clear();
        selectedIds.add(id);
        applyList();
        updateSelectionUi();
    }

    private void toggleSelection(long id) {
        if (selectedIds.contains(id)) {
            selectedIds.remove(id);
        } else {
            selectedIds.add(id);
        }
        updateSelectionUi();
    }

    private void selectGroup(NotificationStore.Item group) {
        List<NotificationStore.Item> members = store.queryConversation(group.pkg, group.title);
        if (members.isEmpty()) {
            return;
        }
        boolean all = true;
        for (NotificationStore.Item member : members) {
            if (!selectedIds.contains(member.id)) {
                all = false;
                break;
            }
        }
        for (NotificationStore.Item member : members) {
            if (all) {
                selectedIds.remove(member.id);
            } else {
                selectedIds.add(member.id);
            }
        }
        updateSelectionUi();
    }

    private void exitSelection() {
        if (!selecting && selectedIds.isEmpty()) {
            return;
        }
        selecting = false;
        selectedIds.clear();
        applyList();
        updateSelectionUi();
    }

    private void updateSelectionUi() {
        if (selectionBar == null) {
            return;
        }
        if (selecting) {
            selectionBar.setVisibility(View.VISIBLE);
            selectionCount.setText("已选 " + selectedIds.size());
            boolean has = !selectedIds.isEmpty();
            int[] actionIds = {R.id.btn_sel_pin, R.id.btn_sel_unpin, R.id.btn_sel_delete};
            for (int id : actionIds) {
                View action = selectionBar.findViewById(id);
                action.setEnabled(has);
                action.setAlpha(has ? 1f : 0.4f);
            }
            adapter.setSelectionMode(true);
            adapter.setSelectedIds(selectedIds);
        } else {
            selectionBar.setVisibility(View.GONE);
            adapter.setSelectionMode(false);
            adapter.setSelectedIds(null);
        }
    }

    private boolean openSource(final NotificationStore.Item it) {
        if (NotificationLauncher.launch(this, it.nkey)) {
            return true;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(it.pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private void pinSelected() {
        if (selectedIds.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(selectedIds);
        for (Long id : ids) {
            store.setPinnedByUser(id, true);
        }
        exitSelection();
        refresh();
    }

    private void unpinSelected() {
        if (selectedIds.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(selectedIds);
        for (Long id : ids) {
            store.setPinnedByUser(id, false);
        }
        exitSelection();
        refresh();
    }

    private void confirmDeleteSelected() {
        if (selectedIds.isEmpty()) {
            return;
        }
        final List<Long> ids = new ArrayList<>(selectedIds);
        TextView body = new TextView(this);
        body.setText("删除选中的 " + ids.size() + " 条通知？");
        body.setTextSize(14f);
        body.setTextColor(getColor(R.color.snippet));
        showGlassDialog("删除通知", body, "取消", "删除", true, new Runnable() {
            @Override
            public void run() {
                for (Long id : ids) {
                    store.delete(id);
                }
                exitSelection();
                refresh();
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (selecting) {
            exitSelection();
            return;
        }
        super.onBackPressed();
    }

    private void showItem(final NotificationStore.Item it) {
        if (detailDialog != null && detailDialog.isShowing()) {
            return;
        }
        if (!it.read) {
            store.markRead(it.id);
        }
        String label = TextUtils.isEmpty(it.label) ? it.pkg : it.label;
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(new Date(it.postTime));
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = getLayoutInflater().inflate(R.layout.dialog_detail, null);
        ImageView icon = view.findViewById(R.id.detail_icon);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(it.pkg));
        } catch (Exception e) {
            icon.setImageResource(android.R.drawable.ic_dialog_info);
        }
        TextView source = view.findViewById(R.id.detail_source);
        TextView meta = view.findViewById(R.id.detail_meta);
        TextView title = view.findViewById(R.id.detail_title);
        TextView text = view.findViewById(R.id.detail_text);
        source.setText(label);
        String category = TextUtils.isEmpty(it.category) ? "" : " · " + it.category;
        meta.setText(time + category);
        title.setText(TextUtils.isEmpty(it.title) ? label : it.title);
        text.setText(TextUtils.isEmpty(it.text) ? "（无内容）" : it.text);
        TextView open = view.findViewById(R.id.detail_open);
        TextView pin = view.findViewById(R.id.detail_pin);
        TextView delete = view.findViewById(R.id.detail_delete);
        TextView close = view.findViewById(R.id.detail_close);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (openSource(it)) {
                    dialog.dismiss();
                } else {
                    Toast.makeText(MainActivity.this, "打不开这个应用", Toast.LENGTH_SHORT).show();
                }
            }
        });
        pin.setText(it.pinned ? "取消置顶" : "置顶");
        pin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                store.setPinnedByUser(it.id, !it.pinned);
                refresh();
                dialog.dismiss();
            }
        });
        delete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                store.delete(it.id);
                refresh();
                dialog.dismiss();
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        addPressAnimation(open);
        addPressAnimation(pin);
        addPressAnimation(delete);
        addPressAnimation(close);
        dialog.setContentView(view);
        dialog.setCanceledOnTouchOutside(true);
        final View contentRoot = findViewById(android.R.id.content);
        if (Build.VERSION.SDK_INT >= 31) {
            contentRoot.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    dp(12), dp(12), android.graphics.Shader.TileMode.CLAMP));
        }
        detailDialog = dialog;
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (Build.VERSION.SDK_INT >= 31) {
                    contentRoot.setRenderEffect(null);
                }
                detailDialog = null;
            }
        });
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.42f);
            w.setWindowAnimations(R.style.GlassDialogAnim);
            if (Build.VERSION.SDK_INT >= 31) {
                w.setBackgroundBlurRadius(dp(24));
            }
        }
        refresh();
    }

    private void showPinRulesDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView tip = new TextView(this);
        tip.setText("标题、内容或 App 名包含关键词就置顶\n每行一个关键词");
        tip.setTextSize(12f);
        tip.setTextColor(getColor(R.color.muted));
        tip.setPadding(0, 0, 0, dp(10));
        box.addView(tip);
        final EditText input = new EditText(this);
        input.setText(PinRules.raw(this));
        input.setTextSize(14f);
        input.setTextColor(getColor(R.color.text));
        input.setHintTextColor(getColor(R.color.placeholder));
        input.setHint("每行一个关键词");
        input.setBackgroundResource(R.drawable.bg_glass_16);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(5);
        input.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        input.setLayoutParams(lp);
        box.addView(input);
        showGlassDialog("置顶规则", box, "取消", "保存", false, new Runnable() {
            @Override
            public void run() {
                PinRules.save(MainActivity.this, input.getText().toString());
                applyPinRules();
                updateSettingsUi();
                refresh();
            }
        });
    }

    private void applyPinRules() {
        List<NotificationStore.Item> all = store.query(null, null, null);
        for (NotificationStore.Item item : all) {
            if (item.manualPinned) {
                continue;
            }
            boolean match = PinRules.matches(this, item.title, item.text, item.label);
            if (match != item.pinned) {
                store.setAutoPinned(item.id, match);
            }
        }
    }

    private void confirmDelete(final NotificationStore.Item it) {
        String msg = TextUtils.isEmpty(it.text) ? "（无内容）" : it.text;
        TextView body = new TextView(this);
        body.setText(msg + "\n\n删除后可在回收站恢复，保留 " + TrashRules.label(this));
        body.setTextSize(14f);
        body.setTextColor(getColor(R.color.snippet));
        body.setLineSpacing(dp(3), 1f);
        showGlassDialog("删除这条通知？", body, "取消", "删除", true, new Runnable() {
            @Override
            public void run() {
                store.delete(it.id);
                refresh();
            }
        });
    }

    private void confirmClear() {
        TextView body = new TextView(this);
        body.setText("全部移到回收站，保留 " + TrashRules.label(this) + "，可在回收站恢复");
        body.setTextSize(14f);
        body.setTextColor(getColor(R.color.snippet));
        showGlassDialog("清空全部通知？", body, "取消", "清空", true, new Runnable() {
            @Override
            public void run() {
                store.clear();
                refresh();
            }
        });
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
