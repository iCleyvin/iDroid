// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

/** The phone's logical size and the pixels drawn per point, fixed for one boot. */
final class PhoneDisplay {
    static final String PREFS = "phone-display", WIDTH = "points", SCALE = "scale";
    static final String PIXEL_PERFECT = "pixel-perfect";
    /**
     * A wide panel, "WxH" in points ("" for none), and its pixels per point (2 or 3): for a host
     * screen that is landscape and cannot be turned (a handheld's, a television's). iOS gets a
     * screen of that shape and stays upright in it (identity::configure_display).
     */
    static final String WIDE = "wide", WIDE_SCALE = "wide-scale";
    /**
     * The heights in points a wide panel is offered at, and where the chosen one is kept: the
     * first is a host pixel a point, the others fewer points, each drawn over more of the host's.
     */
    static final String WIDE_HIGH = "wide-high";
    static final int[] WIDE_HIGHS = {480, 400, 360};
    static final int AUTO = -1;
    static final int[] WIDTHS = {320, 346, 390, 406, 460, 520};
    private final int shortSide, longSide;
    final int points, quality, scale, width, height;
    final boolean wide;

    PhoneDisplay(int requested, int quality) {
        this(requested, quality, false);
    }

    PhoneDisplay(int requested, int quality, boolean saving) {
        this(requested, quality, saving, 0, 0);
    }

    PhoneDisplay(int requested, int quality, boolean saving, int shortSide, int longSide) {
        this.shortSide = shortSide;
        this.longSide = longSide;
        wide = false;
        int valid = 390;
        for (int w : WIDTHS) if (w == requested) valid = w;
        points = valid;
        this.quality = quality == AUTO || quality == 2 ? quality : 3;
        scale = this.quality == AUTO ? (saving ? 2 : 3) : this.quality;
        width = points * scale;
        // Round in points first so both backing scales have the same layout and even pixels.
        // Extend the iPhone layout on tall phones, up to 21:9. Keep the stock
        // layout on tablets, foldable inner displays and unusually long screens.
        float ratio = shortSide > 0 ? (float) longSide / shortSide : 0;
        if (ratio < 844f / 390 || ratio > 21f / 9) ratio = 844f / 390;
        height = 2 * Math.round(points * ratio / 2) * scale;
    }

    private PhoneDisplay(int widePoints, int highPoints, int scale) {
        shortSide = longSide = 0;
        wide = true;
        points = widePoints;
        quality = this.scale = scale;
        width = widePoints * scale;
        height = highPoints * scale;
    }

    /** The wide panel the saved choice ("WxH" in points) names at this scale, or null for none or a bad one. */
    static PhoneDisplay wide(String points, int scale) {
        if (points == null) return null;
        int x = points.indexOf('x');
        if (x <= 0) return null;
        try {
            return wide(Integer.parseInt(points.substring(0, x)), Integer.parseInt(points.substring(x + 1)), scale);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The wide panel that fills a host window of this size, within what ikernel takes. */
    static PhoneDisplay wide(int w, int h, int scale) {
        if (w <= h || scale < 2 || scale > 3) return null;  // iOS lays nothing out at 1x
        // Even points, and a host smaller or larger than iOS lays out for keeps its shape.
        float fit = Math.max(Math.max(480f / w, 320f / h), 1f);
        if (w * fit > 1024 || h * fit > 600) fit = Math.min(1024f / w, 600f / h);
        int pw = 2 * Math.round(w * fit / 2), ph = 2 * Math.round(h * fit / 2);
        if (pw < 480 || pw > 1024 || ph < 320 || ph > 600 || pw <= ph) return null;
        return new PhoneDisplay(pw, ph, scale);
    }

    String spec() { return mode() + "@" + scale; }

    /** Snap an initial contact at the host rim to the corresponding edge of a 1:1 frame. */
    static float snapToHostRim(float y, int hostHeight, float top, float bottom, float band) {
        if (y >= hostHeight - band) return bottom;
        if (y <= band) return top;
        return y;
    }

    PhoneDisplay effective(java.util.List<String> args) {
        int i = args.lastIndexOf("--phone-display");
        if (i < 0 && args.contains("--panel")) return null;
        if (i < 0) return standard() ? null : this;
        if (i + 1 < args.size()) {
            String spec = args.get(i + 1);
            int at = spec.lastIndexOf('@'), x = spec.indexOf('x');
            if (at > x && x > 0) {
                try {
                    int s = Integer.parseInt(spec.substring(at + 1));
                    PhoneDisplay candidate = s < 2 ? null : wide(Integer.parseInt(spec.substring(0, x)) / s,
                            Integer.parseInt(spec.substring(x + 1, at)) / s, s);
                    if (candidate != null && candidate.spec().equals(spec)) return candidate;
                } catch (NumberFormatException e) {
                    // not a wide panel: one of the phone's below, or none
                }
            }
            for (int w : WIDTHS) for (int s = 2; s <= 3; s++) {
                PhoneDisplay candidate = new PhoneDisplay(w, s);
                if (candidate.spec().equals(args.get(i + 1))) return candidate;
                candidate = new PhoneDisplay(w, s, false, shortSide, longSide);
                if (candidate.spec().equals(args.get(i + 1))) return candidate;
            }
        }
        throw new IllegalArgumentException("Invalid --phone-display");
    }

    // MobileGestalt saves the scale from /chosen across boots, even when the panel
    // has changed. Drop just its generated cache before launchd starts any clients.
    static boolean refreshScale(java.io.File root, int previous, int scale) {
        if (previous == scale) return true;
        java.io.File cache = new java.io.File(root, "private/var/containers/Shared/SystemGroup/"
                + "systemgroup.com.apple.mobilegestaltcache/Library/Caches/com.apple.MobileGestalt.plist");
        return cache.delete() || !cache.exists();
    }

    boolean standard() { return !wide && width == 1170 && height == 2532; }
    String mode() { return width + "x" + height; }
}
