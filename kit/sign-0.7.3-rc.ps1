# RBSB-Weather for Android: sign the 0.7.3 release candidate and the 0.7.2.1 rollback with your
# release key on WINDOWS (Windows PowerShell 5.1; no WSL, no Linux). The Windows version of
# sign-0.7.3-rc.sh + sign-candidate.sh: the same signing as the Release workflow (the test key hands
# over to your release key, same capabilities), the same checks, the same file names.
#
#   Double-click SIGN-0.7.3-ON-WINDOWS.cmd   (or: powershell -ExecutionPolicy Bypass -File sign-0.7.3-rc.ps1)
#
# Needs, in this folder: apksigner.jar (Google's Android build tools), rbsb-test.keystore and the two
# NOT-INSTALLABLE_needs-signing_*.apk files. Needs Java 8 or newer: if there's none, it offers to
# download a portable Java (Eclipse Temurin) into this folder, checked against its published SHA-256.
# Your key is read from where it is (a USB stick is fine) and never copied; the password is asked for
# once and kept only in memory while signing.
# Created By Shane BlackbuRn
#
# ASCII only on purpose: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2.0
$Here = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location -LiteralPath $Here

$In0721  = 'NOT-INSTALLABLE_needs-signing_0.7.2.1-rollback.apk'
$In073   = 'NOT-INSTALLABLE_needs-signing_0.7.3.apk'
$Sha0721 = '36df135ab542e628b8ddf59b17f862a6c39a9093ac2e3650e042abf62633e504'
$Sha073  = '3c83d1679e7a0d9798297da2ce72d03bf427770c02e9e655aa71eaebef46a81f'
$Out0721 = 'ROLLBACK-ONLY-IF-NEEDED_RBSB-Weather-Android_0.7.2.1.apk'
$Out073  = 'READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk'
$JarSha  = '2defad215d7ff52968a409cde528cdaef7918b115e276b8e3378ca7a178e4180'   # Android build tools 37.0.0, lib/apksigner.jar
$TestCert = 'a9618b324c0ed08d0850953843fe7d6ea4aef6353ccaaffc3e6e53ad4a36e87c'
$ReleaseCert = '02f6fc5fb6aed7bc036d51bb95f05de73d3ba7571f5b9665711efbb5dc7a2a60'
if ($env:RBSB_RELEASE_CERT) { $ReleaseCert = $env:RBSB_RELEASE_CERT.ToLower() }   # rehearsals with a throwaway key only
$Alias = 'rbsb-release'
if ($env:RBSB_KEY_ALIAS) { $Alias = $env:RBSB_KEY_ALIAS }
$WantCaps = 'Has installed data capability: true;Has shared UID capability : false;Has permission capability : true;Has rollback capability : false;Has auth capability : false;'

function Stop-Signing([string]$why) {
    Write-Host ''
    Write-Host "STOPPED: $why" -ForegroundColor Red
    Write-Host 'Nothing to install. Send Claude the message above.' -ForegroundColor Red
    if ($env:RBSB_SP) { Remove-Item Env:RBSB_SP -ErrorAction SilentlyContinue }
    exit 1
}
function Get-Sha256([string]$path) { (Get-FileHash -Algorithm SHA256 -LiteralPath $path).Hash.ToLower() }
function Norm([string]$s) { ($s -replace '[:\s]', '').ToLower() }
# Signer certificates from "apksigner verify --print-certs". Older apksigner prints
# "Signer #1 certificate SHA-256 digest: ..", newer (build tools 33+) "V3.0 Signer: certificate SHA-256 digest: ..".
function Get-SignerCerts([string]$text) {
    @([regex]::Matches($text, '(?m)^(?:Signer #\d+|V\d(?:\.\d)? Signer:) certificate SHA-256 digest: ([0-9a-fA-F:]+)') | ForEach-Object { Norm $_.Groups[1].Value } | Select-Object -Unique)
}

# Runs a program and returns @{Code; Out}. Native stderr never becomes a PowerShell error (5.1 safe).
function Invoke-Tool([string]$exe, [string[]]$argList) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $exe
    $psi.Arguments = ($argList | ForEach-Object { if ($_ -match '[\s"]') { '"' + ($_ -replace '"', '\"') + '"' } else { $_ } }) -join ' '
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.WorkingDirectory = $Here
    $p = [System.Diagnostics.Process]::Start($psi)
    $errTask = $p.StandardError.ReadToEndAsync()
    $out = $p.StandardOutput.ReadToEnd()
    $p.WaitForExit()
    @{ Code = $p.ExitCode; Out = ($out + $errTask.Result) }
}

function Get-JavaMajor([string]$exe) {
    try { $r = Invoke-Tool $exe @('-version') } catch { return 0 }
    if ($r.Out -match 'version "1\.(\d+)') { return [int]$Matches[1] }
    if ($r.Out -match 'version "(\d+)') { return [int]$Matches[1] }
    return 0
}

