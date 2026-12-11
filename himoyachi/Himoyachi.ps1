# Himoyachi - papkadagi fayllarga kirishlarni kuzatuvchi va ruxsat so'rovchi dastur (Windows)
#
# Ishga tushirish: Himoyachi.bat ni ikki marta bosing (administrator ruxsatini so'raydi).
# O'chirish:       Himoyachi.bat -Ochirish
#
# Qanday ishlaydi:
#  1. Windows'ning o'z "fayl auditi"ni tanlangan papka uchun yoqadi.
#     Shundan keyin Windows har bir o'qish/yozish/o'chirishni qaysi dastur qilganini jurnalga yozadi.
#  2. Har soniyada shu jurnalni o'qiydi va hisoblagichlarni ko'rsatadi.
#  3. Notanish dastur papkaga kirsa, oyna chiqadi: Ruxsat / Bloklash / Faqat shu safar.
#     Bloklangan dastur keyingi safar kirganda darhol to'xtatiladi va "hujum" deb sanaladi.
#  4. Bir dastur 10 soniyada juda ko'p faylni o'zgartirsa yoki o'chirsa (shifrlovchi virus belgisi),
#     bu hujum deb belgilanadi va qayta so'raladi.

#Requires -Version 5.1
param(
    [string]$Papka,
    [switch]$Ochirish
)

$ErrorActionPreference = 'Stop'

# ---------- Administrator huquqi ----------
$identity  = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-Object Security.Principal.WindowsPrincipal $identity
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    $argList = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$PSCommandPath`"")
    if ($Papka)    { $argList += @('-Papka', "`"$Papka`"") }
    if ($Ochirish) { $argList += '-Ochirish' }
    Start-Process powershell.exe -Verb RunAs -ArgumentList $argList
    exit
}

Add-Type -AssemblyName System.Windows.Forms

# ---------- Sozlamalar ----------
$DataDir    = Join-Path $env:ProgramData 'Himoyachi'
$ConfigPath = Join-Path $DataDir 'sozlamalar.json'
$LogPath    = Join-Path $DataDir 'jurnal.csv'
New-Item -ItemType Directory -Force -Path $DataDir | Out-Null

# "Fayl tizimi" audit kategoriyasi (GUID har qanday til uchun bir xil)
$FileSystemAuditGuid = '{0CCE921D-69AE-11D9-BED3-505054503030}'

# Hech qachon to'xtatilmaydigan va avtomatik ruxsat berilgan tizim dasturlari
$TizimDasturlari = @(
    'system', 'registry', 'smss.exe', 'csrss.exe', 'wininit.exe', 'services.exe', 'lsass.exe',
    'svchost.exe', 'explorer.exe', 'msmpeng.exe', 'mpdefendercoreservice.exe', 'nissrv.exe',
    'searchindexer.exe', 'searchprotocolhost.exe', 'searchfilterhost.exe', 'dllhost.exe',
    'runtimebroker.exe', 'sihost.exe', 'taskhostw.exe'
)

# Ommaviy o'zgartirish chegarasi: shuncha yozish/o'chirish ...
$HujumChegarasi = 50
# ... shuncha soniya ichida
$HujumOynasi = 10

function Read-Config {
    $cfg = @{ Papka = $null; Ruxsat = @(); Taqiq = @() }
    if (Test-Path $ConfigPath) {
        $c = Get-Content $ConfigPath -Raw -Encoding UTF8 | ConvertFrom-Json
        $cfg.Papka  = $c.Papka
        $cfg.Ruxsat = @($c.Ruxsat | Where-Object { $_ })
        $cfg.Taqiq  = @($c.Taqiq  | Where-Object { $_ })
    }
    return $cfg
}

function Save-Config {
    [pscustomobject]@{ Papka = $script:cfg.Papka; Ruxsat = $script:cfg.Ruxsat; Taqiq = $script:cfg.Taqiq } |
        ConvertTo-Json | Set-Content $ConfigPath -Encoding UTF8
}

function New-AuditRule {
    $everyone = New-Object Security.Principal.SecurityIdentifier 'S-1-1-0'
    $rights   = [Security.AccessControl.FileSystemRights]'ReadData, WriteData, AppendData, Delete, ChangePermissions, TakeOwnership'
    $inherit  = [Security.AccessControl.InheritanceFlags]'ContainerInherit, ObjectInherit'
    $prop     = [Security.AccessControl.PropagationFlags]::None
    $flags    = [Security.AccessControl.AuditFlags]'Success, Failure'
    return New-Object Security.AccessControl.FileSystemAuditRule($everyone, $rights, $inherit, $prop, $flags)
}

$script:cfg = Read-Config

