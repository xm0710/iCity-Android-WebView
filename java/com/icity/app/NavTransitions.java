package com.icity.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

/**
 * 统一导航转场（只处理页面切换，不含业务逻辑）。
 *
 * 规则（v1.6 整页并排滑动）：
 * - 推进（push）：新页从右侧整页宽度滑入，旧页同步向左整页移出，两页动画期间横向并排；
 * - 返回（pop）：完全反向（当前页向右移出、上一页从左侧滑回），同样两页并排；
 * - 全程位移为整页宽度，透明度保持 1，不做淡入淡出、缩放或叠加遮罩；280ms FastOutSlowIn；
 * - 方向按页面深度统一判断（v1.7）：首页 0 < 日记 1 < 设置/日记详情 2 < 设置子页 3；
 *   目标深度 >= 来源深度 = 前进（同深度按前进），更浅 = 返回反向；不再靠调用点各自决定；
 * - 越过已有页面回根（首页/日记/网页版编辑/查看原帖）：按上述深度比较选方向（均更浅 → pop）；
 * - 系统「移除动画」/ 动画比例 0：改为 120ms 淡入淡出或直接切换；
 * - 转场锁：约 320ms 内忽略重复前进点击，避免堆叠多个 Activity。
 */
public final class NavTransitions {

    public static final long DURATION_MS = 280L;
    public static final long FADE_MS = 120L;
    public static final long PUSH_LOCK_MS = 320L;

    public static final int TAB_HOME = 0;
    public static final int TAB_DIARY = 1;
    public static final int TAB_SETTINGS = 2;

    private static long lastPushAt = 0L;

    /** 活跃页面栈（弱引用）：只用于返回手势时找到当前页下面那一页并同步驱动它并排滑入。 */
    private static final ArrayList<WeakReference<Activity>> LIVE = new ArrayList<>();

    private NavTransitions() {
    }

    static void onActivityResumed(Activity activity) {
        synchronized (LIVE) {
            removeLocked(activity);
            LIVE.add(new WeakReference<>(activity));
        }
    }

    static void onActivityDestroyed(Activity activity) {
        synchronized (LIVE) {
            removeLocked(activity);
        }
    }

