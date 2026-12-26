package com.icity.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.text.Html;
import android.text.Spanned;
import android.text.TextUtils;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class WidgetProvider extends AppWidgetProvider {

    public static final String PREFS = "icity_widget_prefs";
    public static final String KEY_NICKNAME = "nickname";
    public static final String KEY_ACCOUNT = "account";
    public static final String KEY_CONTENT = "content";
    public static final String KEY_WEATHER = "weather";
    public static final String KEY_BIO = "bio";         // 个性签名（个人信息编辑页维护）
    public static final String KEY_DIARY_DATE = "diary_date"; // v0.48：小部件底部显示的发布日记日期（yyyy-MM-dd）
    public static final String KEY_THEME = "theme";
    public static final String THEME_NATIVE = "native"; // 原生浏览器风（KWGT 模板）
    public static final String THEME_GXT = "gxt";       // 谷歌·推特风（Material You）
    public static final String THEME_M3 = "m3";         // Material 3（v1.13 新主题）
    public static final String EXTRA_ACTION = "widget_action";
    /** 小部件额头标题（所有主题 / 预览 / 存图统一）。 */
    public static final String WIDGET_TITLE = "icity·我的日记";

    // 抓取时用于标记图片位置的占位符
    private static final String IMG_TOKEN = "\u3010IMG\u3011"; // 【IMG】

    // 运行时强制设色（避免 MIUI/HyperOS 深色模式强制反色导致黑字）
    private static final int NIGHT_PRIMARY = 0xFFEDEDED;   // 深色模式主文字（白）
    private static final int NIGHT_BODY = 0xFFF5F5F5;      // 深色模式正文（白）
    private static final int NIGHT_SECOND = 0xFF9A9A9A;    // 深色模式次要文字（灰）
    private static final int DAY_PRIMARY = 0xFF222222;     // 浅色模式主文字（黑）
    private static final int DAY_BODY = 0xFF1A1A1A;        // 浅色模式正文（黑）
    private static final int DAY_SECOND = 0xFF9E9E9E;      // 浅色模式次要文字（灰）

    // v0.49.11：移除写死的个人账号/昵称默认值，避免未登录或换账号时串号显示他人日记
    public static final String DEFAULTS[] = {
        "未登录", "", "记录此刻的想法", ""
    };

    // v0.51：未登录时的小部件 / 存图 / 预览统一文案（朋友首次打开也能看懂下一步）
    public static final String UNLOGGED_NICK = "未登录";
    public static final String UNLOGGED_ACCOUNT = "点一下，登录 iCity 账号";
    public static final String UNLOGGED_CONTENT = "登录后，这里会显示你的最新日记与记录";

    /** 小部件昵称：未登录给引导；已登录但账号资料尚未同步回来时给兜底，不再出现空白。 */
    public static String displayNickname(Context c, SharedPreferences sp) {
        boolean loggedIn = LoginState.isLoggedIn(c);
        String nick = sp == null ? "" : sp.getString(KEY_NICKNAME, "").trim();
        if (!loggedIn) return UNLOGGED_NICK;
        if (!nick.isEmpty() && !"未登录".equals(nick)) return nick;
        String acc = sp == null ? "" : sp.getString(KEY_ACCOUNT, "").trim();
        if (!acc.isEmpty()) return acc.startsWith("@") ? acc.substring(1) : acc;
        return "iCity 用户";
    }

    /** 小部件账号行：未登录时提示点按登录；已登录但账号未同步时显示正在同步。 */
    public static String displayAccount(Context c, SharedPreferences sp) {
        boolean loggedIn = LoginState.isLoggedIn(c);
        String acc = sp == null ? "" : sp.getString(KEY_ACCOUNT, "").trim();
        if (!loggedIn) return UNLOGGED_ACCOUNT;
        if (!acc.isEmpty()) return acc;
        String nick = sp == null ? "" : sp.getString(KEY_NICKNAME, "").trim();
        return (nick.isEmpty() || "未登录".equals(nick)) ? "正在同步账号信息…" : "已登录 iCity 账号";
    }

    /** 小部件正文：未登录时说明登录后会显示日记；已登录但资料与日记都没回来时显示正在同步。 */
    public static String displayContent(Context c, SharedPreferences sp) {
        boolean loggedIn = LoginState.isLoggedIn(c);
        String content = sp == null ? "" : sp.getString(KEY_CONTENT, "").trim();
        if (!loggedIn) return UNLOGGED_CONTENT;
        if (!content.isEmpty()) return content;
        boolean noProfile = sp == null
                || (sp.getString(KEY_NICKNAME, "").trim().isEmpty() && sp.getString(KEY_ACCOUNT, "").trim().isEmpty());
        return noProfile ? "正在同步你的日记…" : DEFAULTS[2];
    }

    /** 小部件天气：未登录不显示，避免首次打开出现「天气选填」占位。 */
    public static String displayWeather(Context c, SharedPreferences sp) {
        if (!LoginState.isLoggedIn(c) || sp == null) return "";
        return sp.getString(KEY_WEATHER, "").trim();
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if ("com.icity.app.UPDATE_WIDGET".equals(intent.getAction())) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            ComponentName cn = new ComponentName(context, WidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            for (int id : ids) updateWidget(context, mgr, id);
        }
    }

    private static int flags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    // 打开应用（可带 action）
    private static PendingIntent openApp(Context context, int reqCode, String action) {
        Intent i = new Intent(context, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (action != null) i.putExtra(EXTRA_ACTION, action);
        return PendingIntent.getActivity(context, reqCode, i, flags());
    }

    // 打开配置页
    private static PendingIntent openConfig(Context context, int widgetId) {
        Intent i = new Intent(context, WidgetConfigActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        return PendingIntent.getActivity(context, 900 + widgetId, i, flags());
    }

    // 存为图片
    private static PendingIntent openSaveImage(Context context) {
        Intent i = new Intent(context, SaveImageActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context, 1200, i, flags());
    }

    public static void updateWidget(Context context, AppWidgetManager mgr, int widgetId) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String nickname = displayNickname(context, sp);
        String account = displayAccount(context, sp);
        String content = displayContent(context, sp);
        String weather = displayWeather(context, sp);
        // v0.48：底部显示所存日记的发布日记日期（不是当前时间）；手动编辑未带日期时回退为今天
        String diaryDate = sp.getString(KEY_DIARY_DATE, "");
        if (diaryDate == null || diaryDate.trim().isEmpty()) {
            diaryDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        }
        String theme = sp.getString(KEY_THEME, THEME_NATIVE);
        boolean gxt = THEME_GXT.equals(theme);
        boolean m3 = THEME_M3.equals(theme);

        // 按主题 + 系统深浅色选择布局：M3 沿用浅色卡片骨架，但改用 M3 颜色角色
        boolean night = isNightMode(context);
        int layoutId;
        if (gxt) {
            layoutId = night ? R.layout.widget_gxt_layout : R.layout.widget_gxt_layout_light;
        } else {
            layoutId = night ? R.layout.widget_layout : R.layout.widget_layout_light;
        }
        RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);

        // 头像：优先用本地缓存 / 默认图，统一预裁成圆形位图（RemoteViews 不能做圆角裁剪，
        // 否则方形位图会在圆形描边环外露出四个角）
        java.io.File avatarFile = new java.io.File(context.getFilesDir(), "widget_avatar_local.png");
        Bitmap avatar = (avatarFile.exists() && LoginState.isLoggedIn(context))
                ? BitmapFactory.decodeFile(avatarFile.getAbsolutePath()) : null;
        if (avatar == null) {
            avatar = BitmapFactory.decodeResource(context.getResources(), R.drawable.widget_avatar);
        }
        if (avatar != null) {
            views.setImageViewBitmap(R.id.widget_avatar, circleCrop(avatar, WidgetProvider.avatarPx(context)));
        }

        // 文本
        views.setTextViewText(R.id.widget_nickname, nickname);
        views.setTextViewText(R.id.widget_title, WIDGET_TITLE);
        views.setTextViewText(R.id.widget_account, account);
        // 地区/天气为选填：留空就整行隐藏，不再硬塞默认城市
        boolean hasWeather = weather != null && !weather.trim().isEmpty();
        views.setViewVisibility(R.id.widget_weather_row, hasWeather ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.widget_weather, hasWeather ? weather.trim() : "");
        Spanned contentSpan = buildContentSpan(content, night, gxt);
        views.setTextViewText(R.id.widget_content, contentSpan);
        views.setTextViewText(R.id.widget_time, diaryDate);

        // ===== 运行时强制设色（修复深色模式被强制反色成黑字）=====
        // 按主题选择配色；gxt 主题标题/导航为 Google 蓝；M3 主题用 M3 颜色角色（primary / onSurface / onSurfaceVariant）
        int primary, body, second;
        if (m3) {
            primary = night ? ThemeColors.nightPrimary(ThemeManager.colorOf(context)) : ThemeColors.primary(ThemeManager.colorOf(context)); // primary（v1.15 跟随主题颜色）
            body = night ? 0xFFE2E2E9 : 0xFF191C20;      // onSurface
            second = night ? 0xFFC4C6D0 : 0xFF44474E;    // onSurfaceVariant
        } else if (gxt) {
            primary = night ? 0xFF8AB4F8 : 0xFF1A73E8;  // 标题：Google 蓝
            body = night ? 0xFFE8EAED : 0xFF202124;      // 正文
            second = night ? 0xFF8B98A5 : 0xFF5F6368;    // 次要文字
        } else {
            primary = night ? NIGHT_PRIMARY : DAY_PRIMARY;
            body = night ? NIGHT_BODY : DAY_BODY;
            second = night ? NIGHT_SECOND : DAY_SECOND;
        }
        views.setInt(R.id.widget_title, "setTextColor", primary);
        views.setInt(R.id.widget_nickname, "setTextColor", (gxt || m3) ? body : primary);
        views.setInt(R.id.widget_content, "setTextColor", body);
        views.setInt(R.id.widget_account, "setTextColor", second);
        views.setInt(R.id.widget_weather, "setTextColor", second);
        views.setInt(R.id.widget_time, "setTextColor", second);
        views.setInt(R.id.widget_like_text, "setTextColor", second);
        views.setInt(R.id.widget_save_text, "setTextColor", second);

        // ===== 全部按钮可交互 =====
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, 0, null));
        views.setOnClickPendingIntent(R.id.widget_back, openApp(context, 1, null));
        views.setOnClickPendingIntent(R.id.widget_title, openApp(context, 2, null));
        views.setOnClickPendingIntent(R.id.widget_profile, openApp(context, 3, null));
        views.setOnClickPendingIntent(R.id.widget_avatar, openApp(context, 4, null));
        views.setOnClickPendingIntent(R.id.widget_body, openApp(context, 5, null));
        views.setOnClickPendingIntent(R.id.widget_content, openApp(context, 6, null));
        views.setOnClickPendingIntent(R.id.widget_weather_row, openApp(context, 7, null));
        views.setOnClickPendingIntent(R.id.widget_time_row, openApp(context, 8, null));

        views.setOnClickPendingIntent(R.id.widget_like, openApp(context, 10, "like"));
        views.setOnClickPendingIntent(R.id.widget_save, openSaveImage(context));
        views.setOnClickPendingIntent(R.id.widget_more, openConfig(context, widgetId));

        mgr.updateAppWidget(widgetId, views);
    }

    // 生成富文本：普通文字用系统默认色；【IMG】占位渲染为灰色「图片信息」
    static Spanned buildContentSpan(String raw, boolean night, boolean gxt) {
        if (raw == null) raw = "";
        String escaped = TextUtils.htmlEncode(raw);
        String imgGray = gxt ? (night ? "#8B98A5" : "#9AA0A6") : (night ? "#8E8E8E" : "#9E9E9E");
        String imgHtml = "<font color='" + imgGray + "'>［图片信息］</font>";
        String html = escaped.replace(IMG_TOKEN, imgHtml);
        html = html.replace("\n", "<br/>");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY);
        } else {
            return Html.fromHtml(html);
        }
    }

    /** 头像位图边长：约 48dp 的 2 倍封顶 200px，避免大位图撑爆 RemoteViews 的 Binder 事务。 */
    private static int avatarPx(Context context) {
        return Math.min(dp(context, 64), 200);
    }

    /** 把任意位图中心裁剪并裁成圆形（抗锯齿），供 RemoteViews 头像使用。 */
    static Bitmap circleCrop(Bitmap src, int sizePx) {
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        float r = sizePx / 2f;
        // 注意：Paint 的 alpha 会乘到 BitmapShader 上。此前底圆用约 12% 不透明度的半透明白色，
        // 导致整张头像被画成半透明、叠在卡片上发灰发淡；底圆与头像都必须完全不透明绘制。
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(0xFFFFFFFF);
        canvas.drawCircle(r, r, r, bg);
        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float scale = Math.max((float) sizePx / src.getWidth(), (float) sizePx / src.getHeight());
        m.setScale(scale, scale);
        m.postTranslate((sizePx - src.getWidth() * scale) / 2f,
                (sizePx - src.getHeight() * scale) / 2f);
        shader.setLocalMatrix(m);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(shader);
        paint.setAlpha(255);
        canvas.drawCircle(r, r, r, paint);
        return out;
    }

    private static int dp(Context context, float v) {
        return (int) (v * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    // 判断系统是否深色模式
    private static boolean isNightMode(Context context) {
        int ui = context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return ui == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
}
