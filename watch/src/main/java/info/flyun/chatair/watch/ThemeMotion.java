package info.flyun.chatair.watch;

import static info.flyun.chatair.watch.Orbit.smooth;

/** Theme-specific page poses used by the watch baseline transition. */
final class ThemeMotion {
    private ThemeMotion() {}

    static final class Pose {
        float alpha, x, y, scaleX, scaleY, rotation;

        Pose() {}

        Pose(float alpha, float x, float y, float scaleX, float scaleY, float rotation) {
            set(alpha, x, y, scaleX, scaleY, rotation);
        }

        Pose set(float alpha, float x, float y, float scaleX, float scaleY, float rotation) {
            this.alpha = alpha;
            this.x = x;
            this.y = y;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.rotation = rotation;
            return this;
        }
    }

    static Pose enter(int theme, float progress, float width, float height) {
        return enter(theme, progress, width, height, new Pose());
    }

    static Pose enter(int theme, float progress, float width, float height, Pose out) {
        float p = clamp(progress), q = 1f - p;
        float s = (float) Math.sin(Math.PI * p);
        switch (theme) {
            case ThemePalette.PORCELAIN:
                return out.set(smooth(p, .025f, .86f), 0, .038f * height * q,
                        .975f + .025f * p, .975f + .025f * p, 0);
            case ThemePalette.ULTRAVIOLET:
                return out.set(smooth(p, 0, .55f), width * (.15f * q + .026f * s),
                        -.018f * height * q, .94f + .06f * p, .985f + .015f * p,
                        -2.8f * q + 1.2f * s);
            case ThemePalette.EMBER:
                return out.set(smooth(p, .02f, .82f), -.027f * width * q, .022f * height * q,
                        .975f + .025f * p, .94f + .06f * p, -6.2f * q + 1.5f * s);
            case ThemePalette.CURRENT:
            default:
                return out.set(smooth(p, .015f, .76f), .085f * width * q, .018f * height * q,
                        .93f + .07f * p, .93f + .07f * p, 0);
        }
    }

    static Pose pageIn(int theme, float progress, int direction, float width, float height) {
        return pageIn(theme, progress, direction, width, height, new Pose());
    }

    static Pose pageIn(int theme, float progress, int direction, float width, float height,
                       Pose out) {
        float p = clamp(progress), q = 1f - p;
        float s = (float) Math.sin(Math.PI * p);
        switch (theme) {
            case ThemePalette.PORCELAIN:
                return out.set(smooth(p, .08f, .93f), 0, direction * .045f * height * q,
                        1, .985f + .015f * p, 0);
            case ThemePalette.ULTRAVIOLET:
                return out.set(smooth(p, 0, .62f), direction * width * (.11f * q + .018f * s),
                        0, .965f + .035f * p, 1, -direction * 2.1f * q);
            case ThemePalette.EMBER:
                return out.set(smooth(p, .04f, .9f), direction * .018f * width * q,
                        direction * .022f * height * q, .99f + .01f * p,
                        .975f + .025f * p, direction * 1.6f * s);
            case ThemePalette.CURRENT:
            default:
                return out.set(smooth(p, .04f, .88f), direction * .045f * width * q, 0,
                        .975f + .025f * p, .975f + .025f * p, 0);
        }
    }

    static Pose pageOut(int theme, float progress, int direction, float width, float height) {
        return pageOut(theme, progress, direction, width, height, new Pose());
    }

    static Pose pageOut(int theme, float progress, int direction, float width, float height,
                        Pose out) {
        return pageIn(theme, 1f - clamp(progress), -direction, width, height, out);
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
