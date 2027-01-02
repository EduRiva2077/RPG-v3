<#
.SYNOPSIS
Faz um backup por dia pelo Agendador de Tarefas do Windows. Se o computador estava desligado no horário, faz ao ligar.
.DESCRIPTION
O Docker Desktop precisa estar aberto e a mesa, no ar; sem isso o backup do dia falha e fica registrado em backup.log.
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1 -Horario 23:30 -Manter 30
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1 -Estado
Mostra quando o backup rodou pela última vez e o resultado.
.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1 -Remover
#>
[CmdletBinding()]
param(
    [ValidatePattern('^([01]\d|2[0-3]):[0-5]\d$')][string]$Horario = '23:00',
    [string]$Destino = $(if ($env:TEBM_BACKUP_DIR) { $env:TEBM_BACKUP_DIR } else { Join-Path $HOME 'TEBM-Backups' }),
    [ValidateRange(0, 1000)][int]$Manter = 15,
    [switch]$Estado,
    [switch]$Remover
)
$ErrorActionPreference = 'Stop'
$tarefa = 'TEBM V3 - backup'
if ($Remover) {
    Unregister-ScheduledTask -TaskName $tarefa -Confirm:$false
    Write-Host 'Backup diário desligado. Os arquivos já feitos continuam na pasta.'
    return
}
if ($Estado) {
    $info = Get-ScheduledTask -TaskName $tarefa -ErrorAction SilentlyContinue | Get-ScheduledTaskInfo
    if (-not $info) { Write-Host 'O backup diário não está agendado.'; return }
    $resultado = switch ($info.LastTaskResult) { 0 { 'deu certo' } 267009 { 'está rodando agora' } 267011 { 'ainda não rodou' } default { "FALHOU (código $_)" } }
    Write-Host "Última execução: $($info.LastRunTime), $resultado. Próxima: $($info.NextRunTime)."
    $registro = Join-Path $Destino 'backup.log'
    if (Test-Path -LiteralPath $registro) { Get-Content -LiteralPath $registro -Tail 8 -Encoding UTF8 }
    return
}
if ("$Destino$PSScriptRoot" -match "['""]") { throw 'Escolha uma pasta sem aspas no nome.' }
New-Item -ItemType Directory -Force -Path $Destino | Out-Null
$Destino = (Resolve-Path -LiteralPath $Destino).ProviderPath
$script = Join-Path $PSScriptRoot 'backup.ps1'
$registro = Join-Path $Destino 'backup.log'
$comando = "try { & '$script' -Destino '$Destino' -Manter $Manter *>&1 | Out-File -Append -Encoding utf8 '$registro' } catch { (Get-Date).ToString('s') + ' FALHOU: ' + `$_ | Out-File -Append -Encoding utf8 '$registro'; exit 1 }"
$codificado = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($comando))
$acao = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -EncodedCommand $codificado"
$quando = New-ScheduledTaskTrigger -Daily -At $Horario
$opcoes = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -ExecutionTimeLimit (New-TimeSpan -Hours 1)
Register-ScheduledTask -TaskName $tarefa -Action $acao -Trigger $quando -Settings $opcoes -Force | Out-Null
Write-Host "Backup diário às $Horario em $Destino, guardando $(if ($Manter) { "os últimos $Manter" } else { 'todos' }). O resultado de cada um fica em backup.log."
