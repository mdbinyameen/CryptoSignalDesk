import { readFile, readdir } from 'node:fs/promises';
import { join } from 'node:path';
import { createHash } from 'node:crypto';
import { forecast4h, ridgeForecast4h, outlook, validBar } from '../worker/index.js';

const directory = process.argv[2];
if (!directory) throw Error('Usage: node research/backtest.mjs <cache-directory>');
const hour = 3600, block = 4 * hour;
const start = Date.parse('2022-01-01') / 1000;
const holdout = Date.parse('2025-01-01') / 1000;
const end = Date.parse('2026-10-01') / 1000;
const symbols = ['BTC','ETH','SOL','XRP','ADA','LINK','DOGE','AVAX'];
const costs = [15,30,60,100];
const options = ['legacy','ridge','zero'];
const sha = createHash('sha256');
const files = new Set(await readdir(directory));
const barsBySymbol = new Map();
const zeroVolume = new Map();
for (const symbol of symbols) {
 const bars = new Map();
 for (let t = start; t < end; t += 299 * hour) {
  const name = symbol + '-' + t + '.json';
  if (!files.has(name)) throw Error('Missing candle window ' + name);
  const rows = JSON.parse(await readFile(join(directory,name)));
  for (const [time,low,high,open,close,volume] of rows) {
   const bar = [time,open,high,low,close,volume];
   if (!validBar(bar,60) || time < t || time >= Math.min(t+299*hour,end) || bars.has(time)) throw Error('Invalid candle in ' + name);
   bars.set(time,bar);
  }
 }
 for (const stamp of [...bars.keys()].sort((a,b)=>a-b)) sha.update(symbol + JSON.stringify(bars.get(stamp)) + '\n');
 const empty=[...bars.values()].filter(bar=>bar[5]===0);
 zeroVolume.set(symbol,empty.length);
 for(const [stamp] of empty)bars.delete(stamp);
 barsBySymbol.set(symbol,bars);
}
function ema(values,period) {
 let result=values.slice(0,period).reduce((a,b)=>a+b,0)/period;
 for(let i=period;i<values.length;i++) result+=2/(period+1)*(values[i]-result);
 return result;
}
function slowClose(bars,time) {
 const closes=[];
 for(let t=time-400*block;t<time;t+=hour) {
  const candle=bars.get(t);
  if(!candle)return null;
  if((t+hour)%block===0)closes.push(candle[4]);
 }
 return closes;
}
function trend(fast,slow,btc) {
 const order=closes=>{
  const a=closes.at(-1), b=ema(closes,20), c=ema(closes,50);
  return a>b&&b>c?1:a<b&&b<c?-1:0;
 };
 const hourly=order(fast.map(b=>b[4])), regime=btc.at(-1)>ema(btc,50)?1:-1;
 return hourly===regime&&order(slow)===regime?regime:0;
}
function liquid(bars) {
 let atr=0;
 for(let i=1;i<bars.length;i++){
  const [, ,high,low]=bars[i], prev=bars[i-1][4];
  const range=Math.max(high-low,Math.abs(high-prev),Math.abs(low-prev));
  atr=i<=14?atr+range/14:atr+(range-atr)/14;
 }
 const atrPct=100*atr/bars.at(-1)[4];
 return atrPct>=.1&&atrPct<=3.5&&bars.slice(-24).reduce((s,b)=>s+b[4]*b[5],0)>=1e6;
}
const results={};
function record(key, predictions, actual, executable, marketOk, direction, stamp) {
 const section=results[key]??={n:0, models:{}, weeks:{}};
 section.n++;
 for(const name of options){
  const p=predictions[name];
  const stats=section.models[name]??={square:0, signHits:0, signs:0, brier:0, covered:0, actions:{}};
  stats.square+=(p.mean-actual)**2;
  if(p.mean!==0){stats.signs++;stats.signHits+=Number(Math.sign(p.mean)===Math.sign(actual));}
  if(name==='zero')continue;
  stats.brier+=(p.up-Number(actual>0))**2;
  stats.covered+=Number(actual>=p.low&&actual<=p.high);
  for(const cost of costs){
   const label=outlook(p,cost,marketOk,direction).side;
   if(label==='Hold')continue;
   const trade=(stats.actions[cost]??={})[label]??={n:0,wins:0,sum:0};
   const net=(label==='Long'?executable:-executable)-cost/100;
   trade.n++;trade.wins+=Number(net>0);trade.sum+=net;
  }
 }
 const week=Math.floor(stamp/(7*86400));
 const pair=section.weeks[week]??={sum:0,n:0};
 pair.sum+=(predictions.ridge.mean-actual)**2-(predictions.legacy.mean-actual)**2;
 pair.n++;
}
const coverage={};
for(const [symbol,bars] of barsBySymbol){
 let missed=0, matched=0;
 for(let time=start+400*block;time+block<=end;time+=block){
  const slice=[];
  for(let t=time-719*hour;t<time;t+=hour)slice.push(bars.get(t));
  const entry=bars.get(time), exit=bars.get(time+3*hour);
  if(slice.includes(undefined)||!entry||!exit||!bars.has(time+hour)||!bars.has(time+2*hour)){missed++;continue;}
  const legacy=forecast4h(slice,time*1000), ridge=ridgeForecast4h(slice,time*1000);
  const slow=slowClose(bars,time), btc=slowClose(barsBySymbol.get('BTC'),time);
  if(!legacy||!ridge||!slow||!btc){missed++;continue;}
  const actual=100*(exit[4]/slice.at(-1)[4]-1), executable=100*(exit[4]/entry[1]-1);
  const direction=trend(slice,slow,btc), marketOk=liquid(slice);
  const predictions={legacy,ridge,zero:{mean:0}};
  const year=new Date(time*1000).getUTCFullYear();
  const period=time<holdout?'development':'holdout';
  for(const key of [period,period+'/'+symbol, String(year)])record(key,predictions,actual,executable,marketOk,direction,time);
  matched++;
 }
 coverage[symbol]={candles:bars.size,zeroVolumeExcluded:zeroVolume.get(symbol),matched,missed};
}
function interval(weeks) {
 const values=Object.values(weeks);
 let seed=771;
 const draws=Array.from({length:2000},()=>{
  let sum=0, n=0;
  for(let i=0;i<values.length;i++){
   seed=(Math.imul(seed,1664525)+1013904223)>>>0;
   const week=values[Math.floor(seed/2**32*values.length)];
   sum+=week.sum; n+=week.n;
  }
  return sum/n;
 }).sort((a,b)=>a-b);
 return [draws[50],draws[1949]];
}
for(const section of Object.values(results)){
 for(const [name,stats] of Object.entries(section.models)){
  stats.rmse=Math.sqrt(stats.square/section.n);
  stats.directionAccuracy=stats.signs?stats.signHits/stats.signs:null;
  delete stats.square;
  if(name!=='zero'){
   stats.brier/=section.n;stats.covered/=section.n;
   for(const actions of Object.values(stats.actions))for(const trade of Object.values(actions))trade.mean=trade.sum/trade.n;
  }else{delete stats.brier;delete stats.covered;delete stats.actions;}
 }
 section.ridgeMinusLegacyMse95=interval(section.weeks);
 delete section.weeks;
}
console.log(JSON.stringify({start,end,holdout,source:'Coinbase Exchange USD spot',candlesSha256:sha.digest('hex'),coverage,results},null,2));
