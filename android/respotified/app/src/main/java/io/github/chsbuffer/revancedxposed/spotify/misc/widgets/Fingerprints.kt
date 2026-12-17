package io.github.chsbuffer.revancedxposed.spotify.misc.widgets

import io.github.chsbuffer.revancedxposed.findMethodDirect
import io.github.chsbuffer.revancedxposed.SkipTest
import io.github.chsbuffer.revancedxposed.fingerprint

/**
 * The method that checks whether the calling package holds the BIND_APPWIDGET permission.
 *
 * Only system app launchers are granted that permission, so Spotify uses this check to deny
 * its media provider to third party launchers (breaking the widgets with launchers like Nova).
 * The method has a stable shape across recent app versions:
 * `com.spotify.externalintegration.service.provider.MediaProvider.a(Context):Z`.
 *
 * The primary fingerprint pins the class (a manifest-declared ContentProvider, so its name is
 * not obfuscated) plus the signature. The permission string was removed from newer Spotify
 * versions, so the class and method signature are the primary match.
 */
@get:SkipTest
val canBindAppWidgetPermissionFingerprint = findMethodDirect {
    runCatching {
        fingerprint {
            classMatcher { className("MediaProvider", org.luckypray.dexkit.query.enums.StringMatchType.EndsWith) }
            returns("Z")
            parameters("Landroid/content/Context;")
        }
    }.getOrElse {
        fingerprint {
            returns("Z")
            strings("android.permission.BIND_APPWIDGET")
        }
    }
}
