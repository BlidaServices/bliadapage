package rkr.simplekeyboard.inputmethod.latin;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/**
 * A single continuous horizontal strip: page 1 icons sit in [0, W] and page 2 icons sit in
 * [W, 2W], so dragging reveals the next icons immediately adjacent to the current ones.
 * The strip snaps smoothly to either page boundary.
 */
public final class ToolbarPager extends ViewGroup {
    public interface PageListener {
        void onPageChanged(int page);
    }

    private int[] mPage1Ids = new int[0];
    private int[] mPage2Ids = new int[0];
    private int[] mPage3Ids = new int[0];
    private PageListener mListener;
    private final int mTouchSlop;
    private final int mMinFlingVelocity;
    private int mPage = 0;
    private float mOffset = 0f;
    private float mDownX;
    private float mDownY;
    private float mDownOffset;
    private boolean mDragging;
    private ValueAnimator mAnimator;
    private VelocityTracker mVelocity;

    public ToolbarPager(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mMinFlingVelocity = ViewConfiguration.get(context).getScaledMinimumFlingVelocity() * 5;
        setClipChildren(true);
    }

    public void configure(final int[] page1Ids, final int[] page2Ids, final int[] page3Ids,
            final PageListener listener) {
        mPage1Ids = page1Ids != null ? page1Ids : new int[0];
        mPage2Ids = page2Ids != null ? page2Ids : new int[0];
        mPage3Ids = page3Ids != null ? page3Ids : new int[0];
        mListener = listener;
        requestLayout();
    }

    public int getPage() {
        return mPage;
    }

    public void setPage(final int page, final boolean animate) {
        final int target = Math.max(0, Math.min(2, page));
        if (animate) {
            animateToPage(target, 0f);
        } else {
            if (mAnimator != null) { mAnimator.cancel(); mAnimator = null; }
            mPage = target;
            mOffset = target * Math.max(1, getWidth());
            applyTranslations();
        }
    }

