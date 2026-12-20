import { createServer } from 'node:http';
import worker from '../worker/index.js';
const port=Number(process.env.PORT||(process.argv.includes("--port")?process.argv[process.argv.indexOf("--port")+1]:5173));
createServer(async (request,response)=>{
 try{
  const r=await worker.fetch(new Request('http://localhost:'+port+(request.url||'/'),{method:request.method,headers:request.headers}));
  response.writeHead(r.status,Object.fromEntries(r.headers));
  response.end(Buffer.from(await r.arrayBuffer()));
 }catch{response.writeHead(500);response.end('Preview request failed');}
}).listen(port,'0.0.0.0',()=>console.log('Crypto Signal Desk preview listening on '+port));
