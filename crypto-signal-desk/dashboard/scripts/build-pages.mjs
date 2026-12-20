import { mkdir, writeFile, copyFile, rm } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';
import worker from '../worker/index.js';

// GitHub Pages hosts files, not the private worker's HTTP routes. Keep the same
// research engine and UI; route read-only requests to public market data first.
const root = fileURLToPath(new URL('../dist/pages', import.meta.url));
await rm(root, { recursive: true, force: true });
await mkdir(join(root, 'data'), { recursive: true });
const call = path => worker.fetch(new Request('https://research.invalid' + path));
const html = await (await call('/')).text();
const script = await (await call('/app.js')).text();
const notice = '<p class="dim" style="margin:0 0 16px">Public browser edition · Uses Kraken public data when accessible, otherwise the latest timestamped GitHub Pages snapshot. Stale snapshots never pass current signal checks. AI briefings and private X counts are disabled here.</p>';
await writeFile(join(root, 'index.html'), html.replace('</header>', '</header>'+notice).replace('<script src="/app.js" defer>', '<script type="module" src="./app.js">'));
await copyFile(new URL('../worker/index.js', import.meta.url), join(root, 'research.js'));
const adapter = `import worker from './research.js';
const read=globalThis.fetch.bind(globalThis);
const fetch=async(input,options={})=>{
 if(typeof input!=='string'||!input.startsWith('/api/'))return read(input,options);
 const url=new URL(input,location.origin), path=url.pathname;
 if(path==='/api/x')return Response.json({status:'not_connected'});
 if(path==='/api/brief')return Response.json({error:'Private briefing disabled'}, {status:503});
 const frame=Number(url.searchParams.get('frame')||60);
 const file=path==='/api/market'&&[15,60,240,1440].includes(frame)?'market-'+frame+'.json':path==='/api/quotes'?'quotes.json':path==='/api/news'?'news.json':null;
 if(!file)return Response.json({error:'Unknown route'},{status:404});
 if(path!=='/api/news'){
  try{
   // A full 1H series is needed for historical replay; both views can reuse it.
   if(path==='/api/market'&&frame===60)url.searchParams.set('deep','1');
   const live=await worker.fetch(new Request(url),{}), data=await live.clone().json();
   if(live.ok&&(path==='/api/market'?data.results?.length:Object.keys(data.quotes||{}).length))return live;
  }catch{}
 }
 // Preserve the original fetch timestamp. Do not treat a downloaded file as a
 // fresh market observation, and do not mix stale and live quotes.
 return read(new URL('data/'+file,import.meta.url),{cache:'no-store'});
};
`;
await writeFile(join(root, 'app.js'), adapter+script);
await writeFile(join(root, '.nojekyll'), '');
const routes = [15,60,240,1440].map(frame=>['market-'+frame+'.json','/api/market?frame='+frame+(frame===60?'&deep=1':'')]);
routes.push(['quotes.json','/api/quotes'],['news.json','/api/news']);
const offline=process.argv.includes('--offline');
for(const [file,path] of routes){
 let data=path.startsWith('/api/market')?{at:0,ai:false,results:[],unavailable:[]}:path==='/api/quotes'?{at:0,quotes:{}}:{sources:[],items:[]};
 if(!offline){
  try{const response=await call(path);if(response.ok)data=await response.json();}catch(error){console.warn(file, error.message);}
 }
 // Never write credentials or pretend missing/stale data is fresh.
 await writeFile(join(root,'data',file),JSON.stringify(data));
 console.log(file, data.results?.length??data.items?.length??Object.keys(data.quotes||{}).length);
}
console.log('Pages artifact:',root);
