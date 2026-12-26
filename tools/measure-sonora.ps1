# Repeatable, local-only device measurements. No APK changes or log upload.
[CmdletBinding()]
param(
    [ValidateSet('Startup','Home','Search','Library','Queue','Lyrics','NowPlaying','Playback','ListenTogether')]
    [string]$Scenario = 'Home',
    [ValidatePattern('^[A-Za-z][A-Za-z0-9_.]+$')]
    [string]$Package = 'moe.susil.sonora',
    [string]$Serial,
    [ValidateRange(1,20)][int]$Iterations = 5,
    [string]$PlaybackLog,
    [string]$OutputPath,
    [switch]$SelfTest
)
$ErrorActionPreference = 'Stop'

function Read-Number([string]$Text, [string]$Pattern) {
    $match = [regex]::Match($Text, $Pattern)
    if ($match.Success) { return [long]$match.Groups[1].Value }
    return $null
}

function Get-FrameSummary([string]$Text) {
    $frames = Read-Number $Text '(?m)^\s*Total frames rendered:\s*(\d+)'
    $janky = Read-Number $Text '(?m)^\s*Janky frames:\s*(\d+)'
    $percent = $null
    if ($null -ne $frames -and $frames -gt 0 -and $null -ne $janky) {
        $percent = [math]::Round(100.0 * $janky / $frames, 2)
    }
    [ordered]@{
        frames = $frames
        jankyFrames = $janky
        jankPercent = $percent
        p50FrameMs = Read-Number $Text '(?m)^\s*50th percentile:\s*(\d+)ms'
        p90FrameMs = Read-Number $Text '(?m)^\s*90th percentile:\s*(\d+)ms'
        p95FrameMs = Read-Number $Text '(?m)^\s*95th percentile:\s*(\d+)ms'
        p99FrameMs = Read-Number $Text '(?m)^\s*99th percentile:\s*(\d+)ms'
    }
}

function Get-MemorySummary([string]$Text) {
    $pss = Read-Number $Text '(?m)^\s*TOTAL PSS:\s*(\d+)'
    if ($null -eq $pss) { $pss = Read-Number $Text '(?m)^\s*TOTAL\s+(\d+)\s' }
    $rss = Read-Number $Text '(?m)TOTAL RSS:\s*(\d+)'
    [ordered]@{ totalPssKb = $pss; totalRssKb = $rss }
}

function Get-Statistics($Values) {
    $sorted = @($Values | Where-Object { $null -ne $_ } | Sort-Object)
    if ($sorted.Count -eq 0) { return $null }
    $n = $sorted.Count
    $middle = [int][math]::Floor($n / 2)
    $median = if ($n % 2) { $sorted[$middle] } else {
        ($sorted[$middle - 1] + $sorted[$middle]) / 2.0
    }
    [ordered]@{ count = $n; min = $sorted[0]; median = $median; max = $sorted[$n - 1] }
}

function Get-PlaybackSummary([string]$Text) {
    # Extract timing numbers only, never song IDs, names, URLs or raw logs.
    $selection = @([regex]::Matches($Text, 'TIMING selection to first audio:\s*(\d+)ms') |
        ForEach-Object { [long]$_.Groups[1].Value })
    $first = @([regex]::Matches($Text, 'TIMING first audio:\s*(\d+)ms') |
        ForEach-Object { [long]$_.Groups[1].Value })
    $queue = @([regex]::Matches($Text, 'TIMING selection queue ready:\s*(\d+)ms') |
        ForEach-Object { [long]$_.Groups[1].Value })
    $seam = @([regex]::Matches($Text, 'swap seam:\s*(\d+)ms of silence') |
        ForEach-Object { [long]$_.Groups[1].Value })
    [ordered]@{
        selectionToFirstAudioMs = Get-Statistics $selection
        trackStartToFirstAudioMs = Get-Statistics $first
        selectionToQueueReadyMs = Get-Statistics $queue
        qualitySwapSilenceMs = Get-Statistics $seam
    }
}

if ($SelfTest) {
    $frames = Get-FrameSummary "Total frames rendered: 200`nJanky frames: 25 (12.50%)`nJanky frames (legacy): 99`n95th percentile: 30ms"
    if ($frames.frames -ne 200 -or $frames.jankPercent -ne 12.5 -or $frames.p95FrameMs -ne 30) { throw 'Frame parser failed' }
    if ($null -ne (Get-FrameSummary 'Total frames rendered: 0').jankPercent) { throw 'Empty frame parser failed' }
    if ((Get-MemorySummary 'TOTAL PSS: 12345 TOTAL RSS: 45678').totalPssKb -ne 12345) { throw 'Modern memory parser failed' }
    if ((Get-MemorySummary "TOTAL   7788   200").totalPssKb -ne 7788) { throw 'Legacy memory parser failed' }
    if ($null -ne (Get-MemorySummary 'No process found').totalPssKb) { throw 'Missing memory parser failed' }
    if ((Get-Statistics @(100,200,300,400)).median -ne 250) { throw 'Even median failed' }
    if ((Get-Statistics @(500,100,200)).median -ne 200) { throw 'Odd median failed' }
    $play = Get-PlaybackSummary 'TIMING selection to first audio: 720ms via source; TIMING first audio: 500ms; swap seam: 80ms of silence'
    if ($play.selectionToFirstAudioMs.median -ne 720 -or $play.trackStartToFirstAudioMs.median -ne 500 -or $play.qualitySwapSilenceMs.median -ne 80) { throw 'Playback parser failed' }
    Write-Host '8 parser checks passed'
    return
}

