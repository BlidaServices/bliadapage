package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import rkr.simplekeyboard.inputmethod.R;

public final class SymbolsPanelHelper {
    public interface Listener {
        void onSymbol(String symbol);
        void onDelete();
        void onDeleteDown();
        void onDeleteUp();
        void onDeleteSwipe(int steps);
        void onDeleteSwipeRelease();
        void onBack();
    }

    private static final int[] CAT_ICONS = {R.drawable.ic_symcat_lines, R.drawable.ic_symcat_shade, R.drawable.ic_symcat_blocks, R.drawable.ic_symcat_blocks2, R.drawable.ic_symcat_blocks3, R.drawable.ic_symcat_quads, R.drawable.ic_symcat_corners, R.drawable.ic_symcat_triup, R.drawable.ic_symcat_tridown, R.drawable.ic_symcat_triquad, R.drawable.ic_symcat_triang, R.drawable.ic_symcat_circles, R.drawable.ic_symcat_circles2, R.drawable.ic_symcat_circles3, R.drawable.ic_symcat_circles4, R.drawable.ic_symcat_diamonds, R.drawable.ic_symcat_poly, R.drawable.ic_symcat_frames, R.drawable.ic_symcat_stars, R.drawable.ic_symcat_stars2, R.drawable.ic_symcat_brack1, R.drawable.ic_symcat_brack2, R.drawable.ic_symcat_brack3, R.drawable.ic_symcat_arr1, R.drawable.ic_symcat_arr2, R.drawable.ic_symcat_arr3, R.drawable.ic_symcat_arr4, R.drawable.ic_symcat_arr5, R.drawable.ic_symcat_arr6, R.drawable.ic_symcat_arr7, R.drawable.ic_symcat_arr8, R.drawable.ic_symcat_arr9, R.drawable.ic_symcat_arr10, R.drawable.ic_symcat_arr11, R.drawable.ic_symcat_arr12, R.drawable.ic_symcat_arr13, R.drawable.ic_symcat_arr14, R.drawable.ic_symcat_arr15, R.drawable.ic_symcat_arr16, R.drawable.ic_symcat_arr17, R.drawable.ic_symcat_arr18, R.drawable.ic_symcat_check, R.drawable.ic_symcat_xmark};
    private static final String[] CAT_KEYS = {"lines", "shade", "blocks", "blocks2", "blocks3", "quads", "corners", "triup", "tridown", "triquad", "triang", "circles", "circles2", "circles3", "circles4", "diamonds", "poly", "frames", "stars", "stars2", "brack1", "brack2", "brack3", "arr1", "arr2", "arr3", "arr4", "arr5", "arr6", "arr7", "arr8", "arr9", "arr10", "arr11", "arr12", "arr13", "arr14", "arr15", "arr16", "arr17", "arr18", "check", "xmark"};
    private static final String[][] CATEGORIES = {
        {"▀", "▁", "▂", "▃", "▄", "▅", "▆", "▇", "█", "▉", "▊", "▋", "▌", "▍", "▎", "▏", "▐"},
        {"░", "▒", "▓"},
        {"▢", "▣", "▤", "▥", "▦", "▧", "▨", "▩", "▪", "▫", "▬", "▭", "▮", "▯", "□", "■"},
        {"⊞", "⊟", "⊠", "⊡"},
        {"◘", "◙", "◚", "◛", "◧", "◨", "◩", "◪", "◫", "❏", "❐", "❑", "❒", "❘", "❙", "❚"},
        {"▖", "▗", "▘", "▙", "▚", "▛", "▜", "▝", "▞", "▟"},
        {"◰", "◱", "◲", "◳"},
        {"⊿", "▲", "△", "▴", "▵", "▶", "▷", "▸", "▹", "►", "▻"},
        {"▼", "▽", "▾", "▿", "◀", "◁", "◂", "◃", "◄", "◅"},
        {"◢", "◣", "◤", "◥"},
        {"◬", "◭", "◮", "◸", "◹", "◺", "◿"},
        {"◉", "○", "◌", "◍", "◎", "●"},
        {"◐", "◑", "◒", "◓", "◔", "◕", "◖", "◗"},
        {"◦", "◯", "◴", "◵", "◶", "◷", "❍"},
        {"⭕", "Ⓞ", "ⓞ"},
        {"◊", "⟠", "⧫", "⋄", "◆", "◇", "◈", "❖"},
        {"⬟", "⬠", "⭓", "⭔", "⬬", "⬭", "⬮", "⬯", "⬢", "⬡", "⬣"},
        {"⎔", "⎚", "▰", "▱"},
        {"★", "☆", "✦", "✧", "✩", "✪", "✫", "✬", "✭", "✮", "✯", "✰", "⚝"},
        {"⋆", "⭑", "⭒", "⟡", "⟢", "⟣", "⊹", "⌑", "⍟", "❂", "⍣"},
        {"❬", "❭", "❮", "❯", "❰", "❱"},
        {"〈", "〉", "‹", "›", "«", "»", "⌃", "⌄", "⌵"},
        {"⌢", "⌣", "⎴", "⏜", "⏝", "⏞", "⏟", "⏠", "⏡"},
        {"↓", "↔", "←", "→", "↑", "⍇", "⍈", "⍐", "⍗", "⇫", "⇬", "⇭", "⇮", "⇯", "⇰", "⇱", "⇲", "⇳", "⇴", "⇵"},
        {"↠", "↡", "↢", "↣", "↤", "↥", "↦", "↧", "↨", "↩", "↪", "↫", "↬", "↭", "↮", "↯", "↰", "↱", "↲", "↳"},
        {"⬎", "⬏", "⬐", "⬑", "⬱", "⬳", "⬸", "⬿", "⭅", "⭆", "↕", "↖", "↗", "↘", "↙", "↚", "↛", "↜", "↝", "↞", "↟"},
        {"⇇", "⇈", "⇉", "⇊", "⇋", "⇌", "⇍", "⇎", "⇏", "⇕", "⇖", "⇗", "⇘", "⇙", "⇚", "⇛", "⇜", "⇝", "⇞", "⇟"},
        {"⇶", "⇷", "⇸", "⇹", "⇺", "⇻", "⇼", "⇽", "⇾", "⇿", "⇐", "⇑", "⇒", "⇓", "⇔", "⬀", "⬁", "⬂"},
        {"➙", "➚", "➛", "➜", "➝", "➞", "➟", "➠", "➡", "➢", "➣", "➤", "➥", "➦", "➧", "➨", "➩", "➪", "➫", "➬"},
        {"➭", "➮", "➯", "➱", "➲", "➳", "➴", "➵", "➶", "➷", "➸", "➹", "➺", "➻", "➼", "➽", "➾", "⤴", "⤵", "↵"},
        {"⬅", "⬆", "⬇", "⮕", "⬈", "⬉", "⬊", "⬋", "⬌", "⬍", "⭠", "⭡", "⭢", "⭣", "⭤", "⭥", "⮂", "⮃", "⮐", "⮑"},
        {"↴", "↶", "↷", "↸", "↹", "↺", "↻", "⟲", "⟳", "↼", "↽", "↾", "↿", "⇀", "⇁", "⇂", "⇃", "⇄", "⇅", "⇆"},
        {"⤄", "⤅", "⤆", "⤇", "⤈", "⤉", "⤊", "⤋", "⤌", "⤍", "⤎", "⤏", "⤐", "⤑", "⤒", "⤓", "⤔", "⤕", "⤖", "⤗"},
        {"⤘", "⤙", "⤚", "⤛", "⤜", "⤝", "⤞", "⤟", "⤠", "⤡", "⤢", "⤣", "⤤", "⤥", "⤦", "⤧", "⤨", "⤩", "⤪", "⤫"},
        {"⤬", "⤭", "⤮", "⤯", "⤰", "⤱", "⤲", "⤳", "⤶", "⤷", "⤸", "⤹", "⤺", "⤻", "⤼", "⤽", "⤾", "⤿", "⥀"},
        {"⥁", "⥂", "⥃", "⥄", "⥅", "⥆", "⥇", "⥈", "⥉", "⥊", "⥋", "⥌", "⥍", "⥎", "⥏", "⥐", "⥑", "⥒", "⥓"},
        {"⥔", "⥕", "⥖", "⥗", "⥘", "⥙", "⥚", "⥛", "⥜", "⥝", "⥞", "⥟", "⥠", "⥡", "⥢", "⥣", "⥤", "⥥", "⥦"},
        {"⥧", "⥨", "⥩", "⥪", "⥫", "⥬", "⥭", "⥮", "⥯", "⥰", "⥱", "⥲", "⥳", "⥴", "⥵", "⥶", "⥷", "⥸", "⥹"},
        {"⥺", "⥻", "⥼", "⥽", "⥾", "⥿"},
        {"⬃", "⬄", "⟰", "⟱", "⟴", "⟵", "⟶", "⟷", "⟸", "⟹", "⟺", "⟻", "⟼", "⟽", "⟾", "⟿", "⤀", "⤁", "⤂", "⤃"},
        {"⇠", "⇡", "⇢", "⇣", "⇤", "⇥", "⇦", "⇧", "⇨", "⇩", "⇪", "⌅", "⌆", "⌤", "☇", "☈", "➔", "➘"},
        {"✓", "✔", "✖", "✗", "✘", "⍻", "☐", "☑", "☒"},
        {"☓", "✕", "Χ", "χ", "ᚷ", "Ⓧ"}
    };

