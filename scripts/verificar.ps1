<#
.SYNOPSIS
Confere um backup sem tocar na mesa: abre o arquivo, compara cada SHA-256, restaura em um banco temporário e compara as contagens.
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\verificar.ps1 "$HOME\TEBM-Backups\tebm-20270101-230000.zip"
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory, Position = 0)][string]$Arquivo,
    [string]$Banco = 'tebm-v3-db',
    [string]$Backend = 'tebm-v3-backend'
)
. (Join-Path $PSScriptRoot 'comum.ps1')

$Arquivo = (Resolve-Path -LiteralPath $Arquivo).ProviderPath
$mesa = Get-Mesa $Banco $Backend
$pasta = New-PastaTemporaria
$trava = Enter-Trava $mesa
$conferencia = 'tebm_conferencia_' + (New-Marca)
try {
    $manifesto = Expand-Backup $Arquivo $pasta
    New-BancoDoDump $mesa (Join-Path $pasta 'banco.dump') $conferencia
    Assert-Conteudo $mesa $conferencia $manifesto $pasta
    $ausentes = @($manifesto.imagensAusentes | Where-Object { $_ })
    Write-Host "Backup íntegro e $(if ($ausentes.Count) { 'INCOMPLETO' } else { 'completo' }). Feito em $(([datetime]$manifesto.criadoEm).ToString('dd/MM/yyyy HH:mm')), banco V$($manifesto.versaoDoBanco):"
    $manifesto.contagens.PSObject.Properties | ForEach-Object { Write-Host ("  {0,-24}{1}" -f $_.Name, $_.Value) }
    if ($ausentes.Count) { Write-Warning "$($ausentes.Count) imagem(ns) já faltava(m) quando o backup foi feito: $($ausentes -join ', ')" }
} finally {
    Remove-Banco $mesa $conferencia
    Remove-Item -LiteralPath $pasta -Recurse -Force -ErrorAction SilentlyContinue
    Exit-Trava $trava
}
