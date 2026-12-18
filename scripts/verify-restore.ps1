param([Parameter(Mandatory)][ValidatePattern('^sx_test_[a-f0-9]{32}$')][string]$Database)
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$copy='sx_restore_'+[guid]::NewGuid().ToString('N')
$archive="/tmp/$copy.dump"
function Invoke-DatabaseCommand {
 docker compose exec -T postgres @args
 if($LASTEXITCODE){throw 'PostgreSQL recovery command failed'}
}
function Get-DatabaseCounts([string]$db) {
 Invoke-DatabaseCommand psql -U sentinel -d $db -At -v ON_ERROR_STOP=1 -c 'set search_path to sentinel_core,public; select (select count(*) from users),(select count(*) from projects),(select count(*) from incidents),(select count(*) from investigations),(select count(*) from response_effects),(select count(*) from documents),(select count(*) from monitoring_windows);'
}
Invoke-DatabaseCommand createdb -U sentinel $copy
try {
 $before=Get-DatabaseCounts $Database
 Invoke-DatabaseCommand pg_dump -U sentinel -Fc -f $archive $Database
 Invoke-DatabaseCommand pg_restore -U sentinel --exit-on-error --single-transaction -d $copy $archive
 $after=Get-DatabaseCounts $copy
 if(($before -join '') -ne ($after -join '')){throw 'Restored counts differ'}
 Write-Host "PASS PostgreSQL restore counts $after"
}finally{
 if($copy -match '^sx_restore_[a-f0-9]{32}$'){
  Invoke-DatabaseCommand dropdb -U sentinel $copy
  Invoke-DatabaseCommand unlink $archive
 }
}
