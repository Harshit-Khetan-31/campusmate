# One-command check for Windows PowerShell. Skips parts that don't exist yet.
$ErrorActionPreference = 'Continue'
Set-Location (Join-Path $PSScriptRoot '..')
$ok = $true
if (Test-Path backend/pom.xml) { Write-Host '== backend tests'; Push-Location backend; & .\mvnw.cmd -q test; if ($LASTEXITCODE -ne 0) { $ok = $false }; Pop-Location }
else { Write-Host '== backend: not created yet (skipped)' }
if (Test-Path frontend/package.json) { Write-Host '== frontend build'; Push-Location frontend; npm run -s build; if ($LASTEXITCODE -ne 0) { $ok = $false }; Pop-Location }
else { Write-Host '== frontend: not created yet (skipped)' }
Write-Host '== secret scan'
$tracked = git ls-files | Select-String -Pattern '(^|/)\.env$|^secrets/\.env$'
if ($tracked) { Write-Host 'secrets file is tracked!'; $ok = $false }
if ($ok) { Write-Host 'CHECK PASSED' } else { Write-Host 'CHECK FAILED'; exit 1 }
