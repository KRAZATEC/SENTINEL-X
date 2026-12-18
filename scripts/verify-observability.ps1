$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$env:OTEL_EXPORTER_OTLP_ENDPOINT='http://otel:4318'
try {
 docker compose --profile observability up -d --no-deps --wait --wait-timeout 420 otel prometheus grafana ai
 if($LASTEXITCODE){throw 'Observability startup failed'}
 docker compose --profile observability exec -T prometheus promtool check config /etc/prometheus/prometheus.yml
 if($LASTEXITCODE){throw 'Prometheus rules invalid'}
 $code=@"
import httpx, time
with httpx.Client(trust_env=False, timeout=12) as c:
    for i in range(36):
        try:
            assert c.get('http://ai:8000/health/ready').is_success
            assert c.get('http://grafana:3000/api/health').json()['database']=='ok'
            data=c.get('http://prometheus:9090/api/v1/query',params={'query':'up{job="sentinel"}'}).json()
            assert data['data']['result'][0]['value'][1]=='1'
            print('PASS Grafana health and API scrape')
            break
        except (httpx.HTTPError,AssertionError,IndexError,KeyError):
            time.sleep(5)
    else:
        raise SystemExit('Waiting for dashboard and scrape failed')
"@
 $code | docker compose exec -T ai .venv/bin/python -
 if($LASTEXITCODE){throw 'Health or scrape failed'}
 $pw=if($env:GRAFANA_PASSWORD){$env:GRAFANA_PASSWORD}else{((Get-Content .env | Where-Object {$_ -match '^GRAFANA_PASSWORD='}) -split '=',2)[1]}
 if(!$pw){throw 'Configure Grafana admin for dashboard verification'}
 $auth=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("admin:$pw"))
 $dashboard=Invoke-RestMethod http://127.0.0.1:3000/api/dashboards/uid/sx-ops -NoProxy -MaximumRedirection 0 -Headers @{Authorization="Basic $auth"}
 if(!$dashboard.dashboard.panels.Count){throw 'Dashboard not provisioned'}
 Write-Host "PASS Grafana dashboard $($dashboard.dashboard.panels.Count) panels"
 Start-Sleep 15
 if(!(docker compose --profile observability logs --since 5m otel | Select-String 'Traces|spans')){throw 'No trace observed'}
 Write-Host 'PASS collector received spans'
}finally{
 Remove-Item Env:OTEL_EXPORTER_OTLP_ENDPOINT -ErrorAction SilentlyContinue
}