$adb = (Get-Command adb -ErrorAction Stop).Source
$prefix = if ($Serial) { @('-s', $Serial) } else { @() }
function Invoke-Adb([string[]]$Arguments) {
    $result = & $adb @prefix @Arguments 2>&1
    $exit = $LASTEXITCODE
    $text = ($result | Out-String).Trim()
    if ($exit -ne 0 -or $text -match '(?m)^(Error:|Exception occurred)') {
        throw "ADB failed: $($Arguments -join ' ') ($exit): $text"
    }
    return $text
}

if ((Invoke-Adb @('get-state')) -ne 'device') { throw 'Connect and authorize one Android device; use -Serial if multiple are connected.' }
$packagePath = Invoke-Adb @('shell','pm','path',$Package)
if ($packagePath -notmatch '(?m)^package:') { throw "Package $Package is not installed." }
$packageInfo = Invoke-Adb @('shell','dumpsys','package',$Package)
$version = [regex]::Match($packageInfo, '(?m)^\s*versionName=(.+)$').Groups[1].Value.Trim()
$report = [ordered]@{
    schemaVersion = 1
    recordedAt = (Get-Date).ToString('o')
    scenario = $Scenario
    package = $Package
    versionName = $version
    versionCode = Read-Number $packageInfo '(?m)^\s*versionCode=(\d+)'
    deviceModel = Invoke-Adb @('shell','getprop','ro.product.model')
    androidVersion = Invoke-Adb @('shell','getprop','ro.build.version.release')
    sdk = Invoke-Adb @('shell','getprop','ro.build.version.sdk')
}
if ($Scenario -eq 'Startup') {
    Write-Host 'Cold process startup: this stops Sonora playback, but does not clear app data.'
    $confirm = Read-Host 'Type START to begin'
    if ($confirm -ne 'START') { throw 'Startup test cancelled.' }
    $measurements = @()
    for ($i = 1; $i -le $Iterations; $i++) {
        $null = Invoke-Adb @('shell','am','force-stop',$Package)
        $launch = Invoke-Adb @('shell','am','start','-W','-n',"$Package/moe.susil.sonora.MainActivity")
        $ms = Read-Number $launch '(?m)^\s*TotalTime:\s*(\d+)'
        if ($null -eq $ms -or $launch -notmatch '(?m)^\s*Status:\s*ok') { throw "Startup timing unavailable: $launch" }
        $measurements += $ms
        Write-Host "Launch $i of $Iterations : $ms ms"
        Start-Sleep -Seconds 3
    }
    $report.coldProcessLaunchMs = @($measurements)
    $report.coldProcessLaunchSummary = Get-Statistics $measurements
    $report.memoryAfter = Get-MemorySummary (Invoke-Adb @('shell','dumpsys','meminfo',$Package))
} else {
    Write-Host "Open Sonora, navigate to $Scenario, and let it settle."
    $null = Read-Host 'Press Enter when ready'
    $report.memoryBefore = Get-MemorySummary (Invoke-Adb @('shell','dumpsys','meminfo',$Package))
    $null = Invoke-Adb @('shell','dumpsys','gfxinfo',$Package,'reset')
    Write-Host "Exercise only $Scenario for 30-60 seconds. Repeat the same gestures and content on each build."
    $null = Read-Host 'Press Enter immediately when finished'
    $report.frames = Get-FrameSummary (Invoke-Adb @('shell','dumpsys','gfxinfo',$Package))
    $report.memoryAfter = Get-MemorySummary (Invoke-Adb @('shell','dumpsys','meminfo',$Package))
    if ($null -eq $report.frames.jankPercent) { Write-Warning 'No usable frame data; repeat with the app visibly rendering.' }
}
if ($PlaybackLog) {
    $report.playback = Get-PlaybackSummary (Get-Content -LiteralPath $PlaybackLog -Raw)
}
if (-not $OutputPath) {
    $OutputPath = "sonora-$($Scenario.ToLowerInvariant())-$(Get-Date -Format 'yyyyMMdd-HHmmss').json"
}
$report | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $OutputPath -Encoding UTF8
Write-Host "Saved local aggregate report: $OutputPath"
$report | ConvertTo-Json -Depth 8
