package app.signals.cryptodesk;

import java.util.ArrayList;
import java.util.List;

/** Technical read of closed candles: trend per timeframe, momentum, trend strength and price levels. */
final class Technical {
    static final long FOUR_HOURS = 14_400L;
    private static final int PIVOT = 5, LOOKBACK = 180;

    static final class Frame {
        String trend;
        /** Closed candles since the trend label last changed. */
        int age;
        double rsi, macd;
        boolean macdRising;
    }

    static final class Daily {
        double adx, volumeRatio, support = Double.NaN, resistance = Double.NaN;
    }

    /** Null when candles are missing, too few or not evenly spaced. */
    static Frame frame(List<SignalMath.Bar> bars, long step) {
        if (bars == null || bars.size() < 60) return null;
        for (int i = 1; i < bars.size(); i++) if (bars.get(i).time - bars.get(i - 1).time != step) return null;
        double[] c = Research.closes(bars);
        double e12 = c[0], e20 = c[0], e26 = c[0], e50 = c[0], signal = 0, before = 0;
        Frame f = new Frame();
        for (int i = 1; i < c.length; i++) {
            e12 = ema(e12, c[i], 12); e20 = ema(e20, c[i], 20); e26 = ema(e26, c[i], 26); e50 = ema(e50, c[i], 50);
            signal = ema(signal, e12 - e26, 9);
            before = f.macd;
            f.macd = e12 - e26 - signal;
            String now = c[i] > e20 && e20 > e50 ? "Up" : c[i] < e20 && e20 < e50 ? "Down" : "Mixed";
            f.age = now.equals(f.trend) ? f.age + 1 : 1;
            f.trend = now;
        }
        f.macdRising = f.macd > before;
        f.rsi = Research.rsi(c, 14);
        return f;
    }

    static boolean current(List<SignalMath.Bar> bars, long step, long nowMs) {
        return bars != null && !bars.isEmpty() && bars.get(bars.size() - 1).time == (nowMs / 1000 / step - 1) * step;
    }

    /** Complete Monday-to-Sunday UTC weeks from gap-free daily candles. */
    static List<SignalMath.Bar> weekly(List<SignalMath.Bar> days) {
        List<SignalMath.Bar> out = new ArrayList<>();
        int i = 0;
        while (i < days.size() && (days.get(i).time / Research.DAY + 3) % 7 != 0) i++;
        for (; i + 7 <= days.size(); i += 7) {
            double high = 0, low = Double.MAX_VALUE, volume = 0;
            for (SignalMath.Bar b : days.subList(i, i + 7)) {
                high = Math.max(high, b.high); low = Math.min(low, b.low); volume += b.volume;
            }
            out.add(new SignalMath.Bar(days.get(i).time, days.get(i).open, high, low, days.get(i + 6).close, volume));
        }
        return out;
    }

    /** Needs at least 60 daily candles. Levels are the nearest swing highs or lows on each side of the live price. */
    static Daily daily(List<SignalMath.Bar> bars, double price) {
        Daily d = new Daily();
        int n = bars.size();
        d.adx = adx(bars, 14);
        double volume = 0;
        for (int i = n - 21; i < n - 1; i++) volume += bars.get(i).volume;
        d.volumeRatio = volume > 0 ? bars.get(n - 1).volume / (volume / 20) : Double.NaN;
        for (int i = Math.max(PIVOT, n - LOOKBACK); i < n - PIVOT; i++) {
            boolean top = true, bottom = true;
            for (int j = i - PIVOT; j <= i + PIVOT; j++) {
                if (bars.get(j).high > bars.get(i).high) top = false;
                if (bars.get(j).low < bars.get(i).low) bottom = false;
            }
            if (top) level(d, bars.get(i).high, price);
            if (bottom) level(d, bars.get(i).low, price);
        }
        return d;
    }

    private static void level(Daily d, double level, double price) {
        if (level < price && !(level <= d.support)) d.support = level;
        if (level > price && !(level >= d.resistance)) d.resistance = level;
    }

    /** Wilder's average directional index: strength of the trend, not its direction. */
    static double adx(List<SignalMath.Bar> b, int n) {
        double tr = 0, plus = 0, minus = 0, adx = 0;
        for (int i = 1; i < b.size(); i++) {
            SignalMath.Bar now = b.get(i), prev = b.get(i - 1);
            double up = now.high - prev.high, down = prev.low - now.low, keep = i <= n ? 1 : 1 - 1.0 / n;
            tr = tr * keep + Math.max(now.high, prev.close) - Math.min(now.low, prev.close);
            plus = plus * keep + (up > down && up > 0 ? up : 0);
            minus = minus * keep + (down > up && down > 0 ? down : 0);
            if (i < n) continue;
            double dx = plus + minus > 0 ? 100 * Math.abs(plus - minus) / (plus + minus) : 0;
            // The first value is the average of the first n readings.
            adx = i < 2 * n ? adx + dx / n : (adx * (n - 1) + dx) / n;
        }
        return adx;
    }

    /** Combines the weekly, daily and four-hour labels. Any frame may be null. */
    static String summary(Frame week, Frame day, Frame hours) {
        if (week == null || day == null) return "Not enough history";
        String w = week.trend, d = day.trend, h = hours == null ? "" : hours.trend;
        if (w.equals("Mixed") || d.equals("Mixed") || !w.equals(d)) return "No clear trend";
        boolean up = d.equals("Up");
        if (h.equals(up ? "Down" : "Up")) return up ? "Pullback in an uptrend" : "Bounce in a downtrend";
        return up ? "Uptrend" : "Downtrend";
    }

    private static double ema(double last, double value, int n) { return last + (value - last) * 2 / (n + 1); }
}
