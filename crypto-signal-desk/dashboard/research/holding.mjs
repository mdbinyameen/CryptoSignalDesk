import {readFileSync,writeFileSync} from 'node:fs';
import {pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
import {createHash} from 'node:crypto';
import {validBar,holdingFeatures,holdingNet} from '../worker/index.js';
const root=pathToFileURL(resolve(process.argv[4])+'/');
const args=process.argv.slice(2), mode=args[0];
const step=4*3600;
const date=s=>Date.parse(s)/1000;
const start=date('2022-01-01'), split=date('2026-07-01'), archiveEnd=date('2026-10-01');
const freshStart=date('2026-10-01'), freshEnd=date('2026-11-01');
const symbols=['BTC','ETH','SOL','XRP','ADA','LINK','DOGE','AVAX'];
const clamp=(x,limit)=>Math.min(limit,Math.max(-limit,x));
const fees=[80,38];
const blocks=Number(args[1]);
if(![6,18].includes(blocks))throw Error('Holding period must be 6 or 18 four-hour bars');
const dimension=11, penalty=.025;
const hash=createHash('sha256');
function load(symbol, fresh) {
 const raw=readFileSync(new URL(symbol+(fresh?'.fresh.json':'.csv'),root),'utf8');
 hash.update(symbol).update(raw);
 const input=fresh?JSON.parse(raw):raw.trim().split('\n').map(line=>line.split(',').map(Number));
 const data=new Map();
 for(const row of input){
  const bar=fresh?[0,1,2,3,4,6].map(i=>Number(row[i])):row.slice(0,6);
  if(!validBar(bar,240)||data.has(bar[0]))throw Error('Invalid '+symbol+' '+bar[0]);
  if(bar[5]>0)data.set(bar[0],bar);
 }
 return data;
}
function legacyForecast(bars,time){
 const data=[];
 for(let k=1;k<=180;k++){
  const row=bars.get(time-k*step);
  if(!row)break;
  data.unshift(row);
 }
 if(data.length<2*blocks+2)return null;
 const end=data.length-1;
 const rising=i=>data[i][4]>data[i-blocks][4];
 const group=rising(end);
 let n=0, hits=0, total=0, sum=0;
 for(let i=end-blocks-1;i>=blocks;i-=blocks){
  const realized=100*(data[i+blocks+1][4]/data[i+2][1]-1);
  n++;total+=realized;
  if(rising(i)===group){hits++;sum+=realized;}
 }
 return n>=6&&hits>=3?(sum+20*total/n)/(hits+20):null;
}
function dataset(fresh){
 const data=new Map(symbols.map(s=>[s,load(s,fresh)])), rows=[];
 const last=fresh?freshEnd:archiveEnd;
 const first=fresh?freshStart:start;
 const stride=blocks*step;
 const offset=(stride-(first-start)%stride)%stride;
 for(let time=first+offset;time+(blocks+1)*step<=last;time+=blocks*step){
  if(!fresh&&time<split&&time+(blocks+1)*step>split)continue;
  for(const [symbol,bars] of data){
   const f=holdingFeatures(bars,data.get('BTC'),time,blocks);
   const window=Array.from({length:blocks+1},(_,i)=>bars.get(time+i*step));
   if(!f||window.some(bar=>!bar))continue;
   const ratio=window.at(-1)[4]/window[1][1];
   const legacy=fresh||time>=split?legacyForecast(bars,time):null;
   rows.push({symbol,time,...f,ratio,y:100*(ratio-1),legacy});
  }
 }
 return rows;
}
function fit(rows){
 const matrix=Array.from({length:dimension},()=>new Float64Array(dimension+1));
 for(const row of rows){
  const target=clamp(row.y/row.scale,6);
  for(let i=0;i<dimension;i++){
   for(let j=0;j<dimension;j++)matrix[i][j]+=row.x[i]*row.x[j];
   matrix[i][dimension]+=row.x[i]*target;
  }
 }
 for(let i=0;i<dimension;i++)matrix[i][i]+=penalty*rows.length;
 for(let i=0;i<dimension;i++){
  const pivot=matrix[i][i];
  for(let j=i;j<=dimension;j++)matrix[i][j]/=pivot;
  for(let k=0;k<dimension;k++)if(k!==i){
   const c=matrix[k][i];
   for(let j=i;j<=dimension;j++)matrix[k][j]-=c*matrix[i][j];
  }
 }
 return matrix.map(r=>r[dimension]);
}
function replay(inputs,weights){
 const rows=inputs.filter(r=>r.legacy!==null);
 const models={
  panel:r=>r.scale*r.x.reduce((sum,v,i)=>sum+v*weights[i],0),
  legacy:r=>r.legacy,
  cash:()=>0
 };
 const stats={};
 for(const [name,predict] of Object.entries(models)){
  const predictions=rows.map(predict);
  const rmse=Math.sqrt(rows.reduce((sum,row,i)=>sum+(row.y-predictions[i])**2,0)/rows.length);
  const correct=rows.reduce((sum,row,i)=>sum+Number(Math.sign(row.y)===Math.sign(predictions[i])),0);
  const report={rmse,directionalAccuracy:name==='cash'?null:correct/rows.length,cost:{}};
  for(const taker of fees){
   const legs={long:[],short:[]};
   const days={};
   for(let t=Math.floor(rows[0].time/86400)*86400;t<=rows.at(-1).time;t+=86400){
    days[new Date(t*1000).toISOString().slice(0,10)]=0;
   }
   for(let i=0;i<rows.length;i++){
    const row=rows[i], p=predictions[i], side=Math.sign(p), dayKey=new Date(row.time*1000).toISOString().slice(0,10);
    days[dayKey]??=0;
    if(!side||!row.liquid||holdingNet(1+p/100,side,taker,blocks)<=.15)continue;
    const net=holdingNet(row.ratio,side,taker,blocks);
    legs[side===1?'long':'short'].push(net);
    days[dayKey]+=net;
   }
   report.cost[taker]={days,sides:Object.fromEntries(Object.entries(legs).map(([side,r])=>[side,{n:r.length,netSum:r.reduce((a,b)=>a+b,0),mean:r.length?r.reduce((a,b)=>a+b,0)/r.length:null}]))};
  }
  stats[name]=report;
 }
 const counts=Object.fromEntries(symbols.map(s=>[s,rows.filter(r=>r.symbol===s).length]));
 return {matched:rows.length,eligible:inputs.length,counts,models:stats};
}
function lowerBound(values){
 const block=3, count=values.length;
 if(count<12)return null;
 let seed=4311;
 const draws=Array.from({length:4000},()=>{
  let total=0;
  for(let d=0;d<count;d+=block){
   seed=(Math.imul(seed,1664525)+1013904223)>>>0;
   const first=Math.floor(seed/2**32*count);
   for(let i=0;i<Math.min(block,count-d);i++)total+=values[(first+i)%count];
  }
  return total/count;
 }).sort((a,b)=>a-b);
 return draws[100];
}
function passes(report){
 const p=report.models.panel,l=report.models.legacy,c=report.models.cash;
 const costs=p.cost[80], keys=Object.keys(costs.days).sort();
 const bounds={vsCash:lowerBound(keys.map(k=>costs.days[k])),vsLegacy:lowerBound(keys.map(k=>costs.days[k]-l.cost[80].days[k]))};
 return {bounds,pass:p.rmse<Math.min(l.rmse,c.rmse)&&Object.values(costs.sides).every(s=>s.n>=30&&s.mean>0)&&
  bounds.vsCash>0&&bounds.vsLegacy>0};
}
if(mode==='archive'){
 const rows=dataset(false), training=rows.filter(r=>r.time<split), weights=fit(training);
 const q3=replay(rows.filter(r=>r.time>=split),weights);
 writeFileSync(new URL('frozen-'+blocks+'.json',root),JSON.stringify({blocks,training:training.length,weights,archiveDigest:hash.digest('hex'),q3,screen:passes(q3)},null,2));
}else if(mode==='fresh'){
 const frozen=JSON.parse(readFileSync(new URL('frozen-'+blocks+'.json',root)));
 const fresh=replay(dataset(true),frozen.weights), gate=passes(fresh);
 console.log(JSON.stringify({...frozen,fresh,freshGate:gate,freshDigest:hash.digest('hex'),promote:frozen.screen.pass&&gate.pass},null,2));
}else throw Error('Use archive or fresh');
