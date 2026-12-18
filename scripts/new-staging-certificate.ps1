$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$dir=Join-Path $PWD '.local/tls'
New-Item -ItemType Directory -Force $dir | Out-Null
if(Test-Path "$dir/server.key"){throw 'Existing private key preserved'}
$key=[Security.Cryptography.RSA]::Create(3072)
try{
 $req=[Security.Cryptography.X509Certificates.CertificateRequest]::new('CN=localhost',$key,[Security.Cryptography.HashAlgorithmName]::SHA256,[Security.Cryptography.RSASignaturePadding]::Pkcs1)
 $san=[Security.Cryptography.X509Certificates.SubjectAlternativeNameBuilder]::new()
 $san.AddDnsName('localhost')
 $san.AddIpAddress([Net.IPAddress]::Loopback)
 $req.CertificateExtensions.Add($san.Build())
 $cert=$req.CreateSelfSigned([DateTimeOffset]::UtcNow.AddMinutes(-5),[DateTimeOffset]::UtcNow.AddDays(30))
 $key.ExportPkcs8PrivateKeyPem() | Out-File "$dir/server.key" -Encoding ascii -NoClobber
 $cert.ExportCertificatePem() | Out-File "$dir/server.crt" -Encoding ascii -NoClobber
 $cert.Dispose()
}finally{$key.Dispose()}
