package com.blth.glassdemo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 通用悬浮日志窗：
 * 1. 中间是可滚动的实时日志，新内容自动滚到底（用户上翻查看时不打断）；
 * 2. 上方有功能按钮：开关（总开关）、运行/停止、清空；
 * 3. 标题栏可拖动，松手靠近左右边缘会吸附；
 * 4. “⇥” 把面板停靠到屏幕边缘，变成一条小白条，点白条再展开。
 *
 * 外部写日志（任何线程都可以）：
 *   FloatingLogService.log("INFO", "这是一条日志");
 *
 * 清单文件需要：
 *   <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
 *   <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
 *   <service android:name=".FloatingLogService" android:exported="false" />
 */
public class FloatingLogService extends Service {

    private static final String CHANNEL_ID = "floating_log";
    private static final int NOTIF_ID = 2001;
    private static final int MAX_LINES = 300;
    private static final int PANEL_W = 280;
    private static final int TAB_W = 16;
    private static final int TAB_H = 84;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SOFT = 0xB3FFFFFF;
    private static final int ACCENT = 0xFF8B9CFF;

    /* ---------- 对外日志入口 ---------- */

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static FloatingLogService sInstance;
    /** 服务未启动时先缓存，启动后补上。只在主线程读写 */
    private static final List<String[]> sPending = new ArrayList<String[]>();

