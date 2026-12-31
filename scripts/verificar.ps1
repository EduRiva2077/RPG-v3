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
$conferencia = 'tebm_conferencia_' + (Get-Date).ToString('yyyyMMddHHmmss')
try {
    $manifesto = Expand-Backup $Arquivo $pasta
    New-BancoDoDump $mesa (Join-Path $pasta 'banco.dump') $conferencia
    Assert-Contagens $mesa $conferencia $manifesto
    Write-Host "Backup íntegro. Feito em $(([datetime]$manifesto.criadoEm).ToString('dd/MM/yyyy HH:mm')), banco V$($manifesto.versaoDoBanco):"
    $manifesto.contagens.PSObject.Properties | ForEach-Object { Write-Host ("  {0,-24}{1}" -f $_.Name, $_.Value) }
    if (@($manifesto.imagensAusentes).Count) { Write-Warning "$(@($manifesto.imagensAusentes).Count) imagem(ns) já faltava(m) quando o backup foi feito." }
} finally {
    Remove-Banco $mesa $conferencia
    Remove-Item -LiteralPath $pasta -Recurse -Force -ErrorAction SilentlyContinue
}
