package app.signals.cryptodesk;

import java.util.ArrayList;
import java.util.List;

final class SignalMathTest {
    static void expect(String expected,List<SignalMath.Bar> bars,long now){
        String actual=SignalMath.setup(bars,60,now);
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    public static void main(String[] args){
        long closeAt=1000L*3600L*1000L;
        List<SignalMath.Bar> bars=new ArrayList<>();
        for(int i=0;i<80;i++){
            double q=100+Math.sin(i*2)*2+i*.012,delta=i==79?4:0;
            bars.add(new SignalMath.Bar((1000L-80+i)*3600L,q,q+.3+delta,q-.3,q+delta,i==79?300:100));
        }
        expect("Bullish chart match",bars,closeAt);
        expect("Stale candle",bars,closeAt-1);
        expect("Stale candle",bars,closeAt+3600000L);
        List<SignalMath.Bar> gap=new ArrayList<>(bars);
        gap.remove(40);
        expect("Invalid candle series",gap,closeAt);
        List<SignalMath.Bar> duplicate=new ArrayList<>(bars);
        duplicate.set(40,duplicate.get(39));
        expect("Invalid candle series",duplicate,closeAt);
        List<SignalMath.Bar> bad=new ArrayList<>(bars);
        SignalMath.Bar b=bad.get(79);
        bad.set(79,new SignalMath.Bar(b.time,b.open,b.close-1,b.low,b.close,b.volume));
        expect("Invalid candle series",bad,closeAt);
        expect("Insufficient history",bars.subList(0,10),closeAt);
        System.out.println("Android standalone signal math: closed-candle, gap, duplicate, invalid OHLC and insufficient history checks passed.");
    }
}
