[CmdletBinding()]
param(
    [ValidateSet('all', 'test', 'lint', 'assembleDebug', 'deviceTests', 'clean')]
    [string]$Task = 'all'
)

$ErrorActionPreference = 'Stop'

$javaCommand = Get-Command java -ErrorAction Stop
$javaExecutable = (Get-Item -LiteralPath $javaCommand.Source).FullName
$javaHomeCandidate = Split-Path -Parent (Split-Path -Parent $javaExecutable)
$env:JAVA_HOME = $javaHomeCandidate

if (-not $env:ANDROID_HOME -and (Test-Path -LiteralPath 'C:\Android\Sdk')) {
    $env:ANDROID_HOME = 'C:\Android\Sdk'
}

[string[]]$gradleTasks = switch ($Task) {
    'all' { @(':app:testDebugUnitTest', ':app:lintDebug', ':app:assembleDebug') }
    'test' { @(':app:testDebugUnitTest') }
    'lint' { @(':app:lintDebug') }
    'deviceTests' { @(':app:assembleDebug', ':app:assembleDebugAndroidTest') }
    default { @(":app:$Task") }
}

$workingRoot = $PSScriptRoot
$mappedDrive = $null

try {
    # AGP's Windows test worker still loses classpath entries when the project path is non-ASCII.
    if ($PSScriptRoot -match '[^\x00-\x7F]') {
        foreach ($candidate in @('R:', 'Q:', 'P:', 'O:')) {
            if (-not (Test-Path -LiteralPath "$candidate\")) {
                & subst.exe $candidate $PSScriptRoot
                if ($LASTEXITCODE -eq 0) {
                    $mappedDrive = $candidate
                    $workingRoot = "$candidate\"
                    break
                }
            }
        }
        if (-not $mappedDrive) { throw '无法为非 ASCII 项目路径创建临时盘符。' }
    }

    Push-Location $workingRoot
    try {
        & '.\gradlew.bat' @gradleTasks '--no-daemon'
        $gradleExitCode = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    if ($gradleExitCode -ne 0) { throw "Gradle failed with exit code $gradleExitCode" }

    if ($Task -in @('all', 'assembleDebug')) {
        $sourceApk = Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk'
        $distDir = Join-Path $PSScriptRoot 'dist'
        New-Item -ItemType Directory -Path $distDir -Force | Out-Null
        $version = (Get-Content -Raw (Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\output-metadata.json') | ConvertFrom-Json).elements[0].versionName
        $targetApk = Join-Path $distDir "AssistantFreedom-v$version-debug.apk"
        Copy-Item -LiteralPath $sourceApk -Destination $targetApk -Force
        Get-FileHash -Algorithm SHA256 -LiteralPath $targetApk |
            Select-Object Algorithm, Hash, Path
    }
} finally {
    if ($mappedDrive) { & subst.exe $mappedDrive /D }
}
