package app.signals.cryptodesk;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

/** View builders shared by the native screens. */
abstract class DeskScreen extends Activity {
    static final int BACKGROUND = R.color.paper;
    static final int PANEL = R.color.card;

    static final String[] TABS = {"Markets", "Research", "Portfolio", "Forecasts"};
    final TextView[] tabs = new TextView[TABS.length];

    abstract void open(int index);

    final LinearLayout tabBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(getColor(PANEL));
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            TextView item = new TextView(this);
            item.setText(TABS[i]);
            item.setMaxLines(1);
            item.setPadding(dp(4), 0, dp(4), 0);
            // Four labels share the width, so their growth stops at 115% to keep words whole.
            item.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14 * Math.min(1.15f, getResources().getConfiguration().fontScale));
            item.setGravity(Gravity.CENTER);
            item.setOnClickListener(v -> open(index));
            tabs[i] = item;
            bar.addView(item, new LinearLayout.LayoutParams(0, dp(56), 1));
        }
        return bar;
    }

    final void selectTab(int selected) {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setSelected(i == selected);
            tabs[i].setTextColor(getColor(i == selected ? SignalWidget.GREEN : SignalWidget.TEXT));
        }
    }

    /** Side space that keeps content at most 680dp wide and centred on tablets and foldables. */
    static int gutter(Activity activity) {
        float spare = activity.getResources().getConfiguration().screenWidthDp - 680;
        return Math.round(Math.max(0, spare / 2) * activity.getResources().getDisplayMetrics().density);
    }

    final int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    final LinearLayout stack() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    final LinearLayout card(LinearLayout root) {
        LinearLayout card = stack();
        card.setPadding(dp(14), dp(10), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(PANEL));
        bg.setCornerRadius(dp(4));
        bg.setStroke(dp(1), getColor(SignalWidget.RULE));
        card.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(8), 0, dp(12));
        root.addView(card, params);
        return card;
    }

    final TextView text(LinearLayout root, String label, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(getColor(color));
        view.setTextSize(size);
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(bold && size >= 18 && size != 27 && size != 31);
        if (bold) view.setTypeface(Typeface.SERIF, Typeface.BOLD);
        view.setPadding(0, dp(4), 0, dp(5));
        root.addView(view);
        return view;
    }

    final Spinner picker(LinearLayout root, String label, String[] options, int selected) {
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

    final void button(LinearLayout root, String title, Runnable onClick) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setOnClickListener(view -> onClick.run());
        root.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }

    static AdapterView.OnItemSelectedListener listener(Runnable task) {
        return new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { task.run(); }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
    }
}
