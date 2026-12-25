package app.signals.cryptodesk;

import java.util.ArrayList;
import java.util.List;

public final class ResearchTest {
    private static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }

    private static List<SignalMath.Bar> bars(double[] closes) {
        List<SignalMath.Bar> out = new ArrayList<>();
        for (int i = 0; i < closes.length; i++)
            out.add(new SignalMath.Bar((20_000L + i) * Research.DAY, closes[i], closes[i] * 1.01, closes[i] * .99, closes[i], 1));
        return out;
    }

    private static double[] wave(int k, double drift) {
        double[] c = new double[400];
        for (int i = 0; i < 400; i++) c[i] = 100 * Math.exp(drift * i + .25 * Math.sin(i / (23.0 + k)) + .02 * Math.sin(i * 1.7 + k));
        return c;
    }

    private static void regime(String name, double[] drift, int[] scores, double composite) {
        List<List<SignalMath.Bar>> series = new ArrayList<>();
        double[] funding = new double[8];
        for (int k = 0; k < 8; k++) { series.add(bars(wave(k, drift[k % 2]))); funding[k] = 1e-6 * (k - 3) * 4; }
        Research.Regime r = Research.regime(series, funding);
        for (int i = 0; i < scores.length; i++) check(r.parts.get(i).score == scores[i], name + " " + r.parts.get(i).name + " " + r.parts.get(i).score);
        check(near(r.score, composite), name + " composite " + r.score);
    }

    public static void main(String[] args) {
        // Expected values come from running the original Python crypto-regime-analyzer calculators on the same series.
        regime("up", new double[]{.002, .002}, new int[]{45, 55, 90, 55, 75}, 63.8235294117647);
        regime("down", new double[]{-.003, -.003}, new int[]{5, 10, 15, 35, 75}, 24.11764705882353);
        regime("mixed", new double[]{-.0003, .0003}, new int[]{5, 35, 75, 35, 75}, 42.64705882352941);

        List<List<SignalMath.Bar>> onlyBtc = new ArrayList<>();
        onlyBtc.add(bars(wave(0, .002)));
        for (int i = 1; i < 8; i++) onlyBtc.add(null);
        check(Double.isNaN(Research.regime(onlyBtc, null).score), "sparse regime stays unknown");

        List<SignalMath.Bar> btc = bars(wave(0, .001)), alt = bars(wave(3, .001));
        Research.Asset self = Research.asset(btc, btc);
        check(near(self.beta, 1) && near(self.corr, 1) && near(self.relative90, 0), "benchmark beta");
        check(Research.asset(alt.subList(0, 399), btc) == null, "misaligned end date");
        List<SignalMath.Bar> gap = new ArrayList<>(alt);
        gap.remove(200);
        check(Research.asset(gap, btc) == null, "gap");
        long nextDay = (20_000L + 400) * Research.DAY * 1000;
        check(Research.current(btc, nextDay) && !Research.current(btc, nextDay + Research.DAY * 1000), "freshness");

        double[] r = new double[40];
        r[3] = -.10; r[7] = -.04;
        check(near(Research.var95(r), 4) && near(Research.es95(r), 7), "tail risk");
        check(near(Research.maxDrawdown(new double[]{.1, -.5, .2}), 50), "drawdown");

        // A spike is only visible at its close, so the rule must not earn the spike itself.
        double[] c = new double[232];
        java.util.Arrays.fill(c, 100);
        c[230] = 200; c[231] = 200;
        Research.RuleCheck rule = Research.trendRule(c);
        check(rule.switches == 1 && near(rule.rule, -100 * Research.FILL_COST), "no look-ahead");
        check(near(rule.hold, 100 * (2 * (1 - Research.FILL_COST) - 1)), "buy and hold");

        List<List<SignalMath.Bar>> pair = new ArrayList<>();
        pair.add(btc); pair.add(alt);
        Research.Portfolio p = Research.portfolio(new double[]{3000, 1000}, 1000, pair);
        check(near(p.total, 5000) && near(p.weight[0], .6) && near(p.weight[1], .2), "weights include cash");
        check(near(p.riskShare[0] + p.riskShare[1], 1), "risk shares sum to one");
        check(near(p.inverseVol[0] + p.inverseVol[1], .8), "reference weights keep cash");
        Research.Portfolio half = Research.portfolio(new double[]{100, 0}, 100, pair);
        check(near(half.beta, .5) && near(half.diversification, 1), "cash halves beta");
        pair.set(1, null);
        check(Research.portfolio(new double[]{1, 1}, 0, pair) == null, "missing history is not ignored");

        check(near(Research.positionSize(10_000, 1, 8), 1250) && near(Research.positionSize(10_000, 1, .5), 10_000), "unlevered sizing");

        double[] rise = new double[100], fall = new double[100];
        for (int i = 0; i < 100; i++) { rise[i] = 100 + i; fall[i] = 300 - i; }
        Technical.Frame up = Technical.frame(bars(rise), Research.DAY), down = Technical.frame(bars(fall), Research.DAY);
        check(up.trend.equals("Up") && up.age == 99 && near(up.rsi, 100) && up.macd > 0, "steady rise");
        check(down.trend.equals("Down") && down.macd < 0, "steady fall");
        check(near(Technical.adx(bars(rise), 14), 100), "one-way market has full trend strength");
        check(Technical.frame(gap, Research.DAY) == null && Technical.frame(bars(rise).subList(0, 59), Research.DAY) == null, "frame guards");
        check(Technical.summary(up, up, down).equals("Pullback in an uptrend") && Technical.summary(down, down, up).equals("Bounce in a downtrend")
            && Technical.summary(up, down, up).equals("No clear trend") && Technical.summary(up, up, null).equals("Uptrend"), "summary");
        // Day 20,000 is a Friday, so the first full week starts three days later.
        List<SignalMath.Bar> weeks = Technical.weekly(bars(rise));
        check(weeks.size() == 13 && weeks.get(0).time == 20_003L * Research.DAY && near(weeks.get(0).open, 103)
            && near(weeks.get(0).close, 109) && near(weeks.get(0).high, 109 * 1.01) && near(weeks.get(0).volume, 7), "weekly candles");
        double[] swing = new double[100];
        for (int i = 0; i < 100; i++) swing[i] = 100 + 10 * Math.abs(i % 20 - 10) / 10.0;
        Technical.Daily mid = Technical.daily(bars(swing), 105), broken = Technical.daily(bars(swing), 120);
        check(near(mid.support, 99) && near(mid.resistance, 110 * 1.01) && near(mid.volumeRatio, 1), "nearest levels");
        check(near(broken.support, 110 * 1.01) && Double.isNaN(broken.resistance), "broken resistance becomes support");
        long close = (20_000L + 100) * Research.DAY * 1000;
        check(Technical.current(bars(rise), Research.DAY, close) && !Technical.current(bars(rise), Research.DAY, close + Research.DAY * 1000), "frame freshness");
        System.out.println("Research: regime parity, risk, portfolio, trend replay, technical read and data guards passed.");
    }
}
