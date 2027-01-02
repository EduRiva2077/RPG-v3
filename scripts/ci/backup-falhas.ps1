# O que não pode dar errado quando algo dá errado. Estraga backups e interrompe restaurações: só para a mesa de teste.
param([string]$Banco, [string]$Backend, [string]$Url, [string]$Estado)
$ErrorActionPreference = 'Stop'
if ($Banco -notlike '*lab*') { throw 'Este teste estraga dados: só roda contra a mesa de laboratório.' }
$scripts = Split-Path $PSScriptRoot
. (Join-Path $scripts 'comum.ps1')
$raiz = Join-Path ([IO.Path]::GetTempPath()) ('tebm-falhas-' + [Guid]::NewGuid().ToString('N'))
$pasta = Join-Path $raiz 'backups'
New-Item -ItemType Directory -Path $pasta | Out-Null
$mesa = @{ Banco = $Banco; Backend = $Backend }
$pwsh = (Get-Process -Id $PID).Path
$script:feitos = 0

function Confirm-Teste { param([string]$Nome, [bool]$Certo, [string]$Detalhe) if (-not $Certo) { throw "FALHOU: $Nome. $Detalhe" }; $script:feitos++; Write-Host "ok  $Nome" }
function Confirm-Recusa {
    param([string]$Nome, [string]$Mensagem, [scriptblock]$Acao)
    $erro = ''
    try { & $Acao *> $null } catch { $erro = "$_" }
    Confirm-Teste $Nome ($erro -match $Mensagem) "Veio: '$erro'"
}
function Confirm-Mesa {
    param([string]$Nome)
    node "$PSScriptRoot/smoke.mjs" check $Url $Estado | Out-Null
    Confirm-Teste $Nome ($LASTEXITCODE -eq 0)
    Confirm-Teste '    nenhum banco temporário ficou' (-not @(Get-Bancos $m '^tebm_(conferencia|novo|antigo)_').Count)
}
function New-Alterado {
    param([string]$Nome, [scriptblock]$Mudanca)
    $copia = Join-Path $raiz "$Nome.zip"
    Copy-Item -LiteralPath $zip -Destination $copia
    $aberto = [IO.Compression.ZipFile]::Open($copia, [IO.Compression.ZipArchiveMode]::Update)
    try { & $Mudanca $aberto } finally { $aberto.Dispose() }
    return $copia
}
function Set-Entrada {
    param($Aberto, [string]$Nome, [string]$Texto)
    $fluxo = New-Object IO.StreamWriter ($Aberto.CreateEntry($Nome).Open())
    $fluxo.Write($Texto)
    $fluxo.Dispose()
}
function Edit-Manifesto {
    param($Aberto, [scriptblock]$Mudanca)
    $entrada = $Aberto.GetEntry('manifesto.json')
    $leitor = New-Object IO.StreamReader ($entrada.Open())
    $manifesto = $leitor.ReadToEnd() | ConvertFrom-Json
    $leitor.Dispose()
    & $Mudanca $manifesto
    $entrada.Delete()
    Set-Entrada $Aberto 'manifesto.json' ($manifesto | ConvertTo-Json -Depth 5)
}

$m = Get-Mesa $Banco $Backend
$zip = & "$scripts/backup.ps1" @mesa -Destino $pasta 3>$null 6>$null
$imagem = (Get-Content -LiteralPath $Estado -Raw | ConvertFrom-Json).refs.image
Confirm-Teste 'um backup completo não leva o aviso no nome' ($zip -match 'tebm-\d{8}-\d{6}\.zip$') $zip

