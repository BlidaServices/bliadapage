package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardTheme;

public final class EmojiPanelHelper {
    public interface Listener {
        void onEmoji(String emoji);
        void onDelete();
        void onBack();
        void onSpace();
        void onDeleteSelect(int graphemeCount);
        void onDeleteSelectCommit();
    }

    private static final int[] CAT_ICONS = {
            R.drawable.ic_emoji_recent,
            R.drawable.ic_emoji_smileys,
            R.drawable.ic_emoji_people,
            R.drawable.ic_emoji_animals,
            R.drawable.ic_emoji_food,
            R.drawable.ic_emoji_travel,
            R.drawable.ic_emoji_activities,
            R.drawable.ic_emoji_objects,
            R.drawable.ic_emoji_symbols,
            R.drawable.ic_emoji_flags
    };
    private static final String[] CAT_KEYS = {"recent","smileys","people","animals","food","travel","activities","objects","symbols","flags"};
    private static final String[][] CATEGORIES = {
        {},
        {"😀","😃","😄","😁","😆","😅","🤣","😂","🙂","🙃","😉","😊","😇","🥰","😍","🤩","😘","😗","☺️","😚","😙","🥲","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🤫","🤔","🤐","🤨","😐","😑","😶","😏","😒","🙄","😬","🤥","😌","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🤧","🥵","🥶","🥴","😵","🤯","🤠","🥳","🥸","😎","🤓","🧐","😕","🫤","😟","🙁","☹️","😮","😯","😲","😳","🥺","🥹","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞","😓","😩","😫","🥱","😤","😡","😠","🤬","😈","👿","💀","☠️","💩","🤡","👹","👺","👻","👽","👾","🤖","😺","😸","😹","😻","😼","😽","🙀","😿","😾","🙈","🙉","🙊","💌","💘","💝","💖","💗","💓","💞","💕","💟","❣️","💔","❤️","🧡","💛","💚","💙","💜","🤎","🖤","🤍","💋","💯","💢","💥","💫","💦","💨","🕳️","💬","🗨️","🗯️","💭","💤"},
        {"👋","🤚","🖐️","🖖","👌","🤌","🤏","✌️","🤞","☝️","👆","🖕","👇","👈","👉","👍","👎","✊","👊","🤛","🤜","👏","🙌","👐","🤲","🤝","🙏","✍️","💅","🤳","💪","🦾","🦿","🦵","🦶","👂","🦻","👃","🧠","🫀","🫁","🦷","🦴","👀","👁️","👅","👄","🫦","👶","🧒","👦","👧","🧑","👱","👨","🧔","👩","🧓","👴","👵","🙍","🙎","🙅","🙆","💁","🙋","🧏","🙇","🤦","🤷","👮","👷","💂","🕵️","🤵","👰","🫅","🎅","🤶","🦸","🦹","🧙","🧚","🧛","🧜","🧝","🧞","🧟","🧌","💆","💇","🚶","🧍","🧎","🏃","💃","🕺","🕴️","👯","🧖","🧗","🤺","🏇","⛷️","🏂","🏌️","🏄","🚣","🏊","⛹️","🏋️","🚴","🚵","🤸","🤼","🤽","🤾","🤹","🧘","🛀","🛌","👭","👫","👬","💏","💑","👪","🗣️","👤","👥","🫂"},
        {"🐵","🐒","🦍","🦧","🐶","🐕","🐩","🐺","🦊","🦝","🐱","🐈","🐯","🐅","🐆","🐴","🐎","🦄","🦓","🦌","🐮","🐂","🐃","🐄","🐷","🐖","🐗","🐽","🐏","🐑","🐐","🐪","🐫","🦙","🦒","🐘","🦣","🦏","🦛","🐭","🐁","🐀","🐹","🐰","🐇","🐿️","🦫","🦔","🦇","🐻","🐨","🐼","🦥","🦦","🦨","🦘","🦡","🐾","🦃","🐔","🐓","🐣","🐤","🐥","🐦","🐧","🕊️","🦅","🦆","🦢","🦉","🦤","🪶","🦩","🦚","🦜","🐊","🐢","🦎","🐍","🐲","🐉","🐸","🐳","🐋","🐬","🦭","🐟","🐠","🐡","🦈","🐙","🐚","🪸","🐌","🦋","🐛","🐜","🐝","🪲","🐞","🦗","🪳","🕷️","🕸️","🦂","🦟","🪰","🪱","🦠","💐","🌸","💮","🪷","🌹","🥀","🌺","🌻","🌼","🌷","🌱","🪴","🌲","🌳","🌴","🌵","🌾","🌿","☘️","🍀","🍁","🍂","🍃"},
        {"🍇","🍈","🍉","🍊","🍋","🍌","🍍","🥭","🍎","🍏","🍐","🍑","🍒","🍓","🫐","🥝","🍅","🫒","🥥","🥑","🍆","🥔","🥕","🌽","🌶️","🫑","🥒","🥬","🥦","🧄","🧅","🥜","🫘","🌰","🍄","🍞","🥐","🥖","🫓","🥨","🥯","🥞","🧇","🧀","🍖","🍗","🥩","🥓","🍔","🍟","🍕","🌭","🥪","🌮","🌯","🫔","🥙","🧆","🥚","🍳","🥘","🍲","🫕","🥣","🥗","🍿","🧈","🧂","🥫","🍱","🍘","🍙","🍚","🍛","🍜","🍝","🍠","🍢","🍣","🍤","🍥","🥮","🍡","🥟","🥠","🥡","🦀","🦞","🦐","🦑","🦪","🍦","🍧","🍨","🍩","🍪","🎂","🍰","🧁","🥧","🍫","🍬","🍭","🍮","🍯","🍼","🥛","☕","🫖","🍵","🍶","🍾","🍷","🍸","🍹","🍺","🍻","🥂","🥃","🥤","🧋","🧃","🧉","🧊","🥢","🍽️","🍴","🥄","🔪","🏺"},
        {"🗺️","🧭","🏔️","⛰️","🌋","🗻","🏕️","🏖️","🏜️","🏝️","🏞️","🏟️","🏛️","🏗️","🧱","🪨","🪵","🛖","🏘️","🏚️","🏠","🏡","🏢","🏣","🏤","🏥","🏦","🏨","🏩","🏪","🏫","🏬","🏭","🏯","🏰","💒","🗼","🗽","⛪","🕌","🛕","🕍","⛩️","🕋","⛲","⛺","🌁","🌃","🏙️","🌄","🌅","🌆","🌇","🌉","♨️","🎠","🛝","🎡","🎢","💈","🎪","🚂","🚃","🚄","🚅","🚆","🚇","🚈","🚉","🚊","🚝","🚞","🚋","🚌","🚍","🚎","🚐","🚑","🚒","🚓","🚔","🚕","🚖","🚗","🚘","🚙","🛻","🚚","🚛","🚜","🏎️","🏍️","🛵","🚲","🛴","🛹","🛼","🚏","🛣️","🛤️","🛢️","⛽","🛞","🚨","🚥","🚦","🛑","🚧","⚓","🛟","⛵","🛶","🚤","🛳️","⛴️","🛥️","🚢","✈️","🛩️","🛫","🛬","🪂","💺","🚁","🚟","🚠","🚡","🛰️","🚀","🛸","🛎️","🧳","⌛","⏳","⌚","⏰","🕛","🕧","🕐","🕜","🕑","🕝","🕒","🕞","🕓","🕟","🕔","🕠","🕕","🕡","🕖","🕢","🕗","🕣","🕘","🕤","🕙","🕥","🕚","🕦","🌑","🌒","🌓","🌔","🌕","🌖","🌗","🌘","🌙","🌚","🌛","🌜","🌡️","☀️","🌝","🌞","⭐","🌟","🌠","🌌","☁️","⛅","⛈️","🌤️","🌥️","🌦️","🌧️","🌨️","🌩️","🌪️","🌫️","🌬️","🌀","🌈","🌂","☂️","☔","⛱️","⚡","❄️","☃️","⛄","☄️","🔥","💧","🌊"},
        {"🎃","🎄","🎆","🎇","🧨","✨","🎈","🎉","🎊","🎋","🎍","🎎","🎏","🎐","🎑","🧧","🎀","🎁","🎗️","🎟️","🎫","🎖️","🏆","🏅","🥇","🥈","🥉","⚽","⚾","🥎","🏀","🏐","🏈","🏉","🎾","🥏","🎳","🏏","🏑","🏒","🥍","🏓","🏸","🥊","🥋","🥅","⛳","⛸️","🎣","🤿","🎽","🎿","🛷","🥌","🎯","🪀","🪁","🎱","🔮","🪄","🎮","🕹️","🎰","🎲","🧩","🧸","🪅","♟️","🎴","🎭","🖼️","🎨","🧵","🪡","🧶","🪢"},
        {"👓","🕶️","🥽","🥼","🦺","👔","👕","👖","🧣","🧤","🧥","🧦","👗","👘","🥻","🩱","🩲","🩳","👙","👚","👛","👜","👝","🛍️","🎒","🩴","👞","👟","🥾","🥿","👠","👡","🩰","👢","👑","👒","🎩","🎓","🧢","🪖","⛑️","📿","💄","💍","💎","🔇","🔈","🔉","🔊","📢","📣","📯","🔔","🔕","🎼","🎵","🎶","🎙️","🎚️","🎛️","🎤","🎧","📻","🎷","🪗","🎸","🎹","🎺","🎻","🪕","🥁","🪘","📱","📲","☎️","📞","📟","📠","🔋","🔌","💻","🖥️","🖨️","⌨️","🖱️","🖲️","💽","💾","💿","📀","🧮","🎥","🎞️","📽️","🎬","📺","📷","📸","📹","📼","🔍","🔎","🕯️","💡","🔦","🏮","🪔","📔","📕","📖","📗","📘","📙","📚","📓","📒","📃","📜","📄","📰","🗞️","📑","🔖","🏷️","💰","🪙","💴","💵","💶","💷","💸","💳","🧾","💹","✉️","📧","📨","📩","📤","📥","📦","📫","📪","📬","📭","📮","🗳️","✏️","✒️","🖋️","🖊️","🖌️","🖍️","📝","💼","📁","📂","🗂️","📅","📆","🗒️","🗓️","📇","📈","📉","📊","📋","📌","📍","📎","🖇️","📏","📐","✂️","🗃️","🗄️","🗑️","🔒","🔓","🔏","🔐","🔑","🗝️","🔨","🪓","⛏️","⚒️","🛠️","🗡️","⚔️","💣","🔫","🪃","🛡️","🪚","🔧","🪛","🔩","⚙️","🗜️","⚖️","🦯","🔗","⛓️","🪝","🧰","🧲","🪜","⚗️","🧪","🧫","🧬","🔬","🔭","📡","💉","🩸","💊","🩹","🩼","🩺","🩻","🚪","🛗","🪞","🪟","🛏️","🛋️","🪑","🚽","🪠","🚿","🛁","🪤","🪒","🧴","🧷","🧹","🧺","🧻","🪣","🧼","🪥","🧽","🧯","🛒","🚬","⚰️","🪦","⚱️","🗿","🪧","🪪"},
        {"🏧","🚮","🚰","♿","🚹","🚺","🚻","🚼","🚾","🛂","🛃","🛄","🛅","⚠️","🚸","⛔","🚫","🚳","🚭","🚯","🚱","🚷","📵","🔞","☢️","☣️","⬆️","↗️","➡️","↘️","⬇️","↙️","⬅️","↖️","↕️","↔️","↩️","↪️","⤴️","⤵️","🔃","🔄","🔙","🔚","🔛","🔜","🔝","🛐","⚛️","☪️","☸️","✡️","☯️","✝️","☦️","☮️","🕉️","🕎","🔯","♈","♉","♊","♋","♌","♍","♎","♏","♐","♑","♒","♓","⛎","🔀","🔁","🔂","▶️","⏩","⏭️","⏯️","◀️","⏪","⏮️","🔼","⏫","🔽","⏬","⏸️","⏹️","⏺️","⏏️","🎦","🔅","🔆","📶","📳","📴","♀️","♂️","⚧️","➕","➖","➗","✖️","🟰","♾️","‼️","⁉️","❓","❔","❕","❗","〰️","💱","💲","⚕️","♻️","⚜️","🔱","🔰","⭕","✅","☑️","✔️","❌","❎","➰","➿","〽️","✳️","✴️","❇️","©️","®️","™️","#️⃣","*️⃣","0️⃣","1️⃣","2️⃣","3️⃣","4️⃣","5️⃣","6️⃣","7️⃣","8️⃣","9️⃣","🔟"},
        {"🏁","🚩","🎌","🏴","🏳️","🇦🇩","🇦🇪","🇦🇫","🇦🇬","🇦🇮","🇦🇱","🇦🇲","🇦🇴","🇦🇶","🇦🇷","🇦🇸","🇦🇹","🇦🇺","🇦🇼","🇦🇽","🇦🇿","🇧🇦","🇧🇧","🇧🇩","🇧🇪","🇧🇫","🇧🇬","🇧🇭","🇧🇮","🇧🇯","🇧🇱","🇧🇲","🇧🇳","🇧🇴","🇧🇶","🇧🇷","🇧🇸","🇧🇹","🇧🇻","🇧🇼","🇧🇾","🇧🇿","🇨🇦","🇨🇨","🇨🇩","🇨🇫","🇨🇬","🇨🇭","🇨🇮","🇨🇰","🇨🇱","🇨🇲","🇨🇳","🇨🇴","🇨🇵","🇨🇷","🇨🇺","🇨🇻","🇨🇼","🇨🇽","🇨🇾","🇨🇿","🇩🇪","🇩🇬","🇩🇯","🇩🇰","🇩🇲","🇩🇴","🇩🇿","🇪🇦","🇪🇨","🇪🇪","🇪🇬","🇪🇭","🇪🇷","🇪🇸","🇪🇹","🇪🇺","🇫🇮","🇫🇯","🇫🇰","🇫🇲","🇫🇴","🇫🇷","🇬🇦","🇬🇧","🇬🇩","🇬🇪","🇬🇫","🇬🇬","🇬🇭","🇬🇮","🇬🇱","🇬🇲","🇬🇳","🇬🇵","🇬🇶","🇬🇷","🇬🇸","🇬🇹","🇬🇺","🇬🇼","🇬🇾","🇭🇰","🇭🇲","🇭🇳","🇭🇷","🇭🇹","🇭🇺","🇮🇨","🇮🇩","🇮🇪","🇮🇱","🇮🇲","🇮🇳","🇮🇴","🇮🇶","🇮🇷","🇮🇸","🇮🇹","🇯🇪","🇯🇲","🇯🇴","🇯🇵","🇰🇪","🇰🇬","🇰🇭","🇰🇮","🇰🇲","🇰🇳","🇰🇵","🇰🇷","🇰🇼","🇰🇾","🇰🇿","🇱🇦","🇱🇧","🇱🇨","🇱🇮","🇱🇰","🇱🇷","🇱🇸","🇱🇹","🇱🇺","🇱🇻","🇱🇾","🇲🇦","🇲🇨","🇲🇩","🇲🇪","🇲🇫","🇲🇬","🇲🇭","🇲🇰","🇲🇱","🇲🇲","🇲🇳","🇲🇴","🇲🇵","🇲🇶","🇲🇷","🇲🇸","🇲🇹","🇲🇺","🇲🇻","🇲🇼","🇲🇽","🇲🇾","🇲🇿","🇳🇦","🇳🇨","🇳🇪","🇳🇫","🇳🇬","🇳🇮","🇳🇱","🇳🇴","🇳🇵","🇳🇷","🇳🇺","🇳🇿","🇴🇲","🇵🇦","🇵🇪","🇵🇫","🇵🇬","🇵🇭","🇵🇰","🇵🇱","🇵🇲","🇵🇳","🇵🇷","🇵🇸","🇵🇹","🇵🇼","🇵🇾","🇶🇦","🇷🇪","🇷🇴","🇷🇸","🇷🇺","🇷🇼","🇸🇦","🇸🇧","🇸🇨","🇸🇩","🇸🇪","🇸🇬","🇸🇭","🇸🇮","🇸🇯","🇸🇰","🇸🇱","🇸🇲","🇸🇳","🇸🇴","🇸🇷","🇸🇸","🇸🇹","🇸🇻","🇸🇽","🇸🇾","🇸🇿","🇹🇨","🇹🇩","🇹🇫","🇹🇬","🇹🇭","🇹🇯","🇹🇰","🇹🇱","🇹🇲","🇹🇳","🇹🇴","🇹🇷","🇹🇹","🇹🇻","🇹🇼","🇹🇿","🇺🇦","🇺🇬","🇺🇲","🇺🇳","🇺🇸","🇺🇾","🇺🇿","🇻🇦","🇻🇨","🇻🇪","🇻🇬","🇻🇮","🇻🇳","🇻🇺","🇼🇫","🇼🇸","🇽🇰","🇾🇪","🇾🇹","🇿🇦","🇿🇲","🇿🇼"}
    };


