package com.icity.app;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Spanned;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 小部件「存为图片」（v1.11 重做）：
 * 不再自己用 Canvas 重画一张几乎正方形的卡片，而是直接按当前主题与系统深浅色
 * 加载真实的小部件布局（4 套 widget_*_layout 之一），套用与桌面小部件相同的
 * 文字/配色/天气显隐/圆形头像裁剪，再按 4×2 小部件比例（360dp × 176dp，随屏幕密度放大）
 * 离屏 measure/layout/draw 成 PNG 存入相册 —— 保存出的图片与桌面小部件版式一致：
 * 顶部「返回箭头 + 日记」、头像环 + 昵称/账号、正文（2 行）、左下天气、右下时间、底部操作栏。
 *
 * 头像改用 WidgetProvider.circleCrop（内部用 Matrix 对准圆心并 setAlpha(255) 不透明绘制），
 * 修复旧实现着色器未平移原点导致画出的头像错位/缺块；时间行由布局右侧
 * 占位撑开，固定显示在右下角。
 */
public class SaveImageActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        String nickname = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        String account = sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]);
        String content = sp.getString(WidgetProvider.KEY_CONTENT, WidgetProvider.DEFAULTS[2]);
        String weather = sp.getString(WidgetProvider.KEY_WEATHER, WidgetProvider.DEFAULTS[3]);
        boolean night = isNight();
        String theme = sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);

        Bitmap card = renderWidget(nickname, account, content, weather, night, gxt, m3);
        boolean ok = card != null && saveToGallery(card);
        Toast.makeText(this, ok ? "已保存到相册" : "保存失败，请检查存储权限", Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean isNight() {
        int ui = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 按当前主题与系统深浅色加载对应小部件布局，绑定当前内容后离屏绘制成位图。 */
    private Bitmap renderWidget(String nickname, String account, String content,
                                String weather, boolean night, boolean gxt, boolean m3) {
        int layoutId;
        if (gxt) {
            layoutId = night ? R.layout.widget_gxt_layout : R.layout.widget_gxt_layout_light;
        } else {
            layoutId = night ? R.layout.widget_layout : R.layout.widget_layout_light;
        }
        View root = LayoutInflater.from(this).inflate(layoutId, null);

        // 与 WidgetProvider.updateWidget 相同的运行时配色（避免 MIUI/深色模式强制反色）
        int primary, body, second;
        if (m3) {
            primary = night ? ThemeColors.nightPrimary(ThemeManager.colorOf(this)) : ThemeColors.primary(ThemeManager.colorOf(this));
            body = night ? 0xFFE2E2E9 : 0xFF191C20;
            second = night ? 0xFFC4C6D0 : 0xFF44474E;
        } else if (gxt) {
            primary = night ? 0xFF8AB4F8 : 0xFF1A73E8;
            body = night ? 0xFFE8EAED : 0xFF202124;
            second = night ? 0xFF8B98A5 : 0xFF5F6368;
        } else {
            primary = night ? 0xFFEDEDED : 0xFF222222;
            body = night ? 0xFFF5F5F5 : 0xFF1A1A1A;
            second = night ? 0xFF9A9A9A : 0xFF9E9E9E;
        }

        TextView title = root.findViewById(R.id.widget_title);
        title.setText(WidgetProvider.WIDGET_TITLE);
        title.setTextColor(primary);

        TextView nickView = root.findViewById(R.id.widget_nickname);
        nickView.setText(nickname);
        nickView.setTextColor((gxt || m3) ? body : primary);

        TextView accView = root.findViewById(R.id.widget_account);
        accView.setText(account);
        accView.setTextColor(second);

        TextView contentView = root.findViewById(R.id.widget_content);
        Spanned span = WidgetProvider.buildContentSpan(content, night, gxt);
        contentView.setText(span);
        contentView.setTextColor(body);

        boolean hasWeather = weather != null && !weather.trim().isEmpty();
        root.findViewById(R.id.widget_weather_row).setVisibility(hasWeather ? View.VISIBLE : View.GONE);
        TextView weatherView = root.findViewById(R.id.widget_weather);
        weatherView.setText(hasWeather ? weather.trim() : "");
        weatherView.setTextColor(second);

        // v0.48：底部显示所存日记的发布日记日期（不是当前时间）
        TextView timeView = root.findViewById(R.id.widget_time);
        String diaryDate = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE)
                .getString(WidgetProvider.KEY_DIARY_DATE, "");
        if (diaryDate == null || diaryDate.trim().isEmpty()) {
            diaryDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        }
        timeView.setText(diaryDate);
        timeView.setTextColor(second);

        ((TextView) root.findViewById(R.id.widget_like_text)).setTextColor(second);
        ((TextView) root.findViewById(R.id.widget_save_text)).setTextColor(second);

        // 头像：与桌面小部件一致的圆形裁剪位图（不透明绘制，避免发灰/错位）
        Bitmap avatar = loadAvatar(this);
        if (avatar != null) {
            ImageView avatarView = root.findViewById(R.id.widget_avatar);
            avatarView.setImageBitmap(WidgetProvider.circleCrop(avatar, Math.max(96, dp(56))));
        }

        // 4×2 比例离屏布局与绘制（360dp × 176dp，随屏幕密度得到高分辨率 PNG）
        int w = dp(360), h = dp(176);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        root.draw(c);
        return bm;
    }

    private Bitmap loadAvatar(Context ctx) {
        File f = new File(ctx.getFilesDir(), "widget_avatar_local.png");
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) return b;
        }
        return BitmapFactory.decodeResource(ctx.getResources(), R.drawable.widget_avatar);
    }

    private boolean saveToGallery(Bitmap bm) {
        String name = "iCity_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date()) + ".png";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/iCity");
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return false;
                OutputStream os = getContentResolver().openOutputStream(uri);
                if (os == null) return false;
                boolean ok = bm.compress(Bitmap.CompressFormat.PNG, 100, os);
                os.flush();
                os.close();
                return ok;
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "iCity");
                if (!dir.exists() && !dir.mkdirs()) return false;
                File f = new File(dir, name);
                OutputStream os = new java.io.FileOutputStream(f);
                boolean ok = bm.compress(Bitmap.CompressFormat.PNG, 100, os);
                os.flush();
                os.close();
                sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(f)));
                return ok;
            }
        } catch (Exception e) {
            return false;
        }
    }
}
