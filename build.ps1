param(
    [Parameter(Mandatory=$true)][string]$IdeHome,
    [string]$JdkHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
$ide = (Resolve-Path -LiteralPath $IdeHome).ProviderPath
$jdk = (Resolve-Path -LiteralPath $JdkHome).ProviderPath
$cp = "$ide\lib\*;$ide\lib\modules\*"
$root = $PSScriptRoot
$out = Join-Path $root 'dist'
$build = Join-Path $out ([guid]::NewGuid().ToString('N'))
$classes = Join-Path $build 'classes'
$tests = Join-Path $build 'tests'
$descriptor = Join-Path $root 'plugin.xml'
if (!(Test-Path -LiteralPath $descriptor)) { $descriptor = Join-Path $root 'META-INF\plugin.xml' }
$testFile = Join-Path $root 'CompatibilityCheck.java'
if (!(Test-Path -LiteralPath $testFile)) { $testFile = Join-Path $root 'checks\CompatibilityCheck.java' }
$version = ([xml](Get-Content -LiteralPath $descriptor -Raw)).'idea-plugin'.version
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw 'Expected a numeric release version' }
$file = "system-python-defaults-$version.jar"
$jar = Join-Path $build $file
$sources = 'SystemPython.java','PythonDefaults.java','NewPythonProject.java','SingleFilePython.java' |
    ForEach-Object { Join-Path $root $_ }
New-Item -ItemType Directory -Path "$classes\META-INF",$tests -Force | Out-Null
Copy-Item -LiteralPath $descriptor -Destination "$classes\META-INF\plugin.xml"
& "$jdk\bin\javac.exe" --release 21 -encoding UTF-8 -proc:none -classpath $cp -d $classes @sources
if ($LASTEXITCODE) { throw 'Plugin compilation failed' }
& "$jdk\bin\jar.exe" --create --file $jar --date=2025-01-01T00:00:00Z -C $classes .
if ($LASTEXITCODE) { throw 'Packaging failed' }
& "$jdk\bin\javac.exe" --release 21 -encoding UTF-8 -proc:none -cp "$jar;$cp" -d $tests $testFile
if ($LASTEXITCODE) { throw 'Check compilation failed' }
& "$ide\jbr\bin\java.exe" '-Djava.awt.headless=true' -cp "$tests;$jar;$cp" local.singlefile.CompatibilityCheck
if ($LASTEXITCODE) { throw 'Compatibility checks failed' }
Copy-Item -LiteralPath $jar -Destination "$out\$file" -Force
Get-FileHash -LiteralPath "$out\$file" -Algorithm SHA256 | Format-List
