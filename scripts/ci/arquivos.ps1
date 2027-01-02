# A parte dos backups que não precisa do Docker, para rodar no Windows PowerShell 5.1: zip, SHA-256, trava e espaço.
$ErrorActionPreference = 'Stop'
. (Join-Path (Split-Path $PSScriptRoot) 'comum.ps1')
function Invoke-Sql { return @() } # sem banco aqui
$raiz = New-PastaTemporaria
$id = '0a1b2c3d-0000-4000-8000-00000000abcd'
$origem = Join-Path $raiz 'origem'
New-Item -ItemType Directory -Path (Join-Path $origem 'assets') | Out-Null
[IO.File]::WriteAllText("$origem/banco.dump", 'dump')
[IO.File]::WriteAllText("$origem/assets/$id", 'imagem')

function New-Zip {
    param([string]$Nome, [scriptblock]$Mudanca)
    $arquivos = @(@{ nome = 'banco.dump'; sha256 = Get-Sha256 "$origem/banco.dump" }, @{ nome = "assets/$id"; sha256 = Get-Sha256 "$origem/assets/$id" })
    [IO.File]::WriteAllText("$origem/manifesto.json", (@{ formato = 1; imagensAusentes = $null; arquivos = $arquivos } | ConvertTo-Json -Depth 5))
    $zip = Join-Path $raiz "$Nome.zip"
    [IO.Compression.ZipFile]::CreateFromDirectory($origem, $zip)
    if ($Mudanca) {
        $aberto = [IO.Compression.ZipFile]::Open($zip, [IO.Compression.ZipArchiveMode]::Update)
        try { & $Mudanca $aberto } finally { $aberto.Dispose() }
    }
    return $zip
}
function Assert-Recusa {
    param([string]$Nome, [string]$Mensagem, [scriptblock]$Acao)
    $erro = ''
    try { & $Acao | Out-Null } catch { $erro = "$_" }
    if ($erro -notmatch $Mensagem) { throw "FALHOU: $Nome. Veio: '$erro'" }
    Write-Host "ok  $Nome"
}

$m = Expand-Backup (New-Zip 'bom') (New-PastaTemporaria)
if (@($m.arquivos).Count -ne 2) { throw 'FALHOU: o backup bom não abriu.' }
Write-Host "ok  backup bom abre no PowerShell $($PSVersionTable.PSVersion)"
Assert-Recusa 'arquivo a mais' 'inesperado' { Expand-Backup (New-Zip 'extra' { param($z) $z.CreateEntry('leia.txt') | Out-Null }) (New-PastaTemporaria) }
Assert-Recusa 'caminho para fora' 'inesperado' { Expand-Backup (New-Zip 'fora' { param($z) $z.CreateEntry('..\fora.txt') | Out-Null }) (New-PastaTemporaria) }
Assert-Recusa 'arquivo repetido' 'duas vezes' { Expand-Backup (New-Zip 'repetido' { param($z) $z.CreateEntry('banco.dump') | Out-Null }) (New-PastaTemporaria) }
Assert-Recusa 'zip cortado' 'não abre' { $z = New-Zip 'cortado'; $b = [IO.File]::ReadAllBytes($z); [IO.File]::WriteAllBytes($z, $b[0..60]); Expand-Backup $z (New-PastaTemporaria) }
Assert-Recusa 'espaço que não existe' 'Falta espaço' { Assert-Espaco $raiz ([long]::MaxValue) }

$mesa = [pscustomobject]@{ Banco = 'teste-de-trava'; Nome = 'tebm' }
$trava = Enter-Trava $mesa
if ($null -ne (Enter-Trava $mesa)) { throw 'FALHOU: o mesmo processo não reconheceu a própria trava.' }
$comum = Join-Path (Split-Path $PSScriptRoot) 'comum.ps1'
$tenta = "`$ProgressPreference = 'SilentlyContinue'; . '$comum'; function Invoke-Sql { return @() }; try { `$t = Enter-Trava ([pscustomobject]@{ Banco = 'teste-de-trava'; Nome = 'tebm' }) 1; 'entrou' } catch { 'barrado' }"
$codificado = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($tenta))
$programa = (Get-Process -Id $PID).Path
$durante = "$(& $programa -NoProfile -ExecutionPolicy Bypass -EncodedCommand $codificado)"
Exit-Trava $trava
$depois = "$(& $programa -NoProfile -ExecutionPolicy Bypass -EncodedCommand $codificado)"
if ($durante -notmatch 'barrado' -or $depois -notmatch 'entrou') { throw "FALHOU: trava entre processos. Durante: '$durante'. Depois: '$depois'." }
Write-Host 'ok  só um processo por vez'
Remove-Item -LiteralPath $raiz -Recurse -Force
