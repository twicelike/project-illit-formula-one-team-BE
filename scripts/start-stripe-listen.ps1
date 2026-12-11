$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$devYaml = Join-Path $repoRoot "smedia\src\main\resources\application-dev.yaml"
$forwardUrl = "http://localhost:8080/api/v1/payments/stripe/webhook"
$events = "checkout.session.completed,checkout.session.async_payment_succeeded,checkout.session.expired,charge.refunded"

$stripeCmd = Get-Command stripe -ErrorAction SilentlyContinue
$stripeBin = if ($stripeCmd) {
    $stripeCmd.Source
} else {
    @(
        "$env:LOCALAPPDATA\Microsoft\WinGet\Links\stripe.exe",
        (Get-ChildItem "$env:LOCALAPPDATA\Microsoft\WinGet\Packages\Stripe.StripeCli*" -Recurse -Filter "stripe.exe" -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName)
    ) | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
}

if (-not $stripeBin) {
    throw "Stripe CLI executable not found. Install via: winget install --id Stripe.StripeCli -e"
}

if (-not (Test-Path $devYaml)) {
    throw "Dev configuration file not found at $devYaml"
}

$yamlText = Get-Content -Path $devYaml -Raw -Encoding UTF8
$match = [regex]::Match($yamlText, '(?m)^\s*secret-key:\s*["'']?([^\s"''#]+)')
if (-not $match.Success) {
    throw "app.payment.stripe.secret-key is not set in $devYaml"
}
$secretKey = $match.Groups[1].Value.Trim()

Write-Host "Starting Stripe CLI listener -> $forwardUrl"
Write-Host "Subscribed events: $events"

& $stripeBin listen --skip-update --api-key $secretKey --events $events --forward-to $forwardUrl
