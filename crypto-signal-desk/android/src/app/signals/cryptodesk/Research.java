package app.signals.cryptodesk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Daily-bar research: descriptive factors, regime and historical risk. Percent values are in points. */
final class Research {
    static final int YEAR = 365;
    static final long DAY = 86_400L;
    /** Entry-tier taker fee plus slippage per fill, matching PaperForecast. */
    static final double FILL_COST = .0085;

    static final class Asset {
        double close, r7, r30, r90, r365, sma50, sma200, slope200, rsi, atrPct;
        double vol30, volRank, sharpe, sortino, maxDrawdown, drawdown, var95, es95, beta, corr, relative90;
        String stance;
        final List<String> supports = new ArrayList<>(), risks = new ArrayList<>();
        RuleCheck rule;
    }

    static final class RuleCheck {
        int days, switches;
        double rule, hold, ruleDrawdown, holdDrawdown;
    }

    static final class Component {
        final String name, signal;
        final int weight, score;
        final boolean available;
        Component(String name, int weight, int score, String signal, boolean available) {
            this.name = name; this.weight = weight; this.score = score; this.signal = signal; this.available = available;
        }
    }

    static final class Regime {
        final List<Component> parts = new ArrayList<>();
        double score = Double.NaN;
        String zone = "Unknown";
    }

    static final class Portfolio {
        double total, vol, var95, es95, beta, maxDrawdown, worstDay, diversification;
        double[] weight, riskShare, inverseVol;
    }

    static boolean contiguous(List<SignalMath.Bar> bars) {
        if (bars == null || bars.isEmpty()) return false;
        for (int i = 0; i < bars.size(); i++) {
            SignalMath.Bar b = bars.get(i);
            if (!(b.close > 0) || b.time % DAY != 0 || i > 0 && b.time - bars.get(i - 1).time != DAY) return false;
        }
        return true;
    }

    static boolean current(List<SignalMath.Bar> bars, long nowMs) {
        return contiguous(bars) && bars.get(bars.size() - 1).time == (nowMs / 1000 / DAY - 1) * DAY;
    }

    /** Null unless the asset has a gap-free year ending on the same UTC day as the BTC benchmark. */
    static Asset asset(List<SignalMath.Bar> bars, List<SignalMath.Bar> btc) {
        if (!aligned(bars, btc)) return null;
        double[] c = closes(bars), year = returns(c, YEAR), ref = returns(closes(btc), YEAR);
        Asset a = new Asset();
        a.close = c[c.length - 1];
        a.r7 = change(c, 7); a.r30 = change(c, 30); a.r90 = change(c, 90); a.r365 = change(c, YEAR);
        a.sma50 = sma(c, 50, 0); a.sma200 = sma(c, 200, 0);
        a.slope200 = 100 * (a.sma200 / sma(c, 200, 20) - 1);
        a.rsi = rsi(c, 14);
        a.atrPct = 100 * atr(bars, 14) / a.close;
        double[] window = Arrays.copyOfRange(c, c.length - YEAR, c.length);
        a.vol30 = 100 * realizedVol(window, window.length);
        a.volRank = volRank(window);
        double sd = Math.sqrt(cov(year, year)), downside = 0;
        for (double r : year) downside += Math.min(r, 0) * Math.min(r, 0);
        downside = Math.sqrt(downside / year.length);
        a.sharpe = sd > 0 ? mean(year) / sd * Math.sqrt(YEAR) : Double.NaN;
        a.sortino = downside > 0 ? mean(year) / downside * Math.sqrt(YEAR) : Double.NaN;
        a.maxDrawdown = maxDrawdown(year);
        a.drawdown = 100 * (1 - a.close / max(window));
        a.var95 = var95(year); a.es95 = es95(year);
        double[] a90 = tail(year, 90), b90 = tail(ref, 90);
        double sa = cov(a90, a90), sb = cov(b90, b90), sab = cov(a90, b90);
        a.beta = sb > 0 ? sab / sb : Double.NaN;
        a.corr = sa > 0 && sb > 0 ? sab / Math.sqrt(sa * sb) : Double.NaN;
        a.relative90 = a.r90 - change(closes(btc), 90);
        a.rule = trendRule(c);
        judge(a, bars == btc);
        return a;
    }

