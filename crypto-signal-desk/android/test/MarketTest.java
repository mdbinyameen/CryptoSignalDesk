package app.signals.cryptodesk;
import java.nio.file.*;
import java.util.*;
final class MarketTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
 public static void main(String[] args)throws Exception{
  long time=System.currentTimeMillis();long candles=(time/3600000)*3600-80*3600;
  List<SignalMath.Bar> bars=new ArrayList<>();
  for(int i=0;i<80;i++){double q=100+Math.sin(i*2)*2+i*.012;bars.add(new SignalMath.Bar(candles+i*3600,q,q+.3+(i==79?4:0),q-.3,q+(i==79?4:0),i==79?300:100));}
  check(SignalMath.setup(bars,60,time).equals("Bullish chart match"),"synthetic breakout");
  check(SignalMath.setup(bars,60,time+10800000).equals("Stale candle"),"stale candle");
  check(SignalMath.setup(bars.subList(0,20),60,time).equals("Insufficient history"),"missing history");
  Market.Snapshot sample=Market.parse(Files.readString(Path.of(args[0])),time);
  check(sample.bars.size()==159,"unfinished candle excluded");
  check(sample.price>0&&sample.bars.get(158).time<time/1000,"live Kraken parse");
  check(Market.price(0.00615).endsWith("0.00615"),"sub-dollar display");
  System.out.println("Live Kraken response parsed; closed-candle setup, freshness and price formatting passed.");
 }
}
