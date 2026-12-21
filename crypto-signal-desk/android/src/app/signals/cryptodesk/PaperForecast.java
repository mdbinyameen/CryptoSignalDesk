package app.signals.cryptodesk;

import java.util.List;

/** On-device implementation of the frozen dashboard paper models. */
final class PaperForecast {
    static final long STEP = 14_400L;
    private static final int COUNT = 42;
    private static final double[] H24 = {0.007145594932170831, -0.0020618379817650715, 0.0038681098773775766, -0.0068130953691638435, 0.002749420736317057, 0.024327686581692147, 0.007317032584383643, 0.039853188570468615, 0.022047580092320235, -0.004778769893689586, 0.009092015327217495};
    private static final double[] H72 = {0.04866895433468641, -0.17016560900337951, 0.12166692285678604, 0.01283378849631795, -0.010432542463045721, -0.046618632184517936, -0.006162013063654593, 0.052634843363068125, 0.07378967988399494, -0.021227701269738705, 0.13185055414892152};

    static final class Result {
        final double gross, longNet, shortNet;
        final String side, reason;
        final long entry, exit;

        Result(double gross, double longNet, double shortNet, String side,
               String reason, long entry, long exit) {
            this.gross = gross;
            this.longNet = longNet;
            this.shortNet = shortNet;
            this.side = side;
            this.reason = reason;
            this.entry = entry;
            this.exit = exit;
        }
    }

    static Result estimate(List<SignalMath.Bar> asset, List<SignalMath.Bar> bitcoin,
                           long nowMs, int hours, int takerBps) {
        if ((hours != 24 && hours != 72) || (takerBps != 38 && takerBps != 80)) return null;
        if (!current(asset, nowMs) || !current(bitcoin, nowMs)) return null;
        List<SignalMath.Bar> bars = tail(asset);
        List<SignalMath.Bar> market = tail(bitcoin);
        double scale = volatility(bars, 18);
        double btcScale = volatility(market, 18);
        double dailyTurnover = turnover(bars, 6);
        double recent = normalize(bars, 1, scale);
        double marketDay = clip(move(market, 6) / (btcScale * Math.sqrt(6)), 4);
        double[] features = {
            1, recent, normalize(bars, 2, scale), normalize(bars, 6, scale),
            normalize(bars, 30, scale), marketDay,
            clip((move(bars, 6) - move(market, 6)) / (scale * Math.sqrt(6)), 4),
            clip(Math.log(volatility(bars, 3) / scale), 2),
            clip(Math.log(7 * dailyTurnover / turnover(bars, COUNT)), 3),
            clip(recent * marketDay, 4), clip(recent * Math.log(scale), 4)
        };
        double[] weights = hours == 24 ? H24 : H72;
        double estimate = 0;
        for (int i = 0; i < features.length; i++) estimate += features[i] * weights[i];
        int blocks = hours / 4;
        double gross = estimate * scale * Math.sqrt(blocks);
        double longNet = net(1 + gross / 100, true, takerBps, blocks);
        double shortNet = net(1 + gross / 100, false, takerBps, blocks);
        boolean liquid = dailyTurnover >= 1_000_000;
        String side = liquid && longNet > .15 ? "Long" : liquid && shortNet > .15 ? "Short" : "Hold";
        String reason = !liquid ? "Daily turnover below $1 million" : side.equals("Hold")
            ? "Forecast falls short of costs plus 15 bp" : "Forecast clears modeled costs plus 15 bp";
        long entry = bars.get(COUNT - 1).time + 2 * STEP;
        return new Result(gross, longNet, shortNet, side, reason, entry, entry + hours * 3600L);
    }

    private static boolean current(List<SignalMath.Bar> series, long nowMs) {
        if (series == null || series.size() < COUNT) return false;
        List<SignalMath.Bar> bars = tail(series);
        long first = nowMs / 1000 / STEP * STEP - COUNT * STEP;
        for (int i = 0; i < COUNT; i++) {
            SignalMath.Bar bar = bars.get(i);
            if (bar == null || bar.time != first + i * STEP || bar.time < 0
                || !Double.isFinite(bar.high) || !Double.isFinite(bar.low)
                || !Double.isFinite(bar.open) || !Double.isFinite(bar.close) || !Double.isFinite(bar.volume)
                || bar.low <= 0 || bar.volume <= 0 || bar.high < Math.max(bar.open, bar.close)
                || bar.low > Math.min(bar.open, bar.close)) return false;
        }
        return true;
    }

    private static List<SignalMath.Bar> tail(List<SignalMath.Bar> bars) {
        return bars.subList(bars.size() - COUNT, bars.size());
    }

    private static double move(List<SignalMath.Bar> bars, int n) {
        return 100 * Math.log(bars.get(COUNT - 1).close / bars.get(COUNT - 1 - n).close);
    }

    private static double normalize(List<SignalMath.Bar> bars, int n, double scale) {
        return clip(move(bars, n) / (scale * Math.sqrt(n)), 4);
    }

    private static double volatility(List<SignalMath.Bar> bars, int n) {
        double sum = 0;
        for (int i = COUNT - n; i < COUNT; i++) {
            double value = 100 * Math.log(bars.get(i).close / bars.get(i - 1).close);
            sum += value * value;
        }
        return Math.max(.15, Math.sqrt(sum / n));
    }

    private static double turnover(List<SignalMath.Bar> bars, int n) {
        double total = 0;
        for (int i = COUNT - n; i < COUNT; i++) total += bars.get(i).close * bars.get(i).volume;
        return total;
    }

    private static double clip(double value, double limit) {
        return Math.max(-limit, Math.min(limit, value));
    }

    private static double net(double ratio, boolean isLong, int takerBps, int blocks) {
        double fee = takerBps / 10_000.0, slip = .0005;
        double reserve = (2 + 2 * blocks) / 10_000.0;
        return 100 * (isLong ? ratio * (1 - slip) * (1 - fee) - (1 + slip) * (1 + fee)
            : (1 - slip) * (1 - fee) - ratio * (1 + slip) * (1 + fee) - reserve);
    }
}