    private static void judge(Asset a, boolean benchmark) {
        note(a, a.close > a.sma200, "Price above the 200-day average", "Price below the 200-day average");
        note(a, a.sma50 > a.sma200, "50-day average above the 200-day", "50-day average below the 200-day");
        note(a, a.slope200 > 0, "200-day average rising", "200-day average falling");
        note(a, a.r90 > 0, "Positive 90-day momentum", "Negative 90-day momentum");
        note(a, a.r30 > 0, "Positive 30-day momentum", "Negative 30-day momentum");
        if (!benchmark) note(a, a.relative90 > 0, "Outperforming BTC over 90 days", "Lagging BTC over 90 days");
        int net = a.supports.size() - a.risks.size();
        a.stance = net >= 3 ? "Constructive" : net <= -3 ? "Defensive" : "Neutral";
        // Cautions are shown to the reader but do not vote on the trend stance.
        if (a.volRank >= 2 / 3.0) a.risks.add("Volatility in the top third of its one-year range");
        if (a.rsi >= 70) a.risks.add("RSI above 70: short-term overbought");
        if (a.rsi <= 30) a.risks.add("RSI below 30: short-term oversold");
    }

    private static void note(Asset a, boolean good, String support, String risk) {
        if (good) a.supports.add(support); else a.risks.add(risk);
    }

    /** Hold above the 200-day average, else cash. Decided at one close and earned from that close to the next. */
    static RuleCheck trendRule(double[] c) {
        if (c.length < 230) return null;
        RuleCheck r = new RuleCheck();
        double rule = 1, hold = 1 - FILL_COST, rulePeak = 1, holdPeak = 1;
        boolean in = false;
        double sum = 0;
        for (int i = 0; i < 199; i++) sum += c[i];
        for (int i = 199; i < c.length - 1; i++) {
            sum += c[i];
            boolean want = c[i] > sum / 200;
            sum -= c[i - 199];
            if (want != in) { rule *= 1 - FILL_COST; r.switches++; in = want; }
            double move = c[i + 1] / c[i];
            if (in) rule *= move;
            hold *= move;
            rulePeak = Math.max(rulePeak, rule); holdPeak = Math.max(holdPeak, hold);
            r.ruleDrawdown = Math.max(r.ruleDrawdown, 100 * (1 - rule / rulePeak));
            r.holdDrawdown = Math.max(r.holdDrawdown, 100 * (1 - hold / holdPeak));
            r.days++;
        }
        r.rule = 100 * (rule - 1); r.hold = 100 * (hold - 1);
        return r;
    }

    /**
     * Port of tradermonty/claude-trading-skills crypto-regime-analyzer (MIT). BTC is series 0.
     * BTC dominance has no Kraken source, so its 15% weight is redistributed as that model specifies.
     * Funding is the hourly rate per coin as a fraction; pass NaN when unavailable.
     */
    static Regime regime(List<List<SignalMath.Bar>> series, double[] hourlyFunding) {
        Regime out = new Regime();
        List<SignalMath.Bar> btc = series.isEmpty() ? null : series.get(0);
        if (!contiguous(btc)) return out;
        List<double[]> usable = new ArrayList<>();
        for (List<SignalMath.Bar> s : series) if (aligned(s, btc)) usable.add(closes(s));
        if (btc.size() > YEAR) {
            double[] c = closes(btc);
            out.parts.add(btcTrend(c));
            out.parts.add(drawdownVol(c));
        }
        if (usable.size() >= 6) out.parts.add(breadth(usable.subList(1, usable.size())));
        if (usable.size() >= 5) out.parts.add(thrust(usable));
        out.parts.add(funding(hourlyFunding));
        out.parts.add(new Component("BTC dominance", 15, 50, "No Kraken source; weight redistributed", false));
        double sum = 0;
        int weight = 0, count = 0;
        for (Component p : out.parts) if (p.available) { sum += p.weight * p.score; weight += p.weight; count++; }
        if (count >= 4 && weight >= 65) {
            out.score = sum / weight;
            out.zone = out.score >= 80 ? "Risk-on" : out.score >= 40 ? "Neutral" : "Risk-off";
        }
        return out;
    }

    static Component btcTrend(double[] c) {
        double price = c[c.length - 1], m50 = sma(c, 50, 0), m200 = sma(c, 200, 0), before = sma(c, 200, 20);
        int slope = Math.abs(m200 - before) <= 1e-12 * m200 ? 0 : m200 > before ? 1 : -1;
        int base;
        String signal;
        if (Math.abs(price - m200) <= 1e-12 * m200 && Math.abs(m50 - m200) <= 1e-12 * m200) { base = 50; signal = "Flat"; }
        else if (price > m50 && m50 > m200) { base = 90; signal = "Bull stack"; }
        else if (price > m200 && price <= m50) { base = 65; signal = "Pullback inside a bull stack"; }
        else if (price <= m200 && m50 > m200) { base = 55; signal = "Price below both averages"; }
        else if (price > m50) { base = 45; signal = "Recovery attempt"; }
        else { base = 15; signal = "Bear stack"; }
        return new Component("BTC trend", 25, clamp(base + 10 * slope),
            signal + "; 200-day " + (slope > 0 ? "rising" : slope < 0 ? "falling" : "flat"), true);
    }

