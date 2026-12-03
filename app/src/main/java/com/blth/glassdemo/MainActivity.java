package com.blth.glassdemo;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 液态玻璃风格界面示例（纯 Java，无 XML 布局，无第三方依赖）。
 *
 * 效果构成：
 * 1. 背景是几团缓慢漂移的彩色光晕，玻璃材质透过它们才有“折射”的色彩感；
 * 2. 卡片和底栏是半透明渐变填充 + 顶部高光描边，模拟玻璃边缘的反光；
 * 3. 底部是悬浮的胶囊导航，选中项的高亮块带弹性滑动；
 * 4. Android 12+ 上窗口背后会做背景模糊（FLAG_BLUR_BEHIND）。
 *
 * 局限：普通 View 无法做到真正的逐像素折射，这里用“半透明 + 高光 + 彩色光晕”近似。
 *
 * AndroidManifest.xml 里只需声明一个带 LAUNCHER 的 MainActivity。
 */
public class MainActivity extends Activity {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final int[] ACCENTS = {
            0xFF8B9CFF, 0xFF60A5FA, 0xFF2DD4BF, 0xFF4ADE80, 0xFFFBBF24, 0xFFF472B6};
    private static final String[] TAB_NAMES = {"首页", "统计", "设置"};
    private static final String[] WEEK_DAYS = {"一", "二", "三", "四", "五", "六", "日"};

    private int accent = ACCENTS[0];
    private final int bgColor = 0xFF070A14;
    private final int textPrimary = 0xFFFFFFFF;
    private final int textSecondary = 0xB3FFFFFF;

    private int screenW;
    private int tabSlot;
    private FrameLayout pageHost;
    private View tabIndicator;
    private final TextView[] tabViews = new TextView[TAB_NAMES.length];
    private int currentTab = 0;
    private int cacheLimit = 40;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screenW = getResources().getDisplayMetrics().widthPixels;
        getWindow().setStatusBarColor(bgColor);
        applyWindowBlur();

        FrameLayout root = new FrameLayout(this);
        root.addView(new BlobBackground(this), new FrameLayout.LayoutParams(MATCH, MATCH));

        pageHost = new FrameLayout(this);
        root.addView(pageHost, new FrameLayout.LayoutParams(MATCH, MATCH));

