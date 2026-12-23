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
        bottom.setPadding(dp(4), dp(4), dp(4), dp(4));

        final Button abc = new Button(mContext);
        abc.setText("ABC");
        abc.setAllCaps(false);
        abc.setMinWidth(dp(64));
        abc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { mListener.onBack(); }
        });
        final LinearLayout.LayoutParams abcLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        abcLp.setMargins(dp(4), dp(4), dp(4), dp(4));
        bottom.addView(abc, abcLp);

        final Button space = new Button(mContext);
        space.setText("space");
        space.setAllCaps(false);
        space.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { mListener.onSpace(); }
        });
        final LinearLayout.LayoutParams spaceLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        spaceLp.setMargins(dp(4), dp(4), dp(4), dp(4));
        bottom.addView(space, spaceLp);

        final Button del = new Button(mContext);
        del.setText("⌫");
        del.setMinWidth(dp(64));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { mListener.onDelete(); }
        });
        final LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        delLp.setMargins(dp(4), dp(4), dp(4), dp(4));
        bottom.addView(del, delLp);

        styleBottomButton(abc);
        styleBottomButton(space);
        styleBottomButton(del);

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
        // No frame, no solid color: flat like Floris
        final TypedValue outValue = new TypedValue();
        if (mContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)) {
            b.setBackgroundResource(outValue.resourceId);
        } else {
            b.setBackgroundColor(0x00000000);
        }
        b.setStateListAnimator(null);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        final int padH = dp(12);
        final int padV = dp(6);
        b.setPadding(padH, padV, padH, padV);

        int fg = 0xFFFFFFFF;
        try {
            final int themeId = KeyboardTheme.getKeyboardTheme(mContext).mThemeId;
            if (themeId == KeyboardTheme.THEME_ID_LIGHT || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
                fg = 0xFF37474F;
            } else if (themeId == KeyboardTheme.THEME_ID_SYSTEM || themeId == KeyboardTheme.THEME_ID_SYSTEM_BORDER) {
                // follow system luminance guess; default light-ish foreground for dark system keyboard
                fg = 0xFFFFFFFF;
            } else {
                fg = 0xFFFFFFFF;
            }
        } catch (Exception ignored) {}
        b.setTextColor(fg);
    }

    private int dp(final int v) {
        return Math.round(v * mContext.getResources().getDisplayMetrics().density);
    }
}
