param(
    [Parameter(Mandatory = $true)]
    [string]$TomcatHome
)

$ErrorActionPreference = 'Stop'
$configPath = Join-Path $TomcatHome 'conf\server.xml'
if (-not (Test-Path -LiteralPath $configPath)) {
    Write-Output 8080
    exit 0
}

[xml]$server = Get-Content -LiteralPath $configPath -Raw
$connector = @($server.Server.Service.Connector) |
    Where-Object {
        $_.protocol -match 'HTTP' -and
        $_.port -and
        [string]$_.SSLEnabled -ne 'true' -and
        [string]$_.scheme -ne 'https'
    } |
    Select-Object -First 1

if (-not $connector) {
    Write-Output 8080
    exit 0
}

Write-Output ([int]$connector.port)