    private final Context mContext;
    private final Listener mListener;
    private LinearLayout mRoot;
    private GridView mGrid;
    private LinearLayout mTabsRow;
    private int mCategoryIndex = 0;

    public SymbolsPanelHelper(final Context context, final Listener listener) {
        mContext = context;
        mListener = listener;
    }

    public View getView() {
        if (mRoot != null) return mRoot;
        mRoot = new LinearLayout(mContext);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        mRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        final HorizontalScrollView tabsScroll = new HorizontalScrollView(mContext);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsScroll.setFillViewport(false);
        mTabsRow = new LinearLayout(mContext);
        mTabsRow.setOrientation(LinearLayout.HORIZONTAL);
        mTabsRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        mTabsRow.setGravity(Gravity.CENTER_VERTICAL);
        mTabsRow.setPadding(dp(4), dp(2), dp(4), dp(2));
        tabsScroll.addView(mTabsRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mRoot.addView(tabsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

        mGrid = new GridView(mContext);
        mGrid.setNumColumns(8);
        mGrid.setVerticalSpacing(dp(4));
        mGrid.setHorizontalSpacing(dp(2));
        mGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        mGrid.setGravity(Gravity.CENTER);
        mGrid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        mRoot.addView(mGrid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final LinearLayout bottom = new LinearLayout(mContext);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bottom.setPadding(dp(2), dp(1), dp(2), dp(1));

        final Button abc = new Button(mContext);
        abc.setText("ABC");
        abc.setAllCaps(false);
        abc.setMinWidth(dp(52));
        abc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { mListener.onBack(); }
        });
        final LinearLayout.LayoutParams abcLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        abcLp.setMargins(dp(2), dp(1), dp(2), dp(1));
        bottom.addView(abc, abcLp);

        final View spacer = new View(mContext);
        bottom.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        final TextView del = new TextView(mContext);
        del.setText("⌫");
        del.setGravity(Gravity.CENTER);
        del.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        del.setMinWidth(dp(52));
        del.setPadding(dp(8), dp(4), dp(8), dp(4));
        del.setClickable(true);
        del.setLongClickable(true);
        del.setOnTouchListener(new android.view.View.OnTouchListener() {
            private final android.os.Handler h = new android.os.Handler();
            private boolean repeating = false;
            private boolean swiping = false;
            private float downX = 0f;
            private float downY = 0f;
            private int lastSteps = 0;
            private static final int SWIPE_SLOP_DP = 12;
            private final Runnable repeat = new Runnable() {
                @Override public void run() {
                    if (!repeating) return;
                    mListener.onDelete();
                    h.postDelayed(this, 55);
                }
            };
            @Override public boolean onTouch(final View v, final android.view.MotionEvent e) {
                final int action = e.getActionMasked();
                if (action == android.view.MotionEvent.ACTION_DOWN) {
                    repeating = false; swiping = false; downX = e.getX(); downY = e.getY(); lastSteps = 0;
                    mListener.onDeleteDown();
                    mListener.onDelete();
                    h.postDelayed(new Runnable() { @Override public void run() { if (!swiping) { repeating = true; h.postDelayed(repeat, 350); } } }, 350);
                    return true;
                } else if (action == android.view.MotionEvent.ACTION_MOVE) {
                    final float dx = e.getX() - downX;
                    final float dy = e.getY() - downY;
                    final float slop = dp(SWIPE_SLOP_DP);
                    if (!swiping && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                        swiping = true; repeating = false; h.removeCallbacksAndMessages(null);
                    }
                    if (swiping) {
                        final int steps = (int) (dx / slop);
                        if (steps != lastSteps) { lastSteps = steps; mListener.onDeleteSwipe(steps); }
                    }
                    return true;
                } else if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                    final boolean wasSwiping = swiping;
                    repeating = false; swiping = false; h.removeCallbacksAndMessages(null);
                    if (wasSwiping) mListener.onDeleteSwipeRelease(); else mListener.onDeleteUp();
                    return true;
                }
                return false;
            }
        });
        final LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        delLp.setMargins(dp(2), dp(1), dp(2), dp(1));
        bottom.addView(del, delLp);

        mRoot.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildTabs();
        setCategory(0);
        return mRoot;
    }

