// SPDX-License-Identifier: GPL-3.0-or-later
package dev.idroid.panel;

import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * An iPhone Duo's panel and orientation chosen by hand (DuoPanelChoice): Auto, Outer or Inner,
 * and Auto-rotate, Portrait or Landscape, for a window whose screen says nothing of a hinge or
 * of which way up it is held, such as a desktop window (Samsung DeX, Android's desktop
 * windowing) or split screen. Only made for the Duo (MainActivity). Both are kept apart for the
 * phone's own screen and for other displays (DuoDisplay), each taken up again on moving there.
 *
 * The choices are shown in a desktop window's caption bar where Android lets an app draw there
 * (Android 15's transparent caption, its system buttons' rectangles left free), and otherwise in
 * a strip of its own above the panel; on a full screen they are not shown, and the quick actions
 * and Ctrl+Alt+D (panel) or Ctrl+Alt+R (orientation) choose instead. A change of panel plays the
 * Duo's fold transition by telling iOS the hinge moving from one end to the other (sweep), as
 * DuoHinge does with a real hinge.
 */
final class DuoControls {
    /** How the panel is told: the hinge angle, and whether iOS is to end on the inner panel. */
    interface Hinge { void tell(float degrees, boolean inner); }

    private static final int STEPS = 24, STEP_MS = 16;  // a sweep: about 0.4 s, at the Duo's own pace
    private static final int STRIP_DP = 36;

    private final MainActivity activity;
    private final View content;
    private final Hinge hinge;
    private final Runnable changed;
    private final Ui ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final FrameLayout bar;
    private LinearLayout choices;
    private final TextView[] buttons = new TextView[3];
    private final android.widget.ImageView[] turnButtons = new android.widget.ImageView[3];
    private static final int[] TURN_LABELS = {R.string.duo_orientation_auto,
            R.string.duo_orientation_portrait, R.string.duo_orientation_landscape};
    private boolean turnKeyDown;   // Ctrl+Alt+R's down was taken, so its up is too
    private boolean desktop;       // the window is on a display not the phone's own (DuoDisplay)
    private boolean keyDown;       // Ctrl+Alt+D's down was taken, so its up is too
    private float[] sweep;         // the angles still to tell; null when none is under way
    private int sweepAt;
    private float sweepFrom;
    private boolean sweepInner;