    private static void removeLocked(Activity activity) {
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            Activity a = LIVE.get(i).get();
            if (a == null || a == activity) LIVE.remove(i);
        }
    }

    /** 返回手势要并排滑入的上一页（当前页在栈中下面那一页）；没有则返回 null。 */
    static Activity previousOf(Activity activity) {
        synchronized (LIVE) {
            int idx = -1;
            for (int i = LIVE.size() - 1; i >= 0; i--) {
                if (LIVE.get(i).get() == activity) {
                    idx = i;
                    break;
                }
            }
            if (idx < 0) return null;
            for (int i = idx - 1; i >= 0; i--) {
                Activity a = LIVE.get(i).get();
                if (a != null && !a.isFinishing() && !a.isDestroyed()) return a;
            }
            return null;
        }
    }

    /** 系统「移除动画」或动画比例被设为 0 时返回 true（优先读应用动画比例）。 */
    public static boolean isReducedMotion(Context c) {
        try {
            float anim = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (anim == 0f) return true;
            float trans = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.TRANSITION_ANIMATION_SCALE, 1f);
            return trans == 0f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 页面深度（单一方向依据）：首页 0 < 日记 1 < 设置 / 日记详情 2 < 设置子页 3。
     * 与底栏顺序（首页 < 日记 < 设置）一致；同深度按前进处理；未知页面返回 -1（按前进处理）。
     */
    public static int depthOf(Activity activity) {
        return activity == null ? -1 : depthOfName(activity.getClass().getName());
    }

    static int depthOfIntent(Intent intent) {
        if (intent == null || intent.getComponent() == null) return -1;
        return depthOfName(intent.getComponent().getClassName());
    }

    static int depthOfName(String className) {
        if (className == null) return -1;
        if (className.equals(MainActivity.class.getName())) return 0;
        if (className.equals(DiaryActivity.class.getName())) return 1;
        if (className.equals(AppSettingsActivity.class.getName())
                || className.equals(DiaryDetailActivity.class.getName())) return 2;
        if (className.equals(ProfileEditActivity.class.getName())
                || className.equals(AppInfoActivity.class.getName())
                || className.equals(LicenseActivity.class.getName())
                || className.equals(WidgetConfigActivity.class.getName())) return 3;
        return -1;
    }

    /** 目标页深度 >= 当前页深度 = 前进（同深度按前进）；更浅 = 返回反向；未知页面按前进。 */
    public static boolean isForward(Activity from, Intent intent) {
        int fromDepth = depthOf(from);
        int targetDepth = depthOfIntent(intent);
        if (fromDepth < 0 || targetDepth < 0) return true;
        return targetDepth >= fromDepth;
    }

    private static int enterAnim(Activity from, Intent intent, boolean reduced) {
        if (reduced) return R.anim.nav_fade_in;
        return isForward(from, intent) ? R.anim.nav_push_in : R.anim.nav_pop_in;
    }

    private static int exitAnim(Activity from, Intent intent, boolean reduced) {
        if (reduced) return R.anim.nav_fade_out;
        return isForward(from, intent) ? R.anim.nav_push_out : R.anim.nav_pop_out;
    }

    /** 普通推进：保留上一页在栈内（如首页 → 设置 / 首页 → 日记 / 一级 → 二级）。 */
    public static boolean push(Activity from, Intent intent) {
        return doForward(from, intent, false);
    }

    /** 推进并结束当前页（如日记 → 设置，或同层前进且不保留旧页）。 */
    public static boolean pushAndFinish(Activity from, Intent intent) {
        return doForward(from, intent, true);
    }

    private static boolean doForward(Activity from, Intent intent, boolean finishFrom) {
        long now = SystemClock.uptimeMillis();
        if (now - lastPushAt < PUSH_LOCK_MS) return false;
        lastPushAt = now;
        boolean reduced = isReducedMotion(from);
        int enter = enterAnim(from, intent, reduced);
        int exit = exitAnim(from, intent, reduced);
        if (Build.VERSION.SDK_INT >= 34) {
            NavApi34.overrideOpen(from, enter, exit);
            from.startActivity(intent);
        } else {
            from.startActivity(intent);
            //noinspection deprecation
            from.overridePendingTransition(enter, exit);
        }
        if (finishFrom) from.finish();
        return true;
    }

    /** 返回 / 向左切 tab / 二级返回：完全镜像执行 pop 动画并关闭当前页。 */
    public static void pop(Activity activity) {
        boolean reduced = isReducedMotion(activity);
        int enter = reduced ? R.anim.nav_fade_in : R.anim.nav_pop_in;
        int exit = reduced ? R.anim.nav_fade_out : R.anim.nav_pop_out;
        if (Build.VERSION.SDK_INT >= 34) {
            NavApi34.overrideClose(activity, enter, exit);
            activity.finish();
        } else {
            activity.finish();
            //noinspection deprecation
            activity.overridePendingTransition(enter, exit);
        }
    }

    /**
     * 回到根页 / 向左切到已存在的底栏页（首页 ↔ 日记 ↔ 设置、查看原帖、网页版编辑）：
     * 启动语义仍用 CLEAR_TOP|SINGLE_TOP，动画方向同样交给深度比较（这些目标都更浅 → pop 反向）。
     */
    public static boolean backToRoot(Activity from, Intent intent) {
        long now = SystemClock.uptimeMillis();
        if (now - lastPushAt < PUSH_LOCK_MS) return false;
        lastPushAt = now;
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        boolean reduced = isReducedMotion(from);
        int enter = enterAnim(from, intent, reduced);
        int exit = exitAnim(from, intent, reduced);
        if (Build.VERSION.SDK_INT >= 34) {
            NavApi34.overrideOpen(from, enter, exit);
            from.startActivity(intent);
        } else {
            from.startActivity(intent);
            //noinspection deprecation
            from.overridePendingTransition(enter, exit);
        }
        from.finish();
        return true;
    }

    /** 返回手势已把页面带到终点：直接关闭，不再重播关闭动画。 */
    public static void finishWithoutTransition(Activity activity) {
        if (Build.VERSION.SDK_INT >= 34) NavApi34.finishNoAnimation(activity);
        else {
            activity.finish();
            //noinspection deprecation
            activity.overridePendingTransition(0, 0);
        }
    }

    /** 安装返回处理器（API 34+ 带手势进度，API 33 仅回调，旧系统走 onBackPressed）。 */
    public static void installBack(Activity activity, NavBack handler) {
        if (Build.VERSION.SDK_INT >= 34) {
            NavApi34.registerBack(activity, handler);
        } else if (Build.VERSION.SDK_INT >= 33) {
            NavApi33.registerBack(activity, handler);
        }
    }
}
