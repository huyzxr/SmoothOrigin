package com.huyzxr.smoothorigin;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.transition.ChangeBounds;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The page of the app: whether the module works, why each improvement helps, and where everything comes from. */
final class Screen {
    /** What the page asks the app to do. */
    interface Actions {
        /** Saves the position of a choice under its key and shows the page again. */
        void choose(String key, int position);

        void restartLauncher();

        void open(String address);
    }

    /** Colours of the status card, the light and the dark end. */
    enum Mood {
        WAITING(0xFF7A889E, 0xFF475569),
        GOOD(0xFF12B5EA, 0xFF1D4ED8),
        ATTENTION(0xFFE58A1F, 0xFFB03E0C),
        BAD(0xFFEF4444, 0xFF9F1239);

        final int light;
        final int dark;

        Mood(int light, int dark) {
            this.light = light;
            this.dark = dark;
        }
    }

    private static final String GITHUB = "https://github.com/";
    private static final int GREEN = 0xFF10B981;
    private static final int AMBER = 0xFFE58A1F;
    private static final int BLUE = 0xFF2563EB;
    private static final int UNFOLD_MS = 220;
    private static final int CARD_CORNER = 28;

    private final Look look;
    private final AppStrings text;
    private final Actions actions;
    private final String killerPage;
    private final ScrollView view;
    private final LinearLayout page;

    private View settings;
    private LinearLayout status;
    private ImageView statusIcon;
    private TextView statusTitle;
    private TextView statusText;
    private TextView statusButton;
    private View update;
    private TextView updateTitle;
    private final List<ImageView> marks = new ArrayList<>();
    private final List<TextView> notes = new ArrayList<>();
    private ImageView avatar;
    private TextView authorName;
    private TextView authorBio;
    private Mood mood = Mood.WAITING;
    private int running;
    private int resting;
    private ValueAnimator counter;

