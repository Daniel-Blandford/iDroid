// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

public final class DuoPanelChoiceTest {
    public static void main(String[] args) {
        // Auto follows the screen in use; a held choice does not.
        if (DuoPanelChoice.showsInner(DuoPanelChoice.AUTO, false)) throw new AssertionError("auto, folded");
        if (!DuoPanelChoice.showsInner(DuoPanelChoice.AUTO, true)) throw new AssertionError("auto, unfolded");
        if (DuoPanelChoice.showsInner(DuoPanelChoice.OUTER, true)) throw new AssertionError("outer, unfolded");
        if (!DuoPanelChoice.showsInner(DuoPanelChoice.INNER, false)) throw new AssertionError("inner, folded");

        // One key steps Auto, Outer, Inner and back; an unknown value starts again at Auto.
        if (DuoPanelChoice.next(DuoPanelChoice.AUTO) != DuoPanelChoice.OUTER) throw new AssertionError("auto next");
        if (DuoPanelChoice.next(DuoPanelChoice.OUTER) != DuoPanelChoice.INNER) throw new AssertionError("outer next");
        if (DuoPanelChoice.next(DuoPanelChoice.INNER) != DuoPanelChoice.AUTO) throw new AssertionError("inner next");
        if (DuoPanelChoice.next(7) != DuoPanelChoice.OUTER) throw new AssertionError("unknown next");

        // Kept by name, and anything else read as Auto.
        for (int c = 0; c < 3; c++)
            if (DuoPanelChoice.parse(DuoPanelChoice.key(c)) != c) throw new AssertionError("round trip " + c);
        if (DuoPanelChoice.parse(null) != DuoPanelChoice.AUTO) throw new AssertionError("missing");
        if (DuoPanelChoice.parse("Inner") != DuoPanelChoice.AUTO) throw new AssertionError("words, not keys");
        if (!"auto".equals(DuoPanelChoice.key(-1))) throw new AssertionError("negative key");

        // A sweep ends where it is going, passes SpringBoard's swap at 85, and moves one way.
        float[] open = DuoPanelChoice.sweep(DuoPanelChoice.SHUT, DuoPanelChoice.FLAT, 30);
        if (open.length != 30 || open[29] != 180f) throw new AssertionError("open end");
        boolean below = false, above = false;
        for (int i = 0; i < open.length; i++) {
            if (open[i] < 85f) below = true;
            if (open[i] > 85f) above = true;
            if (i > 0 && open[i] < open[i - 1]) throw new AssertionError("open goes back at " + i);
        }
        if (!below || !above) throw new AssertionError("open misses the swap");
        float[] shut = DuoPanelChoice.sweep(DuoPanelChoice.FLAT, DuoPanelChoice.SHUT, 30);
        if (shut[29] != 0f || shut[0] >= 180f) throw new AssertionError("shut");
        // Orientation: Auto leaves the window's turns; Portrait and Landscape hold one; kept by name.
        if (DuoPanelChoice.heldTurns(DuoPanelChoice.ROTATE_AUTO) != -1) throw new AssertionError("auto turns");
        if (DuoPanelChoice.heldTurns(DuoPanelChoice.PORTRAIT) != 0) throw new AssertionError("portrait turns");
        if (DuoPanelChoice.heldTurns(DuoPanelChoice.LANDSCAPE) != 1) throw new AssertionError("landscape turns");
        if (DuoPanelChoice.nextOrientation(DuoPanelChoice.LANDSCAPE) != DuoPanelChoice.ROTATE_AUTO)
            throw new AssertionError("landscape next");
        if (DuoPanelChoice.nextOrientation(DuoPanelChoice.ROTATE_AUTO) != DuoPanelChoice.PORTRAIT)
            throw new AssertionError("auto next");
        for (int o = 0; o < 3; o++)
            if (DuoPanelChoice.parseOrientation(DuoPanelChoice.orientationKey(o)) != o)
                throw new AssertionError("orientation round trip " + o);
        if (DuoPanelChoice.parseOrientation("outer") != DuoPanelChoice.ROTATE_AUTO) throw new AssertionError("panel key");

        float[] one = DuoPanelChoice.sweep(0f, 180f, 0);
        if (one.length != 1 || one[0] != 180f) throw new AssertionError("no steps");
    }
}
