package app.signals.cryptodesk;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class ForecastActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(12, 19, 28);
    private static final int PANEL = Color.rgb(23, 36, 50);
    private static final int FOUR_HOUR_FRAME = 2;
    private static final long FRESH_MS = 6 * 60_000L;
    private static final String SWAP_URL = "https://app.uniswap.org/swap";
    private static final DateTimeFormatter UTC =
        DateTimeFormatter.ofPattern("MMM d, HH:mm 'UTC'", Locale.getDefault()).withZone(ZoneOffset.UTC);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            renderForecasts();
            if (!loading) refresh();
            handler.postDelayed(this, 60_000L);
        }
    };

    private Spinner coin, fee;
    private TextView price, marketStatus, ohlc, outcome24, outcome72;
    private CandleChart chart;
    private Market.Snapshot asset, bitcoin;
    private Future<?> request;
    private int requestId, currentCoin = -1;
    private boolean loading;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACKGROUND);
        LinearLayout root = stack();
        scroll.addView(root);
        scroll.setFillViewport(true);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            root.setPadding(dp(20) + insets.getSystemWindowInsetLeft(), dp(12) + insets.getSystemWindowInsetTop(),
                dp(20) + insets.getSystemWindowInsetRight(), dp(24) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(scroll);

        text(root, "Quant Signal Desk", 29, Color.WHITE, true);
        coin = picker(root, "USD spot pair", Market.COINS,
            Math.max(0, Math.min(Market.COINS.length - 1,
                Market.prefs(this).getInt("native_pair", Market.coin(this)))));
        LinearLayout marketPanel = card(root);
        text(marketPanel, "Kraken · 4H candlesticks", 17, Color.WHITE, true);
        price = text(marketPanel, "—", 31, Color.WHITE, true);
        marketStatus = text(marketPanel, "Loading Kraken data…", 13, SignalWidget.TEXT, false);
        ohlc = new TextView(this);
        ohlc.setTextColor(SignalWidget.TEXT);
        ohlc.setTextSize(13);
        chart = new CandleChart(this, this::inspect);
        marketPanel.addView(chart, new LinearLayout.LayoutParams(-1, dp(208)));
        marketPanel.addView(ohlc);
        button(marketPanel, "Refresh chart", this::refresh);

        text(root, "Paper forecasts", 22, Color.WHITE, true);
        text(root, "Dashboard action · Hold", 15, SignalWidget.AMBER, true);
        fee = picker(root, "Kraken taker fee per fill", new String[]{"80 bp · entry tier", "38 bp · lower tier"},
            Market.prefs(this).getInt("native_fee", 80) == 38 ? 1 : 0);
        outcome24 = forecastCard(root, "24-hour hold");
        outcome72 = forecastCard(root, "72-hour hold");

        LinearLayout swapPanel = card(root);
        text(swapPanel, "Wallet and swaps", 19, Color.WHITE, true);
        text(swapPanel, "Connect your self-custody wallet in Uniswap. Choose a network and tokens there, review fees and approve the swap in your wallet.", 14, SignalWidget.TEXT, false);
        button(swapPanel, "Connect wallet and swap ↗", () -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SWAP_URL))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
            } catch (ActivityNotFoundException error) {
                Toast.makeText(this, "Install a browser or wallet to open Uniswap.", Toast.LENGTH_LONG).show();
            }
        });
        button(root, "Home-screen widget settings", () -> startActivity(new Intent(this, MainActivity.class)));

        coin.setOnItemSelectedListener(listener(() -> {
            int index = coin.getSelectedItemPosition();
            Market.prefs(this).edit().putInt("native_pair", index).apply();
            if (index != currentCoin) refresh();
        }));
        fee.setOnItemSelectedListener(listener(() -> {
            Market.prefs(this).edit().putInt("native_fee", selectedFee()).apply();
            renderForecasts();
        }));
    }

    @Override protected void onResume() {
        super.onResume();
        if (!loading) refresh();
        handler.postDelayed(tick, 60_000L);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        requestId++;
        if (request != null) request.cancel(true);
        io.shutdownNow();
        super.onDestroy();
    }

    private void refresh() {
        int selected = coin.getSelectedItemPosition();
        if (selected < 0 || isDestroyed()) return;
        if (loading && selected == currentCoin) return;
        if (request != null) request.cancel(true);
        if (selected != currentCoin) {
            asset = Market.cached(this, selected, FOUR_HOUR_FRAME);
            bitcoin = selected == 0 ? asset : Market.cached(this, 0, FOUR_HOUR_FRAME);
            chart.update(Collections.emptyList());
        }
        currentCoin = selected;
        int generation = ++requestId;
        loading = true;
        renderMarket("Refreshing Kraken…");
        renderForecasts();

        request = io.submit(() -> {
            Market.Snapshot latestAsset = null, latestBtc = null;
            try {
                latestAsset = Market.fetch(getApplicationContext(), selected, FOUR_HOUR_FRAME);
            } catch (Exception ignored) {
                // Keep the chart available from its last snapshot during a feed failure.
            }
            if (Thread.currentThread().isInterrupted()) return;
            if (latestAsset != null) {
                try {
                    latestBtc = selected == 0 ? latestAsset : Market.fetch(getApplicationContext(), 0, FOUR_HOUR_FRAME);
                } catch (Exception ignored) {
                    // Asset price and chart can still update when the benchmark is unavailable.
                }
            }
            Market.Snapshot fetchedAsset = latestAsset, fetchedBtc = latestBtc;
            runOnUiThread(() -> {
                if (generation != requestId || isDestroyed()) return;
                loading = false;
                if (fetchedAsset != null) asset = fetchedAsset;
                if (fetchedBtc != null) bitcoin = fetchedBtc;
                renderMarket(fetchedAsset == null ? "Refresh failed" : "Updated");
                renderForecasts();
            });
        });
    }

    private void renderMarket(String status) {
        price.setText(asset == null ? "—" : Market.COINS[currentCoin] + " " + Market.price(asset.price));
        marketStatus.setText(asset == null ? status : status + " · Last price " + timestamp(asset.fetched / 1000));
        chart.update(asset == null ? Collections.emptyList() : asset.bars);
    }

    private void renderForecasts() {
        long now = System.currentTimeMillis();
        if (!fresh(asset, now) || !fresh(bitcoin, now)) {
            String status = loading ? "Waiting for fresh Kraken data…" : "Hold · Fresh asset and BTC data required.";
            outcome24.setText(status);
            outcome72.setText(status);
            return;
        }
        show(outcome24, PaperForecast.estimate(asset.bars, bitcoin.bars, now, 24, selectedFee()));
        show(outcome72, PaperForecast.estimate(asset.bars, bitcoin.bars, now, 72, selectedFee()));
    }

    private static boolean fresh(Market.Snapshot snapshot, long now) {
        return snapshot != null && snapshot.fetched > 0 && snapshot.fetched <= now &&
            now - snapshot.fetched <= FRESH_MS;
    }

    private void inspect(SignalMath.Bar bar) {
        ohlc.setText(bar == null ? "Closed candles appear after the first update." :
            timestamp(bar.time) + " · Candle open\nO " + Market.price(bar.open) +
            "   H " + Market.price(bar.high) + "\nL " + Market.price(bar.low) + "   C " + Market.price(bar.close));
    }

    private void show(TextView target, PaperForecast.Result view) {
        if (view == null) {
            target.setText("Hold · Missing, stale, or incomplete candles.");
            return;
        }
        target.setText("Paper " + view.side + " · " + signed(view.gross) + " underlying\n" +
            signed(view.longNet) + " long net   /   " + signed(view.shortNet) + " short net\n" +
            view.reason + "\nEntry " + timestamp(view.entry) + "\nExit " + timestamp(view.exit));
    }

    private static String signed(double n) { return String.format(Locale.getDefault(), "%+.2f%%", n); }
    private static String timestamp(long sec) { return UTC.format(Instant.ofEpochSecond(sec)); }
    private int selectedFee() { return fee.getSelectedItemPosition() == 1 ? 38 : 80; }
    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout stack() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout card(LinearLayout root) {
        LinearLayout card = stack();
        card.setPadding(dp(14), dp(10), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PANEL);
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(8), 0, dp(12));
        root.addView(card, params);
        return card;
    }

    private TextView forecastCard(LinearLayout root, String title) {
        LinearLayout card = card(root);
        text(card, title, 18, Color.WHITE, true);
        return text(card, "Waiting for Kraken…", 15, SignalWidget.TEXT, false);
    }

    private TextView text(LinearLayout root, String label, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        view.setPadding(0, dp(4), 0, dp(5));
        root.addView(view);
        return view;
    }

    private Spinner picker(LinearLayout root, String label, String[] options, int selected) {
        TextView title = text(root, label, 14, SignalWidget.TEXT, false);
        Spinner picker = new Spinner(this);
        picker.setId(View.generateViewId());
        title.setLabelFor(picker.getId());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(adapter);
        picker.setSelection(selected);
        root.addView(picker, new LinearLayout.LayoutParams(-1, dp(48)));
        return picker;
    }

    private void button(LinearLayout root, String title, Runnable onClick) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setOnClickListener(view -> onClick.run());
        root.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }

    private static AdapterView.OnItemSelectedListener listener(Runnable task) {
        return new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { task.run(); }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
    }
}
