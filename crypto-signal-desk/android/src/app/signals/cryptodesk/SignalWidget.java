package app.signals.cryptodesk;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SignalWidget extends AppWidgetProvider {
 static final String REFRESH="app.signals.cryptodesk.REFRESH";
 static final int INK=R.color.ink, TEXT=R.color.text, GREEN=R.color.green, RED=R.color.red, AMBER=R.color.amber, RULE=R.color.rule;
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private static final AtomicBoolean RUNNING=new AtomicBoolean();
 static int[] ids(Context c){return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,SignalWidget.class));}
 static Intent refreshIntent(Context c){return new Intent(c,SignalWidget.class).setAction(REFRESH);}
 @Override public void onReceive(Context c,Intent i){
  if(REFRESH.equals(i.getAction())){update(c,ids(c));return;}
  super.onReceive(c,i);
 }
 @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){update(c,ids);}
 private void update(Context context,int[] ids){
  if(ids.length==0)return;
  Context c=context.getApplicationContext();
  if(!RUNNING.compareAndSet(false,true))return;
  final PendingResult finish=goAsync();
  IO.execute(()->{
   int coin=Market.coin(c), frame=Market.frame(c);
   try{
    Market.Snapshot cached=Market.cached(c,coin,frame);
    render(c,ids,coin,frame,cached,cached==null?"Loading market data…":null);
    try{Market.Snapshot s=Market.fetch(c,coin,frame);if(coin==Market.coin(c)&&frame==Market.frame(c))render(c,ids(c),coin,frame,s,null);}
    catch(Exception e){if(coin==Market.coin(c)&&frame==Market.frame(c))render(c,ids(c),coin,frame,cached,cached==null?"Market data unavailable":"Offline · last saved price");}
   } finally {
    RUNNING.set(false);
    if(coin!=Market.coin(c)||frame!=Market.frame(c))c.sendBroadcast(refreshIntent(c));
    if(finish!=null)finish.finish();
   }
  });
 }
 static void paintSettingsChange(Context c){int[] ids=ids(c);if(ids.length!=0){int coin=Market.coin(c),time=Market.frame(c);render(c,ids,coin,time,Market.cached(c,coin,time),null);c.sendBroadcast(refreshIntent(c));}}
 private static void render(Context c,int[] ids,int coin,int frame,Market.Snapshot s,String error){
  if(ids.length==0)return;
  RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);
  final int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
  v.setOnClickPendingIntent(R.id.refresh,PendingIntent.getBroadcast(c,1,refreshIntent(c),flags));
  v.setOnClickPendingIntent(R.id.settings,PendingIntent.getActivity(c,2,new Intent(c,MainActivity.class),flags));
  v.setOnClickPendingIntent(R.id.body,PendingIntent.getActivity(c,3,new Intent(c,ForecastActivity.class),flags));
  v.setOnClickPendingIntent(R.id.pair,PendingIntent.getActivity(c,3,new Intent(c,ForecastActivity.class),flags));
  v.setTextViewText(R.id.pair,Market.COINS[coin]+" · "+Market.LABELS[frame]);
  long now=System.currentTimeMillis();
  if(s==null){
   v.setTextViewText(R.id.price,"—");
   v.setTextViewText(R.id.setup,error==null?"Waiting for data":error);
   v.setTextViewText(R.id.stamp,"Kraken · tap ↻ to refresh");
   v.setImageViewBitmap(R.id.chart,null);
  }else{
   v.setTextViewText(R.id.price,Market.price(s.price));
   boolean stale=s.fetched<=0||s.fetched>now||now-s.fetched>45*60_000L;
   String label=error!=null?error:stale?"Saved snapshot":SignalMath.setup(s.bars,Market.FRAMES[frame],now);
   v.setTextViewText(R.id.setup,label);
   int color=label.startsWith("Bullish")?GREEN:label.startsWith("Bearish")?RED:stale||error!=null||(label.startsWith("Stale")||label.startsWith("Invalid"))?AMBER:TEXT;
   // Android 12+ keeps both versions, so the placed widget follows dark mode without a refresh.
   boolean both=Build.VERSION.SDK_INT>=31;
   if(both)v.setColor(R.id.setup,"setTextColor",color);else v.setTextColor(R.id.setup,c.getColor(color));
   SimpleDateFormat f=new SimpleDateFormat("MMM d, HH:mm",Locale.getDefault());f.setTimeZone(TimeZone.getTimeZone("UTC"));
   v.setTextViewText(R.id.stamp,"Kraken · "+f.format(new Date(s.fetched))+" UTC");
   if(both)v.setIcon(R.id.chart,"setImageIcon",Icon.createWithBitmap(draw(themed(c,false),s.bars)),Icon.createWithBitmap(draw(themed(c,true),s.bars)));
   else v.setImageViewBitmap(R.id.chart,draw(c,s.bars));
  }
  AppWidgetManager.getInstance(c).updateAppWidget(ids,v);
 }
 private static Context themed(Context c,boolean night){
  Configuration config=new Configuration(c.getResources().getConfiguration());
  config.uiMode=config.uiMode&~Configuration.UI_MODE_NIGHT_MASK|(night?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
  return c.createConfigurationContext(config);
 }
 private static Bitmap draw(Context c,List<SignalMath.Bar> b){
  int w=236,h=115,n=Math.min(24,b.size()),start=b.size()-n;
  Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(bmp);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  double lo=Double.MAX_VALUE,hi=-Double.MAX_VALUE;
  for(int i=start;i<b.size();i++){lo=Math.min(lo,b.get(i).low);hi=Math.max(hi,b.get(i).high);}
  double span=hi>lo?hi-lo:Math.max(hi*.001,.000001);
  p.setStrokeWidth(1);p.setColor(c.getColor(RULE));canvas.drawLine(4,h/3f,w-4,h/3f,p);canvas.drawLine(4,2*h/3f,w-4,2*h/3f,p);
  float step=(w-10f)/Math.max(n,1), half=step*.29f;
  for(int i=start;i<b.size();i++){
   SignalMath.Bar row=b.get(i);float x=5+(i-start+.5f)*step;
   p.setColor(c.getColor(row.close>=row.open?GREEN:RED));p.setStrokeWidth(1.25f);
   canvas.drawLine(x,y(row.high,lo,span,h),x,y(row.low,lo,span,h),p);
   float y0=y(row.open,lo,span,h),y1=y(row.close,lo,span,h);
   canvas.drawRect(x-half,Math.min(y0,y1),x+half,Math.max(y0,y1)+1,p);
  }
  return bmp;
 }
 private static float y(double p,double lo,double span,int h){return 6+(h-12)*(1-(float)((p-lo)/span));}
}