    private boolean hasTabs() {
        for (int i = 0; i < getChildCount(); i++) {
            final View c = getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE) {
                final Object tag = c.getTag();
                if ("emoji_tab".equals(tag) || "symbols_tab".equals(tag)) return true;
            }
        }
        return false;
    }

    private int pageOf(final View c) {
        final int id = c.getId();
        for (final int pid : mPage1Ids) if (pid == id) return 0;
        for (final int pid : mPage2Ids) if (pid == id) return 1;
        for (final int pid : mPage3Ids) if (pid == id) return 2;
        return -1;
    }

    private int pageWidth() {
        return Math.max(1, getWidth());
    }

    private void applyTranslations() {
        for (int i = 0; i < getChildCount(); i++) {
            final View c = getChildAt(i);
            if (c != null) c.setTranslationX(-mOffset);
        }
    }

    private void setOffset(final float offset) {
        mOffset = Math.max(0f, Math.min(pageWidth() * 2f, offset));
        applyTranslations();
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);
        final boolean single = hasTabs();
        int count1 = 0, count2 = 0, count3 = 0, countAll = 0;
        for (int i = 0; i < getChildCount(); i++) {
            final View c = getChildAt(i);
            if (c == null || c.getVisibility() == View.GONE) continue;
            if (single) { countAll++; continue; }
            final int page = pageOf(c);
            if (page == 0) count1++;
            else if (page == 1) count2++;
            else if (page == 2) count3++;
            else countAll++;
        }
        for (int i = 0; i < getChildCount(); i++) {
            final View c = getChildAt(i);
            if (c == null || c.getVisibility() == View.GONE) continue;
            final int w;
            if (single) {
                w = Math.max(1, width / Math.max(1, countAll));
            } else {
                final int page = pageOf(c);
                if (page == 0) w = Math.max(1, width / Math.max(1, count1));
                else if (page == 1) w = Math.max(1, width / Math.max(1, count2));
                else if (page == 2) w = Math.max(1, width / Math.max(1, count3));
                else w = Math.max(1, width / Math.max(1, countAll));
            }
            c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(final boolean changed, final int l, final int t, final int r, final int b) {
        final int width = r - l;
        final int height = b - t;
        final boolean single = hasTabs();
        if (single) {
            int x = 0;
            for (int i = 0; i < getChildCount(); i++) {
                final View c = getChildAt(i);
                if (c == null || c.getVisibility() == View.GONE) continue;
                final int cw = c.getMeasuredWidth();
                c.layout(x, 0, x + cw, height);
                x += cw;
            }
            mOffset = 0f;
            applyTranslations();
            return;
        }
        int x1 = 0, x2 = width, x3 = width * 2;
        for (int i = 0; i < getChildCount(); i++) {
            final View c = getChildAt(i);
            if (c == null || c.getVisibility() == View.GONE) continue;
            final int cw = c.getMeasuredWidth();
            final int page = pageOf(c);
            if (page == 0) {
                c.layout(x1, 0, x1 + cw, height);
                x1 += cw;
            } else if (page == 1) {
                c.layout(x2, 0, x2 + cw, height);
                x2 += cw;
            } else if (page == 2) {
                c.layout(x3, 0, x3 + cw, height);
                x3 += cw;
            } else {
                c.layout(x1, 0, x1 + cw, height);
                x1 += cw;
            }
        }
        if (changed && mAnimator == null && !mDragging) {
            mOffset = mPage * width;
        }
        mOffset = Math.max(0f, Math.min(width * 2f, mOffset));
        applyTranslations();
    }

    @Override
    public boolean onInterceptTouchEvent(final MotionEvent ev) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            mDownX = ev.getX();
            mDownY = ev.getY();
            mDownOffset = mOffset;
            mDragging = false;
            if (mAnimator != null) { mAnimator.cancel(); mAnimator = null; }
            if (mVelocity != null) mVelocity.recycle();
            mVelocity = VelocityTracker.obtain();
            mVelocity.addMovement(ev);
            return false;
        }
        if (mVelocity != null) mVelocity.addMovement(ev);
        if (hasTabs()) return false;
        if (action == MotionEvent.ACTION_MOVE) {
            final float dx = ev.getX() - mDownX;
            final float dy = ev.getY() - mDownY;
            if (!mDragging && Math.abs(dx) > mTouchSlop && Math.abs(dx) > Math.abs(dy) * 1.05f) {
                mDragging = true;
                for (int i = 0; i < getChildCount(); i++) {
                    final View c = getChildAt(i);
                    if (c != null) { c.setPressed(false); c.jumpDrawablesToCurrentState(); }
                }
                return true;
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) recycleVelocity();
        return false;
    }

    @Override
    public boolean onTouchEvent(final MotionEvent ev) {
        final int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            mDownX = ev.getX();
            mDownY = ev.getY();
            mDownOffset = mOffset;
            mDragging = true;
            if (mAnimator != null) { mAnimator.cancel(); mAnimator = null; }
            if (mVelocity != null) mVelocity.recycle();
            mVelocity = VelocityTracker.obtain();
            mVelocity.addMovement(ev);
            return true;
        }
        if (mVelocity != null) mVelocity.addMovement(ev);
        if (action == MotionEvent.ACTION_MOVE) {
            if (mDragging) setOffset(mDownOffset - (ev.getX() - mDownX));
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (!mDragging) { recycleVelocity(); return true; }
            mDragging = false;
            float vx = 0f;
            if (mVelocity != null && action == MotionEvent.ACTION_UP) {
                mVelocity.computeCurrentVelocity(1000);
                vx = mVelocity.getXVelocity();
            }
            recycleVelocity();
            final int width = pageWidth();
            int target;
            if (action == MotionEvent.ACTION_UP && Math.abs(vx) > mMinFlingVelocity) {
                target = mPage + (vx < 0 ? 1 : -1);
            } else {
                target = Math.round(mOffset / width);
            }
            target = Math.max(0, Math.min(2, target));
            animateToPage(target, vx);
            return true;
        }
        return super.onTouchEvent(ev);
    }

    private void recycleVelocity() {
        if (mVelocity != null) {
            mVelocity.recycle();
            mVelocity = null;
        }
    }

    private void animateToPage(final int page, final float vx) {
        final int targetX = page * pageWidth();
        if (mAnimator != null) mAnimator.cancel();
        final float dist = Math.min(1f, Math.abs(targetX - mOffset) / (float) pageWidth());
        long duration = (long) (85 + 120 * dist);
        if (Math.abs(vx) > mMinFlingVelocity * 2) duration = Math.max(65, (long) (duration * 0.75));
        mAnimator = ValueAnimator.ofFloat(mOffset, targetX);
        mAnimator.setDuration(duration);
        mAnimator.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        mAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(final ValueAnimator a) {
                setOffset((Float) a.getAnimatedValue());
            }
        });
        mAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(final Animator animation) {
                mPage = page;
                setOffset(pageWidth() * page);
                mAnimator = null;
                if (mListener != null) mListener.onPageChanged(page);
            }
        });
        mAnimator.start();
    }
}
