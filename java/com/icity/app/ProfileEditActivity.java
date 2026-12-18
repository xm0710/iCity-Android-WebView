package com.icity.app;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * 原生「个人信息编辑」页：中文界面、液态玻璃卡片、可换头像。
 * 编辑的是本地资料（昵称/账号/地点天气/个性签名/头像），保存后同步账号卡片与桌面小部件；
 * 需要改 icity.ly 站点资料时仍可从底部进入网页版编辑页。
 */
public class ProfileEditActivity extends NavActivity {

    private static final int REQ_PICK_AVATAR = 2001;
    private static final String AVATAR_FILE = "widget_avatar_local.png";

    private ImageView avatarImage;
    private EditText inputNickname, inputAccount, inputWeather, inputBio;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_edit);
        installPopBack();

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

        TextView save = findViewById(R.id.btn_save);
        save.setBackground(Glass.button(this));
        save.setOnClickListener(v -> saveProfile());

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
                    loadAvatar();
                    refreshWidgets();
                    Toast.makeText(this, "头像已更新", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "头像读取失败，换一张试试", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private void saveProfile() {
        String nick = inputNickname.getText().toString().trim();
        String acc = inputAccount.getText().toString().trim();
        String weather = inputWeather.getText().toString().trim();
        String bio = inputBio.getText().toString().trim();
        if (TextUtils.isEmpty(nick)) {
            Toast.makeText(this, "昵称不能为空", Toast.LENGTH_SHORT).show();
            inputNickname.requestFocus();
            return;
        }
        SharedPreferences.Editor e = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE).edit();
        e.putString(WidgetProvider.KEY_NICKNAME, nick);
        // 账号 / 地点天气均为选填：原样写入（留空即清空，小部件与卡片隐藏天气行）
        e.putString(WidgetProvider.KEY_ACCOUNT, acc);
        e.putString(WidgetProvider.KEY_WEATHER, weather);
        e.putString(WidgetProvider.KEY_BIO, bio);
        e.apply();
        refreshWidgets();
        Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
        NavTransitions.pop(this);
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
