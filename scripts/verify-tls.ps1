$ErrorActionPreference="Stop"
Set-Location "$PSScriptRoot/.."
$stage=@('-f','docker-compose.yml','-f','compose.hardened.yml','-f','compose.local-tls.yml')
$instance='sx-tls-'+[guid]::NewGuid().ToString('N')
docker compose @stage run --no-deps --name $instance -d -p 127.0.0.1::443 web
if($LASTEXITCODE){throw "TLS container startup failed"}
try{
 $port=docker port $instance 443/tcp
 $origin="https://$port"
 $env:SX_TLS_URL=$origin
 $code=@"
const https=require('node:https'), fs=require('node:fs'),assert=require('node:assert/strict');
const ca=fs.readFileSync('.local/tls/server.crt');
function check(path,method,status){
 return new Promise((resolve,reject)=>{
 const req=https.request(process.env.SX_TLS_URL+path,{ca,method,timeout:30000},res=>{
 res.resume();assert.equal(res.statusCode,status);assert.ok(res.headers['content-security-policy']);console.log(path,status);resolve();
 });req.on('error',reject);req.on('timeout',()=>req.destroy(new Error('timeout')));req.end();
 });
}
(async()=>{await check('/','GET',200);await check('/api/v1/auth/register','POST',403);await check('/api/v1/system/status','GET',200)})().catch(e=>{console.error(e.message);process.exitCode=1});
"@
 $code | node -
 if($LASTEXITCODE){docker logs --tail 5 $instance; throw 'TLS smoke check failed'}
}finally{
 docker rm -f $instance | Out-Null
 Remove-Item Env:SX_TLS_URL -ErrorAction SilentlyContinue
}
