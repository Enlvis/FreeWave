# Instaluje instalator na Windows i uruchamia aplikację kilka razy, także z zapisaną historią słuchania.
$ErrorActionPreference = 'Continue'
$setup = (Get-ChildItem *windows.exe | Select-Object -First 1).FullName
Start-Process $setup -ArgumentList '/VERYSILENT','/SUPPRESSMSGBOXES','/NORESTART' -Wait
$app = "$env:LOCALAPPDATA\Programs\FreeWave\FreeWave.exe"
$data = "$env:USERPROFILE\.freewave"
$script:failed = 0
Write-Output "::notice::zainstalowano: $(Test-Path $app)"
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
function Shot($name) {
    New-Item -ItemType Directory -Force shots | Out-Null
    $b = [System.Windows.Forms.SystemInformation]::VirtualScreen
    $img = New-Object System.Drawing.Bitmap $b.Width, $b.Height
    $g = [System.Drawing.Graphics]::FromImage($img)
    $g.CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size)
    $img.Save("$PWD\shots\$name.png"); $g.Dispose(); $img.Dispose()
}
function Run($name, $close) {
    $p = Start-Process $app -PassThru -WorkingDirectory (Split-Path $app)
    Start-Sleep 30
    $alive = @(Get-Process FreeWave -ErrorAction SilentlyContinue)
    $window = @($alive | Where-Object { $_.MainWindowHandle -ne 0 }).Count
    Shot $name
    $kind = if ($alive.Count -gt 0 -and $window -gt 0) { 'notice' } else { $script:failed++; 'error' }
    Write-Output "::${kind}::${name}: procesy $($alive.Count), okna $window"
    if ($close) {
        $alive | ForEach-Object { if ($_.MainWindowHandle -ne 0) { $null = $_.CloseMainWindow() } }
        Start-Sleep 10
        $left = @(Get-Process FreeWave -ErrorAction SilentlyContinue).Count
        $kind = if ($left -eq 0) { 'notice' } else { $script:failed++; 'error' }
        Write-Output "::${kind}::${name}: po zamknięciu zostało procesów $left"
    }
}
Remove-Item $data -Recurse -Force -ErrorAction SilentlyContinue
Run 'pierwsze' $true
Run 'drugie' $true
New-Item -ItemType Directory -Force $data | Out-Null
$song = '["https://archive.org/download/testmp3testfile/mpthreetest.mp3","Test","Archive","","https://archive.org/services/img/testmp3testfile","https://archive.org/details/testmp3testfile",""]'
$state = '{"songs":[],"guests":[' + $song + '],"likes":[],"recent":["https://archive.org/download/testmp3testfile/mpthreetest.mp3"],"playlists":[],"lyrics":{},"host":"","jamendo":"","language":"pl","sharing":true,"nick":"","flowing":true,"taste":{"events":3,"marks":{"g:Rock":[4.0,1798562485730]},"heard":{},"skipped":{}}}'
[IO.File]::WriteAllText("$data\library.json", $state)
Run 'po-sluchaniu' $true
Run 'po-sluchaniu-drugi-raz' $false
Run 'gdy-poprzednie-okno-otwarte' $false
Get-ChildItem "$env:LOCALAPPDATA\Programs\FreeWave" -Recurse -Filter 'hs_err*' | ForEach-Object { Get-Content $_.FullName -TotalCount 40 }
Get-Process FreeWave -ErrorAction SilentlyContinue | Stop-Process -Force
exit [int]($script:failed -gt 0)
