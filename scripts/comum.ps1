# Funções usadas pelos scripts de backup. Compatível com o Windows PowerShell 5.1.
# Os arquivos binários nunca passam pelo pipeline do PowerShell, que os corromperia: são gerados no contêiner e copiados.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

function Invoke-Docker {
    param([Parameter(Mandatory)][string]$Falha, [Parameter(Mandatory)][string[]]$Argumentos)
    # O Docker escreve avisos em stderr; só o código de saída diz se falhou.
    $anterior = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { $saida = & docker @Argumentos } finally { $ErrorActionPreference = $anterior }
    if ($LASTEXITCODE -ne 0) { throw $Falha }
    return $saida
}

# Para limpezas: se não der certo, segue em frente.
function Invoke-DockerOpcional {
    param([Parameter(Mandatory)][string[]]$Argumentos)
    $ErrorActionPreference = 'Continue'
    & docker @Argumentos | Out-Null
}

function Get-Mesa {
    param([string]$Banco, [string]$Backend)
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'O Docker não está instalado ou não está no PATH.' }
    $rodando = Invoke-Docker 'O Docker não respondeu. Abra o Docker Desktop e tente de novo.' @('ps', '--format', '{{.Names}}')
    if ($rodando -notcontains $Banco) { throw "O banco ($Banco) não está rodando. Suba a mesa com: docker compose up -d" }
    $usuario = "$(Invoke-Docker 'Não foi possível ler o usuário do banco.' @('exec', $Banco, 'printenv', 'POSTGRES_USER'))".Trim()
    $nome = "$(Invoke-Docker 'Não foi possível ler o nome do banco.' @('exec', $Banco, 'printenv', 'POSTGRES_DB'))".Trim()
    if ($nome -notmatch '^[a-z_][a-z0-9_]*$') { throw "O nome do banco ($nome) não é aceito por estes scripts." }
    return [pscustomobject]@{ Banco = $Banco; Backend = $Backend; Usuario = $usuario; Nome = $nome }
}

function Invoke-Sql {
    param($Mesa, [string]$Base, [string]$Sql, [string]$Falha = 'O banco recusou um comando.')
    return @(Invoke-Docker $Falha @('exec', '-e', 'PGOPTIONS=--client-min-messages=warning', $Mesa.Banco, 'psql', '-U', $Mesa.Usuario, '-d', $Base, '-v', 'ON_ERROR_STOP=1', '-qtA', '-c', $Sql))
}

# Restaura um dump em um banco novo, à parte. Nada do banco em uso é tocado.
function New-BancoDoDump {
    param($Mesa, [string]$Dump, [string]$Base)
    $remoto = "/tmp/$Base.dump"
    Invoke-Docker 'Não foi possível copiar o dump para o contêiner.' @('cp', $Dump, "$($Mesa.Banco):$remoto") | Out-Null
    try {
        Invoke-Sql $Mesa 'postgres' "create database $Base" | Out-Null
        Invoke-Docker 'O dump não pôde ser restaurado: o arquivo está incompleto ou corrompido.' @('exec', $Mesa.Banco, 'pg_restore', '-U', $Mesa.Usuario, '-d', $Base, '--no-owner', '--exit-on-error', $remoto) | Out-Null
    } finally {
        Invoke-DockerOpcional @('exec', $Mesa.Banco, 'rm', '-f', $remoto)
    }
}

function Remove-Banco {
    param($Mesa, [string]$Base)
    Invoke-Sql $Mesa 'postgres' "drop database if exists $Base with (force)" | Out-Null
}

function Get-Contagens {
    param($Mesa, [string]$Base)
    $contagens = [ordered]@{}
    foreach ($tabela in (Invoke-Sql $Mesa $Base "select table_name from information_schema.tables where table_schema = 'public' and table_type = 'BASE TABLE' order by 1")) {
        $contagens[$tabela] = [long]"$(Invoke-Sql $Mesa $Base "select count(*) from public.$tabela")"
    }
    if (-not $contagens.Contains('campaigns')) { throw 'Este banco não é da TEBM V3: falta a tabela de campanhas.' }
    return $contagens
}

function Get-VersaoDoBanco {
    param($Mesa, [string]$Base)
    return [int]"$(Invoke-Sql $Mesa $Base 'select max(version::int) from flyway_schema_history where success')"
}

function Get-Sha256 {
    param([string]$Arquivo)
    return (Get-FileHash -LiteralPath $Arquivo -Algorithm SHA256).Hash.ToLowerInvariant()
}

function New-PastaTemporaria {
    $pasta = Join-Path ([IO.Path]::GetTempPath()) ('tebm-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $pasta | Out-Null
    return $pasta
}

# Abre o arquivo, confere cada SHA-256 e devolve o manifesto. Qualquer diferença interrompe.
function Expand-Backup {
    param([string]$Arquivo, [string]$Pasta)
    try { [IO.Compression.ZipFile]::ExtractToDirectory($Arquivo, $Pasta) } catch { throw "O arquivo não abre: está incompleto ou corrompido. ($($_.Exception.Message))" }
    $caminho = Join-Path $Pasta 'manifesto.json'
    if (-not (Test-Path -LiteralPath $caminho)) { throw 'Este arquivo não é um backup da TEBM V3: falta o manifesto.' }
    $manifesto = Get-Content -LiteralPath $caminho -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($manifesto.formato -ne 1) { throw "Formato de backup desconhecido: $($manifesto.formato)." }
    foreach ($item in $manifesto.arquivos) {
        if ($item.nome -notmatch '^(banco\.dump|assets/[0-9a-f-]{36})$') { throw "O manifesto cita um arquivo inesperado: $($item.nome)" }
        $local = Join-Path $Pasta $item.nome
        if (-not (Test-Path -LiteralPath $local)) { throw "Falta no backup: $($item.nome)" }
        if ((Get-Sha256 $local) -ne $item.sha256) { throw "Arquivo alterado ou corrompido: $($item.nome)" }
    }
    if (@($manifesto.arquivos | Where-Object { $_.nome -eq 'banco.dump' }).Count -ne 1) { throw 'O backup não tem o dump do banco.' }
    return $manifesto
}

function Assert-Contagens {
    param($Mesa, [string]$Base, $Manifesto)
    $atual = Get-Contagens $Mesa $Base
    foreach ($tabela in $Manifesto.contagens.PSObject.Properties) {
        if ($atual[$tabela.Name] -ne $tabela.Value) { throw "A tabela $($tabela.Name) voltou com $($atual[$tabela.Name]) linhas; o backup registrou $($tabela.Value)." }
    }
}
