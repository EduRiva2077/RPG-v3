<#
.SYNOPSIS
Troca os dados da mesa pelos de um backup. Pede confirmação e guarda antes um backup do que existe agora.
.DESCRIPTION
O backup é restaurado em um banco à parte e conferido; só então os bancos trocam de nome. Se o sistema não voltar a
funcionar com os dados restaurados, a troca é desfeita.
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\restaurar.ps1 "$HOME\TEBM-Backups\tebm-20270101-230000.zip"
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\restaurar.ps1 -Recuperar
Depois de uma restauração interrompida (queda de luz, janela fechada): escolha entre voltar aos dados de antes e ficar com os novos.
#>
[CmdletBinding(DefaultParameterSetName = 'Arquivo')]
param(
    [Parameter(Mandatory, Position = 0, ParameterSetName = 'Arquivo')][string]$Arquivo,
    [Parameter(Mandatory, ParameterSetName = 'Recuperar')][switch]$Recuperar,
    [string]$Destino = $(if ($env:TEBM_BACKUP_DIR) { $env:TEBM_BACKUP_DIR } else { Join-Path $HOME 'TEBM-Backups' }),
    # Escreva RESTAURAR (ou, com -Recuperar, VOLTAR ou MANTER) para confirmar sem a pergunta.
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

function Restore-Interrompida {
    $antes = Get-Interrompida $mesa
    if (-not $antes.Antigos.Count) { Write-Host 'Nenhuma restauração interrompida. Nada foi alterado.'; return }
    $original = $antes.Antigos[-1]
    Write-Host "Os dados de antes da restauração estão guardados em $original."
    if ($antes.SemBanco) {
        Write-Host 'A troca parou no meio. Voltando aos dados de antes...'
    } else {
        Write-Host 'VOLTAR traz os dados de antes; os de agora ficam guardados à parte. MANTER fica com os de agora e apaga os de antes.'
        if (-not $Confirmacao) { $script:Confirmacao = Read-Host 'Escreva VOLTAR ou MANTER' }
        if ($Confirmacao -ceq 'MANTER') {
            foreach ($b in $antes.Antigos) { Remove-Banco $mesa $b }
            Write-Host 'Pronto: a mesa segue com os dados de agora.'
            return
        }
        if ($Confirmacao -cne 'VOLTAR') { throw 'Nada foi alterado.' }
        Invoke-Docker 'Não foi possível parar o backend.' @('stop', $Backend) | Out-Null
        $guardado = 'tebm_guardado_' + (New-Marca)
        Rename-Banco $mesa.Nome $guardado
        Write-Host "Os dados de agora ficaram em $guardado."
    }
    Rename-Banco $original $mesa.Nome
    Invoke-Docker 'Não foi possível iniciar o backend.' @('restart', $Backend) | Out-Null
    if (-not (Wait-Backend)) { throw 'Os dados voltaram, mas o sistema não iniciou. Veja: docker compose logs backend' }
    Write-Host 'Pronto: a mesa voltou aos dados de antes da restauração.'
}

$mesa = Get-Mesa $Banco $Backend
$trava = Enter-Trava $mesa
if ($Recuperar) {
    try { Restore-Interrompida } finally { Exit-Trava $trava }
    return
}
$marca = New-Marca
$novo = "tebm_novo_$marca"
$antigo = "tebm_antigo_$marca"
$pasta = New-PastaTemporaria
$substituidas = Join-Path $pasta 'substituidas'
$parado = $false
$trocado = $false
$imagensTrocadas = $false
try {
    $Arquivo = (Resolve-Path -LiteralPath $Arquivo).ProviderPath
    $interrompida = Get-Interrompida $mesa
    if ($interrompida.SemBanco -or $interrompida.Antigos.Count) { throw 'Uma restauração anterior foi interrompida. Resolva primeiro com: scripts\restaurar.ps1 -Recuperar' }
    $manifesto = Expand-Backup $Arquivo $pasta
    $migrations = Join-Path $PSScriptRoot '..' | Join-Path -ChildPath 'backend/src/main/resources/db/migration'
    $conhecida = [int](Get-ChildItem -LiteralPath $migrations -Filter 'V*.sql' | ForEach-Object { if ($_.Name -match '^V(\d+)__') { [int]$Matches[1] } } | Measure-Object -Maximum).Maximum
    if ($manifesto.versaoDoBanco -gt $conhecida) {
        throw "O backup é do banco V$($manifesto.versaoDoBanco), e este sistema só conhece até o V$conhecida. Atualize o sistema antes."
    }

    $agora = Get-Contagens $mesa $mesa.Nome
    Write-Host "Backup de $(([datetime]$manifesto.criadoEm).ToString('dd/MM/yyyy HH:mm')), banco V$($manifesto.versaoDoBanco)."
    foreach ($t in 'campaigns', 'characters', 'scenes', 'tokens') { Write-Host ("  {0,-12} agora {1,5}   no backup {2,5}" -f $t, $agora[$t], $manifesto.contagens.$t) }
    $ausentes = @($manifesto.imagensAusentes | Where-Object { $_ })
    if ($ausentes.Count) { Write-Warning "Este backup é INCOMPLETO: $($ausentes.Count) imagem(ns) não está(ão) nele." }
    Write-Host 'Tudo o que está na mesa agora será trocado pelo que está no backup.'
    if (-not $Confirmacao) { $Confirmacao = Read-Host 'Escreva RESTAURAR para continuar' }
    if ($Confirmacao -cne 'RESTAURAR') { throw 'Restauração cancelada; nada foi alterado.' }

    Write-Host 'Preparando os dados do backup...'
    New-BancoDoDump $mesa (Join-Path $pasta 'banco.dump') $novo
    Assert-Conteudo $mesa $novo $manifesto $pasta

    # Parado antes do backup preventivo: nada que o Mestre fizer se perde no meio.
    Write-Host 'Parando o sistema e guardando o que existe agora...'
    Invoke-Docker 'Não foi possível parar o backend.' @('stop', $Backend) | Out-Null
    $parado = $true
    $preventivo = & (Join-Path $PSScriptRoot 'backup.ps1') -Destino $Destino -Preventivo -Banco $Banco -Backend $Backend
    Write-Host "Backup preventivo: $preventivo"

    # As de agora continuam no lugar, para a troca poder ser desfeita. Só entra o que falta; se uma de mesmo nome for
    # diferente, a de agora fica guardada até o fim.
    $deAgora = Join-Path $pasta 'de-agora'
    $entram = Join-Path $pasta 'entram'
    foreach ($p in $deAgora, $entram, $substituidas) { New-Item -ItemType Directory -Path $p | Out-Null }
    Invoke-Docker 'Não foi possível ler as imagens de agora.' @('cp', "${Backend}:/data/assets/.", $deAgora) | Out-Null
    foreach ($imagem in (Get-ChildItem -LiteralPath (Join-Path $pasta 'assets') -File)) {
        $atual = Join-Path $deAgora $imagem.Name
        if (Test-Path -LiteralPath $atual) {
            if ((Get-Sha256 $atual) -eq (Get-Sha256 $imagem.FullName)) { continue }
            Copy-Item -LiteralPath $atual -Destination $substituidas
        }
        Copy-Item -LiteralPath $imagem.FullName -Destination $entram
    }
    $imagensTrocadas = $true
    Invoke-Docker 'Não foi possível devolver as imagens.' @('cp', "$entram/.", "${Backend}:/data/assets") | Out-Null

    Rename-Banco $mesa.Nome $antigo
    $trocado = $true
    Rename-Banco $novo $mesa.Nome
    Write-Host 'Iniciando o sistema com os dados restaurados...'
    Invoke-Docker 'Não foi possível iniciar o backend.' @('start', $Backend) | Out-Null
    if (-not (Wait-Backend)) { throw 'O sistema não iniciou com os dados restaurados.' }
    $parado = $false
    # O banco de antes só sai depois de o novo estar no ar e com o que o backup prometeu.
    $depois = Get-Contagens $mesa $mesa.Nome
    foreach ($t in 'campaigns', 'characters', 'scenes', 'tokens') {
        if ($depois[$t] -lt $manifesto.contagens.$t) { throw "A tabela $t não voltou como estava no backup." }
    }
    $trocado = $false
    $imagensTrocadas = $false
    Remove-Banco $mesa $antigo
    Write-Host 'Restauração concluída. Recarregue as páginas abertas da mesa.'
} catch {
    if ($imagensTrocadas -and @(Get-ChildItem -LiteralPath $substituidas -File).Count) { Invoke-DockerOpcional @('cp', "$substituidas/.", "${Backend}:/data/assets") }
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
    Exit-Trava $trava
}
