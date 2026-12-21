import assert from 'node:assert/strict';
import worker,{holdingNet,previewHolding,ridgeForecast4h,forecast4h,outlook,analyze,parseFeed,technical,quant,historical,shortlist,modelRules,contiguous,currentClosed,validBar,portfolioRisk} from './worker/index.js';
const tx=Date.now(), minute=60, h=3600000;
function fixture(delta){return Array.from({length:80},(_,i)=>{const a=100+Math.sin(i*2)*2+i*.012;return [(Math.floor(tx/h)-80+i)*3600,a,a+.3,a-.3,a,100];}).map((v,i)=>i!==79?v:[v[0],v[1],v[2]+delta,v[3],v[4]+delta,300]);}
const rules={lookback:20,vol:1.5,rsiMax:89};
const a=analyze({bars:fixture(4)},rules,minute,tx);assert.equal(a.fresh,true);assert.equal(a.volume,3);assert.equal(a.eligible,true);
assert.equal(analyze({bars:fixture(4)},rules,minute,tx+h*3).eligible,false);
assert.equal(analyze({bars:fixture(0)},rules,minute,tx).eligible,false);
const sample='<item><title><![CDATA[BTC &amp; ETH]]></title><link>https://example.com/1</link><pubDate>Sat, 19 Dec 2026 11:47:00 GMT</pubDate></item>';
assert.equal(parseFeed(sample,'Test')[0].title,'BTC & ETH');
let r=await worker.fetch(new Request('https://site.test/'));assert.equal(r.status,200);assert.match(await r.text(),/Quant Signal Desk/);
r=await worker.fetch(new Request('https://site.test/app.js'));new Function(await r.text());
r=await worker.fetch(new Request('https://site.test/api/x?asset=BTC'));assert.deepEqual(await r.json(),{status:'not_connected'});
r=await worker.fetch(new Request('https://site.test/api/market?frame=7'));assert.equal(r.status,400);
r=await worker.fetch(new Request('https://site.test/api/brief',{method:'POST'}),{});assert.equal(r.status,503);
const stock=globalThis.fetch;
globalThis.fetch=async x=>{const u=new URL(x);if(u.hostname==='api.kraken.com')return Response.json({error:[],result:{coin:fixture(0).map(v=>[...v.slice(0,5),0,v[5]]),last:1}});return new Response(sample);};
r=await worker.fetch(new Request('https://site.test/api/market'));assert.equal((await r.json()).results.length,8);
r=await worker.fetch(new Request('https://site.test/api/news'));assert.equal((await r.json()).sources.length,2);
globalThis.fetch=stock;
console.log('Chart rules, stale data, RSS, page, script and API routes: passed.');

const testsBars=Array.from({length:241},(_,i)=>[(Math.floor(tx/h)+i)*3600,100+i-.1,100+i+1,100+i-1,100+i,i+1]);
const t=technical(testsBars,60);
assert.equal(t.rsi.at(-1),100);assert.equal(t.atr.at(-1),2);assert.equal(t.adx.at(-1),100);assert.equal(t.mdi.at(-1),0);
assert.ok(Math.abs(t.macd.at(-1)-7)<1e-8);assert.equal(t.band.at(-1).mid,330.5);
assert.equal(t.e200[198],null);assert.ok(t.e200[199]>0);assert.equal(technical(testsBars.map((b,i)=>[i*86400,...b.slice(1)]),1440).vwap.at(-1),null);
const flat=technical(testsBars.map(b=>[b[0],100,100,100,100,20]),60);
assert.equal(flat.rsi.at(-1),50);assert.equal(flat.adx.at(-1),0);assert.equal(flat.macd.at(-1),0);assert.equal(flat.pattern,'Flat candle');
assert.equal(technical([[82800,10,10,10,10,5],[86400,30,30,30,30,8]],60).vwap.at(-1),30);
const domMap=new Map();
function element(id){if(!domMap.has(id))domMap.set(id,{value:'',innerHTML:'',textContent:'',checked:false,hidden:false,clientWidth:370,listeners:{},setAttribute(){},querySelector(){return null;},addEventListener(n,f){this.listeners[n]=f;}});return domMap.get(id);}
element('frame').value='60';element('chart-range').value='60';element('overlay-live').checked=true;element('overlay-levels').checked=true;
const vm=await import('node:vm');
const fixtureBars=testsBars.map((b,i)=>[(Math.floor(tx/h)-241+i)*3600,...b.slice(1)]);
const marketFeed=()=>({at:tx,ai:false,results:[{symbol:'BTC',price:350,bars:fixtureBars,live:[Math.floor(tx/h)*3600,340,352,330,350,5]}]});
const jsResponse=await worker.fetch(new Request('https://site.test/app.js'));
vm.runInNewContext(await jsResponse.text(),{document:{getElementById:element,addEventListener(){},hidden:false},localStorage:{getItem(){return null;},setItem(){}},setInterval(){},URLSearchParams,Intl,fetch:async url=>({ok:true,json:async()=>url.startsWith('/api/market')?(url.includes('frame=240')?{...marketFeed(),results:[{...marketFeed().results[0],bars:testsBars.map((b,i)=>[(Math.floor(tx/(h*4))-241+i)*14400,...b.slice(1)])}]}:marketFeed()):url.startsWith('/api/quotes')?{at:tx,quotes:Object.fromEntries(['BTC','ETH','SOL','XRP','ADA','LINK','DOGE','AVAX'].map(s=>[s,{turnover:20000000,spread:2}]))}:url.startsWith('/api/news')?{items:[],sources:['The Block']}:{status:'not_connected'}})});
await new Promise(resolve=>setImmediate(resolve));
assert.match(element('chart').innerHTML,/viewBox="0 0 500 355"/);
assert.match(element('chart').innerHTML,/<rect/);assert.match(element('technical').innerHTML,/Wilder RSI/);
assert.match(element('ohlc').innerHTML,/Closed/);
element('inspect').oninput({target:{value:59}});assert.match(element('ohlc').innerHTML,/Unfinished bar/);
element('overlay-live').checked=false;element('overlay-live').onchange();assert.equal(element('inspect').max,59);assert.match(element('ohlc').innerHTML,/Closed/);
element('chart-range').value='120';element('chart-range').onchange();assert.equal(element('inspect').max,119);
console.log('Indicator formulas, UTC VWAP, mobile chart rendering, candle inspection, unfinished-bar toggle and range selection: passed.');

