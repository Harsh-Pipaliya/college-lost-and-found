param([switch]$Test)
$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$driverName = 'h2-2.5.252.jar'
$driver = Join-Path $projectRoot "lib/$driverName"
if (!(Test-Path -LiteralPath $driver)) { throw "Missing bundled dependency: $driver" }

# Windows Java shims put javac on PATH without exposing jar. Resolve the actual JDK.
if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/javac.exe'))) {
    $javaRoot = $env:JAVA_HOME
} else {
    $javaSettings = & cmd.exe /d /c 'java -XshowSettings:properties -version 2>&1' | Out-String
    $javaRoot = [regex]::Match($javaSettings, '(?m)^\s*java\.home = (.+?)\s*$').Groups[1].Value
    if (!$javaRoot) { throw 'Install a JDK version 17 or later and set JAVA_HOME to its folder.' }
}
$javac = Join-Path $javaRoot 'bin/javac.exe'
$java = Join-Path $javaRoot 'bin/java.exe'
$jar = Join-Path $javaRoot 'bin/jar.exe'
if (!(Test-Path -LiteralPath $javac)) { throw 'Building requires a JDK version 17 or later. Set JAVA_HOME to its folder.' }

$tempParent = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$stageName = 'campus-return-build-' + [Guid]::NewGuid().ToString('N')
$stage = Join-Path $tempParent $stageName
$classes = Join-Path $stage 'classes'
[void](New-Item -ItemType Directory -Path $classes -Force)
try {
    $sources = @(Get-ChildItem -LiteralPath (Join-Path $projectRoot 'src/main/java') -Recurse -Filter '*.java' -File |
        ForEach-Object FullName)
    & $javac --release 17 -encoding UTF-8 -d $classes @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
    $resources = Join-Path $projectRoot 'src/main/resources'
    $manifest = Join-Path $stage 'MANIFEST.MF'
    [IO.File]::WriteAllText($manifest, "Manifest-Version: 1.0`r`nMain-Class: campus.lostfound.Main`r`nClass-Path: lib/$driverName`r`n`r`n")
    $output = Join-Path $stage 'CampusReturn.jar'
    & $jar --create --file $output --manifest $manifest -C $classes . -C $resources .
    if ($LASTEXITCODE -ne 0) { throw 'JAR packaging failed.' }
    if ($Test) {
        $testSources = @(Get-ChildItem -LiteralPath (Join-Path $projectRoot 'src/test/java') -Recurse -Filter '*.java' -File |
            ForEach-Object FullName)
        & $javac --release 17 -encoding UTF-8 -cp $classes -d $classes @testSources
        if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed.' }
        & $java -ea -cp "$classes;$driver" campus.lostfound.WorkflowTest
        if ($LASTEXITCODE -ne 0) { throw 'Workflow regression tests failed.' }
    }
    Copy-Item -LiteralPath $output -Destination (Join-Path $projectRoot 'CampusReturn.jar') -Force
    Write-Host 'Built CampusReturn.jar'
} finally {
    $resolvedStage = (Resolve-Path -LiteralPath $stage).Path
    if ($resolvedStage -eq [IO.Path]::GetFullPath((Join-Path $tempParent $stageName)) -and
        $stageName -match '^campus-return-build-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $resolvedStage -Recurse -Force
    }
}
