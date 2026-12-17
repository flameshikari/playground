package pw.hexed.prettyfox;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.Switch;
import android.widget.TextView;

public final class SettingsActivity extends Activity {
    private int systemColor(int id, int fallback) {
        try {
            return getResources().getColor(id, getTheme());
        } catch (Resources.NotFoundException ignored) {
            return fallback;
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String versionName() {
        try {
            return getPackageManager()
                    .getPackageInfo(getPackageName(), 0)
                    .versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            return "";
        }
    }

    private GradientDrawable rounded(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private TextView text(String value, int color, float size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        return view;
    }

    private LinearLayout toggleCard(
            String title,
            String summary,
            String key,
            boolean defaultValue,
            SharedPreferences preferences,
            int surface,
            int surfaceHigh,
            int primary,
            int onPrimary,
            int onSurface,
            int onSurfaceVariant,
            int outline) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(20), dp(20), dp(14), dp(20));
        card.setBackground(rounded(surface, 24));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView label = text(title, onSurface, 18);
        label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
        labels.addView(label);
        TextView description = text(summary, onSurfaceVariant, 14);
        description.setPadding(0, dp(5), dp(12), 0);
        labels.addView(description);
        card.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int[][] states = new int[][] {
                new int[] {android.R.attr.state_checked},
                new int[] {-android.R.attr.state_checked}
        };
        Switch toggle = new Switch(this);
        toggle.setShowText(false);
        toggle.setChecked(preferences.getBoolean(key, defaultValue));
        toggle.setThumbTintList(new ColorStateList(
                states, new int[] {onPrimary, outline}));
        toggle.setTrackTintList(new ColorStateList(
                states, new int[] {primary, surfaceHigh}));
        toggle.setOnCheckedChangeListener((button, checked) ->
                preferences.edit().putBoolean(key, checked).apply());
        card.addView(toggle);
        card.setOnClickListener(view -> toggle.setChecked(!toggle.isChecked()));
        return card;
    }

    private void addGap(LinearLayout root) {
        Space gap = new Space(this);
        root.addView(gap, new LinearLayout.LayoutParams(1, dp(8)));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        boolean dark = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int background = systemColor(
                dark ? android.R.color.system_neutral1_900
                        : android.R.color.system_neutral1_10,
                dark ? Color.rgb(28, 27, 31) : Color.rgb(255, 251, 254));
        int surface = systemColor(
                dark ? android.R.color.system_neutral1_800
                        : android.R.color.system_neutral1_50,
                dark ? Color.rgb(35, 34, 39) : Color.rgb(247, 242, 247));
        int surfaceHigh = systemColor(
                dark ? android.R.color.system_neutral1_700
                        : android.R.color.system_neutral1_100,
                dark ? Color.rgb(46, 45, 50) : Color.rgb(232, 226, 232));
        int primary = systemColor(
                dark ? android.R.color.system_accent1_200
                        : android.R.color.system_accent1_600,
                dark ? Color.rgb(208, 188, 255) : Color.rgb(103, 80, 164));
        int onPrimary = systemColor(
                dark ? android.R.color.system_accent1_800
                        : android.R.color.system_accent1_10,
                dark ? Color.rgb(56, 30, 114) : Color.WHITE);
        int primaryContainer = systemColor(
                dark ? android.R.color.system_accent1_700
                        : android.R.color.system_accent1_100,
                dark ? Color.rgb(79, 55, 139) : Color.rgb(234, 221, 255));
        int onPrimaryContainer = systemColor(
                dark ? android.R.color.system_accent1_100
                        : android.R.color.system_accent1_900,
                dark ? Color.rgb(234, 221, 255) : Color.rgb(33, 0, 93));
        int onSurface = systemColor(
                dark ? android.R.color.system_neutral1_100
                        : android.R.color.system_neutral1_900,
                dark ? Color.rgb(230, 225, 229) : Color.rgb(29, 27, 30));
        int onSurfaceVariant = systemColor(
                dark ? android.R.color.system_neutral2_200
                        : android.R.color.system_neutral2_700,
                dark ? Color.rgb(202, 196, 208) : Color.rgb(73, 69, 79));
        int outline = systemColor(
                dark ? android.R.color.system_neutral2_400
                        : android.R.color.system_neutral2_500,
                dark ? Color.rgb(147, 143, 153) : Color.rgb(121, 116, 126));

        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(background);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(20));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout appBar = new LinearLayout(this);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);
        appBar.setPadding(dp(16), dp(14), dp(14), dp(14));
        appBar.setBackground(rounded(surface, 28));