function Find-Java {
    $local = Get-ChildItem -LiteralPath $Here -Directory -Filter '*jre*' -ErrorAction SilentlyContinue |
        ForEach-Object { Join-Path $_.FullName 'bin\java.exe' } | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if ($local -and (Get-JavaMajor $local) -ge 8) { return $local }
    if ($env:RBSB_NO_SYSTEM_JAVA -ne '1') {
        foreach ($c in @((Get-Command java.exe -ErrorAction SilentlyContinue), $(if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' }))) {
            if (-not $c) { continue }
            $p = if ($c -is [string]) { $c } else { $c.Path }
            if ((Test-Path -LiteralPath $p) -and (Get-JavaMajor $p) -ge 8) { return $p }
        }
    }
    return $null
}

function Get-PortableJava {
    Write-Host 'Java (8 or newer) was not found on this computer.'
    if ($env:RBSB_ASSUME_YES -ne '1') {
        $a = Read-Host 'Download a portable Java (Eclipse Temurin 17, about 45 MB) into this folder? It is not installed system-wide. [Y/N]'
        if ($a -notmatch '^[Yy]') { Stop-Signing 'Java is needed. Install Java from adoptium.net, or answer Y.' }
    }
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $info = Invoke-RestMethod -UseBasicParsing 'https://api.adoptium.net/v3/assets/latest/17/hotspot?os=windows&architecture=x64&image_type=jre&vendor=eclipse'
    $pkg = @($info)[0].binary.package
    $zip = Join-Path $Here $pkg.name
    Write-Host "Downloading $($pkg.name) ..."
    $old = $ProgressPreference; $ProgressPreference = 'SilentlyContinue'
    Invoke-WebRequest -UseBasicParsing -Uri $pkg.link -OutFile $zip
    $ProgressPreference = $old
    if ((Get-Sha256 $zip) -ne $pkg.checksum.ToLower()) { Remove-Item -LiteralPath $zip; Stop-Signing 'the Java download did not match its published SHA-256' }
    Write-Host 'Java download checked (SHA-256 OK). Unpacking ...'
    Expand-Archive -LiteralPath $zip -DestinationPath $Here -Force
    Remove-Item -LiteralPath $zip
    $j = Find-Java
    if (-not $j) { Stop-Signing 'the portable Java could not be started' }
    return $j
}

function Sign-One([string]$java, [string]$jar, [string]$ks, [string]$in, [string]$want, [string]$out, [string]$label) {
    Write-Host ''
    Write-Host "### $label" -ForegroundColor Cyan
    $got = Get-Sha256 $in
    if ($got -ne $want) { Stop-Signing "SHA-256 of $in is $got, expected $want (download it again)" }
    Write-Host "SHA-256 OK: $got"
    $v = Invoke-Tool $java @('-jar', $jar, 'verify', '--print-certs', $in)
    $c = Get-SignerCerts $v.Out
    if ($v.Code -ne 0 -or $c.Count -ne 1 -or $c[0] -ne $TestCert) { Stop-Signing "$in isn't a test-key build (signers: $($c -join ', '))" }
    Write-Host 'Input signed with the test key, as expected'

    $tmp = Join-Path ([IO.Path]::GetTempPath()) ('rbsb-sign-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $tmp | Out-Null
    try {
        $lin = Join-Path $tmp 'lineage.bin'; $signed = Join-Path $tmp 'signed.apk'
        $r = Invoke-Tool $java @('-jar', $jar, 'rotate', '--out', $lin,
            '--old-signer', '--ks', 'rbsb-test.keystore', '--ks-pass', 'pass:rbsbtest', '--ks-key-alias', 'rbsbtest',
            '--set-installed-data', 'true', '--set-permission', 'true', '--set-rollback', 'false', '--set-shared-uid', 'false', '--set-auth', 'false',
            '--new-signer', '--ks', $ks, '--ks-pass', 'env:RBSB_SP', '--ks-key-alias', $Alias, '--key-pass', 'env:RBSB_SP')
        if ($r.Code -ne 0) { Write-Host $r.Out; Stop-Signing 'your key could not be opened (wrong password, or not the release keystore?)' }
        $r = Invoke-Tool $java @('-jar', $jar, 'sign', '--ks', 'rbsb-test.keystore', '--ks-pass', 'pass:rbsbtest', '--ks-key-alias', 'rbsbtest',
            '--next-signer', '--ks', $ks, '--ks-pass', 'env:RBSB_SP', '--ks-key-alias', $Alias, '--key-pass', 'env:RBSB_SP',
            '--lineage', $lin, '--rotation-min-sdk-version', '28', '--out', $signed, $in)
        if ($r.Code -ne 0) { Write-Host $r.Out; Stop-Signing 'signing failed' }

        $v = Invoke-Tool $java @('-jar', $jar, 'verify', '--verbose', '--print-certs', '--min-sdk-version', '29', $signed)
        if ($v.Code -ne 0) { Write-Host $v.Out; Stop-Signing 'the signed APK does not verify' }
        if ($v.Out -notmatch 'Verified using v3 scheme \(APK Signature Scheme v3\): true') { Stop-Signing 'no v3 signature' }
        $c = Get-SignerCerts $v.Out
        if ($c.Count -ne 1) { Stop-Signing "expected one signer, found: $($c -join ', ')" }
        $s = $c[0]
        if ($s -eq $TestCert) { Stop-Signing 'signed with the TEST key' }
        if ($s -ne $ReleaseCert) { Stop-Signing "signed with an unexpected key ($s), expected $ReleaseCert" }
        $l = Invoke-Tool $java @('-jar', $jar, 'lineage', '--in', $signed, '--print-certs', '-v')
        $certs = ([regex]::Matches($l.Out, 'certificate SHA-256 digest: ([0-9a-fA-F:]+)') | ForEach-Object { Norm $_.Groups[1].Value }) -join ' '
        if ($certs -ne "$TestCert $ReleaseCert") { Stop-Signing "unexpected lineage: $certs" }
        $block = ($l.Out -split 'Signer #2 in lineage')[0]
        $caps = (($block -split "`r?`n") | Where-Object { $_ -match '^Has ' } | ForEach-Object { ($_ -replace '\s+', ' ').Trim() + ';' }) -join ''
        if ($caps -ne $WantCaps) { Stop-Signing "the test key's capabilities differ from the 0.7.2 release: $caps" }
        Write-Host "SIGNER OK: release certificate $s" -ForegroundColor Green
        Write-Host 'LINEAGE OK: test key -> release key, same capabilities as the 0.7.2 release' -ForegroundColor Green
        Move-Item -LiteralPath $signed -Destination (Join-Path $Here $out)
        $h = Get-Sha256 (Join-Path $Here $out)
        [IO.File]::WriteAllText((Join-Path $Here "$out.sha256"), "$h  $out`n")
        Write-Host "$h  $out"
    } finally {
        Remove-Item -LiteralPath $tmp -Recurse -Force -ErrorAction SilentlyContinue
    }
}

Write-Host 'RBSB-Weather for Android: signing 0.7.3 and the 0.7.2.1 rollback with your release key (Windows)'
Write-Host 'Created By Shane BlackbuRn'
Write-Host "Windows PowerShell $($PSVersionTable.PSVersion)"
foreach ($f in @('apksigner.jar', 'rbsb-test.keystore', $In073, $In0721)) {
    if (-not (Test-Path -LiteralPath (Join-Path $Here $f))) { Stop-Signing "missing in this folder: $f (put all the downloaded files in one folder)" }
}
foreach ($f in @($Out073, $Out0721)) {
    if (Test-Path -LiteralPath (Join-Path $Here $f)) { Stop-Signing "$f is already here (signed before). Move or delete it first to sign again." }
}
$jar = Join-Path $Here 'apksigner.jar'
if ((Get-Sha256 $jar) -ne $JarSha) { Stop-Signing 'apksigner.jar is not the expected file (download it again)' }
Write-Host 'apksigner.jar OK (SHA-256 checked)'

$java = Find-Java
if (-not $java) { $java = Get-PortableJava }
Write-Host "Java: $java (version $(Get-JavaMajor $java))"

$ks = $env:RBSB_KEYSTORE
if (-not $ks) { $ks = Join-Path $env:USERPROFILE 'rbsb-release-key\rbsb-release.p12' }
if (-not (Test-Path -LiteralPath $ks)) {
    Write-Host "Your release key isn't at $ks"
    $ks = (Read-Host 'Type or paste the full path to rbsb-release.p12 (for example E:\rbsb-release-key\rbsb-release.p12)').Trim().Trim('"').Trim("'")
    if (-not (Test-Path -LiteralPath $ks)) { Stop-Signing "not found: $ks" }
}
$ks = (Resolve-Path -LiteralPath $ks).Path
Write-Host "Release key: $ks"

if ($env:RBSB_SP) {
    $plain = $env:RBSB_SP          # rehearsals only
} else {
    $sec = Read-Host -AsSecureString "Password for your release key ($(Split-Path -Leaf $ks))"
    $b = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
    try { $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($b) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($b) }
}
if (-not $plain) { Stop-Signing 'no password given' }
$env:RBSB_SP = $plain; $plain = $null

try {
    # the rollback first: a READY-TO-INSTALL file only appears once the way back exists
    Sign-One $java $jar $ks $In0721 $Sha0721 $Out0721 '1 of 2: the 0.7.2.1 rollback'
    Sign-One $java $jar $ks $In073 $Sha073 $Out073 '2 of 2: 0.7.3'
} finally {
    Remove-Item Env:RBSB_SP -ErrorAction SilentlyContinue
}

Write-Host ''
Write-Host '==================================================================' -ForegroundColor Green
Write-Host ' Done. Both are signed with your release key and checked.' -ForegroundColor Green
Write-Host ''
Write-Host "  $Out073"
Write-Host '      -> copy to your phone and install (tap Update). Do not uninstall 0.7.2.'
Write-Host "  $Out0721"
Write-Host '      -> keep it; only needed if 0.7.3 has a problem.'
Write-Host ''
Write-Host ' Checksums are in the .sha256 files next to them.'
Write-Host '==================================================================' -ForegroundColor Green
exit 0
