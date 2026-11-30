Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repoRoot = (& git rev-parse --show-toplevel).Trim()
if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($repoRoot)) {
    throw 'Current directory is not inside a Git repository.'
}
$repoRoot = [System.IO.Path]::GetFullPath($repoRoot)

. (Join-Path $repoRoot 'scripts\runtime\branch-runtime-profile.ps1')

function Read-Text {
    param([Parameter(Mandatory = $true)][string]$RelativePath)
    $path = Join-Path $repoRoot $RelativePath
    if (-not (Test-Path $path)) {
        throw "Missing required file: $RelativePath"
    }
    [System.IO.File]::ReadAllText($path, [System.Text.Encoding]::UTF8)
}

function Assert-Contains {
    param(
        [Parameter(Mandatory = $true)][string]$RelativePath,
        [Parameter(Mandatory = $true)][string[]]$Needles
    )
    $content = Read-Text -RelativePath $RelativePath
    foreach ($needle in $Needles) {
        if (-not $content.Contains($needle)) {
            throw "File '$RelativePath' is missing required text: $needle"
        }
    }
}

function Assert-EnvPort {
    param(
        [Parameter(Mandatory = $true)][string]$RelativePath,
        [Parameter(Mandatory = $true)][int]$FrontendPort,
        [Parameter(Mandatory = $true)][int]$BackendPort
    )
    Assert-Contains -RelativePath $RelativePath -Needles @(
        "VITE_PORT=$FrontendPort",
        "VITE_BASE_URL='http://127.0.0.1:$BackendPort'",
        "VITE_PROXY_TARGET='http://127.0.0.1:$BackendPort'"
    )
}

$branch = Get-GitValue -RepoRoot $repoRoot -Arguments @('branch', '--show-current')
$context = Resolve-BranchRuntimeContext -RepoRoot $repoRoot -Branch $branch
$profile = $context.Profile
$ports = $context.Ports

$expectedProfiles = @('int_main', 'int_batch', 'int_shedule', 'int_qms')
$actualProfiles = @(Get-BranchRuntimeProfiles | ForEach-Object { $_.Name })
if (@(Compare-Object $expectedProfiles $actualProfiles).Count -gt 0) {
    throw 'Runtime profiles differ from the supported four-profile contract.'
}
$defaultMain = @(Get-BranchRuntimeProfiles | Where-Object { $_.Branches -contains 'int_main' -and $_.DefaultForBranch })
if ($defaultMain.Count -ne 1 -or $defaultMain[0].Name -ne 'int_main' -or
    $defaultMain[0].FrontendBasePort -ne 8081 -or $defaultMain[0].BackendBasePort -ne 48081) {
    throw 'The default int_main runtime must use frontend 8081 and backend 48081.'
}

Assert-Contains -RelativePath 'docs\branch-runtime-ports.md' -Needles @(
    $script:PortContractVersion,
    '`int_main`',
    'default profile',
    '`8081`',
    '`48081`',
    '`int_batch`',
    '`int_batch`, default profile',
    '`8041`',
    '`48041`',
    '`int_shedule`',
    '`int_shedule` or `int_schedule`, default profile',
    '`8021`',
    '`48021`',
    '`int_qms`',
    '`int_qms`, default profile',
    '`8061`',
    '`48061`',
    'slots 101 and above',
    '`20..30`',
    '`31..40`',
    '`41..50`',
    '`51..60`',
    '`61..70`',
    '`71..80`',
    '`81..90`',
    '`91..100`',
    'reserve-worktree-slot.ps1'
)

Assert-Contains -RelativePath 'docs\local-runtime.md' -Needles @(
    "PORT_CONTRACT_VERSION: $script:PortContractVersion",
    '`int_main`',
    '`8081`',
    '`48081`',
    '`int_batch`',
    '`8041`',
    '`48041`',
    '`int_shedule`',
    '`8021`',
    '`48021`',
    '`int_qms`',
    '`8061`',
    '`48061`',
    'slot >= 101',
    '`20..30`',
    '31..40',
    '41..50',
    '51..60',
    '61..70',
    '71..80',
    '81..90',
    '91..100',
    'reserve-worktree-slot.ps1'
)

Assert-Contains -RelativePath 'docs\worktree-restrictions.md' -Needles @(
    "PORT_CONTRACT_VERSION: $script:PortContractVersion",
    '`int_main` profile',
    '`int_batch` profile',
    '`int_shedule` profile',
    '`int_qms` profile',
    'profile',
    'slot >= 101',
    '20..30',
    '31..40',
    '41..50',
    'reserve-worktree-slot.ps1'
)

Assert-Contains -RelativePath 'docs\codex-branch-runtime-handoff.md' -Needles @(
    "PORT_CONTRACT_VERSION: $script:PortContractVersion",
    'reserve-worktree-slot.ps1',
    'slots 101 and above',
    '`20..30`',
    '`31..40`',
    '`41..50`',
    '`51..60`',
    '`61..70`',
    '`71..80`',
    '`81..90`',
    '`91..100`'
)

Assert-Contains -RelativePath 'AGENTS.md' -Needles @(
    'Branch runtime port matrix',
    'docs\branch-runtime-ports.md',
    'int_main=8081/48081',
    'slots 101 and above',
    'reserve-worktree-slot.ps1'
)

Assert-Contains -RelativePath 'IntRuoyiFronted\vite.config.ts' -Needles @(
    'processEnvOverrides',
    '...processEnvOverrides'
)

Assert-EnvPort -RelativePath 'IntRuoyiFronted\.env.branch-batch' -FrontendPort 8041 -BackendPort 48041
Assert-EnvPort -RelativePath 'IntRuoyiFronted\.env.branch-shedule' -FrontendPort 8021 -BackendPort 48021
Assert-EnvPort -RelativePath 'IntRuoyiFronted\.env.branch-qms' -FrontendPort 8061 -BackendPort 48061

$legacySheduleEnv = Join-Path $repoRoot 'IntRuoyiFronted\.env.shedule'
if (Test-Path $legacySheduleEnv) {
    Assert-EnvPort -RelativePath 'IntRuoyiFronted\.env.shedule' -FrontendPort 8021 -BackendPort 48021
}

foreach ($required in @(
    'scripts\runtime\branch-runtime-profile.ps1',
    'scripts\runtime\reserve-worktree-slot.ps1',
    'scripts\runtime\show-branch-runtime.ps1',
    'scripts\runtime\start-branch-frontend.ps1',
    'scripts\runtime\start-branch-backend.ps1',
    'scripts\git\install-branch-runtime-hooks.ps1',
    '.githooks\pre-commit',
    '.githooks\pre-merge-commit',
    '.githooks\post-merge',
    '.githooks\pre-push'
)) {
    if (-not (Test-Path (Join-Path $repoRoot $required))) {
        throw "Missing required file: $required"
    }
}

$registryEntries = @(Read-BranchRuntimePortRegistryEntries)
Assert-BranchRuntimePortRegistryEntries -Entries $registryEntries

$hooksPath = (& git -C $repoRoot config --get core.hooksPath)
if ($LASTEXITCODE -ne 0 -or $hooksPath -ne '.githooks') {
    throw "Git hooks are not installed for this workspace. Run scripts\git\install-branch-runtime-hooks.ps1."
}

Write-Output "Branch runtime port guard passed for $branch/$($profile.Name): frontend $($ports.FrontendPort), backend $($ports.BackendPort)."
