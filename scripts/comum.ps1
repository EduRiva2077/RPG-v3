# Funções usadas pelos scripts de backup. Compatível com o Windows PowerShell 5.1.
# Os arquivos binários nunca passam pelo pipeline do PowerShell, que os corromperia: são gerados no contêiner e copiados.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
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

# Backup, conferência e restauração da mesma mesa nunca rodam juntos. Quem segura o arquivo é o processo: se ele cair, o
# Windows solta sozinho. Devolve $null quando este mesmo processo já tem a trava (a restauração chama o backup).
function Enter-Trava {
    param($Mesa, [int]$EsperaSegundos = 60)
    if ($global:TebmTrava) { return $null }
    $caminho = Join-Path ([IO.Path]::GetTempPath()) "$($Mesa.Banco).trava"
    $limite = (Get-Date).AddSeconds($EsperaSegundos)
    while ($true) {
        try {
            $global:TebmTrava = [IO.File]::Open($caminho, [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
            break
        } catch [IO.IOException] {
            if ((Get-Date) -ge $limite) { throw 'Outro backup ou restauração desta mesa está em andamento. Espere terminar e tente de novo.' }
            Start-Sleep -Seconds 1
        }
    }
    # Com a trava na mão, o que tiver estes nomes sobrou de uma execução interrompida.
    foreach ($sobra in (Get-Bancos $Mesa '^tebm_(conferencia|novo)_\d{14}(_[0-9a-f]{8})?$')) { Remove-Banco $Mesa $sobra }
    return $global:TebmTrava
}

function Exit-Trava {
    param($Trava)
    if ($Trava) {
        $Trava.Dispose()
        $global:TebmTrava = $null
    }
}

# Hora e sorteio: dois nomes nunca coincidem, nem no mesmo segundo.
function New-Marca { return (Get-Date).ToString('yyyyMMddHHmmss') + '_' + [Guid]::NewGuid().ToString('N').Substring(0, 8) }

function Get-Bancos {
    param($Mesa, [string]$Padrao)
    return @(Invoke-Sql $Mesa 'postgres' 'select datname from pg_database order by 1' | Where-Object { $_ -match $Padrao })
}

# Uma restauração interrompida no meio da troca deixa o banco original guardado com outro nome.
function Get-Interrompida {
    param($Mesa)
    return [pscustomobject]@{
        Antigos = @(Get-Bancos $Mesa '^tebm_antigo_\d{14}(_[0-9a-f]{8})?$')
        SemBanco = -not @(Get-Bancos $Mesa "^$($Mesa.Nome)`$").Count
    }
}

function Assert-Espaco {
    param([string]$Pasta, [long]$Bytes)
    $livre = $null
    try { $livre = (New-Object IO.DriveInfo ((Resolve-Path -LiteralPath $Pasta).ProviderPath)).AvailableFreeSpace } catch { Write-Verbose 'Pasta de rede: o espaço livre não pôde ser lido.' }
    if ($null -ne $livre -and $livre -lt $Bytes) {
        throw ('Falta espaço em {0}: são precisos {1:n0} MB e há {2:n0} MB livres.' -f $Pasta, [Math]::Ceiling($Bytes / 1MB), [Math]::Floor($livre / 1MB))
    }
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

# Abre o arquivo e devolve o manifesto. Só sai do zip o que o manifesto cita, com nome conhecido e SHA-256 igual; qualquer
# arquivo a mais, a menos, repetido ou alterado interrompe. O SHA-256 prova que o arquivo está inteiro, não quem o fez.
function Expand-Backup {
    param([string]$Arquivo, [string]$Pasta)
    try { $zip = [IO.Compression.ZipFile]::OpenRead($Arquivo) } catch { throw "O arquivo não abre: está incompleto ou corrompido. ($($_.Exception.Message))" }
    try {
        $entradas = @{}
        foreach ($entrada in $zip.Entries) {
            $nome = $entrada.FullName.Replace('\', '/') # o .NET do Windows PowerShell já gravou assim
            if ($nome -eq 'assets/') { continue }
            if ($nome -cnotmatch '^(manifesto\.json|banco\.dump|assets/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12})$') { throw "O backup traz um arquivo inesperado: $nome" }
            if ($entradas.ContainsKey($nome)) { throw "O backup traz o mesmo arquivo duas vezes: $nome" }
            $entradas[$nome] = $entrada
        }
        if (-not $entradas.ContainsKey('manifesto.json')) { throw 'Este arquivo não é um backup da TEBM V3: falta o manifesto.' }
        $total = [long]0
        foreach ($entrada in $entradas.Values) { $total += $entrada.Length }
        Assert-Espaco $Pasta $total

        $manifesto = Get-Content -LiteralPath (Get-Extraido $entradas['manifesto.json'] (Join-Path $Pasta 'manifesto.json')) -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($manifesto.formato -ne 1) { throw "Formato de backup desconhecido: $($manifesto.formato)." }
        New-Item -ItemType Directory -Force -Path (Join-Path $Pasta 'assets') | Out-Null
        $vistos = @{}
        foreach ($item in $manifesto.arquivos) {
            $nome = "$($item.nome)"
            if ($nome -ceq 'manifesto.json' -or $vistos.ContainsKey($nome)) { throw "O manifesto cita um arquivo inesperado: $nome" }
            $vistos[$nome] = $true
            if (-not $entradas.ContainsKey($nome)) { throw "Falta no backup: $nome" }
            if ((Get-Sha256 (Get-Extraido $entradas[$nome] (Join-Path $Pasta $nome))) -ne $item.sha256) { throw "Arquivo alterado ou corrompido: $nome" }
        }
        if (-not $vistos.ContainsKey('banco.dump')) { throw 'O backup não tem o dump do banco.' }
        foreach ($nome in $entradas.Keys) { if ($nome -ne 'manifesto.json' -and -not $vistos.ContainsKey($nome)) { throw "O backup traz um arquivo que o manifesto não cita: $nome" } }
        return $manifesto
    } finally { $zip.Dispose() }
}

function Get-Extraido {
    param($Entrada, [string]$Caminho)
    try { [IO.Compression.ZipFileExtensions]::ExtractToFile($Entrada, $Caminho) } catch { throw "Arquivo alterado ou corrompido: $($Entrada.FullName) ($($_.Exception.Message))" }
    return $Caminho
}

# Imagens do banco que não estão na pasta, ou estão com outro tamanho.
function Get-ImagensRuins {
    param($Mesa, [string]$Base, [string]$Pasta)
    return @(Invoke-Sql $Mesa $Base "select id || ' ' || size_bytes from assets order by 1" | Where-Object { $_ } | ForEach-Object {
        $id, $tamanho = $_ -split ' '
        $arquivo = Get-Item -LiteralPath (Join-Path $Pasta $id) -ErrorAction SilentlyContinue
        if (-not $arquivo -or $arquivo.Length -ne [long]$tamanho) { $id }
    })
}

# O banco, o manifesto e os arquivos precisam contar a mesma história.
function Assert-Conteudo {
    param($Mesa, [string]$Base, $Manifesto, [string]$Pasta)
    Assert-Contagens $Mesa $Base $Manifesto
    $declaradas = @($Manifesto.imagensAusentes | Where-Object { $_ })
    foreach ($id in (Get-ImagensRuins $Mesa $Base (Join-Path $Pasta 'assets'))) {
        if ($declaradas -notcontains $id) { throw "O banco do backup cita a imagem $id, que não está no arquivo nem foi declarada ausente." }
    }
    $citadas = @(Invoke-Sql $Mesa $Base 'select id from assets' | Where-Object { $_ })
    foreach ($item in $Manifesto.arquivos) {
        if ($item.nome -ne 'banco.dump' -and $citadas -notcontains $item.nome.Substring(7)) { throw "O backup traz uma imagem que o banco não conhece: $($item.nome)" }
    }
}

function Assert-Contagens {
    param($Mesa, [string]$Base, $Manifesto)
    $atual = Get-Contagens $Mesa $Base
    foreach ($tabela in $Manifesto.contagens.PSObject.Properties) {
        if ($atual[$tabela.Name] -ne $tabela.Value) { throw "A tabela $($tabela.Name) voltou com $($atual[$tabela.Name]) linhas; o backup registrou $($tabela.Value)." }
    }
}
