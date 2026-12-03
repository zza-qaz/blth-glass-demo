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
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * 通用悬浮窗示例：一个可拖动、可折叠的“专注计时”面板，浮在其他应用上层。
 *
 * 使用前准备（AndroidManifest.xml）：
 *   <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
 *   <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
 *   <service android:name=".FloatingPanelService" android:exported="false" />
 *   注意：targetSdk 34+ 还需要按系统要求声明 foregroundServiceType，具体见官方文档。
 *
 * 启动方式（在 Activity 里）：
 *   if (!Settings.canDrawOverlays(this)) {
 *       startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
 *               Uri.parse("package:" + getPackageName())));
 *   } else {
 *       startService(new Intent(this, FloatingPanelService.class));
 *   }
 */
public class FloatingPanelService extends Service {

    private static final String CHANNEL_ID = "floating_panel";
    private static final int NOTIF_ID = 1001;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SOFT_WHITE = 0xCCFFFFFF;
    private static final int ACCENT = 0xFF8B9CFF;

    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private LinearLayout panel;
    private LinearLayout body;
    private TextView tvTime, tvState, btnCollapse, btnStart;

    private final Handler handler = new Handler();
    private int seconds = 0;
    private boolean running = false;
    private boolean collapsed = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            seconds++;
            updateTime();
            handler.postDelayed(this, 1000);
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
        startForegroundCompat();

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        buildPanel();

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,   // 不抢焦点，不影响底下应用输入
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(16);
        lp.y = dp(120);
        wm.addView(panel, lp);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try {
            if (panel != null && wm != null) wm.removeView(panel);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    /* ==================== 面板 ==================== */

    private void buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(14), dp(14));
        // 悬浮在别的应用上，背景必须够实，否则文字看不清
        panel.setBackground(glass(0xD91E2636, 0xC2101622, dp(24)));
        panel.setMinimumWidth(dp(220));

        // 标题栏：可拖动
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOnTouchListener(dragListener);

        TextView title = text("专注计时", 14, WHITE, true);
        header.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnCollapse = text("–", 18, SOFT_WHITE, true);
        btnCollapse.setPadding(dp(8), 0, dp(8), 0);
        btnCollapse.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleCollapse();
            }
        });
        header.addView(btnCollapse);

        TextView btnClose = text("✕", 15, SOFT_WHITE, false);
        btnClose.setPadding(dp(8), 0, dp(4), 0);
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopSelf();
            }
        });
        header.addView(btnClose);
        panel.addView(header);

        // 内容区：可折叠
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(10), 0, 0);

        tvTime = text("00:00", 38, WHITE, true);
        tvTime.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        body.addView(tvTime);

        tvState = text("未开始", 12, SOFT_WHITE, false);
        tvState.setPadding(0, 0, 0, dp(10));
        body.addView(tvState);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        btnStart = pill("开始", true);
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleRunning();
            }
        });
        btns.addView(btnStart, buttonLp());

        TextView btnReset = pill("重置", false);
        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resetTimer();
            }
        });
        btns.addView(btnReset, buttonLp());
        body.addView(btns);

        panel.addView(body);
    }

    private LinearLayout.LayoutParams buttonLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(8);
        return lp;
    }

    private void toggleRunning() {
        running = !running;
        if (running) {
            tvState.setText("计时中");
            btnStart.setText("暂停");
            handler.post(tick);
        } else {
            tvState.setText("已暂停");
            btnStart.setText("开始");
        }
    }

    private void resetTimer() {
        running = false;
        seconds = 0;
        updateTime();
        tvState.setText("已重置");
        btnStart.setText("开始");
    }

    private void updateTime() {
        tvTime.setText(String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60));
    }

    /** 折叠：只留标题栏，展开时恢复 */
    private void toggleCollapse() {
        collapsed = !collapsed;
        body.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        btnCollapse.setText(collapsed ? "+" : "–");
        wm.updateViewLayout(panel, lp);
    }

    /** 拖动：按住标题栏移动，坐标实时写回 LayoutParams */
    private final View.OnTouchListener dragListener = new View.OnTouchListener() {
        private int startX, startY;
        private float touchX, touchY;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startX = lp.x;
                    startY = lp.y;
                    touchX = e.getRawX();
                    touchY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    lp.x = startX + (int) (e.getRawX() - touchX);
                    lp.y = startY + (int) (e.getRawY() - touchY);
                    wm.updateViewLayout(panel, lp);
                    return true;
                default:
                    return false;
            }
        }
    };

    /* ==================== 前台服务通知 ==================== */

    private void startForegroundCompat() {
        Notification notification;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "悬浮窗", NotificationManager.IMPORTANCE_LOW));
            notification = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("悬浮窗运行中")
                    .setContentText("在面板上点 ✕ 可关闭")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .build();
        } else {
            notification = new Notification.Builder(this)
                    .setContentTitle("悬浮窗运行中")
                    .setContentText("在面板上点 ✕ 可关闭")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .build();
        }
        startForeground(NOTIF_ID, notification);
    }

    /* ==================== 通用控件 ==================== */

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView pill(String label, boolean primary) {
        TextView t = text(label, 13, WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(9), dp(12), dp(9));
        t.setBackground(primary
                ? glass(0xCC8B9CFF, 0x998B9CFF, dp(16))
                : glass(0x44FFFFFF, 0x22FFFFFF, dp(16)));
        return t;
    }

    private GradientDrawable glass(int top, int bottom, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(radius);
        d.setStroke(dp(1), 0x55FFFFFF);
        return d;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
