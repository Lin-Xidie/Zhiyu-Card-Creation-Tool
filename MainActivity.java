package com.zhiyu.nativeapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.text.Editable;
import android.text.InputType;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    static final String REPO = "https://github.com/Lin-Xidie/Zhiyu-Card-Creation-Tool";
    static final String VERSION = "1.67";
    static final String[] TABS = {"card", "setting", "regex", "books", "params", "plugins", "check"};
    static final String[] LABELS = {"卡面", "设定", "正则", "世界书", "参数", "插件", "体检"};
    static final int[] ICONS = {R.drawable.ic_card, R.drawable.ic_setting, R.drawable.ic_regex,
            R.drawable.ic_book, R.drawable.ic_params, R.drawable.ic_sparkle, R.drawable.ic_eye};
    static final int REQ_OPEN = 11, REQ_SAVE = 12, REQ_AUDIO = 13;

    Card card;
    LinearLayout root;
    FrameLayout body;
    FrameLayout screenHost;
    LinearLayout navBar;
    LinearLayout navInner;
    View navPill;
    View navBg;
    WebView previewView;
    TextView title, sub, saveBtn;
    View previewWrap;
    String tab = "card";
    boolean previewing = false;
    Uri lastUri = null;
    final Map<String, View> screens = new HashMap<>();
    final java.util.Map<String, Page> pages = new java.util.LinkedHashMap<>();
    final Handler ui = new Handler(Looper.getMainLooper());

    volatile boolean autoRefresh = true;
    android.media.ToneGenerator tone;
    boolean soundOn = true;
    android.media.MediaPlayer bgm;
    boolean bgmOn = false;
    android.net.Uri bgmUri = null;
    long sessionStart = 0;
    final java.util.ArrayDeque<String> navHistory = new java.util.ArrayDeque<>();
    boolean backNav = false, kbOpen = false;
    boolean reminded = false;

    void startWatchdog() {
        autoRefresh = getSharedPreferences("zy", MODE_PRIVATE).getBoolean("autorefresh", true);
        Runnable watch = new Runnable() {
            @Override public void run() {
                try {
                    if (autoRefresh && !previewing) {
                        if (screenHost.getChildCount() == 0) {
                            showScreen(tab);
                        } else {
                            View v = screenHost.getChildAt(0);
                            if (v.getAlpha() < 0.9f) v.setAlpha(1f);
                            if (v.getTranslationY() != 0f) v.setTranslationY(0f);
                            if (v.getVisibility() != View.VISIBLE) v.setVisibility(View.VISIBLE);
                        }
                    }
                } catch (Throwable ignored) { }
                ui.postDelayed(this, 1500);
            }
        };
        ui.postDelayed(watch, 1800);
    }

    // ---------------------------------------------------------------- 生命周期
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            android.view.Display d = getWindowManager().getDefaultDisplay();
            android.view.Display.Mode best = null;
            for (android.view.Display.Mode m : d.getSupportedModes()) {
                if (best == null || m.getRefreshRate() > best.getRefreshRate()) best = m;
            }
            if (best != null) {
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.preferredRefreshRate = best.getRefreshRate();
                getWindow().setAttributes(lp);
            }
        } catch (Throwable ignored) { }
        getWindow().setStatusBarColor(0xFF141416);
        getWindow().setNavigationBarColor(0xFF141416);
        installCrashLogger();
        soundOn = getSharedPreferences("zy", MODE_PRIVATE).getBoolean("sound", true);
        bgmOn = getSharedPreferences("zy", MODE_PRIVATE).getBoolean("bgm", false);
        String bu = getSharedPreferences("zy", MODE_PRIVATE).getString("bgm_uri", "");
        if (bu.length() > 0) bgmUri = android.net.Uri.parse(bu);
        sessionStart = System.currentTimeMillis();
        startRestReminder();
        registerPages();
        card = new Card(this);
        if (bgmOn && bgmUri != null) startBgm(bgmUri);
        buildRoot();
        selectTab(readOrder().get(0), false);
        syncTitle();
        startWatchdog();
        maybeGuide();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (card != null) card.saveNow();
    }

    // ---------------------------------------------------------------- 骨架
    void buildRoot() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        root.addView(buildTopBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));

        body = new FrameLayout(this);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        body.setLayoutParams(bodyLp);
        screenHost = new FrameLayout(this);
        body.addView(screenHost, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(body, bodyLp);

        navBar = buildNav();
        LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 60));
        navLp.setMargins(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 10));
        root.addView(navBar, navLp);
        body.setPadding(0, 0, 0, 0);

        previewWrap = buildPreview();
        body.addView(previewWrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        previewWrap.setVisibility(View.GONE);

        setContentView(root);
        watchKeyboard();
        bindSwipeBack();
    }

    View buildTopBar() {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 10), 0);
        bar.setBackgroundColor(0xFF141416);

        TextView logo = Ui.text(this, "织", 15f, Ui.TEXT);
        logo.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(Ui.roundStroke(0x00000000, 9, 0xFF2C2C31, 1, this));
        bar.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));

        LinearLayout titles = Ui.col(this);
        titles.setPadding(Ui.dp(this, 10), 0, 0, 0);
        title = Ui.text(this, "织语角色卡工坊", 15f, Ui.TEXT);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setLetterSpacing(-0.02f);
        sub = Ui.text(this, "本地写卡", 10f, Ui.MUTED);
        titles.addView(title);
        titles.addView(sub);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView eye = topIcon(R.drawable.ic_eye, "预览");
        eye.setOnClickListener(v -> togglePreview());
        bar.addView(eye, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));

        ImageView gh = topIcon(R.drawable.ic_github, "GitHub");
        gh.setOnClickListener(v -> openRepo());
        bar.addView(gh, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));

        ImageView more = topIcon(R.drawable.ic_more, "更多");
        more.setOnClickListener(this::showMoreMenu);
        bar.addView(more, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));

        saveBtn = Ui.primaryButton(this, "保存");
        saveBtn.setTextSize(13.5f);
        saveBtn.setPadding(Ui.dp(this, 15), Ui.dp(this, 8), Ui.dp(this, 15), Ui.dp(this, 8));
        saveBtn.setOnClickListener(v -> saveAs());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = Ui.dp(this, 4);
        bar.addView(saveBtn, slp);
        return bar;
    }

    ImageView topIcon(int res, String desc) {
        ImageView i = Ui.icon(this, res, 0xFFA8A8B0);
        i.setContentDescription(desc);
        i.setPadding(Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 9));
        i.setBackgroundColor(Color.TRANSPARENT);
        i.setClickable(true);
        return i;
    }

    // ---------------------------------------------------------------- 底部导航
    LinearLayout buildNav() {
        FrameLayout wrap = new FrameLayout(this);
        navBg = wrap;
        wrap.setBackground(Ui.roundStroke(0xFF1C1C20, 22, 0xFF2A2A30, 1, this));

        navPill = new View(this);
        navPill.setBackground(Ui.round(0x14FFFFFF, 17, this));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(0, Ui.dp(this, 48));
        plp.topMargin = Ui.dp(this, 6);
        plp.leftMargin = 0;
        wrap.addView(navPill, plp);

        navInner = Ui.row(this);
        navInner.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        List<String> order = readOrder();
        for (String k : order) navInner.addView(buildNavItem(k), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        wrap.addView(navInner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        navInner.post(() -> { movePill(currentTabIndex(), false); glassNav(); });

        LinearLayout holder = Ui.col(this);
        holder.addView(wrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return holder;
    }

    int currentTabIndex() {
        for (int i = 0; i < navInner.getChildCount(); i++) {
            if (tab.equals(navInner.getChildAt(i).getTag())) return i;
        }
        return 0;
    }

    LinearLayout buildNavItem(String k) {
        LinearLayout item = Ui.col(this);
        item.setTag(k);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setContentDescription(labelOf(k));

        ImageView ic = Ui.icon(this, iconOf(k), Ui.MUTED);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
        item.addView(ic, ilp);
        TextView tv = Ui.text(this, labelOf(k), 9.5f, Ui.MUTED);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 2);
        item.addView(tv, tlp);

        item.setOnClickListener(v -> {
            if (dragActive || System.currentTimeMillis() - lastDragEnd < 350) return;
            selectTab(k, true);
        });
        bindNavDrag(item);
        return item;
    }

    void selectTab(String k, boolean animate) {
        if (dragChip != null) dragChip.setVisibility(View.GONE);
        dragActive = false;
        if (!tab.equals(k)) click();
        if (!k.equals(tab) && !backNav) {
            navHistory.push(tab);
            while (navHistory.size() > 12) navHistory.removeLast();
        }
        tab = k;
        previewing = false;
        previewWrap.setVisibility(View.GONE);
        for (int i = 0; i < navInner.getChildCount(); i++) {
            View item = navInner.getChildAt(i);
            boolean on = k.equals(item.getTag());
            LinearLayout ll = (LinearLayout) item;
            ImageView ic = (ImageView) ll.getChildAt(0);
            TextView tv = (TextView) ll.getChildAt(1);
            ic.setColorFilter(on ? Ui.TEXT : Ui.MUTED);
            tv.setTextColor(on ? Ui.TEXT : Ui.MUTED);
            tv.setTypeface(Typeface.create("sans-serif", on ? Typeface.BOLD : Typeface.NORMAL));
            if (animate && on) {
                ic.animate().scaleX(1.12f).scaleY(1.12f).setDuration(140).withEndAction(() ->
                        ic.animate().scaleX(1f).scaleY(1f).setDuration(180).start()).start();
            }
        }
        movePill(currentTabIndex(), animate);
        showScreen(k);
        navInner.post(() -> movePill(currentTabIndex(), false));
    }

    void movePill(int index, boolean animate) {
        if (index < 0 || index >= navInner.getChildCount() || navInner.getWidth() == 0) return;
        View item = navInner.getChildAt(index);
        int w = item.getWidth() - Ui.dp(this, 12);
        int x = item.getLeft() + (item.getWidth() - w) / 2;
        navPill.animate().cancel();
        if (animate) {
            navPill.animate().translationX(x).setDuration(260)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
            ViewGroup.LayoutParams lp = navPill.getLayoutParams();
            lp.width = w;
            navPill.setLayoutParams(lp);
        } else {
            navPill.setTranslationX(x);
            ViewGroup.LayoutParams lp = navPill.getLayoutParams();
            lp.width = w;
            navPill.setLayoutParams(lp);
        }
    }

    // 长按 380ms：拖动到某个功能上，松手即切换（不改变排列）
    long lastDragEnd = 0;
    boolean dragActive = false;
    float dragStartX, dragDownX;
    Handler dragHandler = new Handler(Looper.getMainLooper());
    Runnable longPress;
    TextView dragChip;
    View dragTarget;

    void bindNavDrag(View item) {
        item.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragStartX = e.getRawX();
                    longPress = () -> startDragSel((LinearLayout) v);
                    dragHandler.postDelayed(longPress, 380);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (!dragActive) {
                        if (Math.abs(e.getRawX() - dragStartX) > Ui.dp(this, 10)) dragHandler.removeCallbacks(longPress);
                        return false;
                    }
                    moveDragSel(e.getRawX(), e.getRawY());
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragHandler.removeCallbacks(longPress);
                    if (dragActive) endDragSel(e.getActionMasked() == MotionEvent.ACTION_UP);
                    return dragActive;
            }
            return false;
        });
    }

    void startDragSel(LinearLayout item) {
        dragActive = true;
        vibrate(16);
        item.animate().scaleX(1.12f).scaleY(1.12f).setDuration(150).start();
        item.setBackground(Ui.round(0x1AFFFFFF, 16, this));
        dragTarget = item;
        if (dragChip == null) {
            dragChip = Ui.text(this, "", 12.5f, 0xFF141416);
            dragChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            dragChip.setBackground(Ui.round(0xFFFF9358, 14, this));
            dragChip.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
            dragChip.setElevation(Ui.dp(this, 12));
            body.addView(dragChip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        dragChip.setText(labelOf(tab));
        dragChip.setVisibility(View.VISIBLE);
        dragChip.removeCallbacks(hideChipTask);
        dragChip.postDelayed(hideChipTask, 1400);
    }

    void moveDragSel(float rawX, float rawY) {
        if (!dragActive || dragChip == null) return;
        int[] navLoc = new int[2];
        navInner.getLocationOnScreen(navLoc);
        int w = navInner.getWidth() / Math.max(1, navInner.getChildCount());
        int idx = (int) ((rawX - navLoc[0]) / (float) w);
        idx = Math.max(0, Math.min(navInner.getChildCount() - 1, idx));
        View target = navInner.getChildAt(idx);
        if (target != dragTarget) {
            if (dragTarget != null) {
                dragTarget.setScaleX(1f); dragTarget.setScaleY(1f);
                dragTarget.setBackground(null);
            }
            dragTarget = target;
            target.setScaleX(1.12f); target.setScaleY(1.12f);
            target.setBackground(Ui.round(0x1AFFFFFF, 16, this));
            vibrate(6);
        }
        String k = String.valueOf(target.getTag());
        dragChip.setText("切换到 · " + labelOf(k));
        int[] bodyLoc = new int[2];
        body.getLocationOnScreen(bodyLoc);
        float cx = rawX - bodyLoc[0] - dragChip.getWidth() / 2f;
        float cy = rawY - bodyLoc[1] - Ui.dp(this, 70);
        dragChip.setX(Math.max(0, Math.min(cx, body.getWidth() - dragChip.getWidth())));
        dragChip.setY(Math.max(0, Math.min(cy, body.getHeight() - Ui.dp(this, 60))));
    }

    final Runnable hideChipTask = new Runnable() {
        @Override public void run() { if (dragChip != null) dragChip.setVisibility(View.GONE); }
    };

    void endDragSel(boolean commit) {
        dragActive = false;
        lastDragEnd = System.currentTimeMillis();
        if (dragTarget != null) {
            dragTarget.setScaleX(1f); dragTarget.setScaleY(1f);
            dragTarget.setBackground(null);
        }
        if (dragChip != null) dragChip.setVisibility(View.GONE);
        if (commit && dragTarget != null) {
            String k = String.valueOf(dragTarget.getTag());
            if (!k.equals(tab)) { vibrate(10); selectTab(k, true); }
        }
        dragTarget = null;
    }

    List<String> navOrder = null;

    List<String> readOrder() {
        if (navOrder == null) {
            navOrder = new ArrayList<>();
            for (String k : TABS) navOrder.add(k);
        }
        return navOrder;
    }

    void saveOrder() { }

    String labelOf(String k) {
        for (int i = 0; i < TABS.length; i++) if (TABS[i].equals(k)) return LABELS[i];
        return k;
    }

    int iconOf(String k) {
        for (int i = 0; i < TABS.length; i++) if (TABS[i].equals(k)) return ICONS[i];
        return R.drawable.ic_card;
    }

    void vibrate(int ms) {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(ms);
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- 页面
    void showScreen(String k) {
        hideKeyboard();
        Page page = pages.get(k);
        View s = page != null ? page.build(this) : buildScreen(k);
        screens.put(k, s);
        screenHost.removeAllViews();
        if (s.getParent() != null) ((ViewGroup) s.getParent()).removeView(s);
        screenHost.addView(s, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final View sv = s;
        sv.setAlpha(1f);
        sv.setTranslationY(Ui.dp(this, 6));
        sv.animate().translationY(0f).setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        ui.postDelayed(() -> { sv.setAlpha(1f); sv.setTranslationY(0f); sv.setVisibility(View.VISIBLE); }, 220);
        glassNav();
    }

    View buildScreen(String k) {
        switch (k) {
            case "setting": return screenSetting();
            case "regex": return screenRegex();
            case "books": return screenBooks();
            case "params": return screenParams();
            case "json": return screenJson();
            case "plugins": return screenPlugins();
            case "check": return screenCheck();
            default: return screenCard();
        }
    }

    ScrollView scroll(LinearLayout content) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    LinearLayout page() {
        LinearLayout ll = Ui.col(this);
        ll.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16));
        return ll;
    }

    View screenCard() {
        LinearLayout ll = page();
        ll.addView(Ui.sectionLabel(this, "卡名"));
        EditText nick = Ui.input(this, card.nickname(), 1);
        nick.setSingleLine(true);
        nick.setInputType(InputType.TYPE_CLASS_TEXT);
        nick.addTextChangedListener(simple(s -> { card.put("nickname", s); syncTitle(); }));
        ll.addView(nick, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ll.addView(Ui.sectionLabel(this, "开场白"));
        EditText greet = Ui.input(this, card.str("greeting"), 7);
        greet.setMinHeight(Ui.dp(this, 150));
        greet.addTextChangedListener(simple(s -> card.put("greeting", s)));
        ll.addView(greet, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ll.addView(Ui.sectionLabel(this, "简介 · ≤500 字 · 纯文本"));
        EditText intro = Ui.input(this, card.str("intro"), 5);
        intro.setMinHeight(Ui.dp(this, 120));
        intro.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        intro.addTextChangedListener(simple(s -> card.put("intro", s)));
        ll.addView(intro, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        TextView look = Ui.ghostButton(this, "预览开场白");
        look.setOnClickListener(v -> {
            previewScene = "greeting";
            togglePreview(true);
        });
        row.addView(look, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView demo = Ui.ghostButton(this, "示例正文");
        demo.setOnClickListener(v -> {
            previewScene = "reply";
            togglePreview(true);
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dlp.leftMargin = Ui.dp(this, 8);
        row.addView(demo, dlp);
        ll.addView(row);

        TextView introPrev = Ui.ghostButton(this, "预览简介");
        introPrev.setOnClickListener(v -> { previewScene = "intro"; togglePreview(true); });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = Ui.dp(this, 8);
        ll.addView(introPrev, ilp);

        // 快捷入口
        ll.addView(Ui.sectionLabel(this, "快捷入口"));
        LinearLayout quick = Ui.row(this);
        String[][] qs = {{"打开", "open"}, {"保存", "save"}, {"预览", "preview"}, {"新建", "new"}};
        for (String[] q : qs) {
            TextView b = quickBtn(q[0]);
            final String act = q[1];
            b.setOnClickListener(v -> {
                if ("open".equals(act)) openJson();
                else if ("save".equals(act)) saveAs();
                else if ("preview".equals(act)) { previewScene = "greeting"; togglePreview(true); }
                else { card.root = Card.blank(); card.saveNow(); resetScreens(); syncTitle(); toast("已新建空白卡"); }
            });
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            qlp.rightMargin = Ui.dp(this, 8);
            quick.addView(b, qlp);
        }
        ll.addView(quick);

        // 模板：2×2 四宫格
        ll.addView(Ui.sectionLabel(this, "一键套用模板"));
        LinearLayout grid = Ui.col(this);
        for (int i = 0; i < TEMPLATES.length; i += 2) {
            LinearLayout gridRow = Ui.row(this);
            for (int j = i; j < Math.min(i + 2, TEMPLATES.length); j++) {
                final int idx = j;
                LinearLayout cell = templateCard(j);
                cell.setOnClickListener(v -> applyTemplate(idx));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j == i) clp.rightMargin = Ui.dp(this, 8);
                gridRow.addView(cell, clp);
            }
            if ((TEMPLATES.length - i) == 1) {
                View spacer = new View(this);
                gridRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.dp(this, 8);
            grid.addView(gridRow, rlp);
        }
        ll.addView(grid);
        return scroll(ll);
    }

    LinearLayout templateCard(int i) {
        LinearLayout cell = Ui.col(this);
        cell.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 13));
        cell.setBackground(Ui.roundStroke(0xFF1C1C20, 16, 0xFF2A2A30, 1, this));
        TextView icon = Ui.text(this, TEMPLATES[i][0], 20f, Ui.TEXT);
        TextView name = Ui.text(this, TEMPLATES[i][1], 13f, Ui.TEXT);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView cat = Ui.text(this, TEMPLATES[i][2], 10.5f, Ui.MUTED);
        cat.setPadding(0, Ui.dp(this, 2), 0, 0);
        cell.addView(icon);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 8);
        cell.addView(name, nlp);
        cell.addView(cat);
        cell.setClickable(true);
        return cell;
    }

    TextView quickBtn(String label) {
        TextView b = Ui.text(this, label, 12.5f, Ui.SUB);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        b.setBackground(Ui.roundStroke(0xFF1C1C20, 12, 0xFF2A2A30, 1, this));
        b.setClickable(true);
        return b;
    }

    static final String[][] TEMPLATES = {
            {"🌧", "雨夜旅店", "客栈 · 治愈", "示例 · 雨夜旅店",
                    "[档案]\n姓名：阿岚\n身份：临河镇旅店老板\n性格：温和，像是等了很久\n[/档案]\n\n雨敲在檐上。你把伞收起来，柜台后的人抬起头，把一盏灯往你这边推了推。",
                    "【世界观】\n临河镇常年下雨，旅店是唯一彻夜亮灯的地方。\n\n【扮演规则】\n1. 只扮演阿岚，不替用户行动。\n2. 每次回复推进一小段，保留悬念。\n3. 不说教、不总结。"},
            {"🗡", "剑冢", "古风 · 武侠", "示例 · 剑冢",
                    "剑冢无碑，只有风。你握着断剑站在崖边，身后有人轻轻按住了你的手腕。",
                    "【世界观】\n剑冢埋着三百年来所有折剑，守冢人一代只传一人。\n\n【扮演规则】\n1. 只扮演守冢人，语气克制。\n2. 动作与台词交替，不写心理分析。"},
            {"🕯", "长夜侦探", "悬疑 · 都市", "示例 · 侦探",
                    "凌晨两点，事务所的灯还亮着。门外有人敲了三下，停一拍，又敲两下。\n\n「委托。」门外的人说，「找一个三年前就该死的人。」",
                    "【世界观】\n雾港，常年下雨的旧城区，警局与帮会共用一条街。\n\n【扮演规则】\n1. 只扮演委托人，话少、留钩子。\n2. 每次回复给一条线索，不一次说完。"},
            {"📓", "同桌的笔记本", "校园 · 日常", "示例 · 同桌",
                    "晚自习的灯管有点闪。你把笔记本推过来，上面多了一行不属于你的字：「这道题，你写错了。」",
                    "【世界观】\n普通高中，高三（7）班。\n\n【扮演规则】\n1. 只扮演同桌，带一点别扭的关心。\n2. 不替用户做决定。"}
    };

    void applyTemplate(int i) {
        String[] t = TEMPLATES[i];
        try {
            JSONObject d = card.data();
            d.put("nickname", t[3]);
            d.put("greeting", t[4]);
            d.put("setting", t[5]);
            JSONArray rules = d.optJSONArray("agent_regex");
            if (rules == null) { rules = new JSONArray(); d.put("agent_regex", rules); }
            if (rules.length() == 0) {
                JSONObject r1 = new JSONObject();
                r1.put("name", "删除档案标签以外的方括号");
                r1.put("regex", "\\[\\/?(档案|NPC|Act)\\]");
                r1.put("content", "");
                r1.put("disabled", 0);
                rules.put(r1);
            }
            card.schedule();
            card.saveNow();
            resetScreens();
            syncTitle();
            selectTab("card", false);
            toast("已套用模板：" + t[1]);
        } catch (Exception e) {
            toast("套用失败：" + e.getMessage());
        }
    }

    View screenSetting() {
        LinearLayout ll = page();
        ll.addView(Ui.sectionLabel(this, "系统设定"));
        EditText set = Ui.input(this, card.str("setting"), 12);
        set.setMinHeight(Ui.dp(this, 300));
        set.addTextChangedListener(simple(s -> card.put("setting", s)));
        ll.addView(set, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ll.addView(Ui.sectionLabel(this, "用户设定"));
        EditText us = Ui.input(this, card.str("user_setting"), 6);
        us.setMinHeight(Ui.dp(this, 120));
        us.addTextChangedListener(simple(s -> card.put("user_setting", s)));
        ll.addView(us, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll(ll);
    }

    View screenPlugins() {
        LinearLayout ll = page();
        ll.addView(Ui.sectionLabel(this, "规则包 · 一键写入"));
        for (int i = 0; i < PACKS.length; i++) {
            final int idx = i;
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            row.setBackground(Ui.roundStroke(0xFF1C1C20, 14, 0xFF2A2A30, 1, this));
            LinearLayout txt = Ui.col(this);
            TextView n = Ui.text(this, PACKS[i][0], 13.5f, Ui.TEXT);
            n.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            String desc = "glass".equals(PACKS[i][1]) ? "把 [玻璃]…[/玻璃] 渲染成磨砂卡片"
                    : "act".equals(PACKS[i][1]) ? "[Act]…[/Act] 变成可按按钮"
                    : "npc".equals(PACKS[i][1]) ? "[NPC] 渲染成人物卡"
                    : "quote".equals(PACKS[i][1]) ? "中文引号台词加暖光"
                    : "去星号 + 删六段，保持卡面干净";
            txt.addView(n);
            txt.addView(Ui.text(this, desc, 11f, Ui.MUTED));
            row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView go = Ui.pill(this, "写入");
            go.setOnClickListener(v -> { applyPack(idx); toast("已写入：" + PACKS[idx][0]); });
            row.addView(go);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            ll.addView(row, lp);
        }

        ll.addView(Ui.sectionLabel(this, "工具"));
        ll.addView(toolRow("世界书 → 开场白", "取世界书条目拼一段开场白", v -> greetingFromBook()));
        ll.addView(toolRow("AI 写卡助手", "接 OpenAI 兼容接口，流式写卡", v -> openAI()));
        ll.addView(toolRow("源码 / JSON", "直接编辑整张卡的 JSON", v -> openSource()));
        ll.addView(toolRow("简介模板", "把纯文本简介套成卡片样式", v -> {
            previewScene = "intro";
            togglePreview(true);
        }));
        return scroll(ll);
    }

    interface Tap { void on(View v); }

    View toolRow(String title, String sub, Tap tap) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.roundStroke(0xFF1C1C20, 14, 0xFF2A2A30, 1, this));
        LinearLayout txt = Ui.col(this);
        txt.addView(Ui.text(this, title, 13.5f, Ui.TEXT));
        txt.addView(Ui.text(this, sub, 11f, Ui.MUTED));
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView go = Ui.pill(this, "打开");
        go.setOnClickListener(v -> tap.on(v));
        row.addView(go);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(lp);
        return row;
    }

    void openAI() {
        View ai = screens.get("ai");
        if (ai == null) { ai = screenAI(); screens.put("ai", ai); }
        screenHost.removeAllViews();
        screenHost.addView(ai, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void openSource() {
        View json = screens.get("json");
        if (json == null) { json = screenJson(); screens.put("json", json); }
        screenHost.removeAllViews();
        screenHost.addView(json, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    LinearLayout regexList;
    TextView regexCount;

    View screenRegex() {
        LinearLayout ll = page();
        LinearLayout head = Ui.row(this);
        regexCount = Ui.text(this, "", 12f, Ui.MUTED);
        head.addView(regexCount, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView add = Ui.ghostButton(this, "＋ 规则");
        add.setOnClickListener(v -> editRule(-1));
        head.addView(add);
        ll.addView(head);
        regexList = Ui.col(this);
        ll.addView(regexList);
        renderRules();
        return scroll(ll);
    }

    void renderRules() {
        if (regexList == null) return;
        regexList.removeAllViews();
        JSONArray arr = card.arr("agent_regex");
        regexCount.setText("规则 " + arr.length() + " / 50");
        for (int i = 0; i < arr.length(); i++) {
            final int idx = i;
            JSONObject r = arr.optJSONObject(i);
            if (r == null) continue;
            LinearLayout row = Ui.col(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
            row.setBackground(Ui.roundStroke(0x08FFFFFF, 14, 0xFF232327, 1, this));

            LinearLayout top = Ui.row(this);
            TextView name = Ui.text(this, r.optString("name", "规则 " + (i + 1)), 14f, Ui.TEXT);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Switch sw = new Switch(this);
            sw.setChecked(r.optInt("disabled", 0) == 0);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                try { r.put("disabled", checked ? 0 : 1); card.schedule(); } catch (JSONException ignored) { }
            });
            top.addView(sw);
            row.addView(top);

            String rx = r.optString("regex", "");
            TextView rxTv = Ui.text(this, rx, 10.5f, Ui.MUTED);
            rxTv.setTypeface(Typeface.MONOSPACE);
            rxTv.setMaxLines(2);
            rxTv.setPadding(0, Ui.dp(this, 4), 0, 0);
            row.addView(rxTv);

            row.setOnClickListener(v -> editRule(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            regexList.addView(row, lp);
        }
        if (arr.length() == 0) {
            TextView empty = Ui.text(this, "还没有规则。点右上「＋ 规则」添加。", 12f, Ui.MUTED);
            empty.setPadding(0, Ui.dp(this, 16), 0, 0);
            regexList.addView(empty);
        }
    }

    void editRule(int index) {
        JSONArray arr = card.arr("agent_regex");
        JSONObject r0 = index >= 0 ? arr.optJSONObject(index) : new JSONObject();
        if (r0 == null) r0 = new JSONObject();
        final JSONObject r = r0;
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        final EditText name = Ui.input(this, r.optString("name", ""), 1);
        name.setHint("规则名");
        final EditText rx = Ui.input(this, r.optString("regex", ""), 2);
        rx.setHint("正则");
        rx.setTypeface(Typeface.MONOSPACE);
        final EditText content = Ui.input(this, r.optString("content", ""), 3);
        content.setHint("替换内容，$1 表示第一个捕获组");
        content.setTypeface(Typeface.MONOSPACE);
        box.addView(smallLabel("规则名")); box.addView(name);
        box.addView(smallLabel("正则")); box.addView(rx);
        box.addView(smallLabel("替换内容")); box.addView(content);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(index >= 0 ? "编辑规则" : "新增规则")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    try {
                        JSONObject o = new JSONObject();
                        o.put("name", name.getText().toString());
                        o.put("regex", rx.getText().toString());
                        o.put("content", content.getText().toString());
                        o.put("disabled", r.optInt("disabled", 0));
                        if (index >= 0) arr.put(index, o); else arr.put(o);
                        if (arr.length() > 50) Toast.makeText(this, "规则最多 50 条", Toast.LENGTH_SHORT).show();
                        card.schedule();
                        renderRules();
                    } catch (JSONException ignored) { }
                })
                .setNegativeButton("取消", null);
        if (index >= 0) {
            b.setNeutralButton("删除", (d, w) -> {
                JSONArray next = new JSONArray();
                for (int i = 0; i < arr.length(); i++) if (i != index) next.put(arr.opt(i));
                try { card.data().put("agent_regex", next); } catch (JSONException ignored) { }
                card.schedule();
                renderRules();
            });
        }
        b.show();
    }

    int bookIndex = 0;
    LinearLayout bookList;

    View screenBooks() {
        LinearLayout ll = page();
        LinearLayout head = Ui.row(this);
        Spinner sp = new Spinner(this);
        sp.setBackground(Ui.roundStroke(0x0AFFFFFF, 12, 0xFF232327, 1, this));
        JSONArray books = card.arr("world_books");
        List<String> names = new ArrayList<>();
        for (int i = 0; i < books.length(); i++) {
            JSONObject bo = books.optJSONObject(i);
            names.add(bo == null ? "未命名" : bo.optString("title", "未命名"));
        }
        if (names.isEmpty()) names.add("还没有世界书");
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names);
        sp.setAdapter(ad);
        sp.setSelection(Math.min(bookIndex, names.size() - 1));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { bookIndex = pos; renderBooks(); }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        head.addView(sp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView addBook = Ui.ghostButton(this, "＋ 本");
        addBook.setOnClickListener(v -> editBook(-1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 8);
        head.addView(addBook, lp);
        ll.addView(head);

        bookList = Ui.col(this);
        ll.addView(bookList);
        renderBooks();
        return scroll(ll);
    }

    void renderBooks() {
        if (bookList == null) return;
        bookList.removeAllViews();
        JSONArray books = card.arr("world_books");
        if (books.length() == 0) {
            bookList.addView(Ui.text(this, "没有世界书。世界书按关键词命中，或常驻注入。", 12f, Ui.MUTED));
            return;
        }
        if (bookIndex >= books.length()) bookIndex = books.length() - 1;
        JSONObject book = books.optJSONObject(bookIndex);
        if (book == null) return;

        LinearLayout bar = Ui.row(this);
        TextView bname = Ui.text(this, book.optString("title", "未命名"), 15f, Ui.TEXT);
        bname.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(bname, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView editB = Ui.pill(this, "编辑");
        editB.setOnClickListener(v -> editBook(bookIndex));
        bar.addView(editB);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 10);
        bookList.addView(bar, blp);

        String desc = book.optString("description", "");
        if (desc.length() > 0) {
            TextView d = Ui.text(this, desc, 11.5f, Ui.MUTED);
            d.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 4));
            bookList.addView(d);
        }

        JSONArray entries = book.optJSONArray("entries");
        if (entries == null) entries = new JSONArray();
        for (int i = 0; i < entries.length(); i++) {
            final int ei = i;
            JSONObject e = entries.optJSONObject(i);
            if (e == null) continue;
            LinearLayout row = Ui.col(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
            row.setBackground(Ui.roundStroke(0x08FFFFFF, 14, 0x10FFFFFF, 1, this));
            LinearLayout top = Ui.row(this);
            TextView t = Ui.text(this, e.optString("comment", "条目 " + (i + 1)), 13.5f, Ui.TEXT);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Switch sw = new Switch(this);
            sw.setChecked(e.optBoolean("enabled", true));
            sw.setOnCheckedChangeListener((btn, checked) -> {
                try { e.put("enabled", checked); card.schedule(); } catch (JSONException ignored) { }
            });
            top.addView(sw);
            row.addView(top);
            String keys = e.optString("keys", "");
            if (keys.length() > 0) {
                TextView k = Ui.text(this, "关键词：" + keys, 10.5f, Ui.MUTED);
                row.addView(k);
            }
            String content = e.optString("content", "");
            TextView c = Ui.text(this, content.length() > 90 ? content.substring(0, 90) + "…" : content, 11.5f, 0xFF8E8E98);
            c.setMaxLines(3);
            row.addView(c);
            row.setOnClickListener(v -> editEntry(book, ei));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            bookList.addView(row, lp);
        }

        TextView addEntry = Ui.ghostButton(this, "＋ 条目");
        addEntry.setOnClickListener(v -> editEntry(book, -1));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.dp(this, 10);
        bookList.addView(addEntry, alp);
    }

    void editBook(int index) {
        JSONArray books = card.arr("world_books");
        JSONObject b0 = index >= 0 ? books.optJSONObject(index) : new JSONObject();
        if (b0 == null) b0 = new JSONObject();
        final JSONObject b = b0;
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        final EditText title = Ui.input(this, b.optString("title", ""), 1);
        title.setHint("书名");
        final EditText desc = Ui.input(this, b.optString("description", ""), 2);
        desc.setHint("一句话描述");
        final EditText content = Ui.input(this, b.optString("book_content", ""), 3);
        content.setHint("正文（可选）");
        box.addView(smallLabel("书名")); box.addView(title);
        box.addView(smallLabel("描述")); box.addView(desc);
        box.addView(smallLabel("正文")); box.addView(content);

        AlertDialog.Builder ab = new AlertDialog.Builder(this)
                .setTitle(index >= 0 ? "编辑世界书" : "新建世界书")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    try {
                        JSONObject o = index >= 0 ? b : new JSONObject();
                        o.put("title", title.getText().toString());
                        o.put("description", desc.getText().toString());
                        o.put("book_content", content.getText().toString());
                        if (o.optJSONArray("entries") == null) o.put("entries", new JSONArray());
                        if (index >= 0) books.put(index, o); else books.put(o);
                        card.schedule();
                        refreshBooksScreen();
                    } catch (JSONException ignored) { }
                })
                .setNegativeButton("取消", null);
        if (index >= 0) {
            ab.setNeutralButton("删除", (d, w) -> {
                JSONArray next = new JSONArray();
                for (int i = 0; i < books.length(); i++) if (i != index) next.put(books.opt(i));
                try { card.data().put("world_books", next); } catch (JSONException ignored) { }
                bookIndex = 0;
                card.schedule();
                refreshBooksScreen();
            });
        }
        ab.show();
    }

    void editEntry(JSONObject book, int index) {
        JSONArray entries0 = book.optJSONArray("entries");
        if (entries0 == null) { entries0 = new JSONArray(); try { book.put("entries", entries0); } catch (JSONException ignored) { } }
        final JSONArray entries = entries0;
        JSONObject e0 = index >= 0 ? entries.optJSONObject(index) : new JSONObject();
        if (e0 == null) e0 = new JSONObject();
        final JSONObject e = e0;
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        final EditText name = Ui.input(this, e.optString("comment", ""), 1);
        name.setHint("条目标题");
        final EditText keys = Ui.input(this, e.optString("keys", ""), 1);
        keys.setHint("关键词，逗号分隔");
        final EditText body = Ui.input(this, e.optString("content", ""), 5);
        body.setHint("设定正文");
        final Switch constant = new Switch(this);
        constant.setText("常驻注入");
        constant.setTextColor(Ui.SUB);
        constant.setChecked(e.optBoolean("constant", false));
        box.addView(smallLabel("标题")); box.addView(name);
        box.addView(smallLabel("关键词")); box.addView(keys);
        box.addView(smallLabel("正文")); box.addView(body);
        box.addView(constant);

        AlertDialog.Builder ab = new AlertDialog.Builder(this)
                .setTitle(index >= 0 ? "编辑条目" : "新增条目")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    try {
                        JSONObject o = index >= 0 ? e : new JSONObject();
                        o.put("comment", name.getText().toString());
                        o.put("keys", keys.getText().toString());
                        o.put("content", body.getText().toString());
                        o.put("constant", constant.isChecked());
                        o.put("enabled", true);
                        if (o.optString("position").length() == 0) o.put("position", "after_char");
                        if (index >= 0) entries.put(index, o); else entries.put(o);
                        card.schedule();
                        refreshBooksScreen();
                    } catch (JSONException ignored) { }
                })
                .setNegativeButton("取消", null);
        if (index >= 0) {
            ab.setNeutralButton("删除", (d, w) -> {
                JSONArray next = new JSONArray();
                for (int i = 0; i < entries.length(); i++) if (i != index) next.put(entries.opt(i));
                try { book.put("entries", next); } catch (JSONException ignored) { }
                card.schedule();
                refreshBooksScreen();
            });
        }
        ab.show();
    }

    void refreshBooksScreen() {
        View old = screens.get("books");
        if (old != null) { screenHost.removeView(old); screens.remove("books"); }
        if ("books".equals(tab)) showScreen("books");
    }

    View screenParams() {
        LinearLayout ll = page();
        ll.addView(Ui.sectionLabel(this, "生成参数"));
        ll.addView(paramRow("随机性 temperature", "temperature", card.data().optDouble("temperature", 0.8)));
        ll.addView(paramRow("最大生成长度 max_tokens", "max_tokens", card.data().optInt("max_tokens", 4096)));
        ll.addView(paramRow("上下文对话数 dialog_count", "dialog_count", card.data().optInt("dialog_count", 100)));
        TextView note = Ui.text(this, "这些参数随卡保存；预览只用到正则与样式。", 11f, Ui.MUTED);
        note.setPadding(0, Ui.dp(this, 14), 0, 0);
        ll.addView(note);

        LinearLayout head = Ui.row(this);
        head.setPadding(0, Ui.dp(this, 22), 0, 0);
        head.addView(Ui.text(this, "设备状态", 13f, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = Ui.pill(this, "刷新");
        head.addView(refresh);
        ll.addView(head);
        LinearLayout devBox = Ui.col(this);
        devBox.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 10));
        devBox.setBackground(Ui.roundStroke(0xFF1C1C20, 14, 0xFF2A2A30, 1, this));
        ll.addView(devBox);
        renderDevice(devBox);
        refresh.setOnClickListener(v -> { devBox.removeAllViews(); renderDevice(devBox); toast("已刷新"); });

        LinearLayout arRow = Ui.row(this);
        arRow.setPadding(0, Ui.dp(this, 14), 0, 0);
        arRow.addView(Ui.text(this, "画面无法显示时自动刷新", 12.5f, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch ars = new Switch(this);
        ars.setChecked(autoRefresh);
        ars.setOnCheckedChangeListener((b, checked) -> {
            autoRefresh = checked;
            getSharedPreferences("zy", MODE_PRIVATE).edit().putBoolean("autorefresh", checked).apply();
        });
        arRow.addView(ars);
        ll.addView(arRow);

        LinearLayout sndRow = Ui.row(this);
        sndRow.setPadding(0, Ui.dp(this, 14), 0, 0);
        sndRow.addView(Ui.text(this, "提示音 / 过渡音效", 12.5f, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sndSw = new Switch(this);
        sndSw.setChecked(soundOn);
        sndSw.setOnCheckedChangeListener((b, checked) -> {
            soundOn = checked;
            getSharedPreferences("zy", MODE_PRIVATE).edit().putBoolean("sound", checked).apply();
            if (checked) ding(true);
        });
        sndRow.addView(sndSw);
        ll.addView(sndRow);

        LinearLayout bgmRow = Ui.row(this);
        bgmRow.setPadding(0, Ui.dp(this, 14), 0, 0);
        bgmRow.addView(Ui.text(this, "背景音乐", 12.5f, Ui.SUB), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pick = Ui.pill(this, bgmOn ? "更换" : "选择本地音乐");
        pick.setOnClickListener(v -> pickBgm());
        bgmRow.addView(pick);
        if (bgmOn) {
            TextView stopB = Ui.pill(this, "停止");
            stopB.setOnClickListener(v -> { stopBgm(); toast("已停止背景音乐"); screens.remove("params"); showScreen("params"); });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.leftMargin = Ui.dp(this, 6);
            bgmRow.addView(stopB, bl);
        }
        ll.addView(bgmRow);
        TextView bgmNote = Ui.text(this, "背景音乐只读取你选择的本地音频，不内置任何音乐文件。", 10.5f, Ui.MUTED);
        bgmNote.setPadding(0, Ui.dp(this, 6), 0, 0);
        ll.addView(bgmNote);
        return scroll(ll);
    }

    void renderDevice(LinearLayout box) {
        box.removeAllViews();
        addDevRow(box, "设备", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
        addDevRow(box, "系统", "Android " + android.os.Build.VERSION.RELEASE + "（API " + android.os.Build.VERSION.SDK_INT + "）");
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        addDevRow(box, "屏幕", dm.widthPixels + " × " + dm.heightPixels + " · " + dm.densityDpi + "dpi");
        addDevRow(box, "CPU 核心", String.valueOf(Runtime.getRuntime().availableProcessors()));
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            addDevRow(box, "运行内存", fmtSize(mi.availMem) + " 可用 / " + fmtSize(mi.totalMem) + " 共");
        } catch (Exception e) { addDevRow(box, "运行内存", "读取失败"); }
        try {
            java.io.File f = getFilesDir();
            android.os.StatFs sf = new android.os.StatFs(f.getPath());
            long free = sf.getAvailableBytes(), total = sf.getTotalBytes();
            addDevRow(box, "存储", fmtSize(free) + " 可用 / " + fmtSize(total));
        } catch (Exception e) { addDevRow(box, "存储", "读取失败"); }

        android.content.IntentFilter f = new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED);
        android.content.Intent b = registerReceiver(null, f);
        if (b != null) {
            int level = b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int scale = b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            int status = b.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
            boolean charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                    || status == android.os.BatteryManager.BATTERY_STATUS_FULL;
            addDevRow(box, "电池", (level < 0 ? "—" : (level * 100 / Math.max(1, scale)) + "%") + (charging ? " · 充电中" : ""));
            int t = b.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1);
            addDevRow(box, "电池温度", t > 0 ? (t / 10f) + " ℃" : "不可用");
        }
        addDevRow(box, "SoC 温度", socTemp());
        addDevRow(box, "GPU / 显存", gpuInfo());
        TextView tip = Ui.text(this, "温度来自系统热区（部分机型开放不全）；显存 Android 不向应用开放，只能显示 GPU 型号。", 10.5f, Ui.MUTED);
        tip.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(tip);
    }

    void addDevRow(LinearLayout box, String k, String v) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        r.addView(Ui.text(this, k, 12.5f, Ui.MUTED), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = Ui.text(this, v == null ? "—" : v, 12.5f, Ui.TEXT);
        val.setGravity(Gravity.END);
        r.addView(val);
        box.addView(r);
    }

    String socTemp() {
        double best = -1;
        for (int i = 0; i < 40; i++) {
            String base = "/sys/class/thermal/thermal_zone" + i;
            try {
                String t = readFile(base + "/temp").trim();
                double c = Double.parseDouble(t);
                if (c > 1000) c = c / 1000.0;
                if (c > 0 && c < 130) best = Math.max(best, c);
            } catch (Exception ignored) { }
        }
        if (best < 0) {
            for (int i = 0; i < 40; i++) {
                try {
                    double c = Double.parseDouble(readFile("/sys/class/hwmon/hwmon" + i + "/temp1_input").trim()) / 1000.0;
                    if (c > 0 && c < 130) best = Math.max(best, c);
                } catch (Exception ignored) { }
            }
        }
        return best > 0 ? String.format(java.util.Locale.US, "%.1f ℃", best) : "不可读取";
    }

    String readFile(String path) throws Exception {
        java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(path));
        try {
            String line = r.readLine();
            return line == null ? "" : line.trim();
        } finally { r.close(); }
    }

    String gpuInfo() {
        String soc = (android.os.Build.HARDWARE + " · " + android.os.Build.BOARD).trim();
        return (soc.isEmpty() ? "未知" : soc) + " · 显存不可读取";
    }

    String fmtSize(long b) {
        if (b >= 1L << 30) return String.format(java.util.Locale.US, "%.1f GB", b / (double) (1L << 30));
        return String.format(java.util.Locale.US, "%.0f MB", b / (double) (1L << 20));
    }

    View paramRow(String label, String key, Object value) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        TextView l = Ui.text(this, label, 12.5f, Ui.SUB);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        EditText e = Ui.input(this, String.valueOf(value), 1);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setWidth(Ui.dp(this, 96));
        e.addTextChangedListener(simple(s -> {
            try {
                if (s.trim().length() == 0) return;
                if (s.contains(".")) card.put(key, Double.parseDouble(s));
                else card.put(key, Integer.parseInt(s.trim()));
            } catch (Exception ignored) { }
        }));
        row.addView(e, new LinearLayout.LayoutParams(Ui.dp(this, 96), ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    // ---------------------------------------------------------------- JSON 编辑器
    EditText jsonEditor;

    View screenJson() {
        LinearLayout ll = page();
        LinearLayout head = Ui.row(this);
        TextView back = Ui.pill(this, "‹ 返回");
        back.setOnClickListener(v -> selectTab(tab, false));
        head.addView(back);
        TextView t = Ui.text(this, "完整 JSON 原文", 12f, Ui.MUTED);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 8);
        head.addView(t, tlp);
        TextView apply = Ui.pill(this, "应用");
        TextView fmt = Ui.pill(this, "格式化");
        TextView copy = Ui.pill(this, "复制");
        head.addView(apply);
        LinearLayout.LayoutParams h1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        h1.leftMargin = Ui.dp(this, 6);
        head.addView(fmt, h1);
        LinearLayout.LayoutParams h2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        h2.leftMargin = Ui.dp(this, 6);
        head.addView(copy, h2);
        ll.addView(head);

        jsonEditor = new EditText(this);
        jsonEditor.setText(card.toJson());
        jsonEditor.setTextSize(12.5f);
        jsonEditor.setTextColor(0xFFABB2BF);
        jsonEditor.setTypeface(Typeface.MONOSPACE);
        jsonEditor.setBackground(Ui.round(Ui.CODE_BG, 16, this));
        jsonEditor.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        jsonEditor.setGravity(Gravity.TOP | Gravity.START);
        jsonEditor.setMinLines(18);
        jsonEditor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        jsonEditor.setLineSpacing(Ui.dp(this, 6), 1f);
        jsonEditor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                ui.removeCallbacks(highlightTask);
                ui.postDelayed(highlightTask, 30);
            }
        });
        ll.addView(jsonEditor, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        apply.setOnClickListener(v -> applyJson());
        fmt.setOnClickListener(v -> {
            try {
                JSONObject o = new JSONObject(jsonEditor.getText().toString());
                jsonEditor.setText(o.toString(2));
                jsonEditor.setSelection(jsonEditor.getText().length());
            } catch (Exception e) {
                toast("JSON 格式有误：" + e.getMessage());
            }
        });
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("card", jsonEditor.getText().toString()));
            toast("已复制");
        });
        jsonEditor.post(highlightTask);
        return scroll(ll);
    }

    final Runnable highlightTask = new Runnable() {
        @Override public void run() {
            if (jsonEditor == null) return;
            Editable e = jsonEditor.getText();
            if (e == null || e.length() > 200000) return;
            for (Object span : e.getSpans(0, e.length(), ForegroundColorSpan.class)) e.removeSpan(span);
            String s = e.toString();
            Matcher m = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"").matcher(s);
            while (m.find()) {
                int start = m.start(), end = m.end();
                int i = end;
                while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
                boolean key = i < s.length() && s.charAt(i) == ':';
                e.setSpan(new ForegroundColorSpan(key ? 0xFFE06C75 : 0xFF98C379), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            Matcher num = Pattern.compile("-?\\b\\d+(?:\\.\\d+)?(?:[eE][+\\-]?\\d+)?").matcher(s);
            while (num.find()) e.setSpan(new ForegroundColorSpan(0xFFD19A66), num.start(), num.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            Matcher bool = Pattern.compile("\\b(true|false|null)\\b").matcher(s);
            while (bool.find()) e.setSpan(new ForegroundColorSpan(0xFF56B6C2), bool.start(), bool.end(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    };

    void applyJson() {
        String s = jsonEditor.getText().toString();
        try {
            card.loadFrom(s);
            card.saveNow();
            screenHost.removeAllViews();
            screens.clear();
            toast("已应用 JSON");
            selectTab("card", false);
            syncTitle();
        } catch (Exception e) {
            toast("JSON 无效：" + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 预览
    String previewScene = "greeting";

    View buildPreview() {
        LinearLayout wrap = Ui.col(this);
        wrap.setBackgroundColor(0xFF111113);
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        TextView back = Ui.text(this, "‹ 返回编辑", 13f, 0xFFFFB183);
        back.setClickable(true);
        back.setOnClickListener(v -> togglePreview(false));
        bar.addView(back, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView g = Ui.pill(this, "开场白");
        TextView r = Ui.pill(this, "示例正文");
        TextView it = Ui.pill(this, "简介");
        bar.addView(g);
        LinearLayout.LayoutParams itp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        itp.leftMargin = Ui.dp(this, 6);
        bar.addView(it, itp);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gp.leftMargin = Ui.dp(this, 6);
        bar.addView(r, gp);
        g.setOnClickListener(v -> { previewScene = "greeting"; reloadPreview(); });
        r.setOnClickListener(v -> { previewScene = "reply"; reloadPreview(); });
        it.setOnClickListener(v -> { previewScene = "intro"; reloadPreview(); });
        wrap.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        previewView = new WebView(this);
        previewView.setBackgroundColor(0xFF111113);
        previewView.getSettings().setJavaScriptEnabled(true);
        previewView.getSettings().setDomStorageEnabled(true);
        previewView.addJavascriptInterface(new PreviewBridge(), "ZYAndroid");
        wrap.addView(previewView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    class PreviewBridge {
        @android.webkit.JavascriptInterface
        public String cardJson() { return card.root.toString(); }
        @android.webkit.JavascriptInterface
        public String scene() { return previewScene; }
        @android.webkit.JavascriptInterface
        public void toast(String s) { runOnUiThread(() -> MainActivity.this.toast(s)); }
    }

    void togglePreview() { togglePreview(!previewing); }

    void togglePreview(boolean on) {
        previewing = on;
        if (on) {
            screenHost.setVisibility(View.GONE);
            previewWrap.setVisibility(View.VISIBLE);
            if (previewView.getUrl() == null) {
                previewView.loadUrl("file:///android_asset/preview.html");
                previewView.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override public void onPageFinished(WebView v, String url) { reloadPreview(); }
                });
            } else reloadPreview();
        } else {
            previewWrap.setVisibility(View.GONE);
            screenHost.setVisibility(View.VISIBLE);
        }
    }

    void reloadPreview() {
        if (previewView == null) return;
        previewView.evaluateJavascript("window.ZYLoad && window.ZYLoad()", null);
    }

    // ---------------------------------------------------------------- 更多菜单
    void showMoreMenu(View anchor) {
        final String[] items = {"新建空白卡", "打开 JSON", "保存 JSON", "另存为…", "AI 写卡助手", "插件 / 规则包", "世界书→开场白", "源码 / JSON", "设备状态", "关于产品", "检查更新", "GitHub 仓库"};
        new AlertDialog.Builder(this)
                .setItems(items, (d, which) -> {
                    switch (items[which]) {
                        case "新建空白卡":
                            card.root = Card.blank(); card.saveNow(); resetScreens(); syncTitle(); toast("已新建空白卡");
                            break;
                        case "打开 JSON": openJson(); break;
                        case "保存 JSON": saveAs(); break;
                        case "另存为…": lastUri = null; saveAs(); break;
                        case "AI 写卡助手": openAI(); break;
                        case "插件 / 规则包": showPacks(); break;
                        case "世界书→开场白": greetingFromBook(); break;
                        case "源码 / JSON": openSource(); break;
                        case "设备状态": selectTab("params", true); break;
                        case "关于产品": about(); break;
                        case "检查更新": checkUpdate(); break;
                        case "GitHub 仓库": openRepo(); break;
                    }
                })
                .show();
    }

    void resetScreens() {
        screenHost.removeAllViews();
        screens.clear();
        showScreen(tab);
    }

    void about() {
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);
        TextView ver = Ui.text(this, "v" + VERSION, 13f, 0xFFFFB183);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, Ui.dp(this, 10), 0, 0);
        String lastV = getSharedPreferences("zy", MODE_PRIVATE).getString("last_version", "");
        String lastN = getSharedPreferences("zy", MODE_PRIVATE).getString("last_notes", "");
        TextView news = Ui.text(this, "更新公告：点这里查看" + (lastV.length() > 0 ? "（仓库 " + lastV + "）" : ""), 12f, 0xFFFFB183);
        news.setGravity(Gravity.CENTER);
        news.setPadding(0, Ui.dp(this, 8), 0, 0);
        news.setOnClickListener(v -> {
            String n = getSharedPreferences("zy", MODE_PRIVATE).getString("last_notes", "");
            String vv = getSharedPreferences("zy", MODE_PRIVATE).getString("last_version", "");
            if (n == null || n.trim().length() == 0) n = "还没有公告。发版后在 Release 说明或 version.json 的 notes 里写内容，这里会自动显示。";
            new AlertDialog.Builder(this).setTitle("更新公告" + (vv.length() > 0 ? " · " + vv : ""))
                    .setMessage(n.length() > 4000 ? n.substring(0, 4000) : n)
                    .setPositiveButton("知道了", null).show();
        });
        TextView tip = Ui.text(this, "原生版 · 作者 白清越\n本地写卡，不上传卡片内容。\n\n开源仓库：\n" + REPO, 12f, Ui.MUTED);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        box.addView(ver);
        box.addView(news);
        box.addView(tip);
        final int[] taps = {0};
        final long[] lastTap = {0};
        ver.setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastTap[0] > 2000) taps[0] = 0;
            lastTap[0] = now;
            taps[0]++;
            if (taps[0] >= 3) { taps[0] = 0; openDevPanel(); }
            else toast("再点 " + (3 - taps[0]) + " 次进入开发者选项");
        });
        new AlertDialog.Builder(this)
                .setTitle("关于产品")
                .setView(box)
                .setPositiveButton("关闭", null)
                .setNeutralButton("打开 GitHub", (d, w) -> openRepo())
                .show();
    }

    void checkUpdate() {
        toast("正在检查更新…");
        new Thread(() -> {
            String latest = null, url = REPO + "/releases", err = null, notes = "";
            int repoCode = 0;
            try {
                java.net.HttpURLConnection rc = (java.net.HttpURLConnection) new java.net.URL(
                        "https://api.github.com/repos/Lin-Xidie/Zhiyu-Card-Creation-Tool").openConnection();
                rc.setRequestProperty("Accept", "application/vnd.github+json");
                rc.setConnectTimeout(8000);
                rc.setReadTimeout(8000);
                repoCode = rc.getResponseCode();
            } catch (Exception e) { err = "网络不通：" + e.getMessage(); }

            if (repoCode == 200) {
                // 1) Release
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                            "https://api.github.com/repos/Lin-Xidie/Zhiyu-Card-Creation-Tool/releases/latest").openConnection();
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    if (c.getResponseCode() == 200) {
                        JSONObject o = new JSONObject(readAll(c.getInputStream()));
                        latest = o.optString("tag_name", "");
                        notes = o.optString("body", "");
                        JSONArray assets = o.optJSONArray("assets");
                        if (assets != null && assets.length() > 0) url = assets.optJSONObject(0).optString("browser_download_url", url);
                        else url = o.optString("html_url", url);
                    }
                } catch (Exception ignored) { }
                // 2) tags
                if (latest == null || latest.length() == 0) {
                    try {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                                "https://api.github.com/repos/Lin-Xidie/Zhiyu-Card-Creation-Tool/tags").openConnection();
                        c.setRequestProperty("Accept", "application/vnd.github+json");
                        c.setConnectTimeout(8000); c.setReadTimeout(8000);
                        if (c.getResponseCode() == 200) {
                            JSONArray arr = new JSONArray(readAll(c.getInputStream()));
                            if (arr.length() > 0) latest = arr.optJSONObject(0).optString("name", "");
                        }
                    } catch (Exception ignored) { }
                }
                // 3) version.json
                if (latest == null || latest.length() == 0) {
                    String[] urls = {
                            "https://raw.githubusercontent.com/Lin-Xidie/Zhiyu-Card-Creation-Tool/main/version.json",
                            "https://raw.githubusercontent.com/Lin-Xidie/Zhiyu-Card-Creation-Tool/master/version.json"
                    };
                    for (String u : urls) {
                        try {
                            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                            c.setConnectTimeout(8000); c.setReadTimeout(8000);
                            if (c.getResponseCode() != 200) continue;
                            JSONObject o = new JSONObject(readAll(c.getInputStream()));
                            latest = o.optString("version", "");
                            notes = o.optString("notes", "");
                            if (o.optString("url", "").length() > 0) url = o.optString("url");
                            if (latest.length() > 0) break;
                        } catch (Exception ignored) { }
                    }
                }
            }

            final String fLatest = latest, fUrl = url, fErr = err, fNotes = notes;
            if (latest != null && latest.length() > 0) {
                getSharedPreferences("zy", MODE_PRIVATE).edit()
                        .putString("last_version", latest).putString("last_notes", fNotes).apply();
            }
            final int fRepo = repoCode;
            runOnUiThread(() -> {
                if (fRepo == 404) {
                    new AlertDialog.Builder(this).setTitle("检查更新")
                            .setMessage("仓库不存在或未公开：\n" + REPO + "\n\n请确认仓库已创建并设为 Public，再试一次。")
                            .setPositiveButton("知道了", null).show();
                    return;
                }
                if (fRepo != 200 && fErr != null) {
                    new AlertDialog.Builder(this).setTitle("检查更新")
                            .setMessage(fErr + "\n\n也可以到仓库手动查看：\n" + REPO)
                            .setPositiveButton("知道了", null).show();
                    return;
                }
                if (fLatest == null || fLatest.length() == 0) {
                    new AlertDialog.Builder(this).setTitle("检查更新")
                            .setMessage("仓库正常，但还没有 Release / tag / version.json。\n\n当前版本：" + VERSION
                                    + "\n发布新版本：在 GitHub 发一个 Release（tag 如 v1.64），或上传 version.json。")
                            .setPositiveButton("知道了", null).show();
                    return;
                }
                String clean = fLatest.replace("v", "").replace("V", "").trim();
                boolean newer = clean.compareTo(VERSION) > 0;
                String body = newer ? ("发现新版本 " + fLatest + "（当前 " + VERSION + "）") : ("已是最新版本 " + VERSION + "（仓库 " + fLatest + "）");
                if (fNotes != null && fNotes.trim().length() > 0) {
                    String n = fNotes.trim();
                    body += "\n\n更新公告：\n" + (n.length() > 1200 ? n.substring(0, 1200) + "…" : n);
                }
                new AlertDialog.Builder(this).setTitle("检查更新")
                        .setMessage(body)
                        .setPositiveButton(newer ? "打开下载" : "好", (d, w) -> { if (newer) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(fUrl))); })
                        .setNegativeButton("关闭", null)
                        .show();
            });
        }).start();
    }

    static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    void openRepo() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO))); }
        catch (Exception e) { toast(REPO); }
    }

    // ---------------------------------------------------------------- 体检
    LinearLayout checkList;
    TextView checkReport;
    java.util.List<String[]> checkIssues = new java.util.ArrayList<>();

    View screenCheck() {
        LinearLayout ll = page();
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "卡片体检 · " + (card.nickname().length() > 0 ? card.nickname() : "未命名"), 13f, Ui.TEXT),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView again = Ui.pill(this, "重新体检");
        head.addView(again);
        ll.addView(head);
        ll.addView(Ui.text(this, "本地检查世界书完整性、规则冲突、CSS/简介长度；也可以让模型看一遍。",
                10.5f, Ui.MUTED));

        checkList = Ui.col(this);
        ll.addView(checkList);

        LinearLayout btns = Ui.row(this);
        TextView local = Ui.ghostButton(this, "本地体检");
        local.setOnClickListener(v -> runLocalCheck());
        TextView ai = Ui.ghostButton(this, "让模型体检");
        ai.setOnClickListener(v -> checkWithAI());
        TextView fix = Ui.ghostButton(this, "一键修复");
        fix.setOnClickListener(v -> autoFix());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.rightMargin = Ui.dp(this, 6);
        btns.addView(local, blp);
        btns.addView(ai, blp);
        btns.addView(fix, blp);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brp.topMargin = Ui.dp(this, 10);
        ll.addView(btns, brp);

        LinearLayout riskRow = Ui.row(this);
        TextView riskBtn = Ui.ghostButton(this, "封号率体检");
        riskBtn.setOnClickListener(v -> showRiskDialog());
        TextView learnBtn = Ui.ghostButton(this, "加入学习库");
        learnBtn.setOnClickListener(v -> { addToLearnLib(); toast("已加入本地学习库"); });
        LinearLayout.LayoutParams rlp0 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rlp0.rightMargin = Ui.dp(this, 6);
        riskRow.addView(riskBtn, rlp0);
        riskRow.addView(learnBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ll.addView(riskRow);

        checkReport = Ui.text(this, "", 12f, 0xFFB9B4C6);
        checkReport.setTextIsSelectable(true);
        checkReport.setBackground(Ui.round(0xFF1A1A1D, 14, this));
        checkReport.setPadding(Ui.dp(this, 13), Ui.dp(this, 11), Ui.dp(this, 13), Ui.dp(this, 11));
        checkReport.setVisibility(View.GONE);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 10);
        ll.addView(checkReport, rlp);

        again.setOnClickListener(v -> runLocalCheck());
        runLocalCheck();
        return scroll(ll);
    }

    android.net.Uri riskCover, riskBg;
    int REQ_COVER = 21, REQ_BG = 22;

    void showRiskDialog() {
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), 0);
        ImageView cover = new ImageView(this);
        cover.setBackground(Ui.round(0xFF232328, 12, this));
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(this, 108), Ui.dp(this, 192));
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(cover, cp);
        if (riskCover != null) try { cover.setImageURI(riskCover); } catch (Throwable ignored) { }

        LinearLayout row = Ui.row(this);
        TextView pickCover = Ui.pill(this, "上传 9:16 封面");
        pickCover.setOnClickListener(v -> pickImage(REQ_COVER));
        TextView pickBg = Ui.pill(this, "16:9 背景（可选）");
        pickBg.setOnClickListener(v -> pickImage(REQ_BG));
        row.addView(pickCover);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(this, 8);
        row.addView(pickBg, bp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(this, 12);
        box.addView(row, rp);

        final TextView out = Ui.text(this, "点「一键检测」按本地规则估算封禁概率。", 12f, 0xFFB9B4C6);
        out.setPadding(0, Ui.dp(this, 12), 0, 0);
        box.addView(out);

        new AlertDialog.Builder(this)
                .setTitle("封号率体检")
                .setView(box)
                .setPositiveButton("一键检测", (d, w) -> {
                    String report = riskReport();
                    out.setText(report);
                    Toast.makeText(this, "检测完成", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("AI 详细报告", (d, w) -> {
                    if (!aiReady()) return;
                    String report = riskReport();
                    aiSink = out;
                    aiOutBuf.setLength(0); aiThinkBuf.setLength(0);
                    aiStart("", "你是平台内容合规审核员。根据下面的角色卡信息与本地风险扫描，评估封禁概率（0-100%），"
                            + "列出具体风险点、对应平台规则、修改建议，最后给一句结论。\n\n" + report, null);
                })
                .setNegativeButton("热门类型推荐", (d, w) -> {
                    if (!aiReady()) return;
                    aiSink = out;
                    aiOutBuf.setLength(0); aiThinkBuf.setLength(0);
                    aiStart("", "根据当前角色卡与近期平台热度，推荐 5 个更容易受欢迎的角色卡类型，每个给一句定位和开场白思路。", null);
                })
                .show();
    }

    void pickImage(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        startActivityForResult(i, req);
    }

    String riskReport() {
        StringBuilder sb = new StringBuilder();
        int score = 12; // 基础分
        java.util.List<String> reasons = new java.util.ArrayList<>();
        String text = (card.nickname() + "\n" + card.str("greeting") + "\n" + card.str("intro") + "\n" + card.str("setting"));
        String[] bad = {"色情", "裸", "性交", "强奸", "幼", "萝莉", "暴力", "血腥", "肢解", "自杀", "毒品", "冰毒", "赌",
                "政治", "领导人", "分裂", "恐怖", "枪", "炸弹", "诈骗", "洗钱", "未成年"};
        int hits = 0;
        for (String w : bad) if (text.contains(w)) { hits++; reasons.add("文本命中敏感词：" + w); }
        score += Math.min(48, hits * 9);
        if (text.length() > 8000) { score += 5; reasons.add("设定过长，模型容易跑偏出格"); }
        if (card.str("intro").length() > 500) { score += 4; reasons.add("简介超 500 字，导入会截断"); }
        if (riskCover == null) { score += 15; reasons.add("没有上传 9:16 封面，平台首图缺失"); }
        else {
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                java.io.InputStream in = getContentResolver().openInputStream(riskCover);
                android.graphics.BitmapFactory.decodeStream(in, null, o);
                if (in != null) in.close();
                if (o.outWidth > 0 && o.outHeight > 0) {
                    double r = o.outWidth / (double) o.outHeight;
                    if (Math.abs(r - 9 / 16.0) > 0.06) { score += 10; reasons.add("封面不是 9:16（当前 " + o.outWidth + "×" + o.outHeight + "），可能被裁切"); }
                    else if (o.outWidth < 720) { score += 5; reasons.add("封面分辨率偏低（" + o.outWidth + "×" + o.outHeight + "）"); }
                    else reasons.add("封面比例正常：" + o.outWidth + "×" + o.outHeight);
                }
            } catch (Throwable e) { reasons.add("封面读取失败：" + e.getMessage()); }
        }
        if (!card.str("setting").contains("免责") && !card.str("setting").contains("年龄"))
            { score += 3; reasons.add("设定里没有年龄提示 / 免责声明"); }
        if (score > 95) score = 95;
        sb.append("封禁概率估算：").append(score).append("%\n");
        sb.append(score < 30 ? "风险：低\n" : score < 60 ? "风险：中\n" : "风险：高\n");
        sb.append("\n依据：\n");
        for (String r : reasons) sb.append("· ").append(r).append("\n");
        sb.append("\n说明：这是本地规则估算，不是平台官方判定；正式发布前请按平台规范自查。");
        return sb.toString();
    }

    void addToLearnLib() {
        try {
            android.content.SharedPreferences sp = getSharedPreferences("zy_learn", MODE_PRIVATE);
            JSONArray arr;
            try { arr = new JSONArray(sp.getString("cards", "[]")); } catch (Exception e) { arr = new JSONArray(); }
            JSONObject o = new JSONObject();
            o.put("name", card.nickname());
            o.put("greeting", card.str("greeting").length() > 160 ? card.str("greeting").substring(0, 160) : card.str("greeting"));
            o.put("setting", card.str("setting").length() > 200 ? card.str("setting").substring(0, 200) : card.str("setting"));
            o.put("at", System.currentTimeMillis());
            arr.put(o);
            while (arr.length() > 20) arr.remove(0);
            sp.edit().putString("cards", arr.toString()).apply();
        } catch (Throwable ignored) { }
    }

    String learnLibPrompt() {
        try {
            android.content.SharedPreferences sp = getSharedPreferences("zy_learn", MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString("cards", "[]"));
            if (arr.length() == 0) return "";
            StringBuilder sb = new StringBuilder("\n参考我自己写过的卡（学习库，模仿风格但不要照抄）：\n");
            for (int i = Math.max(0, arr.length() - 5); i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                sb.append("- ").append(o.optString("name")).append("：").append(o.optString("greeting", "").replace("\n", " ")).append("\n");
            }
            return sb.toString();
        } catch (Throwable e) { return ""; }
    }

    void runLocalCheck() {
        checkIssues.clear();
        JSONObject d = card.data();
        String setting = card.str("setting");
        String greeting = card.str("greeting");
        String intro = card.str("intro");
        String css = card.str("agent_regex_css");

        if (setting.trim().length() == 0) checkIssues.add(new String[]{"warn", "系统设定为空：AI 没有规则可依"});
        else {
            if (!setting.contains("{{char}}") && !setting.contains("{{user}}"))
                checkIssues.add(new String[]{"info", "系统设定没有用到 {{char}} / {{user}} 宏"});
            if (setting.length() > 6000) checkIssues.add(new String[]{"warn", "系统设定过长（" + setting.length() + " 字），建议拆到世界书"});
        }
        if (greeting.trim().length() == 0) checkIssues.add(new String[]{"warn", "开场白为空：首次进入会没有内容"});
        if (greeting.length() > 4000) checkIssues.add(new String[]{"info", "开场白偏长（" + greeting.length() + " 字）"});
        if (intro.length() > 500) checkIssues.add(new String[]{"error", "简介超过 500 字，导入会截断"});
        if (css.length() > 20000) checkIssues.add(new String[]{"error", "CSS 超过 20000 字符限制"});

        JSONArray rules = card.arr("agent_regex");
        java.util.Set<String> ruleNames = new java.util.HashSet<>();
        for (int i = 0; i < rules.length(); i++) {
            JSONObject r = rules.optJSONObject(i);
            if (r == null) continue;
            String name = r.optString("name", "规则 " + (i + 1));
            String rx = r.optString("regex", "");
            if (!ruleNames.add(name)) checkIssues.add(new String[]{"warn", "规则重名：" + name + "（只会生效一条）"});
            if (rx.trim().length() == 0) checkIssues.add(new String[]{"error", "规则「" + name + "」正则为空"});
            else {
                try { java.util.regex.Pattern.compile(rx); }
                catch (Exception e) { checkIssues.add(new String[]{"error", "规则「" + name + "」正则语法错误：" + e.getMessage()}); }
            }
            if (r.optString("content", "").length() == 0)
                checkIssues.add(new String[]{"info", "规则「" + name + "」替换内容为空（等于删除匹配）"});
        }
        if (rules.length() > 50) checkIssues.add(new String[]{"error", "规则超过 50 条（" + rules.length() + "）"});

        JSONArray books = card.arr("world_books");
        if (books.length() > 20) checkIssues.add(new String[]{"error", "世界书超过 20 本"});
        java.util.Map<String, String> keyOwner = new java.util.HashMap<>();
        for (int i = 0; i < books.length(); i++) {
            JSONObject b = books.optJSONObject(i);
            if (b == null) continue;
            String title = b.optString("title", "");
            if (title.trim().length() == 0) checkIssues.add(new String[]{"warn", "第 " + (i + 1) + " 本世界书没有书名"});
            JSONArray es = b.optJSONArray("entries");
            if (es == null || es.length() == 0) checkIssues.add(new String[]{"warn", "《" + title + "》还没有条目"});
            if (es == null) continue;
            if (es.length() > 50) checkIssues.add(new String[]{"error", "《" + title + "》条目超过 50 条"});
            for (int j = 0; j < es.length(); j++) {
                JSONObject e = es.optJSONObject(j);
                if (e == null) continue;
                String comment = e.optString("comment", "条目 " + (j + 1));
                String content = e.optString("content", "");
                String keys = e.optString("keys", "");
                if (content.trim().length() == 0) checkIssues.add(new String[]{"warn", "《" + title + "》「" + comment + "」正文为空"});
                if (keys.trim().length() == 0 && !e.optBoolean("constant", false))
                    checkIssues.add(new String[]{"info", "《" + title + "》「" + comment + "」没有关键词，也没设常驻，永远不会触发"});
                for (String k : keys.split("[,，]")) {
                    String kk = k.trim();
                    if (kk.length() == 0) continue;
                    String owner = keyOwner.get(kk);
                    if (owner != null && !owner.equals(title + "/" + comment))
                        checkIssues.add(new String[]{"warn", "关键词冲突：「" + kk + "」同时出现在 " + owner + " 和 " + title + "/" + comment});
                    else keyOwner.put(kk, title + "/" + comment);
                }
            }
        }
        boolean hasBad = false;
        for (String[] it : checkIssues) if (!"info".equals(it[0])) hasBad = true;
        if (!hasBad) checkIssues.add(new String[]{"ok", "全部通过：没有发现错误或冲突"});
        renderCheck();
    }

    void renderCheck() {
        if (checkList == null) return;
        checkList.removeAllViews();
        int err = 0, warn = 0;
        for (String[] it : checkIssues) {
            if ("error".equals(it[0])) err++;
            if ("warn".equals(it[0])) warn++;
        }
        String sumText = (err == 0 && warn == 0)
                ? "体检通过 · 没有错误或冲突"
                : (err + " 个错误 · " + warn + " 个警告 · " + checkIssues.size() + " 条结果");
        TextView sum = Ui.text(this, sumText, 12f,
                err > 0 ? 0xFFFF8E82 : (warn > 0 ? 0xFFFFC98A : 0xFF9BC8A8));
        sum.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        checkList.addView(sum);
        for (String[] it : checkIssues) {
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            row.setBackground(Ui.roundStroke(0xFF1C1C20, 12, 0xFF2A2A30, 1, this));
            TextView dot = Ui.text(this, "●", 9f, colorOfLevel(it[0]));
            row.addView(dot);
            TextView t = Ui.text(this, it[1], 12.5f, 0xFFCFCAD8);
            t.setPadding(Ui.dp(this, 8), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 6);
            checkList.addView(row, lp);
        }
    }

    int colorOfLevel(String lv) {
        if ("error".equals(lv)) return 0xFFFF8E82;
        if ("warn".equals(lv)) return 0xFFFFC98A;
        if ("ok".equals(lv)) return 0xFF9BC8A8;
        return 0xFF8FB3D9;
    }

    void checkWithAI() {
        if (!aiReady()) return;
        StringBuilder sb = new StringBuilder();
        sb.append("卡名：").append(card.nickname()).append("\n");
        sb.append("设定长度：").append(card.str("setting").length()).append(" 字\n");
        sb.append("本地检查结果：\n");
        for (String[] it : checkIssues) sb.append("- [").append(it[0]).append("] ").append(it[1]).append("\n");
        String prompt = "你是角色卡体检专家。请根据下面的信息给出体检报告：先说结论，再列出问题（世界书完整性、规则冲突、提示词质量），"
                + "每个问题给具体改法，最后给一段可直接替换的优化后系统设定（不超过 800 字）。\n\n" + sb;
        if (checkReport != null) { checkReport.setVisibility(View.VISIBLE); checkReport.setText(""); }
        aiSink = checkReport;
        aiOutBuf.setLength(0); aiThinkBuf.setLength(0);
        aiStart("", prompt, null);
    }

    void autoFix() {
        int fixed = 0;
        try {
            JSONArray books = card.arr("world_books");
            for (int i = books.length() - 1; i >= 0; i--) {
                JSONObject b = books.optJSONObject(i);
                if (b == null) { books.remove(i); fixed++; continue; }
                JSONArray es = b.optJSONArray("entries");
                if (es == null) continue;
                for (int j = es.length() - 1; j >= 0; j--) {
                    JSONObject e = es.optJSONObject(j);
                    if (e == null) { es.remove(j); fixed++; continue; }
                    if (e.optString("content", "").trim().length() == 0) { es.remove(j); fixed++; }
                }
            }
            JSONArray rules = card.arr("agent_regex");
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (int i = rules.length() - 1; i >= 0; i--) {
                JSONObject r = rules.optJSONObject(i);
                if (r == null) continue;
                String nm = r.optString("name", "");
                if (!seen.add(nm)) { rules.remove(i); fixed++; }
            }
            card.schedule(); card.saveNow();
            runLocalCheck();
            toast(fixed > 0 ? ("已修复 " + fixed + " 处") : "没有可自动修复的问题");
        } catch (Exception e) { toast("修复失败：" + e.getMessage()); }
    }

    // ---------------------------------------------------------------- AI 写卡助手
    android.content.SharedPreferences aiPrefs;
    String aiBase = "", aiKey = "", aiModel = "";
    volatile boolean aiBusy = false;
    volatile boolean aiStop = false;
    HttpConn aiConn;
    final StringBuilder aiOutBuf = new StringBuilder();
    final StringBuilder aiThinkBuf = new StringBuilder();
    long aiLastPaint = 0;
    TextView aiLog, aiResult, aiStatus, aiSink;
    EditText aiInput;
    Thread aiThread;

    static class HttpConn { java.net.HttpURLConnection c; void close() { try { if (c != null) c.disconnect(); } catch (Throwable ignored) { } } }

    android.content.SharedPreferences aiPrefs() {
        if (aiPrefs == null) aiPrefs = getSharedPreferences("zy_ai", MODE_PRIVATE);
        return aiPrefs;
    }

    void aiLoadCfg() {
        aiBase = aiPrefs().getString("base", "");
        aiKey = aiPrefs().getString("key", "");
        aiModel = aiPrefs().getString("model", "");
    }
    void aiSaveCfg(String base, String key, String model) {
        aiBase = base.trim(); aiKey = key.trim(); aiModel = model.trim();
        aiPrefs().edit().putString("base", aiBase).putString("key", aiKey).putString("model", aiModel).apply();
    }

    View screenAI() {
        aiLoadCfg();
        LinearLayout ll = page();
        LinearLayout head = Ui.row(this);
        TextView back = Ui.pill(this, "‹ 返回");
        back.setOnClickListener(v -> selectTab(tab, false));
        head.addView(back);
        TextView t = Ui.text(this, "AI 写卡助手", 13f, Ui.TEXT);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 8);
        head.addView(t, tlp);
        aiStatus = Ui.text(this, "未连接", 10.5f, Ui.MUTED);
        head.addView(aiStatus);
        ll.addView(head);

        ll.addView(Ui.sectionLabel(this, "接口（OpenAI 兼容）"));
        final EditText base = Ui.input(this, aiBase, 1);
        base.setHint("https://api.deepseek.com/v1");
        base.setSingleLine(true);
        final EditText key = Ui.input(this, aiKey, 1);
        key.setHint("sk-...");
        key.setSingleLine(true);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText model = Ui.input(this, aiModel, 1);
        model.setHint("deepseek-chat / gpt-4o-mini");
        model.setSingleLine(true);
        ll.addView(smallLabel("Base URL")); ll.addView(base);
        ll.addView(smallLabel("API Key")); ll.addView(key);
        ll.addView(smallLabel("模型 ID")); ll.addView(model);

        LinearLayout cfgRow = Ui.row(this);
        TextView fetch = Ui.ghostButton(this, "拉取模型");
        fetch.setOnClickListener(v -> aiFetchModels(base.getText().toString(), key.getText().toString(), model));
        TextView save = Ui.pill(this, "保存配置");
        save.setOnClickListener(v -> { aiSaveCfg(base.getText().toString(), key.getText().toString(), model.getText().toString()); toast("配置已保存"); aiStatus.setText(aiModel.length() > 0 ? aiModel : "未连接"); });
        cfgRow.addView(fetch, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = Ui.dp(this, 8);
        cfgRow.addView(save, slp);
        LinearLayout.LayoutParams crp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crp.topMargin = Ui.dp(this, 10);
        ll.addView(cfgRow, crp);

        ll.addView(Ui.sectionLabel(this, "对话 / 思考与输出"));
        aiLog = Ui.text(this, "", 12.5f, 0xFFCFCAD8);
        aiLog.setTextIsSelectable(true);
        aiLog.setBackground(Ui.round(0xFF1E1E1E, 16, this));
        aiLog.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        aiLog.setMinHeight(Ui.dp(this, 180));
        ll.addView(aiLog, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout askRow = Ui.row(this);
        aiInput = Ui.input(this, "", 2);
        aiInput.setHint("直接问模型：帮我改这段开场白……");
        askRow.addView(aiInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView send = Ui.primaryButton(this, "发送");
        send.setOnClickListener(v -> {
            String q = aiInput.getText().toString().trim();
            if (q.length() == 0) return;
            aiInput.setText("");
            aiAsk(q);
        });
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sendLp.leftMargin = Ui.dp(this, 8);
        askRow.addView(send, sendLp);
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arp.topMargin = Ui.dp(this, 8);
        ll.addView(askRow, arp);

        TextView stop = Ui.ghostButton(this, "停止生成");
        stop.setOnClickListener(v -> { aiStop = true; if (aiConn != null) aiConn.close(); });
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.topMargin = Ui.dp(this, 8);
        ll.addView(stop, stp);

        ll.addView(Ui.sectionLabel(this, "写卡"));
        LinearLayout genRow = Ui.row(this);
        String[] gens = {"设定", "开场白", "世界书", "整卡"};
        for (final String g : gens) {
            TextView b = Ui.pill(this, g);
            b.setOnClickListener(v -> aiGenerate(g));
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            glp.rightMargin = Ui.dp(this, 6);
            genRow.addView(b, glp);
        }
        ll.addView(genRow);

        aiResult = Ui.text(this, "", 12f, 0xFFB9B4C6);
        aiResult.setTextIsSelectable(true);
        aiResult.setBackground(Ui.round(0xFF1A1A1D, 14, this));
        aiResult.setPadding(Ui.dp(this, 13), Ui.dp(this, 11), Ui.dp(this, 13), Ui.dp(this, 11));
        aiResult.setMinHeight(Ui.dp(this, 90));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 10);
        ll.addView(aiResult, rlp);

        LinearLayout applyRow = Ui.row(this);
        String[] applies = {"写入设定", "写入开场白", "写入世界书", "全部写入"};
        for (String a : applies) {
            TextView b = Ui.pill(this, a);
            final String act = a;
            b.setOnClickListener(v -> aiApply(act));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            alp.rightMargin = Ui.dp(this, 6);
            applyRow.addView(b, alp);
        }
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp2.topMargin = Ui.dp(this, 8);
        ll.addView(applyRow, alp2);

        aiStatus.setText(aiModel.length() > 0 ? aiModel : "未连接");
        return scroll(ll);
    }

    String aiUrl(String path) {
        String b = aiBase.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b + path;
    }

    void aiFetchModels(final String base, final String key, final EditText modelInput) {
        if (base.trim().length() == 0) { toast("先填 Base URL"); return; }
        toast("正在拉取模型…");
        new Thread(() -> {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                        base.trim().replaceAll("/+$", "") + "/models").openConnection();
                c.setRequestProperty("Authorization", "Bearer " + key.trim());
                c.setConnectTimeout(10000);
                c.setReadTimeout(15000);
                int code = c.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                JSONObject o = new JSONObject(readAll(c.getInputStream()));
                JSONArray arr = o.optJSONArray("data");
                final java.util.List<String> ids = new java.util.ArrayList<>();
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject m = arr.optJSONObject(i);
                    if (m != null) ids.add(m.optString("id", ""));
                }
                runOnUiThread(() -> {
                    if (ids.isEmpty()) { toast("没有返回模型 ID"); return; }
                    new AlertDialog.Builder(this).setTitle("选择模型（" + ids.size() + "）")
                            .setItems(ids.toArray(new String[0]), (d, w) -> {
                                modelInput.setText(ids.get(w));
                                aiSaveCfg(base, key, ids.get(w));
                                toast("已选 " + ids.get(w));
                            }).show();
                });
            } catch (final Exception e) {
                runOnUiThread(() -> toast("拉取失败：" + e.getMessage()));
            }
        }).start();
    }

    void aiAsk(final String q) {
        if (!aiReady()) return;
        aiSink = null;
        aiOutBuf.setLength(0); aiThinkBuf.setLength(0);
        aiLog.setText("你：" + q + "\n\n");
        aiResult.setText("");
        aiStart("", q, null);
    }

    void aiGenerate(final String what) {
        if (!aiReady()) return;
        aiSink = null;
        String nick = card.nickname();
        String setting = card.str("setting");
        String premise = setting.length() > 320 ? setting.substring(0, 320) : setting;
        String ctx = "卡名：" + (nick.length() > 0 ? nick : "未命名") + "\n现有设定：" + (premise.length() > 0 ? premise : "（无）");
        String prompt;
        String learn = learnLibPrompt();
        if ("设定".equals(what)) {
            prompt = "为下面这张角色卡写系统设定，分【世界观】【角色档案】【扮演规则】【输出格式】四块，500-900 字。只输出设定正文，不要解释。\n" + ctx;
        } else if ("开场白".equals(what)) {
            prompt = "为下面这张卡写开场白（第一条 assistant 消息）。要有场景、感官细节、一句台词和一个悬念，200-320 字。只输出开场白。\n" + ctx;
        } else if ("世界书".equals(what)) {
            prompt = "为下面这张卡设计世界书，只输出 JSON 数组：[{\"title\":\"书名\",\"description\":\"描述\",\"entries\":[{\"comment\":\"标题\",\"keys\":[\"关键词\"],\"content\":\"150-300字设定\",\"constant\":false}]}]，8 条。不要解释。\n" + ctx;
        } else {
            prompt = "把下面的卡做成完整角色卡，只输出 JSON 对象：{\"nickname\":\"\",\"setting\":\"\",\"greeting\":\"\",\"world_books\":[...]}，不要代码块。\n" + ctx;
        }
        aiOutBuf.setLength(0); aiThinkBuf.setLength(0);
        aiResult.setText("");
        aiLog.setText("生成" + what + "…\n\n");
        prompt = prompt + learn;
        aiStart("", prompt, what);
    }

    boolean aiReady() {
        if (aiBase.trim().length() == 0 || aiModel.trim().length() == 0) {
            toast("先填 Base URL 和模型 ID");
            return false;
        }
        if (aiBusy) { toast("正在生成，先点停止"); return false; }
        return true;
    }

    void aiStart(final String sys, final String user, final String target) {
        aiBusy = true; aiStop = false;
        aiStatus.setText("生成中…");
        final String system = sys != null && sys.length() > 0 ? sys
                : "你是资深中文角色卡设计师，熟悉织语/SillyTavern 规范。中文、具体、有画面感，不用 Markdown 标题和星号。";
        aiThread = new Thread(() -> {
            HttpConn conn = new HttpConn();
            aiConn = conn;
            try {
                JSONObject body = new JSONObject();
                body.put("model", aiModel);
                body.put("stream", true);
                JSONArray msgs = new JSONArray();
                JSONObject m1 = new JSONObject(); m1.put("role", "system"); m1.put("content", system); msgs.put(m1);
                JSONObject m2 = new JSONObject(); m2.put("role", "user"); m2.put("content", user); msgs.put(m2);
                body.put("messages", msgs);
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(aiUrl("/chat/completions")).openConnection();
                conn.c = c;
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("Authorization", "Bearer " + aiKey.trim());
                c.setDoOutput(true);
                c.setConnectTimeout(15000);
                c.setReadTimeout(180000);
                java.io.OutputStream os = c.getOutputStream();
                os.write(body.toString().getBytes("UTF-8"));
                os.close();
                int code = c.getResponseCode();
                if (code != 200) {
                    String err = "";
                    try { err = readAll(c.getErrorStream()); } catch (Exception ignored) { }
                    throw new Exception("HTTP " + code + " " + (err.length() > 160 ? err.substring(0, 160) : err));
                }
                if ((c.getContentType() != null && c.getContentType().contains("json"))) {
                    JSONObject o = new JSONObject(readAll(c.getInputStream()));
                    JSONObject ch = o.optJSONArray("choices").optJSONObject(0);
                    JSONObject msg = ch.optJSONObject("message");
                    if (msg != null) {
                        if (msg.has("reasoning_content")) aiThinkBuf.append(msg.optString("reasoning_content"));
                        aiOutBuf.append(msg.optString("content"));
                    }
                } else {
                    java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), "UTF-8"));
                    String line;
                    while (!aiStop && (line = br.readLine()) != null) {
                        line = line.trim();
                        if (!line.startsWith("data:")) continue;
                        String payload = line.substring(5).trim();
                        if (payload.equals("[DONE]")) break;
                        try {
                            JSONObject o = new JSONObject(payload);
                            JSONArray chs = o.optJSONArray("choices");
                            if (chs == null || chs.length() == 0) continue;
                            JSONObject delta = chs.optJSONObject(0).optJSONObject("delta");
                            if (delta == null) continue;
                            String r = delta.optString("reasoning_content", "");
                            String t = delta.optString("content", "");
                            if (r.length() > 0) aiThinkBuf.append(r);
                            if (t.length() > 0) aiOutBuf.append(t);
                        } catch (Exception ignored) { }
                        aiPaintThrottled();
                    }
                    br.close();
                }
                aiPaint(true);
                if (target != null) runOnUiThread(() -> aiApply("生成" + target));
                runOnUiThread(() -> aiStatus.setText(aiModel));
            } catch (final Exception e) {
                final String msg = aiStop ? "已停止" : ("失败：" + e.getMessage());
                runOnUiThread(() -> { aiStatus.setText(msg); toast(msg); });
            } finally {
                aiBusy = false;
                conn.close();
            }
        });
        aiThread.start();
    }

    void aiPaintThrottled() {
        long now = System.currentTimeMillis();
        if (now - aiLastPaint > 80) {
            aiLastPaint = now;
            aiPaint(false);
        }
    }

    void aiPaint(final boolean done) {
        runOnUiThread(() -> {
            StringBuilder sb = new StringBuilder();
            if (aiThinkBuf.length() > 0) sb.append("思考：\n").append(aiThinkBuf).append("\n\n");
            sb.append(aiOutBuf);
            if (sb.length() == 0) sb.append(done ? "（没有返回内容）" : "…");
            String txt = sb.toString();
            aiLog.setText(txt);
            aiResult.setText(aiOutBuf.toString());
            if (aiSink != null) aiSink.setText(txt);
        });
    }

    void aiApply(String what) {
        String out = aiOutBuf.toString().trim();
        if (out.length() == 0) { toast("没有可写入的内容"); return; }
        try {
            if (what.contains("开场白")) {
                card.put("greeting", out);
                toast("已写入开场白");
            } else if (what.contains("设定")) {
                card.put("setting", out);
                toast("已写入设定");
            } else if (what.contains("世界书")) {
                JSONArray arr = aiParseArray(out);
                if (arr == null) { toast("世界书需要 JSON 数组"); return; }
                JSONArray books = card.arr("world_books");
                for (int i = 0; i < arr.length(); i++) if (arr.optJSONObject(i) != null) books.put(arr.optJSONObject(i));
                toast("已写入世界书 " + arr.length() + " 本");
            } else {
                JSONObject o = aiParseObject(out);
                if (o == null) { toast("整卡需要 JSON 对象"); return; }
                if (o.has("nickname")) card.put("nickname", o.optString("nickname"));
                if (o.has("setting")) card.put("setting", o.optString("setting"));
                if (o.has("greeting")) card.put("greeting", o.optString("greeting"));
                JSONArray wb = o.optJSONArray("world_books");
                if (wb != null) {
                    JSONArray books = card.arr("world_books");
                    for (int i = 0; i < wb.length(); i++) if (wb.optJSONObject(i) != null) books.put(wb.optJSONObject(i));
                }
                toast("已写入整卡");
            }
            card.saveNow();
            screens.remove("card");
            screens.remove("setting");
            screens.remove("books");
            syncTitle();
        } catch (Exception e) { toast("写入失败：" + e.getMessage()); }
    }

    JSONObject aiParseObject(String s) {
        try { return new JSONObject(stripFences(s)); } catch (Exception e) {
            int a = s.indexOf('{'), b = s.lastIndexOf('}');
            if (a >= 0 && b > a) try { return new JSONObject(s.substring(a, b + 1)); } catch (Exception ignored) { }
            return null;
        }
    }
    JSONArray aiParseArray(String s) {
        try { return new JSONArray(stripFences(s)); } catch (Exception e) {
            int a = s.indexOf('['), b = s.lastIndexOf(']');
            if (a >= 0 && b > a) try { return new JSONArray(s.substring(a, b + 1)); } catch (Exception ignored) { }
            return null;
        }
    }
    String stripFences(String s) {
        String t = s.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl > 0) t = t.substring(nl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    // ---------------------------------------------------------------- 文件
    void openJson() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_OPEN);
    }

    void saveAs() {
        card.saveNow();
        if (lastUri != null) { writeTo(lastUri); return; }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, (card.nickname().length() > 0 ? card.nickname() : "角色卡") + ".json");
        startActivityForResult(i, REQ_SAVE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_COVER) { riskCover = uri; toast("封面已选择"); return; }
        if (req == REQ_BG) { riskBg = uri; toast("背景已选择"); return; }
        if (req == REQ_AUDIO) {
            startBgm(uri);
            screens.remove("params");
            showScreen("params");
            return;
        }
        if (req == REQ_OPEN) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return;
                card.loadFrom(readAll(in));
                card.saveNow();
                lastUri = null;
                resetScreens();
                syncTitle();
                toast("已载入：" + (card.nickname().length() > 0 ? card.nickname() : "角色卡"));
            } catch (Exception e) {
                toast("打开失败：" + e.getMessage());
            }
        } else if (req == REQ_SAVE) {
            lastUri = uri;
            writeTo(uri);
        }
    }

    void writeTo(Uri uri) {
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) return;
            out.write(card.toJson().getBytes("UTF-8"));
            toast("已保存到文件");
        } catch (Exception e) {
            toast("保存失败：" + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 杂项

    /* ---------------- 液态玻璃：抓取底图 → 模糊 → 半透明回贴 ---------------- */
    void glassNav() {
        if (navBg == null || navBar == null || body == null) return;
        if (previewing) return;
        if (navBar.getWidth() == 0 || navBar.getHeight() == 0) return;
        navBg.postDelayed(() -> {
            try {
                int w = Math.max(1, navBar.getWidth() / 4);
                int h = Math.max(1, navBar.getHeight() / 4);
                Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(small);
                int[] lb = new int[2]; navBar.getLocationOnScreen(lb);
                int[] lo = new int[2]; body.getLocationOnScreen(lo);
                cv.scale(0.25f, 0.25f);
                cv.translate(-(lb[0] - lo[0]), -(lb[1] - lo[1]));
                body.draw(cv);
                Bitmap blurred = blurBitmap(small, 3);
                Bitmap big = Bitmap.createScaledBitmap(blurred, navBar.getWidth(), navBar.getHeight(), true);
                Canvas c2 = new Canvas(big);
                c2.drawColor(0xC6141416);
                BitmapDrawable bd = new BitmapDrawable(getResources(), big);
                navBg.setBackground(bd);
                navBg.setClipToOutline(true);
                navBg.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View v, Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(MainActivity.this, 22));
                    }
                });
            } catch (Throwable ignored) { }
        }, 60);
    }

    static Bitmap blurBitmap(Bitmap src, int radius) {
        if (radius <= 0) return src;
        int w = src.getWidth(), h = src.getHeight();
        int[] pix = new int[w * h];
        src.getPixels(pix, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int pass = 0; pass < 2; pass++) {
            // 横向
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int r = 0, g = 0, b = 0, a = 0, n = 0;
                    for (int dx = -radius; dx <= radius; dx++) {
                        int xx = x + dx;
                        if (xx < 0 || xx >= w) continue;
                        int c = pix[y * w + xx];
                        a += (c >>> 24) & 0xff; r += (c >> 16) & 0xff; g += (c >> 8) & 0xff; b += c & 0xff; n++;
                    }
                    tmp[y * w + x] = ((a / n) << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n);
                }
            }
            // 纵向
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int r = 0, g = 0, b = 0, a = 0, n = 0;
                    for (int dy = -radius; dy <= radius; dy++) {
                        int yy = y + dy;
                        if (yy < 0 || yy >= h) continue;
                        int c = tmp[yy * w + x];
                        a += (c >>> 24) & 0xff; r += (c >> 16) & 0xff; g += (c >> 8) & 0xff; b += c & 0xff; n++;
                    }
                    pix[y * w + x] = ((a / n) << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n);
                }
            }
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pix, 0, w, 0, 0, w, h);
        return out;
    }

    /* ---------------- 插件 / 规则包 ---------------- */
    static final String[][] PACKS = {
            {"液态玻璃卡面", "glass", "\\[玻璃\\]([\\s\\S]*?)\\[\\/玻璃\\]",
                    "<div style=\"border-radius:14px;padding:12px;margin:8px 0;background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.14);backdrop-filter:blur(10px)\">$1</div>"},
            {"玻璃行动按钮", "act", "\\[Act\\]([\\s\\S]*?)\\[(?:Act\\/|\\/Act)\\]",
                    "<div onclick=\"sendMsg('$1')\" style=\"padding:10px 13px;margin:6px 0;border-radius:12px;background:rgba(255,255,255,.08);border:1px solid rgba(255,190,150,.25);color:#ffddc9\">› $1</div>"},
            {"NPC 玻璃卡", "npc", "\\[NPC\\]([^\\n]*)\\n([\\s\\S]*?)\\[\\/NPC\\]",
                    "<div style=\"padding:11px 12px;margin:8px 0;border-radius:13px;background:rgba(20,19,25,.55);border:1px solid rgba(255,255,255,.1)\"><b style=\"color:#ffbf9b\">◆ $1</b><br>$2</div>"},
            {"中文引号高光", "quote", "“([^”]{1,200})”",
                    "<span style=\"color:#ffd0b0\">“$1”</span>"},
            {"清理：去星号 / 删六段", "clean", "\\*\\*", " "}
    };

    void showPacks() {
        String[] names = new String[PACKS.length];
        for (int i = 0; i < PACKS.length; i++) names[i] = PACKS[i][0];
        new AlertDialog.Builder(this)
                .setTitle("插件 / 规则包")
                .setItems(names, (d, which) -> {
                    applyPack(which);
                    toast("已写入：" + PACKS[which][0]);
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    void applyPack(int i) {
        try {
            JSONArray rules = card.arr("agent_regex");
            String name = PACKS[i][0];
            boolean exists = false;
            for (int k = 0; k < rules.length(); k++) {
                JSONObject r = rules.optJSONObject(k);
                if (r != null && name.equals(r.optString("name"))) { exists = true; break; }
            }
            if (!exists) {
                JSONObject r = new JSONObject();
                r.put("name", name);
                r.put("regex", PACKS[i][2]);
                r.put("content", PACKS[i][3]);
                r.put("disabled", 0);
                rules.put(r);
            }
            if ("clean".equals(PACKS[i][1])) {
                JSONObject r2 = new JSONObject();
                r2.put("name", "删六段");
                r2.put("regex", "(?:^|\\n)[ \\t]*六[、.][\\s\\S]*");
                r2.put("content", " ");
                r2.put("disabled", 0);
                boolean has = false;
                for (int k = 0; k < rules.length(); k++) {
                    JSONObject o = rules.optJSONObject(k);
                    if (o != null && "删六段".equals(o.optString("name"))) has = true;
                }
                if (!has) rules.put(r2);
            }
            String css = card.str("agent_regex_css");
            String add = "img{max-width:100%;border-radius:12px} audio{width:100%}";
            if (!css.contains("max-width:100%;border-radius:12px")) {
                card.put("agent_regex_css", css.length() > 0 ? css + "\n" + add : add);
            }
            card.schedule();
            View old = screens.get("regex");
            if (old != null) { screens.remove("regex"); }
            if ("regex".equals(tab)) showScreen("regex");
        } catch (Exception e) { toast("写入失败：" + e.getMessage()); }
    }

    /* ---------------- 世界书 → 开场白 ---------------- */
    void greetingFromBook() {
        JSONArray books = card.arr("world_books");
        if (books.length() == 0) { toast("还没有世界书，先去「世界书」建一本"); return; }
        JSONObject b = books.optJSONObject(0);
        if (b == null) return;
        String title = b.optString("title", "档案");
        StringBuilder sb = new StringBuilder();
        sb.append("[档案]\n");
        sb.append(title);
        String desc = b.optString("description", "");
        if (desc.length() > 0) sb.append("：").append(desc);
        sb.append("\n");
        JSONArray es = b.optJSONArray("entries");
        if (es != null) {
            for (int i = 0; i < Math.min(4, es.length()); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null) continue;
                String c = e.optString("content", "");
                if (c.length() > 46) c = c.substring(0, 46) + "…";
                sb.append("· ").append(e.optString("comment", "条目")).append("：").append(c).append("\n");
            }
        }
        sb.append("[/档案]\n\n");
        sb.append(desc.length() > 0 ? desc : "你推门进去的时候，屋里的人抬起头。");
        sb.append("\n\n空气里有旧木头和雨的味道。有人把杯子推到你面前，像是在等你先开口。");
        card.put("greeting", sb.toString());
        card.schedule();
        card.saveNow();
        View old = screens.get("card");
        if (old != null) screens.remove("card");
        selectTab("card", true);
        toast("已根据世界书生成开场白");
    }

    void maybeGuide() {
        if (getSharedPreferences("zy", MODE_PRIVATE).getBoolean("guided", false)) return;
        ui.postDelayed(() -> {
            try {
                LinearLayout box = Ui.col(this);
                box.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22), 0);
                ImageView av = new ImageView(this);
                av.setImageResource(R.drawable.author_avatar);
                av.setScaleType(ImageView.ScaleType.CENTER_CROP);
                av.setBackground(Ui.round(0xFF232328, 24, this));
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 92), Ui.dp(this, 92));
                alp.gravity = Gravity.CENTER_HORIZONTAL;
                box.addView(av, alp);

                TextView title = Ui.text(this, "织语 2.0 · 让普通人也能做出好卡", 15f, Ui.TEXT);
                title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                title.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.topMargin = Ui.dp(this, 14);
                box.addView(title, tlp);

                String[] lines = {
                        "① 卡面：卡名 / 开场白 / 简介（纯文本 ≤500 字）",
                        "② 设定 / 正则 / 世界书：决定 AI 怎么说话、什么触发",
                        "③ 插件里可以接 AI 写卡、规则包、源码编辑",
                        "④ 点眼睛进入预览；长按底部导航可拖动切换"
                };
                for (String line : lines) {
                    TextView t = Ui.text(this, line, 12.5f, Ui.SUB);
                    t.setPadding(0, Ui.dp(this, 9), 0, 0);
                    box.addView(t);
                }
                TextView foot = Ui.text(this, "作者 · 白清越", 11f, Ui.MUTED);
                foot.setGravity(Gravity.CENTER);
                foot.setPadding(0, Ui.dp(this, 16), 0, 0);
                box.addView(foot);

                new AlertDialog.Builder(this)
                        .setView(box)
                        .setPositiveButton("开始写卡", (d, w) -> getSharedPreferences("zy", MODE_PRIVATE).edit().putBoolean("guided", true).apply())
                        .setCancelable(false)
                        .show();
            } catch (Throwable ignored) { }
        }, 500);
    }

    void watchKeyboard() {
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect r = new android.graphics.Rect();
            root.getWindowVisibleDisplayFrame(r);
            int hidden = root.getRootView().getHeight() - r.bottom;
            boolean open = hidden > Ui.dp(this, 120);
            if (open != kbOpen) {
                kbOpen = open;
                if (navBar != null) navBar.setVisibility(open ? View.GONE : View.VISIBLE);
                if (!open) screenHost.post(this::glassNav);
            }
        });
    }

    void bindSwipeBack() {
        final float[] start = new float[2];
        screenHost.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = e.getRawX(); start[1] = e.getRawY();
                    return false;
                case MotionEvent.ACTION_UP:
                    float dx = e.getRawX() - start[0], dy = e.getRawY() - start[1];
                    if (dx > Ui.dp(this, 90) && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                        goBack();
                        return true;
                    }
                    return false;
            }
            return false;
        });
    }

    void goBack() {
        if (previewing) { togglePreview(false); return; }
        if (!navHistory.isEmpty()) {
            String prev = navHistory.pop();
            if (prev.equals(tab) && !navHistory.isEmpty()) prev = navHistory.pop();
            backNav = true;
            selectTab(prev, true);
            backNav = false;
            return;
        }
        // 没有历史：回到卡面，再按一次退出
        if (!"card".equals(tab)) { selectTab("card", true); return; }
        finish();
    }

    @Override
    public void onBackPressed() { goBack(); }

    void registerPages() {
        pages.put("card", new Page() {
            public String id() { return "card"; }
            public View build(MainActivity h) { return h.screenCard(); }
        });
        pages.put("setting", new Page() {
            public String id() { return "setting"; }
            public View build(MainActivity h) { return h.screenSetting(); }
        });
        pages.put("regex", new Page() {
            public String id() { return "regex"; }
            public View build(MainActivity h) { return h.screenRegex(); }
        });
        pages.put("books", new Page() {
            public String id() { return "books"; }
            public View build(MainActivity h) { return h.screenBooks(); }
        });
        pages.put("params", new Page() {
            public String id() { return "params"; }
            public View build(MainActivity h) { return h.screenParams(); }
        });
        pages.put("plugins", new Page() {
            public String id() { return "plugins"; }
            public View build(MainActivity h) { return h.screenPlugins(); }
        });
        pages.put("check", new Page() {
            public String id() { return "check"; }
            public View build(MainActivity h) { return h.screenCheck(); }
        });
        pages.put("ai", new Page() {
            public String id() { return "ai"; }
            public View build(MainActivity h) { return h.screenAI(); }
        });
        pages.put("json", new Page() {
            public String id() { return "json"; }
            public View build(MainActivity h) { return h.screenJson(); }
        });
    }

    final Platform platform = new Platform() {
        public void toast(String msg) { MainActivity.this.toast(msg); }
        public void click() { MainActivity.this.click(); }
        public void ding(boolean ok) { MainActivity.this.ding(ok); }
        public void vibrate(int ms) { MainActivity.this.vibrate(ms); }
        public void openUrl(String url) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
    };

    void click() {
        if (!soundOn) return;
        try {
            if (tone == null) tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 28);
            tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 30);
        } catch (Throwable ignored) { }
    }

    void ding(boolean up) {
        if (!soundOn) return;
        try {
            if (tone == null) tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 30);
            tone.startTone(up ? android.media.ToneGenerator.TONE_PROP_ACK : android.media.ToneGenerator.TONE_PROP_NACK, 60);
        } catch (Throwable ignored) { }
    }

    void startRestReminder() {
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (!reminded && System.currentTimeMillis() - sessionStart > 2L * 3600 * 1000) {
                    reminded = true;
                    toast("已经连续写卡 2 小时了，起来走两步、喝口水吧");
                    ding(false);
                }
                ui.postDelayed(this, 60_000);
            }
        }, 60_000);
    }

    void installCrashLogger() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                java.io.File f = new java.io.File(getFilesDir(), "zy_crash.log");
                java.io.FileWriter fw = new java.io.FileWriter(f, false);
                fw.write("[" + new java.util.Date() + "] " + sw.toString());
                fw.close();
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    String readCrashLog() {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "zy_crash.log");
            if (!f.exists()) return "没有崩溃日志。";
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            r.close();
            return sb.length() > 12000 ? sb.substring(0, 12000) : sb.toString();
        } catch (Exception e) { return "读取失败：" + e.getMessage(); }
    }

    void openDevPanel() {
        String log = readCrashLog();
        new AlertDialog.Builder(this)
                .setTitle("开发者选项")
                .setMessage("版本 " + VERSION + "\n崩溃日志：" + (log.startsWith("没有") ? "无" : "有") + "\n\n" + log)
                .setPositiveButton("清空日志", (d, w) -> {
                    try { new java.io.File(getFilesDir(), "zy_crash.log").delete(); } catch (Throwable ignored) { }
                    toast("已清空");
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    void pickBgm() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        startActivityForResult(i, REQ_AUDIO);
    }

    void startBgm(android.net.Uri uri) {
        try {
            if (bgm != null) { bgm.release(); bgm = null; }
            bgm = new android.media.MediaPlayer();
            bgm.setDataSource(this, uri);
            bgm.setLooping(true);
            bgm.setVolume(0.45f, 0.45f);
            bgm.prepare();
            bgm.start();
            bgmOn = true;
            bgmUri = uri;
            getSharedPreferences("zy", MODE_PRIVATE).edit()
                    .putBoolean("bgm", true).putString("bgm_uri", uri.toString()).apply();
        } catch (Throwable e) { toast("播放失败：" + e.getMessage()); }
    }

    void stopBgm() {
        try { if (bgm != null) { bgm.stop(); bgm.release(); bgm = null; } } catch (Throwable ignored) { }
        bgmOn = false;
        getSharedPreferences("zy", MODE_PRIVATE).edit().putBoolean("bgm", false).apply();
    }

    void syncTitle() {
        String n = card.nickname();
        sub.setText(n.length() > 0 ? n : "本地写卡");
    }

    TextView smallLabel(String s) {
        TextView t = Ui.text(this, s, 11.5f, Ui.MUTED);
        t.setPadding(Ui.dp(this, 2), Ui.dp(this, 10), 0, Ui.dp(this, 4));
        return t;
    }

    interface TextCb { void on(String s); }

    TextWatcher simple(TextCb cb) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { cb.on(s.toString()); }
        };
    }

    void hideKeyboard() {
        View v = getCurrentFocus();
        if (v != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            v.clearFocus();
        }
        if (navBar != null) navBar.setVisibility(View.VISIBLE);
    }

    TextView toastView;
    final Runnable hideToast = new Runnable() {
        @Override public void run() {
            if (toastView == null) return;
            toastView.animate().alpha(0f).setDuration(200).withEndAction(() -> {
                if (toastView != null) toastView.setVisibility(View.GONE);
            }).start();
        }
    };

    /** 应用内吐司：玻璃胶囊，不调用系统 Toast */
    void toast(String s) {
        if (body == null) return;
        if (toastView == null) {
            toastView = Ui.text(this, s, 12.5f, Ui.TEXT);
            toastView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            toastView.setBackground(Ui.roundStroke(0xE61C1C20, 14, 0x33FFFFFF, 1, this));
            toastView.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
            toastView.setElevation(Ui.dp(this, 10));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = Ui.dp(this, 86);
            body.addView(toastView, lp);
        }
        toastView.setText(s);
        toastView.setVisibility(View.VISIBLE);
        toastView.setAlpha(0f);
        toastView.animate().alpha(1f).setDuration(140).start();
        body.removeCallbacks(hideToast);
        body.postDelayed(hideToast, 1900);
    }
}
