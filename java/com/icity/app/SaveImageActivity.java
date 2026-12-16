package com.icity.app;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.File;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SaveImageActivity extends Activity {
    private static final String IMG_TOKEN = "\u3010IMG\u3011";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        String nickname = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        String account = sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]);
        String content = sp.getString(WidgetProvider.KEY_CONTENT, WidgetProvider.DEFAULTS[2]);
        String weather = sp.getString(WidgetProvider.KEY_WEATHER, WidgetProvider.DEFAULTS[3]);
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date());
        boolean night = isNight();
        boolean gxt = WidgetProvider.THEME_GXT.equals(
                sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE));

        Bitmap card = renderCard(nickname, account, content, weather, time, night, gxt);
        boolean ok = saveToGallery(card);
        Toast.makeText(this, ok ? "已保存到相册" : "保存失败，请检查存储权限", Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean isNight() {
        int ui = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    private Bitmap renderCard(String nickname, String account, String content,
                              String weather, String time, boolean night, boolean gxt) {
        final int W = 1000, PAD = 56;
        // 配色：gxt = 谷歌·推特风（Material You），否则原生浏览器风
        final String C_BG, C_HEADER, C_DIV, C_TITLE, C_NICK, C_ACCOUNT, C_CONTENT, C_META, C_IMGINFO;
        if (gxt) {
            C_BG      = night ? "#15202B" : "#F7F9FC";
            C_HEADER  = night ? "#1B2A3A" : "#FFFFFF";
            C_DIV     = night ? "#38444D" : "#E8EAED";
            C_TITLE   = night ? "#8AB4F8" : "#1A73E8";
            C_NICK    = night ? "#E8EAED" : "#202124";
            C_ACCOUNT = night ? "#8B98A5" : "#5F6368";
            C_CONTENT = night ? "#E8EAED" : "#202124";
            C_META    = night ? "#8B98A5" : "#5F6368";
            C_IMGINFO = night ? "#8B98A5" : "#9AA0A6";
        } else {
            C_BG      = night ? "#1C1C1C" : "#FFFFFF";
            C_HEADER  = night ? "#1C1C1C" : "#F0F0F0";
            C_DIV     = night ? "#373737" : "#E8E8E8";
            C_TITLE   = night ? "#EDEDED" : "#222222";
            C_NICK    = night ? "#EDEDED" : "#222222";
            C_ACCOUNT = night ? "#909090" : "#8A8A8A";
            C_CONTENT = night ? "#F5F5F5" : "#1A1A1A";
            C_META    = night ? "#9A9A9A" : "#9E9E9E";
            C_IMGINFO = night ? "#8E8E8E" : "#9E9E9E";
        }

        float contentSize = 46f;
        float lineH = 64f;
        String[] lines = wrapText(content, W - PAD * 2, contentSize);
        int contentLines = Math.min(lines.length, 6);

        int headerH = 100;
        int avatarSize = 92;
        int contentTop = headerH + 28 + avatarSize + 46;
        int contentH = contentLines * (int) lineH + 24;
        int metaH = 140;
        int footerH = 96;
        int H = contentTop + contentH + metaH + footerH + 20;

        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(Color.parseColor(C_BG));
        c.drawRoundRect(new RectF(0, 0, W, H), 44, 44, bg);

        // 标题栏
        Paint header = new Paint(Paint.ANTI_ALIAS_FLAG);
        header.setColor(Color.parseColor(C_HEADER));
        c.save();
        c.clipRect(0, 0, W, headerH);
        c.drawRoundRect(new RectF(0, 0, W, headerH + 60), 44, 44, header);
        c.restore();
        Paint div = new Paint();
        div.setColor(Color.parseColor(C_DIV));
        c.drawRect(0, headerH, W, headerH + 2, div);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.parseColor(C_TITLE));
        p.setTextSize(36);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(nickname + " · 日记", W / 2f, headerH / 2f + 13, p);

        // 头像
        int ax = PAD, ay = headerH + 28;
        Bitmap avatar = loadAvatar(this);
        if (avatar != null) {
            Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
            ap.setShader(new BitmapShader(scaleAvatar(avatar, avatarSize), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            c.drawCircle(ax + avatarSize / 2f, ay + avatarSize / 2f, avatarSize / 2f, ap);
        } else {
            Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
            ap.setColor(Color.parseColor("#4CAF50"));
            c.drawCircle(ax + avatarSize / 2f, ay + avatarSize / 2f, avatarSize / 2f, ap);
        }

        // 昵称 / 账号
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(38);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(Color.parseColor(C_NICK));
        c.drawText(nickname, ax + avatarSize + 30, ay + 40, p);
        p.setTextSize(28);
        p.setTypeface(Typeface.DEFAULT);
        p.setColor(Color.parseColor(C_ACCOUNT));
        c.drawText(account, ax + avatarSize + 30, ay + 84, p);

        // 正文
        p.setTextSize(contentSize);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        int y = contentTop;
        for (int i = 0; i < contentLines; i++) {
            drawRichLine(c, lines[i], PAD, y, contentSize, C_CONTENT, C_IMGINFO);
            y += lineH;
        }

        // 天气 / 时间
        int metaY = y + 28;
        p.setTextSize(28);
        p.setTypeface(Typeface.DEFAULT);
        p.setColor(Color.parseColor(C_META));
        c.drawText("☀  " + weather, PAD, metaY, p);
        c.drawText("◷  " + time, PAD, metaY + 48, p);

        // 底栏
        c.drawRect(0, H - footerH, W, H - footerH + 2, div);
        p.setTextSize(28);
        p.setColor(Color.parseColor(C_META));
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("♡ 喜欢", W / 6f, H - footerH / 2f + 10, p);
        c.drawText("⤴ 存为图片", W / 2f, H - footerH / 2f + 10, p);
        c.drawText("···", W * 5f / 6f, H - footerH / 2f + 10, p);

        return bm;
    }

    private void drawRichLine(Canvas c, String line, float x, float baseline,
                              float size, String color, String imgColor) {
        int idx = line.indexOf(IMG_TOKEN);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(Color.parseColor(color));
        if (idx < 0) {
            c.drawText(line, x, baseline, p);
            return;
        }
        String before = line.substring(0, idx);
        c.drawText(before, x, baseline, p);
        float bx = x + p.measureText(before);
        Paint gray = new Paint(Paint.ANTI_ALIAS_FLAG);
        gray.setTextSize(size * 0.86f);
        gray.setTypeface(Typeface.DEFAULT);
        gray.setColor(Color.parseColor(imgColor));
        String mark = "［图片信息］";
        c.drawText(mark, bx, baseline, gray);
        float mx = bx + gray.measureText(mark);
        String after = line.substring(idx + IMG_TOKEN.length());
        if (!after.isEmpty()) c.drawText(after, mx, baseline, p);
    }

    private Bitmap loadAvatar(Context ctx) {
        File f = new File(ctx.getFilesDir(), "widget_avatar_local.png");
        if (f.exists()) return BitmapFactory.decodeFile(f.getAbsolutePath());
        return BitmapFactory.decodeResource(ctx.getResources(), R.drawable.widget_avatar);
    }

    private Bitmap scaleAvatar(Bitmap src, int size) {
        int s = Math.min(src.getWidth(), src.getHeight());
        Bitmap crop = Bitmap.createBitmap(src, (src.getWidth() - s) / 2, (src.getHeight() - s) / 2, s, s);
        return Bitmap.createScaledBitmap(crop, size, size, true);
    }

    private String[] wrapText(String text, float maxW, float size) {
        String[] paras = text.split("\n");
        List<String> out = new ArrayList<>();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        for (String para : paras) {
            StringBuilder cur = new StringBuilder();
            for (char ch : para.toCharArray()) {
                cur.append(ch);
                if (p.measureText(cur.toString()) > maxW) {
                    cur.deleteCharAt(cur.length() - 1);
                    if (cur.length() > 0) out.add(cur.toString());
                    cur = new StringBuilder();
                    cur.append(ch);
                }
            }
            if (cur.length() > 0) out.add(cur.toString());
        }
        if (out.isEmpty()) out.add("");
        return out.toArray(new String[0]);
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
                os.flush(); os.close();
                return ok;
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "iCity");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, name);
                OutputStream os = new java.io.FileOutputStream(f);
                boolean ok = bm.compress(Bitmap.CompressFormat.PNG, 100, os);
                os.flush(); os.close();
                sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(f)));
                return ok;
            }
        } catch (Exception e) {
            return false;
        }
    }
}
