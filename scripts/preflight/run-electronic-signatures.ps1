[CmdletBinding()]
param(
    [string]$EvidenceDirectory = ('output/esig/check-{0:yyyyMMdd-HHmmss}' -f (Get-Date))
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Push-Location -LiteralPath $root
try {
    foreach ($tool in 'python.exe', 'node.exe', 'pnpm.cmd', 'mvn.cmd') {
        Get-Command $tool -ErrorAction Stop | Out-Null
    }
    if (Test-Path -LiteralPath $EvidenceDirectory) {
        throw "Use a new evidence directory to keep test runs separate: $EvidenceDirectory"
    }
    python.exe -X utf8 -m unittest discover -s scripts/tests -p test_electronic_signature_gate.py
    if ($LASTEXITCODE -ne 0) { throw 'Signature governance self-tests failed.' }
    python.exe -X utf8 scripts/preflight/check-electronic-signatures.py
    if ($LASTEXITCODE -ne 0) { throw 'Signature inventory is inconsistent.' }
    $folder = (New-Item -ItemType Directory -Path $EvidenceDirectory).FullName
    $list = Get-Content -Encoding UTF8 -Raw 'config/electronic-signature/regression.json' | ConvertFrom-Json
    # Surefire accepts short selectors. The reader requires every fully qualified class in the list.
    $names = $list.java | ForEach-Object { $_.Split('.')[-1] } | Sort-Object -Unique
    $testArg = '-Dtest=' + ($names -join ',')
    $marker = Join-Path $folder 'java-start'
    New-Item -ItemType File -Path $marker | Out-Null
    Push-Location -LiteralPath 'IntRuoyiBackend'
    try {
        mvn.cmd -o -pl 'yudao-server' -am '-Dsurefire.failIfNoSpecifiedTests=false' '-Dstyle.color=never' $testArg test
        $mavenExit = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    python.exe -X utf8 scripts/preflight/signature_evidence.py collect-java $folder --since $marker
    $javaExit = $LASTEXITCODE
    Push-Location -LiteralPath 'IntRuoyiFronted'
    try {
        pnpm.cmd ts:check
        $typeExit = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    python.exe -X utf8 scripts/preflight/signature_evidence.py run-node $folder
    $nodeExit = $LASTEXITCODE
    $matrix = Join-Path $folder 'matrix.html'
    python.exe -X utf8 scripts/preflight/check-electronic-signatures.py --evidence $folder --report $matrix
    $reportExit = $LASTEXITCODE
    if (($mavenExit, $javaExit, $typeExit, $nodeExit, $reportExit) -ne 0) {
        throw "Validation failed. Maven=$mavenExit Java=$javaExit TypeScript=$typeExit Node=$nodeExit Report=$reportExit"
    }
    Write-Output "Automated checks only. Review page evidence separately. $matrix"
} finally {
    Pop-Location
}
