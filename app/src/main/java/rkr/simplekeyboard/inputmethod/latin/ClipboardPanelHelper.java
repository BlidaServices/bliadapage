package rkr.simplekeyboard.inputmethod.latin;

import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import rkr.simplekeyboard.inputmethod.R;

public final class ClipboardPanelHelper {
    public interface Listener {
        void onPaste(String text);
        void onClose();
    }

    private final Context mContext;
    private final Listener mListener;
    private ClipPager mPager;
    private LinearLayout mCopiesList;
    private LinearLayout mPinnedList;
    private int mBg;
    private int mFg;

    public ClipboardPanelHelper(final Context context, final Listener listener) {
        mContext = context;
        mListener = listener;
    }

    public boolean isPinnedPage() {
        return mPager != null && mPager.getCurrentPage() == 1;
    }

    public View getView() {
        if (mPager != null) return mPager;
        mPager = new ClipPager(mContext);
        mPager.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        mPager.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        mCopiesList = new LinearLayout(mContext);
        mCopiesList.setOrientation(LinearLayout.VERTICAL);
        mCopiesList.setPadding(dp(6), dp(4), dp(6), dp(6));
        mPinnedList = new LinearLayout(mContext);
        mPinnedList.setOrientation(LinearLayout.VERTICAL);
        mPinnedList.setPadding(dp(6), dp(4), dp(6), dp(6));

        final ScrollView copiesScroll = new ScrollView(mContext);
        copiesScroll.setFillViewport(true);
        copiesScroll.addView(mCopiesList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final ScrollView pinnedScroll = new ScrollView(mContext);
        pinnedScroll.setFillViewport(true);
        pinnedScroll.addView(mPinnedList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mPager.addPage(copiesScroll);
        mPager.addPage(pinnedScroll);
        refresh();
        return mPager;
    }

    public void setColors(final int bg, final int fg) {
        mBg = bg;
        mFg = fg;
        if (mPager != null) mPager.setBackgroundColor(bg);
        if (mCopiesList != null) mCopiesList.setBackgroundColor(bg);
        if (mPinnedList != null) mPinnedList.setBackgroundColor(bg);
        refresh();
    }

    public void refresh() {
        if (mPager == null) return;
        final Set<String> pinnedSet = new HashSet<>(ClipboardHistory.loadPinned(mContext));
        fillList(mCopiesList, ClipboardHistory.load(mContext), false, pinnedSet);
        fillList(mPinnedList, new ArrayList<>(pinnedSet), true, pinnedSet);
    }

    private void fillList(final LinearLayout list, final List<String> items, final boolean pinnedPage, final Set<String> pinnedSet) {
        if (list == null) return;
        list.removeAllViews();
        if (items.isEmpty()) {
            final TextView empty = new TextView(mContext);
            empty.setText(R.string.clipboard_history_empty);
            empty.setTextColor(mFg);
            empty.setPadding(dp(8), dp(16), dp(8), dp(8));
            list.addView(empty);
            return;
        }
        final List<String> unique = new ArrayList<>(new LinkedHashSet<>(items));
        for (int i = 0; i < unique.size(); i += 2) {
            final LinearLayout row = new LinearLayout(mContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(makeItem(unique.get(i), pinnedPage, pinnedSet.contains(unique.get(i))));
            if (i + 1 < unique.size()) row.addView(makeItem(unique.get(i + 1), pinnedPage, pinnedSet.contains(unique.get(i + 1))));
            else row.addView(new View(mContext), new LinearLayout.LayoutParams(0, 1, 1f));
            list.addView(row);
        }
    }

    private View makeItem(final String text, final boolean pinnedPage, final boolean pinned) {
        final LinearLayout card = new LinearLayout(mContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.setBackgroundColor(blend(mBg, mFg, 0.08f));

        final TextView tv = new TextView(mContext);
        tv.setTextColor(mFg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        final String preview = preview(text);
        final boolean longText = text.length() > 90 || text.split("\n").length > 2;
        tv.setText(longText ? preview : text);
        tv.setMaxLines(longText ? 4 : 6);
        card.addView(tv);

        final LinearLayout actions = new LinearLayout(mContext);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, dp(4), 0, 0);

        if (longText) {
            final TextView more = new TextView(mContext);
            more.setText("Read more");
            more.setTextColor(mFg);
            more.setAlpha(0.75f);
            more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            more.setPadding(0, dp(4), dp(6), dp(4));
            more.setSingleLine(true);
            final boolean[] expanded = {false};
            more.setOnClickListener(v -> {
                expanded[0] = !expanded[0];
                tv.setMaxLines(expanded[0] ? 1000 : 4);
                tv.setText(expanded[0] ? text : preview);
                more.setText(expanded[0] ? "Show less" : "Read more");
            });
            actions.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        actions.addView(new View(mContext), new LinearLayout.LayoutParams(0, 1, 1f));

        final android.widget.ImageView copyBtn = new android.widget.ImageView(mContext);
        copyBtn.setImageResource(R.drawable.ic_material_content_copy);
        copyBtn.setColorFilter(mFg);
        copyBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        copyBtn.setOnClickListener(v -> {
            try {
                final ClipboardManager cm = (ClipboardManager) mContext.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
                Toast.makeText(mContext, R.string.toolbar_copy, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        });
        actions.addView(copyBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        final android.widget.ImageView pinBtn = new android.widget.ImageView(mContext);
        pinBtn.setImageResource(R.drawable.ic_material_push_pin);
        pinBtn.setColorFilter(mFg);
        pinBtn.setAlpha(pinned ? 1.0f : 0.45f);
        pinBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        pinBtn.setOnClickListener(v -> {
            ClipboardHistory.togglePin(mContext, text);
            refresh();
        });
        actions.addView(pinBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        final android.widget.ImageView delBtn = new android.widget.ImageView(mContext);
        delBtn.setImageResource(R.drawable.ic_delete);
        delBtn.setColorFilter(mFg);
        delBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        delBtn.setOnClickListener(v -> {
            if (pinnedPage) ClipboardHistory.removePinned(mContext, text);
            else ClipboardHistory.removeHistory(mContext, text);
            refresh();
        });
        actions.addView(delBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        card.addView(actions);
        card.setOnClickListener(v -> mListener.onPaste(text));

        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        card.setLayoutParams(lp);
        return card;
    }

    private String preview(final String text) {
        String t = text.replace('\n', ' ').trim();
        if (t.length() > 120) t = t.substring(0, 120) + "...";
        return t;
    }

    private int blend(final int bg, final int fg, final float a) {
        final int r = Math.round(((bg >> 16) & 0xff) * (1 - a) + ((fg >> 16) & 0xff) * a);
        final int g = Math.round(((bg >> 8) & 0xff) * (1 - a) + ((fg >> 8) & 0xff) * a);
        final int b = Math.round((bg & 0xff) * (1 - a) + (fg & 0xff) * a);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private int dp(final int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, mContext.getResources().getDisplayMetrics()));
    }

    /** Lightweight two-page horizontal pager: drag follows the finger, snaps smoothly. */
    private static final class ClipPager extends ViewGroup {
        private final List<View> mPages = new ArrayList<>();
        private final int mTouchSlop;
        private int mCurrentPage = 0;
        private float mDownX;
        private float mDownY;
        private int mDownScrollX;
        private boolean mDragging;
        private ValueAnimator mAnimator;

        ClipPager(final Context context) {
            super(context);
            mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            setClipChildren(true);
        }

        void addPage(final View page) {
            mPages.add(page);
            addView(page);
        }

        int getCurrentPage() {
            return mCurrentPage;
        }

        private int maxScroll() {
            return Math.max(0, (mPages.size() - 1) * getWidth());
        }

        @Override
        protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            final int height = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(width, height);
            final int cw = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
            final int ch = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
            for (final View page : mPages) {
                page.measure(cw, ch);
            }
        }

        @Override
        protected void onLayout(final boolean changed, final int l, final int t, final int r, final int b) {
            final int width = r - l;
            final int height = b - t;
            for (int i = 0; i < mPages.size(); i++) {
                mPages.get(i).layout(i * width, 0, (i + 1) * width, height);
            }
            if (changed && mAnimator == null && !mDragging) {
                scrollTo(mCurrentPage * width, 0);
            }
        }

        @Override
        public boolean onInterceptTouchEvent(final MotionEvent ev) {
            final int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                mDownX = ev.getX();
                mDownY = ev.getY();
                mDragging = false;
                if (mAnimator != null) {
                    mAnimator.cancel();
                    mAnimator = null;
                }
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                final float dx = ev.getX() - mDownX;
                final float dy = ev.getY() - mDownY;
                if (!mDragging && Math.abs(dx) > mTouchSlop && Math.abs(dx) > Math.abs(dy) * 1.1f) {
                    mDragging = true;
                    // Re-anchor so the drag starts from the current position without a jump.
                    mDownX = ev.getX();
                    mDownScrollX = getScrollX();
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(final MotionEvent ev) {
            final int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                mDownX = ev.getX();
                mDownY = ev.getY();
                mDownScrollX = getScrollX();
                mDragging = true;
                if (mAnimator != null) {
                    mAnimator.cancel();
                    mAnimator = null;
                }
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                final float dx = ev.getX() - mDownX;
                int target = mDownScrollX - Math.round(dx);
                target = Math.max(0, Math.min(maxScroll(), target));
                scrollTo(target, 0);
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mDragging = false;
                final float dx = ev.getX() - mDownX;
                final int width = Math.max(1, getWidth());
                int target = mCurrentPage;
                if (action == MotionEvent.ACTION_UP) {
                    if (dx < -width * 0.18f) target = Math.min(mPages.size() - 1, mCurrentPage + 1);
                    else if (dx > width * 0.18f) target = Math.max(0, mCurrentPage - 1);
                }
                animateToPage(target);
                return true;
            }
            return super.onTouchEvent(ev);
        }

        private void animateToPage(final int page) {
            final int targetX = page * getWidth();
            if (mAnimator != null) {
                mAnimator.cancel();
            }
            mAnimator = ValueAnimator.ofInt(getScrollX(), targetX);
            mAnimator.setDuration(220);
            mAnimator.setInterpolator(new DecelerateInterpolator());
            mAnimator.addUpdateListener(a -> scrollTo((Integer) a.getAnimatedValue(), 0));
            mAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(final android.animation.Animator animation) {
                    mCurrentPage = page;
                    scrollTo(targetX, 0);
                    mAnimator = null;
                }
            });
            mAnimator.start();
        }
    }
}