# ---------- O'chirish rejimi ----------
if ($Ochirish) {
    $target = if ($Papka) { $Papka } else { $script:cfg.Papka }
    if ($target -and (Test-Path $target)) {
        $dir = Get-Item -LiteralPath $target
        $acl = $dir.GetAccessControl([Security.AccessControl.AccessControlSections]::Audit)
        [void]$acl.RemoveAuditRule((New-AuditRule))
        $dir.SetAccessControl($acl)
        Write-Host "Papka auditi o'chirildi: $target"
    }
    auditpol /set /subcategory:"$FileSystemAuditGuid" /success:disable /failure:disable | Out-Null
    Write-Host "Windows fayl auditi o'chirildi. Sozlamalar va jurnal saqlanib qoldi: $DataDir"
    Read-Host "Yopish uchun Enter bosing"
    exit
}

# ---------- Papkani tanlash ----------
if (-not $Papka) { $Papka = $script:cfg.Papka }
if (-not $Papka -or -not (Test-Path -LiteralPath $Papka)) {
    $dlg = New-Object System.Windows.Forms.FolderBrowserDialog
    $dlg.Description = 'Himoya qilinadigan papkani tanlang'
    if ($dlg.ShowDialog() -ne [System.Windows.Forms.DialogResult]::OK) { exit }
    $Papka = $dlg.SelectedPath
}
$Papka = (Get-Item -LiteralPath $Papka).FullName.TrimEnd('\')
$script:cfg.Papka = $Papka
Save-Config

# ---------- Auditni yoqish ----------
Write-Host "Windows fayl auditi yoqilmoqda..."
auditpol /set /subcategory:"$FileSystemAuditGuid" /success:enable /failure:enable | Out-Null

$dir = Get-Item -LiteralPath $Papka
$acl = $dir.GetAccessControl([Security.AccessControl.AccessControlSections]::Audit)
$acl.AddAuditRule((New-AuditRule))
$dir.SetAccessControl($acl)

# Xavfsizlik jurnali tez to'lmasligi uchun hajmini kamida 200 MB qilamiz
try {
    $log = Get-WinEvent -ListLog Security
    if ($log.MaximumSizeInBytes -lt 200MB) { wevtutil sl Security /ms:209715200 | Out-Null }
} catch { }

# ---------- Holat ----------
$start   = Get-Date
$stat    = @{ Jami = 0; Ruxsatli = 0; Hujum = 0; Toxtatilgan = 0 }
$dasturlar   = @{}                                  # yo'l -> @{ Soni; Holat }
$songgilar   = New-Object System.Collections.Generic.List[object]
$sessiyaRux  = New-Object System.Collections.Generic.HashSet[string]([StringComparer]::OrdinalIgnoreCase)
$ozgarishlar = @{}                                  # yo'l -> navbat (vaqtlar)
$hujumSoraldi = @{}                                 # yo'l -> oxirgi so'ralgan vaqt

$owner = New-Object System.Windows.Forms.Form
$owner.TopMost = $true

try   { $lastId = (Get-WinEvent -LogName Security -MaxEvents 1).RecordId }
catch { $lastId = 0 }

function Get-AccessType([long]$mask) {
    if ($mask -band 0x10000) { return "O'chirish" }
    if ($mask -band 0xC0000) { return "Ruxsatni o'zgartirish" }
    if ($mask -band 0x6)     { return 'Yozish' }
    if ($mask -band 0x1)     { return "O'qish" }
    return 'Boshqa'
}

function Test-Tizim([string]$exe) {
    $leaf = (Split-Path $exe -Leaf).ToLower()
    return ($TizimDasturlari -contains $leaf)
}

function Stop-Dastur([long]$procId, [string]$exe) {
    if (Test-Tizim $exe) { return $false }
    $p = Get-Process -Id $procId -ErrorAction SilentlyContinue
    if ($p -and $p.Path -and ($p.Path -ieq $exe)) {
        Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
        $script:stat.Toxtatilgan++
        return $true
    }
    return $false
}

function Ask-User([string]$title, [string]$text) {
    $buttons = [System.Windows.Forms.MessageBoxButtons]::YesNoCancel
    $icon    = [System.Windows.Forms.MessageBoxIcon]::Warning
    $text   += "`n`nHa - doimiy ruxsat berish`nYo'q - bloklash (dasturni to'xtatish)`nBekor qilish - faqat shu safar ruxsat"
    return [System.Windows.Forms.MessageBox]::Show($owner, $text, $title, $buttons, $icon)
}

function Add-Taqiq([string]$exe) {
    if ($script:cfg.Taqiq -notcontains $exe) { $script:cfg.Taqiq += $exe }
    $script:cfg.Ruxsat = @($script:cfg.Ruxsat | Where-Object { $_ -ne $exe })
    Save-Config
}

function Add-Ruxsat([string]$exe) {
    if ($script:cfg.Ruxsat -notcontains $exe) { $script:cfg.Ruxsat += $exe }
    $script:cfg.Taqiq = @($script:cfg.Taqiq | Where-Object { $_ -ne $exe })
    Save-Config
}

function Write-Jurnal($vaqt, $exe, $procId, $user, $fayl, $tur, $holat) {
    $row = [pscustomobject]@{
        Vaqt = $vaqt.ToString('yyyy-MM-dd HH:mm:ss'); Dastur = $exe; PID = $procId
        Foydalanuvchi = $user; Fayl = $fayl; Amal = $tur; Holat = $holat
    }
    $row | Export-Csv -Path $LogPath -Append -NoTypeInformation -Encoding UTF8
    $script:songgilar.Insert(0, $row)
    if ($script:songgilar.Count -gt 8) { $script:songgilar.RemoveAt(8) }
}

function Update-Dastur([string]$exe, [string]$holat) {
    if (-not $script:dasturlar.ContainsKey($exe)) { $script:dasturlar[$exe] = @{ Soni = 0; Holat = $holat } }
    $script:dasturlar[$exe].Soni++
    $script:dasturlar[$exe].Holat = $holat
}

# Ommaviy o'zgartirishni tekshiradi: chegaradan oshsa $true
function Test-Ommaviy([string]$exe, [datetime]$vaqt) {
    if (-not $script:ozgarishlar.ContainsKey($exe)) {
        $script:ozgarishlar[$exe] = New-Object System.Collections.Generic.Queue[datetime]
    }
    $q = $script:ozgarishlar[$exe]
    $q.Enqueue($vaqt)
    while ($q.Count -gt 0 -and ($vaqt - $q.Peek()).TotalSeconds -gt $HujumOynasi) { [void]$q.Dequeue() }
    return ($q.Count -ge $HujumChegarasi)
}

function Handle-Event($e) {
    $x = [xml]$e.ToXml()
    $d = @{}
    foreach ($n in $x.Event.EventData.Data) { $d[$n.Name] = $n.'#text' }

    $fayl = $d['ObjectName']
    if (-not $fayl -or -not $fayl.StartsWith($Papka, [StringComparison]::OrdinalIgnoreCase)) { return }

    $exe = $d['ProcessName']
    if (-not $exe -or $exe -eq '-') { $exe = 'System' }
    $procId = 0
    try { $procId = [Convert]::ToInt64($d['ProcessId'], 16) } catch { }
    $mask = 0
    try { $mask = [Convert]::ToInt64($d['AccessMask'], 16) } catch { }
    $tur   = Get-AccessType $mask
    $user  = $d['SubjectUserName']
    $vaqt  = $e.TimeCreated
    $rad   = ($e.Id -eq 4656)   # Windows o'zi rad etgan urinish

    $script:stat.Jami++

    if ($rad) {
        $script:stat.Hujum++
        Update-Dastur $exe 'Rad etildi'
        Write-Jurnal $vaqt $exe $procId $user $fayl $tur 'Windows rad etdi (hujum urinishi)'
        return
    }

    $ozgartirish = ($tur -ne "O'qish" -and $tur -ne 'Boshqa')
    if ($ozgartirish -and -not (Test-Tizim $exe) -and (Test-Ommaviy $exe $vaqt)) {
        $oxirgi = $script:hujumSoraldi[$exe]
        if (-not $oxirgi -or ((Get-Date) - $oxirgi).TotalSeconds -gt 60) {
            $script:hujumSoraldi[$exe] = Get-Date
            $script:stat.Hujum++
            $javob = Ask-User 'Himoyachi: HUJUM BELGISI' ("Dastur $HujumOynasi soniyada $HujumChegarasi dan ortiq faylni o'zgartirdi yoki o'chirdi!`n`nDastur: $exe`nOxirgi fayl: $fayl")
            if ($javob -eq [System.Windows.Forms.DialogResult]::No) {
                Add-Taqiq $exe
                [void](Stop-Dastur $procId $exe)
                Update-Dastur $exe 'Bloklandi'
                Write-Jurnal $vaqt $exe $procId $user $fayl $tur 'Ommaviy o''zgartirish - bloklandi'
                return
            }
            if ($javob -eq [System.Windows.Forms.DialogResult]::Yes) { Add-Ruxsat $exe }
        }
    }

    if ($script:cfg.Taqiq -contains $exe) {
        $script:stat.Hujum++
        $toxtadi = Stop-Dastur $procId $exe
        Update-Dastur $exe 'Bloklangan'
        Write-Jurnal $vaqt $exe $procId $user $fayl $tur ($(if ($toxtadi) { "Bloklangan - to'xtatildi" } else { 'Bloklangan dastur kirdi' }))
        return
    }

    if ((Test-Tizim $exe) -or ($script:cfg.Ruxsat -contains $exe) -or $script:sessiyaRux.Contains($exe)) {
        $script:stat.Ruxsatli++
        Update-Dastur $exe 'Ruxsat'
        Write-Jurnal $vaqt $exe $procId $user $fayl $tur 'Ruxsat'
        return
    }

    # Notanish dastur - ruxsat so'raymiz
    $javob = Ask-User 'Himoyachi: ruxsat so''rovi' ("Notanish dastur himoyalangan faylga kirmoqda.`n`nDastur: $exe`nFayl: $fayl`nAmal: $tur`nFoydalanuvchi: $user")
    if ($javob -eq [System.Windows.Forms.DialogResult]::Yes) {
        Add-Ruxsat $exe
        $script:stat.Ruxsatli++
        Update-Dastur $exe 'Ruxsat'
        Write-Jurnal $vaqt $exe $procId $user $fayl $tur 'Ruxsat berildi (doimiy)'
    }
    elseif ($javob -eq [System.Windows.Forms.DialogResult]::No) {
        Add-Taqiq $exe
        $script:stat.Hujum++
        [void](Stop-Dastur $procId $exe)
        Update-Dastur $exe 'Bloklandi'
        Write-Jurnal $vaqt $exe $procId $user $fayl $tur 'Bloklandi'
    }
    else {
        [void]$script:sessiyaRux.Add($exe)
        $script:stat.Ruxsatli++
        Update-Dastur $exe 'Shu safar ruxsat'
        Write-Jurnal $vaqt $exe $procId $user $fayl $tur 'Faqat shu safar ruxsat'
    }
}

function Show-Panel {
    Clear-Host
    Write-Host '==================== HIMOYACHI ====================' -ForegroundColor Cyan
    Write-Host "Papka:      $Papka"
    Write-Host ("Ishlayapti: {0:hh\:mm\:ss}" -f ((Get-Date) - $start))
    Write-Host ''
    Write-Host ("  Jami kirishlar:        {0}" -f $stat.Jami)
    Write-Host ("  Ruxsat berilgan:       {0}" -f $stat.Ruxsatli) -ForegroundColor Green
    Write-Host ("  HUJUM / urinishlar:    {0}" -f $stat.Hujum) -ForegroundColor Red
    Write-Host ("  To'xtatilgan dasturlar: {0}" -f $stat.Toxtatilgan) -ForegroundColor Yellow
    Write-Host ''
    Write-Host '--- Fayllardan foydalangan dasturlar ---' -ForegroundColor Cyan
    $top = $dasturlar.GetEnumerator() | Sort-Object { $_.Value.Soni } -Descending | Select-Object -First 10
    foreach ($t in $top) {
        $rang = switch -Wildcard ($t.Value.Holat) { 'Blok*' { 'Red' } 'Rad*' { 'Red' } default { 'Gray' } }
        Write-Host ("  {0,6}  {1,-18} {2}" -f $t.Value.Soni, $t.Value.Holat, $t.Key) -ForegroundColor $rang
    }
    Write-Host ''
    Write-Host '--- Oxirgi hodisalar ---' -ForegroundColor Cyan
    foreach ($s in $songgilar) {
        Write-Host ("  {0}  {1,-10} {2}  <- {3}  [{4}]" -f $s.Vaqt.Substring(11), $s.Amal, (Split-Path $s.Fayl -Leaf), (Split-Path $s.Dastur -Leaf), $s.Holat)
    }
    Write-Host ''
    Write-Host "Jurnal: $LogPath" -ForegroundColor DarkGray
    Write-Host "Chiqish: Ctrl+C   |   Auditni o'chirish: Himoyachi.bat -Ochirish" -ForegroundColor DarkGray
}

# ---------- Asosiy sikl ----------
# 4663 = faylga kirish bo'ldi; 4656 + "Audit Failure" = kirish rad etildi
try {
    while ($true) {
        $xp = "*[System[(EventID=4663 or (EventID=4656 and band(Keywords,4503599627370496))) and EventRecordID>$lastId]]"
        $events = @(Get-WinEvent -LogName Security -FilterXPath $xp -ErrorAction SilentlyContinue | Sort-Object RecordId)
        foreach ($e in $events) {
            try { Handle-Event $e } catch { }
            $lastId = $e.RecordId
        }
        Show-Panel
        Start-Sleep -Seconds 1
    }
}
finally {
    Save-Config
}
