package com.blth.glassdemo;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * BLTH 玻璃界面 Demo（纯 Java 原生 View，无 XML、无第三方依赖、不接任何真实业务）。
 * 演示：磨砂玻璃卡片、边缘折射描边、点按发光、纯色底 + 徐静雨图片漂浮、底部玻璃导航。
 */
public class MainActivity extends Activity {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final int BG = 0xFF0B0E15;
    private static final int TXT = 0xFFF2F5FA;
    private static final int SUB = 0xB3FFFFFF;
    private static final int DIM = 0x73FFFFFF;

    private static final int[] ACCENTS = {
            0xFF4C8DFF, 0xFF7C5CFF, 0xFF22D3EE, 0xFF10B981, 0xFFF59E0B, 0xFFF472B6};
    private static final String[] TABS = {"弹幕", "房间", "悬浮窗", "更多"};

    private int accent = ACCENTS[0];
    private FrameLayout pageHost;
    private final TextView[] tabViews = new TextView[TABS.length];
    private int tab = 0;

    private SharedPreferences sp;

    // demo 数据
    private boolean powerOn = true;
    private int perRoom = 20;
    private int rounds = 3;
    private double interval = 1.0;
    private boolean overlayOn = true;
    private boolean skipLive = true;
    private boolean oncePerDay = true;
    private boolean finalMode = false;
    private String texts = "666\n主播牛啊\n来了来了\n这波很稳\n哈哈哈";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("demo", MODE_PRIVATE);
        powerOn = sp.getBoolean("power", true);
        perRoom = sp.getInt("perRoom", 20);
        rounds = sp.getInt("rounds", 3);
        interval = sp.getFloat("interval", 1.0f);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        // 背景层（图片漂浮）—— Android 12+ 加磨砂模糊，卡片才“透得有质感”
        FloatingBg floaters = new FloatingBg(this);
        FrameLayout bgLayer = new FrameLayout(this);
        bgLayer.addView(floaters, new FrameLayout.LayoutParams(MATCH, MATCH));
        if (Build.VERSION.SDK_INT >= 31) {
            bgLayer.setRenderEffect(RenderEffect.createBlurEffect(dp(18), dp(18), Shader.TileMode.CLAMP));
        }
        root.addView(bgLayer, new FrameLayout.LayoutParams(MATCH, MATCH));

