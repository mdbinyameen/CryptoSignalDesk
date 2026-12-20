package app.signals.cryptodesk;
import java.util.List;

final class SignalMath {
    static class Bar {
        final long time;
        final double open, high, low, close, volume;
        Bar(long t,double o,double h,double l,double c,double v) {time=t;open=o;high=h;low=l;close=c;volume=v;}
    }
    static String setup(List<Bar> b,int minutes,long now) {
        int n=b.size(); if(n<60) return "Insufficient history";
        Bar last=b.get(n-1);
        long closedAt=(last.time+minutes*60L)*1000L;
        if (now-closedAt>minutes*60_000L+180_000L || now<last.time*1000L-120_000L) return "Stale candle";
        double high=-Double.MAX_VALUE,low=Double.MAX_VALUE,volume=0;
        for(int i=n-21;i<n-1;i++){Bar x=b.get(i);high=Math.max(high,x.high);low=Math.min(low,x.low);volume+=x.volume;}
        double fast=b.get(0).close,slow=fast;
        for(int i=1;i<n;i++){double c=b.get(i).close;fast+=(c-fast)*2/21;slow+=(c-slow)*2/51;}
        double gains=0,loss=0;
        for(int i=n-14;i<n;i++){double d=b.get(i).close-b.get(i-1).close;gains+=Math.max(d,0);loss+=Math.max(-d,0);}
        double rsi=gains==0&&loss==0?50:loss==0?100:100-100/(1+gains/loss);
        boolean vol=volume>0&&last.volume>=1.5*(volume/20);
        if(last.close>high&&fast>slow&&vol&&rsi>=50&&rsi<=75)return "Bullish chart match";
        if(last.close<low&&fast<slow&&vol&&rsi<=50&&rsi>=25)return "Bearish chart match";
        return "No chart match";
    }
}
