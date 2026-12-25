package app.signals.cryptodesk;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;

final class Market {
 static final String[] COINS={"BTC","ETH","SOL","XRP","ADA","LINK","DOGE","AVAX"};
 static final String[] PAIRS={"XBTUSD","ETHUSD","SOLUSD","XRPUSD","ADAUSD","LINKUSD","DOGEUSD","AVAXUSD"};
 static final int[] FRAMES={15,60,240,1440};
 static final String[] LABELS={"15M","1H","4H","1D"};
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("crypto_desk",Context.MODE_PRIVATE);}
 static int coin(Context c){return safe(prefs(c).getInt("coin",0),COINS.length,0);}
 static int frame(Context c){return safe(prefs(c).getInt("frame",1),FRAMES.length,1);}
 private static int safe(int v,int length,int fallback){return v>=0&&v<length?v:fallback;}
 static String key(int coin,int frame){return "snapshot_"+coin+"_"+frame;}
 static String price(double p){NumberFormat f=NumberFormat.getCurrencyInstance(Locale.US);f.setMaximumFractionDigits(p<1?5:2);return f.format(p);}
 static class Snapshot {
  final List<SignalMath.Bar> bars;
  final double price;
  final long fetched;
  Snapshot(List<SignalMath.Bar> b,double p,long t){bars=b;price=p;fetched=t;}
 }
 static Snapshot parse(String data,long fetched) throws JSONException{return parse(data,fetched,160);}
 static Snapshot parse(String data,long fetched,int limit) throws JSONException{
  JSONObject j=new JSONObject(data);if(j.getJSONArray("error").length()>0)throw new JSONException("Exchange returned an error");
  JSONObject r=j.getJSONObject("result");Iterator<String> keys=r.keys();JSONArray rows=null;
  while(keys.hasNext()){String k=keys.next();if(!"last".equals(k)){rows=r.optJSONArray(k);break;}}
  if(rows==null||rows.length()<61)throw new JSONException("Insufficient data");
  double price=rows.getJSONArray(rows.length()-1).getDouble(4);
  if(!(price>0)||!Double.isFinite(price))throw new JSONException("Invalid price");
  List<SignalMath.Bar> a=new ArrayList<>();
  for(int i=Math.max(0,rows.length()-limit);i<rows.length()-1;i++){
   JSONArray b=rows.getJSONArray(i);
   double o=b.getDouble(1),h=b.getDouble(2),l=b.getDouble(3),c=b.getDouble(4),v=b.getDouble(6);
   if(!Double.isFinite(o)||!Double.isFinite(h)||!Double.isFinite(l)||!Double.isFinite(c)||!Double.isFinite(v)||l<=0||v<0||h<Math.max(o,c)||l>Math.min(o,c))throw new JSONException("Invalid candle");
   a.add(new SignalMath.Bar(b.getLong(0),o,h,l,c,v));
  }
  return new Snapshot(a,price,fetched);
 }
 static Snapshot cached(Context c,int coin,int frame){return cached(c,coin,frame,160);}
 static Snapshot cached(Context c,int coin,int frame,int limit){
  SharedPreferences p=prefs(c);String k=key(coin,frame),s=p.getString(k,null);
  try{return s==null?null:parse(s,p.getLong(k+"_time",0),limit);}catch(JSONException ex){return null;}
 }
 static Snapshot fetch(Context c,int coin,int frame) throws IOException,JSONException{return fetch(c,coin,frame,160);}
 static Snapshot fetch(Context c,int coin,int frame,int limit) throws IOException,JSONException{
  String raw=get("https://api.kraken.com/0/public/OHLC?pair="+PAIRS[coin]+"&interval="+FRAMES[frame]);long now=System.currentTimeMillis();
  Snapshot s=parse(raw,now,limit);String k=key(coin,frame);
  prefs(c).edit().putString(k,raw).putLong(k+"_time",now).apply();return s;
 }
 static class Perp {
  final double hourlyFunding,openInterestUsd,basisPct;
  Perp(double f,double oi,double b){hourlyFunding=f;openInterestUsd=oi;basisPct=b;}
 }
 /** One entry per coin; null where Kraken Futures has no usable, active perpetual. */
 static Perp[] perps() throws IOException,JSONException{
  JSONArray rows=new JSONObject(get("https://futures.kraken.com/derivatives/api/v3/tickers")).getJSONArray("tickers");
  Perp[] out=new Perp[COINS.length];
  for(int i=0;i<rows.length();i++){
   JSONObject t=rows.getJSONObject(i);
   for(int k=0;k<PAIRS.length;k++)if(("PF_"+PAIRS[k]).equals(t.optString("symbol"))&&!t.optBoolean("suspended")){
    double f=t.optDouble("relativeFundingRate"),mark=t.optDouble("markPrice"),index=t.optDouble("indexPrice"),oi=t.optDouble("openInterest");
    if(Double.isFinite(f)&&mark>0&&index>0&&oi>=0)out[k]=new Perp(f,oi*mark,100*(mark/index-1));
   }
  }
  return out;
 }
 private static String get(String address) throws IOException{
  long start=android.os.SystemClock.elapsedRealtime();
  HttpsURLConnection h=(HttpsURLConnection)new URL(address).openConnection();
  h.setConnectTimeout(2800); h.setReadTimeout(2800); h.setInstanceFollowRedirects(false);
  h.setRequestProperty("Accept","application/json");
  try{
   if(h.getResponseCode()!=200)throw new IOException("Market feed offline");
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();
   try(InputStream in=h.getInputStream()){
    byte[] block=new byte[4096];for(int n;(n=in.read(block))!=-1;){
     if(bytes.size()+n>320_000||android.os.SystemClock.elapsedRealtime()-start>6500)throw new IOException("Market response too large or too slow");
     bytes.write(block,0,n);
    }
   }
   return new String(bytes.toByteArray(),StandardCharsets.UTF_8);
  }finally{h.disconnect();}
 }
}
