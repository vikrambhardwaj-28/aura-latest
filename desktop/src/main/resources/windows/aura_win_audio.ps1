# Aura Music Native Windows Audio Engine (WPF PresentationCore MediaPlayer)
# Communicates via the same line-delimited stdin/stdout protocol as macOS aura-audio.
$ErrorActionPreference = "SilentlyContinue"
Add-Type -AssemblyName PresentationCore
Add-Type -AssemblyName WindowsBase

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$player = New-Object System.Windows.Media.MediaPlayer
$dispatcher = [System.Windows.Threading.Dispatcher]::CurrentDispatcher
$frame = New-Object System.Windows.Threading.DispatcherFrame

$script:isPlaying = $false
$script:currentVolume = 0.85
$script:currentRate = 1.0
$script:endedSent = $false

function Emit-Line([string]$text) {
    try {
        [Console]::Out.WriteLine($text)
        [Console]::Out.Flush()
    } catch {}
}

$player.Add_MediaOpened({
    $script:endedSent = $false
    $player.Volume = $script:currentVolume
    $player.SpeedRatio = $script:currentRate
    Emit-Line "STARTED"
})

$player.Add_MediaEnded({
    if (-not $script:endedSent) {
        $script:endedSent = $true
        $script:isPlaying = $false
        Emit-Line "ENDED"
    }
})

$player.Add_MediaFailed({
    param($sender, $args)
    $script:isPlaying = $false
    $msg = if ($args -and $args.ErrorException) { $args.ErrorException.Message } else { "playback_failed" }
    Emit-Line ("ERR|" + $msg.Replace("`r", " ").Replace("`n", " "))
})

$timer = New-Object System.Windows.Threading.DispatcherTimer
$timer.Interval = [TimeSpan]::FromMilliseconds(250)
$timer.Add_Tick({
    try {
        if ($player.Source -eq $null) { return }
        $pos = $player.Position.TotalSeconds
        $dur = if ($player.NaturalDuration.HasTimeSpan) { $player.NaturalDuration.TimeSpan.TotalSeconds } else { 0.0 }
        $playingFlag = if ($script:isPlaying) { 1 } else { 0 }
        $bufferingFlag = if ($script:isPlaying -and $player.IsBuffering) { 1 } else { 0 }
        Emit-Line ([string]::Format([System.Globalization.CultureInfo]::InvariantCulture, "POS|{0:F2}|{1:F2}|{2}|{3}", $pos, $dur, $playingFlag, $bufferingFlag))
    } catch {}
})
$timer.Start()

$stdinRunspace = [System.Management.Automation.Runspaces.RunspaceFactory]::CreateRunspace()
$stdinRunspace.Open()
$stdinPs = [PowerShell]::Create()
$stdinPs.Runspace = $stdinRunspace
[void]$stdinPs.AddScript({
    param($disp, $mp, $frm)
    while ($true) {
        $line = [Console]::In.ReadLine()
        if ($null -eq $line) {
            $disp.BeginInvoke([Action]{ $frm.Continue = $false }) | Out-Null
            break
        }
        $cmdLine = $line
        $disp.BeginInvoke([Action]{
            if ($cmdLine -eq "QUIT") {
                $mp.Stop()
                $mp.Close()
                $frm.Continue = $false
            } elseif ($cmdLine -eq "PAUSE") {
                $mp.Pause()
                $script:isPlaying = $false
            } elseif ($cmdLine -eq "RESUME") {
                $mp.Play()
                $mp.SpeedRatio = $script:currentRate
                $script:isPlaying = $true
            } elseif ($cmdLine -eq "STOP") {
                $mp.Stop()
                $mp.Close()
                $script:isPlaying = $false
            } elseif ($cmdLine.StartsWith("SEEK|")) {
                $sec = 0.0
                [double]::TryParse($cmdLine.Substring(5), [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$sec) | Out-Null
                $mp.Position = [TimeSpan]::FromSeconds([Math]::Max(0.0, $sec))
            } elseif ($cmdLine.StartsWith("VOL|")) {
                $v = 0.85
                if ([double]::TryParse($cmdLine.Substring(4), [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$v)) {
                    $script:currentVolume = [Math]::Min(1.0, [Math]::Max(0.0, $v))
                    $mp.Volume = $script:currentVolume
                }
            } elseif ($cmdLine.StartsWith("RATE|")) {
                $r = 1.0
                if ([double]::TryParse($cmdLine.Substring(5), [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$r)) {
                    $script:currentRate = [Math]::Min(2.0, [Math]::Max(0.5, $r))
                    $mp.SpeedRatio = $script:currentRate
                }
            } elseif ($cmdLine.StartsWith("PLAY|")) {
                $parts = $cmdLine.Split('|', 7)
                $uriStr = if ($parts.Length -ge 7 -and ($parts[1] -match '^\d+$')) { $parts[2] } elseif ($parts.Length -ge 2) { $parts[1] } else { "" }
                if (-not [string]::IsNullOrEmpty($uriStr)) {
                    $script:endedSent = $false
                    $script:isPlaying = $true
                    $mp.Open([Uri]::new($uriStr))
                    $mp.Volume = $script:currentVolume
                    $mp.SpeedRatio = $script:currentRate
                    $mp.Play()
                    Emit-Line "STARTED"
                }
            }
        }) | Out-Null
    }
}).AddArgument($dispatcher).AddArgument($player).AddArgument($frame)
[void]$stdinPs.BeginInvoke()

[System.Windows.Threading.Dispatcher]::PushFrame($frame)
try { $timer.Stop() } catch {}
try { $stdinPs.Dispose(); $stdinRunspace.Close() } catch {}