# Arquivos adulterados
Confirm-Recusa 'imagem trocada' 'alterado ou corrompido' { & "$scripts/verificar.ps1" (New-Alterado 'trocada' { param($z) $z.GetEntry("assets/$imagem").Delete(); Set-Entrada $z "assets/$imagem" 'outra coisa' }) @mesa }
Confirm-Recusa 'imagem retirada' 'Falta no backup' { & "$scripts/verificar.ps1" (New-Alterado 'retirada' { param($z) $z.GetEntry("assets/$imagem").Delete() }) @mesa }
Confirm-Recusa 'imagem retirada também do manifesto' 'nem foi declarada ausente' { & "$scripts/verificar.ps1" (New-Alterado 'escondida' { param($z) $z.GetEntry("assets/$imagem").Delete(); Edit-Manifesto $z { param($x) $x.arquivos = @($x.arquivos | Where-Object { $_.nome -ne "assets/$imagem" }) } }) @mesa }
Confirm-Recusa 'contagem mudada no manifesto' 'voltou com' { & "$scripts/verificar.ps1" (New-Alterado 'contagem' { param($z) Edit-Manifesto $z { param($x) $x.contagens.campaigns = 999 } }) @mesa }
Confirm-Recusa 'arquivo que o manifesto não cita' 'não cita' { & "$scripts/verificar.ps1" (New-Alterado 'extra' { param($z) Set-Entrada $z 'assets/00000000-0000-0000-0000-000000000000' 'x' }) @mesa }
Confirm-Recusa 'nome fora do esperado' 'inesperado' { & "$scripts/verificar.ps1" (New-Alterado 'nome' { param($z) Set-Entrada $z 'leia.txt' 'x' }) @mesa }
Confirm-Recusa 'caminho para fora da pasta' 'inesperado' { & "$scripts/verificar.ps1" (New-Alterado 'caminho' { param($z) Set-Entrada $z '../../fora.txt' 'x' }) @mesa }
Confirm-Recusa 'arquivo repetido' 'duas vezes' { & "$scripts/verificar.ps1" (New-Alterado 'repetido' { param($z) Set-Entrada $z 'banco.dump' 'x' }) @mesa }
Confirm-Recusa 'zip cortado' 'não abre' { $c = Join-Path $raiz 'cortado.zip'; $b = [IO.File]::ReadAllBytes($zip); [IO.File]::WriteAllBytes($c, $b[0..([int]($b.Length / 2))]); & "$scripts/verificar.ps1" $c @mesa }
Confirm-Mesa 'nada disso tocou a mesa'

# Sobra de uma execução que caiu: a próxima limpa
Invoke-Sql $m 'postgres' 'create database tebm_conferencia_20270101000000_0123abcd' | Out-Null
& "$scripts/verificar.ps1" $zip @mesa 6>$null
Confirm-Teste 'a sobra de uma queda é limpa' (-not @(Get-Bancos $m '^tebm_conferencia_').Count)

# Backup incompleto
Start-Sleep -Seconds 1
docker exec $Backend mv "/data/assets/$imagem" /tmp/guardada
$meio = & "$scripts/backup.ps1" @mesa -Destino $pasta -Manter 1 3>$null 6>$null
Confirm-Teste 'imagem ausente marca o backup como incompleto' ($meio -match '-incompleto\.zip$') $meio
Confirm-Teste 'o incompleto não apaga o completo' (Test-Path -LiteralPath $zip)
docker exec $Backend sh -c "head -c 20 /tmp/guardada > /data/assets/$imagem"
Start-Sleep -Seconds 1
$meio2 = & "$scripts/backup.ps1" @mesa -Destino $pasta -Manter 1 3>$null 6>$null
Confirm-Teste 'imagem cortada no disco também' ($meio2 -match '-incompleto\.zip$') $meio2
Confirm-Teste 'um incompleto só dá lugar a outro incompleto' ((Test-Path -LiteralPath $zip) -and -not (Test-Path -LiteralPath $meio))

# Mesmo id com conteúdo diferente: a restauração conserta, e a tela volta igual
& "$scripts/restaurar.ps1" $zip @mesa -Destino $pasta -Confirmacao RESTAURAR 3>$null 6>$null
Confirm-Mesa 'restaurar conserta a imagem cortada'
docker exec $Backend rm -f /tmp/guardada

# Dois ao mesmo tempo
$trava = Enter-Trava $m
$outro = & $pwsh -NoProfile -Command "`$env:TEBM_TESTE='1'; try { . '$scripts/comum.ps1'; Enter-Trava (Get-Mesa '$Banco' '$Backend') 1 } catch { `"`$_`" }"
Exit-Trava $trava
Confirm-Teste 'um segundo processo espera e desiste com aviso' ("$outro" -match 'em andamento') "$outro"

