[CmdletBinding()]
param([switch]$SkipBuild, [switch]$Installer)
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$buildRoot = Join-Path $projectRoot 'target'
if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source -Parent) -Parent
}
$jpackage = Join-Path $env:JAVA_HOME 'bin/jpackage.exe'
if (-not (Test-Path -LiteralPath $jpackage)) { throw 'Set JAVA_HOME to a Windows JDK 25 installation.' }
[xml]$pom = Get-Content -LiteralPath (Join-Path $projectRoot 'pom.xml')
$version = [string]$pom.project.version
$jarName = "quranreader-$version.jar"
$staging = Join-Path $buildRoot 'package-input'
$distribution = Join-Path $buildRoot 'distribution'
$image = Join-Path $distribution 'QuranReader'
function Clear-BuildDirectory([string]$path) {
    $resolved = [IO.Path]::GetFullPath($path)
    $prefix = [IO.Path]::GetFullPath($buildRoot) + [IO.Path]::DirectorySeparatorChar
    if (-not $resolved.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to remove a directory outside target: $resolved"
    }
    if (Test-Path -LiteralPath $resolved) { Remove-Item -LiteralPath $resolved -Recurse -Force }
}
Push-Location $projectRoot
try {
    if (-not $SkipBuild) {
        & .\mvnw.cmd -B -ntp verify
        if ($LASTEXITCODE -ne 0) { throw 'Build or tests failed.' }
    }
    if (-not (Test-Path -LiteralPath (Join-Path $buildRoot $jarName))) { throw 'Build the application first.' }
    Clear-BuildDirectory $staging
    Clear-BuildDirectory $image
    New-Item -ItemType Directory -Force -Path $staging, $distribution | Out-Null
    Copy-Item -LiteralPath (Join-Path $buildRoot $jarName) -Destination $staging
    Copy-Item -LiteralPath (Join-Path $buildRoot 'lib') -Destination $staging -Recurse
    # Keep JavaFX on the module path; its native media/graphics runtime is modular.
    $fxModules = Join-Path $staging 'lib/fx'
    New-Item -ItemType Directory -Force -Path $fxModules | Out-Null
    Get-ChildItem -LiteralPath (Join-Path $staging 'lib') -Filter 'javafx-*-win.jar' |
        ForEach-Object { Move-Item -LiteralPath $_.FullName -Destination $fxModules }
    Copy-Item -LiteralPath (Join-Path $projectRoot 'THIRD_PARTY_NOTICES.md') -Destination $staging
    $packageArgs = @(
        '--type', 'app-image', '--name', 'QuranReader', '--app-version', $version,
        '--input', $staging, '--dest', $distribution,
        '--main-jar', $jarName, '--main-class', 'org.quranreader.Launcher',
        '--vendor', 'QuranReader', '--description', 'Offline Quran reading and recitation',
        '--add-modules', 'java.se,jdk.unsupported,jdk.crypto.ec',
        '--java-options', '--enable-native-access=ALL-UNNAMED,javafx.graphics,javafx.media',
        '--java-options', '--module-path=$APPDIR/lib/fx',
        '--java-options', '--add-modules=javafx.controls,javafx.media',
        '--jlink-options', '--strip-native-commands --strip-debug --no-man-pages --no-header-files --compress=zip-6'
    )
    $icon = Join-Path $projectRoot 'src/main/resources/images/quran.ico'
    if (Test-Path -LiteralPath $icon) { $packageArgs += @('--icon', $icon) }
    & $jpackage @packageArgs
    if ($LASTEXITCODE -ne 0) { throw 'Windows application packaging failed.' }
    $archive = Join-Path $distribution "QuranReader-$version-windows-x64.zip"
    Compress-Archive -LiteralPath $image -DestinationPath $archive -Force
    Get-FileHash -LiteralPath $archive -Algorithm SHA256 |
        ForEach-Object { "$($_.Hash.ToLowerInvariant())  $([IO.Path]::GetFileName($archive))" } |
        Set-Content -LiteralPath "$archive.sha256" -Encoding ASCII
    if ($Installer) {
        & $jpackage --type exe --name QuranReader --app-version $version --app-image $image --dest $distribution --win-per-user-install --win-menu --win-shortcut --win-dir-chooser --win-upgrade-uuid '9ee505a0-f51c-4c33-9ef0-f289fc7b7927'
        if ($LASTEXITCODE -ne 0) { throw 'Installer packaging failed. Install a WiX version supported by your JDK; the portable ZIP is already available.' }
    }
    Write-Output "Application: $(Join-Path $image 'QuranReader.exe')"
    Write-Output "Portable ZIP: $archive"
} finally { Pop-Location }
