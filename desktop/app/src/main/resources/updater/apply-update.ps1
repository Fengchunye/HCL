param(
    [Parameter(Mandatory = $true)][string]$TargetRoot,
    [Parameter(Mandatory = $true)][string]$StageRoot,
    [Parameter(Mandatory = $true)][int]$WaitProcessId,
    [Parameter(Mandatory = $true)][string]$LogFile
)

$ErrorActionPreference = 'Stop'
$target = [IO.Path]::GetFullPath($TargetRoot)
$stage = [IO.Path]::GetFullPath($StageRoot)
$payloadRoot = Split-Path -Parent $stage
$updateRoot = Split-Path -Parent $payloadRoot
$backupRoot = Join-Path $updateRoot 'backup'
$targetExe = Join-Path $target 'HaiCubeLauncher.exe'
$items = @('app', 'runtime', 'HaiCubeLauncher.exe')
$movedOld = @()
$installedNew = @()

function Write-UpdateLog {
    param([string]$Message)
    try {
        $directory = Split-Path -Parent $LogFile
        if ($directory -and -not (Test-Path -LiteralPath $directory)) {
            New-Item -ItemType Directory -Path $directory -Force | Out-Null
        }
        $line = "[{0}] {1}" -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Message
        Add-Content -LiteralPath $LogFile -Value $line -Encoding UTF8
    } catch {
    }
}

function Move-WithRetry {
    param(
        [Parameter(Mandatory = $true)][string]$Source,
        [Parameter(Mandatory = $true)][string]$Destination,
        [Parameter(Mandatory = $true)][string]$Description,
        [int]$TimeoutSeconds = 45
    )
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ($true) {
        try {
            Move-Item -LiteralPath $Source -Destination $Destination -Force -ErrorAction Stop
            return
        } catch {
            if ((Get-Date) -ge $deadline) {
                throw "Unable to move $Description`: $($_.Exception.Message)"
            }
            Start-Sleep -Milliseconds 350
        }
    }
}

function Remove-WithRetry {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [int]$TimeoutSeconds = 30
    )
    if (-not (Test-Path -LiteralPath $Path)) { return }
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ($true) {
        try {
            Remove-Item -LiteralPath $Path -Recurse -Force -ErrorAction Stop
            return
        } catch {
            if ((Get-Date) -ge $deadline) { throw }
            Start-Sleep -Milliseconds 350
        }
    }
}

function Wait-ProcessExit {
    param([int]$ProcessId, [int]$TimeoutSeconds = 90)
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while (Get-Process -Id $ProcessId -ErrorAction SilentlyContinue) {
        if ((Get-Date) -ge $deadline) {
            throw "Timed out waiting for the launcher process to exit"
        }
        Start-Sleep -Milliseconds 200
    }
}

function Wait-TargetProcesses {
    param([string]$ExePath, [int]$TimeoutSeconds = 30)
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ($true) {
        $running = @()
        try {
            $running = @(Get-Process -Name 'HaiCubeLauncher' -ErrorAction SilentlyContinue | Where-Object {
                try { $_.Path -and ($_.Path -ieq $ExePath) } catch { $false }
            })
        } catch {
            $running = @()
        }
        if ($running.Count -eq 0) { return }
        if ((Get-Date) -ge $deadline) {
            throw "HaiCubeLauncher is still running from the target directory"
        }
        Start-Sleep -Milliseconds 250
    }
}

function Start-TargetApp {
    if (-not (Test-Path -LiteralPath (Join-Path $target 'HaiCubeLauncher.exe'))) {
        return $false
    }
    try {
        Start-Process -FilePath (Join-Path $target 'HaiCubeLauncher.exe') -WorkingDirectory $target | Out-Null
        return $true
    } catch {
        Write-UpdateLog "Failed to start HaiCubeLauncher: $($_.Exception.Message)"
        return $false
    }
}

function Restore-OldVersion {
    for ($index = $installedNew.Count - 1; $index -ge 0; $index--) {
        $item = $installedNew[$index]
        $current = Join-Path $target $item
        try {
            Remove-WithRetry -Path $current -TimeoutSeconds 20
        } catch {
            Write-UpdateLog "Rollback: unable to remove new $item`: $($_.Exception.Message)"
        }
    }
    foreach ($item in $movedOld) {
        $backupItem = Join-Path $backupRoot $item
        if (Test-Path -LiteralPath $backupItem) {
            try {
                Move-WithRetry -Source $backupItem -Destination (Join-Path $target $item) -Description "backup $item" -TimeoutSeconds 20
            } catch {
                Write-UpdateLog "Rollback: unable to restore $item`: $($_.Exception.Message)"
            }
        }
    }
}

Write-UpdateLog "In-place update requested: $stage -> $target"

try {
    Wait-ProcessExit -ProcessId $WaitProcessId -TimeoutSeconds 90
    Wait-TargetProcesses -ExePath $targetExe -TimeoutSeconds 30
    Start-Sleep -Milliseconds 250

    foreach ($item in $items) {
        $sourceItem = Join-Path $stage $item
        if (-not (Test-Path -LiteralPath $sourceItem)) {
            throw "The update package is missing $item"
        }
    }
    if (-not (Test-Path -LiteralPath $backupRoot)) {
        New-Item -ItemType Directory -Path $backupRoot -Force | Out-Null
    }

    try {
        foreach ($item in $items) {
            $targetItem = Join-Path $target $item
            if (Test-Path -LiteralPath $targetItem) {
                Move-WithRetry -Source $targetItem -Destination (Join-Path $backupRoot $item) -Description "old $item"
                $movedOld += $item
            }
        }
        foreach ($item in $items) {
            $sourceItem = Join-Path $stage $item
            $targetItem = Join-Path $target $item
            Move-WithRetry -Source $sourceItem -Destination $targetItem -Description "new $item"
            $installedNew += $item
        }
    } catch {
        Write-UpdateLog "File swap failed: $($_.Exception.Message)"
        Restore-OldVersion
        if (Start-TargetApp) {
            Write-UpdateLog "Old version restarted after rollback"
        }
        exit 4
    }

    Write-UpdateLog "Files swapped; starting the new version"
    try {
        Start-Process -FilePath (Join-Path $target 'HaiCubeLauncher.exe') -WorkingDirectory $target -ErrorAction Stop | Out-Null
    } catch {
        Write-UpdateLog "New version failed to start: $($_.Exception.Message)"
        Restore-OldVersion
        Start-TargetApp | Out-Null
        exit 5
    }

    Start-Sleep -Milliseconds 300
    try {
        Remove-WithRetry -Path $backupRoot -TimeoutSeconds 15
    } catch {
        Write-UpdateLog "Cleanup: unable to remove backup: $($_.Exception.Message)"
    }
    try {
        Remove-WithRetry -Path $payloadRoot -TimeoutSeconds 15
    } catch {
        Write-UpdateLog "Cleanup: unable to remove payload: $($_.Exception.Message)"
    }
    try {
        Remove-Item -LiteralPath $updateRoot -Recurse -Force -ErrorAction SilentlyContinue
    } catch {
    }
    Write-UpdateLog "Update completed"
    exit 0
} catch {
    Write-UpdateLog "Update failed before swap: $($_.Exception.Message)"
    if ($movedOld.Count -eq 0) {
        Start-TargetApp | Out-Null
    }
    exit 6
}