    static Component breadth(List<double[]> alts) {
        double p200 = above(alts, 200), p50 = above(alts, 50);
        int score = p200 >= 80 ? 95 : p200 >= 65 ? 80 : p200 >= 50 ? 65 : p200 >= 35 ? 45 : p200 >= 20 ? 25 : 10;
        score += p50 >= p200 + 15 ? 5 : p50 <= p200 - 15 ? -5 : 0;
        return new Component("Alt breadth", 20, clamp(score),
            fmt("%.0f%% of %d alts above 200-day, %.0f%% above 50-day", p200, alts.size(), p50), true);
    }

    static Component drawdownVol(double[] c) {
        double[] w = Arrays.copyOfRange(c, c.length - YEAR, c.length);
        double dd = 1 - w[YEAR - 1] / max(w), rank = volRank(w);
        int score = dd <= .10 ? 90 : dd <= .20 ? 75 : dd <= .35 ? 55 : dd <= .50 ? 35 : dd <= .65 ? 20 : 10;
        score += rank <= 1 / 3.0 ? 10 : rank >= 2 / 3.0 ? -10 : 0;
        if (dd > .65 && rank >= 2 / 3.0) score = Math.max(score, 15);
        return new Component("Drawdown and volatility", 15, clamp(score),
            fmt("BTC %.1f%% below 1-year high; volatility rank %.0f%%", 100 * dd, 100 * rank), true);
    }

    static Component thrust(List<double[]> all) {
        int up = 0;
        for (double[] c : all) if (c[c.length - 1] > c[c.length - 31]) up++;
        double p = 100.0 * up / all.size();
        int score = p >= 85 ? 90 : p >= 65 ? 75 : p >= 45 ? 55 : p >= 25 ? 35 : p >= 10 ? 20 : 35;
        return new Component("Momentum breadth", 10, score, fmt("%d of %d coins positive over 30 days", up, all.size()), true);
    }

    static Component funding(double[] hourly) {
        double sum = 0;
        int n = 0;
        if (hourly != null) for (double f : hourly) if (Double.isFinite(f) && Math.abs(8 * f) <= 1) { sum += 8 * f; n++; }
        if (n < 2) return new Component("Perpetual funding", 15, 50, "Kraken Futures data unavailable", false);
        double avg = sum / n;
        int score = avg <= -.0001 ? 80 : avg < 0 ? 65 : avg <= .0001 ? 75 : avg <= .0003 ? 55 : avg <= .0006 ? 30 : 10;
        return new Component("Perpetual funding", 15, score, fmt("Average %+.4f%% per 8h across %d perps", 100 * avg, n), true);
    }

    /** Holds today's weights through the last year. Cash earns nothing. Null if a held coin lacks aligned history. */
    static Portfolio portfolio(double[] values, double cash, List<List<SignalMath.Bar>> series) {
        double total = cash;
        for (double v : values) total += v;
        if (!(total > cash) || !Double.isFinite(total) || series.isEmpty()) return null;
        List<SignalMath.Bar> btcBars = series.get(0);
        if (!aligned(btcBars, btcBars)) return null;
        int n = values.length;
        double[][] r = new double[n][];
        double[] btc = returns(closes(btcBars), YEAR), mixed = new double[YEAR];
        Portfolio p = new Portfolio();
        p.total = total; p.weight = new double[n]; p.riskShare = new double[n]; p.inverseVol = new double[n];
        for (int i = 0; i < n; i++) {
            if (values[i] <= 0) continue;
            if (!aligned(series.get(i), btcBars)) return null;
            r[i] = returns(closes(series.get(i)), YEAR);
            p.weight[i] = values[i] / total;
            for (int t = 0; t < YEAR; t++) mixed[t] += p.weight[i] * r[i][t];
        }
        double variance = cov(mixed, mixed), weightedVol = 0, inverse = 0, invested = 1 - cash / total;
        for (int i = 0; i < n; i++) {
            if (r[i] == null) continue;
            double sd = Math.sqrt(cov(r[i], r[i]));
            weightedVol += p.weight[i] * sd;
            if (sd > 0) { p.inverseVol[i] = 1 / sd; inverse += 1 / sd; }
            if (variance > 0) p.riskShare[i] = p.weight[i] * cov(r[i], mixed) / variance;
        }
        for (int i = 0; i < n; i++) if (inverse > 0) p.inverseVol[i] *= invested / inverse;
        p.vol = 100 * Math.sqrt(variance * YEAR);
        p.diversification = variance > 0 ? weightedVol / Math.sqrt(variance) : Double.NaN;
        p.var95 = var95(mixed); p.es95 = es95(mixed);
        double btcVar = cov(btc, btc);
        p.beta = btcVar > 0 ? cov(mixed, btc) / btcVar : Double.NaN;
        p.maxDrawdown = maxDrawdown(mixed);
        double[] sorted = mixed.clone();
        Arrays.sort(sorted);
        p.worstDay = 100 * sorted[0];
        return p;
    }

