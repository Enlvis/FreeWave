# Aktualizacja przy włączonej aplikacji, tym samym poleceniem, którego używa FreeWave, i ponowne uruchomienia. Obok działa udawany Discord.
param([string]$old, [string]$new)
$ErrorActionPreference = 'Continue'
$dir = "$env:LOCALAPPDATA\Programs\FreeWave"; $app = "$dir\FreeWave.exe"; $data = "$env:USERPROFILE\.freewave"
$script:bad = 0
$pipe = Start-Job {
    while ($true) {
        $p = New-Object System.IO.Pipes.NamedPipeServerStream('discord-ipc-0', 'InOut', 4, 'Byte', 'None')
        $p.WaitForConnection()
        try { while ($true) {
            $h = New-Object byte[] 8; if ($p.Read($h, 0, 8) -lt 8) { break }
            $n = [BitConverter]::ToInt32($h, 4); $b = New-Object byte[] $n; $null = $p.Read($b, 0, $n)
            $r = [Text.Encoding]::UTF8.GetBytes('{"cmd":"DISPATCH","evt":"READY"}')
            $p.Write([BitConverter]::GetBytes(1), 0, 4); $p.Write([BitConverter]::GetBytes($r.Length), 0, 4); $p.Write($r, 0, $r.Length); $p.Flush()
        } } catch {} ; $p.Dispose()
    }
}
function Say($ok, $text) { if (-not $ok) { $script:bad++ }; Write-Output "::$(if ($ok) {'notice'} else {'error'})::$(if ($ok) {'OK'} else {'BLAD'}) $text" }
function Open($name) {
    if (-not (Test-Path $app)) { Say $false "$name, brak FreeWave.exe"; return }
    $null = Start-Process $app -WorkingDirectory $dir -PassThru; Start-Sleep 22; Look $name
}
function Look($name) {
    $all = @(Get-Process FreeWave -ErrorAction SilentlyContinue); $w = @($all | Where-Object { $_.MainWindowHandle -ne 0 }).Count
    Say ($w -gt 0) "$name, procesy $($all.Count), okna $w"
}
function Shut { Get-Process FreeWave -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 } | ForEach-Object { $null = $_.CloseMainWindow() }; Start-Sleep 7; Say (@(Get-Process FreeWave -ErrorAction SilentlyContinue).Count -eq 0) 'proces zniknal po zamknieciu'; Get-Process FreeWave -ErrorAction SilentlyContinue | Stop-Process -Force; Start-Sleep 2 }
function Files { @(Get-ChildItem $dir -Recurse -File -ErrorAction SilentlyContinue).Count }
New-Item -ItemType Directory -Force $data | Out-Null
$song = '["https://archive.org/download/testmp3testfile/mpthreetest.mp3","Test","Archive","","",""]'
[IO.File]::WriteAllText("$data\library.json", '{"songs":[],"guests":[' + $song + '],"likes":[],"recent":["https://archive.org/download/testmp3testfile/mpthreetest.mp3"],"playlists":[],"lyrics":{},"language":"pl","sharing":true}')
Start-Process $new -ArgumentList '/VERYSILENT','/SUPPRESSMSGBOXES','/NORESTART' -Wait
$full = Files; Write-Output "::notice::plikow w pelnej instalacji: $full"
foreach ($i in 1..4) {
    Start-Process $old -ArgumentList '/VERYSILENT','/SUPPRESSMSGBOXES','/NORESTART' -Wait
    Open "stara wersja $i"
    $busy = $null
    if ($i -ge 3) {
        # Antywirus albo zamykany proces trzyma plik jeszcze chwile po zabiciu aplikacji.
        $jar = (Get-ChildItem "$dir\runtime\bin\server\jvm.dll").FullName
        $busy = Start-Job { param($f, $s) $h = [IO.File]::Open($f, 'Open', 'Read', 'Read'); Start-Sleep $s; $h.Dispose() } -ArgumentList $jar, $(if ($i -eq 3) { 12 } else { 90 })
        Start-Sleep 3
    }
    $log = "$PWD\setup-$i.log"
    $setup = Start-Process $new -PassThru -ArgumentList '/SILENT','/SUPPRESSMSGBOXES','/NORESTART','/RELAUNCH=yes',"/LOG=$log"
    # -Wait czekałoby też na otwartą przez instalator aplikację.
    if (-not $setup.WaitForExit(120000)) { Say $false "instalator $i wisi"; Stop-Process $setup -Force }
    if ($busy) { $null = Wait-Job $busy -Timeout 100 }
    Start-Sleep 22
    Say ((Files) -ge ($full - 3)) "aktualizacja $i, plikow $(Files) z $full"
    # Przy pliku zajętym na dłużej aktualizacja ma się poddać i zostawić działającą starą wersję.
    $made = [bool](Select-String -Path $log -Pattern 'Installation process succeeded')
    Say ($made -eq ($i -lt 4)) "aktualizacja $i wgrana: $made"
    Say (-not (Get-ChildItem $dir -Filter *.old)) "bez resztek po aktualizacji $i"
    if ($i -lt 4) { Look "po aktualizacji $i" }
    Shut
    Open "ponowne otwarcie $i"
    Shut
    Select-String -Path $log -Pattern 'abort|failed|in use|Rolling' | Select-Object -First 8 | ForEach-Object { "   " + $_.Line }
}
Stop-Job $pipe
exit $(if ($script:bad) { 1 } else { 0 })