    public void setColors(final int bg, final int fg) {
        if (mRoot != null) mRoot.setBackgroundColor(bg);
        if (mGrid != null) mGrid.setBackgroundColor(bg);
        if (mTabsRow != null) mTabsRow.setBackgroundColor(bg);
        if (mRoot != null && mRoot.getChildCount() > 2) {
            final View bottom = mRoot.getChildAt(2);
            if (bottom != null) bottom.setBackgroundColor(bg);
        }
        // color abc/delete text
        try {
            final LinearLayout bottom = (LinearLayout) mRoot.getChildAt(2);
            ((Button) bottom.getChildAt(0)).setTextColor(fg);
            ((TextView) bottom.getChildAt(2)).setTextColor(fg);
        } catch (Throwable ignored) {}
        refreshTabs(fg);
        if (mGrid != null && mGrid.getAdapter() instanceof SymAdapter) ((SymAdapter)mGrid.getAdapter()).setFg(fg);
    }

    private void buildTabs() {
        mTabsRow.removeAllViews();
        for (int i = 0; i < CAT_ICONS.length; i++) {
            final int idx = i;
            final ImageView iv = new ImageView(mContext);
            iv.setImageResource(CAT_ICONS[i]);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            iv.setPadding(dp(8), dp(6), dp(8), dp(6));
            iv.setAlpha(i == mCategoryIndex ? 1.0f : 0.45f);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) { setCategory(idx); }
            });
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(36));
            mTabsRow.addView(iv, lp);
        }
    }

    private void refreshTabs(final int fg) {
        if (mTabsRow == null) return;
        for (int i = 0; i < mTabsRow.getChildCount(); i++) {
            final View v = mTabsRow.getChildAt(i);
            if (v instanceof ImageView) {
                ((ImageView) v).setColorFilter(fg);
                v.setAlpha(i == mCategoryIndex ? 1.0f : 0.45f);
            }
        }
    }

    public void setCategory(final int index) {
        mCategoryIndex = Math.max(0, Math.min(index, CATEGORIES.length - 1));
        final String[] items = CATEGORIES[mCategoryIndex];
        final SymAdapter adapter = new SymAdapter(items, 0xFFFFFFFF);
        mGrid.setAdapter(adapter);
        // try to keep current fg
        if (mRoot != null) {
            try {
                final LinearLayout bottom = (LinearLayout) mRoot.getChildAt(2);
                final int fg = ((TextView) bottom.getChildAt(2)).getCurrentTextColor();
                adapter.setFg(fg);
                refreshTabs(fg);
            } catch (Throwable ignored) {
                refreshTabs(0xFFFFFFFF);
            }
        }
    }

    private final class SymAdapter extends BaseAdapter {
        private final String[] items;
        private int fg;
        SymAdapter(final String[] items, final int fg) { this.items = items; this.fg = fg; }
        void setFg(final int c) { fg = c; notifyDataSetChanged(); }
        @Override public int getCount() { return items.length; }
        @Override public Object getItem(final int position) { return items[position]; }
        @Override public long getItemId(final int position) { return position; }
        @Override public View getView(final int position, final View convertView, final ViewGroup parent) {
            final TextView tv;
            if (convertView instanceof TextView) tv = (TextView) convertView;
            else {
                tv = new TextView(mContext);
                tv.setGravity(Gravity.CENTER);
                tv.setMinHeight(dp(44));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
                tv.setPadding(dp(2), dp(6), dp(2), dp(6));
            }
            tv.setTextColor(fg);
            tv.setText(items[position]);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) { mListener.onSymbol(items[position]); }
            });
            return tv;
        }
    }

    private int dp(final int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, mContext.getResources().getDisplayMetrics()));
    }
}