const qb=Array.from({length:321},(_,i)=>{const c=100*Math.exp(i*.001+Math.sin(i/3)*.02);return [i*3600,c*.999,c*1.01,c*.99,c,100];});
const rr=quant(qb,qb);assert.ok(Math.abs(rr.beta-1)<1e-12);assert.ok(Math.abs(rr.corr-1)<1e-12);assert.equal(rr.rel,0);assert.equal(rr.pairN,240);assert.ok(rr.annualVol>0&&rr.es>0&&rr.drawdown>0);
assert.equal(quant(qb,qb.map(b=>[b[0]+75,...b.slice(1)])).corr,null);
const h0=historical(qb,0,()=>({eligible:true,direction:'Bullish'}),{});
const h1=historical(qb,50,()=>({eligible:true,direction:'Bullish'}),{});
assert.ok(h0.n>=12&&h0.n<=Math.floor((qb.length-159)/12));assert.equal(h0.n,h1.n);assert.ok(h0.mean>h1.mean);assert.ok(h1.ci[0]<=h1.ci[1]);
const thin=historical(qb.slice(0,89),30,()=>({eligible:false}),{});
assert.equal(thin.n,0);assert.equal(thin.ci,null);
const hourlyBars=testsBars.map((b,i)=>[(Math.floor(tx/h)-241+i)*3600,...b.slice(1)]);
const fourBars=testsBars.map((b,i)=>[(Math.floor(tx/(h*4))-241+i)*14400,...b.slice(1)]);
let desk=shortlist({BTC:{bars:hourlyBars,price:339}},{BTC:{bars:fourBars}}, {},30,analyze,technical,modelRules,tx);
assert.equal(desk.rows[0].score,null);assert.equal(desk.rows[0].ready,false);
desk=shortlist({BTC:{bars:hourlyBars,price:339}},{BTC:{bars:fourBars}}, {BTC:{turnover:2e7,spread:2}},30,analyze,technical,modelRules,tx);
assert.ok(desk.rows[0].score>=0&&desk.rows[0].score<=100);assert.equal(desk.rows[0].ready,false);
assert.match(element('quant-rows').innerHTML,/BTC.*100/);assert.match(element('compare-grid').innerHTML,/Recent|candlesticks/);assert.equal(element('use-shortlist').disabled,false);
element('use-shortlist').onclick();assert.match(element('compare-status').textContent,/BTC/);assert.doesNotMatch(element('compare-grid').innerHTML,/SOL/);
console.log('Benchmarked returns, gap alignment, beta, tail risk, no-overlap fee-adjusted simulation, missing-quote guard and applying ranked watchlist: passed.');

