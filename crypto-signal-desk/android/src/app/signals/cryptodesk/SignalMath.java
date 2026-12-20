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
        long step=minutes*60L;
        if(step<=0) return "Invalid candle series";
        for(int i=0;i<n;i++){
            Bar x=b.get(i);
            if(x==null||x.time<0||x.time%step!=0||(i>0&&x.time-b.get(i-1).time!=step)
                ||!Double.isFinite(x.open)||!Double.isFinite(x.high)||!Double.isFinite(x.low)
                ||!Double.isFinite(x.close)||!Double.isFinite(x.volume)||x.low<=0||x.volume<0
                ||x.high<Math.max(x.open,x.close)||x.low>Math.min(x.open,x.close)) return "Invalid candle series";
        }
        Bar last=b.get(n-1);
        if(last.time!=(now/1000L/step)*step-step) return "Stale candle";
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
