$ErrorActionPreference = 'Continue'
$proj = "C:\Users\small\Doubao\chats\2026-11-27\new-chat-1\stockmarket-mod-neoforge"
$bt   = "C:\Users\small\AppData\Local\Doubao\User Data\Default\.doubao\agent_mode\workspace\.sessions\38456936220031490\agents\m_0cwGVyQ4yDF\build-tools"
$gh   = "$bt\gradle-home"
$jdk  = "$bt\jdk\jdk-21.0.13.1+2"

$mcJar = "$gh\caches\neoformruntime\intermediate_results\rename_8a18915de0939e623d5c2083f46a2cab2051c504_output.jar"
$nfJar = "$proj\local-maven\net\neoforged\neoforge\21.1.268\neoforge-21.1.268-universal.jar"

foreach ($f in @($mcJar, $nfJar)) {
    if (-not (Test-Path -LiteralPath $f)) { Write-Output "MISSING: $f"; exit 1 }
}

$cp = New-Object System.Collections.Generic.List[string]
$cp.Add($mcJar)
$cp.Add($nfJar)
Get-ChildItem "$gh\caches\modules-2\files-2.1" -Recurse -File -Filter *.jar -EA SilentlyContinue |
    Where-Object { $_.Name -notmatch 'sources|javadoc|natives' } |
    ForEach-Object { $cp.Add($_.FullName) }

# javac argfile 中反斜杠会被当转义符，统一用正斜杠（Java 在 Windows 上完全支持）
$cpStr = (($cp | ForEach-Object { $_.Replace('\', '/') }) -join ';')

$out = "$proj\build\classes\java\main"
New-Item -ItemType Directory -Force -Path $out | Out-Null
$outF = $out.Replace('\', '/')

$srcs = Get-ChildItem "$proj\src\main\java" -Recurse -Filter *.java | Select-Object -Expand FullName

$argfile = "$proj\javac.args"
$lines = New-Object System.Collections.Generic.List[string]
$lines.Add("-cp `"$cpStr`"")
$lines.Add("-d `"$outF`"")
$lines.Add("-encoding UTF-8")
$lines.Add("-source 21")
$lines.Add("-target 21")
$lines.Add("-nowarn")
$lines.Add("-Xlint:none")
$srcs | ForEach-Object { $lines.Add('"' + $_.Replace('\', '/') + '"') }
[System.IO.File]::WriteAllLines($argfile, $lines, (New-Object System.Text.UTF8Encoding($false)))

Write-Output "classpath entries: $($cp.Count)"
Write-Output "sources: $($srcs.Count)"
& "$jdk\bin\javac.exe" "@$argfile" 2>&1 | Tee-Object -FilePath "$proj\javac-log.txt"
Write-Output "JAVAC_EXIT=$LASTEXITCODE"