// Integrity regressions: a new/open candle, missing bar, duplicate timestamp,
// impossible high/low or non-finite input must never produce an eligible signal.
const valid=fixture(4), latest=valid.at(-1)[0], closeAt=(latest+3600)*1000;
assert.equal(currentClosed(valid,60,closeAt-1),false);
assert.equal(currentClosed(valid,60,closeAt),true);
assert.equal(currentClosed(valid,60,closeAt+3600000),false);
assert.equal(analyze({bars:valid},rules,60,closeAt-1).eligible,false);
assert.equal(analyze({bars:valid},rules,60,closeAt+3600000).eligible,false);
assert.equal(analyze({bars:valid.filter((_,i)=>i!==40)},rules,60,tx),null);
assert.equal(analyze({bars:[...valid.slice(0,-1),valid.at(-2)]},rules,60,tx),null);
assert.equal(validBar([latest,100,90,80,100,20],60),false);
assert.equal(validBar([latest,100,101,99,100,-1],60),false);
assert.equal(validBar([latest,100,101,99,NaN,20],60),false);
assert.equal(contiguous([valid[0],valid[2]],60),false);
assert.equal(technical(valid.filter((_,i)=>i!==40),60),null);
const shifted=hourlyBars.map(b=>[b[0]-3600,...b.slice(1)]);
assert.equal(shortlist({BTC:{bars:shifted,price:339}},{BTC:{bars:fourBars}},{BTC:{turnover:2e7,spread:2}},30,analyze,technical,modelRules,tx).rows.length,0);
const thinHour=hourlyBars.slice(1);
assert.equal(shortlist({BTC:{bars:thinHour,price:339}},{BTC:{bars:fourBars}},{BTC:{turnover:2e7,spread:2}},30,analyze,technical,modelRules,tx).rows[0].score,null);
assert.equal(shortlist({BTC:{bars:hourlyBars,price:339}},{BTC:{bars:fourBars}},{BTC:{turnover:Infinity,spread:2}},30,analyze,technical,modelRules,tx).rows[0].score,null);

const paired=historical(qb,30,()=>({eligible:true,direction:'Bullish'}),{},qb);
assert.equal(paired.excessN,paired.n);assert.equal(paired.excess,0);assert.deepEqual(paired.excessCi,[0,0]);
assert.equal(historical(qb,30,()=>({eligible:true,direction:'Bullish'}),{},[]).excess,null);
assert.throws(()=>historical(qb,-1,()=>({eligible:false}),{}),RangeError);
const constant=Array.from({length:195},(_,i)=>[i*3600,100,110,90,100,100]);
const callTimes=[];
const exact=historical(constant,30,(c,_,m,now)=>{
  assert.equal(c.bars.length,159);assert.equal(now,(c.bars.at(-1)[0]+3600)*1000);
  callTimes.push(c.bars.at(-1)[0]);return {eligible:true,direction:'Bullish'};
},{},constant);
assert.equal(exact.n,3);
assert.deepEqual(callTimes,[158,170,182].map(i=>i*3600));
assert.ok(Math.abs(exact.mean+.3)<1e-10);
assert.ok(Math.abs(exact.compound-100*(.997**3-1))<1e-10);
assert.ok(Math.abs(exact.exitDrawdown-100*(1-.997**3))<1e-10);
assert.equal(exact.excess,0);assert.equal(exact.ci,null);
assert.equal(historical(constant.filter((_,i)=>i!==170),30,()=>({eligible:true,direction:'Bullish'}),{},constant).n,0);
globalThis.fetch=async()=>Response.json({error:[],result:{coin:fixture(0).map((v,i)=>i===40?[v[0],v[1],0,v[3],v[4],0,v[5]]:[...v.slice(0,5),0,v[5]]),last:1}});
try{
 const invalid=await (await worker.fetch(new Request('https://site.test/api/market'))).json();
 assert.equal(invalid.results.length,0);assert.equal(invalid.unavailable.length,8);
 assert.equal(invalid.unavailable[0].reason,'Invalid/discontinuous candles');
}finally{globalThis.fetch=stock;}
console.log('Data quality rejection, exact UTC closes, missing quote/risk coverage, no-lookahead trade scheduling, compounded costs and paired BTC replay: passed.');
const portfolioNow=321*3600000;
const one=portfolioRisk({BTC:qb},qb,portfolioNow);
const twin=portfolioRisk({BTC:qb,ETH:qb},qb,portfolioNow);
assert.equal(twin.n,240);assert.ok(Math.abs(twin.annualVol-one.annualVol)<1e-9);
assert.ok(Math.abs(twin.beta-1)<1e-9);assert.ok(Math.abs(twin.stress+5)<1e-9);
assert.ok(twin.contributors.every(v=>Math.abs(v.riskPct-50)<1e-8));
assert.equal(portfolioRisk({BTC:qb,ETH:qb.slice(-240)},qb,portfolioNow),null);
assert.equal(portfolioRisk({BTC:qb},qb,portfolioNow+3600000),null);
assert.equal(portfolioRisk({BTC:qb,ETH:qb.filter((_,i)=>i!==250)},qb,portfolioNow),null);
assert.match(element('portfolio-risk').innerHTML,/Hypothetical equal-weight exposure/);
console.log('Synchronized equal-weight portfolio volatility, BTC beta stress, covariance risk contributions and missing-data guard: passed.');