    /**
     * `content` is the view the panel is in, moved down below the bar while it shows; `root` the
     * window's content frame holding it. `changed` runs on the main thread when the panel iOS
     * shows has changed: as a sweep passes SpringBoard's swap, and again when it ends.
     */
    DuoControls(MainActivity activity, FrameLayout root, View content, Hinge hinge, Runnable changed) {
        this.activity = activity;
        this.content = content;
        this.hinge = hinge;
        this.changed = changed;
        ui = new Ui(activity);
        bar = new FrameLayout(activity);
        bar.setVisibility(View.GONE);
        bar.setBackgroundColor(0xff000000);
        buildChoices();
        bar.setOnApplyWindowInsetsListener((v, insets) -> {
            place(insets);
            return insets;
        });
        root.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.TOP));
        showChoice();
    }

    /**
     * The window has its content (after setContentView): the caption is asked for from the start,
     * as a desktop window (Samsung DeX) lays the app out below its caption, and reports none,
     * until the app says it draws there.
     */
    void attached() {
        drawCaption();
        desktop = DuoDisplay.onDesktop(activity);
        showChoice();
    }

    /**
     * The window may be on another display (a configuration change). Between the phone's own
     * screen and a desktop one (Samsung DeX), the choices kept for that one are taken up.
     */
    void displayChanged() {
        boolean now = DuoDisplay.onDesktop(activity);
        if (now == desktop) return;
        desktop = now;
        // A sweep under way was toward the other display's choice: the hinge is told this one's.
        main.removeCallbacks(step);
        sweep = null;
        showChoice();
        changed.run();
    }

    /**
     * The two groups, sized for the display's density as it is now: built again when it changes,
     * as moving between the phone's screen and a desktop monitor does without a new activity.
     */
    private void buildChoices() {
        // Both groups in one row, which is what the caption's room is measured by and what is
        // claimed from its drag.
        if (choices != null) bar.removeView(choices);
        choices = new LinearLayout(activity);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout screens = group(R.string.duo_panel_title);
        int[] labels = {R.string.duo_panel_auto, R.string.duo_panel_outer, R.string.duo_panel_inner};
        for (int i = 0; i < buttons.length; i++) {
            final int choice = i;
            TextView b = new TextView(activity);
            b.setText(labels[i]);
            b.setTextSize(13);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            // A TextView clips its text to its own width, and a round last letter (Auto's "o")
            // reaches a pixel past the font's advance: a little room keeps it whole.
            b.setMinWidth((int) Math.ceil(b.getPaint().measureText(b.getText().toString()))
                    + ui.dp(12 + 12 + 2));
            b.setContentDescription(activity.getString(R.string.duo_panel_now, activity.getString(labels[i])));
            b.setOnClickListener(v -> choose(choice, false));
            screens.addView(b, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
            buttons[i] = b;
        }
        choices.addView(screens, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Which way up: icons, the words in their tooltips, as the caption's own buttons have.
        LinearLayout turns = group(R.string.duo_orientation_title);
        int[] icons = {R.drawable.nav_rotate_auto, R.drawable.nav_portrait, R.drawable.nav_landscape};
        for (int i = 0; i < turnButtons.length; i++) {
            final int orientation = i;
            android.widget.ImageView b = new android.widget.ImageView(activity);
            b.setImageResource(icons[i]);
            b.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            b.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
            String name = activity.getString(TURN_LABELS[i]);
            b.setContentDescription(activity.getString(R.string.duo_orientation_now, name));
            b.setTooltipText(name);
            b.setOnClickListener(v -> orient(orientation, false));
            turns.addView(b, new LinearLayout.LayoutParams(ui.dp(36), ViewGroup.LayoutParams.MATCH_PARENT));
            turnButtons[i] = b;
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        tl.setMarginStart(ui.dp(8));
        choices.addView(turns, tl);
        // In the caption every press drags the window, unless the app claims the spot: desktop
        // windowing gives the app what falls in its system-gesture exclusion rects.
        if (Build.VERSION.SDK_INT >= 29)
            choices.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    v.setSystemGestureExclusionRects(java.util.Collections.singletonList(new Rect(0, 0, r - l, b - t))));
        bar.addView(choices, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(28), Gravity.CENTER));
    }

    /** The window's density changed (it moved display): the controls are sized afresh. */
    void densityChanged() {
        buildChoices();
        showChoice();
        bar.requestApplyInsets();
    }

    /** A rounded track holding one group of choices, named for a screen reader. */
    private LinearLayout group(int name) {
        LinearLayout g = new LinearLayout(activity);
        g.setOrientation(LinearLayout.HORIZONTAL);
        g.setContentDescription(activity.getString(name));
        GradientDrawable track = new GradientDrawable();
        track.setColor(activity.getColor(R.color.quick_tile_top));
        track.setCornerRadius(ui.dp(14));
        g.setBackground(track);
        g.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        return g;
    }

    /** Auto-rotate, Portrait, Landscape and round again, saying which: the keyboard. */
    void nextOrientation() {
        orient(DuoPanelChoice.nextOrientation(DuoDisplay.orientation(activity)), true);
    }

    private void orient(int orientation, boolean say) {
        DuoDisplay.setOrientation(activity, orientation);
        showChoice();
        if (say) Toast.makeText(activity, activity.getString(R.string.duo_orientation_now,
                activity.getString(TURN_LABELS[orientation])), Toast.LENGTH_SHORT).show();
        changed.run();  // the picture turns, and iOS is told the device's turn anew
    }

    /** Whether a sweep is telling the hinge: DuoHinge's angle waits until it ends. */
    boolean sweeping() {
        return sweep != null;
    }

    /** The window may have become or stopped being a desktop or split-screen one. */
    void windowChanged() {
        bar.requestApplyInsets();
    }

    /** Auto, Outer, Inner and round again, saying which: quick actions and the keyboard. */
    void next() {
        choose(DuoPanelChoice.next(DuoDisplay.choice(activity)), true);
    }

    /** Ctrl+Alt+D steps the panel, Ctrl+Alt+R the orientation, before the key reaches iOS. */
    boolean key(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_R) {
            if (e.getAction() == KeyEvent.ACTION_UP && turnKeyDown) {
                turnKeyDown = false;
                return true;
            }
            if (e.getAction() != KeyEvent.ACTION_DOWN || !e.isCtrlPressed() || !e.isAltPressed()
                    || e.isMetaPressed() || e.isShiftPressed()) return false;
            turnKeyDown = true;
            if (e.getRepeatCount() == 0) nextOrientation();
            return true;
        }
        if (e.getKeyCode() != KeyEvent.KEYCODE_D) return false;
        if (e.getAction() == KeyEvent.ACTION_UP && keyDown) {
            keyDown = false;
            return true;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN || !e.isCtrlPressed() || !e.isAltPressed()
                || e.isMetaPressed() || e.isShiftPressed()) return false;
        keyDown = true;
        if (e.getRepeatCount() == 0) next();
        return true;
    }

    void stop() {
        main.removeCallbacks(step);
        if (sweep != null) {
            sweep = null;
            changed.run();
        }
    }

    private void choose(int choice, boolean say) {
        boolean wasInner = DuoDisplay.showsInner(activity);
        DuoDisplay.setChoice(activity, choice);
        boolean inner = DuoDisplay.showsInner(activity);
        showChoice();
        if (say) {
            int[] labels = {R.string.duo_panel_auto, R.string.duo_panel_outer, R.string.duo_panel_inner};
            Toast.makeText(activity, activity.getString(R.string.duo_panel_now,
                    activity.getString(labels[choice])), Toast.LENGTH_SHORT).show();
        }
        if (inner == wasInner && sweep == null) return;
        // From where the hinge was last told (mid-sweep: where that one had got to) to the other end.
        float from = sweep != null && sweepAt > 0 ? sweep[sweepAt - 1]
                : wasInner ? DuoPanelChoice.FLAT : DuoPanelChoice.SHUT;
        main.removeCallbacks(step);
        sweep = DuoPanelChoice.sweep(from, inner ? DuoPanelChoice.FLAT : DuoPanelChoice.SHUT, STEPS);
        sweepAt = 0;
        sweepFrom = from;
        sweepInner = inner;
        main.post(step);
    }

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            float[] s = sweep;
            if (s == null) return;
            float before = sweepAt > 0 ? s[sweepAt - 1] : sweepFrom;
            float d = s[sweepAt++];
            hinge.tell(d, sweepInner);
            // SpringBoard moves the picture to the other panel at 85 degrees (DuoHinge.SWAP).
            if ((before < 85f) != (d < 85f)) changed.run();
            if (sweepAt < s.length) {
                main.postDelayed(this, STEP_MS);
            } else {
                sweep = null;
                changed.run();
            }
        }
    };

    private void showChoice() {
        int choice = DuoDisplay.choice(activity);
        for (int i = 0; i < buttons.length; i++) {
            boolean on = i == choice;
            buttons[i].setSelected(on);
            buttons[i].setTextColor(on ? 0xff000000 : ui.textPrimary);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(on ? activity.getColor(R.color.accent) : 0);
            pill.setCornerRadius(ui.dp(12));
            buttons[i].setBackground(pill);
        }
        int orientation = DuoDisplay.orientation(activity);
        for (int i = 0; i < turnButtons.length; i++) {
            boolean on = i == orientation;
            turnButtons[i].setSelected(on);
            turnButtons[i].setColorFilter(on ? 0xff000000 : ui.textPrimary);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(on ? activity.getColor(R.color.accent) : 0);
            pill.setCornerRadius(ui.dp(12));
            turnButtons[i].setBackground(pill);
        }
    }

    /**
     * Shown in a desktop or split-screen window only. In the caption bar where Android 15 or later
     * gives one (desktop windowing; Samsung DeX from One UI 9) and there is room beside its
     * buttons, else as a strip; the panel's view is moved down by the room either takes, so no
     * part of iOS is under it.
     */
    private void place(WindowInsets insets) {
        boolean windowed = activity.isInMultiWindowMode();
        int caption = Build.VERSION.SDK_INT >= 30 ? insets.getInsets(WindowInsets.Type.captionBar()).top : 0;
        boolean show = windowed || caption > 0;
        int leading = -1;  // where the caption's leading buttons end; -1: not in the caption
        if (show && caption > 0 && Build.VERSION.SDK_INT >= 35) leading = captionRoom(insets);
        boolean inCaption = leading >= 0;
        // Without room in the caption, the strip goes below it: the caption, drawn through, is
        // over the strip's black, as over the panel's.
        int strip = ui.dp(STRIP_DP);
        int height = !show ? 0 : inCaption ? caption : caption + strip;
        bar.setPadding(inCaption ? leading + ui.dp(LEADING_GAP_DP) : 0, 0, 0,
                inCaption ? 0 : (strip - ui.dp(28)) / 2);
        FrameLayout.LayoutParams cp = (FrameLayout.LayoutParams) choices.getLayoutParams();
        int gravity = inCaption ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
        if (cp.gravity != gravity) {
            cp.gravity = gravity;
            choices.setLayoutParams(cp);
        }
        bar.setBackgroundColor(inCaption ? 0 : 0xff000000);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
        if (lp.height != height) {
            lp.height = height;
            bar.setLayoutParams(lp);
        }
        bar.setVisibility(show ? View.VISIBLE : View.GONE);
        ViewGroup.MarginLayoutParams c = (ViewGroup.MarginLayoutParams) content.getLayoutParams();
        if (c.topMargin != height) {
            c.topMargin = height;
            content.setLayoutParams(c);
        }
    }

    /** Between the caption's own button clusters, before our first control. */
    private static final int LEADING_GAP_DP = 8;
    /** Caption left free beside the choice, for dragging the window by it. */
    private static final int DRAG_ROOM_DP = 48;

    /**
     * Where the caption's leading buttons (DeX: the app's icon and its menu chevron) end, where
     * the choice fits between them and the trailing ones (minimise to close) with room left to
     * drag the window; -1 where it does not. The clusters are told by the edge they hug, not the
     * half they start in: in a narrow window the trailing one starts left of the middle.
     */
    @android.annotation.TargetApi(35)
    private int captionRoom(WindowInsets insets) {
        // The window's own width, as the caption's rects are given in: on a resize the insets come
        // before the views are laid out at the new size, so the root view's is still the old one's.
        int width = activity.getWindowManager().getCurrentWindowMetrics().getBounds().width();
        if (width <= 0) return -1;
        int leading = 0, trailing = width;
        for (Rect r : insets.getBoundingRects(WindowInsets.Type.captionBar())) {
            if (r.left <= 0) leading = Math.max(leading, r.right);
            if (r.right >= width) trailing = Math.min(trailing, r.left);
        }
        choices.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int need = ui.dp(LEADING_GAP_DP) + choices.getMeasuredWidth() + ui.dp(DRAG_ROOM_DP);
        return trailing - leading >= need ? leading : -1;
    }

    /**
     * Android 15's transparent caption: the system leaves the bar's background to the app and
     * still draws its own buttons over it, and the empty stretch still drags the window.
     */
    private void drawCaption() {
        if (Build.VERSION.SDK_INT < 35) return;
        WindowInsetsController c = activity.getWindow().getInsetsController();
        if (c == null) return;
        int flag = WindowInsetsController.APPEARANCE_TRANSPARENT_CAPTION_BAR_BACKGROUND;
        c.setSystemBarsAppearance(flag, flag);
    }
}
