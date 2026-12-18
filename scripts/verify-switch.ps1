$ErrorActionPreference="Stop"
Set-Location "$PSScriptRoot/.."
$id="sx-switch-"+[guid]::NewGuid().ToString("N")
$dir=Join-Path $PWD ".local/$id"
New-Item -ItemType Directory $dir | Out-Null
function Start-DrillWeb([string]$Label,[string[]]$Options){
 docker compose run -d --no-deps --name "$id-$Label" @Options web
 if($LASTEXITCODE){throw "Unable to start $Label"}
}
function Set-DrillRoute([string]$Primary,[string]$Backup){
 @"
upstream pilot {
 server $id-${Primary}:80 max_fails=1 fail_timeout=5s;
 server $id-${Backup}:80 backup;
}
server {
 listen 80;
 location / {
  proxy_pass http://pilot;
  proxy_connect_timeout 2s;
  proxy_next_upstream error timeout http_502 http_503;
  add_header X-Branch `$upstream_addr always;
 }
}
"@ | Set-Content "$dir/default.conf" -Encoding utf8NoBOM
}
function Confirm-Route([string]$Expected){
 $ip=docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$id-$Expected"
 for($n=0;$n -lt 20;$n++){
  try{
   $page=Invoke-WebRequest "$origin/" -NoProxy -TimeoutSec 10
   $status=Invoke-RestMethod "$origin/api/v1/system/status" -NoProxy -TimeoutSec 15
   if($page.StatusCode -eq 200 -and $page.Content -match 'id="root"' -and $page.Headers['X-Branch'][-1].EndsWith("${ip}:80") -and $status){
    Write-Host "PASS route $Expected and API"
    return
   }
  }catch{}
  Start-Sleep 2
 }
 throw "Route failed $Expected"
}
try{
 Start-DrillWeb blue @()
 $dist=(Resolve-Path frontend/dist).Path
 Start-DrillWeb green @('-v',"${dist}:/usr/share/nginx/html:ro")
 Set-DrillRoute green blue
 Start-DrillWeb gateway @('-v',"${dir}:/etc/nginx/conf.d:ro",'-p','127.0.0.1::80')
 $origin="http://$(docker port "$id-gateway" 80/tcp)"
 Confirm-Route green
 docker stop "$id-green"
 if($LASTEXITCODE){throw 'Stop failed'}
 Confirm-Route blue
 docker start "$id-green"
 Set-DrillRoute blue green
 docker exec "$id-gateway" nginx -t
 if($LASTEXITCODE){throw 'Invalid rollback configuration'}
 docker exec "$id-gateway" nginx -s reload
 if($LASTEXITCODE){throw 'Rollback failed'}
 Start-Sleep 7
 Confirm-Route blue
}finally{
 foreach($label in 'gateway','green','blue'){docker rm -f "$id-$label" | Out-Null}
}
