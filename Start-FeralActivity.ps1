param([switch]$BuildOnly, [switch]$Offline)
# Windows PowerShell 5.1. All environment changes are local to this process.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$jdkName = 'jdk-11.0.33+10'
$jdkUrl = 'https://github.com/adoptium/temurin11-binaries/releases/download/jdk-11.0.33%2B10/OpenJDK11U-jdk_x64_windows_hotspot_11.0.33_10.zip'
$jdkHash = 'cff2e75657c96a718974732b4a7b2c81a245a0b2ea44e6d8ea08cd0248d8fa9d'
$gradleUrl = 'https://services.gradle.org/distributions/gradle-8.10-bin.zip'
$gradleHash = '5b9c5eb3f9fc2c94abaea57d90bd78747ca117ddbbf96c859d3741181a12bf2a'
$cli = 'lib\gradle-gradle-cli-main-8.10.jar'

$stage = 'Initialize'
$logFile = $null
function Write-Stage([string]$Name) {
    $script:stage = $Name
    Write-Host $Name
    if ($logFile) { Add-Content -LiteralPath $logFile -Value ("{0:u}  {1}" -f (Get-Date), $Name) }
}

function Test-FeralTool([string]$Folder, [string[]]$Files) {
    foreach ($relative in $Files) {
        $path = Join-Path $Folder $relative
        if (!(Test-Path -LiteralPath $path -PathType Leaf) -or (Get-Item -LiteralPath $path).Length -eq 0) {
            return $false
        }
    }
    return $true
}

function Get-PrivateTool([string]$Name, [string]$Url, [string]$Digest, [string[]]$Files) {
    $target = Join-Path $cache $Name
    Write-Stage "Check cache for $Name"
    if (Test-FeralTool $target $Files) { return $target }
    if ($Offline) { throw "$Name is missing or incomplete. Run online once to repair this tool." }
    $temp = Join-Path $cache ([guid]::NewGuid().ToString('N').Substring(0, 12))
    $archive = Join-Path $temp 'download.zip'
    [void][IO.Directory]::CreateDirectory($temp)
    try {
        Write-Stage "Downloading $Name for this user. First launch may take several minutes."
        Invoke-WebRequest -UseBasicParsing -Uri $Url -OutFile $archive -TimeoutSec 1200
        Write-Stage "Verify SHA-256 for $Name"
        if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $Digest) {
            throw "Integrity check failed for $Name. The existing cache was left alone."
        }
        Write-Stage "Extract $Name"
        $source = Join-Path $temp $Name
        try {
            [IO.Compression.ZipFile]::ExtractToDirectory($archive, $temp)
        } catch {
            # Windows PowerShell uses .NET Framework. Windows tar can handle paths it cannot.
            $tar = Join-Path $env:SystemRoot 'System32\tar.exe'
            if (!(Test-Path -LiteralPath $tar -PathType Leaf)) { throw }
            Write-Stage "Retry extraction with Windows tar for $Name"
            $retry = Join-Path $temp 'x'
            [void][IO.Directory]::CreateDirectory($retry)
            & $tar -xf $archive -C $retry
            if ($LASTEXITCODE -ne 0) { throw "Windows could not extract $Name. Check free space and the stage log." }
            $source = Join-Path $retry $Name
        }
        if (!(Test-FeralTool $source $Files)) { throw "Incomplete $Name archive. The previous tools were preserved." }
        # Install only after verification. Preserve incomplete tools separately from player data.
        if (Test-FeralTool $target $Files) { return $target }
        if (Test-Path -LiteralPath $target) {
            $backup = "$target.incomplete-$([guid]::NewGuid().ToString('N').Substring(0, 8))"
            Write-Stage "Preserving incomplete $Name in $backup"
            [IO.Directory]::Move($target, $backup)
        }
        [IO.Directory]::Move($source, $target)
        return $target
    } finally {
        Remove-Item -LiteralPath $temp -Recurse -Force -ErrorAction SilentlyContinue
    }
}

try {
    Write-Host 'Feral Activity 1.2.2   |   RuneLite developer playtest' -ForegroundColor Yellow
    Set-Location -LiteralPath $PSScriptRoot
    foreach ($required in @('settings.gradle', 'build.gradle', 'src\test\java\com\feralenterprises\trashpanda\ActivityLauncher.java')) {
        if (Test-Path -LiteralPath $required -PathType Leaf) { continue }
        throw 'Extract the complete ZIP to a writable folder, then run PLAY-FERAL-ACTIVITY.cmd there.'
    }
    if (![Environment]::Is64BitOperatingSystem) { throw 'This launcher requires 64-bit Windows.' }
    $cache = Join-Path $env:LOCALAPPDATA 'FeralGear'
    [void][IO.Directory]::CreateDirectory($cache)
    $logFile = Join-Path $cache ("activity-{0:yyyyMMdd-HHmmss}-{1}.log" -f (Get-Date), $PID)
    Write-Host "Stage log: $logFile"
    Write-Stage "Feral Activity 1.2.2 | RuneLite 1.13.10 | $jdkName | Gradle 8.10 | Windows PowerShell $($PSVersionTable.PSVersion)"
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Add-Type -AssemblyName System.IO.Compression.FileSystem

    $jdk = Get-PrivateTool $jdkName $jdkUrl $jdkHash @('bin\javac.exe', 'bin\java.exe', 'bin\server\jvm.dll', 'lib\modules')
    $gradle = Get-PrivateTool 'gradle-8.10' $gradleUrl $gradleHash @($cli, 'lib\gradle-launcher-8.10.jar', 'lib\gradle-daemon-main-8.10.jar', 'lib\gradle-core-8.10.jar')
    $env:JAVA_HOME = $jdk
    $env:GRADLE_USER_HOME = Join-Path $cache 'gradle-user-home'
    $java = Join-Path $jdk 'bin\java.exe'
    $launcher = Join-Path $gradle $cli
    Write-Stage 'Check Java runtime and compiler'
    & $java '-version'
    if ($LASTEXITCODE -ne 0) { throw 'Cached java.exe failed. Preserve and rename the JDK directory before retrying.' }
    & (Join-Path $jdk 'bin\javac.exe') '-version'
    if ($LASTEXITCODE -ne 0) { throw 'Cached javac.exe failed. Preserve and rename the JDK directory before retrying.' }
    $params = @('-classpath', $launcher, 'org.gradle.launcher.GradleMain', '--console=plain', '--no-daemon', '--max-workers=3')
    if ($Offline) { $params += '--offline' }
    Write-Stage 'Check Gradle startup'
    & $java @params '--version'
    if ($LASTEXITCODE -ne 0) { throw 'Gradle startup failed. Preserve and rename the incomplete Gradle directory.' }
    if ($BuildOnly) {
        Write-Stage 'Clean build and automated tests'
        & $java @params 'clean' 'build'
        if ($LASTEXITCODE -ne 0) { throw "Build failed. Check the console and build\reports\tests\test\index.html" }
        Write-Stage 'Build complete'
        exit 0
    }
    Write-Stage 'Build Feral Activity and start RuneLite. Leave this window open.'
    & $java @params ':preflight' ':run'
    if ($LASTEXITCODE -ne 0) { throw 'RuneLite startup or client session failed. Check the RuneLite logs.' }
    Write-Stage 'RuneLite closed'
    exit 0
} catch {
    $message = "Failed during [$stage] $($_.Exception.Message)"
    Write-Host $message -ForegroundColor Red
    if ($logFile) {
        Write-Host "Stage log: $logFile"
        Add-Content -LiteralPath $logFile -Value $message -ErrorAction SilentlyContinue
    }
    exit 1
}