    /** Unlevered notional whose loss at the stop equals the risk budget. */
    static double positionSize(double equity, double riskPct, double stopPct) {
        if (!(equity > 0) || !(riskPct > 0) || !(stopPct > 0)) return 0;
        return Math.min(equity, equity * riskPct / stopPct);
    }

    private static boolean aligned(List<SignalMath.Bar> bars, List<SignalMath.Bar> btc) {
        return contiguous(bars) && contiguous(btc) && bars.size() > YEAR && btc.size() > YEAR
            && bars.get(bars.size() - 1).time == btc.get(btc.size() - 1).time;
    }

    private static double[] closes(List<SignalMath.Bar> bars) {
        double[] c = new double[bars.size()];
        for (int i = 0; i < c.length; i++) c[i] = bars.get(i).close;
        return c;
    }

    private static double[] returns(double[] c, int n) {
        double[] r = new double[n];
        for (int i = 0; i < n; i++) r[i] = c[c.length - n + i] / c[c.length - n + i - 1] - 1;
        return r;
    }

    private static double[] tail(double[] x, int n) { return Arrays.copyOfRange(x, x.length - n, x.length); }
    private static double change(double[] c, int n) { return 100 * (c[c.length - 1] / c[c.length - 1 - n] - 1); }

    private static double sma(double[] c, int n, int lag) {
        double sum = 0;
        for (int i = c.length - lag - n; i < c.length - lag; i++) sum += c[i];
        return sum / n;
    }

    private static double above(List<double[]> all, int n) {
        int count = 0;
        for (double[] c : all) if (c[c.length - 1] > sma(c, n, 0)) count++;
        return 100.0 * count / all.size();
    }

    static double mean(double[] x) {
        double sum = 0;
        for (double v : x) sum += v;
        return sum / x.length;
    }

    static double cov(double[] x, double[] y) {
        double mx = mean(x), my = mean(y), sum = 0;
        for (int i = 0; i < x.length; i++) sum += (x[i] - mx) * (y[i] - my);
        return sum / (x.length - 1);
    }

    private static double max(double[] x) {
        double m = x[0];
        for (double v : x) m = Math.max(m, v);
        return m;
    }

    /** Annualized volatility from the 30 closes before index end. */
    private static double realizedVol(double[] c, int end) {
        double[] r = new double[29];
        for (int i = 0; i < 29; i++) r[i] = Math.log(c[end - 29 + i] / c[end - 30 + i]);
        return Math.sqrt(cov(r, r) * YEAR);
    }

    private static double volRank(double[] year) {
        double now = realizedVol(year, year.length);
        int below = 0, n = 0;
        for (int i = 30; i < year.length; i += 7) { n++; if (realizedVol(year, i + 1) <= now) below++; }
        return (double) below / n;
    }

    private static double rsi(double[] c, int n) {
        double gain = 0, loss = 0;
        for (int i = c.length - n; i < c.length; i++) {
            double d = c[i] - c[i - 1];
            gain += Math.max(d, 0); loss += Math.max(-d, 0);
        }
        return gain == 0 && loss == 0 ? 50 : loss == 0 ? 100 : 100 - 100 / (1 + gain / loss);
    }

    private static double atr(List<SignalMath.Bar> b, int n) {
        double sum = 0;
        for (int i = b.size() - n; i < b.size(); i++) {
            double prev = b.get(i - 1).close;
            sum += Math.max(b.get(i).high, prev) - Math.min(b.get(i).low, prev);
        }
        return sum / n;
    }

    static double var95(double[] r) {
        double[] s = r.clone();
        Arrays.sort(s);
        return Math.max(0, -100 * s[(int) Math.ceil(.05 * s.length) - 1]);
    }

    static double es95(double[] r) {
        double[] s = r.clone();
        Arrays.sort(s);
        return Math.max(0, -100 * mean(Arrays.copyOf(s, (int) Math.ceil(.05 * s.length))));
    }

    static double maxDrawdown(double[] r) {
        double equity = 1, peak = 1, worst = 0;
        for (double x : r) {
            equity *= 1 + x;
            peak = Math.max(peak, equity);
            worst = Math.max(worst, 1 - equity / peak);
        }
        return 100 * worst;
    }

    private static int clamp(int score) { return Math.max(0, Math.min(100, score)); }
    private static String fmt(String pattern, Object... args) { return String.format(Locale.US, pattern, args); }
}
