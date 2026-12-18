param([switch]$Pilot,[switch]$BrowserOnly,[switch]$Resilience)
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$database='sx_test_' + [Guid]::NewGuid().ToString('N')
$name="sx-check-" + [Guid]::NewGuid().ToString('N')
docker compose exec -T postgres createdb -U sentinel $database
if ($LASTEXITCODE) {throw 'Cannot allocate disposable test database'}
try {
    docker compose exec -T postgres psql -U sentinel -d $database -c "create extension vector"
    $jdbc="jdbc:postgresql://postgres:5432/${database}?currentSchema=sentinel_core,public"
    docker compose run -d --no-deps --name $name -e "PREDICTION_TOPIC=$name" -e "SPRING_DATASOURCE_URL=$jdbc" -e SPRING_DATASOURCE_HIKARI_CONNECTIONTIMEOUT=30000 -e SPRING_FLYWAY_CONNECTRETRIES=3 -e "SPRING_DATA_REDIS_DATABASE=$(if($BrowserOnly){13}else{14})" -e COOKIE_SECURE=false -p 127.0.0.1::8080 api
    if ($LASTEXITCODE) {throw 'Cannot launch isolated API'}
    $port=docker port $name 8080/tcp
    $env:SENTINEL_TEST_URL="http://$port"
    $ready=$false
    for ($i=0;$i -lt 90;$i++){
        try {
            $live=Invoke-RestMethod "$env:SENTINEL_TEST_URL/health/live" -TimeoutSec 4
            if ($live.status -eq 'UP') {$ready=$true;break}
        } catch {Start-Sleep 2}
        if ((docker inspect --format '{{.State.Status}}' $name) -eq 'exited'){break}
    }
    if (!$ready){throw 'Test API failed to start'}
    $integrationExit=0
    if(!$BrowserOnly){
    $worker="$name-monitor"
    docker compose run -d --no-deps --name $worker -e "API_URL=http://${name}:8080" -e "PREDICTION_TOPIC=$name" monitor
    if ($LASTEXITCODE) {throw 'Cannot launch test monitor'}
    if($Resilience){
        $env:SX_DRILL_WORKER=$worker
        uv run --project ai-engine --frozen python tests/integration/resilience.py
        if($LASTEXITCODE){throw "Load or worker recovery failed"}
        for($attempt=0;$attempt -lt 80;$attempt++){
            $counts=docker compose exec -T postgres psql -U sentinel -d $database -Atc "select count(*),count(result) from sentinel_core.monitoring_windows"
            if($counts -match '^([1-9][0-9]*)\|\1$'){break}
            Start-Sleep 3
        }
        Write-Host "Submitted and completed windows $counts"
        if($attempt -eq 80){throw 'Queue failed to drain'}
        ./scripts/verify-restore.ps1 -Database $database
        return
    }
    $cortex="$name-cortex"
    docker compose run -d --no-deps --name $cortex -e "API_URL=http://${name}:8080" -e "INVESTIGATION_TOPIC=$name.investigations" cortex
    if ($LASTEXITCODE) {throw "Cannot launch test Cortex"}
    uv run --project ai-engine --frozen pytest -q tests/integration --tb=short
    $integrationExit=$LASTEXITCODE
    $spec=Invoke-RestMethod "$env:SENTINEL_TEST_URL/v3/api-docs"
    if (!$spec.paths.'/api/v1/projects'.post){throw 'Missing projects in OpenAPI'}
    Write-Host 'PASS generated OpenAPI'
    }
    if($Pilot -and !$BrowserOnly){./scripts/verify-restore.ps1 -Database $database}
    if($BrowserOnly){

        $site="$name-site"
        $conf=Join-Path $PWD ".local/$site.conf"
        New-Item -Force -ItemType Directory .local | Out-Null
        (Get-Content frontend/default.conf -Raw).Replace('api:8080',"${name}:8080") | Set-Content $conf -Encoding utf8NoBOM
        try{
            docker compose run -d --no-deps --name $site -v "${conf}:/etc/nginx/conf.d/default.conf:ro" -p 127.0.0.1::80 web
            if($LASTEXITCODE){throw 'Web startup failed'}
            $env:SX_BROWSER_URL="http://$(docker port $site 80/tcp)"
            node tests/browser/pilot.mjs
            if($LASTEXITCODE){throw 'Browser pilot failed'}
        }finally{
            docker rm -f $site | Out-Null
            Remove-Item Env:SX_BROWSER_URL -ErrorAction SilentlyContinue
        }
    }
    if ($integrationExit) {throw 'Integration checks failed'}
} finally {
    if ($name -match '^sx-check-[0-9a-f]{32}$') {
        if ($cortex -eq "$name-cortex") {
            docker logs --tail 30 $cortex 2>&1 | Set-Content cortex-test.log
            docker rm -f $cortex | Out-Null
        }
        if ($worker -eq "$name-monitor") {
            docker logs --tail 30 $worker 2>&1 | Set-Content phase3-worker.log
            docker rm -f $worker | Out-Null
        }
        docker logs --tail 30 $name 2>&1 | Set-Content phase2-test.log
        docker rm -f $name | Out-Null
    }
    if ($database -match '^sx_test_[0-9a-f]{32}$') {
        docker compose exec -T postgres dropdb -U sentinel $database
    }
    Remove-Item Env:SENTINEL_TEST_URL -ErrorAction SilentlyContinue
}
