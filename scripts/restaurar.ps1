<#
.SYNOPSIS
Troca os dados da mesa pelos de um backup. Pede confirmação e guarda antes um backup do que existe agora.
.DESCRIPTION
O backup é restaurado em um banco à parte e conferido; só então os bancos trocam de nome. Se o sistema não voltar a
funcionar com os dados restaurados, a troca é desfeita.
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\restaurar.ps1 "$HOME\TEBM-Backups\tebm-20270101-230000.zip"
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory, Position = 0)][string]$Arquivo,
    [string]$Destino = $(if ($env:TEBM_BACKUP_DIR) { $env:TEBM_BACKUP_DIR } else { Join-Path $HOME 'TEBM-Backups' }),
    # Escreva RESTAURAR para confirmar sem a pergunta.
    [string]$Confirmacao,
    [ValidateRange(10, 3600)][int]$EsperaSegundos = 420,
    [string]$Banco = 'tebm-v3-db',
    [string]$Backend = 'tebm-v3-backend'
)
. (Join-Path $PSScriptRoot 'comum.ps1')

function Wait-Backend {
    $limite = (Get-Date).AddSeconds($EsperaSegundos)
    while ((Get-Date) -lt $limite) {
        # Reiniciar em sequência significa que o backend cai ao abrir o banco.
        $estado = "$(Invoke-Docker 'O backend sumiu.' @('inspect', '-f', '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}} {{.RestartCount}}', $Backend))".Trim() -split ' '
        if ($estado[1] -eq 'healthy') { return $true }
        if ($estado[0] -eq 'exited' -or [int]$estado[-1] -gt 2) { return $false }
        Start-Sleep -Seconds 3
    }
    return $false
}

function Rename-Banco {
    param([string]$De, [string]$Para)
    Invoke-Sql $mesa 'postgres' "select pg_terminate_backend(pid) from pg_stat_activity where datname = '$De'" | Out-Null
    Invoke-Sql $mesa 'postgres' "alter database $De rename to $Para" "Não foi possível renomear o banco $De." | Out-Null
}

$Arquivo = (Resolve-Path -LiteralPath $Arquivo).ProviderPath
$mesa = Get-Mesa $Banco $Backend
$pasta = New-PastaTemporaria
$marca = (Get-Date).ToString('yyyyMMddHHmmss')
$novo = "tebm_novo_$marca"
$antigo = "tebm_antigo_$marca"
$parado = $false
$trocado = $false
try {
    $manifesto = Expand-Backup $Arquivo $pasta
    $migrations = Join-Path $PSScriptRoot '..' | Join-Path -ChildPath 'backend/src/main/resources/db/migration'
    $conhecida = [int](Get-ChildItem -LiteralPath $migrations -Filter 'V*.sql' | ForEach-Object { if ($_.Name -match '^V(\d+)__') { [int]$Matches[1] } } | Measure-Object -Maximum).Maximum
    if ($manifesto.versaoDoBanco -gt $conhecida) {
        throw "O backup é do banco V$($manifesto.versaoDoBanco), e este sistema só conhece até o V$conhecida. Atualize o sistema antes."
    }

    $agora = Get-Contagens $mesa $mesa.Nome
    Write-Host "Backup de $(([datetime]$manifesto.criadoEm).ToString('dd/MM/yyyy HH:mm')), banco V$($manifesto.versaoDoBanco)."
    foreach ($t in 'campaigns', 'characters', 'scenes', 'tokens') { Write-Host ("  {0,-12} agora {1,5}   no backup {2,5}" -f $t, $agora[$t], $manifesto.contagens.$t) }
    Write-Host 'Tudo o que está na mesa agora será trocado pelo que está no backup.'
    if (-not $Confirmacao) { $Confirmacao = Read-Host 'Escreva RESTAURAR para continuar' }
    if ($Confirmacao -cne 'RESTAURAR') { throw 'Restauração cancelada; nada foi alterado.' }

    Write-Host 'Preparando os dados do backup...'
    New-BancoDoDump $mesa (Join-Path $pasta 'banco.dump') $novo
    Assert-Contagens $mesa $novo $manifesto

    # Parado antes do backup preventivo: nada que o Mestre fizer se perde no meio.
    Write-Host 'Parando o sistema e guardando o que existe agora...'
    Invoke-Docker 'Não foi possível parar o backend.' @('stop', $Backend) | Out-Null
    $parado = $true
    $preventivo = & (Join-Path $PSScriptRoot 'backup.ps1') -Destino $Destino -Preventivo -Banco $Banco -Backend $Backend
    Write-Host "Backup preventivo: $preventivo"

    # As imagens só se somam: as de agora continuam no lugar, para a troca poder ser desfeita.
    $imagens = Join-Path $pasta 'assets'
    if (Test-Path -LiteralPath $imagens) { Invoke-Docker 'Não foi possível devolver as imagens.' @('cp', "$imagens/.", "${Backend}:/data/assets") | Out-Null }

    Rename-Banco $mesa.Nome $antigo
    $trocado = $true
    Rename-Banco $novo $mesa.Nome
    Write-Host 'Iniciando o sistema com os dados restaurados...'
    Invoke-Docker 'Não foi possível iniciar o backend.' @('start', $Backend) | Out-Null
    if (-not (Wait-Backend)) { throw 'O sistema não iniciou com os dados restaurados.' }
    $parado = $false
    $trocado = $false
    Remove-Banco $mesa $antigo
    Write-Host 'Restauração concluída. Recarregue as páginas abertas da mesa.'
} catch {
    if ($trocado) {
        Write-Warning 'Desfazendo a troca: a mesa volta aos dados de antes.'
        Invoke-Docker 'Não foi possível parar o backend.' @('stop', $Backend) | Out-Null
        $existe = @(Invoke-Sql $mesa 'postgres' "select 1 from pg_database where datname = '$($mesa.Nome)'" | Where-Object { $_ })
        if ($existe.Count) { Rename-Banco $mesa.Nome $novo }
        Rename-Banco $antigo $mesa.Nome
        $parado = $true
    }
    throw
} finally {
    if ($parado) { Invoke-DockerOpcional @('start', $Backend) }
    Remove-Banco $mesa $novo
    Remove-Item -LiteralPath $pasta -Recurse -Force -ErrorAction SilentlyContinue
}
