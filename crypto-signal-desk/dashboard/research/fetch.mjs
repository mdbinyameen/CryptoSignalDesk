import { mkdir, readFile, writeFile, rename } from 'node:fs/promises';
import { join } from 'node:path';

const directory = process.argv[2];
if (!directory) throw Error('Usage: node research/fetch.mjs <cache-directory>');
await mkdir(directory, { recursive: true });
const hour = 3600;
const start = Date.parse('2022-01-01') / 1000;
const end = Date.parse('2026-10-01') / 1000;
const pairs = ['BTC','ETH','SOL','XRP','ADA','LINK','DOGE','AVAX'];
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
let nextRequest = 0;
const windows = [];
for (const pair of pairs) {
 for (let time = start; time < end; time += 299 * hour) {
  windows.push({ pair, time, stop: Math.min(end, time + 299 * hour) });
 }
}
async function download({ pair, time, stop }) {
 const file = join(directory, pair + '-' + time + '.json');
 try { await readFile(file); return; } catch (error) { if (error.code !== 'ENOENT') throw error; }
 const url = new URL('https://api.exchange.coinbase.com/products/' + pair + '-USD/candles');
 url.search = new URLSearchParams({granularity:hour, start:new Date(time*1000).toISOString(), end:new Date(stop*1000).toISOString()});
 for (let attempt = 0; attempt < 5; attempt++) {
  const slot = Math.max(Date.now(), nextRequest);
  nextRequest = slot + 180;
  await sleep(slot - Date.now());
  try {
   const response = await fetch(url, { signal: AbortSignal.timeout(15000) });
   if (!response.ok) throw Error('Coinbase HTTP ' + response.status);
   const data = await response.json();
   if (!Array.isArray(data)) throw Error('Expected candle array');
   await writeFile(file + '.tmp', JSON.stringify(data.filter(row => row[0] >= time && row[0] < stop)));
   await rename(file + '.tmp', file);
   return;
  } catch (error) {
   if (attempt === 4) throw new Error(pair + ' ' + time, { cause:error });
   await sleep(1000 * 2**attempt);
  }
 }
}
let cursor = 0;
await Promise.all(Array.from({ length:8 }, async () => {
 while (cursor < windows.length) await download(windows[cursor++]);
}));
console.log('Cached', windows.length, 'Coinbase Exchange hourly candle windows');