    public static void log(final String level, final String msg) {
        final String time = now();
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (sInstance != null) {
                    sInstance.appendLine(time, level, msg);
                } else {
                    sPending.add(new String[]{time, level, msg});
                    while (sPending.size() > MAX_LINES) sPending.remove(0);
                }
            }
        });
    }

    private static String now() {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
    }

    /* ---------- 状态 ---------- */

    private WindowManager wm;
    private WindowManager.LayoutParams panelLp, tabLp;
    private LinearLayout panel, body, logBox;
    private ScrollView logScroll;
    private TextView statusText, btnFold, btnPower, btnRun;
    private View statusDot;
    private TextView tab;

    private boolean enabled = false;
    private boolean running = false;
    private boolean folded = false;
    private boolean docked = false;
    private boolean dockRight = true;
    private int seq = 0;

    /** 模拟数据源：运行中每 1.5 秒追加一条，替换成你的真实事件即可 */
    private final Runnable demo = new Runnable() {
        @Override
        public void run() {
            if (!running || !enabled) return;
            seq++;
            String[] levels = {"INFO", "INFO", "OK", "INFO", "WARN"};
            String lvl = levels[seq % levels.length];
            appendLine(now(), lvl, "模拟任务 #" + seq + ("WARN".equals(lvl) ? " 耗时偏长" : " 完成"));
            MAIN.postDelayed(this, 1500);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        sInstance = this;
        startForegroundCompat();

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        buildPanel();
        buildTab();

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        panelLp = newLp(type, dp(PANEL_W), WindowManager.LayoutParams.WRAP_CONTENT);
        panelLp.x = dp(12);
        panelLp.y = dp(120);

        tabLp = newLp(type, dp(TAB_W), dp(TAB_H));

        wm.addView(panel, panelLp);
        wm.addView(tab, tabLp);
        tab.setVisibility(View.GONE);

        for (String[] p : sPending) appendLine(p[0], p[1], p[2]);
        sPending.clear();
        appendLine(now(), "INFO", "悬浮日志已启动");
        refreshUi();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        sInstance = null;
        MAIN.removeCallbacksAndMessages(null);
        try {
            if (wm != null && panel != null) wm.removeView(panel);
            if (wm != null && tab != null) wm.removeView(tab);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private WindowManager.LayoutParams newLp(int type, int w, int h) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                w, h, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, // 不抢焦点
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        return lp;
    }

    /* ---------- 面板 ---------- */

    private void buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(10), dp(10), dp(10));
        panel.setBackground(glass(0xE6182030, 0xD90E1420, dp(20)));

        // 标题栏：拖动 + 状态 + 收起/停靠/关闭
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOnTouchListener(dragListener);

        statusDot = new View(this);
        header.addView(statusDot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(8), 0, 0, 0);
        titles.addView(text("运行日志", 14, WHITE, true));
        statusText = text("", 11, SOFT, false);
        titles.addView(statusText);
        header.addView(titles, new LinearLayout.LayoutParams(0, WRAP, 1f));

        btnFold = iconButton("–");
        btnFold.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleFold();
            }
        });
        header.addView(btnFold);

        TextView btnDock = iconButton("⇥");
        btnDock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dockToEdge();
            }
        });
        header.addView(btnDock);

        TextView btnClose = iconButton("✕");
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopSelf();
            }
        });
        header.addView(btnClose);
        panel.addView(header);

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(10), 0, 0);

        // 功能按钮行
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        btnPower = pill("开关");
        btnPower.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePower();
            }
        });
        btns.addView(btnPower, buttonLp());

        btnRun = pill("运行");
        btnRun.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleRun();
            }
        });
        btns.addView(btnRun, buttonLp());

        TextView btnClear = pill("清空");
        btnClear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearLog();
            }
        });
        LinearLayout.LayoutParams clp = buttonLp();
        clp.rightMargin = 0;
        btns.addView(btnClear, clp);
        body.addView(btns);

        // 日志区：可滚动
        logBox = new LinearLayout(this);
        logBox.setOrientation(LinearLayout.VERTICAL);
        logBox.setPadding(dp(8), dp(6), dp(8), dp(6));

        logScroll = new ScrollView(this);
        logScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        logScroll.setBackground(glass(0x66000000, 0x66000000, dp(12)));
        logScroll.addView(logBox);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, dp(220));
        slp.topMargin = dp(10);
        body.addView(logScroll, slp);

        panel.addView(body);
    }

    private void toggleFold() {
        folded = !folded;
        body.setVisibility(folded ? View.GONE : View.VISIBLE);
        btnFold.setText(folded ? "+" : "–");
        wm.updateViewLayout(panel, panelLp);
    }

    /** 拖动标题栏；松手时靠近左右边缘就吸附过去 */
    private final View.OnTouchListener dragListener = new View.OnTouchListener() {
        private int startX, startY;
        private float touchX, touchY;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startX = panelLp.x;
                    startY = panelLp.y;
                    touchX = e.getRawX();
                    touchY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    panelLp.x = startX + (int) (e.getRawX() - touchX);
                    panelLp.y = startY + (int) (e.getRawY() - touchY);
                    wm.updateViewLayout(panel, panelLp);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    snapToEdgeIfNear();
                    return true;
                default:
                    return false;
            }
        }
    };

    private void snapToEdgeIfNear() {
        int sw = screenWidth();
        if (panelLp.x < dp(24)) {
            panelLp.x = 0;
        } else if (panelLp.x + panelLp.width > sw - dp(24)) {
            panelLp.x = sw - panelLp.width;
        }
        wm.updateViewLayout(panel, panelLp);
    }

    /* ---------- 停靠成小白条 ---------- */

    private void buildTab() {
        tab = new TextView(this);
        tab.setGravity(Gravity.CENTER);
        tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tab.setTextColor(WHITE);
        tab.setTypeface(Typeface.DEFAULT_BOLD);
        tab.setBackground(glass(0xE6182030, 0xD90E1420, dp(8)));

        tab.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private int startY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        startY = tabLp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dy = e.getRawY() - downY;
                        if (Math.abs(dy) > dp(6)) moved = true;
                        if (moved) {
                            tabLp.y = startY + (int) dy;
                            wm.updateViewLayout(tab, tabLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) undock();
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void dockToEdge() {
        int sw = screenWidth();
        dockRight = panelLp.x + panelLp.width / 2 > sw / 2;
        docked = true;
        tab.setText(dockRight ? "‹" : "›");

        tabLp.x = dockRight ? sw - dp(TAB_W) : 0;
        tabLp.y = panelLp.y;
        panel.setVisibility(View.GONE);
        tab.setVisibility(View.VISIBLE);
        wm.updateViewLayout(tab, tabLp);
    }

    private void undock() {
        docked = false;
        tab.setVisibility(View.GONE);
        panel.setVisibility(View.VISIBLE);
        panelLp.x = dockRight ? screenWidth() - panelLp.width : 0;
        panelLp.y = tabLp.y;
        wm.updateViewLayout(panel, panelLp);
    }

    /* ---------- 功能按钮 ---------- */

    private void togglePower() {
        enabled = !enabled;
        if (!enabled && running) {
            running = false;
            MAIN.removeCallbacks(demo);
        }
        appendLine(now(), "INFO", enabled ? "功能已开启" : "功能已关闭");
        refreshUi();
    }

    private void toggleRun() {
        if (!enabled) {
            appendLine(now(), "WARN", "请先打开“开关”");
            return;
        }
        running = !running;
        if (running) {
            appendLine(now(), "OK", "开始运行");
            MAIN.post(demo);
        } else {
            MAIN.removeCallbacks(demo);
            appendLine(now(), "INFO", "已停止");
        }
        refreshUi();
    }

    private void clearLog() {
        logBox.removeAllViews();
        appendLine(now(), "INFO", "日志已清空");
    }

    private void refreshUi() {
        statusText.setText((enabled ? "已开启" : "已关闭") + " · " + (running ? "运行中" : "已停止"));
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(running ? 0xFF4ADE80 : enabled ? 0xFFFBBF24 : 0xFF6B7684);
        statusDot.setBackground(dot);

        btnPower.setText("开关：" + (enabled ? "开" : "关"));
        setOn(btnPower, enabled);
        btnRun.setText(running ? "停止" : "运行");
        setOn(btnRun, running);
    }

    /* ---------- 日志 ---------- */

    private void appendLine(String time, String level, String msg) {
        if (logBox == null) return;

        // 用户没有上翻时才自动滚到底，避免打断查看历史
        boolean atBottom = logBox.getChildCount() == 0
                || logScroll.getScrollY() + logScroll.getHeight() >= logBox.getHeight() - dp(32);

        TextView line = new TextView(this);
        line.setTypeface(Typeface.MONOSPACE);
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        line.setTextColor(levelColor(level));
        line.setText(time + " [" + level + "] " + msg);
        line.setPadding(0, dp(2), 0, dp(2));
        logBox.addView(line);

        while (logBox.getChildCount() > MAX_LINES) logBox.removeViewAt(0);

        if (atBottom) {
            logScroll.post(new Runnable() {
                @Override
                public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    private static int levelColor(String level) {
        if ("WARN".equals(level)) return 0xFFFBBF24;
        if ("ERROR".equals(level)) return 0xFFF87171;
        if ("OK".equals(level)) return 0xFF4ADE80;
        return 0xFFE2E8F0;
    }

    /* ---------- 前台服务通知 ---------- */

    private void startForegroundCompat() {
        Notification notification;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "悬浮日志", NotificationManager.IMPORTANCE_LOW));
            notification = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("悬浮日志运行中")
                    .setContentText("在面板上点 ✕ 可关闭")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .build();
        } else {
            notification = new Notification.Builder(this)
                    .setContentTitle("悬浮日志运行中")
                    .setContentText("在面板上点 ✕ 可关闭")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .build();
        }
        startForeground(NOTIF_ID, notification);
    }

    /* ---------- 通用控件 ---------- */

    private static final int MATCH = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

    private LinearLayout.LayoutParams buttonLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.rightMargin = dp(6);
        lp.topMargin = dp(2);
        return lp;
    }

    private TextView pill(String label) {
        TextView t = text(label, 12, SOFT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(8));
        setOn(t, false);
        return t;
    }

    /** 按钮的开/关两种样式 */
    private void setOn(TextView t, boolean on) {
        t.setBackground(on
                ? glass(0xCC8B9CFF, 0x998B9CFF, dp(12))
                : glass(0x33FFFFFF, 0x11FFFFFF, dp(12)));
        t.setTextColor(on ? WHITE : SOFT);
    }

    private TextView iconButton(String label) {
        TextView t = text(label, 16, SOFT, true);
        t.setPadding(dp(6), 0, dp(6), 0);
        return t;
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
        d.setStroke(dp(1), 0x44FFFFFF);
        return d;
    }

    private int screenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
