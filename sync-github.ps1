# Sync all local changes to GitHub.
# Usage:  .\sync-github.ps1 "your commit message"
param([string]$Message = "Update Snowy Weather 2")

Set-Location $PSScriptRoot
$env:GIT_TERMINAL_PROMPT = "0"

git add -A
if (-not (git status --porcelain)) {
    Write-Host "Nothing to commit - local and GitHub are in sync."
    exit 0
}

git commit -m $Message
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

git push
if ($LASTEXITCODE -eq 0) { Write-Host "Pushed to GitHub successfully." }
exit $LASTEXITCODE
