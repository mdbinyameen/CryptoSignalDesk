package app.signals.cryptodesk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import java.util.Collections;
import java.util.List;

/** Draws the latest closed candles and supports single-candle inspection. */
final class CandleChart extends View {
    interface Inspection { void onCandle(SignalMath.Bar candle); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Inspection inspection;
    private List<SignalMath.Bar> bars = Collections.emptyList();
    private int selected = -1;
    private boolean pinned;

    CandleChart(Context context, Inspection inspection) {
        super(context);
        this.inspection = inspection;
        setContentDescription("Four-hour candlestick chart. Tap to inspect a candle.");
        setFocusable(true);
        setClickable(true);
    }

    void update(List<SignalMath.Bar> source) {
        long previouslySelected = selected < 0 || !pinned ? -1 : bars.get(selected).time;
        bars = source.subList(Math.max(0, source.size() - 48), source.size());
        selected = -1;
        for (int i = 0; i < bars.size(); i++) {
            if (bars.get(i).time == previouslySelected) selected = i;
        }
        if (selected < 0) {
            pinned = false;
            if (!bars.isEmpty()) selected = bars.size() - 1;
        }
        inspection.onCandle(selected < 0 ? null : bars.get(selected));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) return;
        float density = getResources().getDisplayMetrics().density;
        float left = 8 * density, top = 16 * density, bottom = getHeight() - top;
        float right = getWidth() - 8 * density;
        float width = (right - left) / bars.size();
        if (width <= 0 || bottom <= top) return;
        double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
        for (SignalMath.Bar b : bars) {
            low = Math.min(low, b.low);
            high = Math.max(high, b.high);
        }
        double span = Math.max(high - low, high * .001);
        paint.setStrokeWidth(density);
        paint.setColor(getContext().getColor(SignalWidget.RULE));
        for (int i = 0; i <= 4; i++) {
            float y = top + (bottom - top) * i / 4;
            canvas.drawLine(left, y, right, y, paint);
        }
        for (int i = 0; i < bars.size(); i++) {
            SignalMath.Bar bar = bars.get(i);
            float x = left + width * (i + .5f);
            if (i == selected) {
                paint.setColor(getContext().getColor(SignalWidget.TEXT));
                canvas.drawLine(x, top - 4 * density, x, bottom + 4 * density, paint);
            }
            paint.setColor(getContext().getColor(bar.close >= bar.open ? SignalWidget.GREEN : SignalWidget.RED));
            canvas.drawLine(x, y(bar.high, low, span, top, bottom),
                x, y(bar.low, low, span, top, bottom), paint);
            float a = y(bar.open, low, span, top, bottom), b = y(bar.close, low, span, top, bottom);
            canvas.drawRect(x - width * .29f, Math.min(a, b),
                x + width * .29f, Math.max(Math.min(a, b) + density, Math.max(a, b)), paint);
        }
    }

    private static float y(double value, double low, double range, float top, float bottom) {
        return bottom - (float)((value - low) / range) * (bottom - top);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (bars.isEmpty()) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float margin = 8 * getResources().getDisplayMetrics().density;
            float ratio = (event.getX() - margin) / Math.max(1f, getWidth() - 2 * margin);
            selected = Math.min(bars.size() - 1, Math.max(0, (int)(ratio * bars.size())));
            pinned = true;
            inspection.onCandle(bars.get(selected));
            invalidate();
            performClick();
            return true;
        }
        return event.getActionMasked() == MotionEvent.ACTION_DOWN ||
               event.getActionMasked() == MotionEvent.ACTION_MOVE;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
