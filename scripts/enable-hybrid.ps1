$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
if(!$env:SENTINEL_OPENAI_API_KEY -and !$env:OPENAI_API_KEY){throw 'Set OPENAI_API_KEY in the current user environment'}
if(!$env:SENTINEL_OPENAI_API_KEY){$env:SENTINEL_OPENAI_API_KEY=$env:OPENAI_API_KEY}
$env:OTEL_EXPORTER_OTLP_ENDPOINT='http://otel:4318'
docker compose -f docker-compose.yml -f compose.hybrid.yml up -d --no-build --no-deps --wait --wait-timeout 600 ai
if($LASTEXITCODE){throw 'Hybrid service failed to start'}
