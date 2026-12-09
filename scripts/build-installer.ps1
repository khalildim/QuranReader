[CmdletBinding()]
param([ValidatePattern('^[A-Za-z0-9][A-Za-z0-9_-]*$')][string]$DistributionName = 'distribution')
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$buildRoot = Join-Path $projectRoot 'target'
$distribution = Join-Path $buildRoot $DistributionName
$image = Join-Path $distribution 'QuranReader'
[xml]$pom = Get-Content -LiteralPath (Join-Path $projectRoot 'pom.xml')
$version = [string]$pom.project.version
if (-not (Test-Path -LiteralPath (Join-Path $image 'QuranReader.exe'))) {
    throw 'Build the application image first: ./scripts/package-windows.ps1'
}
if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source -Parent) -Parent
}
$jpackage = Join-Path $env:JAVA_HOME 'bin/jpackage.exe'
$toolRoot = Join-Path $buildRoot 'tools/wix'
$wix = Join-Path $toolRoot 'wix.exe'
$wixVersion = '5.0.2' # WiX major explicitly supported by JDK 25.
$previousPath = $env:PATH
$previousExtensions = $env:WIX_EXTENSIONS
try {
    if (-not (Test-Path -LiteralPath $wix)) {
        & dotnet tool install wix --version $wixVersion --tool-path $toolRoot --allow-roll-forward --source https://api.nuget.org/v3/index.json
        if ($LASTEXITCODE -ne 0) { throw 'WiX installation failed. A .NET SDK 9 or newer and internet access are required.' }
    }
    $installedVersion = & $wix --version
    if ($LASTEXITCODE -ne 0 -or $installedVersion -notmatch ('^' + [regex]::Escape($wixVersion) + '([+.]|$)')) {
        throw "Expected WiX $wixVersion; found $installedVersion in $toolRoot."
    }
    # WiX's global extension cache is redirected into target; no machine-wide tools are changed.
    $env:WIX_EXTENSIONS = Join-Path $buildRoot 'tools/wix-extensions'
    $env:PATH = $toolRoot + [IO.Path]::PathSeparator + $previousPath
    $extensions = & $wix extension list --global
    # WiX 5 returns 2, without output, when the extension cache is empty.
    if ($LASTEXITCODE -ne 0 -and -not ($LASTEXITCODE -eq 2 -and -not $extensions)) {
        throw "Could not inspect WiX extensions: $extensions (exit $LASTEXITCODE)"
    }
    foreach ($extension in @('WixToolset.UI.wixext', 'WixToolset.Util.wixext')) {
        if (-not ($extensions -match ([regex]::Escape($extension) + '.*' + [regex]::Escape($wixVersion)))) {
            & $wix extension add --global "$extension/$wixVersion"
            if ($LASTEXITCODE -ne 0) { throw "Failed to fetch $extension." }
        }
    }
    $work = Join-Path $buildRoot ('installer-work/' + [guid]::NewGuid().ToString('N'))
    $arguments = @(
        '--type', 'exe', '--name', 'QuranReader', '--app-version', $version,
        '--app-image', $image, '--dest', $distribution, '--temp', $work,
        '--vendor', 'QuranReader', '--description', 'Offline Quran reading and recitation',
        '--win-per-user-install', '--install-dir', 'Programs\QuranReader',
        '--win-menu', '--win-menu-group', 'QuranReader',
        '--win-shortcut', '--win-shortcut-prompt', '--win-dir-chooser',
        '--win-upgrade-uuid', '9ee505a0-f51c-4c33-9ef0-f289fc7b7927',
        '--icon', (Join-Path $projectRoot 'src/main/resources/images/quran.ico')
    )
    & $jpackage @arguments
    if ($LASTEXITCODE -ne 0) { throw "Installer build failed. Diagnostic files: $work" }
    $generated = Join-Path $distribution "QuranReader-$version.exe"
    $setup = Join-Path $distribution "QuranReader-$version-Setup.exe"
    Move-Item -LiteralPath $generated -Destination $setup -Force
    Get-FileHash -LiteralPath $setup -Algorithm SHA256 |
        ForEach-Object { "$($_.Hash.ToLowerInvariant())  $([IO.Path]::GetFileName($setup))" } |
        Set-Content -LiteralPath "$setup.sha256" -Encoding ASCII
    Write-Output "Setup: $setup"
    Write-Output "Installer diagnostics: $work"
} finally {
    $env:PATH = $previousPath
    $env:WIX_EXTENSIONS = $previousExtensions
}
