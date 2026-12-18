param([switch]$Pilot,[switch]$Resilience)
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$files=git ls-files --cached --others --exclude-standard
if ($LASTEXITCODE -or !$files) { throw 'Run in the source Git working tree' }
$files=@($files | Where-Object {$_ -notmatch '(^|/)(release|node_modules|target|dist|\.venv|__pycache__|\.git|\.idea|\.vscode)/|(^|/)\.env(?!\.example$)|\.(pem|key|log|zip|pfx|pyc|gguf|jks|db|dump)$'} | Sort-Object -Unique)
foreach($required in @('README.md','.env.example','docker-compose.yml','docs/reports/TEST_REPORT.md','ai-engine/uv.lock','frontend/package-lock.json')){
 if($required -notin $files){throw "Missing $required"}
}
New-Item -ItemType Directory -Force release | Out-Null
$path=Join-Path $PWD 'release/SENTINEL-X-local-rc.zip'
if($Pilot){$path=Join-Path $PWD "release/SENTINEL-X-private-pilot.zip"}
if($Resilience){$path=Join-Path $PWD "release/SENTINEL-X-resilience.zip"}
$stream=[IO.File]::Open($path,'Create')
try{
 $zip=[IO.Compression.ZipArchive]::new($stream,'Create')
 try{
  foreach ($file in $files){
   if((Get-Item -LiteralPath $file).Attributes -band [IO.FileAttributes]::ReparsePoint){throw "Link $file"}
   [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,(Join-Path $PWD $file),"SENTINEL-X/$file")
  }
 }finally{$zip.Dispose()}
}finally{$stream.Dispose()}
$reader=[IO.Compression.ZipFile]::OpenRead($path)
try{
 if($reader.Entries.Count -ne $files.Count){throw 'Entry count mismatch'}
 foreach($item in $reader.Entries){
  $entry=$item.Open()
  try{
   $hash=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($entry))
   if ($hash -ne (Get-FileHash -LiteralPath $item.FullName.Substring(11)).Hash){throw "Mismatch $item"}
  }finally{$entry.Dispose()}
 }
}finally{$reader.Dispose()}
$sum=(Get-FileHash $path).Hash
"$sum  $(Split-Path $path -Leaf)" | Set-Content "$path.sha256" -Encoding ascii
Write-Host "Verified $($files.Count) files $sum"
