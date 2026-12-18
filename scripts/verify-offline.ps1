$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$net='sx-isolated-'+[guid]::NewGuid().ToString('N')
$server="$net-model"
$volume=docker compose --profile local-llm ps -aq ollama | ForEach-Object {docker inspect -f '{{range .Mounts}}{{if eq .Destination "/root/.ollama"}}{{.Name}}{{end}}{{end}}' $_}
if(!$volume){throw 'Provision the local-llm profile and model first'}
docker network create --internal $net
if($LASTEXITCODE){throw 'Network creation failed'}
try{
 if((docker network inspect -f '{{.Internal}}' $net) -ne 'true'){throw 'Isolation required'}
 docker run -d --pull never --name $server --network $net --network-alias ollama -v "${volume}:/root/.ollama:ro" ollama/ollama:0.11.10
 if($LASTEXITCODE){throw 'Local server launch failed'}
 $code=@"
import asyncio, httpx, socket
from app.gateway.router import Gateway, Request
async def check():
    with socket.socket() as s:
        s.settimeout(1)
        assert s.connect_ex(('192.0.2.1', 443)) != 0
    async with httpx.AsyncClient(timeout=120, trust_env=False) as session:
        result = await Gateway().route(Request(prompt='Reply with one word: ready', max_tokens=12), session)
        print({k: result.get(k) for k in ('status','model','provider','attempts','latency_ms','usage')})
        assert result['status']=='OK' and result['provider']=='ollama'
asyncio.run(check())
"@
 Start-Sleep 4
 $code | docker run --rm -i --pull never --network $net -e AI_MODE=local -e AI_ALLOW_CLOUD=false -e OLLAMA_URL=http://ollama:11434 -e OLLAMA_MODEL=smollm2:135m --entrypoint /srv/.venv/bin/python sentinel-foundation-ai -
 if($LASTEXITCODE){docker logs --tail 5 $server; throw 'Offline inference failed'}
}finally{
 docker rm -f $server | Out-Null
 docker network rm $net | Out-Null
}