        root.addView(buildTabBar(), new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));

        setContentView(root);
        showTab(0);
    }

    /** Android 12+：窗口背后模糊，让底下的内容呈现毛玻璃感 */
    private void applyWindowBlur() {
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius(dp(24));
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) {
        }
    }

    /* ==================== 背景：漂移的彩色光晕 ==================== */

    private class BlobBackground extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase = 0f;

        BlobBackground(Context ctx) {
            super(ctx);
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(14000);
            va.setRepeatCount(ValueAnimator.INFINITE);
            va.setInterpolator(new LinearInterpolator());
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator a) {
                    phase = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            va.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawColor(bgColor);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;

            int[] colors = {accent, 0xFF22D3EE, 0xFFF472B6, 0xFF818CF8};
            float[][] anchors = {{0.20f, 0.22f}, {0.88f, 0.34f}, {0.28f, 0.78f}, {0.92f, 0.92f}};
            float radius = Math.max(w, h) * 0.55f;

            for (int i = 0; i < colors.length; i++) {
                double t = phase * 2 * Math.PI + i * 1.7;
                float cx = w * anchors[i][0] + (float) Math.cos(t) * w * 0.08f;
                float cy = h * anchors[i][1] + (float) Math.sin(t) * h * 0.06f;
                paint.setShader(new RadialGradient(cx, cy, radius,
                        withAlpha(colors[i], 0xB0), withAlpha(colors[i], 0x00),
                        Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, radius, paint);
            }
            paint.setShader(null);
        }
    }

    /* ==================== 悬浮胶囊底栏 ==================== */

    private View buildTabBar() {
        int margin = dp(16);
        int pad = dp(6);
        int barH = dp(64);
        tabSlot = (screenW - 2 * margin - 2 * pad) / TAB_NAMES.length;

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(margin, 0, margin, dp(20));

        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(glass(0x33FFFFFF, 0x12FFFFFF, barH / 2));
        wrapper.addView(bar, new FrameLayout.LayoutParams(MATCH, barH));

        // 选中项的高亮胶囊，会弹性滑动到当前标签下面
        tabIndicator = new View(this);
        tabIndicator.setBackground(glass(0x55FFFFFF, 0x22FFFFFF, (barH - 2 * pad) / 2));
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(tabSlot, barH - 2 * pad);
        ilp.leftMargin = pad;
        ilp.topMargin = pad;
        bar.addView(tabIndicator, ilp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(pad, 0, pad, 0);
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int idx = i;
            TextView t = text(TAB_NAMES[i], 14, 0x99FFFFFF, false);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTab(idx);
                }
            });
            tabViews[i] = t;
            row.addView(t, new LinearLayout.LayoutParams(0, MATCH, 1f));
        }
        bar.addView(row, new FrameLayout.LayoutParams(MATCH, MATCH));
        return wrapper;
    }

    private void showTab(int idx) {
        currentTab = idx;
        for (int i = 0; i < tabViews.length; i++) {
            boolean on = i == idx;
            tabViews[i].setTextColor(on ? textPrimary : 0x99FFFFFF);
            tabViews[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        tabIndicator.animate().translationX(idx * tabSlot)
                .setDuration(460)
                .setInterpolator(new OvershootInterpolator(0.9f))
                .start();

        View page;
        if (idx == 0) {
            page = pageHome();
        } else if (idx == 1) {
            page = pageStats();
        } else {
            page = pageSettings();
        }

        ScrollView sc = new ScrollView(this);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sc.setClipToPadding(false);
        sc.setPadding(0, 0, 0, dp(100)); // 给悬浮底栏让出空间
        sc.addView(page, new ViewGroup.LayoutParams(MATCH, WRAP));

        pageHost.removeAllViews();
        pageHost.addView(sc, new FrameLayout.LayoutParams(MATCH, MATCH));
        sc.setAlpha(0f);
        sc.setTranslationY(dp(14));
        sc.animate().alpha(1f).translationY(0f).setDuration(320)
                .setInterpolator(new OvershootInterpolator(0.6f)).start();
    }

    /* ==================== 页面：首页 ==================== */

    private View pageHome() {
        LinearLayout p = page("你好，访客", "液态玻璃风格示例");

        LinearLayout hero = card();
        hero.addView(text("本周完成", 13, textSecondary, false));
        hero.addView(text("128", 48, textPrimary, true));
        hero.addView(text("比上周多 12%", 13, accent, true));
        p.addView(hero);

        LinearLayout list = card();
        list.addView(text("最近活动", 15, textPrimary, true));
        String[][] items = {
                {"整理项目文档", "10 分钟前"},
                {"完成周报草稿", "1 小时前"},
                {"回复团队消息", "昨天"},
                {"备份本地数据", "周一"}
        };
        for (int i = 0; i < items.length; i++) {
            list.addView(listRow(items[i][0], items[i][1], ACCENTS[i % ACCENTS.length]));
        }
        p.addView(list);
        return p;
    }

    private View listRow(String title, String sub, int dotColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        View dot = new View(this);
        dot.setBackground(round(dotColor, dp(4)));
        row.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, 0, 0);
        col.addView(text(title, 15, textPrimary, false));
        col.addView(text(sub, 12, textSecondary, false));
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return row;
    }

    /* ==================== 页面：统计 ==================== */

    private View pageStats() {
        LinearLayout p = page("统计", "最近 7 天的数据");

        LinearLayout tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout t1 = statTile("平均用时", "42 分钟");
        LinearLayout t2 = statTile("完成率", "86%");
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, WRAP, 1f);
        l1.rightMargin = dp(6);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, WRAP, 1f);
        l2.leftMargin = dp(6);
        tiles.addView(t1, l1);
        tiles.addView(t2, l2);
        p.addView(tiles);

        LinearLayout chart = card();
        chart.addView(text("每日完成数", 15, textPrimary, true));
        BarChartView bars = new BarChartView(this);
        bars.setValues(new int[]{12, 18, 9, 24, 20, 31, 22});
        chart.addView(bars, new LinearLayout.LayoutParams(MATCH, dp(180)));
        p.addView(chart);
        return p;
    }

    private LinearLayout statTile(String label, String value) {
        LinearLayout t = card();
        t.addView(text(label, 12, textSecondary, false));
        t.addView(text(value, 22, textPrimary, true));
        return t;
    }

    /** 自绘柱状图：柱子是半透明玻璃，最后一根用主题色高亮 */
    private class BarChartView extends View {
        private int[] values = new int[0];
        private float progress = 0f;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        BarChartView(Context ctx) {
            super(ctx);
            textPaint.setColor(textSecondary);
            textPaint.setTextSize(sp(11));
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        void setValues(int[] v) {
            values = v;
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(800);
            va.setInterpolator(new OvershootInterpolator(0.8f));
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator a) {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            va.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int n = values.length;
            if (n == 0) return;

            int max = 1;
            for (int v : values) max = Math.max(max, v);

            float labelH = dp(22);
            float areaH = getHeight() - labelH;
            float slot = getWidth() / (float) n;
            float barW = slot * 0.5f;

            for (int i = 0; i < n; i++) {
                float h = areaH * (values[i] / (float) max) * progress;
                float cx = slot * i + slot / 2f;
                rect.set(cx - barW / 2f, areaH - h, cx + barW / 2f, areaH);
                barPaint.setColor(i == n - 1 ? accent : 0x55FFFFFF);
                c.drawRoundRect(rect, dp(8), dp(8), barPaint);
                c.drawText(WEEK_DAYS[i % WEEK_DAYS.length], cx, getHeight() - dp(6), textPaint);
            }
        }
    }

    /* ==================== 页面：设置 ==================== */

    private View pageSettings() {
        LinearLayout p = page("设置", "外观、通知与数据");

        // 个人资料
        LinearLayout profile = card();
        LinearLayout pr = new LinearLayout(this);
        pr.setOrientation(LinearLayout.HORIZONTAL);
        pr.setGravity(Gravity.CENTER_VERTICAL);

        TextView avatar = text("访", 18, textPrimary, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(glass(withAlpha(accent, 0xE0), withAlpha(accent, 0x90), dp(22)));
        pr.addView(avatar, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, 0, 0);
        info.addView(text("访客用户", 15, textPrimary, true));
        info.addView(text("点击编辑资料", 12, textSecondary, false));
        pr.addView(info, new LinearLayout.LayoutParams(0, WRAP, 1f));

        pr.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("编辑资料（示例）");
            }
        });
        profile.addView(pr);
        p.addView(profile);

        // 通知开关
        LinearLayout notice = card();
        notice.addView(text("通知", 15, textPrimary, true));
        notice.addView(switchRow("接收推送通知", true));
        notice.addView(switchRow("声音提醒", false));
        notice.addView(switchRow("每周摘要邮件", true));
        p.addView(notice);

        // 主题色
        LinearLayout look = card();
        look.addView(text("主题色", 15, textPrimary, true));
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(10), 0, 0);
        for (int c : ACCENTS) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
            lp.rightMargin = dp(12);
            chips.addView(colorChip(c), lp);
        }
        look.addView(chips);
        p.addView(look);

        // 数据：滑块
        LinearLayout data = card();
        data.addView(text("数据", 15, textPrimary, true));
        final TextView cacheVal = text("缓存上限：" + cacheLimit + " MB", 13, textSecondary, false);
        data.addView(cacheVal);
        SeekBar seek = new SeekBar(this);
        seek.setMax(200);
        seek.setProgress(cacheLimit);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                cacheLimit = progress;
                cacheVal.setText("缓存上限：" + progress + " MB");
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        data.addView(seek);
        data.addView(accentButton("清理缓存", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("已清理（示例）");
            }
        }));
        p.addView(data);

        // 悬浮窗：两份照抄的参考实现
        LinearLayout floats = card();
        floats.addView(text("悬浮窗", 15, textPrimary, true));
        floats.addView(overlayRow("运行日志面板", "可拖动 / 吸附边缘 / 折成小白条", FloatingLogService.class));
        floats.addView(overlayRow("专注计时面板", "可拖动 / 可折叠 / 计时圆环", FloatingPanelService.class));
        p.addView(floats);

        TextView version = text("版本 1.1.0 · 悬浮窗照抄参考实现", 12, textSecondary, false);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(16), 0, 0);
        p.addView(version);
        return p;
    }

    private View overlayRow(String name, String sub, final Class<?> svc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(name, 14, textPrimary, false));
        col.addView(text(sub, 11, textSecondary, false));
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView btn = text("打 开", 12, textPrimary, true);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(14), dp(9), dp(14), dp(9));
        btn.setBackground(glass(0x33FFFFFF, 0x12FFFFFF, dp(16)));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startFloat(svc);
            }
        });
        row.addView(btn);
        return row;
    }

    /** 先要悬浮窗权限，再起前台服务 */
    private void startFloat(Class<?> svc) {
        if (!Settings.canDrawOverlays(this)) {
            toast("请先给「显示在其他应用上层」权限，授权后回来再点一次");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            Intent i = new Intent(this, svc);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            toast("已启动，可在系统通知栏关掉");
        } catch (Throwable e) {
            toast("启动失败：" + e);
        }
    }

    private View colorChip(final int color) {
        View chip = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(3), color == accent ? 0xFFFFFFFF : 0x44FFFFFF);
        chip.setBackground(d);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                accent = color;
                showTab(currentTab);
            }
        });
        return chip;
    }

    private View switchRow(final String label, boolean on) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        row.addView(text(label, 14, textPrimary, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean isChecked) {
                toast(label + (isChecked ? "：已开启" : "：已关闭"));
            }
        });
        row.addView(sw);
        return row;
    }

    /* ==================== 通用控件 ==================== */

    private LinearLayout page(String title, String subtitle) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(16), dp(24), dp(16), dp(16));
        p.addView(text(title, 30, textPrimary, true));
        TextView sub = text(subtitle, 13, textSecondary, false);
        sub.setPadding(0, dp(4), 0, dp(18));
        p.addView(sub);
        return p;
    }

    /** 玻璃卡片：半透明填充 + 顶亮底暗的渐变 + 白色高光描边 */
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(18), dp(18), dp(18));
        c.setBackground(glass(0x40FFFFFF, 0x10FFFFFF, dp(28)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView accentButton(String label, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(textPrimary);
        b.setGravity(Gravity.CENTER);
        GradientDrawable d = glass(withAlpha(accent, 0xE6), withAlpha(accent, 0xB0), dp(22));
        d.setStroke(dp(1), 0x66FFFFFF);
        b.setBackground(d);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(48));
        lp.topMargin = dp(14);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable glass(int top, int bottom, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(radius);
        d.setStroke(dp(1), 0x55FFFFFF);
        return d;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                getResources().getDisplayMetrics());
    }
}
