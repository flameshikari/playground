package pw.hexed.prettyfox;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.RadioButton;
import android.widget.RatingBar;
import android.widget.TextView;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public final class FirefoxMonetModule extends XposedModule {

    private static final String ACORN_COLORS =
            "mozilla.components.compose.base.theme.AcornColorsKt";
    private static final String DYNAMIC_OVERLAY_DARK =
            "ThemeOverlay.Material3.DynamicColors.Dark";
    private static final String DYNAMIC_OVERLAY_LIGHT =
            "ThemeOverlay.Material3.DynamicColors.Light";

    private static final Set<String> FIREFOX_PACKAGES = new HashSet<>(Arrays.asList(
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "org.mozilla.fenix.nightly",
            "org.mozilla.fenix"
    ));

    private String processName;
    private static volatile MaterialYouScheme dynamicDark;
    private static volatile MaterialYouScheme dynamicLight;
    private static volatile boolean monetColorization = true;
    private static volatile boolean betterUi = true;
    private static volatile boolean immersiveMode = true;
    private static final String TARGET_SETTINGS = "prettyfox_module_settings";
    private static final java.util.Map<Activity, Boolean> immersiveStatusHidden =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Boolean> immersiveNavbarHidden =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Float> toolbarOffsets =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Float> toolbarPeakOffsets =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Float> toolbarRevealDistances =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Boolean> toolbarRevealUnlocked =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Float> toolbarHideDistances =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Boolean> toolbarHideUnlocked =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Boolean> toolbarScrollingDown =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Float> statusHideDistances =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<View, Float> statusRevealDistances =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Long> navbarTransitionTimes =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Long> statusTransitionTimes =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Boolean> blackStatusBars =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Integer> statusColorsBeforeBlack =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, android.animation.ValueAnimator>
            statusColorAnimators =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Integer> immersiveLayoutFlags =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Boolean> immersiveInsetsInstalled =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, Integer> originalCutoutModes =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, InteractiveBarsState>
            interactiveBarsStates =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<Activity, FullscreenRootState>
            fullscreenRootStates =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final ThreadLocal<Boolean> settingImmersiveStatusBar =
            ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> stylingListTab =
            ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> stylingAddressProgress =
            ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Object[]> deferredExtensions = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> insertingExtensions =
            ThreadLocal.withInitial(() -> false);

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        processName = param.getProcessName();
        log(Log.INFO, "FirefoxMonet",
                "loaded in " + processName + " using API " + getApiVersion());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        String packageName = param.getPackageName();
        if (!FIREFOX_PACKAGES.contains(packageName)
                || !packageName.equals(processName)
                || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }

        ClassLoader classLoader = param.getClassLoader();
        loadEarlySettings(packageName);
        install("Activity lifecycle",
                () -> hookActivityTheme(packageName, classLoader));
        install("Activity theme changes",
                () -> hookActivityThemeChanges(packageName));
        if (monetColorization) {
            install("legacy resource colors",
                    () -> hookResourceColors(packageName));
            install("Compose FirefoxTheme",
                    () -> hookComposeTheme(classLoader));
            install("Firefox toolbar helper",
                    () -> hookFirefoxToolbars(classLoader));
            install("HomeActivity toolbar",
                    () -> hookHomeActivity(classLoader));
            install("Homepage background",
                    () -> hookHomepageBackground(classLoader));
            install("Homepage toolbar colors",
                    () -> hookComposeColorResources(classLoader));
            install("Homepage toolbar scheme",
                    () -> hookHomepageToolbarScheme(classLoader));
            install("Browser toolbar surfaces",
                    () -> hookBrowserToolbarBackgrounds(classLoader));
            install("Gecko loading background",
                    () -> hookGeckoLoadingBackground(classLoader));
            install("Material switches",
                    () -> hookMaterialSwitches(classLoader));
            install("Radio buttons",
                    () -> hookRadioButtons());
            install("Tabs selection toolbar",
                    () -> hookTabsSelectionToolbar(classLoader));
            install("Tabs snackbar",
                    () -> hookTabsSnackbar(classLoader));
            install("Compose icons",
                    () -> hookComposeIcons(classLoader));
            install("Preference category headings",
                    () -> hookPreferenceCategoryHeadings(classLoader));
            install("Progress indicators",
                    () -> hookProgressIndicators(classLoader));
            install("Synced tab links",
                    () -> hookSyncedTabLinks(classLoader));
            install("Homepage section heading colors",
                    () -> hookHomepageSectionHeadings(classLoader));
            install("Search popup icon colors",
                    () -> hookSearchPopupImages(classLoader));
            install("System bar colors",
                    () -> hookNavigationBar(classLoader));
        }
        if (immersiveMode) {
            install("Immersive browser toolbar",
                    () -> hookImmersiveBrowserToolbar(classLoader));
        }
        if (betterUi) {
            install("Private toolbar badge",
                    () -> hookPrivateToolbarBadge(classLoader));
            install("Main menu order",
                    () -> hookMainMenuOrder(classLoader));
            install("Search selector menu",
                    () -> hookSearchSelectorMenu(classLoader));
            install("Homepage wordmark",
                    () -> hookHomepageWordmark(classLoader));
            install("Tabs content spacing",
                    () -> hookTabsContentSpacing(classLoader));
            install("AI controls layout",
                    () -> hookAiControls(classLoader));
        }
        if (monetColorization || betterUi) {
            install("Preference screen appearance",
                    () -> hookPreferenceScreens(classLoader));
            install("Popup appearance",
                    () -> hookPopupWindows());
            install("Compose surface appearance",
                    () -> hookComposeElevation(classLoader));
            install("About and Extensions styling",
                    () -> hookLegacyScreenInflation(packageName));
            install("Tab appearance",
                    () -> hookTabsAccents(classLoader));
            install("Tab list appearance",
                    () -> hookTabListSurfaces(classLoader));
        }
        log(Log.INFO, "FirefoxMonet",
                "Material You hook installation completed for " + packageName);
    }

    private void install(String component, ThrowingRunnable installer) {
        try {
            installer.run();
            log(Log.INFO, "FirefoxMonet", component + " hooks installed");
        } catch (Throwable error) {
            log(Log.ERROR, "FirefoxMonet",
                    component + " hooks failed; continuing", error);
        }
    }

    private interface ThrowingRunnable {
        void run() throws Throwable;
    }

    private void hookActivityTheme(String packageName, ClassLoader classLoader)
            throws NoSuchMethodException {
        Method onCreate = Activity.class.getDeclaredMethod("onCreate", Bundle.class);
        hook(onCreate)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Activity activity = (Activity) chain.getThisObject();
                    if (activity != null && packageName.equals(activity.getPackageName())) {
                        consumeRestartIntent(activity, activity.getIntent());
                        applyDynamicTheme(activity, packageName, classLoader);
                    }
                    return chain.proceed();
                });

        Method onNewIntent = Activity.class.getDeclaredMethod(
                "onNewIntent", Intent.class);
        hook(onNewIntent)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Activity activity = (Activity) chain.getThisObject();
                    if (activity != null
                            && packageName.equals(activity.getPackageName())) {
                        consumeRestartIntent(
                                activity, (Intent) chain.getArg(0));
                    }
                    return chain.proceed();
                });

        Method onResume = Activity.class.getDeclaredMethod("onResume");
        hook(onResume)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Activity activity = (Activity) chain.getThisObject();
                    if (activity != null && packageName.equals(activity.getPackageName())) {
                        if (monetColorization) {
                            setWindowSurface(activity);
                            MaterialYouScheme scheme =
                                    isDark(activity.getResources())
                                            ? dynamicDark : dynamicLight;
                            if (scheme != null) {
                                activity.getWindow().setStatusBarColor(
                                        scheme.surfaceContainerHigh);
                                activity.getWindow().setNavigationBarColor(
                                        scheme.surfaceContainerHigh);
                            }
                            activity.getWindow().getDecorView().post(
                                    () -> recolorViewTree(
                                            activity.getWindow().getDecorView()));
                        }
                    }
                    return result;
                });
    }

    private static void recolorViewTree(View view) {
        if (!monetColorization) {
            return;
        }
        MaterialYouScheme scheme = isDark(view.getResources())
                ? dynamicDark
                : dynamicLight;
        if (scheme == null) {
            scheme = MaterialYouScheme.load(isDark(view.getResources()));
        }
        if (scheme == null) {
            return;
        }

        Drawable background = view.getBackground();
        if (background instanceof ColorDrawable) {
            ColorDrawable color = (ColorDrawable) background;
            Integer replacement = staticMaterialColor(color.getColor(), scheme);
            if (replacement != null) {
                color.setColor(replacement);
                view.invalidate();
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                recolorViewTree(group.getChildAt(index));
            }
        }
        applyMaterialSwitchColors(view, scheme);
        applyRadioButtonColors(view, scheme);
        applyNamedViewColors(view, scheme);
    }

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper) {
            if (current instanceof Activity) {
                return (Activity) current;
            }
            Context next = ((android.content.ContextWrapper) current).getBaseContext();
            if (next == current) {
                break;
            }
            current = next;
        }
        return current instanceof Activity ? (Activity) current : null;
    }

    private static View findVisibleEngineView(View view) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return null;
        }
        String className = view.getClass().getName();
        if (("mozilla.components.browser.engine.gecko.GeckoEngineView"
                .equals(className)
                || "org.mozilla.geckoview.GeckoView".equals(className))
                && view.isShown()) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                View engine = findVisibleEngineView(group.getChildAt(index));
                if (engine != null) {
                    return engine;
                }
            }
        }
        return null;
    }

    private static boolean isPageAtTop(View toolbar) {
        Activity activity = findActivity(toolbar.getContext());
        if (activity == null) {
            return false;
        }
        View engine = findVisibleEngineView(
                activity.getWindow().getDecorView());
        if (engine == null) {
            return false;
        }
        if ("mozilla.components.browser.engine.gecko.GeckoEngineView"
                .equals(engine.getClass().getName())) {
            try {
                Object stateFlow = engine.getClass()
                        .getMethod("getVerticalScrollPosition")
                        .invoke(engine);
                Method getValue = stateFlow.getClass()
                        .getMethod("getValue");
                getValue.setAccessible(true);
                Object value = getValue.invoke(stateFlow);
                if (value instanceof Number) {
                    return ((Number) value).floatValue() <= 0.5f;
                }
            } catch (ReflectiveOperationException ignored) {
                // Fall through to the Android scrolling contract.
            }
        }
        return !engine.canScrollVertically(-1);
    }

    private void hookGeckoLoadingBackground(ClassLoader classLoader)
            throws Exception {
        Class<?> geckoView = Class.forName(
                "org.mozilla.geckoview.GeckoView", false, classLoader);
        Method cover = geckoView.getDeclaredMethod(
                "coverUntilFirstPaint", int.class);
        hook(cover)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    MaterialYouScheme scheme = dynamicDark;
                    if (scheme == null) {
                        return chain.proceed();
                    }
                    return chain.proceed(
                            new Object[]{scheme.surface});
                });
        Method defaultColor = geckoView.getDeclaredMethod("defaultColor");
        defaultColor.setAccessible(true);
        hook(defaultColor)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    MaterialYouScheme scheme = dynamicDark;
                    return scheme == null
                            ? chain.proceed() : scheme.surface;
                });
    }

    private static void setImmersiveStatusColor(
            Activity activity, int color) {
        settingImmersiveStatusBar.set(true);
        try {
            activity.getWindow().setStatusBarColor(color);
        } finally {
            settingImmersiveStatusBar.set(false);
        }
    }

    private static void animateStatusBarColor(
            Activity activity, int targetColor) {
        android.animation.ValueAnimator previous =
                statusColorAnimators.remove(activity);
        if (previous != null) {
            previous.cancel();
        }
        android.animation.ValueAnimator animator =
                android.animation.ValueAnimator.ofArgb(
                        activity.getWindow().getStatusBarColor(),
                        targetColor);
        animator.setDuration(220L);
        animator.setInterpolator(
                new android.view.animation.AccelerateDecelerateInterpolator());
        animator.addUpdateListener(value ->
                setImmersiveStatusColor(
                        activity, (Integer) value.getAnimatedValue()));
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                statusColorAnimators.remove(activity);
            }
        });
        statusColorAnimators.put(activity, animator);
        animator.start();
    }

    private static void setStatusBarHidden(Activity activity, boolean hidden) {
        Boolean previous = immersiveStatusHidden.get(activity);
        if (previous != null && previous == hidden) {
            return;
        }
        immersiveStatusHidden.put(activity, hidden);
        statusTransitionTimes.put(activity, android.os.SystemClock.uptimeMillis());
        settingImmersiveStatusBar.set(true);
        try {
            MaterialYouScheme scheme = isDark(activity.getResources())
                    ? dynamicDark : dynamicLight;
            activity.getWindow().setStatusBarColor(
                    hidden
                            ? android.graphics.Color.TRANSPARENT
                            : scheme != null
                                    ? scheme.surfaceContainerHigh
                                    : android.graphics.Color.BLACK);
        } finally {
            settingImmersiveStatusBar.set(false);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.getWindow().setStatusBarContrastEnforced(false);
        }
        View decor = activity.getWindow().getDecorView();
        setStatusBarSurfaceOverlayVisible(activity, !hidden);
        updateImmersiveWindowLayout(activity);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller =
                    activity.getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController
                                .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (hidden) {
                    controller.hide(android.view.WindowInsets.Type.statusBars());
                } else {
                    controller.show(android.view.WindowInsets.Type.statusBars());
                }
                activity.getWindow().getDecorView().post(
                        () -> updateImmersiveWindowLayout(activity));
                activity.getWindow().getDecorView().postDelayed(
                        () -> updateImmersiveWindowLayout(activity), 120L);
                activity.getWindow().getDecorView().postDelayed(
                        () -> updateImmersiveWindowLayout(activity), 400L);
                activity.getWindow().getDecorView().postDelayed(
                        () -> updateImmersiveWindowLayout(activity), 900L);
                return;
            }
        }
        int flags = decor.getSystemUiVisibility();
        if (hidden) {
            flags |= View.SYSTEM_UI_FLAG_FULLSCREEN;
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_FULLSCREEN;
        }
        decor.setSystemUiVisibility(flags);
    }

    private static void updateImmersiveWindowLayout(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        boolean statusHidden = Boolean.TRUE.equals(
                immersiveStatusHidden.get(activity));
        boolean navbarHidden = Boolean.TRUE.equals(
                immersiveNavbarHidden.get(activity));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.getWindow().setDecorFitsSystemWindows(
                    !(statusHidden || navbarHidden));
            if (statusHidden || navbarHidden) {
                View.OnApplyWindowInsetsListener listener = (view, insets) -> {
                    int hiddenTypes = 0;
                    if (Boolean.TRUE.equals(
                            immersiveStatusHidden.get(activity))) {
                        hiddenTypes |= android.view.WindowInsets.Type.statusBars();
                    }
                    if (Boolean.TRUE.equals(
                            immersiveNavbarHidden.get(activity))) {
                        hiddenTypes |= android.view.WindowInsets.Type.navigationBars();
                    }
                    if (hiddenTypes == 0) {
                        return insets;
                    }
                    return new android.view.WindowInsets.Builder(insets)
                            .setInsets(hiddenTypes, android.graphics.Insets.NONE)
                            .setInsetsIgnoringVisibility(
                                    hiddenTypes, android.graphics.Insets.NONE)
                            .setVisible(hiddenTypes, false)
                            .build();
                };
                decor.setOnApplyWindowInsetsListener(listener);
                immersiveInsetsInstalled.put(activity, true);
            } else if (immersiveInsetsInstalled.remove(activity) != null) {
                decor.setOnApplyWindowInsetsListener(null);
            }
        }
        int flags = decor.getSystemUiVisibility();
        if (statusHidden || navbarHidden) {
            immersiveLayoutFlags.putIfAbsent(activity, flags);
            flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (statusHidden) {
                flags |= View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            }
            if (navbarHidden) {
                flags |= View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            }
            activity.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_NO_LIMITS
                            | android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_IN_OVERSCAN);
            if (statusHidden) {
                android.view.WindowManager.LayoutParams attributes =
                        activity.getWindow().getAttributes();
                originalCutoutModes.putIfAbsent(
                        activity, attributes.layoutInDisplayCutoutMode);
                attributes.layoutInDisplayCutoutMode =
                        android.view.WindowManager.LayoutParams
                                .LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
                activity.getWindow().setAttributes(attributes);
                activity.getWindow().addFlags(
                        android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
            } else {
                activity.getWindow().clearFlags(
                        android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
                Integer originalCutoutMode =
                        originalCutoutModes.remove(activity);
                if (originalCutoutMode != null) {
                    android.view.WindowManager.LayoutParams attributes =
                            activity.getWindow().getAttributes();
                    attributes.layoutInDisplayCutoutMode =
                            originalCutoutMode;
                    activity.getWindow().setAttributes(attributes);
                }
            }
        } else {
            Integer original = immersiveLayoutFlags.remove(activity);
            if (original != null) {
                flags = original;
            }
            activity.getWindow().clearFlags(
                    android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_NO_LIMITS
                            | android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_IN_OVERSCAN
                            | android.view.WindowManager.LayoutParams
                            .FLAG_FULLSCREEN);
            Integer originalCutoutMode = originalCutoutModes.remove(activity);
            if (originalCutoutMode != null) {
                android.view.WindowManager.LayoutParams attributes =
                        activity.getWindow().getAttributes();
                attributes.layoutInDisplayCutoutMode = originalCutoutMode;
                activity.getWindow().setAttributes(attributes);
            }
        }
        decor.setSystemUiVisibility(flags);
        decor.requestLayout();
        decor.requestApplyInsets();
        if (statusHidden && navbarHidden) {
            installFullscreenRootLayout(activity);
        } else {
            restoreFullscreenRootLayout(activity);
        }
    }

    private static void installFullscreenRootLayout(Activity activity) {
        if (fullscreenRootStates.containsKey(activity)) {
            return;
        }
        View decor = activity.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)
                || ((ViewGroup) decor).getChildCount() == 0) {
            return;
        }
        View root = decor.findViewById(android.R.id.content);
        if (root == null) {
            root = ((ViewGroup) decor).getChildAt(0);
        }
        final View fullscreenRoot = root;
        FullscreenRootState state = new FullscreenRootState(
                fullscreenRoot, fullscreenRoot.getTranslationY());
        state.listener = () -> {
            if (!Boolean.TRUE.equals(immersiveStatusHidden.get(activity))
                    || !Boolean.TRUE.equals(
                    immersiveNavbarHidden.get(activity))) {
                return true;
            }
            int width = decor.getWidth();
            int height = decor.getHeight();
            if (width <= 0 || height <= 0) {
                return true;
            }
            int[] location = new int[2];
            fullscreenRoot.getLocationInWindow(location);
            float targetTranslation =
                    fullscreenRoot.getTranslationY() - location[1];
            if (Math.abs(fullscreenRoot.getTranslationY()
                    - targetTranslation) > 0.5f) {
                fullscreenRoot.setTranslationY(targetTranslation);
            }
            if (fullscreenRoot.getMeasuredWidth() != width
                    || fullscreenRoot.getMeasuredHeight() != height) {
                fullscreenRoot.measure(
                        View.MeasureSpec.makeMeasureSpec(
                                width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(
                                height, View.MeasureSpec.EXACTLY));
                fullscreenRoot.layout(
                        fullscreenRoot.getLeft(), fullscreenRoot.getTop(),
                        fullscreenRoot.getLeft() + width,
                        fullscreenRoot.getTop() + height);
            }
            return true;
        };
        fullscreenRootStates.put(activity, state);
        fullscreenRoot.getViewTreeObserver()
                .addOnPreDrawListener(state.listener);
        fullscreenRoot.invalidate();
    }

    private static void restoreFullscreenRootLayout(Activity activity) {
        FullscreenRootState state = fullscreenRootStates.remove(activity);
        if (state == null) {
            return;
        }
        if (state.root.getViewTreeObserver().isAlive()) {
            state.root.getViewTreeObserver().removeOnPreDrawListener(
                    state.listener);
        }
        state.root.setTranslationY(state.translationY);
        state.root.requestLayout();
    }

    private static final class FullscreenRootState {
        final View root;
        final float translationY;
        android.view.ViewTreeObserver.OnPreDrawListener listener;

        FullscreenRootState(View root, float translationY) {
            this.root = root;
            this.translationY = translationY;
        }
    }

    private static void setStatusBarSurfaceOverlayVisible(
            Activity activity, boolean visible) {
        View decor = activity.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) {
            return;
        }
        ViewGroup root = (ViewGroup) decor;
        final String marker = "prettyfox_status_bar_surface";
        for (int index = 0; index < root.getChildCount(); index++) {
            View child = root.getChildAt(index);
            if (marker.equals(child.getTag())) {
                child.setVisibility(visible ? View.VISIBLE : View.GONE);
                return;
            }
        }
    }

    private static void setInteractiveSystemBarsProgress(
            Activity activity,
            float progress,
            float toolbarOffset,
            boolean scrollingDown) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (progress >= 0.999f) {
                setStatusBarHidden(activity, true);
                setNavigationBarHidden(activity, true);
            } else if (progress <= 0.001f) {
                setStatusBarHidden(activity, false);
                setNavigationBarHidden(activity, false);
            }
            return;
        }
        InteractiveBarsState state = interactiveBarsStates.get(activity);
        if (state == null && progress <= 0.001f) {
            android.view.WindowInsetsController controller =
                    activity.getWindow().getInsetsController();
            if (controller != null) {
                controller.show(
                        android.view.WindowInsets.Type.statusBars()
                                | android.view.WindowInsets.Type
                                .navigationBars());
            }
            updateStatusBarSurfaceOverlayOffset(activity, 0f);
            return;
        }
        if (state == null) {
            state = new InteractiveBarsState();
            state.originalWindowFlags =
                    activity.getWindow().getAttributes().flags;
            state.originalCutoutMode = activity.getWindow().getAttributes()
                    .layoutInDisplayCutoutMode;
            interactiveBarsStates.put(activity, state);
            android.view.WindowManager.LayoutParams attributes =
                    activity.getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams
                            .LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            activity.getWindow().setAttributes(attributes);
            activity.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_IN_SCREEN
                            | android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_NO_LIMITS
                            | android.view.WindowManager.LayoutParams
                            .FLAG_LAYOUT_IN_OVERSCAN);
        }
        state.targetProgress = progress;
        state.targetOffset = toolbarOffset;
        updateInteractiveFullscreenEndpoint(
                activity, state, progress);
        updateStatusBarSurfaceOverlayOffset(activity, toolbarOffset);
        if (state.controller != null) {
            applyInteractiveBarsProgress(
                    state, progress, toolbarOffset);
            return;
        }
        if (state.requestPending) {
            return;
        }
        android.view.WindowInsetsController insetsController =
                activity.getWindow().getInsetsController();
        if (insetsController == null) {
            return;
        }
        state.requestPending = true;
        InteractiveBarsState requestedState = state;
        insetsController.controlWindowInsetsAnimation(
                android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars(),
                -1L,
                null,
                state.cancellationSignal,
                new android.view.WindowInsetsAnimationControlListener() {
                    @Override
                    public void onReady(
                            android.view.WindowInsetsAnimationController controller,
                            int types) {
                        requestedState.requestPending = false;
                        requestedState.controller = controller;
                        applyInteractiveBarsProgress(
                                requestedState,
                                requestedState.targetProgress,
                                requestedState.targetOffset);
                    }

                    @Override
                    public void onFinished(
                            android.view.WindowInsetsAnimationController controller) {
                        requestedState.requestPending = false;
                        requestedState.controller = null;
                    }

                    @Override
                    public void onCancelled(
                            android.view.WindowInsetsAnimationController controller) {
                        requestedState.requestPending = false;
                        requestedState.controller = null;
                    }
                });
    }

    private static void updateInteractiveFullscreenEndpoint(
            Activity activity,
            InteractiveBarsState state,
            float progress) {
        boolean fullscreen = progress >= 0.999f;
        if (state.fullscreenEndpoint == fullscreen) {
            return;
        }
        state.fullscreenEndpoint = fullscreen;
    }

    private static void updateStatusBarSurfaceOverlayOffset(
            Activity activity, float offset) {
        View decor = activity.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) {
            return;
        }
        ViewGroup root = (ViewGroup) decor;
        int platformStatusBackground = activity.getResources().getIdentifier(
                "statusBarBackground", "id", "android");
        int platformNavigationBackground = activity.getResources().getIdentifier(
                "navigationBarBackground", "id", "android");
        for (int index = 0; index < root.getChildCount(); index++) {
            View child = root.getChildAt(index);
            if ("prettyfox_status_bar_surface".equals(child.getTag())) {
                child.setVisibility(View.VISIBLE);
                child.setTranslationY(-Math.min(offset, child.getHeight()));
            } else if (child.getId() == platformStatusBackground) {
                child.setTranslationY(-Math.min(offset, child.getHeight()));
            } else if (child.getId() == platformNavigationBackground) {
                child.setTranslationY(Math.min(offset, child.getHeight()));
            }
        }
    }

    private static void applyInteractiveBarsProgress(
            InteractiveBarsState state, float progress, float offset) {
        android.view.WindowInsetsAnimationController controller =
                state.controller;
        if (controller == null || controller.isCancelled()
                || controller.isFinished()) {
            return;
        }
        android.graphics.Insets shown = controller.getShownStateInsets();
        android.graphics.Insets hidden = controller.getHiddenStateInsets();
        int pixelOffset = Math.max(0, Math.round(offset));
        android.graphics.Insets current = android.graphics.Insets.of(
                lerpInset(shown.left, hidden.left, progress),
                Math.max(hidden.top, shown.top - pixelOffset),
                lerpInset(shown.right, hidden.right, progress),
                Math.max(hidden.bottom, shown.bottom - pixelOffset));
        controller.setInsetsAndAlpha(current, 1f, progress);
    }

    private static int lerpInset(int start, int end, float progress) {
        return Math.round(start + (end - start) * progress);
    }

    private static void releaseInteractiveSystemBars(Activity activity) {
        InteractiveBarsState state = interactiveBarsStates.remove(activity);
        if (state == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        if (state.controller != null
                && !state.controller.isCancelled()
                && !state.controller.isFinished()) {
            state.controller.finish(true);
        }
        if (state.fullscreenEndpoint) {
            state.fullscreenEndpoint = false;
        }
        state.cancellationSignal.cancel();
        updateStatusBarSurfaceOverlayOffset(activity, 0f);
        android.view.WindowManager.LayoutParams attributes =
                activity.getWindow().getAttributes();
        attributes.layoutInDisplayCutoutMode = state.originalCutoutMode;
        attributes.flags = state.originalWindowFlags;
        activity.getWindow().setAttributes(attributes);
    }

    private static final class InteractiveBarsState {
        final android.os.CancellationSignal cancellationSignal =
                new android.os.CancellationSignal();
        android.view.WindowInsetsAnimationController controller;
        boolean requestPending;
        float targetProgress;
        float targetOffset;
        boolean fullscreenEndpoint;
        int originalWindowFlags;
        int originalCutoutMode;
    }

    private static void setNavigationBarHidden(
            Activity activity, boolean hidden) {
        Boolean previous = immersiveNavbarHidden.get(activity);
        if (previous != null && previous == hidden) {
            return;
        }
        immersiveNavbarHidden.put(activity, hidden);
        navbarTransitionTimes.put(activity, android.os.SystemClock.uptimeMillis());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller =
                    activity.getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController
                                .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (hidden) {
                    controller.hide(
                            android.view.WindowInsets.Type.navigationBars());
                } else {
                    controller.show(
                            android.view.WindowInsets.Type.navigationBars());
                }
                return;
            }
        }
        View decor = activity.getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (hidden) {
            flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        } else {
            flags &= ~(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        decor.setSystemUiVisibility(flags);
    }

    private static void showSystemBars(Activity activity) {
        releaseInteractiveSystemBars(activity);
        immersiveStatusHidden.remove(activity);
        immersiveNavbarHidden.remove(activity);
        setStatusBarHidden(activity, false);
        setNavigationBarHidden(activity, false);
    }

    private void hookImmersiveBrowserToolbar(ClassLoader classLoader)
            throws Exception {
        Class<?> topStrategy = Class.forName(
                "mozilla.components.ui.widgets.behavior."
                        + "TopViewBehaviorStrategy",
                false,
                classLoader);
        Method translate = topStrategy.getDeclaredMethod(
                "translate", View.class, float.class);
        hook(translate)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    View toolbar = (View) chain.getArg(0);
                    if (!immersiveMode
                            || !"org.mozilla.fenix.components.toolbar."
                            .concat("ScrollableToolbarComposeView")
                            .equals(toolbar.getClass().getName())) {
                        return chain.proceed();
                    }
                    // Firefox owns the toolbar motion. System bars follow its
                    // actual translation in the setTranslationY hook below.
                    if (immersiveMode) {
                        float delta = (Float) chain.getArg(1);
                        toolbarScrollingDown.put(toolbar, delta >= 0f);
                        return chain.proceed();
                    }
                    Activity activity = findActivity(toolbar.getContext());
                    float delta = (Float) chain.getArg(1);
                    float density = toolbar.getResources()
                            .getDisplayMetrics().density;
                    if (delta >= 0f) {
                        toolbarRevealDistances.put(toolbar, 0f);
                        toolbarRevealUnlocked.put(toolbar, false);
                        if (Boolean.TRUE.equals(
                                toolbarHideUnlocked.get(toolbar))) {
                            if (activity != null
                                    && Boolean.TRUE.equals(
                                    blackStatusBars.get(activity))
                                    && !Boolean.TRUE.equals(
                                    immersiveStatusHidden.get(activity))) {
                                float statusDistance =
                                        statusHideDistances.getOrDefault(
                                                toolbar, 0f) + delta;
                                statusHideDistances.put(
                                        toolbar, statusDistance);
                                if (statusDistance >= density * 64f) {
                                    statusHideDistances.put(toolbar, 0f);
                                    statusRevealDistances.put(toolbar, 0f);
                                    setStatusBarHidden(activity, true);
                                }
                            }
                            return chain.proceed();
                        }
                        float threshold = density * 64f;
                        float distance = toolbarHideDistances.getOrDefault(
                                toolbar, 0f) + delta;
                        toolbarHideDistances.put(toolbar, distance);
                        if (distance < threshold) {
                            return null;
                        }
                        toolbarHideUnlocked.put(toolbar, true);
                        float remainder = distance - threshold;
                        if (remainder <= 0f) {
                            return null;
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        arguments.set(1, remainder);
                        return chain.proceed(arguments.toArray());
                    }
                    toolbarHideDistances.put(toolbar, 0f);
                    toolbarHideUnlocked.put(toolbar, false);
                    statusHideDistances.put(toolbar, 0f);
                    if (activity != null
                            && Boolean.TRUE.equals(
                            immersiveStatusHidden.get(activity))) {
                        float statusDistance =
                                statusRevealDistances.getOrDefault(
                                        toolbar, 0f) - delta;
                        statusRevealDistances.put(toolbar, statusDistance);
                        float threshold = density * 64f;
                        if (statusDistance < threshold) {
                            return null;
                        }
                        statusRevealDistances.put(toolbar, 0f);
                        setStatusBarHidden(activity, false);
                        setNavigationBarHidden(activity, false);
                        toolbarRevealUnlocked.put(toolbar, true);
                        float remainder = statusDistance - threshold;
                        if (remainder <= 0f) {
                            return null;
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        arguments.set(1, -remainder);
                        return chain.proceed(arguments.toArray());
                    }
                    if (activity == null
                            || !Boolean.TRUE.equals(
                            immersiveNavbarHidden.get(activity))
                            || Boolean.TRUE.equals(
                            toolbarRevealUnlocked.get(toolbar))) {
                        return chain.proceed();
                    }
                    if (isPageAtTop(toolbar)) {
                        toolbarRevealDistances.put(toolbar, 0f);
                        toolbarRevealUnlocked.put(toolbar, true);
                        setNavigationBarHidden(activity, false);
                        try {
                            toolbar.getClass().getMethod("expand$1")
                                    .invoke(toolbar);
                        } catch (ReflectiveOperationException ignored) {
                            return chain.proceed();
                        }
                        return null;
                    }
                    float threshold = density * 128f;
                    float distance = toolbarRevealDistances.getOrDefault(
                            toolbar, 0f) - delta;
                    toolbarRevealDistances.put(toolbar, distance);
                    if (distance < threshold) {
                        return null;
                    }
                    toolbarRevealUnlocked.put(toolbar, true);
                    float remainder = distance - threshold;
                    if (remainder <= 0f) {
                        return null;
                    }
                    java.util.List<Object> arguments = chain.getArgs();
                    arguments.set(1, -remainder);
                    return chain.proceed(arguments.toArray());
                });

        Method setTranslationY = View.class.getDeclaredMethod(
                "setTranslationY", float.class);
        hook(setTranslationY)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    View view = (View) chain.getThisObject();
                    if (!immersiveMode
                            || !view.getClass().getName().equals(
                            "org.mozilla.fenix.components.toolbar."
                                    + "ScrollableToolbarComposeView")) {
                        return chain.proceed();
                    }
                    float density = view.getResources()
                            .getDisplayMetrics().density;
                    Activity activity = findActivity(view.getContext());
                    Object result = chain.proceed();
                    if (activity != null && view.getHeight() > 0) {
                        float offset = Math.abs(view.getTranslationY());
                        MaterialYouScheme scheme = isDark(
                                activity.getResources())
                                ? dynamicDark : dynamicLight;
                        boolean black = Boolean.TRUE.equals(
                                blackStatusBars.get(activity));
                        boolean toolbarHidden =
                                offset >= view.getHeight() - 0.5f;
                        if (!black && toolbarHidden) {
                            statusColorsBeforeBlack.put(
                                    activity,
                                    activity.getWindow().getStatusBarColor());
                            blackStatusBars.put(activity, true);
                            animateStatusBarColor(
                                    activity,
                                    android.graphics.Color.BLACK);
                            setNavigationBarHidden(activity, true);
                        } else if (black && !toolbarHidden) {
                            blackStatusBars.put(activity, false);
                            Integer restoreColor =
                                    statusColorsBeforeBlack.remove(activity);
                            if (restoreColor == null && scheme != null) {
                                restoreColor = scheme.surfaceContainerHigh;
                            }
                            if (restoreColor != null) {
                                animateStatusBarColor(
                                        activity, restoreColor);
                            }
                            setNavigationBarHidden(activity, false);
                        }
                        if (immersiveMode) {
                            return result;
                        }
                        Float previous = toolbarOffsets.put(view, offset);
                        boolean navbarHidden = Boolean.TRUE.equals(
                                immersiveNavbarHidden.get(activity));
                        long lastTransition = navbarTransitionTimes.getOrDefault(
                                activity, 0L);
                        boolean transitionSettled =
                                android.os.SystemClock.uptimeMillis()
                                        - lastTransition >= 240L;
                        boolean scrollingDown = previous != null
                                && offset > previous + density * 1.5f;
                        if (previous != null && transitionSettled) {
                            if (!navbarHidden && scrollingDown) {
                                setNavigationBarHidden(activity, true);
                                toolbarPeakOffsets.put(view, offset);
                            } else if (navbarHidden) {
                                float peak = Math.max(
                                        offset,
                                        toolbarPeakOffsets.getOrDefault(
                                                view, offset));
                                toolbarPeakOffsets.put(view, peak);
                                if (offset < peak - density * 10f) {
                                    setNavigationBarHidden(activity, false);
                                    toolbarPeakOffsets.put(view, offset);
                                }
                            }
                        }
                        if (offset <= density
                                && Boolean.TRUE.equals(
                                toolbarRevealUnlocked.get(view))) {
                            setNavigationBarHidden(activity, false);
                            toolbarRevealUnlocked.put(view, false);
                            toolbarRevealDistances.put(view, 0f);
                        }
                        if (offset <= density) {
                            toolbarHideDistances.put(view, 0f);
                            toolbarHideUnlocked.put(view, false);
                            statusHideDistances.put(view, 0f);
                            statusRevealDistances.put(view, 0f);
                        }
                    }
                    return result;
                });
    }

    private static void applyNamedViewColors(View view, MaterialYouScheme scheme) {
        int id = view.getId();
        if (id == View.NO_ID) {
            return;
        }
        try {
            String name = view.getResources().getResourceEntryName(id);
            if (name.equals("search_engine_wrapper")
                    || name.equals("mozac_browser_toolbar_background")
                    || name.equals("mozac_browser_toolbar_container")) {
                view.setBackgroundColor(scheme.surface);
            }
            if (betterUi && (name.contains("divider") || name.contains("separator"))) {
                view.setVisibility(View.GONE);
            }
            if (betterUi && name.equals("add_on_icon")) {
                view.setBackground(null);
            }
            if ((name.equals("rating_view") || name.equals("rating"))
                    && view instanceof RatingBar) {
                applyRatingBarColors((RatingBar) view, scheme.primary);
            }
            if (view instanceof ImageView
                    && !name.equals("add_on_icon")
                    && !name.equals("allowed_in_private_browsing_label")
                    && !name.contains("favicon")
                    && !name.contains("logo")
                    && !name.contains("avatar")) {
                ((ImageView) view).setImageTintList(ColorStateList.valueOf(scheme.primary));
            }
        } catch (Resources.NotFoundException ignored) {
            // Runtime-generated ids have no resource name.
        }
    }

    private static void applyRatingBarColors(RatingBar ratingBar, int accent) {
        ColorStateList colors = ColorStateList.valueOf(accent);
        ratingBar.setProgressTintList(colors);
        ratingBar.setSecondaryProgressTintList(colors);
        ratingBar.setProgressBackgroundTintList(colors);
        Drawable progress = ratingBar.getProgressDrawable();
        if (progress != null) {
            progress.mutate().setTint(accent);
        }
    }

    private static void applyRadioButtonColors(View view, MaterialYouScheme scheme) {
        if (!(view instanceof RadioButton)) {
            return;
        }
        int[][] states = {
                {android.R.attr.state_enabled, android.R.attr.state_checked},
                {android.R.attr.state_enabled, -android.R.attr.state_checked},
                {-android.R.attr.state_enabled, android.R.attr.state_checked},
                {-android.R.attr.state_enabled, -android.R.attr.state_checked}
        };
        ColorStateList tint = new ColorStateList(states, new int[] {
                scheme.primary,
                scheme.outline,
                withAlpha(scheme.primary, 0x61),
                withAlpha(scheme.onSurface, 0x61)
        });
        CompoundButton button = (CompoundButton) view;
        button.setButtonTintList(tint);
        button.setCompoundDrawableTintList(tint);
    }

    private static void applyMaterialSwitchColors(View view, MaterialYouScheme scheme) {
        String className = view.getClass().getName();
        if (!className.equals("com.google.android.material.materialswitch.MaterialSwitch")
                && !className.equals("androidx.appcompat.widget.SwitchCompat")) {
            return;
        }
        int[][] states = {
                {android.R.attr.state_enabled, android.R.attr.state_checked},
                {android.R.attr.state_enabled, -android.R.attr.state_checked},
                {-android.R.attr.state_enabled, android.R.attr.state_checked},
                {-android.R.attr.state_enabled, -android.R.attr.state_checked}
        };
        ColorStateList thumb = new ColorStateList(states, new int[] {
                scheme.onPrimary,
                scheme.outline,
                withAlpha(scheme.onSurface, 0x61),
                withAlpha(scheme.onSurface, 0x61)
        });
        ColorStateList track = new ColorStateList(states, new int[] {
                scheme.primary,
                scheme.surfaceContainerHighest,
                withAlpha(scheme.onSurface, 0x1f),
                withAlpha(scheme.onSurface, 0x1f)
        });
        try {
            view.getClass().getMethod("setThumbTintList", ColorStateList.class)
                    .invoke(view, thumb);
            view.getClass().getMethod("setTrackTintList", ColorStateList.class)
                    .invoke(view, track);
        } catch (ReflectiveOperationException ignored) {
            // A future switch implementation can keep its original colors.
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    private static int darkenForScrim(int color) {
        final float factor = 0.68f;
        return android.graphics.Color.argb(
                android.graphics.Color.alpha(color),
                Math.round(android.graphics.Color.red(color) * factor),
                Math.round(android.graphics.Color.green(color) * factor),
                Math.round(android.graphics.Color.blue(color) * factor));
    }

    private static void setWindowSurface(Activity activity) {
        if (!monetColorization) {
            return;
        }
        MaterialYouScheme scheme = isDark(activity.getResources())
                ? dynamicDark
                : dynamicLight;
        if (scheme == null) {
            scheme = MaterialYouScheme.load(isDark(activity.getResources()));
        }
        if (scheme != null) {
            activity.getWindow().setBackgroundDrawable(new ColorDrawable(scheme.surface));
        }
    }

    private void hookActivityThemeChanges(String packageName) throws NoSuchMethodException {
        Method setTheme = Activity.class.getDeclaredMethod("setTheme", int.class);
        hook(setTheme)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Activity activity = (Activity) chain.getThisObject();
                    if (activity != null && packageName.equals(activity.getPackageName())) {
                        applyOverlay(activity, packageName);
                    }
                    return result;
                });

        Method setContentView = Activity.class.getDeclaredMethod(
                "setContentView", int.class);
        hook(setContentView)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Activity activity = (Activity) chain.getThisObject();
                    if (activity != null && packageName.equals(activity.getPackageName())) {
                        applyOverlay(activity, packageName);
                    }
                    return chain.proceed();
                });
    }

    private void applyDynamicTheme(
            Activity activity,
            String packageName,
            ClassLoader classLoader) {
        refreshModuleSettings(activity);
        applyOverlay(activity, packageName);
        dynamicDark = MaterialYouScheme.loadFrom(activity.getResources(), true);
        dynamicLight = MaterialYouScheme.loadFrom(activity.getResources(), false);
        setWindowSurface(activity);
        if (!monetColorization) {
            return;
        }
        try {
            Class<?> acorn = Class.forName(ACORN_COLORS, false, classLoader);
            applyAcornExtensionColors(acorn, classLoader);
        } catch (Throwable error) {
            log(Log.WARN, "FirefoxMonet",
                    "cannot refresh Acorn extension colors", error);
        }
    }

    private static void refreshModuleSettings(Activity activity) {
        try {
            android.content.SharedPreferences settings =
                    activity.getSharedPreferences(TARGET_SETTINGS, 0);
            monetColorization = settings.getBoolean(
                    SettingsProvider.KEY_MONET_COLORIZATION, true);
            betterUi = settings.getBoolean(
                    SettingsProvider.KEY_BETTER_UI, true);
            immersiveMode = settings.getBoolean(
                    SettingsProvider.KEY_IMMERSIVE_MODE, true);
        } catch (Throwable ignored) {
            // Keep the default when the module app/provider is unavailable.
            monetColorization = true;
            betterUi = true;
            immersiveMode = true;
        }
    }

    private void loadEarlySettings(String packageName) {
        try {
            Class<?> activityThread = Class.forName(
                    "android.app.ActivityThread");
            Context context = (Context) activityThread
                    .getDeclaredMethod("currentApplication")
                    .invoke(null);
            if (context == null) {
                Object thread = activityThread
                        .getDeclaredMethod("currentActivityThread")
                        .invoke(null);
                if (thread != null) {
                    Method getSystemContext = activityThread.getDeclaredMethod(
                            "getSystemContext");
                    getSystemContext.setAccessible(true);
                    Context systemContext =
                            (Context) getSystemContext.invoke(thread);
                    if (systemContext != null) {
                        context = systemContext.createPackageContext(
                                packageName,
                                Context.CONTEXT_IGNORE_SECURITY);
                    }
                }
            }
            if (context == null) {
                throw new IllegalStateException(
                        "Firefox context is unavailable during package setup");
            }
            android.content.SharedPreferences settings =
                    context.getSharedPreferences(TARGET_SETTINGS, 0);
            monetColorization = settings.getBoolean(
                    SettingsProvider.KEY_MONET_COLORIZATION, true);
            betterUi = settings.getBoolean(
                    SettingsProvider.KEY_BETTER_UI, true);
            immersiveMode = settings.getBoolean(
                    SettingsProvider.KEY_IMMERSIVE_MODE, true);
            log(Log.INFO, "FirefoxMonet",
                    "early settings: monet=" + monetColorization
                            + ", betterUi=" + betterUi
                            + ", immersive=" + immersiveMode);
        } catch (Throwable error) {
            monetColorization = true;
            betterUi = true;
            immersiveMode = true;
            log(Log.ERROR, "FirefoxMonet",
                    "cannot read early module settings; using defaults",
                    error);
        }
    }

    private static void consumeRestartIntent(
            Activity activity, Intent intent) {
        if (intent == null
                || !intent.getBooleanExtra(
                SettingsProvider.EXTRA_RESTART, false)) {
            return;
        }
        android.content.SharedPreferences.Editor editor =
                activity.getSharedPreferences(TARGET_SETTINGS, 0).edit();
        editor.putBoolean(
                SettingsProvider.KEY_MONET_COLORIZATION,
                intent.getBooleanExtra(
                        SettingsProvider.KEY_MONET_COLORIZATION, true));
        editor.putBoolean(
                SettingsProvider.KEY_BETTER_UI,
                intent.getBooleanExtra(
                        SettingsProvider.KEY_BETTER_UI, true));
        editor.putBoolean(
                SettingsProvider.KEY_IMMERSIVE_MODE,
                intent.getBooleanExtra(
                        SettingsProvider.KEY_IMMERSIVE_MODE, true));
        editor.commit();
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    private static void applyOverlay(Activity activity, String packageName) {
        if (!monetColorization) {
            return;
        }
        String overlayName = isDark(activity.getResources())
                ? DYNAMIC_OVERLAY_DARK
                : DYNAMIC_OVERLAY_LIGHT;
        int overlay = activity.getResources().getIdentifier(
                overlayName, "style", packageName);
        if (overlay != 0) {
            activity.getTheme().applyStyle(overlay, true);
        }
    }

    private void hookResourceColors(String packageName) throws NoSuchMethodException {
        Method contextGetColor = Context.class.getDeclaredMethod("getColor", int.class);
        hook(contextGetColor)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Context context = (Context) chain.getThisObject();
                    Integer replacement = resourceReplacement(
                            context.getResources(), (int) chain.getArg(0), packageName);
                    return replacement != null ? replacement : original;
                });

        Method contextGetColorStateList = Context.class.getDeclaredMethod(
                "getColorStateList", int.class);
        hook(contextGetColorStateList)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Context context = (Context) chain.getThisObject();
                    Integer replacement = resourceReplacement(
                            context.getResources(), (int) chain.getArg(0), packageName);
                    return replacement != null
                            ? ColorStateList.valueOf(replacement)
                            : original;
                });

        Method legacyGetColor = Resources.class.getDeclaredMethod("getColor", int.class);
        hook(legacyGetColor)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Resources resources = (Resources) chain.getThisObject();
                    Integer replacement = resourceReplacement(
                            resources, (int) chain.getArg(0), packageName);
                    return replacement != null ? replacement : original;
                });

        Method getColor = Resources.class.getDeclaredMethod(
                "getColor", int.class, Resources.Theme.class);
        hook(getColor)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Resources resources = (Resources) chain.getThisObject();
                    Integer replacement = resourceReplacement(
                            resources, (int) chain.getArg(0), packageName);
                    return replacement != null ? replacement : original;
                });

        Method getColorStateList = Resources.class.getDeclaredMethod(
                "getColorStateList", int.class, Resources.Theme.class);
        hook(getColorStateList)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Resources resources = (Resources) chain.getThisObject();
                    Integer replacement = resourceReplacement(
                            resources, (int) chain.getArg(0), packageName);
                    return replacement != null
                            ? ColorStateList.valueOf(replacement)
                            : original;
                });

        Method typedArrayGetColor = TypedArray.class.getDeclaredMethod(
                "getColor", int.class, int.class);
        hook(typedArrayGetColor)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    TypedArray array = (TypedArray) chain.getThisObject();
                    int resourceId = array.getResourceId((int) chain.getArg(0), 0);
                    if (resourceId == 0) {
                        return original;
                    }
                    Integer replacement = resourceReplacement(
                            array.getResources(), resourceId, packageName);
                    return replacement != null ? replacement : original;
                });
    }

    private Integer resourceReplacement(Resources resources, int id, String packageName) {
        try {
            String resourcePackage = resources.getResourcePackageName(id);
            if (!packageName.equals(resourcePackage)
                    && !FIREFOX_PACKAGES.contains(resourcePackage)) {
                return null;
            }
            boolean dark = isDark(resources);
            MaterialYouScheme scheme = dark ? dynamicDark : dynamicLight;
            if (scheme == null) {
                scheme = MaterialYouScheme.load(dark);
            }
            return scheme == null
                    ? null
                    : scheme.resource(resources.getResourceEntryName(id));
        } catch (Resources.NotFoundException ignored) {
            return null;
        }
    }

    private void hookComposeTheme(ClassLoader classLoader) throws Exception {
        Class<?> acorn = Class.forName(ACORN_COLORS, false, classLoader);
        hookComposeScheme(acorn, "acornDarkColorScheme", true);
        hookComposeScheme(acorn, "acornPrivateColorScheme", true);
        hookComposeScheme(acorn, "acornLightColorScheme", false);
        applyAcornExtensionColors(acorn, classLoader);

        Class<?> firefoxTheme = Class.forName(
                "org.mozilla.fenix.theme.FirefoxThemeKt", false, classLoader);
        for (Method method : firefoxTheme.getDeclaredMethods()) {
            deoptimize(method);
        }

        Class<?> themeContent = Class.forName(
                "org.mozilla.fenix.theme.FirefoxThemeKt$$ExternalSyntheticLambda0",
                false,
                classLoader
        );
        for (Constructor<?> constructor : themeContent.getDeclaredConstructors()) {
            hook(constructor)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object[] arguments = chain.getArgs().toArray();
                        for (int index = 0; index < arguments.length; index++) {
                            Object argument = arguments[index];
                            if (argument != null
                                    && argument.getClass().getName().equals(
                                    "androidx.compose.material3.ColorScheme")) {
                                boolean dark = isDarkComposeScheme(argument);
                                MaterialYouScheme scheme = dark
                                        ? dynamicDark
                                        : dynamicLight;
                                if (scheme == null) {
                                    scheme = MaterialYouScheme.load(dark);
                                }
                                if (scheme != null) {
                                    arguments[index] = newComposeColorScheme(argument, scheme);
                                    return chain.proceed(arguments);
                                }
                            }
                        }
                        return chain.proceed();
                    });
        }
    }

    private static Integer staticMaterialColor(int argb, MaterialYouScheme scheme) {
        switch (argb) {
            case 0xff0f0d13: return scheme.surface;
            case 0xff141218: return scheme.surface;
            case 0xff1d1b20: return scheme.surfaceContainerLow;
            case 0xff211f26: return scheme.surfaceContainer;
            case 0xff2b2930: return scheme.surface;
            case 0xff36343b: return scheme.surface;
            case 0xff3b383e: return scheme.surface;
            case 0xffe6e0e9: return scheme.onSurface;
            case 0xffcac4d0: return scheme.onSurfaceVariant;
            case 0xff938f99: return scheme.outline;
            case 0xff49454f: return 0x00000000;
            default: return null;
        }
    }

    private static boolean isDarkComposeScheme(Object colorScheme)
            throws ReflectiveOperationException {
        Field background = colorScheme.getClass().getDeclaredField("background");
        background.setAccessible(true);
        int argb = (int) (background.getLong(colorScheme) >>> 32);
        int red = (argb >>> 16) & 0xff;
        int green = (argb >>> 8) & 0xff;
        int blue = argb & 0xff;
        return red * 299 + green * 587 + blue * 114 < 128000;
    }

    private void hookFirefoxToolbars(ClassLoader classLoader) throws Exception {
        Class<?> toolbarClass = Class.forName(
                "androidx.appcompat.widget.Toolbar", false, classLoader);
        Class<?> toolbarKt = Class.forName(
                "org.mozilla.fenix.ext.ToolbarKt", false, classLoader);
        Method setToolbarColors = toolbarKt.getDeclaredMethod(
                "setToolbarColors", toolbarClass, int.class, int.class);
        hook(setToolbarColors)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object toolbar = chain.getArg(0);
                    Method getResources = toolbarClass.getMethod("getResources");
                    Resources resources = (Resources) getResources.invoke(toolbar);
                    MaterialYouScheme scheme = isDark(resources)
                            ? dynamicDark
                            : dynamicLight;
                    if (scheme == null) {
                        scheme = MaterialYouScheme.load(isDark(resources));
                    }
                    if (scheme == null) {
                        return chain.proceed();
                    }
                    return chain.proceed(new Object[] {
                            toolbar,
                            scheme.onSurface,
                            scheme.surfaceContainerHigh
                    });
                });
    }

    private void hookHomeActivity(ClassLoader classLoader) throws Exception {
        Class<?> homeActivity = Class.forName(
                "org.mozilla.fenix.HomeActivity", false, classLoader);
        Method inflateToolbar = homeActivity.getDeclaredMethod(
                "getSupportActionBarAndInflateIfNecessary");
        hook(inflateToolbar)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Activity activity = (Activity) chain.getThisObject();
                    MaterialYouScheme scheme = isDark(activity.getResources())
                            ? dynamicDark
                            : dynamicLight;
                    if (scheme == null) {
                        scheme = MaterialYouScheme.load(isDark(activity.getResources()));
                    }
                    if (scheme != null) {
                        setWindowSurface(activity);
                        Field toolbarField = homeActivity.getDeclaredField(
                                "navigationToolbar");
                        toolbarField.setAccessible(true);
                        Object toolbar = toolbarField.get(activity);
                        if (toolbar instanceof View) {
                            View toolbarView = (View) toolbar;
                            MaterialYouScheme toolbarScheme = scheme;
                            styleSettingsToolbar(activity, toolbarView, toolbarScheme);
                            toolbarView.post(() -> styleSettingsToolbar(
                                    activity, toolbarView, toolbarScheme));
                        }
                    }
                    return result;
                });
    }

    private static void styleSettingsToolbar(
            Activity activity, View toolbar, MaterialYouScheme scheme) {
        if (toolbar.getVisibility() != View.VISIBLE) {
            return;
        }
        CharSequence title = null;
        try {
            title = (CharSequence) toolbar.getClass().getMethod("getTitle").invoke(toolbar);
        } catch (ReflectiveOperationException ignored) {
            // The child text lookup below still handles compatible toolbars.
        }
        if (title == null || title.length() == 0) {
            return;
        }

        toolbar.setBackgroundColor(scheme.surfaceContainerHigh);
        setStatusBarSurface(activity, scheme.surfaceContainerHigh);
        try {
            toolbar.getClass().getMethod("setTitleTextColor", int.class)
                    .invoke(toolbar, scheme.primary);
            Drawable navigation = (Drawable) toolbar.getClass()
                    .getMethod("getNavigationIcon").invoke(toolbar);
            if (navigation != null) {
                navigation.mutate().setTint(scheme.primary);
            }
            Object menu = toolbar.getClass().getMethod("getMenu").invoke(toolbar);
            int size = (int) menu.getClass().getMethod("size").invoke(menu);
            for (int index = 0; index < size; index++) {
                Object item = menu.getClass().getMethod("getItem", int.class)
                        .invoke(menu, index);
                Drawable icon = (Drawable) item.getClass().getMethod("getIcon")
                        .invoke(item);
                if (icon != null) {
                    icon.mutate().setTint(scheme.primary);
                }
            }
        } catch (ReflectiveOperationException ignored) {
            // Child views are styled below as a fallback.
        }
        styleToolbarChildren(toolbar, title.toString(), scheme.primary);
    }

    private static void setStatusBarSurface(Activity activity, int color) {
        activity.getWindow().setStatusBarColor(color);
        View decor = activity.getWindow().getDecorView();
        if (!(decor instanceof FrameLayout)) {
            return;
        }
        FrameLayout frame = (FrameLayout) decor;
        final String marker = "prettyfox_status_bar_surface";
        View overlay = null;
        for (int index = 0; index < frame.getChildCount(); index++) {
            View child = frame.getChildAt(index);
            if (marker.equals(child.getTag())) {
                overlay = child;
                break;
            }
        }
        if (overlay == null) {
            int heightId = activity.getResources().getIdentifier(
                    "status_bar_height", "dimen", "android");
            int height = heightId != 0
                    ? activity.getResources().getDimensionPixelSize(heightId)
                    : 0;
            if (height <= 0) {
                return;
            }
            overlay = new View(activity);
            overlay.setTag(marker);
            overlay.setClickable(false);
            overlay.setFocusable(false);
            frame.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, height, Gravity.TOP));
        }
        overlay.setBackgroundColor(color);
        overlay.bringToFront();
    }

    private static void styleToolbarChildren(View view, String title, int accent) {
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            text.setCompoundDrawableTintList(ColorStateList.valueOf(accent));
            if (title.contentEquals(text.getText())) {
                text.setTextColor(accent);
                text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
            }
        }
        if (view instanceof ImageView) {
            ((ImageView) view).setImageTintList(ColorStateList.valueOf(accent));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                styleToolbarChildren(group.getChildAt(index), title, accent);
            }
        }
    }

    private void hookHomepageBackground(ClassLoader classLoader) throws Exception {
        Class<?> feature = Class.forName(
                "org.mozilla.fenix.home.HomepageEdgeToEdgeFeature", false, classLoader);
        Class<?> background = Class.forName(
                "org.mozilla.fenix.home.HomepageEdgeToEdgeFeature$Background",
                false,
                classLoader);
        Method setBackground = feature.getDeclaredMethod("setBackground", background);
        hook(setBackground)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Field activityField = feature.getDeclaredField("activity");
                    activityField.setAccessible(true);
                    Activity activity = (Activity) activityField.get(chain.getThisObject());
                    setWindowSurface(activity);
                    MaterialYouScheme scheme = isDark(activity.getResources())
                            ? dynamicDark
                            : dynamicLight;
                    if (scheme != null) {
                        activity.getWindow().setStatusBarColor(
                                scheme.surfaceContainerHigh);
                    }
                    return result;
                });

        for (Method method : feature.getDeclaredMethods()) {
            deoptimize(method);
            if (!"getStatusBarColor".equals(method.getName())) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        int original = (int) chain.proceed();
                        if (original == 0) {
                            return original;
                        }
                        Field activityField = feature.getDeclaredField("activity");
                        activityField.setAccessible(true);
                        Activity activity =
                                (Activity) activityField.get(chain.getThisObject());
                        MaterialYouScheme scheme = isDark(activity.getResources())
                                ? dynamicDark
                                : dynamicLight;
                        return scheme != null ? scheme.surfaceContainerHigh : original;
                    });
        }
    }

    private void hookComposeColorResources(ClassLoader classLoader) throws Exception {
        Class<?> colors = Class.forName(
                "androidx.compose.ui.res.ColorResources_androidKt",
                false,
                classLoader);
        Class<?> firefoxColors = Class.forName(
                "org.mozilla.fenix.R$color", false, classLoader);
        int toolbarBackgroundId = firefoxColors.getField(
                "homepage_tab_edge_to_edge_toolbar_background").getInt(null);
        int toolbarOutlineId = firefoxColors.getField(
                "homepage_tab_edge_to_edge_toolbar_outline").getInt(null);
        int privateToolbarOutlineId = firefoxColors.getField(
                "homepage_tab_edge_to_edge_private_toolbar_outline").getInt(null);
        for (Method method : colors.getDeclaredMethods()) {
            if (!method.getName().equals("colorResource")
                    || method.getParameterCount() < 1
                    || method.getParameterTypes()[0] != int.class) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        int id = (int) chain.getArg(0);
                        MaterialYouScheme scheme = dynamicDark;
                        if (!monetColorization || scheme == null) {
                            return chain.proceed();
                        }
                        if (id == toolbarBackgroundId) {
                            return pack(scheme.surfaceContainerHigh);
                        }
                        if (id == toolbarOutlineId || id == privateToolbarOutlineId) {
                            return pack(0x00000000);
                        }
                        return chain.proceed();
                    });
        }
    }

    private void hookLegacyScreenInflation(String packageName)
            throws NoSuchMethodException {
        Method inflate = android.view.LayoutInflater.class.getDeclaredMethod(
                "inflate", int.class, ViewGroup.class, boolean.class);
        hook(inflate)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (!(result instanceof View)) {
                        return result;
                    }
                    View root = (View) result;
                    int layoutId = (int) chain.getArg(0);
                    try {
                        if (!packageName.equals(
                                root.getResources().getResourcePackageName(layoutId))) {
                            return result;
                        }
                        String layoutName =
                                root.getResources().getResourceEntryName(layoutId);
                        if (layoutName.equals("fragment_about")
                                || layoutName.equals("about_list_item")
                                || layoutName.startsWith("mozac_feature_addons_")
                                || layoutName.equals("fragment_add_on_details")) {
                            root.post(() -> styleLegacyScreen(root, layoutName));
                        }
                    } catch (Resources.NotFoundException ignored) {
                        // Framework or dynamically generated layout.
                    }
                    return result;
                });
    }

    private static void styleLegacyScreen(View root, String layoutName) {
        MaterialYouScheme scheme = isDark(root.getResources())
                ? dynamicDark
                : dynamicLight;
        if (scheme == null && monetColorization) {
            return;
        }
        if (monetColorization) {
            recolorViewTree(root);
        }
        styleLegacyScreenNode(root, layoutName, scheme);
    }

    private static void styleLegacyScreenNode(
            View view, String layoutName, MaterialYouScheme scheme) {
        String name = "";
        if (view.getId() != View.NO_ID) {
            try {
                name = view.getResources().getResourceEntryName(view.getId());
            } catch (Resources.NotFoundException ignored) {
                // Keep the empty name.
            }
        }
        if (betterUi && (name.contains("divider") || name.contains("separator"))) {
            view.setVisibility(View.GONE);
            view.setBackgroundColor(0x00000000);
        }
        if (betterUi && name.equals("add_on_icon")) {
            view.setBackground(null);
            if (view instanceof ImageView) {
                ((ImageView) view).setImageTintList(null);
            }
        } else if (betterUi && name.equals("allowed_in_private_browsing_label")
                && view instanceof ImageView) {
            ((ImageView) view).setImageTintList(null);
        } else if (monetColorization && scheme != null && view instanceof ImageView
                && (name.equals("add_button")
                || name.contains("star")
                || name.equals("warning_icon"))) {
            ((ImageView) view).setImageTintList(
                    ColorStateList.valueOf(scheme.primary));
        }
        if (monetColorization && scheme != null && view instanceof RatingBar) {
            applyRatingBarColors((RatingBar) view, scheme.primary);
        }
        if (monetColorization && scheme != null && view instanceof TextView) {
            TextView text = (TextView) view;
            if (name.equals("about_item_title")
                    || name.equals("add_on_description")
                    || name.equals("review_count")
                    || name.equals("description")
                    || (name.equals("title")
                    && layoutName.contains("addons_section"))) {
                text.setTextColor(scheme.primary);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                styleLegacyScreenNode(group.getChildAt(index), layoutName, scheme);
            }
        }
    }

    private void hookPreferenceScreens(ClassLoader classLoader) throws Exception {
        Class<?> preferenceFragment = Class.forName(
                "androidx.preference.PreferenceFragmentCompat", false, classLoader);
        Class<?> layoutInflater = Class.forName(
                "android.view.LayoutInflater", false, classLoader);
        Class<?> viewGroup = Class.forName(
                "android.view.ViewGroup", false, classLoader);
        Method onCreateView = preferenceFragment.getDeclaredMethod(
                "onCreateView", layoutInflater, viewGroup, Bundle.class);
        hook(onCreateView)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (result instanceof View) {
                        View root = (View) result;
                        MaterialYouScheme scheme = isDark(root.getResources())
                                ? dynamicDark
                                : dynamicLight;
                        if (scheme == null) {
                            scheme = MaterialYouScheme.load(isDark(root.getResources()));
                        }
                        if (monetColorization && scheme != null) {
                            root.setBackgroundColor(scheme.surface);
                        }
                        if (betterUi) {
                            hidePreferenceDividers(chain.getThisObject());
                        }
                        if ((monetColorization || betterUi) && scheme != null) {
                            root.post(() -> {
                                if (betterUi) {
                                    hidePreferenceDividers(chain.getThisObject());
                                    removeRecyclerDecorations(root);
                                }
                                if (monetColorization) {
                                    recolorViewTree(root);
                                }
                            });
                        }
                    }
                    return result;
                });
    }

    private static void removeRecyclerDecorations(View view) {
        if (view.getClass().getName().equals(
                "androidx.recyclerview.widget.RecyclerView")) {
            try {
                Method count = view.getClass().getMethod("getItemDecorationCount");
                Method remove = view.getClass().getMethod(
                        "removeItemDecorationAt", int.class);
                for (int index = (int) count.invoke(view) - 1; index >= 0; index--) {
                    remove.invoke(view, index);
                }
            } catch (ReflectiveOperationException ignored) {
                // Older RecyclerView versions fall back to transparent color roles.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                removeRecyclerDecorations(group.getChildAt(index));
            }
        }
    }

    private static void hidePreferenceDividers(Object fragment) {
        if (fragment == null) {
            return;
        }
        try {
            Field decorationField = null;
            Class<?> owner = fragment.getClass();
            while (owner != null && decorationField == null) {
                try {
                    decorationField = owner.getDeclaredField("mDividerDecoration");
                } catch (NoSuchFieldException ignored) {
                    owner = owner.getSuperclass();
                }
            }
            if (decorationField == null) {
                return;
            }
            decorationField.setAccessible(true);
            Object decoration = decorationField.get(fragment);
            if (decoration == null) {
                return;
            }
            Field dividerField = decoration.getClass().getDeclaredField("mDivider");
            Field heightField = decoration.getClass().getDeclaredField("mDividerHeight");
            Field afterLastField = decoration.getClass().getDeclaredField(
                    "mAllowDividerAfterLastItem");
            dividerField.setAccessible(true);
            heightField.setAccessible(true);
            afterLastField.setAccessible(true);
            dividerField.set(decoration, new ColorDrawable(0x00000000));
            heightField.setInt(decoration, 0);
            afterLastField.setBoolean(decoration, false);
        } catch (ReflectiveOperationException ignored) {
            // Preference internals changed; the RecyclerView fallback remains active.
        }
    }

    private void hookMaterialSwitches(ClassLoader classLoader) throws Exception {
        String[] switchClasses = {
                "com.google.android.material.materialswitch.MaterialSwitch",
                "androidx.appcompat.widget.SwitchCompat"
        };
        for (String className : switchClasses) {
            Class<?> switchClass = Class.forName(className, false, classLoader);
            for (Constructor<?> constructor : switchClass.getDeclaredConstructors()) {
                hook(constructor)
                        .setPriority(XposedInterface.PRIORITY_LOWEST)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            View view = (View) chain.getThisObject();
                            view.post(() -> {
                                MaterialYouScheme scheme = isDark(view.getResources())
                                        ? dynamicDark
                                        : dynamicLight;
                                if (scheme != null) {
                                    applyMaterialSwitchColors(view, scheme);
                                }
                            });
                            return result;
                        });
            }
        }
    }

    private void hookRadioButtons() {
        for (Constructor<?> constructor : RadioButton.class.getDeclaredConstructors()) {
            hook(constructor)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        RadioButton button = (RadioButton) chain.getThisObject();
                        button.post(() -> {
                            MaterialYouScheme scheme = isDark(button.getResources())
                                    ? dynamicDark
                                    : dynamicLight;
                            if (scheme != null) {
                                applyRadioButtonColors(button, scheme);
                            }
                        });
                        return result;
                    });
        }
    }

    private void hookPopupWindows() throws NoSuchMethodException {
        Method showAsDropDown = PopupWindow.class.getDeclaredMethod(
                "showAsDropDown", View.class, int.class, int.class, int.class);
        hook(showAsDropDown)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    PopupWindow popup = (PopupWindow) chain.getThisObject();
                    if (betterUi) {
                        popup.setElevation(0f);
                    }
                    View content = popup.getContentView();
                    if (content != null) {
                        content.post(() -> {
                            MaterialYouScheme scheme = isDark(content.getResources())
                                    ? dynamicDark
                                    : dynamicLight;
                            if (monetColorization && scheme != null) {
                                popup.setBackgroundDrawable(
                                        new ColorDrawable(scheme.surfaceContainerHigh));
                                recolorViewTree(content);
                            }
                        });
                    }
                    return result;
                });
    }

    private void hookComposeElevation(ClassLoader classLoader) throws Exception {
        Class<?> fabDefaults = Class.forName(
                "androidx.compose.material3.FloatingActionButtonDefaults",
                false,
                classLoader);
        Class<?> fabElevation = Class.forName(
                "androidx.compose.material3.FloatingActionButtonElevation",
                false,
                classLoader);
        Constructor<?> fabConstructor =
                fabElevation.getDeclaredConstructor(float.class, float.class,
                        float.class, float.class);
        fabConstructor.setAccessible(true);
        for (Method method : fabDefaults.getDeclaredMethods()) {
            if (!method.getName().startsWith("elevation-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object original = chain.proceed();
                        if (!betterUi) {
                            return original;
                        }
                        return fabConstructor.newInstance(0f, 0f, 0f, 0f);
                    });
        }

        Class<?> cardDefaults = Class.forName(
                "androidx.compose.material3.CardDefaults", false, classLoader);
        Class<?> cardElevation = Class.forName(
                "androidx.compose.material3.CardElevation", false, classLoader);
        Constructor<?> cardConstructor =
                cardElevation.getDeclaredConstructor(float.class, float.class,
                        float.class, float.class, float.class, float.class);
        cardConstructor.setAccessible(true);
        for (Method method : cardDefaults.getDeclaredMethods()) {
            if (!method.getName().startsWith("elevatedCardElevation-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object original = chain.proceed();
                        if (!betterUi) {
                            return original;
                        }
                        return cardConstructor.newInstance(0f, 0f, 0f, 0f, 0f, 0f);
                    });
        }

        Class<?> androidMenu = Class.forName(
                "androidx.compose.material3.AndroidMenu_androidKt",
                false,
                classLoader);
        for (Method method : androidMenu.getDeclaredMethods()) {
            if (!method.getName().startsWith("DropdownMenu-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (betterUi && types[index] == float.class) {
                                arguments.set(index, 0f);
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> surfaceKt = Class.forName(
                "androidx.compose.material3.SurfaceKt", false, classLoader);
        for (Method method : surfaceKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Surface-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        boolean tabsChrome = false;
                        boolean homeToolbar = false;
                        boolean browserToolbar = false;
                        boolean androidDropdown = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            String owner = frame.getClassName();
                            if (owner.contains(".tabstray.ui.banner.TabsTrayBannerKt")
                                    || owner.contains(
                                    ".tabstray.ui.fab.TabManagerFloatingToolbarKt")) {
                                tabsChrome = true;
                            }
                            if (owner.contains(
                                    ".home.toolbar.HomeToolbarComposable")) {
                                homeToolbar = true;
                            }
                            if (owner.startsWith(
                                    "mozilla.components.compose.browser.toolbar.")) {
                                browserToolbar = true;
                            }
                            if (owner.contains("AndroidMenu_androidKt")) {
                                androidDropdown = true;
                            }
                        }
                        boolean firstColor = true;
                        for (int index = 0; index < types.length; index++) {
                            if (betterUi && types[index] == float.class) {
                                arguments.set(index, 0f);
                            } else if (monetColorization
                                    && (tabsChrome || homeToolbar
                                    || browserToolbar || androidDropdown)
                                    && firstColor
                                    && types[index] == long.class) {
                                MaterialYouScheme scheme = dynamicDark;
                                if (scheme != null) {
                                    arguments.set(index, pack(scheme.surfaceContainerHigh));
                                }
                                firstColor = false;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookComposeIcons(ClassLoader classLoader) throws Exception {
        Class<?> iconKt = Class.forName(
                "androidx.compose.material3.IconKt", false, classLoader);
        for (Method method : iconKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Icon-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        MaterialYouScheme scheme = dynamicDark;
                        if (scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        boolean quickAccessMenu = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".components.menu.compose.")) {
                                quickAccessMenu = true;
                                break;
                            }
                        }
                        for (Object argument : arguments) {
                            if (argument instanceof String
                                    && quickAccessMenu
                                    && "Bookmarks".equalsIgnoreCase((String) argument)) {
                                return chain.proceed();
                            }
                        }
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookTabsSelectionToolbar(ClassLoader classLoader) throws Exception {
        Class<?> topAppBarDefaults = Class.forName(
                "androidx.compose.material3.TopAppBarDefaults", false, classLoader);
        for (Method method : topAppBarDefaults.getDeclaredMethods()) {
            if (!method.getName().startsWith("topAppBarColors-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean tabsSelectionToolbar = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.banner.TabsTrayBannerKt")) {
                                tabsSelectionToolbar = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!tabsSelectionToolbar || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.surfaceContainerHigh));
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> iconButtonDefaults = Class.forName(
                "androidx.compose.material3.IconButtonDefaults", false, classLoader);
        for (Method method : iconButtonDefaults.getDeclaredMethods()) {
            if (!method.getName().startsWith("iconButtonColors-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean selectionToolbar = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.banner.TabsTrayBannerKt")) {
                                selectionToolbar = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!selectionToolbar || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookTabsSnackbar(ClassLoader classLoader) throws Exception {
        Class<?> snackbarKt = Class.forName(
                "androidx.compose.material3.SnackbarKt", false, classLoader);
        for (Method method : snackbarKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Snackbar-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean tabsSnackbar = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            String owner = frame.getClassName();
                            if (owner.contains(
                                    ".tabstray.ui.tabstray.ComposableSingletons$TabsTrayKt")
                                    || owner.contains(
                                    ".tabstray.ui.tabstray.TabsTrayKt")) {
                                tabsSnackbar = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!tabsSnackbar || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        int colorIndex = 0;
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] != long.class) {
                                continue;
                            }
                            int color = colorIndex == 0
                                    ? scheme.surfaceContainerHigh
                                    : colorIndex == 1
                                    ? scheme.onSurface : scheme.primary;
                            arguments.set(index, pack(color));
                            colorIndex++;
                        }
                        // Firefox calls Material3 Snackbar-eQBnUkQ with all
                        // four colors set to zero and asks Compose to replace
                        // them with defaults through bits 0x20..0x100 of the
                        // final default-arguments mask. Supplying colors alone
                        // therefore has no effect: clear those bits as well.
                        // Keep 0x10 intact because Firefox still wants the
                        // default Snackbar shape.
                        for (int index = types.length - 1; index >= 0; index--) {
                            if (types[index] == int.class) {
                                int defaultMask = (Integer) arguments.get(index);
                                arguments.set(index, defaultMask & ~0x1e0);
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookPreferenceCategoryHeadings(ClassLoader classLoader) throws Exception {
        Class<?> preference = Class.forName(
                "androidx.preference.Preference", false, classLoader);
        Class<?> category = Class.forName(
                "androidx.preference.PreferenceCategory", false, classLoader);
        Class<?> holder = Class.forName(
                "androidx.preference.PreferenceViewHolder", false, classLoader);
        Method preferenceBind = preference.getDeclaredMethod("onBindViewHolder", holder);
        hook(preferenceBind)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Object preferenceHolder = chain.getArg(0);
                    Method find = holder.getMethod("findViewById", int.class);
                    View summaryView = (View) find.invoke(
                            preferenceHolder, android.R.id.summary);
                    if (summaryView instanceof TextView) {
                        Integer accent200 = systemPaletteColor(
                                summaryView.getResources(), "system_accent1_200");
                        if (accent200 != null) {
                            ((TextView) summaryView).setTextColor(accent200);
                        }
                    }
                    return result;
                });

        Method bind = category.getDeclaredMethod("onBindViewHolder", holder);
        hook(bind)
                .setPriority(XposedInterface.PRIORITY_LOWEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Object preferenceHolder = chain.getArg(0);
                    Method find = holder.getMethod("findViewById", int.class);
                    View titleView = (View) find.invoke(
                            preferenceHolder, android.R.id.title);
                    if (titleView instanceof TextView) {
                        Integer accent300 = systemPaletteColor(
                                titleView.getResources(), "system_accent1_300");
                        if (accent300 != null) {
                            ((TextView) titleView).setTextColor(accent300);
                        }
                    }
                    return result;
                });
    }

    private static Integer systemPaletteColor(Resources resources, String name) {
        int id = resources.getIdentifier(name, "color", "android");
        if (id == 0) {
            return null;
        }
        try {
            return resources.getColor(id, null);
        } catch (Resources.NotFoundException ignored) {
            return null;
        }
    }

    private void hookHomepageToolbarScheme(ClassLoader classLoader) throws Exception {
        Class<?> colorScheme = Class.forName(
                "androidx.compose.material3.ColorScheme", false, classLoader);
        for (Method method : colorScheme.getDeclaredMethods()) {
            if (!method.getName().startsWith("copy-_VG5OTI$default")
                    || (method.getModifiers() & java.lang.reflect.Modifier.STATIC) == 0) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean homeToolbar = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".home.toolbar.HomeToolbarComposable")) {
                                homeToolbar = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!homeToolbar || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 1; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.surfaceContainerHigh));
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookNavigationBar(ClassLoader classLoader) throws Exception {
        Class<?> phoneWindow = Class.forName(
                "com.android.internal.policy.PhoneWindow");
        for (Method method : phoneWindow.getDeclaredMethods()) {
            boolean statusColor =
                    method.getName().equals("setStatusBarColor")
                            && method.getParameterCount() == 1
                            && method.getParameterTypes()[0] == int.class;
            boolean navigationColor =
                    method.getName().equals("setNavigationBarColor")
                            && method.getParameterCount() == 1
                            && method.getParameterTypes()[0] == int.class;
            if (!statusColor && !navigationColor) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        if (statusColor) {
                            if (settingImmersiveStatusBar.get()) {
                                return chain.proceed();
                            }
                            android.view.Window statusWindow =
                                    (android.view.Window) chain.getThisObject();
                            Activity statusActivity = findActivity(
                                    statusWindow.getDecorView().getContext());
                            if (statusActivity != null
                                    && Boolean.TRUE.equals(
                                    immersiveStatusHidden.get(statusActivity))) {
                                return chain.proceed(new Object[]{
                                        android.graphics.Color.TRANSPARENT});
                            }
                            if (statusActivity != null
                                    && Boolean.TRUE.equals(
                                    blackStatusBars.get(statusActivity))) {
                                return chain.proceed(new Object[]{
                                        android.graphics.Color.BLACK});
                            }
                            MaterialYouScheme scheme = dynamicDark;
                            if (scheme != null) {
                                for (StackTraceElement frame
                                        : Thread.currentThread().getStackTrace()) {
                                    String owner = frame.getClassName();
                                    if (owner.contains(
                                            ".components.menu.compose."
                                                    + "MenuDialogBottomSheet")
                                            || owner.contains(
                                            ".components.menu.compose.MainMenu")) {
                                        return chain.proceed(new Object[]{
                                                darkenForScrim(
                                                        scheme.surfaceContainerHigh)});
                                    }
                                }
                                return chain.proceed(
                                        new Object[]{scheme.surfaceContainerHigh});
                            }
                            return chain.proceed();
                        }
                        if (navigationColor) {
                            MaterialYouScheme scheme = dynamicDark;
                            if (scheme != null) {
                                return chain.proceed(new Object[]{
                                        scheme.surfaceContainerHigh});
                            }
                            return chain.proceed();
                        }
                        return chain.proceed();
                    });
        }
    }

    private void hookBrowserToolbarBackgrounds(ClassLoader classLoader) throws Exception {
        Class<?> backgroundKt = Class.forName(
                "androidx.compose.foundation.BackgroundKt", false, classLoader);
        for (Method method : backgroundKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("background-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean browserToolbar = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().startsWith(
                                    "mozilla.components.compose.browser.toolbar.")) {
                                browserToolbar = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!browserToolbar || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.surfaceContainerHigh));
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookPrivateToolbarBadge(ClassLoader classLoader) throws Exception {
        Class<?> tabCounterAction = Class.forName(
                "mozilla.components.compose.browser.toolbar.concept."
                        + "Action$TabCounterAction",
                false, classLoader);
        for (Constructor<?> constructor : tabCounterAction.getDeclaredConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length < 3 || types[2] != boolean.class) {
                continue;
            }
            hook(constructor)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        java.util.List<Object> arguments = chain.getArgs();
                        arguments.set(2, false);
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookMainMenuOrder(ClassLoader classLoader) throws Exception {
        Class<?> extensionsKt = Class.forName(
                "org.mozilla.fenix.components.menu.compose.ExtensionsMenuItemKt",
                false, classLoader);
        Method extensionsMethod = null;
        for (Method method : extensionsKt.getDeclaredMethods()) {
            if (method.getName().equals("ExtensionsMenuItem")) {
                extensionsMethod = method;
                extensionsMethod.setAccessible(true);
                break;
            }
        }
        if (extensionsMethod == null) {
            return;
        }
        Method finalExtensionsMethod = extensionsMethod;
        hook(extensionsMethod)
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (insertingExtensions.get()) {
                        return chain.proceed();
                    }
                    boolean mainMenu = false;
                    for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                        if (frame.getClassName().contains(
                                ".components.menu.compose.MainMenuKt")) {
                            mainMenu = true;
                            break;
                        }
                    }
                    if (!mainMenu) {
                        return chain.proceed();
                    }
                    deferredExtensions.set(chain.getArgs().toArray());
                    return null;
                });

        Class<?> menuItemKt = Class.forName(
                "org.mozilla.fenix.components.menu.compose.MenuItemKt",
                false, classLoader);
        Class<?> modifierClass = Class.forName(
                "androidx.compose.ui.Modifier", false, classLoader);
        Class<?> modifierCompanionClass = Class.forName(
                "androidx.compose.ui.Modifier$Companion", false, classLoader);
        Object modifierCompanion =
                modifierCompanionClass.getField("$$INSTANCE").get(null);
        Class<?> offsetKt = Class.forName(
                "androidx.compose.foundation.layout.OffsetKt", false, classLoader);
        Method offsetModifier = offsetKt.getDeclaredMethod(
                "offset-VpY3zN4", modifierClass, float.class, float.class);
        offsetModifier.setAccessible(true);
        for (Method method : menuItemKt.getDeclaredMethods()) {
            if (!method.getName().equals("MenuItem")
                    || method.getParameterCount() == 0
                    || method.getParameterTypes()[0] != String.class) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        String title = (String) chain.getArg(0);
                        if ("Change wallpaper".equals(title)) {
                            return null;
                        }
                        if ("Quit Firefox".equals(title)) {
                            java.util.List<Object> arguments = chain.getArgs();
                            Class<?>[] types = method.getParameterTypes();
                            for (int index = 1; index < types.length; index++) {
                                if (types[index] == modifierClass) {
                                    arguments.set(index, offsetModifier.invoke(
                                            null, modifierCompanion, 0f, -20f));
                                    break;
                                }
                            }
                            return chain.proceed(arguments.toArray());
                        }
                        if (!"Settings".equals(title)) {
                            return chain.proceed();
                        }
                        Object[] extensionArgs = deferredExtensions.get();
                        if (extensionArgs != null) {
                            deferredExtensions.remove();
                            try {
                                insertingExtensions.set(true);
                                finalExtensionsMethod.invoke(null, extensionArgs);
                            } finally {
                                insertingExtensions.set(false);
                            }
                        }
                        return chain.proceed();
                    });
        }

        Class<?> menuGroupKt = Class.forName(
                "org.mozilla.fenix.components.menu.compose.MenuGroupKt",
                false, classLoader);
        for (Method method : menuGroupKt.getDeclaredMethods()) {
            if (!method.getName().equals("MenuGroup")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        for (Object argument : chain.getArgs()) {
                            if (argument == null) {
                                continue;
                            }
                            String argumentClass = argument.getClass().getName();
                            if (argumentClass.equals(
                                    "org.mozilla.fenix.components.menu.compose."
                                            + "MainMenuKt$$ExternalSyntheticLambda16")) {
                                return null;
                            }
                            if (argumentClass.equals(
                                    "org.mozilla.fenix.components.menu.compose."
                                            + "MainMenuKt$$ExternalSyntheticLambda23")) {
                                Object composer = null;
                                for (Object candidate : chain.getArgs()) {
                                    if (candidate != null && candidate.getClass()
                                            .getName().contains("Composer")) {
                                        composer = candidate;
                                        break;
                                    }
                                }
                                if (composer != null) {
                                    Method invoke = argument.getClass().getMethod(
                                            "invoke", Object.class, Object.class);
                                    invoke.invoke(argument, composer, Integer.valueOf(0));
                                }
                                return null;
                            }
                        }
                        return chain.proceed();
                    });
        }
    }

    private void hookSearchSelectorMenu(ClassLoader classLoader) throws Exception {
        Class<?> row = Class.forName(
                "mozilla.components.compose.browser.toolbar.ui."
                        + "PopupToMenuItemsMapperKt$$ExternalSyntheticLambda3",
                false, classLoader);
        Class<?> firefoxStrings = Class.forName(
                "org.mozilla.fenix.R$string", false, classLoader);
        int headerId = firefoxStrings.getField("search_header_menu_item_2").getInt(null);
        Field sourceField = row.getDeclaredField("f$0");
        sourceField.setAccessible(true);
        for (Method method : row.getDeclaredMethods()) {
            if (!method.getName().equals("invoke")
                    || method.getParameterCount() != 2) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object source = sourceField.get(chain.getThisObject());
                        if (source != null) {
                            Field textField = source.getClass().getDeclaredField("text");
                            textField.setAccessible(true);
                            Object text = textField.get(source);
                            if (text != null && text.getClass().getName().endsWith(
                                    "$Text$StringResText")) {
                                Field resource = text.getClass().getDeclaredField(
                                        "resourceId");
                                resource.setAccessible(true);
                                if (resource.getInt(text) == headerId) {
                                    return null;
                                }
                            }
                        }
                        return chain.proceed();
                    });
        }
    }

    private void hookSearchPopupImages(ClassLoader classLoader) throws Exception {
        Class<?> blendModeFilter = Class.forName(
                "androidx.compose.ui.graphics.BlendModeColorFilter",
                false, classLoader);
        for (Constructor<?> constructor : blendModeFilter.getDeclaredConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length != 2 || types[0] != long.class
                    || types[1] != int.class) {
                continue;
            }
            hook(constructor)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean popupItem = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    "PopupToMenuItemsMapperKt")) {
                                popupItem = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!popupItem || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        arguments.set(0, pack(scheme.primary));
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> imageKt = Class.forName(
                "androidx.compose.foundation.ImageKt", false, classLoader);
        Class<?> composeColorFilter = Class.forName(
                "androidx.compose.ui.graphics.ColorFilter", false, classLoader);
        Constructor<?> colorFilterConstructor =
                composeColorFilter.getDeclaredConstructor(android.graphics.ColorFilter.class);
        colorFilterConstructor.setAccessible(true);
        for (Method method : imageKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Image")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean popupItem = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    "PopupToMenuItemsMapperKt")) {
                                popupItem = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!popupItem || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        boolean target = false;
                        for (Object argument : arguments) {
                            if (argument instanceof String) {
                                String label = (String) argument;
                                target = "Bookmarks".equalsIgnoreCase(label)
                                        || "Tabs".equalsIgnoreCase(label)
                                        || "History".equalsIgnoreCase(label);
                            }
                        }
                        if (!target) {
                            return chain.proceed();
                        }
                        Object filter = colorFilterConstructor.newInstance(
                                new android.graphics.PorterDuffColorFilter(
                                        scheme.primary,
                                        android.graphics.PorterDuff.Mode.SRC_IN));
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == composeColorFilter) {
                                arguments.set(index, filter);
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookAiControls(ClassLoader classLoader) throws Exception {
        Class<?> dividerKt = Class.forName(
                "androidx.compose.material3.DividerKt", false, classLoader);
        for (Method method : dividerKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("HorizontalDivider")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".settings.ai.AIControlsScreen")) {
                                return null;
                            }
                        }
                        return chain.proceed();
                    });
        }
    }

    private void hookTabsContentSpacing(ClassLoader classLoader) throws Exception {
        Class<?> tabLayout = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabpage.TabLayoutKt",
                false,
                classLoader);
        for (Method method : tabLayout.getDeclaredMethods()) {
            if (!method.getName().equals("TabLayout")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (!types[index].getName().equals(
                                    "androidx.compose.foundation.layout.PaddingValues")) {
                                continue;
                            }
                            Object padding = arguments.get(index);
                            if (padding == null || !padding.getClass().getName().equals(
                                    "androidx.compose.foundation.layout.PaddingValuesImpl")) {
                                continue;
                            }
                            Field topField = padding.getClass().getDeclaredField("top");
                            Field startField = padding.getClass().getDeclaredField("start");
                            Field endField = padding.getClass().getDeclaredField("end");
                            Field bottomField = padding.getClass().getDeclaredField("bottom");
                            topField.setAccessible(true);
                            startField.setAccessible(true);
                            endField.setAccessible(true);
                            bottomField.setAccessible(true);
                            Constructor<?> constructor =
                                    padding.getClass().getDeclaredConstructor(
                                            float.class, float.class, float.class, float.class);
                            constructor.setAccessible(true);
                            arguments.set(index, constructor.newInstance(
                                    startField.getFloat(padding),
                                    topField.getFloat(padding) + 12f,
                                    endField.getFloat(padding),
                                    bottomField.getFloat(padding)));
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> paddingKt = Class.forName(
                "androidx.compose.foundation.layout.PaddingKt", false, classLoader);
        for (Method method : paddingKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("padding-qDBjuR0")
                    || method.getParameterCount() != 5) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean tabList = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.tabpage.TabLayoutKt")) {
                                tabList = true;
                                break;
                            }
                        }
                        if (!tabList) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        if (arguments.get(1) instanceof Float
                                && arguments.get(2) instanceof Float
                                && arguments.get(3) instanceof Float
                                && arguments.get(4) instanceof Float) {
                            float start = (Float) arguments.get(1);
                            float top = (Float) arguments.get(2);
                            float end = (Float) arguments.get(3);
                            float bottom = (Float) arguments.get(4);
                            if (Math.abs(start - 16f) < 0.1f
                                    && Math.abs(end - 16f) < 0.1f
                                    && Math.abs(top) < 0.1f
                                    && Math.abs(bottom) < 0.1f) {
                                arguments.set(2, 12f);
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookTabsAccents(ClassLoader classLoader) throws Exception {
        Class<?> tabKt = Class.forName(
                "androidx.compose.material3.TabKt", false, classLoader);
        for (Method method : tabKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Tab-")
                    || method.getName().startsWith("TabTransition-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        MaterialYouScheme scheme = dynamicDark;
                        if (!monetColorization || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> sharedTabs = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabitems.SharedTabItemUiKt",
                false,
                classLoader);
        Class<?> borderStroke = Class.forName(
                "androidx.compose.foundation.BorderStroke", false, classLoader);
        Class<?> brush = Class.forName(
                "androidx.compose.ui.graphics.Brush", false, classLoader);
        Class<?> solidColor = Class.forName(
                "androidx.compose.ui.graphics.SolidColor", false, classLoader);
        Constructor<?> brushConstructor = solidColor.getDeclaredConstructor(long.class);
        Constructor<?> borderConstructor =
                borderStroke.getDeclaredConstructor(float.class, brush);
        brushConstructor.setAccessible(true);
        borderConstructor.setAccessible(true);
        for (Method method : sharedTabs.getDeclaredMethods()) {
            if (!method.getName().equals("tabItemBorderFocused")
                    && !method.getName().equals("tabItemConditionalBorder")
                    && !method.getName().equals(
                    "getTablistItemThumbnailBorder")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object original = chain.proceed();
                        MaterialYouScheme scheme = dynamicDark;
                        if (method.getName().equals(
                                "getTablistItemThumbnailBorder")) {
                            if (!betterUi) {
                                return original;
                            }
                            Object transparentBrush =
                                    brushConstructor.newInstance(pack(0x00000000));
                            return borderConstructor.newInstance(0f, transparentBrush);
                        }
                        if (method.getName().equals("tabItemBorderFocused")) {
                            if (betterUi && Boolean.TRUE.equals(stylingListTab.get())) {
                                Object transparentBrush =
                                        brushConstructor.newInstance(
                                                pack(0x00000000));
                                return borderConstructor.newInstance(
                                        0f, transparentBrush);
                            }
                            if (!monetColorization || scheme == null) {
                                return original;
                            }
                            Object accentBrush =
                                    brushConstructor.newInstance(pack(scheme.primary));
                            return borderConstructor.newInstance(1f, accentBrush);
                        }
                        if (!monetColorization || scheme == null || original == null) {
                            return original;
                        }
                        Object accentBrush =
                                brushConstructor.newInstance(pack(scheme.primary));
                        // Compose's border modifier draws this stroke inside
                        // the tab shape. Keep it subtle but actually visible.
                        return borderConstructor.newInstance(1f, accentBrush);
                    });
        }

        Class<?> roundedCornerShapeKt = Class.forName(
                "androidx.compose.foundation.shape.RoundedCornerShapeKt",
                false, classLoader);
        Method uniformRoundedShape = null;
        for (Method method : roundedCornerShapeKt.getDeclaredMethods()) {
            if (method.getName().startsWith("RoundedCornerShape-")
                    && method.getParameterCount() == 1
                    && method.getParameterTypes()[0] == float.class) {
                uniformRoundedShape = method;
                uniformRoundedShape.setAccessible(true);
                break;
            }
        }
        if (uniformRoundedShape != null) {
            Method roundedShapeFactory = uniformRoundedShape;
            Class<?> shape = Class.forName(
                    "androidx.compose.ui.graphics.Shape", false, classLoader);
            Class<?> shapeInfo = Class.forName(
                    "org.mozilla.fenix.tabstray.ui.tabitems.TabListShapeInfo",
                    false, classLoader);
            Constructor<?> shapeInfoConstructor =
                    shapeInfo.getDeclaredConstructor(shape, boolean.class);
            shapeInfoConstructor.setAccessible(true);
            Object uniformShape = roundedShapeFactory.invoke(null, 16f);
            hook(shapeInfoConstructor)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> betterUi
                            ? chain.proceed(new Object[]{uniformShape, true})
                            : chain.proceed());
            for (Method method : sharedTabs.getDeclaredMethods()) {
                if (!method.getName().equals("getTabListFirstItemShape")
                        && !method.getName().equals("getTabListLastItemShape")) {
                    continue;
                }
                deoptimize(method);
                hook(method)
                        .setPriority(XposedInterface.PRIORITY_LOWEST)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> betterUi
                                ? roundedShapeFactory.invoke(null, 16f)
                                : chain.proceed());
            }
        }

        Class<?> cornerSizeKt = Class.forName(
                "androidx.compose.foundation.shape.CornerSizeKt",
                false,
                classLoader);
        Method percentCornerSize = cornerSizeKt.getDeclaredMethod(
                "CornerSize", int.class);
        percentCornerSize.setAccessible(true);
        Object zeroCorner = percentCornerSize.invoke(null, 0);
        Class<?> cornerSize = Class.forName(
                "androidx.compose.foundation.shape.CornerSize",
                false,
                classLoader);
        Class<?> roundedCornerShape = Class.forName(
                "androidx.compose.foundation.shape.RoundedCornerShape",
                false,
                classLoader);
        Method copyRoundedShape = roundedCornerShape.getDeclaredMethod(
                "copy", cornerSize, cornerSize, cornerSize, cornerSize);
        copyRoundedShape.setAccessible(true);
        Class<?> tabThumbnailKt = Class.forName(
                "org.mozilla.fenix.compose.TabThumbnailKt",
                false,
                classLoader);
        Class<?> gridTabItemKt = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabitems.TabGridTabItemKt",
                false,
                classLoader);
        for (Method gridMethod : gridTabItemKt.getDeclaredMethods()) {
            if (gridMethod.getName().equals("Thumbnail")
                    || gridMethod.getName().equals("TabContent")) {
                deoptimize(gridMethod);
            }
        }
        Class<?> gridContentLambda = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabitems."
                        + "TabGridTabItemKt$$ExternalSyntheticLambda4",
                false,
                classLoader);
        for (Method lambdaMethod : gridContentLambda.getDeclaredMethods()) {
            if (lambdaMethod.getName().startsWith("invoke")) {
                deoptimize(lambdaMethod);
            }
        }
        Class<?> alignmentCompanion = Class.forName(
                "androidx.compose.ui.Alignment$Companion",
                false,
                classLoader);
        Object bottomCenter = alignmentCompanion
                .getField("BottomCenter").get(null);
        for (Method method : tabThumbnailKt.getDeclaredMethods()) {
            if (!method.getName().equals("TabThumbnail")) {
                continue;
            }
            deoptimize(method);
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean grid = false;
                        boolean list = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            String owner = frame.getClassName();
                            if (owner.contains(
                                    ".tabstray.ui.tabitems.TabGridTabItemKt")) {
                                grid = true;
                            } else if (owner.contains(
                                    ".tabstray.ui.tabitems.TabListTabItemKt")) {
                                list = true;
                            }
                        }
                        if (!betterUi || (!grid && !list)) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        if (grid) {
                            for (int index = 0; index < types.length; index++) {
                                if (types[index].getName().equals(
                                        "androidx.compose.ui.Alignment")) {
                                    arguments.set(index, bottomCenter);
                                }
                            }
                            for (int index = types.length - 1;
                                    index >= 0; index--) {
                                if (types[index] == int.class
                                        && arguments.get(index)
                                        instanceof Integer) {
                                    arguments.set(index,
                                            ((Integer) arguments.get(index))
                                                    & ~0x40);
                                    break;
                                }
                            }
                        }
                        for (int index = 0; index < types.length; index++) {
                            if (!roundedCornerShape.isInstance(
                                    arguments.get(index))) {
                                continue;
                            }
                            Object original = arguments.get(index);
                            Field topStart = original.getClass()
                                    .getSuperclass().getDeclaredField("topStart");
                            Field topEnd = original.getClass()
                                    .getSuperclass().getDeclaredField("topEnd");
                            Field bottomEnd = original.getClass()
                                    .getSuperclass().getDeclaredField("bottomEnd");
                            Field bottomStart = original.getClass()
                                    .getSuperclass().getDeclaredField("bottomStart");
                            topStart.setAccessible(true);
                            topEnd.setAccessible(true);
                            bottomEnd.setAccessible(true);
                            bottomStart.setAccessible(true);
                            arguments.set(index, grid
                                    ? copyRoundedShape.invoke(
                                    original,
                                    zeroCorner,
                                    zeroCorner,
                                    bottomEnd.get(original),
                                    bottomStart.get(original))
                                    : copyRoundedShape.invoke(
                                    original,
                                    topStart.get(original),
                                    zeroCorner,
                                    zeroCorner,
                                    bottomStart.get(original)));
                            break;
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        for (Method method : sharedTabs.getDeclaredMethods()) {
            if (!method.getName().equals("getThumbnailShape")) {
                continue;
            }
            deoptimize(method);
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object original = chain.proceed();
                        boolean gridContainer = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    "TabGridTabItemKt$$ExternalSyntheticLambda4")) {
                                gridContainer = true;
                                break;
                            }
                        }
                        if (!betterUi || !gridContainer
                                || !roundedCornerShape.isInstance(original)) {
                            return original;
                        }
                        Field bottomEnd = original.getClass().getSuperclass()
                                .getDeclaredField("bottomEnd");
                        Field bottomStart = original.getClass().getSuperclass()
                                .getDeclaredField("bottomStart");
                        bottomEnd.setAccessible(true);
                        bottomStart.setAccessible(true);
                        return copyRoundedShape.invoke(
                                original,
                                zeroCorner,
                                zeroCorner,
                                bottomEnd.get(original),
                                bottomStart.get(original));
                    });
        }

        Class<?> thumbnailImageKt = Class.forName(
                "org.mozilla.fenix.compose.ThumbnailImageKt",
                false,
                classLoader);
        Class<?> contentScaleCompanion = Class.forName(
                "androidx.compose.ui.layout.ContentScale$Companion",
                false,
                classLoader);
        Object fillWidth = contentScaleCompanion
                .getField("FillWidth").get(null);
        for (Method method : thumbnailImageKt.getDeclaredMethods()) {
            if (!method.getName().equals("ThumbnailImage")) {
                continue;
            }
            Class<?>[] types = method.getParameterTypes();
            boolean hasContentScale = false;
            for (Class<?> type : types) {
                if (type.getName().equals(
                        "androidx.compose.ui.layout.ContentScale")) {
                    hasContentScale = true;
                    break;
                }
            }
            if (!hasContentScale) {
                continue;
            }
            deoptimize(method);
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        java.util.List<Object> arguments = chain.getArgs();
                        boolean gridThumbnail = false;
                        for (Object argument : arguments) {
                            if (argument == bottomCenter) {
                                gridThumbnail = true;
                                break;
                            }
                        }
                        if (!betterUi || !gridThumbnail) {
                            return chain.proceed();
                        }
                        for (int index = 0; index < types.length; index++) {
                            if (types[index].getName().equals(
                                    "androidx.compose.ui.layout.ContentScale")) {
                                arguments.set(index, fillWidth);
                            }
                        }
                        for (int index = types.length - 1;
                                index >= 0; index--) {
                            if (types[index] == int.class
                                    && arguments.get(index)
                                    instanceof Integer) {
                                arguments.set(index,
                                        ((Integer) arguments.get(index))
                                                & ~0x4);
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> modifierForListBorder = Class.forName(
                "androidx.compose.ui.Modifier", false, classLoader);
        Class<?> shapeForListBorder = Class.forName(
                "androidx.compose.ui.graphics.Shape", false, classLoader);
        Class<?> borderKtForList = Class.forName(
                "androidx.compose.foundation.BorderKt", false, classLoader);
        Method thinListBorder = null;
        for (Method candidate : borderKtForList.getDeclaredMethods()) {
            if (candidate.getName().startsWith("border-")
                    && candidate.getParameterCount() == 4
                    && candidate.getParameterTypes()[0] == modifierForListBorder
                    && candidate.getParameterTypes()[1] == float.class
                    && candidate.getParameterTypes()[2] == long.class
                    && candidate.getParameterTypes()[3] == shapeForListBorder) {
                thinListBorder = candidate;
                thinListBorder.setAccessible(true);
                break;
            }
        }
        if (thinListBorder == null) {
            throw new NoSuchMethodException("Compose list tab border");
        }
        Method listBorderModifier = thinListBorder;
        Class<?> listShapeInfo = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabitems.TabListShapeInfo",
                false,
                classLoader);
        Class<?> selectionState = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabitems."
                        + "TabsTrayItemSelectionState",
                false,
                classLoader);
        Field borderShapeField = listShapeInfo.getDeclaredField("borderShape");
        Field focusedField = selectionState.getDeclaredField("isFocused");
        borderShapeField.setAccessible(true);
        focusedField.setAccessible(true);
        for (Method method : sharedTabs.getDeclaredMethods()) {
            if (!method.getName().equals("tabListItemShapeStyling")) {
                continue;
            }
            deoptimize(method);
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        if (!betterUi && !monetColorization) {
                            return chain.proceed();
                        }
                        stylingListTab.set(betterUi);
                        Object result;
                        try {
                            result = chain.proceed();
                        } finally {
                            stylingListTab.set(false);
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        Object shapeInfo = chain.getArg(1);
                        Object state = chain.getArg(2);
                        if (!monetColorization || scheme == null
                                || !focusedField.getBoolean(state)) {
                            return result;
                        }
                        return listBorderModifier.invoke(
                                null,
                                result,
                                0.45f,
                                pack(scheme.primary),
                                borderShapeField.get(shapeInfo));
                    });
        }

        for (Method method : sharedTabs.getDeclaredMethods()) {
            if (!method.getName().equals("tabGridItemContainerColor")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_LOWEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        MaterialYouScheme scheme = dynamicDark;
                        return !monetColorization || scheme == null
                                ? chain.proceed()
                                : pack(scheme.surfaceContainerHigh);
                    });
        }

        Class<?> tabLayout = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabpage.TabLayoutKt",
                false, classLoader);
        for (Method method : tabLayout.getDeclaredMethods()) {
            if (!method.getName().equals("access$getTabShapeInfo")
                    || method.getParameterCount() != 4) {
                continue;
            }
            deoptimize(method);
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        if (!betterUi) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        arguments.set(2, 1);
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> tabRowDefaults = Class.forName(
                "androidx.compose.material3.TabRowDefaults", false, classLoader);
        for (Method method : tabRowDefaults.getDeclaredMethods()) {
            if (!method.getName().startsWith("PrimaryIndicator-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        MaterialYouScheme scheme = dynamicDark;
                        if (!monetColorization || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookTabListSurfaces(ClassLoader classLoader) throws Exception {
        Class<?> backgroundKt = Class.forName(
                "androidx.compose.foundation.BackgroundKt", false, classLoader);
        Class<?> modifierClassForBorder = Class.forName(
                "androidx.compose.ui.Modifier", false, classLoader);
        Class<?> shapeClassForBorder = Class.forName(
                "androidx.compose.ui.graphics.Shape", false, classLoader);
        Class<?> borderKt = Class.forName(
                "androidx.compose.foundation.BorderKt", false, classLoader);
        Method innerBorder = null;
        for (Method candidate : borderKt.getDeclaredMethods()) {
            if (candidate.getName().startsWith("border-")
                    && candidate.getParameterCount() == 4
                    && candidate.getParameterTypes()[0] == modifierClassForBorder
                    && candidate.getParameterTypes()[1] == float.class
                    && candidate.getParameterTypes()[2] == long.class
                    && candidate.getParameterTypes()[3] == shapeClassForBorder) {
                innerBorder = candidate;
                innerBorder.setAccessible(true);
                break;
            }
        }
        if (innerBorder == null) {
            throw new NoSuchMethodException("Compose inner border");
        }
        Method listInnerBorder = innerBorder;
        for (Method method : backgroundKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("background-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean tabItem = false;
                        boolean dismissBackground = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            String owner = frame.getClassName();
                            if (owner.contains(".tabstray.ui.tabitems.TabListTabItemKt")) {
                                tabItem = true;
                            }
                            if (owner.contains(
                                    ".compose.DismissibleItemBackgroundKt")) {
                                dismissBackground = true;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!monetColorization || !tabItem || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        boolean selected = false;
                        Object shape = null;
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                selected = ((Long) arguments.get(index)).longValue()
                                        == pack(scheme.primaryContainer);
                                arguments.set(index, pack(dismissBackground
                                        ? 0x00000000
                                        : scheme.surfaceContainerHigh));
                                break;
                            }
                        }
                        for (int index = 0; index < types.length; index++) {
                            if (shapeClassForBorder.isAssignableFrom(types[index])) {
                                shape = arguments.get(index);
                                break;
                            }
                        }
                        Object result = chain.proceed(arguments.toArray());
                        return result;
                    });
        }

        Class<?> tabListItem = Class.forName(
                "org.mozilla.fenix.tabstray.ui.tabitems.TabListTabItemKt",
                false, classLoader);
        Class<?> modifierClass = Class.forName(
                "androidx.compose.ui.Modifier", false, classLoader);
        Class<?> sizeKt = Class.forName(
                "androidx.compose.foundation.layout.SizeKt", false, classLoader);
        for (Method sizeMethod : sizeKt.getDeclaredMethods()) {
            if (!sizeMethod.getName().startsWith("size-")
                    || sizeMethod.getParameterCount() != 3
                    || sizeMethod.getParameterTypes()[1] != float.class
                    || sizeMethod.getParameterTypes()[2] != float.class) {
                continue;
            }
            hook(sizeMethod)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean thumbnail = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.tabitems.TabListTabItemKt")
                                    && "Thumbnail".equals(frame.getMethodName())) {
                                thumbnail = true;
                                break;
                            }
                        }
                        if (!betterUi || !thumbnail) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        arguments.set(1, 87f);
                        arguments.set(2, 76f);
                        return chain.proceed(arguments.toArray());
                    });
        }
        Class<?> paddingKt = Class.forName(
                "androidx.compose.foundation.layout.PaddingKt", false, classLoader);
        for (Method paddingMethod : paddingKt.getDeclaredMethods()) {
            if (!paddingMethod.getName().startsWith("padding-qDBjuR0")
                    || paddingMethod.getParameterCount() != 6) {
                continue;
            }
            hook(paddingMethod)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean listItemLayout = false;
                        boolean gridItemLayout = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.tabitems.TabListTabItemKt")) {
                                listItemLayout = true;
                            }
                            if (frame.getClassName().contains(
                                    "TabGridTabItemKt$$ExternalSyntheticLambda4")) {
                                gridItemLayout = true;
                            }
                        }
                        if (!betterUi || (!listItemLayout && !gridItemLayout)) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        if (gridItemLayout
                                && arguments.get(1) instanceof Float
                                && arguments.get(2) instanceof Float
                                && arguments.get(3) instanceof Float
                                && arguments.get(4) instanceof Float
                                && arguments.get(5) instanceof Integer) {
                            arguments.set(1, 0f);
                            arguments.set(2, 0f);
                            arguments.set(3, 0f);
                            arguments.set(4, 0f);
                            arguments.set(5, 0);
                            return chain.proceed(arguments.toArray());
                        }
                        if (arguments.get(1) instanceof Float
                                && arguments.get(2) instanceof Float
                                && arguments.get(3) instanceof Float
                                && arguments.get(4) instanceof Float
                                && arguments.get(5) instanceof Integer
                                && Math.abs((Float) arguments.get(2) - 8f) < 0.1f
                                && Math.abs((Float) arguments.get(4) - 8f) < 0.1f
                                && (((Integer) arguments.get(5)) & 0x4) != 0) {
                            arguments.set(1, 0f);
                            arguments.set(2, 0f);
                            arguments.set(3, 8f);
                            arguments.set(4, 0f);
                            arguments.set(5,
                                    ((Integer) arguments.get(5)) & ~0x4);
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
        for (Method heightMethod : sizeKt.getDeclaredMethods()) {
            if (!heightMethod.getName().startsWith("height-")
                    || heightMethod.getParameterCount() != 2
                    || heightMethod.getParameterTypes()[1] != float.class) {
                continue;
            }
            hook(heightMethod)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean gridItemLayout = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    "TabGridTabItemKt$$ExternalSyntheticLambda4")) {
                                gridItemLayout = true;
                                break;
                            }
                        }
                        if (!betterUi || !gridItemLayout) {
                            return chain.proceed();
                        }
                        float height = (Float) chain.getArg(1);
                        if (height >= 7.5f && height <= 8.5f) {
                            java.util.List<Object> arguments = chain.getArgs();
                            arguments.set(1, 0f);
                            return chain.proceed(arguments.toArray());
                        }
                        return chain.proceed();
                    });
        }
        Class<?> lazyDsl = Class.forName(
                "androidx.compose.foundation.lazy.LazyDslKt", false, classLoader);
        Class<?> paddingImpl = Class.forName(
                "androidx.compose.foundation.layout.PaddingValuesImpl",
                false, classLoader);
        Constructor<?> paddingConstructor = paddingImpl.getDeclaredConstructor(
                float.class, float.class, float.class, float.class);
        paddingConstructor.setAccessible(true);
        Field paddingStart = paddingImpl.getDeclaredField("start");
        Field paddingTop = paddingImpl.getDeclaredField("top");
        Field paddingEnd = paddingImpl.getDeclaredField("end");
        Field paddingBottom = paddingImpl.getDeclaredField("bottom");
        paddingStart.setAccessible(true);
        paddingTop.setAccessible(true);
        paddingEnd.setAccessible(true);
        paddingBottom.setAccessible(true);
        Class<?> arrangementKt = Class.forName(
                "androidx.compose.foundation.layout.Arrangement", false, classLoader);
        Method spacedBy = arrangementKt.getDeclaredMethod(
                "spacedBy-0680j_4", float.class);
        spacedBy.setAccessible(true);
        Object tabSpacing = spacedBy.invoke(null, 10f);
        for (Method method : lazyDsl.getDeclaredMethods()) {
            if (!method.getName().equals("LazyColumn")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean syncedTabs = false;
                        boolean tabList = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.syncedtabs.SyncedTabsListKt")) {
                                syncedTabs = true;
                            }
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.tabpage.TabLayoutKt")) {
                                tabList = true;
                            }
                        }
                        if (!betterUi || (!syncedTabs && !tabList)) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (tabList && types[index].getName().equals(
                                    "androidx.compose.foundation.layout.PaddingValues")
                                    && paddingImpl.isInstance(
                                    arguments.get(index))) {
                                Object currentPadding = arguments.get(index);
                                arguments.set(index,
                                        paddingConstructor.newInstance(
                                                paddingStart.getFloat(
                                                        currentPadding),
                                                12f,
                                                paddingEnd.getFloat(
                                                        currentPadding),
                                                paddingBottom.getFloat(
                                                        currentPadding)));
                            }
                            if (syncedTabs && types[index].getName().equals(
                                    "androidx.compose.foundation.layout.PaddingValues")
                                    && arguments.get(index) == null) {
                                arguments.set(index, paddingConstructor.newInstance(
                                        0f, 12f, 0f, 0f));
                                for (int maskIndex = types.length - 1;
                                        maskIndex >= 0; maskIndex--) {
                                    if (types[maskIndex] == int.class
                                            && arguments.get(maskIndex) instanceof Integer
                                            && (((Integer) arguments.get(maskIndex)) & 0x4)
                                            != 0) {
                                        arguments.set(maskIndex,
                                                ((Integer) arguments.get(maskIndex)) & ~0x4);
                                        break;
                                    }
                                }
                            }
                            if (types[index].getName().equals(
                                    "androidx.compose.foundation.layout.Arrangement$Vertical")) {
                                arguments.set(index, tabSpacing);
                                for (int maskIndex = types.length - 1;
                                        maskIndex >= 0; maskIndex--) {
                                    if (types[maskIndex] == int.class
                                            && arguments.get(maskIndex) instanceof Integer
                                            && (((Integer) arguments.get(maskIndex)) & 0x10)
                                            != 0) {
                                        arguments.set(maskIndex,
                                                ((Integer) arguments.get(maskIndex)) & ~0x10);
                                        break;
                                    }
                                }
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookHomepageWordmark(ClassLoader classLoader) throws Exception {
        Class<?> wordmark = Class.forName(
                "org.mozilla.fenix.home.ui.WordmarkKt", false, classLoader);
        for (Method method : wordmark.getDeclaredMethods()) {
            if (!method.getName().equals("WordmarkLogo")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> null);
        }
    }

    private void hookHomepageSectionHeadings(ClassLoader classLoader) throws Exception {
        Class<?> textKt = Class.forName(
                "androidx.compose.material3.TextKt", false, classLoader);
        for (Method method : textKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Text-")
                    || method.getParameterCount() == 0
                    || method.getParameterTypes()[0] != String.class) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        String text = (String) chain.getArg(0);
                        boolean syncCaption =
                                "Manage what you back up and sync".equals(text)
                                        || "Manage what you back up and synchronise".equals(text);
                        boolean quitCaption = "Quit Firefox".equals(text);
                        if (!"Shortcuts".equals(text)
                                && !"Jump back in".equals(text)
                                && !"Bookmarks".equals(text)
                                && !"Recently visited".equalsIgnoreCase(text)
                                && !syncCaption
                                && !quitCaption) {
                            return chain.proceed();
                        }
                        boolean expectedSurface = syncCaption || quitCaption;
                        boolean quickAccessMenu = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".components.menu.compose.")) {
                                quickAccessMenu = true;
                            }
                            if (frame.getClassName().startsWith(
                                    "org.mozilla.fenix.home.")) {
                                expectedSurface = true;
                            }
                        }
                        if ("Bookmarks".equals(text) && quickAccessMenu) {
                            return chain.proceed();
                        }
                        if (!expectedSurface) {
                            return chain.proceed();
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 1; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(
                                        quitCaption ? scheme.onSurface : scheme.primary));
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookProgressIndicators(ClassLoader classLoader) throws Exception {
        Class<?> progress = Class.forName(
                "androidx.compose.material3.ProgressIndicatorKt", false, classLoader);
        for (Method method : progress.getDeclaredMethods()) {
            if (!method.getName().startsWith("LinearProgressIndicator-")
                    && !method.getName().startsWith("CircularProgressIndicator-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        MaterialYouScheme scheme = dynamicDark;
                        if (scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> animatedProgress = Class.forName(
                "mozilla.components.compose.base.progressbar.AnimatedProgressBarKt",
                false, classLoader);
        Class<?> composeColor = Class.forName(
                "androidx.compose.ui.graphics.Color", false, classLoader);
        Constructor<?> colorConstructor =
                composeColor.getDeclaredConstructor(long.class);
        colorConstructor.setAccessible(true);
        for (Method method : animatedProgress.getDeclaredMethods()) {
            if (!method.getName().startsWith("AnimatedProgressBar-")
                    || method.getParameterCount() < 6) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean addressBar = false;
                        for (StackTraceElement frame
                                : Thread.currentThread().getStackTrace()) {
                            String owner = frame.getClassName();
                            if (owner.startsWith(
                                    "mozilla.components.compose.browser.toolbar.")
                                    || owner.startsWith(
                                    "org.mozilla.fenix.components.toolbar.")) {
                                addressBar = true;
                                break;
                            }
                        }
                        if (!addressBar) {
                            return chain.proceed();
                        }
                        stylingAddressProgress.set(true);
                        try {
                            return chain.proceed();
                        } finally {
                            stylingAddressProgress.set(false);
                        }
                    });
        }

        Class<?> progressBrush = Class.forName(
                "mozilla.components.compose.base.progressbar."
                        + "AnimatedProgressBarKt$AnimatedProgressBar$brush$1$1",
                false, classLoader);
        for (Constructor<?> constructor : progressBrush.getDeclaredConstructors()) {
            if (constructor.getParameterCount() == 0
                    || !java.util.List.class.isAssignableFrom(
                    constructor.getParameterTypes()[0])) {
                continue;
            }
            hook(constructor)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        if (!stylingAddressProgress.get()) {
                            return chain.proceed();
                        }
                        Integer accent = systemPaletteColor(
                                Resources.getSystem(), "system_accent1_200");
                        if (accent == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        java.util.List<?> originalColors =
                                (java.util.List<?>) arguments.get(0);
                        int colorCount = Math.max(
                                originalColors != null
                                        ? originalColors.size() : 0,
                                2);
                        java.util.ArrayList<Object> accentColors =
                                new java.util.ArrayList<>(colorCount);
                        for (int index = 0; index < colorCount; index++) {
                            accentColors.add(
                                    colorConstructor.newInstance(pack(accent)));
                        }
                        arguments.set(0, accentColors);
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookSyncedTabLinks(ClassLoader classLoader) throws Exception {
        Class<?> textKt = Class.forName(
                "androidx.compose.material3.TextKt", false, classLoader);
        for (Method method : textKt.getDeclaredMethods()) {
            if (!method.getName().startsWith("Text-")
                    || method.getParameterCount() == 0
                    || method.getParameterTypes()[0] != String.class) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        String text = (String) chain.getArg(0);
                        if (text == null) {
                            return chain.proceed();
                        }
                        boolean syncedTabs = false;
                        boolean sectionHeader = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.syncedtabs.SyncedTabsListKt")) {
                                syncedTabs = true;
                                if (frame.getMethodName().contains(
                                        "SyncedTabsSectionHeader")) {
                                    sectionHeader = true;
                                }
                            }
                        }
                        boolean link = text.contains("://")
                                || text.startsWith("www.")
                                || text.matches("^[^ ]+\\.[^ ]+$");
                        MaterialYouScheme scheme = dynamicDark;
                        if (!syncedTabs || (!link && !sectionHeader) || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 1; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                                break;
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }

        Class<?> expandableHeader = Class.forName(
                "org.mozilla.fenix.compose.list.ExpandableListHeaderKt",
                false, classLoader);
        for (Method method : expandableHeader.getDeclaredMethods()) {
            if (!method.getName().startsWith("ExpandableListHeader-")) {
                continue;
            }
            hook(method)
                    .setPriority(XposedInterface.PRIORITY_HIGHEST)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        boolean syncedTabs = false;
                        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
                            if (frame.getClassName().contains(
                                    ".tabstray.ui.syncedtabs.SyncedTabsListKt")) {
                                syncedTabs = true;
                                break;
                            }
                        }
                        MaterialYouScheme scheme = dynamicDark;
                        if (!syncedTabs || scheme == null) {
                            return chain.proceed();
                        }
                        java.util.List<Object> arguments = chain.getArgs();
                        Class<?>[] types = method.getParameterTypes();
                        for (int index = 0; index < types.length; index++) {
                            if (types[index] == long.class) {
                                arguments.set(index, pack(scheme.primary));
                            }
                        }
                        return chain.proceed(arguments.toArray());
                    });
        }
    }

    private void hookComposeScheme(
            Class<?> acorn,
            String methodName,
            boolean dark) throws NoSuchMethodException {
        Method method = acorn.getDeclaredMethod(methodName);
        hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    MaterialYouScheme scheme = dark ? dynamicDark : dynamicLight;
                    if (scheme == null) {
                        scheme = MaterialYouScheme.load(dark);
                    }
                    if (scheme != null) {
                        return newComposeColorScheme(result, scheme);
                    }
                    return result;
                });
    }

    private static Object newComposeColorScheme(Object original, MaterialYouScheme scheme)
            throws ReflectiveOperationException {
        String[] fields = {
                "primary", "onPrimary", "primaryContainer", "onPrimaryContainer",
                "inversePrimary", "secondary", "onSecondary", "secondaryContainer",
                "onSecondaryContainer", "tertiary", "onTertiary", "tertiaryContainer",
                "onTertiaryContainer", "background", "onBackground", "surface",
                "onSurface", "surfaceVariant", "onSurfaceVariant", "surfaceTint",
                "inverseSurface", "inverseOnSurface", "error", "onError",
                "errorContainer", "onErrorContainer", "outline", "outlineVariant",
                "scrim", "surfaceBright", "surfaceDim", "surfaceContainer",
                "surfaceContainerHigh", "surfaceContainerHighest", "surfaceContainerLow",
                "surfaceContainerLowest", "primaryFixed", "primaryFixedDim",
                "onPrimaryFixed", "onPrimaryFixedVariant", "secondaryFixed",
                "secondaryFixedDim", "onSecondaryFixed", "onSecondaryFixedVariant",
                "tertiaryFixed", "tertiaryFixedDim", "onTertiaryFixed",
                "onTertiaryFixedVariant"
        };
        Class<?> type = original.getClass();
        Class<?>[] parameterTypes = new Class<?>[fields.length];
        Arrays.fill(parameterTypes, long.class);
        Constructor<?> constructor = type.getDeclaredConstructor(parameterTypes);
        constructor.setAccessible(true);

        Object[] values = new Object[fields.length];
        for (int index = 0; index < fields.length; index++) {
            Field field = type.getDeclaredField(fields[index]);
            field.setAccessible(true);
            Integer replacement = composeRole(fields[index], scheme);
            values[index] = replacement != null
                    ? pack(replacement)
                    : field.getLong(original);
        }
        return constructor.newInstance(values);
    }

    private static Integer composeRole(String field, MaterialYouScheme scheme) {
        switch (field) {
            case "primary": return scheme.primary;
            case "onPrimary": return scheme.onPrimary;
            case "primaryContainer": return scheme.primaryContainer;
            case "onPrimaryContainer": return scheme.onPrimaryContainer;
            case "inversePrimary": return scheme.inversePrimary;
            case "secondary": return scheme.secondary;
            case "onSecondary": return scheme.onSecondary;
            case "secondaryContainer": return scheme.secondaryContainer;
            case "onSecondaryContainer": return scheme.onSecondaryContainer;
            case "tertiary": return scheme.tertiary;
            case "onTertiary": return scheme.onTertiary;
            case "tertiaryContainer": return scheme.tertiaryContainer;
            case "onTertiaryContainer": return scheme.onTertiaryContainer;
            case "background": return scheme.background;
            case "onBackground": return scheme.onBackground;
            case "surface": return scheme.surface;
            case "onSurface": return scheme.onSurface;
            case "surfaceVariant": return scheme.surfaceVariant;
            case "onSurfaceVariant": return scheme.onSurfaceVariant;
            case "surfaceTint": return scheme.primary;
            case "inverseSurface": return scheme.inverseSurface;
            case "inverseOnSurface": return scheme.inverseOnSurface;
            case "outline": return scheme.outline;
            case "outlineVariant":
                return betterUi ? 0x00000000 : scheme.outlineVariant;
            case "surfaceBright": return scheme.surface;
            case "surfaceDim": return scheme.surfaceDim;
            case "surfaceContainer": return scheme.surfaceContainer;
            case "surfaceContainerHigh": return scheme.surface;
            case "surfaceContainerHighest": return scheme.surface;
            case "surfaceContainerLow": return scheme.surfaceContainerLow;
            case "surfaceContainerLowest": return scheme.surface;
            case "primaryFixed": return scheme.primaryFixed;
            case "primaryFixedDim": return scheme.primaryFixedDim;
            case "onPrimaryFixed": return scheme.onPrimaryFixed;
            case "onPrimaryFixedVariant": return scheme.onPrimaryFixedVariant;
            case "secondaryFixed": return scheme.secondaryFixed;
            case "secondaryFixedDim": return scheme.secondaryFixedDim;
            case "onSecondaryFixed": return scheme.onSecondaryFixed;
            case "onSecondaryFixedVariant": return scheme.onSecondaryFixedVariant;
            case "tertiaryFixed": return scheme.tertiaryFixed;
            case "tertiaryFixedDim": return scheme.tertiaryFixedDim;
            case "onTertiaryFixed": return scheme.onTertiaryFixed;
            case "onTertiaryFixedVariant": return scheme.onTertiaryFixedVariant;
            default: return null;
        }
    }

    private static void applyComposeColorScheme(Object target, MaterialYouScheme s)
            throws ReflectiveOperationException {
        setColor(target, "primary", s.primary);
        setColor(target, "onPrimary", s.onPrimary);
        setColor(target, "primaryContainer", s.primaryContainer);
        setColor(target, "onPrimaryContainer", s.onPrimaryContainer);
        setColor(target, "inversePrimary", s.inversePrimary);
        setColor(target, "primaryFixed", s.primaryFixed);
        setColor(target, "primaryFixedDim", s.primaryFixedDim);
        setColor(target, "onPrimaryFixed", s.onPrimaryFixed);
        setColor(target, "onPrimaryFixedVariant", s.onPrimaryFixedVariant);

        setColor(target, "secondary", s.secondary);
        setColor(target, "onSecondary", s.onSecondary);
        setColor(target, "secondaryContainer", s.secondaryContainer);
        setColor(target, "onSecondaryContainer", s.onSecondaryContainer);
        setColor(target, "secondaryFixed", s.secondaryFixed);
        setColor(target, "secondaryFixedDim", s.secondaryFixedDim);
        setColor(target, "onSecondaryFixed", s.onSecondaryFixed);
        setColor(target, "onSecondaryFixedVariant", s.onSecondaryFixedVariant);

        setColor(target, "tertiary", s.tertiary);
        setColor(target, "onTertiary", s.onTertiary);
        setColor(target, "tertiaryContainer", s.tertiaryContainer);
        setColor(target, "onTertiaryContainer", s.onTertiaryContainer);
        setColor(target, "tertiaryFixed", s.tertiaryFixed);
        setColor(target, "tertiaryFixedDim", s.tertiaryFixedDim);
        setColor(target, "onTertiaryFixed", s.onTertiaryFixed);
        setColor(target, "onTertiaryFixedVariant", s.onTertiaryFixedVariant);

        setColor(target, "background", s.background);
        setColor(target, "onBackground", s.onBackground);
        setColor(target, "surface", s.surface);
        setColor(target, "onSurface", s.onSurface);
        setColor(target, "surfaceVariant", s.surfaceVariant);
        setColor(target, "onSurfaceVariant", s.onSurfaceVariant);
        setColor(target, "inverseSurface", s.inverseSurface);
        setColor(target, "inverseOnSurface", s.inverseOnSurface);
        setColor(target, "outline", s.outline);
        setColor(target, "outlineVariant",
                betterUi ? 0x00000000 : s.outlineVariant);
        setColor(target, "surfaceBright", s.surface);
        setColor(target, "surfaceDim", s.surfaceDim);
        setColor(target, "surfaceContainer", s.surfaceContainer);
        setColor(target, "surfaceContainerHigh", s.surface);
        setColor(target, "surfaceContainerHighest", s.surface);
        setColor(target, "surfaceContainerLow", s.surfaceContainerLow);
        setColor(target, "surfaceContainerLowest", s.surface);
        setColor(target, "surfaceTint", s.primary);
    }

    private static void setColor(Object target, String fieldName, int argb)
            throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.setLong(target, pack(argb));
    }

    private static long pack(int argb) {
        return ((long) argb) << 32;
    }

    private static void applyAcornExtensionColors(Class<?> acorn, ClassLoader classLoader)
            throws Exception {
        Class<?> colorClass = Class.forName(
                "androidx.compose.ui.graphics.Color", false, classLoader);
        Constructor<?> colorConstructor = colorClass.getDeclaredConstructor(long.class);
        colorConstructor.setAccessible(true);

        applyAcornPalette(
                staticField(acorn, "darkColorPalette"),
                dynamicDark != null ? dynamicDark : MaterialYouScheme.load(true),
                colorConstructor);
        applyAcornPalette(
                staticField(acorn, "privateColorPalette"),
                dynamicDark != null ? dynamicDark : MaterialYouScheme.load(true),
                colorConstructor);
        applyAcornPalette(
                staticField(acorn, "lightColorPalette"),
                dynamicLight != null ? dynamicLight : MaterialYouScheme.load(false),
                colorConstructor);
    }

    private static Object staticField(Class<?> type, String name)
            throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static void applyAcornPalette(
            Object palette,
            MaterialYouScheme s,
            Constructor<?> colorConstructor) throws Exception {
        if (palette == null || s == null) {
            return;
        }
        setState(palette, "layerGradientStart$delegate", s.primaryContainer, colorConstructor);
        setState(palette, "layerGradientEnd$delegate", s.tertiaryContainer, colorConstructor);
        setState(palette, "formDefault$delegate", s.outline, colorConstructor);
        setState(palette, "textOnColorPrimary$delegate", s.onPrimary, colorConstructor);
        setState(palette, "iconOnColor$delegate", s.onPrimary, colorConstructor);
        setState(palette, "selectedText$delegate", s.secondaryContainer, colorConstructor);
        setState(palette, "surfaceDimVariant$delegate", s.surfaceDim, colorConstructor);
        setState(palette, "iconPrivate$delegate", s.tertiary, colorConstructor);
    }

    private static void setState(
            Object palette,
            String fieldName,
            int argb,
            Constructor<?> colorConstructor) throws Exception {
        Field field = palette.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        Object state = field.get(palette);
        Object color = colorConstructor.newInstance(pack(argb));
        Method setValue = state.getClass().getMethod("setValue", Object.class);
        setValue.invoke(state, color);
    }

    private static boolean isDark(Resources resources) {
        return (resources.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private static final class MaterialYouScheme {
        boolean dark;
        int primary, onPrimary, primaryContainer, onPrimaryContainer, inversePrimary;
        int secondary, onSecondary, secondaryContainer, onSecondaryContainer;
        int tertiary, onTertiary, tertiaryContainer, onTertiaryContainer;
        int primaryFixed, primaryFixedDim, onPrimaryFixed, onPrimaryFixedVariant;
        int secondaryFixed, secondaryFixedDim, onSecondaryFixed, onSecondaryFixedVariant;
        int tertiaryFixed, tertiaryFixedDim, onTertiaryFixed, onTertiaryFixedVariant;
        int background, onBackground, surface, onSurface, surfaceVariant, onSurfaceVariant;
        int inverseSurface, inverseOnSurface, outline, outlineVariant;
        int surfaceBright, surfaceDim, surfaceContainer, surfaceContainerHigh;
        int surfaceContainerHighest, surfaceContainerLow, surfaceContainerLowest;

        static MaterialYouScheme load(boolean dark) {
            try {
                MaterialYouScheme s = new MaterialYouScheme();
                s.dark = dark;
                if (dark) {
                    s.primary = system("system_accent1_200");
                    s.onPrimary = system("system_accent1_800");
                    s.primaryContainer = system("system_accent1_700");
                    s.onPrimaryContainer = system("system_accent1_100");
                    s.inversePrimary = system("system_accent1_600");
                    s.secondary = system("system_accent2_200");
                    s.onSecondary = system("system_accent2_800");
                    s.secondaryContainer = system("system_accent2_700");
                    s.onSecondaryContainer = system("system_accent2_100");
                    s.tertiary = system("system_accent3_200");
                    s.onTertiary = system("system_accent3_800");
                    s.tertiaryContainer = system("system_accent3_700");
                    s.onTertiaryContainer = system("system_accent3_100");
                    s.background = system("system_neutral1_900");
                    s.onBackground = system("system_neutral1_100");
                    s.surface = s.background;
                    s.onSurface = s.onBackground;
                    s.surfaceVariant = system("system_neutral2_700");
                    s.onSurfaceVariant = system("system_neutral2_200");
                    s.inverseSurface = system("system_neutral1_200");
                    s.inverseOnSurface = system("system_neutral1_800");
                    s.outline = system("system_neutral2_400");
                    s.outlineVariant = system("system_neutral2_700");
                    s.surfaceBright = system("system_neutral1_700");
                    s.surfaceDim = system("system_neutral1_900");
                    s.surfaceContainerLowest = system("system_neutral1_1000");
                    s.surfaceContainerLow = system("system_neutral1_900");
                    s.surfaceContainer = system("system_neutral1_800");
                    s.surfaceContainerHigh = system("system_neutral1_700");
                    s.surfaceContainerHighest = system("system_neutral1_600");
                } else {
                    s.primary = system("system_accent1_600");
                    s.onPrimary = system("system_accent1_0");
                    s.primaryContainer = system("system_accent1_100");
                    s.onPrimaryContainer = system("system_accent1_900");
                    s.inversePrimary = system("system_accent1_200");
                    s.secondary = system("system_accent2_600");
                    s.onSecondary = system("system_accent2_0");
                    s.secondaryContainer = system("system_accent2_100");
                    s.onSecondaryContainer = system("system_accent2_900");
                    s.tertiary = system("system_accent3_600");
                    s.onTertiary = system("system_accent3_0");
                    s.tertiaryContainer = system("system_accent3_100");
                    s.onTertiaryContainer = system("system_accent3_900");
                    s.background = system("system_neutral1_10");
                    s.onBackground = system("system_neutral1_900");
                    s.surface = s.background;
                    s.onSurface = s.onBackground;
                    s.surfaceVariant = system("system_neutral2_100");
                    s.onSurfaceVariant = system("system_neutral2_700");
                    s.inverseSurface = system("system_neutral1_800");
                    s.inverseOnSurface = system("system_neutral1_100");
                    s.outline = system("system_neutral2_500");
                    s.outlineVariant = system("system_neutral2_200");
                    s.surfaceBright = system("system_neutral1_10");
                    s.surfaceDim = system("system_neutral1_100");
                    s.surfaceContainerLowest = system("system_neutral1_0");
                    s.surfaceContainerLow = system("system_neutral1_10");
                    s.surfaceContainer = system("system_neutral1_50");
                    s.surfaceContainerHigh = system("system_neutral1_100");
                    s.surfaceContainerHighest = system("system_neutral1_200");
                }
                s.primaryFixed = system("system_accent1_100");
                s.primaryFixedDim = system("system_accent1_200");
                s.onPrimaryFixed = system("system_accent1_900");
                s.onPrimaryFixedVariant = system("system_accent1_700");
                s.secondaryFixed = system("system_accent2_100");
                s.secondaryFixedDim = system("system_accent2_200");
                s.onSecondaryFixed = system("system_accent2_900");
                s.onSecondaryFixedVariant = system("system_accent2_700");
                s.tertiaryFixed = system("system_accent3_100");
                s.tertiaryFixedDim = system("system_accent3_200");
                s.onTertiaryFixed = system("system_accent3_900");
                s.onTertiaryFixedVariant = system("system_accent3_700");
                return s;
            } catch (Resources.NotFoundException ignored) {
                return null;
            }
        }

        static MaterialYouScheme loadFrom(Resources resources, boolean dark) {
            String mode = dark ? "dark" : "light";
            try {
                MaterialYouScheme s = new MaterialYouScheme();
                s.dark = dark;
                s.primary = material(resources, mode, "primary");
                s.onPrimary = material(resources, mode, "on_primary");
                s.primaryContainer = material(resources, mode, "primary_container");
                s.onPrimaryContainer = material(resources, mode, "on_primary_container");
                s.inversePrimary = material(resources, mode, "inverse_primary");
                s.secondary = material(resources, mode, "secondary");
                s.onSecondary = material(resources, mode, "on_secondary");
                s.secondaryContainer = material(resources, mode, "secondary_container");
                s.onSecondaryContainer = material(resources, mode, "on_secondary_container");
                s.tertiary = material(resources, mode, "tertiary");
                s.onTertiary = material(resources, mode, "on_tertiary");
                s.tertiaryContainer = material(resources, mode, "tertiary_container");
                s.onTertiaryContainer = material(resources, mode, "on_tertiary_container");
                s.background = material(resources, mode, "background");
                s.onBackground = material(resources, mode, "on_background");
                s.surface = material(resources, mode, "surface");
                s.onSurface = material(resources, mode, "on_surface");
                s.surfaceVariant = material(resources, mode, "surface_variant");
                s.onSurfaceVariant = material(resources, mode, "on_surface_variant");
                s.inverseSurface = material(resources, mode, "inverse_surface");
                s.inverseOnSurface = material(resources, mode, "inverse_on_surface");
                s.outline = material(resources, mode, "outline");
                s.outlineVariant = material(resources, mode, "outline_variant");
                s.surfaceBright = material(resources, mode, "surface_bright");
                s.surfaceDim = material(resources, mode, "surface_dim");
                s.surfaceContainer = material(resources, mode, "surface_container");
                s.surfaceContainerHigh = material(resources, mode, "surface_container_high");
                s.surfaceContainerHighest =
                        material(resources, mode, "surface_container_highest");
                s.surfaceContainerLow = material(resources, mode, "surface_container_low");
                s.surfaceContainerLowest =
                        material(resources, mode, "surface_container_lowest");

                s.primaryFixed = fixed(resources, "primary_fixed");
                s.primaryFixedDim = fixed(resources, "primary_fixed_dim");
                s.onPrimaryFixed = fixed(resources, "on_primary_fixed");
                s.onPrimaryFixedVariant = fixed(resources, "on_primary_fixed_variant");
                s.secondaryFixed = fixed(resources, "secondary_fixed");
                s.secondaryFixedDim = fixed(resources, "secondary_fixed_dim");
                s.onSecondaryFixed = fixed(resources, "on_secondary_fixed");
                s.onSecondaryFixedVariant = fixed(resources, "on_secondary_fixed_variant");
                s.tertiaryFixed = fixed(resources, "tertiary_fixed");
                s.tertiaryFixedDim = fixed(resources, "tertiary_fixed_dim");
                s.onTertiaryFixed = fixed(resources, "on_tertiary_fixed");
                s.onTertiaryFixedVariant = fixed(resources, "on_tertiary_fixed_variant");
                return s;
            } catch (Resources.NotFoundException ignored) {
                return load(dark);
            }
        }

        private static int material(Resources resources, String mode, String role) {
            return resourceColor(resources,
                    "m3_sys_color_dynamic_" + mode + "_" + role);
        }

        private static int fixed(Resources resources, String role) {
            return resourceColor(resources, "m3_sys_color_dynamic_" + role);
        }

        private static int resourceColor(Resources resources, String name) {
            int id = 0;
            for (String packageName : FIREFOX_PACKAGES) {
                id = resources.getIdentifier(name, "color", packageName);
                if (id != 0) {
                    break;
                }
            }
            if (id == 0) {
                throw new Resources.NotFoundException(name);
            }
            return resources.getColor(id, null);
        }

        Integer resource(String name) {
            if ("m3_ref_palette_neutral10".equals(name)) {
                return dark ? surfaceContainerLow : onSurface;
            }

            String materialRole = null;
            if (name.startsWith("m3_sys_color_dark_")) {
                materialRole = name.substring("m3_sys_color_dark_".length());
            } else if (name.startsWith("m3_sys_color_light_")) {
                materialRole = name.substring("m3_sys_color_light_".length());
            }
            if (materialRole != null) {
                Integer materialColor = materialRole(materialRole);
                if (materialColor != null) {
                    return materialColor;
                }
            }

            String normalized = name.startsWith("fx_mobile_private_")
                    ? "fx_mobile_" + name.substring("fx_mobile_private_".length())
                    : name;
            switch (normalized) {
                case "fx_mobile_primary": return primary;
                case "fx_mobile_on_primary": return onPrimary;
                case "fx_mobile_primary_container": return primaryContainer;
                case "fx_mobile_on_primary_container": return onPrimaryContainer;
                case "fx_mobile_primary_inverse": return inversePrimary;
                case "fx_mobile_secondary": return secondary;
                case "fx_mobile_on_secondary": return onSecondary;
                case "fx_mobile_secondary_container": return secondaryContainer;
                case "fx_mobile_on_secondary_container": return onSecondaryContainer;
                case "fx_mobile_tertiary": return tertiary;
                case "fx_mobile_on_tertiary": return onTertiary;
                case "fx_mobile_tertiary_container": return tertiaryContainer;
                case "fx_mobile_on_tertiary_container": return onTertiaryContainer;
                case "fx_mobile_background": return background;
                case "fx_mobile_on_background": return onBackground;
                case "fx_mobile_surface": return surface;
                case "fx_mobile_on_surface": return onSurface;
                case "fx_mobile_surface_variant": return surfaceVariant;
                case "fx_mobile_on_surface_variant": return onSurfaceVariant;
                case "fx_mobile_surface_inverse": return inverseSurface;
                case "fx_mobile_on_surface_inverse": return inverseOnSurface;
                case "fx_mobile_outline": return outline;
                case "fx_mobile_outline_variant":
                    return betterUi ? 0x00000000 : outlineVariant;
                case "fx_mobile_surface_bright": return surface;
                case "fx_mobile_surface_dim": return surfaceDim;
                case "fx_mobile_surface_container": return surfaceContainer;
                case "fx_mobile_surface_container_high": return surface;
                case "fx_mobile_surface_container_highest": return surface;
                case "fx_mobile_surface_container_low": return surfaceContainerLow;
                case "fx_mobile_surface_container_lowest": return surface;
                case "fx_mobile_layer_color_2": return surface;
                case "fx_mobile_layer_color_3": return surface;
                case "fx_mobile_layer_color_gradient_start": return primaryContainer;
                case "fx_mobile_layer_color_gradient_end": return tertiaryContainer;
                case "accent_normal_theme":
                case "accent_high_contrast_normal_theme":
                case "accent_private_theme":
                case "accent_high_contrast_private_theme":
                case "accent_material_dark":
                case "accent_material_light":
                case "mozac_feature_addons_text_color_accent":
                case "mozac_feature_readerview_selected":
                    return primary;
                case "homepage_edge_to_edge_gradient_start": return surfaceContainerLow;
                case "homepage_edge_to_edge_gradient_end": return surfaceContainer;
                case "homepage_tab_edge_to_edge_tab_strip_item_background_active":
                    return surfaceContainerHigh;
                case "homepage_tab_edge_to_edge_tab_strip_item_background_inactive":
                    return surfaceContainerLow;
                case "homepage_tab_edge_to_edge_toolbar_background":
                    return surfaceContainerHigh;
                case "homepage_tab_edge_to_edge_private_toolbar_outline":
                case "homepage_tab_edge_to_edge_toolbar_outline":
                    return betterUi ? 0x00000000 : outlineVariant;
                case "fx_mobile_splashscreen_background": return background;
                default: return null;
            }
        }

        private Integer materialRole(String role) {
            switch (role) {
                case "primary": return primary;
                case "on_primary": return onPrimary;
                case "primary_container": return primaryContainer;
                case "on_primary_container": return onPrimaryContainer;
                case "inverse_primary": return inversePrimary;
                case "secondary": return secondary;
                case "on_secondary": return onSecondary;
                case "secondary_container": return secondaryContainer;
                case "on_secondary_container": return onSecondaryContainer;
                case "tertiary": return tertiary;
                case "on_tertiary": return onTertiary;
                case "tertiary_container": return tertiaryContainer;
                case "on_tertiary_container": return onTertiaryContainer;
                case "background": return background;
                case "on_background": return onBackground;
                case "surface": return surface;
                case "on_surface": return onSurface;
                case "surface_variant": return surfaceVariant;
                case "on_surface_variant": return onSurfaceVariant;
                case "inverse_surface": return inverseSurface;
                case "inverse_on_surface": return inverseOnSurface;
                case "outline": return outline;
                case "outline_variant":
                    return betterUi ? 0x00000000 : outlineVariant;
                case "surface_bright": return surface;
                case "surface_dim": return surfaceDim;
                case "surface_container": return surfaceContainer;
                case "surface_container_high": return surface;
                case "surface_container_highest": return surface;
                case "surface_container_low": return surfaceContainerLow;
                case "surface_container_lowest": return surface;
                default: return null;
            }
        }

        private static int system(String name) {
            Resources resources = Resources.getSystem();
            int id = resources.getIdentifier(name, "color", "android");
            if (id == 0) {
                throw new Resources.NotFoundException(name);
            }
            return resources.getColor(id, null);
        }
    }
}
