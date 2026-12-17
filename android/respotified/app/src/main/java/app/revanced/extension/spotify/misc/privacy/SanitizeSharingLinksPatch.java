package app.revanced.extension.spotify.misc.privacy;

import app.revanced.extension.shared.privacy.LinkSanitizer;

@SuppressWarnings("unused")
public final class SanitizeSharingLinksPatch {

    private static final LinkSanitizer sanitizer = new LinkSanitizer(
            "si", // Share tracking parameter.
            "utm_source" // Share source, such as "copy-link".
    );

    /**
     * Injection point.
     */
    public static String sanitizeSharingLink(String url) {
        // Clipboard and share intent hooks also see plain text, which must not be parsed as an URL.
        if (!url.startsWith("https://")) return url;
        return sanitizer.sanitizeUrlString(url);
    }
}
