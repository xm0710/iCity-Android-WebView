package com.icity.app;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.ScrollView;

/**
 * v0.49.12：展开编辑面板的弹性下拉容器。
 * 内容已到顶时继续向下拖拽，交给宿主做跟手阻尼、松手下拉收起或弹性回弹。
 */
final class ElasticComposerScroll extends ScrollView {

    interface PullListener {
        void onPullDown(float pullPx);
        void onPullRelease(float pullPx);
        void onPullCancel();
    }

    private PullListener listener;
    private boolean dragging;
    private float downX, downY;
    private float pullPx;
    private final int touchSlop;

    ElasticComposerScroll(Context context) {
        super(context);
        touchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        setOverScrollMode(OVER_SCROLL_NEVER);
        setVerticalScrollBarEnabled(false);
    }

    void setPullListener(PullListener l) {
        this.listener = l;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragging = false;
            pullPx = 0f;
            downX = ev.getX();
            downY = ev.getY();
        } else if (action == MotionEvent.ACTION_MOVE && !dragging) {
            float dx = ev.getX() - downX;
            float dy = ev.getY() - downY;
            if (dy > touchSlop && dy > Math.abs(dx) * 1.25f
                    && !canScrollVertically(-1) && getScrollY() <= 0) {
                dragging = true;
                downY = ev.getY();
                pullPx = 0f;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!dragging) return super.onTouchEvent(ev);
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            pullPx = Math.max(0f, ev.getY() - downY);
            if (listener != null) listener.onPullDown(pullPx);
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean wasDragging = dragging;
            dragging = false;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            if (listener != null) {
                if (action == MotionEvent.ACTION_UP) listener.onPullRelease(pullPx);
                else listener.onPullCancel();
            }
            pullPx = 0f;
            return wasDragging;
        }
        return true;
    }
}