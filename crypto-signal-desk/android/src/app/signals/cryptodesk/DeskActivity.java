package app.signals.cryptodesk;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Launcher screen: market regime, per-coin research and portfolio risk on daily Kraken candles. */
public final class DeskActivity extends DeskScreen {
    private static final int FOUR_HOUR = 2, DAILY = 3, HISTORY = 721, N = Market.COINS.length;
    private static final int MARKETS = 0, RESEARCH = 1, PORTFOLIO = 2;
    private static final String PRIVACY_URL = "https://github.com/mdbinyameen/QuantSignalDesk/blob/main/docs/PRIVACY.md";
    private static final long REFRESH_MS = 15 * 60_000L;
    private static final double RISK_PCT = 1, STOP_ATRS = 2;
    private static final DateTimeFormatter UTC =
        DateTimeFormatter.ofPattern("MMM d, HH:mm 'UTC'", Locale.US).withZone(ZoneOffset.UTC);

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Market.Snapshot[] markets = new Market.Snapshot[N];
    private final Research.Asset[] assets = new Research.Asset[N];
    private Market.Perp[] perps;
    private Research.Regime regime;
    private Market.Snapshot fourHour;
    private boolean loading, failed, fourHourLoading;
    private int tab, coin, fourHourCoin = -1;
    private ScrollView scroll;
    private LinearLayout content, results;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(getColor(BACKGROUND));
        getWindow().setNavigationBarColor(getColor(PANEL));
        tab = state == null ? getIntent().getIntExtra("tab", MARKETS) : state.getInt("tab", MARKETS);
        LinearLayout root = stack();
        root.setBackgroundColor(getColor(BACKGROUND));
        scroll = new ScrollView(this);
        content = stack();
        content.setPadding(dp(20), dp(12), dp(20), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = tabBar();
        root.addView(bar);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = Math.max(gutter(this), insets.getSystemWindowInsetLeft());
            int right = Math.max(gutter(this), insets.getSystemWindowInsetRight());
            scroll.setPadding(left, insets.getSystemWindowInsetTop(), right, 0);
            bar.setPadding(left, 0, right, insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("tab", tab);
    }

    @Override protected void onResume() {
        super.onResume();
        coin = Math.max(0, Math.min(N - 1, Market.prefs(this).getInt("native_pair", Market.coin(this))));
        render();
        refresh(false);
        loadFourHour(false);
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        open(intent.getIntExtra("tab", tab));
    }

    @Override void open(int index) {
        if (index == TABS.length - 1) {
            startActivity(new Intent(this, ForecastActivity.class));
            return;
        }
        tab = index;
        scroll.scrollTo(0, 0);
        render();
    }

    private void refresh(boolean force) {
        if (loading) return;
        loading = true;
        failed = false;
        update();
        Market.Snapshot[] known = markets.clone();
        io.execute(() -> {
            for (int i = 0; i < N; i++) {
                if (known[i] != null) continue;
                Market.Snapshot saved = known[i] = Market.cached(getApplicationContext(), i, DAILY, HISTORY);
                int index = i;
                runOnUiThread(() -> markets[index] = saved);
            }
            runOnUiThread(this::analyze);
            boolean error = false;
            for (int i = 0; i < N && !Thread.currentThread().isInterrupted(); i++) {
                Market.Snapshot saved = known[i];
                long now = System.currentTimeMillis();
                if (!force && saved != null && now >= saved.fetched && now - saved.fetched < REFRESH_MS
                    && Research.current(saved.bars, now)) continue;
                try {
                    Market.Snapshot fresh = Market.fetch(getApplicationContext(), i, DAILY, HISTORY);
                    int index = i;
                    runOnUiThread(() -> markets[index] = fresh);
                } catch (Exception e) {
                    error = true;
                }
            }
            Market.Perp[] latest = null;
            try {
                latest = Market.perps();
            } catch (Exception e) {
                error = true;
            }
            Market.Perp[] fetched = latest;
            boolean anyError = error;
            runOnUiThread(() -> {
                perps = fetched;
                loading = false;
                failed = anyError;
                analyze();
            });
        });
    }

    /** Loads four-hour candles for the selected coin only. */
    private void loadFourHour(boolean force) {
        int index = coin;
        fourHourLoading = true;
        io.execute(() -> {
            Market.Snapshot saved = Market.cached(getApplicationContext(), index, FOUR_HOUR, HISTORY);
            long now = System.currentTimeMillis();
            boolean recent = saved != null && now >= saved.fetched && now - saved.fetched < REFRESH_MS
                && Technical.current(saved.bars, Technical.FOUR_HOURS, now);
            if (force || !recent) try {
                saved = Market.fetch(getApplicationContext(), index, FOUR_HOUR, HISTORY);
            } catch (Exception e) {
                // Keep the saved candles. The technical read hides them once they are out of date.
            }
            Market.Snapshot latest = saved;
            runOnUiThread(() -> {
                if (isDestroyed() || index != coin) return;
                fourHour = latest;
                fourHourCoin = index;
                fourHourLoading = false;
                if (tab == RESEARCH) render();
            });
        });
    }

    private void analyze() {
        if (isDestroyed()) return;
        List<List<SignalMath.Bar>> series = series();
        double[] funding = new double[N];
        for (int i = 0; i < N; i++) {
            assets[i] = Research.asset(series.get(i), series.get(0));
            funding[i] = perps == null || perps[i] == null ? Double.NaN : perps[i].hourlyFunding;
        }
        // Without funding the other weights shift, so a score shown before it arrives would jump.
        regime = loading && perps == null ? null : Research.regime(series, funding);
        update();
    }

    private List<List<SignalMath.Bar>> series() {
        List<List<SignalMath.Bar>> out = new ArrayList<>();
        for (Market.Snapshot m : markets) out.add(m == null ? null : m.bars);
        return out;
    }

    /** Refreshes numbers without rebuilding the portfolio inputs, which would drop keyboard focus. */
    private void update() {
        if (tab == PORTFOLIO && results != null) renderRisk();
        else render();
    }

    private void render() {
        content.removeAllViews();
        results = null;
        selectTab(tab);
        if (tab == RESEARCH) renderResearch();
        else if (tab == PORTFOLIO) renderPortfolio();
        else renderMarkets();
    }

    private void renderStatus(LinearLayout root) {
        Market.Snapshot btc = markets[0];
        boolean current = btc != null && Research.current(btc.bars, System.currentTimeMillis());
        String status = loading ? "Refreshing Kraken…" : failed ? btc == null ? "Could not load Kraken data. Check your connection." : "Some feeds failed. Showing the latest saved data." : "Kraken daily candles";
        if (btc != null) status += "\nBTC price " + UTC.format(Instant.ofEpochMilli(btc.fetched))
            + (current ? "" : " · analysis is out of date");
        text(root, status, 13, !loading && (failed || !current) ? SignalWidget.AMBER : SignalWidget.TEXT, false);
        if (failed && !loading) button(root, "Try again", () -> { refresh(true); loadFourHour(true); });
    }

    private void renderMarkets() {
        text(content, "Quant Signal Desk", 29, SignalWidget.INK, true);
        renderStatus(content);
        LinearLayout panel = card(content);
        text(panel, "Market regime", 18, SignalWidget.INK, true);
        if (regime == null || Double.isNaN(regime.score)) {
            text(panel, loading ? "Loading market history…" : "Not enough current data to classify.", 15, SignalWidget.TEXT, false);
        } else {
            text(panel, regime.zone + " · " + Math.round(regime.score) + "/100", 27, tone(regime.zone), true);
            for (Research.Component part : regime.parts)
                row(panel, part.name + "\n" + part.signal, part.available ? part.score + "" : "—", SignalWidget.INK);
            text(panel, "Heuristic score on eight coins. It describes conditions and does not predict returns.", 13, SignalWidget.TEXT, false);
        }
        text(content, "Coins", 22, SignalWidget.INK, true);
        for (int i = 0; i < N; i++) {
            int index = i;
            Research.Asset a = assets[i];
            LinearLayout item = card(content);
            row(item, Market.COINS[i], markets[i] == null ? "—" : Market.price(markets[i].price), SignalWidget.INK);
            if (a == null) text(item, loading ? "Loading…" : markets[i] == null ? "Not loaded." : "One year of aligned daily history unavailable.", 14, SignalWidget.TEXT, false);
            else {
                row(item, "90-day return rank " + rank(i) + " of " + N, a.stance, tone(a.stance));
                text(item, "7d " + signed(a.r7) + "   30d " + signed(a.r30) + "   90d " + signed(a.r90)
                    + "\nVolatility " + percent(a.vol30) + "   Below 1-year high " + percent(a.drawdown), 14, SignalWidget.TEXT, false);
            }
            item.setMinimumHeight(dp(48));
            item.setOnClickListener(v -> { select(index); open(RESEARCH); });
        }
        button(content, "Refresh", () -> { refresh(true); loadFourHour(true); });
        LinearLayout about = card(content);
        text(about, "Privacy and risk", 18, SignalWidget.INK, true);
        text(about, "Quant Signal Desk has no account, ads or tracking. Your holdings and settings stay on this device and are deleted when you uninstall. "
            + "Prices come directly from Kraken, which can see your IP address like any website. This app is not affiliated with Kraken.\n\n"
            + "For research only. This is not financial advice, and crypto can lose all of its value.", 14, SignalWidget.TEXT, false);
        button(about, "Read the privacy policy", () -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_URL)).addCategory(Intent.CATEGORY_BROWSABLE));
            } catch (android.content.ActivityNotFoundException error) {
                Toast.makeText(this, "Install a browser to open the privacy policy.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private int rank(int index) {
        int place = 1;
        for (Research.Asset other : assets) if (other != null && other.r90 > assets[index].r90) place++;
        return place;
    }

    private void select(int index) {
        coin = index;
        Market.prefs(this).edit().putInt("native_pair", index).apply();
        loadFourHour(false);
    }

    private void renderResearch() {
        text(content, "Research", 29, SignalWidget.INK, true);
        renderStatus(content);
        Spinner picker = picker(content, "USD spot pair", Market.COINS, coin);
        picker.setOnItemSelectedListener(listener(() -> {
            int chosen = picker.getSelectedItemPosition();
            if (chosen != coin) { select(chosen); render(); }
        }));
        Market.Snapshot market = markets[coin];
        Research.Asset a = assets[coin];
        LinearLayout chartCard = card(content);
        text(chartCard, "Kraken · daily candlesticks", 17, SignalWidget.INK, true);
        text(chartCard, market == null ? "—" : Market.price(market.price), 31, SignalWidget.INK, true);
        TextView ohlc = new TextView(this);
        ohlc.setTextColor(getColor(SignalWidget.TEXT));
        CandleChart chart = new CandleChart(this, bar -> ohlc.setText(bar == null ? "No candles loaded." :
            Instant.ofEpochSecond(bar.time).toString().substring(0, 10) + "\nO " + Market.price(bar.open) + "   H " + Market.price(bar.high)
                + "\nL " + Market.price(bar.low) + "   C " + Market.price(bar.close)));
        chart.setContentDescription("Daily candlestick chart. Tap to inspect a candle.");
        chartCard.addView(chart, new LinearLayout.LayoutParams(-1, dp(208)));
        chartCard.addView(ohlc);
        if (market != null) chart.update(market.bars);
        if (a == null) {
            text(content, loading ? "Loading one year of history…" : market == null ? "Not loaded." : "Analysis needs one year of gap-free daily candles for this coin and BTC.", 15, SignalWidget.TEXT, false);
            return;
        }

        renderTechnical(market);

        LinearLayout memo = card(content);
        text(memo, "Research note", 18, SignalWidget.INK, true);
        text(memo, a.stance, 27, tone(a.stance), true);
        if (regime != null && !Double.isNaN(regime.score))
            text(memo, "Market backdrop: " + regime.zone.toLowerCase(Locale.US) + ", " + Math.round(regime.score) + "/100.", 15, SignalWidget.TEXT, false);
        bullets(memo, "Supports", a.supports, SignalWidget.GREEN);
        bullets(memo, "Risks", a.risks, SignalWidget.RED);
        text(memo, "What would change the trend", 15, SignalWidget.INK, true);
        text(memo, "A daily close " + (a.close > a.sma200 ? "below " : "above ") + Market.price(a.sma200) + ", the 200-day average ("
            + signed(100 * (a.sma200 / a.close - 1)) + " from the last close).", 15, SignalWidget.TEXT, false);
        text(memo, "The stance counts trend evidence. It is not a forecast, and the tested models have no after-cost edge.", 13, SignalWidget.AMBER, false);

        LinearLayout trend = card(content);
        text(trend, "Trend and momentum", 18, SignalWidget.INK, true);
        row(trend, "50-day average", Market.price(a.sma50), SignalWidget.INK);
        row(trend, "200-day average", Market.price(a.sma200), SignalWidget.INK);
        row(trend, "30-day return", signed(a.r30), SignalWidget.INK);
        row(trend, "90-day return", signed(a.r90), SignalWidget.INK);
        row(trend, "1-year return", signed(a.r365), SignalWidget.INK);
        if (coin != 0) row(trend, "90-day return minus BTC", signed(a.relative90), SignalWidget.INK);
        row(trend, "RSI, 14 days", number(a.rsi), SignalWidget.INK);

        LinearLayout risk = card(content);
        text(risk, "Risk, last 365 days", 18, SignalWidget.INK, true);
        row(risk, "Volatility, 30 days annualized", percent(a.vol30), SignalWidget.INK);
        row(risk, "Volatility rank in 1-year range", percent(100 * a.volRank), SignalWidget.INK);
        row(risk, "1-day value at risk, 95%", percent(a.var95), SignalWidget.INK);
        row(risk, "1-day expected shortfall, 95%", percent(a.es95), SignalWidget.INK);
        row(risk, "Maximum drawdown", percent(a.maxDrawdown), SignalWidget.INK);
        row(risk, "Sharpe ratio, zero cash rate", number(a.sharpe), SignalWidget.INK);
        row(risk, "Sortino ratio", number(a.sortino), SignalWidget.INK);
        if (coin != 0) {
            row(risk, "Beta to BTC, 90 days", number(a.beta), SignalWidget.INK);
            row(risk, "Correlation to BTC, 90 days", number(a.corr), SignalWidget.INK);
        }

        LinearLayout futures = card(content);
        text(futures, "Perpetual futures", 18, SignalWidget.INK, true);
        Market.Perp perp = perps == null ? null : perps[coin];
        if (perp == null) text(futures, loading ? "Loading…" : "Kraken Futures data unavailable.", 15, SignalWidget.TEXT, false);
        else {
            row(futures, "Funding, annualized", signed(perp.hourlyFunding * 24 * 365 * 100), SignalWidget.INK);
            row(futures, "Mark price vs index", String.format(Locale.US, "%+.3f%%", perp.basisPct), SignalWidget.INK);
            row(futures, "Open interest on Kraken", dollars(perp.openInterestUsd), SignalWidget.INK);
            text(futures, "Positive funding means longs pay shorts.", 13, SignalWidget.TEXT, false);
        }

        if (a.rule != null) {
            LinearLayout check = card(content);
            text(check, "Does the trend rule work here?", 18, SignalWidget.INK, true);
            text(check, "Replay of holding only above the 200-day average, last " + a.rule.days + " days, 0.85% cost per fill.", 14, SignalWidget.TEXT, false);
            row(check, "Trend rule return", signed(a.rule.rule), SignalWidget.INK);
            row(check, "Buy and hold return", signed(a.rule.hold), SignalWidget.INK);
            row(check, "Trend rule max drawdown", percent(a.rule.ruleDrawdown), SignalWidget.INK);
            row(check, "Buy and hold max drawdown", percent(a.rule.holdDrawdown), SignalWidget.INK);
            row(check, "Position changes", a.rule.switches + "", SignalWidget.INK);
            text(check, "One short sample. Too few trades to prove an edge.", 13, SignalWidget.AMBER, false);
        }

        LinearLayout size = card(content);
        text(size, "Position size guide", 18, SignalWidget.INK, true);
        double equity = equity(), stop = STOP_ATRS * a.atrPct;
        if (equity <= 0) text(size, "Enter holdings or cash in Portfolio to size a position.", 15, SignalWidget.TEXT, false);
        else {
            row(size, "Portfolio value", dollars(equity), SignalWidget.INK);
            row(size, "Stop distance, 2 × 14-day ATR", percent(stop), SignalWidget.INK);
            row(size, "Largest position for 1% loss at stop", dollars(Research.positionSize(equity, RISK_PCT, stop)), SignalWidget.INK);
            text(size, "Excludes fees and gaps through the stop. No leverage.", 13, SignalWidget.TEXT, false);
        }
    }

    private void renderTechnical(Market.Snapshot market) {
        long now = System.currentTimeMillis();
        boolean live = fourHourCoin == coin && fourHour != null && Technical.current(fourHour.bars, Technical.FOUR_HOURS, now);
        double price = live && fourHour.fetched > market.fetched ? fourHour.price : market.price;
        Technical.Frame week = Technical.frame(Technical.weekly(market.bars), 7 * Research.DAY),
            day = Technical.frame(market.bars, Research.DAY),
            hours = live ? Technical.frame(fourHour.bars, Technical.FOUR_HOURS) : null;
        Technical.Daily d = Technical.daily(market.bars, price);
        String summary = Technical.summary(week, day, hours);
        LinearLayout card = card(content);
        text(card, "Technical read", 18, SignalWidget.INK, true);
        text(card, summary, 27, summary.endsWith("ptrend") ? SignalWidget.GREEN
            : summary.endsWith("owntrend") ? SignalWidget.RED : SignalWidget.AMBER, true);
        frameRow(card, "Weekly", week, "weeks", "Not enough history");
        frameRow(card, "Daily", day, "days", "Not enough history");
        frameRow(card, "4-hour", hours, "candles", fourHourLoading ? "Loading…" : "Unavailable");
        text(card, "Price levels", 15, SignalWidget.INK, true);
        row(card, "Next resistance", levelText(d.resistance, price), SignalWidget.INK);
        row(card, "Next support", levelText(d.support, price), SignalWidget.INK);
        text(card, "Strength", 15, SignalWidget.INK, true);
        row(card, "Trend strength, ADX 14", Math.round(d.adx) + (d.adx >= 25 ? " · strong" : d.adx >= 20 ? " · building" : " · weak"), SignalWidget.INK);
        if (day != null) row(card, "Daily MACD", (day.macd > 0 ? "Above" : "Below") + " signal, " + (day.macdRising ? "improving" : "weakening"), SignalWidget.INK);
        row(card, "Last day's volume", Double.isFinite(d.volumeRatio) ? String.format(Locale.US, "%.1f× 20-day average", d.volumeRatio) : "—", SignalWidget.INK);
        text(card, "Up means price above the 20-period average and that above the 50. Levels are swing highs and lows from the last 180 days. "
            + "This describes the chart now. It has not been tested as a trading signal.", 13, SignalWidget.TEXT, false);
    }

    private void frameRow(LinearLayout root, String label, Technical.Frame f, String unit, String missing) {
        row(root, label, f == null ? missing : f.trend + " · " + f.age + " " + (f.age == 1 ? unit.substring(0, unit.length() - 1) : unit)
            + " · RSI " + Math.round(f.rsi), f == null ? SignalWidget.TEXT : f.trend.equals("Up") ? SignalWidget.GREEN
            : f.trend.equals("Down") ? SignalWidget.RED : SignalWidget.AMBER);
    }

    private static String levelText(double level, double price) {
        return Double.isNaN(level) ? "None in 180 days" : Market.price(level) + " · " + signed(100 * (level / price - 1));
    }

    private void renderPortfolio() {
        text(content, "Portfolio", 29, SignalWidget.INK, true);
        text(content, "Enter coin quantities and cash. They stay on this device.", 15, SignalWidget.TEXT, false);
        LinearLayout inputs = card(content);
        for (int i = 0; i < N; i++) input(inputs, Market.COINS[i] + " quantity", "hold_" + Market.COINS[i]);
        input(inputs, "Cash, USD", "hold_USD");
        button(content, "Calculate risk", () -> {
            View focused = getCurrentFocus();
            if (focused != null) focused.clearFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(content.getWindowToken(), 0);
            renderRisk();
            scroll.post(() -> scroll.smoothScrollTo(0, results.getTop()));
        });
        results = stack();
        content.addView(results);
        renderRisk();
    }

    private void input(LinearLayout root, String label, String key) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(label);
        title.setTextColor(getColor(SignalWidget.TEXT));
        title.setTextSize(15);
        line.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        // Restored text belongs in preferences; generated view IDs can change between instances.
        field.setSaveEnabled(false);
        title.setLabelFor(field.getId());
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setHint("0");
        field.setGravity(Gravity.END);
        field.setMinHeight(dp(48));
        field.setText(Market.prefs(this).getString(key, ""));
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                String value = s.toString().trim();
                if (!value.isEmpty() && amount(value) < 0) { field.setError("Enter a number from 0 to 1 trillion"); return; }
                Market.prefs(DeskActivity.this).edit().putString(key, value).apply();
            }
        });
        line.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(line);
    }

    /** Negative when the text is not a usable amount. */
    private static double amount(String value) {
        try {
            double n = Double.parseDouble(value);
            return n >= 0 && n <= 1e12 ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private double held(String symbol) { return Math.max(0, amount(Market.prefs(this).getString("hold_" + symbol, ""))); }

    private double equity() {
        double total = held("USD");
        for (int i = 0; i < N; i++) {
            double quantity = held(Market.COINS[i]);
            if (quantity > 0 && markets[i] == null) return 0;
            if (quantity > 0) total += quantity * markets[i].price;
        }
        return total;
    }

    private void renderRisk() {
        results.removeAllViews();
        renderStatus(results);
        double[] values = new double[N];
        double cash = held("USD");
        boolean any = false;
        for (int i = 0; i < N; i++) {
            double quantity = held(Market.COINS[i]);
            if (quantity <= 0) continue;
            any = true;
            if (markets[i] == null || assets[i] == null) {
                text(results, (loading ? "Loading " : "Risk not calculated. Missing history for ") + Market.COINS[i] + ".", 15, SignalWidget.AMBER, false);
                return;
            }
            values[i] = quantity * markets[i].price;
        }
        if (!any) {
            text(results, "Add at least one coin to see portfolio risk.", 15, SignalWidget.TEXT, false);
            return;
        }
        Research.Portfolio p = Research.portfolio(values, cash, series());
        if (p == null) {
            text(results, "Risk not calculated. Current BTC history is required.", 15, SignalWidget.AMBER, false);
            return;
        }
        LinearLayout risk = card(results);
        text(risk, "Portfolio risk", 18, SignalWidget.INK, true);
        text(risk, dollars(p.total), 31, SignalWidget.INK, true);
        row(risk, "1-day value at risk, 95%", loss(p, p.var95), SignalWidget.INK);
        row(risk, "1-day expected shortfall, 95%", loss(p, p.es95), SignalWidget.INK);
        row(risk, "Annualized volatility", percent(p.vol), SignalWidget.INK);
        row(risk, "Beta to BTC", number(p.beta), SignalWidget.INK);
        row(risk, "Diversification ratio", number(p.diversification), SignalWidget.INK);
        text(risk, "Applies today's weights to the last 365 daily returns. A ratio near 1 means little diversification.", 13, SignalWidget.TEXT, false);

        LinearLayout stress = card(results);
        text(stress, "Stress tests", 18, SignalWidget.INK, true);
        row(stress, "BTC falls 20%, others follow beta", signedDollars(-.2 * p.beta * p.total), SignalWidget.RED);
        row(stress, "Every coin falls 30%", signedDollars(-.3 * (p.total - cash)), SignalWidget.RED);
        row(stress, "Worst day of the last year", signedDollars(p.worstDay / 100 * p.total), SignalWidget.RED);
        row(stress, "Worst drawdown of the last year", loss(p, p.maxDrawdown), SignalWidget.RED);

        LinearLayout mix = card(results);
        text(mix, "Where the risk comes from", 18, SignalWidget.INK, true);
        for (int i = 0; i < N; i++) if (values[i] > 0)
            row(mix, Market.COINS[i] + "\n" + dollars(values[i]) + " · weight " + percent(100 * p.weight[i])
                + "\nEqual-volatility weight " + percent(100 * p.inverseVol[i]), percent(100 * p.riskShare[i]) + " of risk", SignalWidget.INK);
        if (cash > 0) row(mix, "Cash", percent(100 * cash / p.total) + " weight", SignalWidget.INK);
        text(mix, "Equal-volatility weights are a reference for comparison, not advice to rebalance.", 13, SignalWidget.TEXT, false);
    }

    private void bullets(LinearLayout root, String title, List<String> lines, int color) {
        text(root, title, 15, color, true);
        text(root, lines.isEmpty() ? "None" : "• " + String.join("\n• ", lines), 15, SignalWidget.TEXT, false);
    }

    private void row(LinearLayout root, String label, String value, int color) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(5), 0, dp(5));
        TextView left = new TextView(this), right = new TextView(this);
        left.setText(label);
        left.setTextSize(15);
        left.setTextColor(getColor(SignalWidget.TEXT));
        right.setText(value);
        right.setTextSize(15);
        right.setTextColor(getColor(color));
        right.setGravity(Gravity.END);
        if (getResources().getConfiguration().fontScale > 1.3f) {
            // Large text needs the full width, so the value goes under its label.
            line.setOrientation(LinearLayout.VERTICAL);
            line.setGravity(Gravity.START);
            line.addView(left);
            line.addView(right);
        } else {
            line.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.setMarginStart(dp(12));
            line.addView(right, params);
        }
        root.addView(line);
    }

    private static int tone(String label) {
        return label.equals("Constructive") || label.equals("Risk-on") ? SignalWidget.GREEN
            : label.equals("Defensive") || label.equals("Risk-off") ? SignalWidget.RED : SignalWidget.AMBER;
    }

    private static String loss(Research.Portfolio p, double pct) { return dollars(p.total * pct / 100) + " · " + percent(pct); }
    private static String signed(double n) { return Double.isFinite(n) ? String.format(Locale.US, "%+.1f%%", n) : "—"; }
    private static String percent(double n) { return Double.isFinite(n) ? String.format(Locale.US, "%.1f%%", n) : "—"; }
    private static String number(double n) { return Double.isFinite(n) ? String.format(Locale.US, "%.2f", n) : "—"; }
    private static String dollars(double n) { return Double.isFinite(n) ? String.format(Locale.US, "$%,.0f", n) : "—"; }
    private static String signedDollars(double n) { return Double.isFinite(n) ? (n < 0 ? "−" : "+") + dollars(Math.abs(n)) : "—"; }
}
