# Run from a clean clone of this repository. Does not execute upstream code or push.
$ErrorActionPreference = 'Stop'
function GitRun {
    & git @args
    if ($LASTEXITCODE -ne 0) { throw "Git failed: $args" }
}
$root = (GitRun rev-parse --show-toplevel).Trim()
Set-Location $root
if ((GitRun status --porcelain)) { throw 'Working tree must be clean' }
$lock = Get-Content security/upstream.lock.json -Raw | ConvertFrom-Json
if ($lock.repository -ne 'https://github.com/yuliskov/SmartTube.git' -or $lock.commit -notmatch '^[a-f0-9]{40}$') { throw 'Unexpected upstream lock' }
GitRun -c fetch.recurseSubmodules=false fetch --no-tags $lock.repository $lock.commit
$actual = (GitRun rev-parse FETCH_HEAD).Trim()
if ($actual -ne $lock.commit) { throw 'Commit mismatch' }
$tree = (GitRun rev-parse "$actual^{tree}").Trim()
if ($tree -ne $lock.tree) { throw 'Tree mismatch' }
foreach ($entry in $lock.submodules.PSObject.Properties) {
    $line = GitRun ls-tree $actual -- $entry.Name
    if ($line -notmatch "^160000 commit $($entry.Value)`t") { throw "Submodule mismatch: $($entry.Name)" }
}
GitRun branch upstream $actual
Write-Host 'Local upstream branch created. Review source and licenses before publishing or merging.'
Write-Host 'To publish explicitly: git push origin upstream'
