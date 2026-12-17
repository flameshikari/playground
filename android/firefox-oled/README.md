# Prettyfox for LSPosed

`pw.hexed.prettyfox` is an LSPosed module that adds optional Material You colors and interface improvements
to Firefox for Android without repacking or resigning Firefox.

On Android 12 and newer it maps the wallpaper-derived `accent1`, `accent2`,
`accent3`, `neutral1`, and `neutral2` palettes to Firefox's Material 3 colors.
Light and dark themes receive their corresponding Material color tones.
Private browsing uses the same Monet palette.

Firefox 153 and newer use Compose/Acorn color schemes for much of the UI.
The module hooks those runtime schemes and applies Firefox's bundled official
Material 3 Dynamic Colors theme overlay to every Activity. The overlay is
reapplied when Firefox replaces its theme and before XML layouts are inflated,
covering navigation toolbars and Settings. Compose theme entry points are
deoptimized so private-mode surfaces cannot bypass the hooked Acorn palette.
Legacy custom color lookups are intercepted for screens that do not consume
theme attributes.

The module uses the modern libxposed API 101. It does not contain legacy
XposedBridge metadata or resource hooks.

Android 11 and older are left unchanged because the system Monet resources do
not exist there.

Supported recommended scopes:

- Firefox Beta (`org.mozilla.firefox_beta`)
- Firefox (`org.mozilla.firefox`, with legacy `org.mozilla.fenix` included)
- Firefox Nightly (`org.mozilla.fenix.nightly`)

## Build

Follow the [Android prerequisites](../README.md) and run `make build-firefox-oled` from the repository root. Gradle uses its default debug key unless you provide the previous signing key in `debug/foxmonet-debug.keystore`.

Install the APK from `app/build/outputs/apk/debug/`, enable it for your Firefox package in LSPosed and restart Firefox. Restart the browser after changing the wallpaper or the system theme.
