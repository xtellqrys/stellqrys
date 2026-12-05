[CmdletBinding()]
param(
    [ValidateRange(5, 3600)]
    [int]$DurationSeconds = 300,

    [ValidateRange(1, 60)]
    [int]$IntervalSeconds = 5,

    [ValidateScript({ $_ -is [string] -and $_.Trim().Length -gt 0 })]
    [string]$OutputDirectory = (Join-Path $PSScriptRoot 'results')
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if ($IntervalSeconds -gt $DurationSeconds) {
    throw 'IntervalSeconds cannot exceed DurationSeconds.'
}

New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$csvPath = Join-Path $OutputDirectory "htr-processes-$stamp.csv"
$summaryPath = Join-Path $OutputDirectory "htr-processes-$stamp-summary.txt"
$logicalProcessors = [Environment]::ProcessorCount
$samples = [System.Collections.Generic.List[object]]::new()
$previousCpu = @{}

function Get-ProcessesToSample {
    $java = @(Get-Process -Name 'java', 'javaw' -ErrorAction SilentlyContinue)
    $launcher = @(
        Get-Process -Name 'htr-launcher', 'htr_launcher', '.gg-htrdx' -ErrorAction SilentlyContinue
    )
    @($java + $launcher) | Sort-Object Id -Unique
}

function Get-SystemMemory {
    $operatingSystem = Get-CimInstance -ClassName Win32_OperatingSystem
    $totalMb = [double]$operatingSystem.TotalVisibleMemorySize / 1024
    $freeMb = [double]$operatingSystem.FreePhysicalMemory / 1024
    [pscustomobject]@{
        TotalRamMb = $totalMb
        UsedRamMb = [math]::Max(0, $totalMb - $freeMb)
    }
}

function Capture-Baseline {
    $now = [DateTime]::UtcNow
    foreach ($process in Get-ProcessesToSample) {
        try {
            $process.Refresh()
            $previousCpu[[string]$process.Id] = [pscustomobject]@{
                CpuSeconds = $process.CPU
                CapturedAt = $now
            }
        } catch {
            # The process may exit between discovery and sampling.
        }
    }
}

Write-Host "Sampling every $IntervalSeconds seconds for $DurationSeconds seconds."
Write-Host "Keep HTR Launcher and Minecraft open. Press Ctrl+C to stop early."
Capture-Baseline
$startedAt = [DateTime]::UtcNow
$deadline = $startedAt.AddSeconds($DurationSeconds)

while ([DateTime]::UtcNow -lt $deadline) {
    Start-Sleep -Seconds ([math]::Min(
        $IntervalSeconds,
        [math]::Max(1, ($deadline - [DateTime]::UtcNow).TotalSeconds)
    ))
    $capturedAt = [DateTime]::UtcNow
    $memory = Get-SystemMemory
    $activeIds = [System.Collections.Generic.HashSet[string]]::new()

    foreach ($process in Get-ProcessesToSample) {
        try {
            $process.Refresh()
            $id = [string]$process.Id
            [void]$activeIds.Add($id)
            $cpuPercent = 0.0
            $cpuKey = $id
            $currentCpu = [double]$process.CPU
            if ($previousCpu.ContainsKey($cpuKey)) {
                $elapsed = ($capturedAt - $previousCpu[$cpuKey].CapturedAt).TotalSeconds
                if ($elapsed -gt 0) {
                    $cpuPercent = (($currentCpu - $previousCpu[$cpuKey].CpuSeconds) / $elapsed)
                    $cpuPercent = [math]::Max(0, $cpuPercent / $logicalProcessors * 100)
                }
            }
            $previousCpu[$cpuKey] = [pscustomobject]@{
                CpuSeconds = $currentCpu
                CapturedAt = $capturedAt
            }
            $category = if ($process.ProcessName -in @('java', 'javaw')) {
                'Java'
            } else {
                'Launcher'
            }
            $samples.Add([pscustomobject]@{
                TimestampUtc = $capturedAt.ToString('o')
                ElapsedSeconds = [math]::Round(($capturedAt - $startedAt).TotalSeconds, 1)
                Category = $category
                ProcessName = $process.ProcessName
                Pid = $process.Id
                WorkingSetMb = [math]::Round($process.WorkingSet64 / 1MB, 2)
                CpuPercent = [math]::Round($cpuPercent, 2)
                SystemUsedRamMb = [math]::Round($memory.UsedRamMb, 2)
                SystemTotalRamMb = [math]::Round($memory.TotalRamMb, 2)
            })
        } catch {
            # The process may exit between discovery and reading counters.
        }
    }

    foreach ($key in @($previousCpu.Keys)) {
        if (-not $activeIds.Contains([string]$key)) {
            $previousCpu.Remove($key)
        }
    }
}

$samples | Sort-Object TimestampUtc, Category, Pid |
    Export-Csv -Path $csvPath -NoTypeInformation -Encoding UTF8

$javaSamples = @($samples | Where-Object Category -eq 'Java')
$launcherSamples = @($samples | Where-Object Category -eq 'Launcher')
$systemUsed = @($samples.SystemUsedRamMb | Where-Object { $_ -ne $null })
$summaryLines = @(
    "HTR process measurement",
    "Started: $($startedAt.ToLocalTime().ToString('o'))",
    "Duration requested: $DurationSeconds seconds",
    "Interval: $IntervalSeconds seconds",
    "Samples written: $($samples.Count)",
    "CSV: $csvPath",
    "",
    "Java processes"
)

if ($javaSamples.Count -gt 0) {
    $javaByPid = $javaSamples | Group-Object Pid
    foreach ($group in $javaByPid) {
        $rss = @($group.Group.WorkingSetMb | Measure-Object -Average -Maximum)
        $cpu = @($group.Group.CpuPercent | Measure-Object -Average -Maximum)
        $processName = ($group.Group | Select-Object -First 1).ProcessName
        $summaryLines += "  PID $($group.Name) ($processName): RSS avg $([math]::Round($rss[0].Average, 2)) MB, max $([math]::Round($rss[0].Maximum, 2)) MB; CPU avg $([math]::Round($cpu[0].Average, 2))%, max $([math]::Round($cpu[0].Maximum, 2))%."
    }
} else {
    $summaryLines += '  No java/javaw processes were observed.'
}

$summaryLines += '', 'Launcher'
if ($launcherSamples.Count -gt 0) {
    $rss = $launcherSamples.WorkingSetMb | Measure-Object -Average -Maximum
    $cpu = $launcherSamples.CpuPercent | Measure-Object -Average -Maximum
    $summaryLines += "  RSS avg $([math]::Round($rss.Average, 2)) MB, max $([math]::Round($rss.Maximum, 2)) MB; CPU avg $([math]::Round($cpu.Average, 2))%, max $([math]::Round($cpu.Maximum, 2))%."
} else {
    $summaryLines += '  No HTR Launcher process was observed.'
}

$summaryLines += '', 'System RAM'
if ($systemUsed.Count -gt 0) {
    $used = $systemUsed | Measure-Object -Average -Maximum
    $total = [double](($samples.SystemTotalRamMb | Where-Object { $_ -ne $null } | Select-Object -First 1))
    $summaryLines += "  Used avg $([math]::Round($used.Average, 2)) MB of $([math]::Round($total, 2)) MB; peak $([math]::Round($used.Maximum, 2)) MB."
} else {
    $summaryLines += '  No system RAM samples were captured.'
}

$summaryLines | Set-Content -Path $summaryPath -Encoding UTF8
Get-Content $summaryPath
Write-Host "`nSaved CSV: $csvPath"
Write-Host "Saved summary: $summaryPath"
