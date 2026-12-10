function Get-DccSignatureEvidenceRuntimeConfig {
    param(
        [Parameter(Mandatory = $true)][string]$RepoRoot,
        [switch]$AllowLocalConfig
    )

    $secret = $env:DCC_SIGNATURE_EVIDENCE_HMAC_SECRET
    $keyVersion = $env:DCC_SIGNATURE_EVIDENCE_KEY_VERSION
    if (($null -eq $secret -or $secret.Trim().Length -eq 0 -or
            $null -eq $keyVersion -or $keyVersion.Trim().Length -eq 0) -and $AllowLocalConfig) {
        $localConfigPath = Join-Path $RepoRoot 'IntRuoyiBackend\.runtime\local-dcc-signature-evidence.ps1'
        if (Test-Path -LiteralPath $localConfigPath -PathType Leaf) {
            $localConfig = & $localConfigPath
            if ($null -eq $secret -or $secret.Trim().Length -eq 0) { $secret = [string]$localConfig.HmacSecret }
            if ($null -eq $keyVersion -or $keyVersion.Trim().Length -eq 0) { $keyVersion = [string]$localConfig.KeyVersion }
        }
    }

    if ([string]::IsNullOrWhiteSpace($secret)) {
        throw 'Missing required backend configuration: DCC_SIGNATURE_EVIDENCE_HMAC_SECRET.'
    }
    if ([string]::IsNullOrWhiteSpace($keyVersion)) {
        throw 'Missing required backend configuration: DCC_SIGNATURE_EVIDENCE_KEY_VERSION.'
    }

    $env:DCC_SIGNATURE_EVIDENCE_HMAC_SECRET = $secret
    $env:DCC_SIGNATURE_EVIDENCE_KEY_VERSION = $keyVersion
    return [pscustomobject]@{ HmacSecret = $secret; KeyVersion = $keyVersion }
}
