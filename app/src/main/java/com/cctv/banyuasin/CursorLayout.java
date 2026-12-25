package com.cctv.banyuasin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;
import android.widget.FrameLayout;

/**
 * Kursor virtual untuk remote TV: panah menggerakkan pointer, OK = klik,
 * pointer di tepi layar = scroll halaman. Kursor bisa dimatikan agar
 * panah kembali berfungsi normal (misal untuk navigasi fokus).
 */
public class CursorLayout extends FrameLayout {

    public interface Listener {
        void onLongPressOk();

        void onCursorShown();
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final float density;

    private float cx, cy;
    // kursor baru muncul setelah tombol panah remote ditekan, supaya di HP (layar sentuh) tidak mengganggu
    private boolean enabled = false;
    private boolean okDown = false;
    private boolean okLongFired = false;
    private WebView target;
    private Listener listener;

    public CursorLayout(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        fill.setColor(0xFFFFFFFF);
        fill.setStyle(Paint.Style.FILL);
        stroke.setColor(0xFF000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2 * density);
        float s = density;
        arrow.moveTo(0, 0);
        arrow.lineTo(0, 22 * s);
        arrow.lineTo(6 * s, 17 * s);
        arrow.lineTo(10 * s, 26 * s);
        arrow.lineTo(14 * s, 24 * s);
        arrow.lineTo(10 * s, 15 * s);
        arrow.lineTo(17 * s, 15 * s);
        arrow.close();
    }

    public void setTarget(WebView w) { target = w; }
    public void setListener(Listener l) { listener = l; }
    public boolean isCursorEnabled() { return enabled; }

    public void setCursorEnabled(boolean e) {
        enabled = e;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (cx == 0 && cy == 0) {
            cx = w / 2f;
            cy = h / 2f;
        }
        cx = Math.min(cx, w - 1);
        cy = Math.min(cy, h - 1);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (!enabled) return;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.drawPath(arrow, fill);
        canvas.drawPath(arrow, stroke);
        canvas.restore();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (!enabled) {
            boolean dpad = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                    || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                    || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
            if (!dpad) return super.dispatchKeyEvent(e);
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                enabled = true;
                if (listener != null) listener.onCursorShown();
                invalidate();
            }
            return true;
        }
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) move(code, e.getRepeatCount());
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                if (down) {
                    if (e.getRepeatCount() == 0) {
                        okDown = true;
                        okLongFired = false;
                    } else if (e.getRepeatCount() >= 8 && !okLongFired) {
                        okLongFired = true;
                        if (listener != null) listener.onLongPressOk();
                    }
                } else if (okDown) {
                    okDown = false;
                    if (!okLongFired) click();
                }
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    private void move(int code, int repeat) {
        float step = (8 + Math.min(repeat, 20) * 3f) * density;
        float dx = 0, dy = 0;
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) dx = -step;
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dx = step;
        if (code == KeyEvent.KEYCODE_DPAD_UP) dy = -step;
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) dy = step;

        float nx = cx + dx, ny = cy + dy;
        int w = getWidth(), h = getHeight();
        int sx = 0, sy = 0;
        if (nx < 0) { sx = (int) nx; nx = 0; }
        if (ny < 0) { sy = (int) ny; ny = 0; }
        if (nx > w - 1) { sx = (int) (nx - (w - 1)); nx = w - 1; }
        if (ny > h - 1) { sy = (int) (ny - (h - 1)); ny = h - 1; }
        cx = nx;
        cy = ny;
        if ((sx != 0 || sy != 0)) scrollTarget(sx * 3, sy * 3);
        sendHover();
        invalidate();
    }

    private void scrollTarget(int sx, int sy) {
        View v = findTouchTarget();
        if (v instanceof WebView) {
            WebView w = (WebView) v;
            // Scroll via JS agar juga bekerja pada halaman dengan elemen scroll sendiri.
            w.evaluateJavascript("(function(){var e=document.elementFromPoint(" + (int) (cx / density) + ","
                    + (int) (cy / density) + ");while(e&&e!==document.body){var s=getComputedStyle(e);"
                    + "if((s.overflowY=='auto'||s.overflowY=='scroll')&&e.scrollHeight>e.clientHeight){e.scrollBy("
                    + (int) (sx / density) + "," + (int) (sy / density) + ");return;}e=e.parentElement;}"
                    + "window.scrollBy(" + (int) (sx / density) + "," + (int) (sy / density) + ");})()", null);
        } else if (v != null) {
            v.scrollBy(sx, sy);
        }
    }

    private View overlay;

    /** Wadah video fullscreen HTML5; bila terisi, klik diarahkan ke sana. */
    public void setOverlay(View v) { overlay = v; }

    private View findTouchTarget() {
        if (overlay instanceof FrameLayout && overlay.getVisibility() == VISIBLE
                && ((FrameLayout) overlay).getChildCount() > 0) {
            return overlay;
        }
        return target;
    }

    private void sendHover() {
        View v = findTouchTarget();
        if (v == null) return;
        long t = SystemClock.uptimeMillis();
        MotionEvent me = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE, cx, cy, 0);
        me.setSource(android.view.InputDevice.SOURCE_MOUSE);
        v.dispatchGenericMotionEvent(me);
        me.recycle();
    }

    public void click() {
        View v = findTouchTarget();
        if (v == null) return;
        int[] loc = new int[2];
        int[] mine = new int[2];
        v.getLocationOnScreen(loc);
        getLocationOnScreen(mine);
        float x = cx - (loc[0] - mine[0]);
        float y = cy - (loc[1] - mine[1]);
        long t = SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        d.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        MotionEvent u = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0);
        u.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        v.dispatchTouchEvent(d);
        v.dispatchTouchEvent(u);
        d.recycle();
        u.recycle();
    }
}
