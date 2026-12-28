// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

/** DesktopShape.shaped: a desktop window opened again in the device's shape. */
public final class DesktopShapeTest {
    private static final float IPHONE = 1170f / 2532f, WIDE = 16f / 9f;
    private static final int[] MONITOR = {0, 0, 2560, 1440};

    public static void main(String[] args) {
        // DeX's landscape window round an iPhone: as tall, iPhone-wide, about the same middle.
        int[] r = DesktopShape.shaped(new int[] {388, 199, 1772, 1134}, 40, IPHONE, MONITOR);
        if (r == null) throw new AssertionError("landscape window not shaped");
        float aspect = (float) (r[2] - r[0]) / (r[3] - r[1] - 40);
        if (Math.abs(aspect - IPHONE) > 0.01f) throw new AssertionError("aspect " + aspect);
        if (r[3] - r[1] != 935) throw new AssertionError("height " + (r[3] - r[1]));
        if (Math.abs((r[0] + r[2]) / 2 - 1080) > 1) throw new AssertionError("middle " + (r[0] + r[2]) / 2);
        // Near the shape already: left as it is.
        if (DesktopShape.shaped(new int[] {0, 0, 420, 940}, 40, IPHONE, MONITOR) != null)
            throw new AssertionError("near shape reshaped");
        // A tall window taller than the monitor allows: at most 85% of its height.
        r = DesktopShape.shaped(new int[] {0, 0, 2560, 1440}, 40, IPHONE, MONITOR);
        if (r[3] - r[1] != 1224) throw new AssertionError("max height " + (r[3] - r[1]));
        // Kept on the monitor: a window at its right edge moves in.
        r = DesktopShape.shaped(new int[] {2000, 100, 2560, 300}, 0, WIDE, MONITOR);
        if (r[2] > 2560 || r[0] < 0) throw new AssertionError("off monitor " + r[0] + ".." + r[2]);
        // A wide device on a narrow monitor: at most 85% of its width.
        r = DesktopShape.shaped(new int[] {0, 0, 300, 1000}, 0, WIDE, new int[] {0, 0, 1000, 1000});
        if (r[2] - r[0] != 850 || r[3] - r[1] != 478) throw new AssertionError("narrow monitor " + (r[2] - r[0]) + "x" + (r[3] - r[1]));
        // A first iPhone window, at least as wide as the caption's controls need, taller to keep
        // the shape as far as the monitor allows.
        r = DesktopShape.shaped(new int[] {388, 199, 1772, 1134}, 40, IPHONE, MONITOR, 600);
        if (r[2] - r[0] != 600 || r[3] - r[1] != 1224) throw new AssertionError("caption width " + (r[2] - r[0]) + "x" + (r[3] - r[1]));
        r = DesktopShape.shaped(new int[] {388, 199, 1772, 1134}, 40, IPHONE, MONITOR, 300);
        if (r[2] - r[0] != 414) throw new AssertionError("narrower minimum widened " + (r[2] - r[0]));
        // Near the shape but too narrow for the caption's controls: widened.
        r = DesktopShape.shaped(new int[] {0, 0, 420, 940}, 40, IPHONE, MONITOR, 600);
        if (r == null || r[2] - r[0] != 600) throw new AssertionError("narrow near shape kept");
        // Left as it opened: kept, whatever window opened since. A switch opens the next system's
        // window (here a Mac's, 1902x1110) before this iPhone one stops, after the iPhone was
        // turned to Landscape without a resize: each window compares with its own opening size.
        int[][] iphoneShapes = {{530, 1110}, {1224, 592}};
        int[] monitor = {2560, 1440};
        int[] iphoneOpened = {1224, 592}, macOpened = {1902, 1110};
        if (DesktopShape.left(iphoneOpened, 1224, 592, iphoneShapes, monitor) != DesktopShape.KEEP)
            throw new AssertionError("unchanged window after a switch not kept");
        if (DesktopShape.left(macOpened, 1224, 592, iphoneShapes, monitor) == DesktopShape.SAVE)
            throw new AssertionError("another window's opening size taken for this one's");
        // Not known how it opened: a given shape is forgotten, any other size is the person's.
        if (DesktopShape.left(null, 530, 1110, iphoneShapes, monitor) != DesktopShape.FORGET)
            throw new AssertionError("given shape kept as chosen");
        if (DesktopShape.left(iphoneOpened, 600, 1200, iphoneShapes, monitor) != DesktopShape.SAVE)
            throw new AssertionError("resized window not saved");
        // Left in full screen (a resize from any size to the display's): not a size for the
        // window, so the one noted stays, the person's or none.
        if (DesktopShape.left(iphoneOpened, 2560, 1440, iphoneShapes, monitor) != DesktopShape.KEEP)
            throw new AssertionError("full screen saved as the window's size");
        if (DesktopShape.left(null, 2560, 1440, iphoneShapes, null) != DesktopShape.SAVE)
            throw new AssertionError("display not known: a size like any other");
        // Resized, stopped (saved), then resized back to the opening size and left: that size is
        // the person's now, not the system's, so the older resize does not stay.
        int[] systemA = {1224, 592};
        int what = DesktopShape.left(systemA, 600, 1200, iphoneShapes, monitor);
        int[] after = DesktopShape.openedAfter(what, systemA);
        if (what != DesktopShape.SAVE || after != null) throw new AssertionError("opening size kept after a save");
        if (DesktopShape.left(after, 1224, 592, iphoneShapes, monitor) != DesktopShape.FORGET)
            throw new AssertionError("back to the opening size (a given shape) not forgotten");
        if (DesktopShape.left(DesktopShape.openedAfter(DesktopShape.SAVE, new int[] {1000, 700}), 1000, 700,
                iphoneShapes, monitor) != DesktopShape.SAVE)
            throw new AssertionError("back to the system's opening size not saved");
        if (DesktopShape.openedAfter(DesktopShape.KEEP, systemA) != systemA)
            throw new AssertionError("opening size dropped without a save");
        // A window moved onto the monitor compares with the size it arrived at: left unresized,
        // nothing is saved.
        if (DesktopShape.left(new int[] {1400, 900}, 1400, 900, iphoneShapes, monitor) != DesktopShape.KEEP)
            throw new AssertionError("arrival size saved as the person's");
        // Its opening size by display: kept on the same one (also after a save dropped it), the
        // size it arrives at on another (moved, or a saved task recreated there), none off one.
        int[] kept = {1224, 592}, arrived = {1400, 900};
        if (DesktopShape.openedOn(3, 3, kept, arrived) != kept) throw new AssertionError("same display");
        if (DesktopShape.openedOn(3, 3, null, arrived) != null) throw new AssertionError("dropped baseline retaken");
        if (DesktopShape.openedOn(4, 3, kept, arrived) != arrived) throw new AssertionError("restored on another display");
        if (DesktopShape.openedOn(5, -1, null, arrived) != arrived) throw new AssertionError("restored from the phone");
        if (DesktopShape.openedOn(-1, 3, kept, null) != null) throw new AssertionError("off the desktop");
        // A Mac's shape is its panel's: an ultrawide monitor's, not 16:9.
        float ultra = DesktopShape.aspect("3440x1440@110", WIDE);
        if (Math.abs(ultra - 3440f / 1440f) > 0.001f) throw new AssertionError("panel aspect " + ultra);
        if (DesktopShape.aspect(null, WIDE) != WIDE || DesktopShape.aspect("", WIDE) != WIDE
                || DesktopShape.aspect("x@", WIDE) != WIDE || DesktopShape.aspect("0x1440@1", WIDE) != WIDE)
            throw new AssertionError("panel aspect without a spec");
        if (DesktopShape.aspect("1920x1080", 1f) != 1920f / 1080f) throw new AssertionError("spec without ppi");
        int[] ultraMonitor = {0, 0, 3440, 1440};
        if (DesktopShape.shaped(new int[] {0, 0, 2800, 1212}, 40, ultra, ultraMonitor) != null)
            throw new AssertionError("ultrawide Mac window reshaped to 16:9");
        // A turn: the picture's width and height swapped below the caption, same top left, and
        // snapped to the device's shape held the new way (here the window's own: 414x895).
        int[] screen = {0, 0, 2560, 1440};
        float upright = 414f / 895;
        int[] t = DesktopShape.turned(new int[] {764, 139, 1178, 1074}, 40, 1 / upright, screen);
        if (t[0] != 764 || t[1] != 139 || t[2] - t[0] != 895 || t[3] - t[1] != 454)
            throw new AssertionError("turned " + java.util.Arrays.toString(t));
        int[] back = DesktopShape.turned(t, 40, upright, screen);
        if (back[2] - back[0] != 414 || back[3] - back[1] != 935) throw new AssertionError("turned back " + java.util.Arrays.toString(back));
        // A picture not of the device's shape (800x800) turned: the device's, its longer side kept.
        t = DesktopShape.turned(new int[] {100, 100, 900, 940}, 40, 1 / upright, screen);
        if (t[2] - t[0] != 800 || t[3] - t[1] != 40 + Math.round(800 * upright))
            throw new AssertionError("snapped " + java.util.Arrays.toString(t));
        // No shape known: just swapped.
        t = DesktopShape.turned(new int[] {100, 100, 900, 540}, 40, 0, screen);
        if (t[2] - t[0] != 400 || t[3] - t[1] != 840) throw new AssertionError("swapped " + java.util.Arrays.toString(t));
        // Too tall turned (a wide window's 2400x660 picture): smaller in the device's shape, at
        // most 85% of the monitor's height, and moved up onto it.
        t = DesktopShape.turned(new int[] {100, 700, 2500, 1400}, 40, upright, screen);
        int tw = t[2] - t[0], th = t[3] - t[1] - 40;
        if (t[3] - t[1] > Math.round(1440 * 0.85f) || Math.abs((float) tw / th - upright) > 0.01f || t[3] > 1440 || t[0] != 100)
            throw new AssertionError("too tall turned " + java.util.Arrays.toString(t));
        // Too wide turned on a portrait monitor: narrower in the device's shape, kept on it.
        t = DesktopShape.turned(new int[] {600, 100, 1000, 1900}, 40, 1 / upright, new int[] {0, 0, 1080, 1920});
        tw = t[2] - t[0]; th = t[3] - t[1] - 40;
        if (tw > Math.round(1080 * 0.85f) || t[2] > 1080 || Math.abs((float) tw / th - 1 / upright) > 0.02f)
            throw new AssertionError("too wide turned " + java.util.Arrays.toString(t));
        // Which way up: as chosen, Portrait until then; kept by name.
        if (DesktopShape.turns(DesktopShape.PORTRAIT) != 0) throw new AssertionError("portrait");
        if (DesktopShape.turns(DesktopShape.LANDSCAPE) != 1) throw new AssertionError("landscape");
        if (DesktopShape.next(DesktopShape.LANDSCAPE) != DesktopShape.PORTRAIT) throw new AssertionError("next");
        for (int o = 0; o < 2; o++)
            if (DesktopShape.parse(DesktopShape.key(o)) != o) throw new AssertionError("round trip " + o);
        if (DesktopShape.parse(null) != DesktopShape.PORTRAIT) throw new AssertionError("unset");
        if (DesktopShape.parse("auto") != DesktopShape.PORTRAIT) throw new AssertionError("old auto");
        // A landscape window is the upright shape turned.
        if (Math.abs(DesktopShape.aspect(IPHONE, DesktopShape.LANDSCAPE) - 1 / IPHONE) > 1e-4f) throw new AssertionError("turned");
        if (DesktopShape.aspect(IPHONE, DesktopShape.PORTRAIT) != IPHONE) throw new AssertionError("upright");
        // Nothing to go by.
        if (DesktopShape.shaped(new int[] {0, 0, 0, 0}, 0, IPHONE, MONITOR) != null) throw new AssertionError("empty");
    }
}