    private final Context mContext;
    private final Listener mListener;
    private LinearLayout mRoot;
    private GridView mGrid;
    private TextView mEmptyView;
    private int mCategoryIndex = 1;

    public EmojiPanelHelper(final Context context, final Listener listener) {
        mContext = context;
        mListener = listener;
    }

    public int getCategoryCount() { return CAT_ICONS.length; }
    public int getCategoryIconRes(final int index) { return CAT_ICONS[index]; }
    public int getCategoryIndex() { return mCategoryIndex; }

    public View getView() {
        if (mRoot != null) return mRoot;
        mRoot = new LinearLayout(mContext);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        mRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        // background set by caller to match keyboard theme

        mEmptyView = new TextView(mContext);
        mEmptyView.setText("");
        mEmptyView.setGravity(Gravity.CENTER);
        mEmptyView.setTextColor(0xFFCCCCCC);
        mEmptyView.setPadding(dp(8), dp(24), dp(8), dp(8));
        mEmptyView.setVisibility(View.GONE);
        mRoot.addView(mEmptyView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mGrid = new GridView(mContext);
        mGrid.setNumColumns(8);
        mGrid.setVerticalSpacing(dp(4));
        mGrid.setHorizontalSpacing(dp(2));
        mGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        mGrid.setGravity(Gravity.CENTER);
        mGrid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        final LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mRoot.addView(mGrid, gridLp);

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

        // spacer to keep ABC left and delete right
        final View spacer = new View(mContext);
        spacer.setClickable(true);
        spacer.setOnTouchListener(makeSwipeDeleteTouchListener());
        bottom.addView(spacer, new LinearLayout.LayoutParams(0, dp(36), 1f));

        final Button del = new Button(mContext);
        del.setText("⌫");
        del.setMinWidth(dp(52));
        final android.os.Handler delHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        final boolean[] stopRepeat = new boolean[]{false};
        final Runnable[] delRepeat = new Runnable[1];
        delRepeat[0] = new Runnable() {
            @Override public void run() {
                if (stopRepeat[0]) return;
                mListener.onDelete();
                delHandler.postDelayed(this, 60);
            }
        };
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { /* handled by touch */ }
        });
        del.setOnTouchListener(new View.OnTouchListener() {
            private boolean repeating = false;
            private boolean swipeSelectMode = false;
            private boolean initialDeleteDone = false;
            private float startX;
            private float startY;
            private int selectedCount = 0;
            private final Runnable initialDelete = new Runnable() {
                @Override public void run() {
                    if (!swipeSelectMode && !repeating) {
                        initialDeleteDone = true;
                        mListener.onDelete();
                    }
                }
            };
            @Override public boolean onTouch(final View v, final android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        repeating = false;
                        swipeSelectMode = false;
                        initialDeleteDone = false;
                        selectedCount = 0;
                        startX = e.getX();
                        startY = e.getY();
                        stopRepeat[0] = false;
                        delHandler.removeCallbacksAndMessages(null);
                        // quick tap: delete on UP; hold: repeat; swipe: select
                        delHandler.postDelayed(initialDelete, 120);
                        delHandler.postDelayed(new Runnable() {
                            @Override public void run() {
                                if (!swipeSelectMode) {
                                    repeating = true;
                                    initialDeleteDone = true;
                                    delRepeat[0].run();
                                }
                            }
                        }, 350);
                        v.setPressed(true);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        final float dx = e.getX() - startX;
                        final float dy = e.getY() - startY;
                        if (!swipeSelectMode) {
                            if (Math.abs(dx) > dp(14) && Math.abs(dx) > Math.abs(dy)) {
                                // enter swipe-select mode before initial delete fires
                                swipeSelectMode = true;
                                repeating = false;
                                delHandler.removeCallbacksAndMessages(null);
                                selectedCount = 0;
                                // no delete yet; selection starts from cursor
                            } else {
                                return true;
                            }
                        }
                        final int count = Math.max(0, (int) ((-dx) / dp(16)));
                        if (count != selectedCount) {
                            selectedCount = count;
                            mListener.onDeleteSelect(selectedCount);
                        }
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        stopRepeat[0] = true;
                        delHandler.removeCallbacksAndMessages(null);
                        v.setPressed(false);
                        if (swipeSelectMode) {
                            if (selectedCount > 0) {
                                mListener.onDeleteSelectCommit();
                            } else {
                                mListener.onDeleteSelect(0);
                            }
                        } else if (!initialDeleteDone && !repeating) {
                            // quick tap
                            mListener.onDelete();
                        }
                        swipeSelectMode = false;
                        repeating = false;
                        initialDeleteDone = false;
                        selectedCount = 0;
                        return true;
                }
                return false;
            }
        });
        final LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        delLp.setMargins(dp(2), dp(1), dp(2), dp(1));
        bottom.addView(del, delLp);

        styleBottomButton(abc);
        styleBottomButton(del);
        // delete is used a lot: make it bigger/clearer
        del.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        del.setMinWidth(dp(68));
        del.setPadding(dp(10), dp(2), dp(10), dp(2));

        mRoot.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final List<String> recents = loadRecents();
        setCategory(recents.isEmpty() ? 1 : 0);
        return mRoot;
    }

    public void setCategory(final int index) {
        mCategoryIndex = index;
        String[] arr = (index >= 0 && index < CATEGORIES.length) ? CATEGORIES[index] : new String[0];
        if (index == 0) { // recent
            final List<String> recents = loadRecents();
            arr = recents.toArray(new String[0]);
        }
        final List<String> list = new ArrayList<>(Arrays.asList(arr));
        if (mGrid != null) mGrid.setAdapter(new EmojiAdapter(list));
        if (mEmptyView != null) {
            if (list.isEmpty()) {
                mEmptyView.setText("No recent");
                mEmptyView.setVisibility(View.VISIBLE);
                if (mGrid != null) mGrid.setVisibility(View.GONE);
            } else {
                mEmptyView.setVisibility(View.GONE);
                if (mGrid != null) mGrid.setVisibility(View.VISIBLE);
            }
        }
    }

    public void recordEmoji(final String emoji) {
        if (emoji == null || emoji.isEmpty()) return;
        final List<String> recents = loadRecents();
        recents.remove(emoji);
        recents.add(0, emoji);
        while (recents.size() > 60) recents.remove(recents.size() - 1);
        saveRecents(recents);
    }

    private List<String> loadRecents() {
        final List<String> out = new ArrayList<>();
        try {
            final String raw = mContext.getSharedPreferences("emoji_prefs", Context.MODE_PRIVATE).getString("recent_emojis", "");
            if (raw == null || raw.isEmpty()) return out;
            final org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                final String e = arr.optString(i, "");
                if (!e.isEmpty()) out.add(e);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private void saveRecents(final List<String> recents) {
        try {
            final org.json.JSONArray arr = new org.json.JSONArray();
            for (final String e : recents) arr.put(e);
            mContext.getSharedPreferences("emoji_prefs", Context.MODE_PRIVATE).edit().putString("recent_emojis", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private final class EmojiAdapter extends BaseAdapter {
        private final List<String> items;
        EmojiAdapter(final List<String> items) { this.items = items; }
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(final int position) { return items.get(position); }
        @Override public long getItemId(final int position) { return position; }
        @Override public View getView(final int position, final View convertView, final ViewGroup parent) {
            final TextView tv = convertView instanceof TextView ? (TextView) convertView : new TextView(mContext);
            tv.setText(items.get(position));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
            tv.setGravity(Gravity.CENTER);
            tv.setMinHeight(dp(44));
            tv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) { mListener.onEmoji(items.get(position)); }
            });
            return tv;
        }
    }

    private void styleBottomButton(final Button b) {
        // No frame, no color, no ripple
        b.setBackgroundColor(0x00000000);
        b.setStateListAnimator(null);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        final int padH = dp(8);
        final int padV = dp(2);
        b.setPadding(padH, padV, padH, padV);

        int fg = 0xFFFFFFFF;
        try {
            final int themeId = KeyboardTheme.getKeyboardTheme(mContext).mThemeId;
            if (themeId == KeyboardTheme.THEME_ID_LIGHT || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
                fg = 0xFF37474F;
            } else if (themeId == KeyboardTheme.THEME_ID_SYSTEM || themeId == KeyboardTheme.THEME_ID_SYSTEM_BORDER) {
                fg = 0xFFFFFFFF;
            } else {
                fg = 0xFFFFFFFF;
            }
        } catch (Exception ignored) {}
        b.setTextColor(fg);
    }

    private View.OnTouchListener makeSwipeDeleteTouchListener() {
        return new View.OnTouchListener() {
            private float startX;
            private float startY;
            private int lastSteps;
            private boolean swiping;
            @Override public boolean onTouch(final View v, final android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        startX = e.getX();
                        startY = e.getY();
                        lastSteps = 0;
                        swiping = false;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        final float dx = e.getX() - startX;
                        final float dy = e.getY() - startY;
                        if (!swiping) {
                            if (Math.abs(dx) > dp(12) && Math.abs(dx) > Math.abs(dy)) {
                                swiping = true;
                            } else {
                                return true;
                            }
                        }
                        final int steps = (int) ((-dx) / dp(18)); // swipe left = delete
                        while (lastSteps < steps) {
                            mListener.onDelete();
                            lastSteps++;
                        }
                        // allow undoing accidental swipe by moving back
                        lastSteps = Math.min(lastSteps, Math.max(0, steps));
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        swiping = false;
                        return true;
                }
                return false;
            }
        };
    }

    private int dp(final int v) {
        return Math.round(v * mContext.getResources().getDisplayMetrics().density);
    }
}