    /** The refresh rate is the highest the display can do; theme and language are the saved positions. */
    Screen(Context context, AppStrings text, boolean dark, int refreshRate, int theme, int language, String author,
            Actions actions) {
        this.look = new Look(context, dark);
        this.text = text;
        this.actions = actions;
        killerPage = GITHUB + author + "/" + ThermalKiller.REPOSITORY + "/releases/latest";
        page = look.column();
        page.setPadding(look.dp(16), look.dp(12), look.dp(16), look.dp(28));
        page.addView(header());
        settings = settingsCard(theme, language);
        page.addView(settings, Look.fullWidth(look.dp(14)));
        page.addView(statusCard(), Look.fullWidth(look.dp(14)));
        update = updateCard();
        page.addView(update, Look.fullWidth(look.dp(14)));
        heading(text.why, String.format(text.whyText, frameTimes(refreshRate)));
        page.addView(improvementsCard(), Look.fullWidth(look.dp(12)));
        page.addView(small(text.measured, Gravity.START), Look.fullWidth(look.dp(10)));
        heading(text.sources, null);
        page.addView(sourcesCard(author), Look.fullWidth(look.dp(12)));
        page.addView(small(String.format(text.version, version(context)), Gravity.CENTER),
                Look.fullWidth(look.dp(22)));

        view = new ScrollView(look.context);
        view.setBackgroundColor(look.background);
        view.setVerticalScrollBarEnabled(false);
        view.setOnApplyWindowInsetsListener((self, insets) -> {
            self.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        view.addView(page);
        showSettings(false);
        showStatus(Mood.WAITING, text.checking, null, null, null);
    }

    View view() {
        return view;
    }

    int background() {
        return look.background;
    }

    boolean areSettingsShown() {
        return settings.getVisibility() == View.VISIBLE;
    }

    void showSettings(boolean shown) {
        settings.setVisibility(shown ? View.VISIBLE : View.GONE);
    }

    // ---- status ----

    /** Without an answer from the system part the marks stay empty. */
    void showStatus(Mood mood, String title, String details, String button, Runnable action) {
        stopCounting();
        running = 0;
        this.mood = mood;
        status.setBackground(statusLook());
        statusIcon.setImageResource(mood == Mood.GOOD ? R.drawable.ic_check
                : mood == Mood.WAITING ? R.drawable.ic_minus : R.drawable.ic_alert);
        statusTitle.setText(title);
        put(statusText, details);
        put(statusButton, button);
        statusButton.setOnClickListener(action == null ? null : tapped -> action.run());
        for (ImageView mark : marks) {
            GradientDrawable ring = look.shape(Color.TRANSPARENT, 24);
            ring.setStroke(look.dp(2), look.soft & 0x55FFFFFF);
            mark.setBackground(ring);
            mark.setImageDrawable(null);
        }
        notes.forEach(note -> put(note, null));
    }

    /** One mark for each improvement, in the order of the texts. Without Thermal Killer the card asks for it. */
    void showParts(int[] states, boolean thermalKiller) {
        int running = 0;
        int resting = 0;
        boolean all = true;
        for (int state : states) {
            running += state == Part.State.ACTIVE.ordinal() ? 1 : 0;
            resting += state == Part.State.RESTING.ordinal() || state == Part.State.IDLE.ordinal() ? 1 : 0;
            all &= state != Part.State.UNAVAILABLE.ordinal();
        }
        if (!thermalKiller && (all || running > 0)) {
            showStatus(Mood.ATTENTION, text.noKiller, text.noKillerText, text.noKillerButton,
                    () -> actions.open(killerPage));
        } else if (all || running > 0) {
            showStatus(all ? Mood.GOOD : Mood.ATTENTION, all ? text.on : text.partly, count(running, resting), null,
                    null);
            this.running = running;
            this.resting = resting;
        } else {
            showStatus(Mood.BAD, text.unsupported, text.unsupportedText, null, null);
        }
        for (int i = 0; i < marks.size() && i < states.length; i++) {
            switch (Part.State.values()[states[i]]) {
                case ACTIVE -> mark(i, R.drawable.ic_check, Color.WHITE, GREEN, null);
                case NOT_NEEDED -> mark(i, R.drawable.ic_minus, look.soft, look.raised, text.notNeeded);
                case RESTING -> mark(i, R.drawable.ic_minus, look.soft, look.raised, text.resting);
                case IDLE -> mark(i, R.drawable.ic_minus, look.soft, look.raised, text.idle);
                case UNAVAILABLE -> mark(i, R.drawable.ic_alert, Color.WHITE, AMBER, text.notPossible);
            }
        }
    }

    private String count(int running, int resting) {
        return String.format(resting > 0 ? text.runningAndResting : text.running, running, resting);
    }

    private void mark(int position, int icon, int color, int fill, String note) {
        ImageView mark = marks.get(position);
        mark.setImageResource(icon);
        mark.setImageTintList(ColorStateList.valueOf(color));
        mark.setBackground(look.shape(fill, 24));
        put(notes.get(position), note);
    }

    private static void put(TextView view, String words) {
        view.setText(words);
        view.setVisibility(words == null ? View.GONE : View.VISIBLE);
    }

    private View statusCard() {
        statusIcon = look.badge(R.drawable.ic_minus, Color.WHITE, 0x38FFFFFF, 46);
        statusTitle = look.label("", 23, Color.WHITE, Look.BOLD);
        statusText = look.label("", 14, 0xF0FFFFFF, Look.NORMAL);
        statusText.setLineSpacing(look.dp(2), 1);
        statusButton = look.label("", 14, 0xFF7C2D12, Look.BOLD);
        statusButton.setBackground(look.shape(Color.WHITE, 20));
        statusButton.setPadding(look.dp(18), look.dp(10), look.dp(18), look.dp(10));
        LinearLayout.LayoutParams own = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        own.topMargin = look.dp(14);

        status = look.column();
        status.setPadding(look.dp(20), look.dp(20), look.dp(20), look.dp(20));
        status.addView(statusIcon);
        status.addView(statusTitle, Look.fullWidth(look.dp(18)));
        status.addView(statusText, Look.fullWidth(look.dp(2)));
        status.addView(statusButton, own);
        return status;
    }

    // ---- after the intro ----

    /** The card the intro turns into, and a second copy of its background to draw on the way. */
    View statusView() {
        return status;
    }

    Banner statusLook() {
        return new Banner(mood.light, mood.dark, mood == Mood.GOOD, look.dp(CARD_CORNER), look.dp(1));
    }

    float statusCorner() {
        return look.dp(CARD_CORNER);
    }

    /** What is on the status card waits for the intro. */
    void prepareEntrance() {
        for (int i = 0; i < status.getChildCount(); i++) {
            status.getChildAt(i).setAlpha(0);
        }
        for (int i = 0; i < page.getChildCount(); i++) {
            if (page.getChildAt(i) != status) {
                page.getChildAt(i).setAlpha(0);
            }
        }
        marks.forEach(mark -> {
            mark.setScaleX(0);
            mark.setScaleY(0);
        });
    }

    /** Everything around the status card comes up, one after the other. */
    void enterPage() {
        int order = 0;
        for (int i = 0; i < page.getChildCount(); i++) {
            View child = page.getChildAt(i);
            if (child != status) {
                child.setTranslationY(look.dp(32));
                child.animate().alpha(1).translationY(0).setStartDelay(110 + 60L * order++).setDuration(580)
                        .setInterpolator(new DecelerateInterpolator(2));
            }
        }
    }

    /** The card fills in: the count runs up and the ticks appear one by one. */
    void enterStatus() {
        for (int i = 0; i < status.getChildCount(); i++) {
            status.getChildAt(i).animate().alpha(1).setStartDelay(80L * i).setDuration(360);
        }
        for (int i = 0; i < marks.size(); i++) {
            marks.get(i).animate().scaleX(1).scaleY(1).setStartDelay(55L * i).setDuration(380)
                    .setInterpolator(new OvershootInterpolator(1.4f));
        }
        if (running > 0) {
            int total = running;
            int others = resting;
            counter = ValueAnimator.ofInt(0, total);
            counter.setDuration(950);
            counter.setInterpolator(new DecelerateInterpolator());
            counter.addUpdateListener(step -> statusText.setText(count((int) step.getAnimatedValue(), others)));
            counter.start();
        }
    }

    /** The intro was cut short: everything is simply there. */
    void showAll() {
        for (int i = 0; i < page.getChildCount(); i++) {
            still(page.getChildAt(i));
        }
        for (int i = 0; i < status.getChildCount(); i++) {
            still(status.getChildAt(i));
        }
        marks.forEach(Screen::still);
        if (running > 0) {
            stopCounting();
            statusText.setText(count(running, resting));
        }
    }

    private static void still(View view) {
        view.animate().cancel();
        view.setAlpha(1);
        view.setTranslationY(0);
        view.setScaleX(1);
        view.setScaleY(1);
    }

    private void stopCounting() {
        if (counter != null) {
            counter.cancel();
            counter = null;
        }
    }

    // ---- new version ----

    /** Hidden until there is something newer. */
    private View updateCard() {
        updateTitle = look.label("", 15, look.strong, Look.MEDIUM);
        LinearLayout card = look.card();
        card.addView(link(look.badge(R.drawable.ic_download, Color.WHITE, BLUE, 42), updateTitle,
                look.label(text.updateText, 12.5f, look.soft, Look.NORMAL), Release.PAGE));
        card.setVisibility(View.GONE);
        return card;
    }

    void showUpdate(String version) {
        updateTitle.setText(String.format(text.update, version));
        if (update.getVisibility() != View.VISIBLE) {
            animateChange();
            update.setVisibility(View.VISIBLE);
        }
    }

    // ---- why it is smoother ----

    /** How long a frame may take, at the highest rate and at the usual ones below it. */
    private String frameTimes(int highest) {
        return IntStream.concat(IntStream.of(highest), IntStream.of(120, 90, 60).filter(rate -> rate < highest))
                .mapToObj(rate -> String.format(text.locale, text.frameTime, rate, 1000f / rate))
                .collect(Collectors.joining(text.comma));
    }

    private View improvementsCard() {
        LinearLayout card = look.card();
        for (AppStrings.Improvement improvement : text.improvements) {
            divide(card, 54);
            card.addView(improvement(improvement));
        }
        return card;
    }

    /** A line that unfolds into the explanation. */
    private View improvement(AppStrings.Improvement improvement) {
        ImageView mark = look.icon(R.drawable.ic_check, Color.WHITE, 24);
        mark.setPadding(look.dp(3), look.dp(3), look.dp(3), look.dp(3));
        TextView note = look.label("", 12.5f, look.soft, Look.NORMAL);
        marks.add(mark);
        notes.add(note);
        LinearLayout words = look.column();
        words.addView(look.label(improvement.name(), 15, look.strong, Look.MEDIUM));
        words.addView(note);
        ImageView arrow = look.icon(R.drawable.ic_chevron, look.soft, 20);
        LinearLayout head = look.row(words, mark, words, arrow);
        head.setMinimumHeight(look.dp(58));
        head.setPadding(look.dp(16), look.dp(12), look.dp(14), look.dp(12));

        View body = explanation(improvement);
        body.setVisibility(View.GONE);
        look.onTap(head, () -> {
            boolean unfold = body.getVisibility() != View.VISIBLE;
            animateChange();
            body.setVisibility(unfold ? View.VISIBLE : View.GONE);
            arrow.animate().rotation(unfold ? 180 : 0).setDuration(UNFOLD_MS);
        });
        LinearLayout whole = look.column();
        whole.addView(head);
        whole.addView(body);
        return whole;
    }

    private View explanation(AppStrings.Improvement improvement) {
        TextView why = look.label(improvement.why(), 14, look.soft, Look.NORMAL);
        why.setLineSpacing(look.dp(3), 1);
        LinearLayout number = look.column();
        number.setBackground(look.shape(look.raised, 16));
        number.setPadding(look.dp(14), look.dp(10), look.dp(14), look.dp(11));
        number.addView(look.label(improvement.value(), 18, look.accent, Look.BOLD));
        number.addView(look.label(improvement.meaning(), 12.5f, look.soft, Look.NORMAL));
        LinearLayout body = look.column();
        body.setPadding(look.dp(54), 0, look.dp(16), look.dp(16));
        body.addView(why);
        body.addView(number, Look.fullWidth(look.dp(12)));
        return body;
    }

    // ---- sources ----

    private View sourcesCard(String author) {
        avatar = look.badge(R.drawable.ic_github, look.strong, look.raised, 42);
        avatar.setClipToOutline(true);
        authorName = look.label("@" + author, 15, look.strong, Look.MEDIUM);
        authorBio = look.label(text.author, 12.5f, look.soft, Look.NORMAL);
        LinearLayout card = look.card();
        card.addView(link(avatar, authorName, authorBio, GITHUB + author));
        divide(card, 72);
        card.addView(repository("SmoothOrigin", text.sourceCode, author + "/SmoothOrigin"));
        divide(card, 72);
        card.addView(repository("Thermal Killer", text.thermalKiller, author + "/" + ThermalKiller.REPOSITORY));
        divide(card, 72);
        card.addView(repository("OriginGenie", text.originGenie, author + "/OriginGenie-OS6"));
        return card;
    }

    private View repository(String name, String details, String path) {
        return link(look.badge(R.drawable.ic_github, look.strong, look.raised, 42),
                look.label(name, 15, look.strong, Look.MEDIUM),
                look.label(details, 12.5f, look.soft, Look.NORMAL), GITHUB + path);
    }

    private View link(View icon, TextView name, TextView details, String address) {
        LinearLayout words = look.column();
        words.addView(name);
        words.addView(details);
        LinearLayout link = look.row(words, icon, words, look.icon(R.drawable.ic_open, look.soft, 20));
        link.setPadding(look.dp(16), look.dp(12), look.dp(14), look.dp(12));
        look.onTap(link, () -> actions.open(address));
        return link;
    }

    /** Replaces the plain user name once GitHub has answered. */
    void showProfile(String name, String bio, Bitmap picture) {
        if (picture != null) {
            avatar.setPadding(0, 0, 0, 0);
            avatar.setImageTintList(null);
            avatar.setImageBitmap(picture);
        }
        if (!name.isEmpty()) {
            authorName.setText(name);
        }
        if (!bio.isEmpty()) {
            authorBio.setText(bio);
        }
    }

    // ---- header and settings ----

    private View header() {
        ImageView logo = new ImageView(look.context);
        logo.setImageResource(R.drawable.ic_launcher);
        logo.setLayoutParams(new LinearLayout.LayoutParams(look.dp(46), look.dp(46)));
        LinearLayout names = look.column();
        names.addView(look.label("SmoothOrigin", 21, look.strong, Look.BOLD));
        names.addView(look.label(text.subtitle, 12.5f, look.soft, Look.NORMAL));
        ImageView button = look.badge(R.drawable.ic_settings, look.strong, look.surface, 44);
        button.setContentDescription(text.settings);
        look.onTap(button, () -> {
            animateChange();
            showSettings(!areSettingsShown());
        });
        return look.row(names, logo, names, button);
    }

    private View settingsCard(int theme, int language) {
        LinearLayout card = look.card();
        card.setPadding(look.dp(16), look.dp(16), look.dp(16), look.dp(16));
        card.addView(look.label(text.theme, 14, look.strong, Look.MEDIUM));
        card.addView(choices(Config.KEY_THEME, theme, text.system, text.light, text.dark),
                Look.fullWidth(look.dp(8)));
        card.addView(look.label(text.language, 14, look.strong, Look.MEDIUM), Look.fullWidth(look.dp(16)));
        card.addView(choices(Config.KEY_LANG, language, text.system, "VI", "EN", "中文", "RU"),
                Look.fullWidth(look.dp(8)));
        TextView restart = look.label(text.launcherButton, 14, look.accent, Look.MEDIUM);
        restart.setGravity(Gravity.CENTER);
        restart.setPadding(look.dp(12), look.dp(12), look.dp(12), look.dp(12));
        restart.setBackground(look.shape(look.raised, 14));
        look.onTap(restart, actions::restartLauncher);
        card.addView(restart, Look.fullWidth(look.dp(18)));
        return card;
    }

    /** A row of options; the position is what gets saved. */
    private View choices(String key, int selected, String... names) {
        LinearLayout bar = new LinearLayout(look.context);
        bar.setPadding(look.dp(3), look.dp(3), look.dp(3), look.dp(3));
        bar.setBackground(look.shape(look.raised, 14));
        for (int i = 0; i < names.length; i++) {
            int position = i;
            boolean chosen = i == selected;
            TextView option = look.label(names[i], 13, chosen ? look.accent : look.soft,
                    chosen ? Look.BOLD : Look.NORMAL);
            option.setGravity(Gravity.CENTER);
            option.setMaxLines(1);
            option.setPadding(look.dp(4), look.dp(9), look.dp(4), look.dp(9));
            option.setBackground(chosen ? look.shape(look.surface, 11) : null);
            option.setOnClickListener(tapped -> actions.choose(key, position));
            // Every option gets the room its text needs, the rest is shared.
            bar.addView(option, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        return bar;
    }

    // ---- small pieces ----

    private void heading(String title, String details) {
        page.addView(look.label(title, 18, look.strong, Look.BOLD), Look.fullWidth(look.dp(28)));
        if (details != null) {
            TextView words = look.label(details, 13.5f, look.soft, Look.NORMAL);
            words.setLineSpacing(look.dp(3), 1);
            page.addView(words, Look.fullWidth(look.dp(4)));
        }
    }

    private TextView small(String words, int gravity) {
        TextView small = look.label(words, 12, look.soft, Look.NORMAL);
        small.setGravity(gravity);
        return small;
    }

    /** A thin line below the last entry of a card, starting where the text of the entries starts. */
    private void divide(LinearLayout card, int start) {
        if (card.getChildCount() == 0) {
            return;
        }
        View line = new View(look.context);
        line.setBackgroundColor(look.line);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, look.dp(1));
        params.leftMargin = look.dp(start);
        card.addView(line, params);
    }

    /** Cards further down move along when something above them unfolds. */
    private void animateChange() {
        TransitionManager.beginDelayedTransition(page, new TransitionSet()
                .addTransition(new ChangeBounds()).addTransition(new Fade()).setDuration(UNFOLD_MS));
    }

    /** The version of the installed app. */
    static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