        // 压暗遮罩，保证文字可读
        View scrim = new View(this);
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x99090C14, 0x33090C14, 0x1A090C14, 0xCC090C14});
        scrim.setBackground(gd);
        root.addView(scrim, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(MATCH, MATCH));

        column.addView(buildHeader(), new LinearLayout.LayoutParams(MATCH, WRAP));

        pageHost = new FrameLayout(this);
        column.addView(pageHost, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        column.addView(buildTabBar(), new LinearLayout.LayoutParams(MATCH, WRAP));

        setContentView(root);
        showTab(0);
    }

    /* ==================== 顶部 ==================== */

    private View buildHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(18), dp(38), dp(16), dp(10));

        TextView brand = text("BLTH", 19, TXT, true);
        brand.setLetterSpacing(0.10f);
        h.addView(brand);

        TextView tag = text("GLASS", 9, 0xFFDCE8FF, false);
        tag.setLetterSpacing(0.14f);
        tag.setGravity(Gravity.CENTER);
        tag.setPadding(dp(7), dp(3), dp(7), dp(3));
        tag.setBackground(roundStroke(0x1AFFFFFF, dp(7), 0x40FFFFFF));
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        tagLp.leftMargin = dp(9);
        h.addView(tag, tagLp);

        h.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView help = text("?", 12, TXT, true);
        help.setGravity(Gravity.CENTER);
        help.setBackground(roundStroke(0x1AFFFFFF, dp(11), 0x40FFFFFF));
        help.setOnClickListener(v -> toast("纯本地演示：只改配色和动效"));
        h.addView(help, new LinearLayout.LayoutParams(dp(34), dp(34)));
        return h;
    }

    /* ==================== 底部导航 ==================== */

    private View buildTabBar() {
        GlassCard bar = new GlassCard(this);
        bar.setRadius(dp(20));
        bar.setPadding(dp(2), dp(4), dp(2), dp(4));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        barLp.leftMargin = dp(10);
        barLp.rightMargin = dp(10);
        barLp.bottomMargin = dp(10);
        bar.setLayoutParams(barLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(row, new FrameLayout.LayoutParams(MATCH, WRAP));

        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            TextView t = text(TABS[i], 12, DIM, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, dp(10));
            t.setOnClickListener(v -> showTab(idx));
            tabViews[i] = t;
            row.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        return bar;
    }

    private void showTab(int idx) {
        tab = idx;
        for (int i = 0; i < tabViews.length; i++) {
            boolean on = i == idx;
            tabViews[i].setTextColor(on ? 0xFFFFFFFF : DIM);
            tabViews[i].setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD
                    : android.graphics.Typeface.DEFAULT);
            tabViews[i].setShadowLayer(on ? dp(8) : 0, 0, 0, accent);
        }
        View page;
        if (idx == 0) page = pageDanmaku();
        else if (idx == 1) page = pageRooms();
        else if (idx == 2) page = pageOverlay();
        else page = pageMore();

        ScrollView sc = new ScrollView(this);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sc.setFillViewport(true);
        sc.addView(page, new ViewGroup.LayoutParams(MATCH, WRAP));
        pageHost.removeAllViews();
        pageHost.addView(sc, new FrameLayout.LayoutParams(MATCH, MATCH));
        sc.setAlpha(0f);
        sc.setTranslationY(dp(10));
        sc.animate().alpha(1f).translationY(0f).setDuration(240).start();
    }

    /* ==================== 页面：弹幕 ==================== */

    private View pageDanmaku() {
        LinearLayout p = page("弹幕发送");

        // 总开关
        GlassCard power = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        dot.setBackground(round(powerOn ? accent : 0x55FFFFFF, dp(5)));
        row.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, 0, 0);
        col.addView(text("弹幕模块", 15, TXT, true));
        TextView st = text(powerOn ? "运行中 · 等待 B站 进程执行" : "已关闭 · 点右侧开关启动", 11, SUB, false);
        st.setPadding(0, dp(3), 0, 0);
        col.addView(st);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        GlassSwitch sw = new GlassSwitch(this);
        sw.setChecked(powerOn);
        sw.setOnChange(on -> {
            powerOn = on;
            sp.edit().putBoolean("power", on).apply();
            dot.setBackground(round(on ? accent : 0x55FFFFFF, dp(5)));
            st.setText(on ? "运行中 · 等待 B站 进程执行" : "已关闭 · 点右侧开关启动");
        });
        row.addView(sw, new LinearLayout.LayoutParams(dp(50), dp(29)));
        power.addView(row);

        TextView hint = text("开启后由 B站 进程按下面房间 / 条数 / 间隔发送，界面只负责写配置。", 11, SUB, false);
        hint.setLineSpacing(0, 1.35f);
        hint.setPadding(0, dp(10), 0, 0);
        power.addView(hint);
        p.addView(power);

        // 节奏
        GlassCard pace = card();
        pace.addView(label("发送节奏"));
        pace.addView(stepper("每房条数", perRoom, "条", v -> perRoom = v));
        pace.addView(stepper("轮次", rounds, "轮", v -> rounds = v));
        pace.addView(stepperDecimal("条间隔", interval, "秒", v -> interval = v));
        pace.addView(note("每房总条数 = 每房条数 × 轮次。间隔太短会被 B站 限流，建议 1 秒以上。"));
        p.addView(pace);

        // 内容
        GlassCard content = card();
        content.addView(label("发送内容"));
        LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        String[] arr = texts.split("\n");
        for (int i = 0; i < arr.length; i++) {
            final int index = i;
            TextView line = text(arr[i], 12.5f, TXT, false);
            line.setPadding(dp(10), dp(9), dp(10), dp(9));
            line.setBackground(roundStroke(0x14FFFFFF, dp(10), 0x1FFFFFFF));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
            lp.bottomMargin = dp(6);
            line.setLayoutParams(lp);
            line.setOnClickListener(v -> toast(arr[index]));
            lines.addView(line);
        }
        content.addView(lines);
        content.addView(note("一行一条，按顺序循环发；点一条可预览。"));
        p.addView(content);

        // 按钮
        GlassCard btn = card(0);
        btn.setRadius(dp(16));
        btn.setPadding(0, 0, 0, 0);
        TextView b = text(powerOn ? "停止发送" : "开始发送", 15, TXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, dp(15), 0, dp(15));
        btn.addView(b, new FrameLayout.LayoutParams(MATCH, WRAP));
        b.setOnClickListener(v -> {
            powerOn = !powerOn;
            sp.edit().putBoolean("power", powerOn).apply();
            showTab(tab);
            toast(powerOn ? "已开始（演示）" : "已停止（演示）");
        });
        p.addView(btn);

        // 入口
        GlassCard entries = card();
        entries.addView(entryRow("徐静雨模式", "只发一个房，内容按秒递增"));
        entries.addView(entryRow("粉丝团房间", "扫码抓勋章、批量加入"));
        p.addView(entries);

        return p;
    }

    /* ==================== 页面：房间 ==================== */

    private View pageRooms() {
        LinearLayout p = page("房间");

        GlassCard list = card();
        list.addView(label("全量房间"));
        int[] rooms = {21669525, 31306322, 2059863, 12345678, 88990011};
        for (int i = 0; i < rooms.length; i++) {
            list.addView(listRow(list, "房间 " + rooms[i], i % 2 == 0 ? "在播" : "未开播"));
        }
        list.addView(note("一行一个房间号，逐个发完。"));
        p.addView(list);

        GlassCard fin = card();
        fin.addView(label("常驻房间"));
        fin.addView(entryRow("21669525", "每 60 秒一条，无限循环"));
        fin.addView(stepper("常驻间隔", 60, "秒", v -> { }));
        fin.addView(note("全量结束后在常驻房间循环，直到关闭总开关。"));
        p.addView(fin);

        GlassCard add = card(0);
        add.setRadius(dp(16));
        add.setPadding(0, 0, 0, 0);
        TextView t = text("添加房间", 14, TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(14), 0, dp(14));
        add.addView(t, new FrameLayout.LayoutParams(MATCH, WRAP));
        t.setOnClickListener(v -> toast("演示界面，不接真实房间列表"));
        p.addView(add);
        return p;
    }

    /* ==================== 页面：悬浮窗 ==================== */

    private View pageOverlay() {
        LinearLayout p = page("悬浮窗");

        GlassCard sw = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text("直播间显示运行面板", 12.5f, TXT, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        GlassSwitch s = new GlassSwitch(this);
        s.setChecked(overlayOn);
        s.setOnChange(on -> {
            overlayOn = on;
            toast(on ? "面板已显示（演示）" : "面板已隐藏（演示）");
        });
        row.addView(s, new LinearLayout.LayoutParams(dp(50), dp(29)));
        sw.addView(row);
        sw.addView(note("原生悬浮窗不参与这次 UI 改版，这里只做观感示意。"));
        p.addView(sw);

        FrameLayout stage = new FrameLayout(this);
        stage.setPadding(0, dp(18), 0, dp(10));

        GlassCard ov = new GlassCard(this);
        ov.setRadius(dp(20));
        ov.setPadding(dp(14), dp(13), dp(14), dp(13));
        LinearLayout.LayoutParams ovLp = new LinearLayout.LayoutParams(dp(262), WRAP);
        ovLp.gravity = Gravity.CENTER_HORIZONTAL;
        ov.setLayoutParams(ovLp);

        LinearLayout hd = new LinearLayout(this);
        hd.setOrientation(LinearLayout.HORIZONTAL);
        hd.addView(text("房间 21669525", 11.5f, SUB, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        hd.addView(text("－  ×", 11.5f, SUB, false));
        ov.addView(hd);

        TextView num = text("--", 30, TXT, true);
        num.setShadowLayer(dp(10), 0, 0, 0xFFBFD4FF);
        ov.addView(num);
        TextView oss = text("等待 B站 进程回报", 10.5f, 0xFF9BF7FF, false);
        oss.setPadding(0, 0, 0, dp(9));
        ov.addView(oss);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        for (String name : new String[]{"暂停", "停止"}) {
            TextView b = text(name, 11, TXT, false);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(8), 0, dp(8));
            b.setBackground(roundStroke(0x1AFFFFFF, dp(10), 0x40FFFFFF));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
            lp.rightMargin = dp(6);
            btns.addView(b, lp);
        }
        ov.addView(btns);

        stage.addView(ov);
        ov.animate().translationY(-dp(7)).setDuration(2600).setStartDelay(0)
                .withEndAction(() -> ov.animate().translationY(0).setDuration(2600)
                        .withEndAction(null).start()).start();

        p.addView(stage);
        p.addView(note("真实悬浮窗：状态 / 房间 / 进度 / 正在发送的弹幕，按住标题可拖动。"));
        return p;
    }

    /* ==================== 页面：更多 ==================== */

    private View pageMore() {
        LinearLayout p = page("更多");

        GlassCard be = card();
        be.addView(switchRow("跳过未开播房间", skipLive, v -> skipLive = v));
        be.addView(switchRow("当天发过的不再发", oncePerDay, v -> oncePerDay = v));
        be.addView(switchRow("发送完转常驻", finalMode, v -> finalMode = v));
        p.addView(be);

        GlassCard colorCard = card();
        colorCard.addView(label("强调色"));
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        for (int c : ACCENTS) {
            View chip = new View(this);
            chip.setBackground(roundStroke(c, dp(18), c == accent ? 0xFFFFFFFF : 0x33FFFFFF));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
            lp.rightMargin = dp(12);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                accent = c;
                showTab(tab);
                toast("强调色已切换（演示）");
            });
            dots.addView(chip);
        }
        colorCard.addView(dots);
        colorCard.addView(note("B站 进程那边读同一个字段，改完下次启动生效。"));
        p.addView(colorCard);

        GlassCard about = card();
        about.addView(kv("版本", "Demo 1.0.0"));
        about.addView(kv("包名", getPackageName()));
        about.addView(kv("界面", "原生 Java · 自绘玻璃"));
        p.addView(about);

        GlassCard clr = card(0);
        clr.setRadius(dp(16));
        clr.setPadding(0, 0, 0, 0);
        TextView t = text("清空发送进度", 13, 0xFFE9F1FF, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(13), 0, dp(13));
        clr.addView(t, new FrameLayout.LayoutParams(MATCH, WRAP));
        t.setOnClickListener(v -> toast("已通知 B站 进程清空进度（演示）"));
        p.addView(clr);
        return p;
    }

    /* ==================== 通用块 ==================== */

    private LinearLayout page(String title) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(14), dp(4), dp(14), dp(16));
        p.addView(text(title, 22, TXT, true));
        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(12)));
        p.addView(gap);
        return p;
    }

    private GlassCard card() { return card(dp(22)); }

    private GlassCard card(int radius) {
        GlassCard c = new GlassCard(this);
        c.setRadius(radius == 0 ? dp(22) : radius);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView label(String s) {
        TextView t = text(s, 12, 0xFFFFFFFF, true);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(8));
        t.setShadowLayer(dp(6), 0, 0, Color.BLACK);
        return t;
    }

    private TextView note(String s) {
        TextView t = text(s, 11, SUB, false);
        t.setLineSpacing(0, 1.4f);
        t.setPadding(0, dp(8), 0, 0);
        return t;
    }

    private View stepper(String name, int value, String unit, IntSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        row.addView(text(name, 12.5f, 0xE6FFFFFF, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));

        final int[] cur = {value};
        TextView minus = squareBtn("−");
        TextView val = text(String.valueOf(value), 12.5f, TXT, true);
        val.setGravity(Gravity.CENTER);
        val.setPadding(dp(10), dp(8), dp(10), dp(8));
        val.setBackground(roundStroke(0x14FFFFFF, dp(10), 0x26FFFFFF));
        TextView plus = squareBtn("+");

        row.addView(minus, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        vlp.leftMargin = dp(7);
        vlp.rightMargin = dp(7);
        row.addView(val, vlp);
        row.addView(plus, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView u = text(unit, 11, DIM, false);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(WRAP, WRAP);
        ulp.leftMargin = dp(6);
        row.addView(u, ulp);

        minus.setOnClickListener(v -> {
            cur[0] = Math.max(1, cur[0] - 1);
            val.setText(String.valueOf(cur[0]));
            setter.set(cur[0]);
        });
        plus.setOnClickListener(v -> {
            cur[0] = cur[0] + 1;
            val.setText(String.valueOf(cur[0]));
            setter.set(cur[0]);
        });
        return row;
    }

    private View stepperDecimal(String name, double value, String unit, DoubleSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        row.addView(text(name, 12.5f, 0xE6FFFFFF, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));

        final double[] cur = {value};
        TextView minus = squareBtn("−");
        TextView val = text(String.format("%.1f", value), 12.5f, TXT, true);
        val.setGravity(Gravity.CENTER);
        val.setPadding(dp(10), dp(8), dp(10), dp(8));
        val.setBackground(roundStroke(0x14FFFFFF, dp(10), 0x26FFFFFF));
        TextView plus = squareBtn("+");
        row.addView(minus, new LinearLayout.LayoutParams(dp(30), dp(30)));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        vlp.leftMargin = dp(7);
        vlp.rightMargin = dp(7);
        row.addView(val, vlp);
        row.addView(plus, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView u = text(unit, 11, DIM, false);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(WRAP, WRAP);
        ulp.leftMargin = dp(6);
        row.addView(u, ulp);

        minus.setOnClickListener(v -> {
            cur[0] = Math.max(0.2, Math.round((cur[0] - 0.1) * 10) / 10.0);
            val.setText(String.format("%.1f", cur[0]));
            setter.set(cur[0]);
        });
        plus.setOnClickListener(v -> {
            cur[0] = Math.round((cur[0] + 0.1) * 10) / 10.0;
            val.setText(String.format("%.1f", cur[0]));
            setter.set(cur[0]);
        });
        return row;
    }

    private View entryRow(String name, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(name, 12.5f, 0xF2FFFFFF, false));
        TextView s = text(sub, 11, SUB, false);
        s.setPadding(0, dp(2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView btn = text("打 开", 11.5f, TXT, false);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(14), dp(8), dp(14), dp(8));
        btn.setBackground(roundStroke(0x1AFFFFFF, dp(11), 0x50FFFFFF));
        btn.setOnClickListener(v -> toast(name + "（演示）"));
        row.addView(btn);
        return row;
    }

    private View listRow(LinearLayout parent, String title, String status) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        View dot = new View(this);
        dot.setBackground(round("在播".equals(status) ? 0xFF22D3EE : 0x66FFFFFF, dp(4)));
        row.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        TextView t = text(title, 12.5f, 0xF2FFFFFF, false);
        t.setPadding(dp(10), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        row.addView(text(status, 11, "在播".equals(status) ? 0xFF9BF7FF : DIM, false));
        return row;
    }

    private View switchRow(String name, boolean on, BoolSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        row.addView(text(name, 12.5f, 0xE6FFFFFF, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        GlassSwitch sw = new GlassSwitch(this);
        sw.setChecked(on);
        sw.setOnChange(v -> setter.set(v));
        row.addView(sw, new LinearLayout.LayoutParams(dp(50), dp(29)));
        return row;
    }

    private View kv(String k, String v) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(9), 0, dp(9));
        row.addView(text(k, 12.5f, SUB, false));
        row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(text(v, 12.5f, TXT, true));
        return row;
    }

    /* ==================== 小工具 ==================== */

    private TextView squareBtn(String s) {
        TextView t = text(s, 15, TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(roundStroke(0x1AFFFFFF, dp(9), 0x40FFFFFF));
        return t;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private android.graphics.drawable.GradientDrawable round(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private android.graphics.drawable.GradientDrawable roundStroke(int color, int radius, int stroke) {
        android.graphics.drawable.GradientDrawable d = round(color, radius);
        d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    interface IntSetter { void set(int v); }
    interface DoubleSetter { void set(double v); }
    interface BoolSetter { void set(boolean v); }

    /* ==================== 玻璃卡片 ==================== */

    static class GlassCard extends FrameLayout {
        private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
        private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint spec = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float radius = 40f;
        private float glowAlpha = 0f;
        private float pressScale = 1f;

        GlassCard(Context c) {
            super(c);
            setWillNotDraw(false);
            setClickable(true);
            fill.setStyle(Paint.Style.FILL);
            spec.setStyle(Paint.Style.FILL);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1f, c.getResources().getDisplayMetrics().density));
            rim.setColor(0x3DFFFFFF);
            rim2.setStyle(Paint.Style.STROKE);
            rim2.setStrokeWidth(Math.max(1f, c.getResources().getDisplayMetrics().density * 1.6f));
            rim2.setColor(0x26A8D0FF);
        }

        void setRadius(float r) {
            radius = r;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            rect.set(0, 0, getWidth(), getHeight());

            // 半透明玻璃底
            fill.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                    new int[]{0x2EFFFFFF, 0x14FFFFFF, 0x1FFFFFFF}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, radius, radius, fill);

            // 顶部斜向高光
            spec.setShader(new LinearGradient(0, 0, getWidth() * 0.85f, getHeight() * 0.6f,
                    new int[]{0x59FFFFFF, 0x1AFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            canvas.save();
            canvas.clipRect(0, 0, getWidth(), getHeight() * 0.55f);
            canvas.drawRoundRect(rect, radius, radius, spec);
            canvas.restore();

            // 点按发光
            if (glowAlpha > 0.01f) {
                glow.setStyle(Paint.Style.FILL);
                glow.setShader(new LinearGradient(0, 0, 0, getHeight(),
                        new int[]{(int) (glowAlpha * 90) << 24 | 0x4C8DFF,
                                (int) (glowAlpha * 40) << 24 | 0x7C5CFF}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, radius, radius, glow);
            }

            // 边缘（冷暖双环，模拟折射色散）
            canvas.drawRoundRect(rect, radius, radius, rim);
            RectF inset = new RectF(rect);
            inset.inset(2.2f, 2.2f);
            canvas.drawRoundRect(inset, Math.max(1f, radius - 2.2f), Math.max(1f, radius - 2.2f), rim2);

            // 顶部内高光
            Paint top = new Paint(Paint.ANTI_ALIAS_FLAG);
            top.setStyle(Paint.Style.STROKE);
            top.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density * 1.2f));
            top.setColor(0xAAFFFFFF);
            RectF topRect = new RectF(rect);
            topRect.inset(1.5f, 1.5f);
            canvas.save();
            canvas.clipRect(0, 0, getWidth(), getHeight() * 0.28f);
            canvas.drawRoundRect(topRect, Math.max(1f, radius - 1.5f), Math.max(1f, radius - 1.5f), top);
            canvas.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ValueAnimator va = ValueAnimator.ofFloat(glowAlpha, 0.75f);
                    va.setDuration(160);
                    va.addUpdateListener(a -> {
                        glowAlpha = (Float) a.getAnimatedValue();
                        invalidate();
                    });
                    va.start();
                    animate().scaleX(0.975f).scaleY(0.975f).setDuration(120).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    ValueAnimator vb = ValueAnimator.ofFloat(glowAlpha, 0f);
                    vb.setDuration(280);
                    vb.addUpdateListener(a -> {
                        glowAlpha = (Float) a.getAnimatedValue();
                        invalidate();
                    });
                    vb.start();
                    animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
            }
            return super.onTouchEvent(e);
        }
    }

    /* ==================== 玻璃开关 ==================== */

    static class GlassSwitch extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean checked;
        private float progress;
        private OnChange onChange;

        GlassSwitch(Context c) {
            super(c);
            track.setStyle(Paint.Style.FILL);
            knob.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Math.max(1f, c.getResources().getDisplayMetrics().density));
            ring.setColor(0x45FFFFFF);
            setClickable(true);
        }

        void setChecked(boolean v) {
            checked = v;
            progress = v ? 1f : 0f;
            invalidate();
        }

        void setOnChange(OnChange l) { onChange = l; }

        @Override
        protected void onDraw(Canvas canvas) {
            float h = getHeight(), w = getWidth(), r = h / 2f;
            rect.set(0, 0, w, h);
            int c1 = lerpColor(0x1AFFFFFF, 0xFF4C8DFF, progress);
            int c2 = lerpColor(0x1AFFFFFF, 0xFF7C5CFF, progress);
            track.setShader(new LinearGradient(0, 0, w, 0, c1, c2, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, r, r, track);
            canvas.drawRoundRect(rect, r, r, ring);

            float kd = h - 4f * 2f;
            float left = 4f + progress * (w - kd - 8f);
            knob.setShader(new LinearGradient(left, 4f, left, 4f + kd,
                    0xFFFFFFFF, 0xCCFFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(left + kd / 2f, h / 2f, kd / 2f, knob);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                checked = !checked;
                ValueAnimator va = ValueAnimator.ofFloat(progress, checked ? 1f : 0f);
                va.setDuration(220);
                va.addUpdateListener(a -> {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                });
                va.start();
                if (onChange != null) onChange.on(checked);
                performClick();
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }

        private int lerpColor(int a, int b, float t) {
            int aa = (int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t);
            int rr = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t);
            int gg = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t);
            int bb = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
            return Color.argb(aa, rr, gg, bb);
        }

        interface OnChange { void on(boolean checked); }
    }
}