const series=Array.from({length:409},(_,i)=>{
 const price=100+Math.floor(i/4)%2*2;
 return [i*3600,price,price,price,price,1];
});
const asOf=series.length*h;
const prediction=forecast4h(series,asOf);
assert.equal(prediction.tests,51);
assert.equal(prediction.matches,50);
assert.equal(prediction.end*1000,asOf+4*h);
assert.ok(Math.abs(prediction.low-2)<1e-10);
assert.equal(prediction.high,prediction.low);
assert.ok(prediction.rmse<prediction.baseRmse && prediction.up>.8);
assert.equal(forecast4h(series,asOf+h),null);
assert.equal(forecast4h(series,asOf-h),null);
assert.equal(forecast4h(series.slice(100),asOf),null);
assert.equal(forecast4h(series.filter((_,i)=>i!==30),asOf),null);
// Reconstruct the last squared error from the forecast made four hours earlier.
const previous=forecast4h(series.slice(0,-4),asOf-4*h);
const actual=100*(series.at(-1)[4]/series.at(-5)[4]-1);
assert.ok(Math.abs(prediction.rmse**2*prediction.tests-previous.rmse**2*previous.tests-(previous.mean-actual)**2)<1e-9);
assert.equal(outlook(prediction,30,true,1).side,'Long');
assert.equal(outlook({...prediction,mean:-1,up:.3},30,true,-1).side,'Short');
assert.equal(outlook(prediction,30,true,-1).side,'Hold');
assert.equal(outlook(prediction,30,false,1).side,'Hold');
assert.equal(outlook({...prediction,mean:.3},30,true,1).side,'Hold');
assert.equal(outlook({...prediction,rmse:prediction.baseRmse},30,true,1).side,'Hold');
assert.equal(outlook({...prediction,up:.51},30,true,1).side,'Hold');
assert.match(element('outlook-summary').textContent,/Long — none · Short — none · Hold — BTC/);
assert.match(element('selected-outlook').textContent,/BTC · Hold/);
console.log('4H forecasts, walk-forward timing, market guards and directional summary passed.');


const ridge=ridgeForecast4h(series,asOf);
const priorRidge=ridgeForecast4h(series.slice(0,-4),asOf-4*h);
assert.ok(ridge.rmse<ridge.baseRmse);
assert.ok(ridge.up>=0&&ridge.up<=1&&ridge.low<=ridge.high);
assert.equal(ridge.end*1000,asOf+4*h);
assert.equal(ridgeForecast4h(series,asOf+h),null);
assert.equal(ridgeForecast4h(series.filter((_,i)=>i!==30),asOf),null);
assert.ok(Math.abs(ridge.rmse**2*ridge.tests-priorRidge.rmse**2*priorRidge.tests-(priorRidge.mean-actual)**2)<1e-9);
console.log('Ridge forecast timing, validation and empirical range passed.');


const paperBars=fourBars.map(bar=>[...bar.slice(0,5),500000]);
const startPaper=paperBars.at(-1)[0]+14400;
const paper24=previewHolding(paperBars,paperBars,tx,24,80);
const paper72=previewHolding(paperBars,paperBars,tx,72,80);
assert.ok(paper24&&paper72);
assert.equal(paper24.entry,startPaper+14400);
assert.equal(paper24.exit-paper24.entry,24*3600);
assert.equal(paper72.exit-paper72.entry,72*3600);
assert.ok(holdingNet(1,-1,80,18)<holdingNet(1,-1,80,6));
assert.ok(previewHolding(paperBars,paperBars,tx,72,38).longNet>paper72.longNet);
assert.equal(previewHolding(paperBars,paperBars,tx+14400000,24,80),null);
assert.equal(previewHolding(paperBars.toSpliced(-4,1),paperBars,tx,24,80),null);
assert.match(element('holding-output').innerHTML,/72H/);
console.log('Paper forecasts, holding periods, fees and stale/gap guards passed.');
