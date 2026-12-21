package com.icity.app;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Base64;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;

/**
 * 原生「个人信息编辑」页：中文界面、液态玻璃卡片、可换头像。
 *
 * v1.10 起保存时会把昵称 / 头像同步回 icity.ly 账号：
 * - 本地先保存（账号卡片与桌面小部件立即更新）；
 * - 若昵称或头像有改动，用隐藏 WebView（共享登录 Cookie）打开站点自己的资料编辑页，
 *   通过 ProfileSync 在页面内提交站点原表单（不猜私有接口）；未登录或找不到表单项时，
 *   本地照常保存并提示可在底部「网页版编辑」里修改。
 */
public class ProfileEditActivity extends NavActivity {

    private static final int REQ_PICK_AVATAR = 2001;
    private static final String AVATAR_FILE = "widget_avatar_local.png";

    private static final long SYNC_LOAD_WAIT_MS = 900L;
    private static final long SYNC_POLL_MS = 250L;
    private static final long SYNC_TIMEOUT_MS = 12000L;
    private static final String[] SYNC_PAGES = {
            ProfileSync.USERS_EDIT_URL,
            ProfileSync.SETTINGS_PROFILE_URL
    };

    private ImageView avatarImage;
    private EditText inputNickname, inputAccount, inputWeather, inputBio;
    private TextView saveButton, syncStatus;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView syncWeb;
    private boolean avatarChanged = false;
    private boolean syncRunning = false;
    private boolean destroyed = false;
    private int syncPageIdx = 0;
    private int syncToken = 0;
    private String pendingNick = "";
    private String pendingAvatar = "";
    private boolean needNick, needAvatar, nickDone, avatarDone;
    private String syncErrors = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        // v1.13：未登录 icity.ly 禁止编辑个人资料（入口已拦截，这里再兜底）
        if (!LoginState.isLoggedIn(this)) {
            Toast.makeText(this, "请先在首页登录 icity.ly，登录后才能编辑个人资料",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        setContentView(R.layout.activity_profile_edit);
        installPopBack();
        Glass.tintAccentTree(this, findViewById(android.R.id.content));

        findViewById(R.id.profile_root).setBackground(Glass.page(this));

        findViewById(R.id.btn_back).setOnClickListener(v -> NavTransitions.pop(this));

        avatarImage = findViewById(R.id.avatar_image);
        avatarImage.setBackground(Glass.avatarRing(this));
        // 显式圆形轮廓：透明底的 oval stroke drawable 不一定能给出 Outline
        avatarImage.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        avatarImage.setClipToOutline(true);
        avatarImage.setOnClickListener(v -> pickAvatar());
        loadAvatar();

        TextView pick = findViewById(R.id.btn_pick_avatar);
        pick.setBackground(Glass.ghostButton(this));
        pick.setOnClickListener(v -> pickAvatar());
        M3.tap(pick);

        inputNickname = findViewById(R.id.input_nickname);
        inputAccount = findViewById(R.id.input_account);
        inputWeather = findViewById(R.id.input_weather);
        inputBio = findViewById(R.id.input_bio);
        styleField(inputNickname);
        styleField(inputAccount);
        styleField(inputWeather);
        styleField(inputBio);

        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        inputNickname.setText(sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]));
        inputAccount.setText(sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]));
        inputWeather.setText(sp.getString(WidgetProvider.KEY_WEATHER, WidgetProvider.DEFAULTS[3]));
        inputBio.setText(sp.getString(WidgetProvider.KEY_BIO, ""));

        syncStatus = findViewById(R.id.sync_status);
        saveButton = findViewById(R.id.btn_save);
        saveButton.setBackground(Glass.button(this));
        saveButton.setOnClickListener(v -> saveProfile());
        M3.tap(saveButton);

        // 网页版编辑入口（保留原有的 icity.ly 资料编辑能力）
        findViewById(R.id.btn_web_edit).setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("open_profile_edit", true);
            NavTransitions.backToRoot(this, i);
        });
    }

    private void styleField(EditText e) {
        e.setBackground(Glass.field(this));
        int padH = Glass.dp(this, 14);
        int padV = Glass.dp(this, 13);
        e.setPadding(padH, padV, padH, padV);
    }

    private File avatarFile() {
        return new File(getFilesDir(), AVATAR_FILE);
    }

    private void loadAvatar() {
        File f = avatarFile();
        Bitmap bm = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        if (bm == null) bm = BitmapFactory.decodeResource(getResources(), R.mipmap.ic_launcher);
        avatarImage.setImageBitmap(bm);
    }

    private void pickAvatar() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "选择头像"), REQ_PICK_AVATAR);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开相册", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_AVATAR || resultCode != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        if (uri == null) return;
        new Thread(() -> {
            boolean ok = ImageCompressor.saveSquareAvatar(
                    getApplicationContext(), uri, avatarFile(), 512);
            runOnUiThread(() -> {
                if (ok) {
                    avatarChanged = true;
                    loadAvatar();
                    refreshWidgets();
                    Toast.makeText(this, "头像已更新，点「保存修改」可同步到 icity.ly 账号",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "头像读取失败，换一张试试", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private void saveProfile() {
        if (syncRunning) return;
        if (!LoginState.isLoggedIn(this)) {
            Toast.makeText(this, "请先在首页登录 icity.ly，登录后才能保存个人资料",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String nick = inputNickname.getText().toString().trim();
        String acc = inputAccount.getText().toString().trim();
        String weather = inputWeather.getText().toString().trim();
        String bio = inputBio.getText().toString().trim();
        if (TextUtils.isEmpty(nick)) {
            Toast.makeText(this, "昵称不能为空", Toast.LENGTH_SHORT).show();
            inputNickname.requestFocus();
            return;
        }
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        String origNick = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        boolean nickChanged = !nick.equals(origNick == null ? "" : origNick.trim());

        SharedPreferences.Editor e = sp.edit();
        e.putString(WidgetProvider.KEY_NICKNAME, nick);
        // 账号 / 地点天气均为选填：原样写入（留空即清空，小部件与卡片隐藏天气行）
        e.putString(WidgetProvider.KEY_ACCOUNT, acc);
        e.putString(WidgetProvider.KEY_WEATHER, weather);
        e.putString(WidgetProvider.KEY_BIO, bio);
        e.apply();
        refreshWidgets();

        if (!nickChanged && !avatarChanged) {
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
            NavTransitions.pop(this);
            return;
        }
        startAccountSync(nickChanged ? nick : "", avatarChanged);
    }

    // ===== 同步昵称 / 头像回 icity.ly 账号（站点自己的编辑表单） =====

    private void startAccountSync(String nickname, boolean syncAvatar) {
        pendingNick = nickname == null ? "" : nickname.trim();
        pendingAvatar = "";
        syncErrors = "";
        if (syncAvatar) {
            String b64 = encodeAvatarBase64();
            if (b64.isEmpty()) syncErrors = "avatar_read_failed,";
            else pendingAvatar = b64;
        }
        needNick = !pendingNick.isEmpty();
        needAvatar = !pendingAvatar.isEmpty();
        nickDone = !needNick;
        avatarDone = !needAvatar;
        if (!needNick && !needAvatar) {
            Toast.makeText(this, "已保存到本机；账号资料未同步（" + reasonText() + "）",
                    Toast.LENGTH_LONG).show();
            NavTransitions.pop(this);
            return;
        }
        syncRunning = true;
        syncPageIdx = 0;
        saveButton.setEnabled(false);
        saveButton.setAlpha(0.6f);
        saveButton.setText("正在同步账号…");
        syncStatus.setVisibility(View.VISIBLE);
        syncStatus.setText("正在同步昵称/头像到 icity.ly 账号…");
        ensureSyncWeb();
        loadSyncPage();
    }

    private String encodeAvatarBase64() {
        try {
            File f = avatarFile();
            if (!f.exists()) return "";
            Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bm == null) return "";
            int w = bm.getWidth(), h = bm.getHeight();
            float scale = Math.min(1f, 512f / Math.max(w, h));
            if (scale < 1f) {
                bm = Bitmap.createScaledBitmap(bm, Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)), true);
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.JPEG, 88, bo);
            return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private void ensureSyncWeb() {
        if (syncWeb != null) return;
        syncWeb = new WebView(this);
        syncWeb.setAlpha(0f);
        FrameLayout root = findViewById(R.id.profile_root);
        root.addView(syncWeb, new FrameLayout.LayoutParams(1, 1));

        WebSettings ws = syncWeb.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        ws.setUserAgentString(ws.getUserAgentString() + " iCityApp/"
                + Updater.currentVersionName(this) + " (Android)");

        syncWeb.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (!syncRunning || destroyed) return;
                if (ProfileSync.isLoginUrl(url) || !ProfileSync.isCityUrl(url)) {
                    finishSync(2);
                    return;
                }
                final int token = ++syncToken;
                ui.postDelayed(() -> {
                    if (syncRunning && !destroyed && token == syncToken) injectSync(token);
                }, SYNC_LOAD_WAIT_MS);
            }
        });
    }

    private void loadSyncPage() {
        if (syncPageIdx >= SYNC_PAGES.length || syncWeb == null) {
            finishSync(1);
            return;
        }
        syncWeb.loadUrl(SYNC_PAGES[syncPageIdx]);
    }

    private void injectSync(final int token) {
        if (!syncRunning || destroyed || syncWeb == null) return;
        String script = ProfileSync.buildApplyScript(
                nickDone ? "" : pendingNick, avatarDone ? "" : pendingAvatar);
        syncWeb.evaluateJavascript(script, value -> {
        });
        pollSync(token, SystemClock.uptimeMillis());
    }

    private void pollSync(final int token, final long startAt) {
        if (!syncRunning || destroyed || syncWeb == null) return;
        if (SystemClock.uptimeMillis() - startAt > SYNC_TIMEOUT_MS) {
            syncErrors += "timeout,";
            nextSyncPage();
            return;
        }
        syncWeb.evaluateJavascript("(window." + ProfileSync.RESULT_VAR + "||'')", value -> {
            if (!syncRunning || destroyed || token != syncToken) return;
            String json = ProfileSync.unquote(value);
            if (json != null && !json.isEmpty()) {
                handleSyncResult(json);
            } else {
                ui.postDelayed(() -> pollSync(token, startAt), SYNC_POLL_MS);
            }
        });
    }

    private void handleSyncResult(String json) {
        ProfileSync.Result r = ProfileSync.parseResult(json);
        if (r.needLogin) {
            finishSync(2);
            return;
        }
        if (needNick && !nickDone && r.nickDone) nickDone = true;
        if (needAvatar && !avatarDone && r.avatarDone) avatarDone = true;
        if (r.errors != null && !r.errors.isEmpty()) {
            if (syncErrors == null) syncErrors = "";
            syncErrors += r.errors + ",";
        }
        if ((!needNick || nickDone) && (!needAvatar || avatarDone)) {
            finishSync(0);
            return;
        }
        nextSyncPage();
    }

    private void nextSyncPage() {
        syncToken++;
        syncPageIdx++;
        loadSyncPage();
    }

    private boolean finishSync(int status) {
        if (!syncRunning) return false;
        syncRunning = false;
        syncToken++;
        ui.removeCallbacksAndMessages(null);
        cleanupSyncWeb();

        if (status == 0) {
            ProfileSync.markAccountDirty();
            Toast.makeText(this, "已保存并同步到 icity.ly 账号", Toast.LENGTH_SHORT).show();
        } else if (status == 2) {
            Toast.makeText(this, "已保存到本机；未登录 icity.ly，账号资料未同步（可点下方网页版编辑登录后修改）",
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "已保存到本机；同步账号失败（" + reasonText() + "），可在网页版编辑里修改",
                    Toast.LENGTH_LONG).show();
        }
        NavTransitions.pop(this);
        return true;
    }

    private String reasonText() {
        String err = syncErrors == null ? "" : syncErrors;
        if (err.contains("avatar_read_failed")) return "头像文件读取失败";
        if (err.contains("avatar_not_found")) return "页面未找到头像上传框";
        if (err.contains("nickname_not_found")) return "页面未找到昵称输入框";
        if (err.contains("timeout")) return "同步超时";
        if (err.contains("no_form_fields")) return "页面表单结构已变化";
        return "网络异常或页面结构变化";
    }

    private void cleanupSyncWeb() {
        if (syncWeb != null) {
            try {
                syncWeb.stopLoading();
                syncWeb.setWebViewClient(null);
                FrameLayout root = findViewById(R.id.profile_root);
                if (root != null) root.removeView(syncWeb);
                syncWeb.destroy();
            } catch (Exception ignored) {
            }
            syncWeb = null;
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        syncRunning = false;
        ui.removeCallbacksAndMessages(null);
        cleanupSyncWeb();
        super.onDestroy();
    }

    private void refreshWidgets() {
        // 直接刷新全部桌面小部件（与设置页改主题同一路径，避免广播延迟或被 ROM 拦截）
        AppWidgetManager mgr = AppWidgetManager.getInstance(this);
        ComponentName cn = new ComponentName(this, WidgetProvider.class);
        for (int id : mgr.getAppWidgetIds(cn)) {
            WidgetProvider.updateWidget(this, mgr, id);
        }
    }
}
