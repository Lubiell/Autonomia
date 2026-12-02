# Instala o orquestrador no nível do usuário (~\.claude), valendo para todos os projetos.
# Uso: powershell -ExecutionPolicy Bypass -File .\install.ps1   (destino: ~\.claude; ou defina $env:CLAUDE_HOME)
$ErrorActionPreference = 'Stop'

$Src = $PSScriptRoot
$Dest = if ($env:CLAUDE_HOME) { $env:CLAUDE_HOME } else { Join-Path $HOME '.claude' }
$Dest = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Dest)
$Utf8 = New-Object Text.UTF8Encoding $false
$Backup = Join-Path $Dest ("backup-orquestrador-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))

# Copia src para dst; se dst existir com conteúdo diferente, guarda cópia no backup.
function Install-File($SrcFile, $Rel) {
    $Dst = Join-Path $Dest $Rel
    if ((Test-Path -LiteralPath $Dst) -and ((Get-FileHash -LiteralPath $SrcFile).Hash -ne (Get-FileHash -LiteralPath $Dst).Hash)) {
        $Bak = Join-Path $Backup $Rel
        New-Item -ItemType Directory -Force (Split-Path $Bak) | Out-Null
        Copy-Item -LiteralPath $Dst $Bak
        Write-Host "  backup: $Rel"
    }
    New-Item -ItemType Directory -Force (Split-Path $Dst) | Out-Null
    Copy-Item -LiteralPath $SrcFile $Dst -Force
    Write-Host "  ok: $Rel"
}

Write-Host "Instalando em $Dest"
New-Item -ItemType Directory -Force $Dest | Out-Null

Install-File (Join-Path $Src 'CLAUDE.md') 'CLAUDE.md'
Get-ChildItem (Join-Path $Src '.claude\agents\*.md') | ForEach-Object {
    Install-File $_.FullName (Join-Path 'agents' $_.Name)
}
$SkillsRoot = Join-Path $Src '.claude'
foreach ($Dir in 'skills', 'hooks') {
    $DirPath = Join-Path $SkillsRoot $Dir
    if (-not (Test-Path -LiteralPath $DirPath)) { continue }
    Get-ChildItem -LiteralPath $DirPath -Recurse -File | ForEach-Object {
        Install-File $_.FullName $_.FullName.Substring($SkillsRoot.Length + 1)
    }
}

# settings.json: junta deny/ask, hooks e sandbox aos existentes, sem apagar nada do usuário.
# O caminho ${CLAUDE_PROJECT_DIR}/.claude/ dos hooks vira o da instalação (com /, que o Git Bash aceita).
# A seção "sandbox" só entra se o usuário ainda não tiver uma.
$Settings = Join-Path $Dest 'settings.json'
$SrcSettings = Join-Path $Src '.claude\settings.json'
# Lê como UTF-8 explícito (o PS 5.1 assume ANSI). No PS 7.5+, -DateKind String evita converter datas.
$JsonArgs = @{}
if ((Get-Command ConvertFrom-Json).Parameters.ContainsKey('DateKind')) { $JsonArgs.DateKind = 'String' }
$IsNew = -not (Test-Path -LiteralPath $Settings)
$DstText = if ($IsNew) { '' } else { [IO.File]::ReadAllText($Settings, $Utf8) }
# Arquivo vazio ou só com espaços conta como configuração vazia (ConvertFrom-Json devolveria $null).
$DstJson = if ([string]::IsNullOrWhiteSpace($DstText)) { [pscustomobject]@{} } else { $DstText | ConvertFrom-Json @JsonArgs }
$SrcJson = [IO.File]::ReadAllText($SrcSettings, $Utf8) | ConvertFrom-Json @JsonArgs
if (-not $DstJson.permissions) {
    $DstJson | Add-Member -NotePropertyName permissions -NotePropertyValue ([pscustomobject]@{})
}
$Added = 0
foreach ($Key in 'deny', 'ask') {
    $Cur = @($DstJson.permissions.$Key | Where-Object { $_ })
    $New = @($SrcJson.permissions.$Key | Where-Object { $Cur -cnotcontains $_ })
    $Added += $New.Count
    $DstJson.permissions | Add-Member -NotePropertyName $Key -NotePropertyValue ($Cur + $New) -Force
}
if ($SrcJson.hooks) {
    if (-not $DstJson.hooks) {
        $DstJson | Add-Member -NotePropertyName hooks -NotePropertyValue ([pscustomobject]@{})
    }
    $DestFwd = $Dest -replace '\\', '/'
    $SrcHooks = ($SrcJson.hooks | ConvertTo-Json -Depth 20).Replace('${CLAUDE_PROJECT_DIR}/.claude/', "$DestFwd/") | ConvertFrom-Json
    foreach ($Ev in $SrcHooks.PSObject.Properties) {
        $Cur = @($DstJson.hooks.($Ev.Name) | Where-Object { $_ })
        $Known = @($Cur | ForEach-Object { $_.hooks } | ForEach-Object { $_.command })
        $New = @($Ev.Value | Where-Object { @($_.hooks | Where-Object { $Known -ccontains $_.command }).Count -eq 0 })
        $Added += $New.Count
        $DstJson.hooks | Add-Member -NotePropertyName $Ev.Name -NotePropertyValue ($Cur + $New) -Force
    }
}
if ($SrcJson.sandbox -and -not $DstJson.PSObject.Properties['sandbox']) {
    $DstJson | Add-Member -NotePropertyName sandbox -NotePropertyValue $SrcJson.sandbox
    $Added++
}
if ($IsNew) {
    [IO.File]::WriteAllText($Settings, ($DstJson | ConvertTo-Json -Depth 20), $Utf8)
    Write-Host "  ok: settings.json (novo)"
} elseif ($Added -eq 0) {
    Write-Host "  ok: settings.json (já atualizado)"
} else {
    New-Item -ItemType Directory -Force $Backup | Out-Null
    Copy-Item -LiteralPath $Settings (Join-Path $Backup 'settings.json')
    Write-Host "  backup: settings.json"
    # UTF-8 sem BOM: o Windows PowerShell 5.1 grava BOM com -Encoding UTF8, e o JSON pode falhar ao carregar.
    [IO.File]::WriteAllText($Settings, ($DstJson | ConvertTo-Json -Depth 20), $Utf8)
    Write-Host "  ok: settings.json (mesclado)"
}

if (Test-Path -LiteralPath $Backup) { Write-Host "Backup dos arquivos substituídos: $Backup" }
if (Get-Command snip -ErrorAction SilentlyContinue) { Write-Host "  ok: snip encontrado (economia de tokens ligada no hook snip.sh)" }
else { Write-Host "  dica: instale o snip para economizar tokens na saída de comandos (README, Economia de tokens)" }
Write-Host "Pronto. Remova o CLAUDE.md da raiz dos projetos que tinham cópia dele, para não carregar as regras em dobro."
