package com.heartsoul.recomp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * On-screen GBA buttons drawn over the game, for playing without a gamepad.
 * Multi-touch: the held buttons are recomputed from every finger on each
 * event, so a thumb can slide across the d-pad. The eye button hides or
 * shows the controls.
 */
final class TouchControlsView extends View {
    // GBA key bits, as in DualScreenBridge.nativeInjectKeys.
    private static final int A = 1, B = 2, SELECT = 4, START = 8;
    private static final int RIGHT = 16, LEFT = 32, UP = 64, DOWN = 128, R = 256, L = 512;

    private static final class Button {
        final String label;
        final int key;
        final RectF area = new RectF();

        Button(String label, int key) {
            this.label = label;
            this.key = key;
        }
    }

    private final Button a = new Button("A", A), b = new Button("B", B);
    private final Button l = new Button("L", L), r = new Button("R", R);
    private final Button start = new Button("START", START), select = new Button("SELECT", SELECT);
    private final List<Button> buttons = new ArrayList<>();
    private final RectF pad = new RectF();
    private final RectF toggle = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean shown = true;
    private int held;

    TouchControlsView(Context context) {
        super(context);
        for (Button button : new Button[] { a, b, l, r, start, select }) {
            buttons.add(button);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float u = h / 10f; // one unit: a tenth of the screen height
        pad.set(0.5f * u, h - 4.5f * u, 4.5f * u, h - 0.5f * u);
        a.area.set(w - 2.2f * u, h - 3.6f * u, w - 0.5f * u, h - 1.9f * u);
        b.area.set(w - 4.1f * u, h - 2.4f * u, w - 2.4f * u, h - 0.7f * u);
        l.area.set(0.5f * u, 2f * u, 2.9f * u, 3.2f * u);
        r.area.set(w - 2.9f * u, 2f * u, w - 0.5f * u, 3.2f * u);
        select.area.set(w / 2f - 2.3f * u, h - 1f * u, w / 2f - 0.2f * u, h - 0.15f * u);
        start.area.set(w / 2f + 0.2f * u, h - 1f * u, w / 2f + 2.3f * u, h - 0.15f * u);
        toggle.set(w / 2f - 0.6f * u, 0.15f * u, w / 2f + 0.6f * u, 1.05f * u);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        drawBox(canvas, toggle, shown ? "HIDE" : "PAD", false);
        if (!shown) {
            return;
        }
        float third = pad.width() / 3f;
        RectF cell = new RectF();
        int[] keys = { UP, LEFT, RIGHT, DOWN };
        String[] arrows = { "▲", "◀", "▶", "▼" };
        int[][] at = { { 1, 0 }, { 0, 1 }, { 2, 1 }, { 1, 2 } };
        for (int i = 0; i < keys.length; i++) {
            float x = pad.left + at[i][0] * third;
            float y = pad.top + at[i][1] * third;
            cell.set(x, y, x + third, y + third);
            drawBox(canvas, cell, arrows[i], (held & keys[i]) != 0);
        }
        for (Button button : buttons) {
            drawBox(canvas, button.area, button.label, (held & button.key) != 0);
        }
    }

    private void drawBox(Canvas canvas, RectF area, String label, boolean down) {
        float corner = area.height() / 4f;
        paint.setColor(down ? 0xB0FFFFFF : 0x50000000);
        canvas.drawRoundRect(area, corner, corner, paint);
        paint.setColor(down ? 0xFF000000 : 0xC0FFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(area.height() * (label.length() > 1 ? 0.45f : 0.55f));
        canvas.drawText(label, area.centerX(),
                area.centerY() - (paint.ascent() + paint.descent()) / 2f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)
                && toggle.contains(event.getX(event.getActionIndex()), event.getY(event.getActionIndex()))) {
            shown = !shown;
            release();
            return true;
        }
        int keys = 0;
        if (shown && action != MotionEvent.ACTION_CANCEL && action != MotionEvent.ACTION_UP) {
            for (int i = 0; i < event.getPointerCount(); i++) {
                if (action == MotionEvent.ACTION_POINTER_UP && i == event.getActionIndex()) {
                    continue;
                }
                keys |= keysAt(event.getX(i), event.getY(i));
            }
        }
        setHeld(keys);
        // Always taken: otherwise a gesture starting between buttons would
        // never deliver the second finger.
        return true;
    }

    private int keysAt(float x, float y) {
        if (pad.contains(x, y)) {
            // Outer thirds press a direction; corners give a diagonal.
            float third = pad.width() / 3f;
            int keys = 0;
            if (x < pad.left + third) keys |= LEFT;
            if (x > pad.right - third) keys |= RIGHT;
            if (y < pad.top + third) keys |= UP;
            if (y > pad.bottom - third) keys |= DOWN;
            return keys;
        }
        for (Button button : buttons) {
            if (button.area.contains(x, y)) {
                return button.key;
            }
        }
        return 0;
    }

    /** Lets go of everything, for when the game loses the screen. */
    void release() {
        setHeld(0);
        invalidate();
    }

    private void setHeld(int keys) {
        if (keys == held) {
            return;
        }
        held = keys;
        try {
            DualScreenBridge.nativeSetTouchKeys(keys);
        } catch (UnsatisfiedLinkError e) {
            // The native library did not load. SDL reports that itself.
        }
        invalidate();
    }
}
