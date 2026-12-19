$ErrorActionPreference = 'Stop'
$root = 'D:\gitee\HarnessAgent'
$modules = @('harness-server', 'harness-kernel', 'harness-plugins', 'harness-spi')
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

$files = @()
foreach ($module in $modules) {
    $dir = Join-Path $root (Join-Path $module 'src/main/java')
    if (Test-Path $dir) {
        $files += Get-ChildItem -Path $dir -Recurse -Filter *.java
    }
}

$inventory = @()
foreach ($file in $files) {
    $text = [System.IO.File]::ReadAllText($file.FullName)
    $pkgMatch = [regex]::Match($text, '(?m)^package\s+([\w.]+);')
    $pkg = $pkgMatch.Groups[1].Value
    $names = [regex]::Matches($text, '(?m)^(?:public\s+|abstract\s+|final\s+|static\s+|sealed\s+)*(?:class|interface|enum|record)\s+(\w+)') |
        ForEach-Object { $_.Groups[1].Value } | Select-Object -Unique
    foreach ($name in $names) {
        $inventory += [pscustomobject]@{
            File = $file.FullName
            OldPackage = $pkg
            Name = $name
            OldFqn = "$pkg.$name"
        }
    }
}

$duplicates = $inventory | Group-Object Name | Where-Object { $_.Count -gt 1 } | Select-Object -ExpandProperty Name
if ($duplicates) {
    Write-Host ("DUPLICATE SIMPLE NAMES: " + ($duplicates -join ', '))
}

$explicit = @{
    'JpaFileChangeStore' = 'repository'
    'JpaTrajectoryStore' = 'repository'
    'PostgresManualSkillRepository' = 'repository'
    'SingleSkillDirectoryRepository' = 'repository'
    'MilvusKnowledgeStore' = 'repository'
    'DocumentStatus' = 'entity'
    'SkillRepositoryType' = 'entity'
    'KnowledgeIndexWorker' = 'service'
    'TaskExecutionGuard' = 'service'
    'PostgresTaskExecutionGuard' = 'service'
    'McpConnectionTester' = 'service'
    'KnowledgeRetriever' = 'service'
}

function Get-NewPackage($item, $text) {
    $name = $item.Name
    if ($explicit.ContainsKey($name)) { return $explicit[$name] }
    if ($name -like '*Entity') { return 'entity' }
    if ($name -like '*Controller') { return 'controller' }
    if ($name -like '*Service') { return 'service' }
    if ($name -like '*Repository' -or $name -like '*Repo') {
        if ($text -match 'extends\s+JpaRepository') { return 'repository' }
        return $null
    }
    return $null
}

$moves = @{}
foreach ($item in $inventory) {
    $text = [System.IO.File]::ReadAllText($item.File)
    $newPkg = Get-NewPackage $item $text
    if ($newPkg -and $newPkg -ne $item.OldPackage) {
        $moves[$item.File] = [pscustomobject]@{
            OldPackage = $item.OldPackage
            NewPackage = $newPkg
            Name = $item.Name
            OldFqn = $item.OldFqn
            NewFqn = "com.harness.agent.$newPkg.$($item.Name)"
        }
    }
}

Write-Host ("MOVES: " + $moves.Count)

# 1. rewrite fully-qualified references everywhere
foreach ($file in $files) {
    $text = [System.IO.File]::ReadAllText($file.FullName)
    $original = $text
    foreach ($move in $moves.Values) {
        $text = $text.Replace($move.OldFqn, $move.NewFqn)
    }
    if ($text -ne $original) {
        [System.IO.File]::WriteAllText($file.FullName, $text, $utf8NoBom)
    }
}

# 2. move files and fix package lines
foreach ($entry in $moves.GetEnumerator()) {
    $file = $entry.Key
    $move = $entry.Value
    $targetDir = Join-Path $root ("harness-server/src/main/java/com/harness/agent/" + $move.NewPackage.Replace('.', '/'))
    if ($file -notlike '*harness-server*') {
        $modulePart = ($file -split 'src')[0]
        $targetDir = Join-Path $modulePart ("src/main/java/com/harness/agent/" + $move.NewPackage.Replace('.', '/'))
    }
    if (-not (Test-Path $targetDir)) {
        New-Item -ItemType Directory -Force -Path $targetDir | Out-Null
    }
    $target = Join-Path $targetDir (Split-Path $file -Leaf)
    Move-Item -LiteralPath $file -Destination $target -Force
    $text = [System.IO.File]::ReadAllText($target)
    $text = [regex]::Replace($text, '(?m)^package\s+[\w.]+;', ("package com.harness.agent." + $move.NewPackage + ";"), 1)
    [System.IO.File]::WriteAllText($target, $text, $utf8NoBom)
}

# 3. add imports for former same-package references
$newFiles = @()
foreach ($module in $modules) {
    $dir = Join-Path $root (Join-Path $module 'src/main/java')
    if (Test-Path $dir) { $newFiles += Get-ChildItem -Path $dir -Recurse -Filter *.java }
}

$classPackages = @{}
foreach ($item in $inventory) {
    $newPkg = $item.OldPackage
    foreach ($move in $moves.Values) {
        if ($move.OldFqn -eq $item.OldFqn) { $newPkg = "com.harness.agent." + $move.NewPackage }
    }
    $classPackages[$item.Name] = [pscustomobject]@{ Old = $item.OldPackage; New = $newPkg }
}

foreach ($file in $newFiles) {
    $text = [System.IO.File]::ReadAllText($file.FullName)
    $pkgMatch = [regex]::Match($text, '(?m)^package\s+([\w.]+);')
    $fileNewPkg = $pkgMatch.Groups[1].Value
    $fileOldPkg = $fileNewPkg
    foreach ($move in $moves.Values) {
        if ($file.Name -eq ($move.Name + '.java')) { $fileOldPkg = $move.OldPackage }
    }
    $needed = @()
    foreach ($name in $classPackages.Keys) {
        $info = $classPackages[$name]
        if ($info.New -eq $fileNewPkg) { continue }
        if ($info.Old -ne $fileOldPkg) { continue }
        if ($file.Name -eq ($name + '.java')) { continue }
        if (-not [regex]::IsMatch($text, ("\b" + [regex]::Escape($name) + "\b"))) { continue }
        if ($text -match ("(?m)^import\s+" + [regex]::Escape($info.New) + "\." + [regex]::Escape($name) + ";")) { continue }
        $needed += ($info.New + '.' + $name)
    }
    if ($needed.Count -eq 0) { continue }
    $lines = $text -split "`r?`n"
    $insertAt = -1
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match '^import\s+') { $insertAt = $i }
    }
    if ($insertAt -lt 0) {
        for ($i = 0; $i -lt $lines.Count; $i++) {
            if ($lines[$i] -match '^package\s+') { $insertAt = $i; break }
        }
    }
    $importLines = $needed | Sort-Object | ForEach-Object { "import $_;" }
    $before = $lines[0..$insertAt]
    $after = $lines[($insertAt + 1)..($lines.Count - 1)]
    $newLines = $before + $importLines + $after
    [System.IO.File]::WriteAllText($file.FullName, (($newLines -join "`n") + "`n"), $utf8NoBom)
}

Write-Host 'REFACTOR DONE'
