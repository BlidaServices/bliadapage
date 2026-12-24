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
    private LinearLayout mRoot;
    private ClipPager mPager;
    private LinearLayout mCopiesList;
    private LinearLayout mPinnedList;
    private TextView mAbcButton;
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
        if (mRoot != null) return mRoot;
        mRoot = new LinearLayout(mContext);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        mRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        mPager = new ClipPager(mContext);
        mPager.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        mCopiesList = new LinearLayout(mContext);
        mCopiesList.setOrientation(LinearLayout.VERTICAL);
        mCopiesList.setPadding(dp(2), dp(2), dp(2), dp(4));
        mPinnedList = new LinearLayout(mContext);
        mPinnedList.setOrientation(LinearLayout.VERTICAL);
        mPinnedList.setPadding(dp(2), dp(2), dp(2), dp(4));

        final ScrollView copiesScroll = new ScrollView(mContext);
        copiesScroll.setFillViewport(true);
        copiesScroll.addView(mCopiesList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final ScrollView pinnedScroll = new ScrollView(mContext);
        pinnedScroll.setFillViewport(true);
        pinnedScroll.addView(mPinnedList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mPager.addPage(copiesScroll);
        mPager.addPage(pinnedScroll);
        mRoot.addView(mPager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final LinearLayout bottom = new LinearLayout(mContext);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bottom.setPadding(dp(8), dp(2), dp(8), dp(4));
        mAbcButton = new TextView(mContext);
        mAbcButton.setText("ABC");
        mAbcButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        mAbcButton.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        mAbcButton.setPadding(dp(12), dp(8), dp(12), dp(8));
        mAbcButton.setClickable(true);
        mAbcButton.setOnClickListener(v -> mListener.onClose());
        bottom.addView(mAbcButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mRoot.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        refresh();
        return mRoot;
    }

    public void setColors(final int bg, final int fg) {
        mBg = bg;
        mFg = fg;
        if (mRoot != null) mRoot.setBackgroundColor(bg);
        if (mPager != null) mPager.setBackgroundColor(bg);
        if (mCopiesList != null) mCopiesList.setBackgroundColor(bg);
        if (mPinnedList != null) mPinnedList.setBackgroundColor(bg);
        if (mAbcButton != null) mAbcButton.setTextColor(fg);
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
        // Staggered two-column (masonry) layout: each card is sized to its own text and
        // placed in the shorter column, so short cards do not leave gaps next to tall ones.
        final LinearLayout columns = new LinearLayout(mContext);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final LinearLayout colLeft = new LinearLayout(mContext);
        colLeft.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout colRight = new LinearLayout(mContext);
        colRight.setOrientation(LinearLayout.VERTICAL);
        columns.addView(colLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        columns.addView(colRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        list.addView(columns);

        int leftHeight = 0;
        int rightHeight = 0;
        for (final String text : unique) {
            final View card = makeItem(text, pinnedPage, pinnedSet.contains(text));
            final int est = estimateCardHeight(text);
            if (leftHeight <= rightHeight) {
                colLeft.addView(card);
                leftHeight += est;
            } else {
                colRight.addView(card);
                rightHeight += est;
            }
        }
    }

    private int estimateCardHeight(final String text) {
        final int charsPerLine = 20;
        int lines = 0;
        final String[] parts = text.split("\n", -1);
        final boolean longText = text.length() > 90 || parts.length > 2;
        if (longText) {
            lines = Math.min(4, Math.max(1, preview(text).length() / charsPerLine + 1));
        } else {
            for (final String part : parts) {
                lines += Math.max(1, part.length() / charsPerLine + 1);
            }
            lines = Math.min(lines, 6);
        }
        return dp(48) + lines * dp(18);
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

        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(2), dp(1), dp(2), dp(1));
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

    /** Lightweight two-page horizontal pager: GPU-composited pages, 1:1 finger tracking, fast fling. */
    private static final class ClipPager extends ViewGroup {
        private final List<View> mPages = new ArrayList<>();
        private final int mTouchSlop;
        private final int mMinFlingVelocity;
        private int mCurrentPage = 0;
        private float mDownX;
        private float mDownY;
        private float mDownOffset;
        private float mOffset = 0f;
        private boolean mDragging;
        private ValueAnimator mAnimator;
        private android.view.VelocityTracker mVelocity;
        private boolean mLayersEnabled;
        private final Runnable mClearLayers = new Runnable() {
            @Override public void run() {
                if (mDragging || mAnimator != null || !mLayersEnabled) return;
                mLayersEnabled = false;
                for (final View page : mPages) {
                    page.setLayerType(View.LAYER_TYPE_NONE, null);
                }
            }
        };

        ClipPager(final Context context) {
            super(context);
            mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            mMinFlingVelocity = ViewConfiguration.get(context).getScaledMinimumFlingVelocity() * 6;
            setClipChildren(true);
        }

        void addPage(final View page) {
            mPages.add(page);
            addView(page);
        }

        int getCurrentPage() {
            return mCurrentPage;
        }

        private int pageWidth() {
            return Math.max(1, getWidth());
        }

        private void enableLayers() {
            if (mLayersEnabled) return;
            mLayersEnabled = true;
            removeCallbacks(mClearLayers);
            for (final View page : mPages) {
                page.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            }
        }

        private void scheduleClearLayers() {
            removeCallbacks(mClearLayers);
            postDelayed(mClearLayers, 120);
        }

        private void applyTranslations() {
            final int width = pageWidth();
            for (int i = 0; i < mPages.size(); i++) {
                mPages.get(i).setTranslationX(i * width - mOffset);
            }
        }

        private void setOffset(final float offset) {
            final float max = Math.max(0, (mPages.size() - 1) * pageWidth());
            mOffset = Math.max(0f, Math.min(max, offset));
            applyTranslations();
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
            for (final View page : mPages) {
                page.layout(0, 0, width, height);
            }
            if (changed && mAnimator == null && !mDragging) {
                mOffset = mCurrentPage * width;
            }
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
                if (mAnimator != null) {
                    mAnimator.cancel();
                    mAnimator = null;
                }
                if (mVelocity != null) mVelocity.recycle();
                mVelocity = android.view.VelocityTracker.obtain();
                mVelocity.addMovement(ev);
                return false;
            }
            if (mVelocity != null) mVelocity.addMovement(ev);
            if (action == MotionEvent.ACTION_MOVE) {
                final float dx = ev.getX() - mDownX;
                final float dy = ev.getY() - mDownY;
                if (!mDragging && Math.abs(dx) > mTouchSlop && Math.abs(dx) > Math.abs(dy) * 1.05f) {
                    mDragging = true;
                    enableLayers();
                    return true;
                }
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                recycleVelocity();
            }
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
                if (mAnimator != null) {
                    mAnimator.cancel();
                    mAnimator = null;
                }
                if (mVelocity != null) mVelocity.recycle();
                mVelocity = android.view.VelocityTracker.obtain();
                mVelocity.addMovement(ev);
                enableLayers();
                return true;
            }
            if (mVelocity != null) mVelocity.addMovement(ev);
            if (action == MotionEvent.ACTION_MOVE) {
                if (mDragging) {
                    setOffset(mDownOffset - (ev.getX() - mDownX));
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (!mDragging) {
                    recycleVelocity();
                    return true;
                }
                mDragging = false;
                float vx = 0f;
                if (mVelocity != null && action == MotionEvent.ACTION_UP) {
                    mVelocity.computeCurrentVelocity(1000);
                    vx = mVelocity.getXVelocity();
                }
                recycleVelocity();
                final int width = pageWidth();
                final int maxPage = mPages.size() - 1;
                int target;
                if (action == MotionEvent.ACTION_UP && Math.abs(vx) > mMinFlingVelocity) {
                    target = mCurrentPage + (vx < 0 ? 1 : -1);
                } else {
                    target = Math.round(mOffset / width);
                }
                target = Math.max(0, Math.min(maxPage, target));
                animateToPage(target);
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

        private void animateToPage(final int page) {
            final int targetX = page * pageWidth();
            if (mAnimator != null) {
                mAnimator.cancel();
            }
            final float dist = Math.min(1f, Math.abs(targetX - mOffset) / (float) pageWidth());
            final long duration = (long) (95 + 130 * dist);
            mAnimator = ValueAnimator.ofFloat(mOffset, targetX);
            mAnimator.setDuration(duration);
            mAnimator.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
            mAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(final ValueAnimator a) {
                    setOffset((Float) a.getAnimatedValue());
                }
            });
            mAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(final android.animation.Animator animation) {
                    mCurrentPage = page;
                    setOffset(pageWidth() * page);
                    mAnimator = null;
                    scheduleClearLayers();
                }
            });
            mAnimator.start();
        }
    }
}
