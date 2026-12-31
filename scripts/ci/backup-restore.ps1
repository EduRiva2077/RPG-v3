# Faz um backup, estraga os dados, restaura e confere. Só para a mesa de teste.
param([string]$Banco, [string]$Backend, [string]$Url, [string]$Estado)
$ErrorActionPreference = 'Stop'
if ($Banco -notlike '*lab*') { throw 'Este teste apaga dados: só roda contra a mesa de laboratório.' }
$scripts = Split-Path $PSScriptRoot
$pasta = Join-Path ([IO.Path]::GetTempPath()) 'tebm-backups-ci'
$mesa = @{ Banco = $Banco; Backend = $Backend }

$zip = & "$scripts/backup.ps1" @mesa -Destino $pasta
& "$scripts/verificar.ps1" $zip @mesa
docker exec $Banco psql -U tebm -d tebm -qc 'delete from campaigns'
docker exec $Backend sh -c 'rm -f /data/assets/*'
& "$scripts/restaurar.ps1" $zip @mesa -Destino $pasta -Confirmacao RESTAURAR
node "$scripts/ci/smoke.mjs" check $Url $Estado
if ($LASTEXITCODE -ne 0) { throw 'Os dados restaurados não são os do backup.' }

$cortado = Join-Path $pasta 'cortado.zip'
$bytes = [IO.File]::ReadAllBytes($zip)
[IO.File]::WriteAllBytes($cortado, $bytes[0..([int]($bytes.Length / 2))])
$recusou = $false
try { & "$scripts/restaurar.ps1" $cortado @mesa -Destino $pasta -Confirmacao RESTAURAR } catch { $recusou = $true }
if (-not $recusou) { throw 'Um backup corrompido foi aceito.' }
node "$scripts/ci/smoke.mjs" check $Url $Estado
if ($LASTEXITCODE -ne 0) { throw 'A recusa de um backup corrompido mexeu nos dados.' }
Write-Host 'Backup e restauração conferidos.'
