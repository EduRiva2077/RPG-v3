<#
.SYNOPSIS
Guarda campanhas, fichas, cenas, Crônica, forja, puzzles e imagens em um arquivo .zip fora do Docker. A mesa pode continuar aberta.
.DESCRIPTION
Se faltar alguma imagem no disco, o arquivo sai com -incompleto no nome: serve para recuperar o resto, mas nunca faz apagar um
backup completo.
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\backup.ps1
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\backup.ps1 -Destino D:\Backups -Manter 30
#>
[CmdletBinding()]
param(
    # Pasta dos backups. Sem ela, vale TEBM_BACKUP_DIR ou a pasta TEBM-Backups do usuário.
    [string]$Destino = $(if ($env:TEBM_BACKUP_DIR) { $env:TEBM_BACKUP_DIR } else { Join-Path $HOME 'TEBM-Backups' }),
    # Quantos backups completos ficam; os mais antigos são apagados depois que um novo, também completo, dá certo. 0 guarda todos.
    [ValidateRange(0, 1000)][int]$Manter = 15,
    # Os preventivos, feitos antes de restaurar, não entram na conta de -Manter.
    [switch]$Preventivo,
    [string]$Banco = 'tebm-v3-db',
    [string]$Backend = 'tebm-v3-backend'
)
. (Join-Path $PSScriptRoot 'comum.ps1')

$mesa = Get-Mesa $Banco $Backend
New-Item -ItemType Directory -Force -Path $Destino | Out-Null
$Destino = (Resolve-Path -LiteralPath $Destino).ProviderPath
$trava = Enter-Trava $mesa
$agora = Get-Date
$marca = New-Marca
$nome = 'tebm-' + $agora.ToString('yyyyMMdd-HHmmss') + $(if ($Preventivo) { '-antes-de-restaurar' } else { '' })
$conferencia = "tebm_conferencia_$marca"
$pasta = New-PastaTemporaria
$parcial = Join-Path $Destino "$nome-$marca.parcial"
try {
    $interrompida = Get-Interrompida $mesa
    if ($interrompida.SemBanco) { throw 'Uma restauração foi interrompida no meio da troca. Seus dados estão guardados: rode scripts\restaurar.ps1 -Recuperar' }
    if ($interrompida.Antigos.Count) { Write-Warning 'Uma restauração foi interrompida depois da troca, e os dados de antes ainda estão guardados. Rode scripts\restaurar.ps1 -Recuperar para escolher.' }
    Write-Host 'Copiando o banco...'
    $dump = Join-Path $pasta 'banco.dump'
    Invoke-Docker 'O pg_dump falhou; nenhum backup foi criado.' @('exec', $Banco, 'pg_dump', '-U', $mesa.Usuario, '-d', $mesa.Nome, '-Fc', '-f', "/tmp/$marca.dump") | Out-Null
    Invoke-Docker 'Não foi possível copiar o dump para fora do contêiner.' @('cp', "${Banco}:/tmp/$marca.dump", $dump) | Out-Null

    # Uma imagem é gravada antes da linha que a cita e nunca muda: copiadas depois do banco, estão todas aqui.
    Write-Host 'Copiando as imagens...'
    $imagens = Join-Path $pasta 'assets'
    New-Item -ItemType Directory -Path $imagens | Out-Null
    Invoke-Docker "Não foi possível copiar as imagens de $Backend." @('cp', "${Backend}:/data/assets/.", $imagens) | Out-Null

    Write-Host 'Conferindo: restaurando em um banco temporário...'
    New-BancoDoDump $mesa $dump $conferencia
    $contagens = Get-Contagens $mesa $conferencia
    $versao = Get-VersaoDoBanco $mesa $conferencia
    $citadas = @(Invoke-Sql $mesa $conferencia 'select id from assets order by 1' | Where-Object { $_ })
    # Um arquivo com outro tamanho foi cortado no disco: não serve, e conta como ausente.
    $faltando = Get-ImagensRuins $mesa $conferencia $imagens
    if ($faltando.Count) { $nome += '-incompleto' }

    # Só entram as imagens que o banco conhece: envio interrompido não vira lixo no backup.
    $arquivos = @([ordered]@{ nome = 'banco.dump'; sha256 = Get-Sha256 $dump })
    Get-ChildItem -LiteralPath $imagens -File | Where-Object { $citadas -notcontains $_.Name } | Remove-Item -Force
    foreach ($id in ($citadas | Where-Object { $faltando -notcontains $_ })) {
        $arquivos += [ordered]@{ nome = "assets/$id"; sha256 = Get-Sha256 (Join-Path $imagens $id) }
    }
    $manifesto = [ordered]@{
        formato = 1; estado = $(if ($faltando.Count) { 'incompleto' } else { 'completo' }); criadoEm = $agora.ToString('o'); versaoDoBanco = $versao
        contagens = $contagens; imagensAusentes = $faltando; arquivos = $arquivos
    }
    [IO.File]::WriteAllText((Join-Path $pasta 'manifesto.json'), ($manifesto | ConvertTo-Json -Depth 5), (New-Object Text.UTF8Encoding($false)))

    Assert-Espaco $Destino ((Get-ChildItem -LiteralPath $pasta -Recurse -File | Measure-Object -Property Length -Sum).Sum)
    [IO.Compression.ZipFile]::CreateFromDirectory($pasta, $parcial)
    $final = Join-Path $Destino "$nome.zip"
    Move-Item -LiteralPath $parcial -Destination $final
} finally {
    Invoke-DockerOpcional @('exec', $Banco, 'rm', '-f', "/tmp/$marca.dump")
    try { Remove-Banco $mesa $conferencia } catch { Write-Warning "O banco temporário $conferencia ficou para trás: $($_.Exception.Message)" }
    Remove-Item -LiteralPath $pasta -Recurse -Force -ErrorAction SilentlyContinue
    if (Test-Path -LiteralPath $parcial) { Remove-Item -LiteralPath $parcial -Force }
    Exit-Trava $trava
}

# Cada tipo só apaga os do seu: um incompleto jamais tira o lugar de um completo.
if (-not $Preventivo -and $Manter -gt 0) {
    $iguais = if ($faltando.Count) { '^tebm-\d{8}-\d{6}-incompleto\.zip$' } else { '^tebm-\d{8}-\d{6}\.zip$' }
    Get-ChildItem -LiteralPath $Destino -File | Where-Object { $_.Name -match $iguais } |
        Sort-Object Name -Descending | Select-Object -Skip $Manter | ForEach-Object {
            Remove-Item -LiteralPath $_.FullName -Force
            Write-Host "Backup antigo apagado: $($_.Name)"
        }
}
if ($faltando.Count) {
    Write-Warning "Backup INCOMPLETO: $($faltando.Count) imagem(ns) do banco falta(m) ou está(ão) cortada(s) no disco: $($faltando -join ', '). Nenhum backup completo foi apagado. Envie essas imagens de novo na mesa."
}
Write-Host ("Backup $(if ($faltando.Count) { 'incompleto' } else { 'completo' }) e conferido: {0} campanha(s), {1} ficha(s), {2} cena(s), {3} imagem(ns), banco V{4}." -f `
    $contagens['campaigns'], $contagens['characters'], $contagens['scenes'], ($arquivos.Count - 1), $versao)
Write-Output $final
