$ErrorActionPreference = "Stop"

# If Maven is installed, prefer standard mvn spring-boot:run
if (Get-Command mvn -ErrorAction SilentlyContinue) {
    Write-Host "Maven detected. Starting QuizArena via 'mvn spring-boot:run'..." -ForegroundColor Cyan
    & mvn spring-boot:run
    exit $LASTEXITCODE
}

Write-Host "Maven not found on PATH. Compiling and launching QuizArena using local .m2 repository..." -ForegroundColor Yellow

$m2 = Join-Path $env:USERPROFILE ".m2\repository"
if (-not (Test-Path $m2)) {
    throw "Local Maven repository not found at $m2. Please install Maven or run from an IDE."
}

$visited = New-Object 'System.Collections.Generic.HashSet[string]'
$jars = New-Object 'System.Collections.Generic.List[string]'
$managed = @{}
$props = @{}

function Resolve-Prop($val, $localProps) {
    if (-not $val) { return $val }
    for ($i = 0; $i -lt 5; $i++) {
        $val = [regex]::Replace($val, '\$\{([^}]+)\}', {
            param($m)
            $k = $m.Groups[1].Value
            if ($localProps -and $localProps.ContainsKey($k)) { return $localProps[$k] }
            if ($props.ContainsKey($k)) { return $props[$k] }
            return $m.Value
        })
    }
    return $val
}

function Load-PomPropsAndManaged($pomPath) {
    if (-not (Test-Path $pomPath)) { return }
    [xml]$xml = Get-Content $pomPath -Raw
    $proj = $xml.project
    if ($proj.parent) {
        $pg = $proj.parent.groupId; $pa = $proj.parent.artifactId; $pv = $proj.parent.version
        Load-PomPropsAndManaged "$m2\$($pg -replace '\.','\')\$pa\$pv\$pa-$pv.pom"
    }
    if ($proj.properties) {
        foreach ($node in $proj.properties.ChildNodes) {
            if ($node.NodeType -eq 'Element') { $props[$node.Name] = Resolve-Prop $node.InnerText $props }
        }
    }
    if ($proj.dependencyManagement -and $proj.dependencyManagement.dependencies) {
        foreach ($dep in $proj.dependencyManagement.dependencies.dependency) {
            $g = Resolve-Prop $dep.groupId $props
            $a = Resolve-Prop $dep.artifactId $props
            $v = Resolve-Prop $dep.version $props
            if ($dep.scope -eq 'import' -and $dep.type -eq 'pom') {
                Load-PomPropsAndManaged "$m2\$($g -replace '\.','\')\$a\$v\$a-$v.pom"
            } elseif (-not $managed.ContainsKey("${g}:${a}") -and $v -notmatch '\$\{') {
                $managed["${g}:${a}"] = $v
            }
        }
    }
}

Load-PomPropsAndManaged "$m2\org\springframework\boot\spring-boot-starter-parent\3.3.4\spring-boot-starter-parent-3.3.4.pom"
$props["project.version"] = "3.3.4"

function Walk-Artifact($g, $a, $v) {
    $key = "${g}:${a}"
    if ($visited.Contains($key)) { return }
    if (-not $v -and $managed.ContainsKey($key)) { $v = $managed[$key] }
    if (-not $v) { return }
    $visited.Add($key) | Out-Null

    $baseDir = "$m2\$($g -replace '\.','\')\$a\$v"
    $jarPath = "$baseDir\$a-$v.jar"
    if (Test-Path $jarPath) { $jars.Add($jarPath) | Out-Null }

    $pomPath = "$baseDir\$a-$v.pom"
    if (-not (Test-Path $pomPath)) { return }
    [xml]$xml = Get-Content $pomPath -Raw
    $proj = $xml.project
    $localProps = @{}
    function Load-LocalParent($pProj, $lp) {
        if ($pProj.parent) {
            $pp = "$m2\$($pProj.parent.groupId -replace '\.','\')\$($pProj.parent.artifactId)\$($pProj.parent.version)\$($pProj.parent.artifactId)-$($pProj.parent.version).pom"
            if (Test-Path $pp) {
                [xml]$px = Get-Content $pp -Raw
                Load-LocalParent $px.project $lp
                if ($px.project.properties) {
                    foreach ($node in $px.project.properties.ChildNodes) {
                        if ($node.NodeType -eq 'Element') { $lp[$node.Name] = Resolve-Prop $node.InnerText $lp }
                    }
                }
            }
        }
    }
    Load-LocalParent $proj $localProps
    if ($proj.version) { $localProps["project.version"] = Resolve-Prop $proj.version $localProps }
    elseif ($proj.parent -and $proj.parent.version) { $localProps["project.version"] = $proj.parent.version }
    $localProps["project.groupId"] = if ($proj.groupId) { $proj.groupId } elseif ($proj.parent) { $proj.parent.groupId } else { $g }

    if ($proj.properties) {
        foreach ($node in $proj.properties.ChildNodes) {
            if ($node.NodeType -eq 'Element') { $localProps[$node.Name] = Resolve-Prop $node.InnerText $localProps }
        }
    }
    if ($proj.dependencies -and $proj.dependencies.dependency) {
        foreach ($dep in $proj.dependencies.dependency) {
            if ($dep.optional -eq 'true' -or $dep.scope -in @('test','provided','system')) { continue }
            $dg = Resolve-Prop $dep.groupId $localProps
            $da = Resolve-Prop $dep.artifactId $localProps
            $dv = Resolve-Prop $dep.version $localProps
            if ($managed.ContainsKey("${dg}:${da}")) { $dv = $managed["${dg}:${da}"] }
            Walk-Artifact $dg $da $dv
        }
    }
}

@(
    @("org.springframework.boot", "spring-boot-starter-web", "3.3.4"),
    @("org.springframework.boot", "spring-boot-starter-data-jpa", "3.3.4"),
    @("org.springframework.boot", "spring-boot-starter-jdbc", "3.3.4"),
    @("com.mysql", "mysql-connector-j", $null)
) | ForEach-Object { Walk-Artifact $_[0] $_[1] $_[2] }

$cp = ($jars | Select-Object -Unique) -join ";"
$outMain = "target\classes"
New-Item -ItemType Directory -Force -Path $outMain | Out-Null
Copy-Item -Path "src\main\resources\*" -Destination $outMain -Recurse -Force

$mainFiles = Get-ChildItem -Path "src\main\java" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
& javac -encoding UTF-8 -parameters -cp $cp -d $outMain $mainFiles
if ($LASTEXITCODE -ne 0) { throw "Compilation failed." }

Write-Host "Starting QuizArena ..." -ForegroundColor Green
& java -cp "$outMain;$cp" com.quizarena.quizbattle.QuizArenaApplication @args
