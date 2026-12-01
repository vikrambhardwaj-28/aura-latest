# Aura Music Fallback Windows Audio Engine (WPF PresentationCore MediaPlayer)
# Thread-safe single-runspace command queue avoiding cross-runspace Dispatcher.BeginInvoke issues.
$ErrorActionPreference = "Stop"
try {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12 -bor [Net.SecurityProtocolType]::Tls11 -bor [Net.SecurityProtocolType]::Tls
} catch {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
}
Add-Type -AssemblyName PresentationCore
Add-Type -AssemblyName WindowsBase

$utf8 = New-Object System.Text.UTF8Encoding($false)
[Console]::InputEncoding = $utf8
[Console]::OutputEncoding = $utf8
$stdoutWriter = New-Object System.IO.StreamWriter([Console]::OpenStandardOutput(), $utf8)
$stdoutWriter.AutoFlush = $true

$player = New-Object System.Windows.Media.MediaPlayer
$dispatcher = [System.Windows.Threading.Dispatcher]::CurrentDispatcher
$frame = New-Object System.Windows.Threading.DispatcherFrame
$cmdQueue = New-Object 'System.Collections.Concurrent.ConcurrentQueue[string]'

$script:currentGen = 0
$script:isPlaying = $false
$script:hasActive = $false
$script:currentVolume = 0.85
$script:currentRate = 1.0
$script:endedSent = $false

function Emit-Line([string]$text) {
    try {
        $stdoutWriter.WriteLine($text)
    } catch {}
}

$player.Add_MediaOpened({
    $script:endedSent = $false
    $script:hasActive = $true
    $player.Volume = $script:currentVolume
    $player.SpeedRatio = $script:currentRate
    if ($script:isPlaying) {
        $player.Play()
    }
    Emit-Line ("STARTED|" + $script:currentGen)
})

$player.Add_MediaEnded({
    if ($script:hasActive -and -not $script:endedSent) {
        $script:endedSent = $true
        $script:isPlaying = $false
        $script:hasActive = $false
        Emit-Line ("ENDED|" + $script:currentGen)
    }
})

$player.Add_MediaFailed({
    param($sender, $args)
    $script:isPlaying = $false
    $script:hasActive = $false
    $msg = if ($args -and $args.ErrorException) { $args.ErrorException.Message } else { "playback_failed" }
    Emit-Line ("ERR|" + $script:currentGen + "|" + $msg.Replace("`r", " ").Replace("`n", " ").Replace("|", " "))
})

$timer = New-Object System.Windows.Threading.DispatcherTimer
$timer.Interval = [TimeSpan]::FromMilliseconds(100)
$script:tickCount = 0
$timer.Add_Tick({
    $line = $null
    while ($cmdQueue.TryDequeue([ref]$line)) {
        if ($line -eq "__EOF__" -or $line -eq "QUIT") {
            try { $player.Stop(); $player.Close() } catch {}
            $frame.Continue = $false
            return
        } elseif ($line -eq "PAUSE") {
            $player.Pause()
            $script:isPlaying = $false
        } elseif ($line -eq "RESUME") {
            $player.Play()
            $player.SpeedRatio = $script:currentRate
            $script:isPlaying = $true
        } elseif ($line -eq "STOP") {
            $script:currentGen++
            try { $player.Stop(); $player.Close() } catch {}
            $script:isPlaying = $false
            $script:hasActive = $false
        } elseif ($line.StartsWith("SEEK|")) {
            $sec = 0.0
            if ([double]::TryParse($line.Substring(5), [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$sec)) {
                $player.Position = [TimeSpan]::FromSeconds([Math]::Max(0.0, $sec))
            }
        } elseif ($line.StartsWith("VOL|")) {
            $v = 0.85
            if ([double]::TryParse($line.Substring(4), [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$v)) {
                $script:currentVolume = [Math]::Min(1.0, [Math]::Max(0.0, $v))
                $player.Volume = $script:currentVolume
            }
        } elseif ($line.StartsWith("RATE|")) {
            $r = 1.0
            if ([double]::TryParse($line.Substring(5), [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$r)) {
                $script:currentRate = [Math]::Min(2.0, [Math]::Max(0.5, $r))
                $player.SpeedRatio = $script:currentRate
            }
        } elseif ($line.StartsWith("PLAY|")) {
            $parts = $line.Split([char[]]@('|'), 7)
            $gen = 0
            $uriStr = ""
            if ($parts.Length -ge 7 -and [int]::TryParse($parts[1], [ref]$gen)) {
                $uriStr = $parts[2]
            } elseif ($parts.Length -ge 2) {
                $gen = $script:currentGen + 1
                $uriStr = $parts[1]
            }
            if (-not [string]::IsNullOrEmpty($uriStr)) {
                $script:currentGen = $gen
                $script:endedSent = $false
                $script:isPlaying = $true
                $script:hasActive = $true
                try {
                    $player.Open([Uri]::new($uriStr))
                    $player.Volume = $script:currentVolume
                    $player.SpeedRatio = $script:currentRate
                    $player.Play()
                } catch {
                    $script:isPlaying = $false
                    $script:hasActive = $false
                    Emit-Line ("ERR|" + $script:currentGen + "|" + $_.Exception.Message.Replace("`r", " ").Replace("`n", " "))
                }
            }
        }
    }

    $script:tickCount++
    if (($script:tickCount % 2) -eq 0 -and $script:hasActive -and $player.Source -ne $null) {
        try {
            $pos = $player.Position.TotalSeconds
            $dur = if ($player.NaturalDuration.HasTimeSpan) { $player.NaturalDuration.TimeSpan.TotalSeconds } else { 0.0 }
            $playingFlag = if ($script:isPlaying) { 1 } else { 0 }
            $bufferingFlag = if ($script:isPlaying -and $player.IsBuffering) { 1 } else { 0 }
            Emit-Line ([string]::Format([System.Globalization.CultureInfo]::InvariantCulture, "POS|{0}|{1:F2}|{2:F2}|{3}|{4}", $script:currentGen, $pos, $dur, $playingFlag, $bufferingFlag))
        } catch {}
    }
})
$timer.Start()

$stdinRunspace = [System.Management.Automation.Runspaces.RunspaceFactory]::CreateRunspace()
$stdinRunspace.Open()
$stdinPs = [PowerShell]::Create()
$stdinPs.Runspace = $stdinRunspace
[void]$stdinPs.AddScript({
    param($queue)
    try {
        $reader = New-Object System.IO.StreamReader([Console]::OpenStandardInput(), (New-Object System.Text.UTF8Encoding($false)))
        while ($true) {
            $line = $reader.ReadLine()
            if ($null -eq $line) {
                $queue.Enqueue("__EOF__")
                break
            }
            if ($line.Length -gt 0) {
                $queue.Enqueue($line)
            }
        }
    } catch {
        $queue.Enqueue("__EOF__")
    }
}).AddArgument($cmdQueue)
[void]$stdinPs.BeginInvoke()

[System.Windows.Threading.Dispatcher]::PushFrame($frame)
try { $timer.Stop() } catch {}
try { $stdinPs.Dispose(); $stdinRunspace.Close() } catch {}