# Sem espaço
if ($env:TEBM_PASTA_PEQUENA) {
    Confirm-Recusa 'sem espaço no destino' 'Falta espaço' { & "$scripts/backup.ps1" @mesa -Destino $env:TEBM_PASTA_PEQUENA }
    Confirm-Teste 'e não deixa arquivo pela metade' (-not @(Get-ChildItem -LiteralPath $env:TEBM_PASTA_PEQUENA).Count)
}

# Queda no meio da troca: o banco original ficou com outro nome, e não há banco com o nome da mesa
docker stop $Backend | Out-Null
Invoke-Sql $m 'postgres' "alter database $($m.Nome) rename to tebm_antigo_20270101000000_0123abcd" | Out-Null
Confirm-Recusa 'com a troca interrompida, o backup explica o que fazer' 'Recuperar' { & "$scripts/backup.ps1" @mesa -Destino $pasta }
Confirm-Recusa 'e outra restauração espera' 'Recuperar' { & "$scripts/restaurar.ps1" $zip @mesa -Destino $pasta -Confirmacao RESTAURAR }
& "$scripts/restaurar.ps1" -Recuperar @mesa 6>$null
Confirm-Mesa 'recuperar devolve os dados de antes'

# Queda depois da troca: os dois bancos existem
Invoke-Sql $m 'postgres' "select pg_terminate_backend(pid) from pg_stat_activity where datname = '$($m.Nome)'" | Out-Null
Invoke-Sql $m 'postgres' "create database tebm_antigo_20270101000000_0123abcd template $($m.Nome)" | Out-Null
Invoke-Sql $m $m.Nome 'delete from campaigns' | Out-Null
& "$scripts/restaurar.ps1" -Recuperar -Confirmacao VOLTAR @mesa 6>$null
Confirm-Teste 'os dados trocados ficam guardados à parte' (@(Get-Bancos $m '^tebm_guardado_').Count -eq 1)
Confirm-Mesa 'VOLTAR traz os dados de antes'
foreach ($b in (Get-Bancos $m '^tebm_guardado_')) { Remove-Banco $m $b }

# O sistema não sobe com os dados restaurados: um dump em que falta uma coluna que o sistema usa
$ruim = New-PastaTemporaria
Invoke-Sql $m 'postgres' 'create database tebm_ruim' | Out-Null
docker exec $Banco sh -c "pg_dump -U $($m.Usuario) -Fc $($m.Nome) | pg_restore -U $($m.Usuario) -d tebm_ruim --no-owner && psql -U $($m.Usuario) -d tebm_ruim -qc 'alter table tokens drop column hit_points' && pg_dump -U $($m.Usuario) -Fc tebm_ruim -f /tmp/ruim.dump"
docker cp "${Banco}:/tmp/ruim.dump" "$ruim/banco.dump" | Out-Null
Remove-Banco $m 'tebm_ruim'
$semColuna = New-Alterado 'sem-coluna' { param($z)
    $z.GetEntry('banco.dump').Delete()
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z, "$ruim/banco.dump", 'banco.dump') | Out-Null
    Edit-Manifesto $z { param($x) ($x.arquivos | Where-Object { $_.nome -eq 'banco.dump' }).sha256 = Get-Sha256 "$ruim/banco.dump" }
}
Confirm-Recusa 'dados com que o sistema não sobe são recusados' 'não iniciou' { & "$scripts/restaurar.ps1" $semColuna @mesa -Destino $pasta -Confirmacao RESTAURAR -EsperaSegundos 120 }
foreach ($i in 1..90) { if ("$(docker inspect -f '{{.State.Health.Status}}' $Backend)" -eq 'healthy') { break }; Start-Sleep -Seconds 1 }
Confirm-Mesa 'e a mesa volta sozinha aos dados de antes'

Remove-Item -LiteralPath $raiz, $ruim -Recurse -Force
Write-Host "$script:feitos conferências passaram."