        ImageView logo = new ImageView(this);
        logo.setImageResource(pw.hexed.prettyfox.R.drawable.ic_launcher_source);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        appBar.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout appBarLabels = new LinearLayout(this);
        appBarLabels.setOrientation(LinearLayout.VERTICAL);
        appBarLabels.setGravity(Gravity.CENTER_VERTICAL);
        appBarLabels.setPadding(dp(13), 0, dp(8), 0);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Prettyfox", onSurface, 23);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        titleRow.addView(title);
        TextView versionBadge = text(
                versionName(), onPrimaryContainer, 12);
        versionBadge.setTypeface(
                versionBadge.getTypeface(), android.graphics.Typeface.BOLD);
        versionBadge.setGravity(Gravity.CENTER);
        versionBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        versionBadge.setBackground(rounded(primaryContainer, 14));
        LinearLayout.LayoutParams versionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        versionParams.setMargins(dp(10), 0, 0, 0);
        titleRow.addView(versionBadge, versionParams);
        appBarLabels.addView(titleRow);

        TextView subtitle = text(
                "Colors and UI improvements for Firefox",
                onSurfaceVariant,
                13);
        subtitle.setSingleLine(true);
        appBarLabels.addView(subtitle);
        appBar.addView(appBarLabels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(appBar);

        Space headerSpace = new Space(this);
        root.addView(headerSpace, new LinearLayout.LayoutParams(1, dp(18)));

        TextView restart = text("Restart Firefox", onPrimaryContainer, 16);
        restart.setTypeface(
                restart.getTypeface(), android.graphics.Typeface.BOLD);
        restart.setGravity(Gravity.CENTER);
        restart.setPadding(dp(20), dp(15), dp(20), dp(15));
        restart.setBackground(rounded(primaryContainer, 22));
        restart.setClickable(true);
        restart.setFocusable(true);
        restart.setOnClickListener(view -> restartFirefox());
        root.addView(restart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        Space restartGap = new Space(this);
        root.addView(restartGap, new LinearLayout.LayoutParams(1, dp(22)));

        SharedPreferences preferences = getSharedPreferences("prettyfox", 0);
        root.addView(toggleCard(
                "Monet Colorization",
                "Apply the complete system Material You color palette",
                SettingsProvider.KEY_MONET_COLORIZATION,
                true,
                preferences,
                surface,
                surfaceHigh,
                primary,
                onPrimary,
                onSurface,
                onSurfaceVariant,
                outline), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        addGap(root);
        root.addView(toggleCard(
                "Better UI",
                "Improve layouts, spacing, shapes, menus and tab styling",
                SettingsProvider.KEY_BETTER_UI,
                true,
                preferences,
                surface,
                surfaceHigh,
                primary,
                onPrimary,
                onSurface,
                onSurfaceVariant,
                outline), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        addGap(root);
        root.addView(toggleCard(
                "Immersive mode",
                "Hide the navigation bar while scrolling down",
                SettingsProvider.KEY_IMMERSIVE_MODE,
                true,
                preferences,
                surface,
                surfaceHigh,
                primary,
                onPrimary,
                onSurface,
                onSurfaceVariant,
                outline), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(scroll);
    }

    private void restartFirefox() {
        SharedPreferences preferences = getSharedPreferences("prettyfox", 0);
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .setClassName("org.mozilla.firefox", "org.mozilla.firefox.App")
                .putExtra(SettingsProvider.EXTRA_RESTART, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        intent.putExtra(
                SettingsProvider.KEY_MONET_COLORIZATION,
                preferences.getBoolean(
                        SettingsProvider.KEY_MONET_COLORIZATION, true));
        intent.putExtra(
                SettingsProvider.KEY_BETTER_UI,
                preferences.getBoolean(
                        SettingsProvider.KEY_BETTER_UI, true));
        intent.putExtra(
                SettingsProvider.KEY_IMMERSIVE_MODE,
                preferences.getBoolean(
                        SettingsProvider.KEY_IMMERSIVE_MODE, true));
        startActivity(intent);
    }
}
