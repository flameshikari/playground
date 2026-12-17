package io.github.chsbuffer.revancedxposed.spotify.misc.widgets

import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import io.github.chsbuffer.revancedxposed.spotify.SpotifyHook

fun SpotifyHook.FixThirdPartyLaunchersWidgets() {
    runCatching {
        ::canBindAppWidgetPermissionFingerprint.hookMethod(XC_MethodReplacement.returnConstant(true))
    }.onFailure {
        XposedBridge.log("Spotify widget permission hook unavailable: $it")
    }
}
