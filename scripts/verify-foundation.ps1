param([switch]$ApplicationsOnly, [switch]$InfrastructureOnly, [switch]$Restart)
$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."

if ($ApplicationsOnly -and $InfrastructureOnly) { throw 'Choose one scope or omit both for all checks.' }
function Invoke-Stack {
    $result = & docker compose @args
    if ($LASTEXITCODE -ne 0) { throw "Compose operation failed ($LASTEXITCODE)" }
    return ($result -join [Environment]::NewLine).Trim()
}

function Assert-Equal($actual, $expected, $label) {
    if ($actual -ne $expected) { throw "Failed check: $label" }
    Write-Host "PASS $label"
}

function Wait-Readiness([int]$expected) {
    for ($attempt=0; $attempt -lt 40; $attempt++) {
        try { $code = (Invoke-WebRequest -UseBasicParsing "$api/health/ready" -TimeoutSec 5).StatusCode }
        catch { $code = [int]$_.Exception.Response.StatusCode }
        if ($code -eq $expected) { return }
        Start-Sleep -Seconds 2
    }
    throw "Readiness did not reach $expected"
}

if ((Invoke-Stack config --format json | ConvertFrom-Json).name -ne 'sentinel-foundation') {
    throw 'Run only against the sentinel-foundation development project.'
}
if (-not $ApplicationsOnly) {
$id = [guid]::NewGuid().ToString()
$topic = "foundation.probe.$id"
$psql = @('exec','-T','postgres','psql','-U','sentinel','-At','-v','ON_ERROR_STOP=1','-c')
$mc = 'export MC_HOST_local="http://$MINIO_ROOT_USER:$MINIO_ROOT_PASSWORD@localhost:9000"; '
$kafka = @('exec','-T','-e','KAFKA_HEAP_OPTS=-Xms32M -Xmx128M','kafka')
Assert-Equal (Invoke-Stack @psql "SELECT '[1,2]'::vector <-> '[4,6]'::vector") '5' 'pgvector distance'
Invoke-Stack @psql "CREATE TABLE IF NOT EXISTS foundation_probe(id uuid primary key); INSERT INTO foundation_probe VALUES ('$id')" | Out-Null
Invoke-Stack exec -T redis redis-cli SET "probe:$id" $id EX 3600 | Out-Null
Invoke-Stack exec -T minio sh -ec ($mc + "mc mb --ignore-existing local/foundation; printf '%s' '$id' | mc pipe local/foundation/$id") | Out-Null
Invoke-Stack @kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --create --topic $topic --partitions 1 --replication-factor 1 | Out-Null
Invoke-Stack @kafka sh -ec "echo $id | /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --topic $topic" | Out-Null

if ($Restart) {
    Invoke-Stack restart postgres redis kafka minio | Out-Null
    Invoke-Stack up -d --wait postgres redis kafka minio | Out-Null
}
Assert-Equal (Invoke-Stack @psql "SELECT id FROM foundation_probe WHERE id='$id'") $id 'PostgreSQL persistence'
Assert-Equal (Invoke-Stack exec -T redis redis-cli GET "probe:$id") $id 'Redis round trip'
Assert-Equal (Invoke-Stack exec -T minio sh -ec ($mc + "mc cat local/foundation/$id")) $id 'MinIO object'
Assert-Equal (Invoke-Stack @kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:9092 --topic $topic --partition 0 --offset earliest --max-messages 1 --timeout-ms 120000) $id 'Kafka delivery'
Invoke-Stack @kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --delete --topic $topic | Out-Null
Invoke-Stack @psql "DELETE FROM foundation_probe WHERE id='$id'" | Out-Null
Invoke-Stack exec -T minio sh -ec ($mc + "mc rm local/foundation/$id") | Out-Null
}
if ($InfrastructureOnly) { return }

$api = 'http://' + (Invoke-Stack port api 8080)
$web = 'http://' + (Invoke-Stack port web 80)
Wait-Readiness 200
$sample = Invoke-RestMethod "$web/api/v1/system/status"
Assert-Equal $sample.checks.'AI engine' $true 'Java to Python via web proxy'
Assert-Equal ((Invoke-WebRequest -UseBasicParsing $web).Content.Contains('SENTINEL X')) $true 'Web shell'
$invalid = @'
import http.client, uuid
c = http.client.HTTPConnection("localhost", 8000, timeout=5)
c.request("GET", "/internal/probe", headers={"Authorization":"Bearer invalid","X-Correlation-Id":str(uuid.uuid4())})
print(c.getresponse().status)
'@
Assert-Equal (Invoke-Stack exec -T ai python -c $invalid) '401' 'Invalid credentials rejected'
if ($Restart) {
    try {
        Invoke-Stack stop ai | Out-Null
        Wait-Readiness 503
        Assert-Equal (Invoke-RestMethod "$api/health/live").status 'UP' 'API survives AI downtime'
    } finally { Invoke-Stack start ai | Out-Null }
    Wait-Readiness 200
    Write-Host 'PASS recovery'
}


