package app.signals.cryptodesk;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Activity {
 private int dp(float n){return Math.round(getResources().getDisplayMetrics().density*n);}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().setStatusBarColor(getColor(DeskScreen.BACKGROUND));
  getWindow().setNavigationBarColor(getColor(DeskScreen.BACKGROUND));
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(getColor(DeskScreen.BACKGROUND));
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(22),dp(20),dp(22),dp(20));
  sc.setOnApplyWindowInsetsListener((v,insets)->{root.setPadding(dp(22)+Math.max(DeskScreen.gutter(this),insets.getSystemWindowInsetLeft()),dp(20)+insets.getSystemWindowInsetTop(),dp(22)+Math.max(DeskScreen.gutter(this),insets.getSystemWindowInsetRight()),dp(20)+insets.getSystemWindowInsetBottom());return insets;});
  sc.addView(root);setContentView(sc);
  text(root,"MARKET RESEARCH / SPOT USD",13,SignalWidget.GREEN);
  text(root,"Quant Signal Desk",30,SignalWidget.INK);
  text(root,"Home-screen snapshot",19,SignalWidget.INK);
  text(root,"Choose a coin and timeframe for the widget. Tap the candlesticks in the widget to open the native forecast screen.",16,SignalWidget.TEXT);
  TextView cl=text(root,"Coin",15,SignalWidget.TEXT);
  Spinner coin=new Spinner(this);coin.setId(View.generateViewId());cl.setLabelFor(coin.getId());root.addView(coin,new LinearLayout.LayoutParams(-1,dp(48)));
  setItems(coin,Market.COINS,Market.coin(this));
  TextView fl=text(root,"Timeframe",15,SignalWidget.TEXT);
  Spinner frame=new Spinner(this);frame.setId(View.generateViewId());fl.setLabelFor(frame.getId());root.addView(frame,new LinearLayout.LayoutParams(-1,dp(48)));
  setItems(frame,new String[]{"15 minutes","1 hour","4 hours","1 day"},Market.frame(this));
  TextView status=text(root,"Settings apply to all copies of this widget.",15,SignalWidget.TEXT);
  Runnable save=()->{Market.prefs(this).edit().putInt("coin",coin.getSelectedItemPosition()).putInt("frame",frame.getSelectedItemPosition()).apply();SignalWidget.paintSettingsChange(this);};
  button(root,"Save widget settings",()->{save.run();status.setText("Saved. The widget will fetch the selected market.");});
  button(root,"Add to home screen",()->{
    save.run();
    AppWidgetManager m=AppWidgetManager.getInstance(this);
    if(m.isRequestPinAppWidgetSupported()&&m.requestPinAppWidget(new ComponentName(this,SignalWidget.class),null,null))status.setText("Confirm the widget in your launcher.");
    else status.setText("Touch and hold an empty spot on your home screen, tap Widgets, and choose Quant Signal Desk.");
  });
  button(root,"Back to forecasts",this::finish);
  text(root,"Prices come from Kraken. The widget uses fixed starter rules on closed candles; it does not copy edits you made in the web dashboard. Android controls automatic refresh timing. Tap ↻ to refresh on demand. No trade execution, X feed, or alerts in the widget.",14,SignalWidget.TEXT);
 }
 private void setItems(Spinner s,String[] values,int selection){
  ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
  a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(selection);
 }
 private TextView text(LinearLayout l,String s,int size,int color){
  TextView v=new TextView(this);v.setText(s);v.setTextColor(getColor(color));v.setTextSize(size);if(size>=19)v.setTypeface(android.graphics.Typeface.SERIF,android.graphics.Typeface.BOLD);v.setPadding(0,dp(6),0,dp(7));l.addView(v);return v;
 }
 private void button(LinearLayout l,String label,Runnable click){
  Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->click.run());l.addView(b,new LinearLayout.LayoutParams(-1,-2));
 }
}
