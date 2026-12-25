package app.signals.cryptodesk;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;

/** View builders shared by the native screens. */
abstract class DeskScreen extends Activity {
    static final int BACKGROUND = Color.rgb(12, 19, 28);
    static final int PANEL = Color.rgb(23, 36, 50);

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
        bg.setColor(PANEL);
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(8), 0, dp(12));
        root.addView(card, params);
        return card;
    }

    final TextView text(LinearLayout root, String label, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(null, Typeface.BOLD);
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
