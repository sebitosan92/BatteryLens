<#
.SYNOPSIS
  Buduje podpisane wydanie BatteryLens i publikuje je w GitHub Releases.
.DESCRIPTION
  Wymaga: ~/.batterylens/keystore.properties (klucz wydań), zalogowanego `gh`, czystego drzewa git.
  Wersja pochodzi z versionName w app/build.gradle.kts. Przed wydaniem podnieś versionCode i versionName.
.EXAMPLE
  .\scripts\release.ps1 -Notes "Nowy pulpit, poprawki baterii"
#>
param([Parameter(Mandatory)][string]$Notes)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)

# Komendy natywne (git, gh) piszą postęp na stderr; w PowerShell 5.1 nie może to przerywać skryptu.
function Invoke-Native([scriptblock]$Command) {
    $ErrorActionPreference = 'Continue'
    & $Command 2>&1 | ForEach-Object { "$_" } | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "Polecenie nie powiodło się: $Command" }
}

if (-not (Test-Path "$HOME/.batterylens/keystore.properties")) { throw "Brak ~/.batterylens/keystore.properties (klucz wydań)." }
if (git status --porcelain) { throw "Drzewo git nie jest czyste. Zatwierdź zmiany przed wydaniem." }
$version = (Select-String -Path app/build.gradle.kts -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
$tag = "v$version"
$tagExists = [bool](git tag --list $tag)
$ErrorActionPreference = 'Continue'
gh release view $tag *> $null; $releaseExists = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = 'Stop'
if ($releaseExists) { throw "Wydanie $tag już istnieje. Podnieś versionName i versionCode." }
if ($tagExists) { Write-Host "Tag $tag istnieje bez wydania: wznawiam publikację."; Invoke-Native { git checkout -q $tag } }
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }

Invoke-Native { .\gradlew.bat -q :app:testDebugUnitTest :app:assembleRelease }

$apk = "app/build/outputs/apk/release/BatteryLens-$version.apk"
Copy-Item app/build/outputs/apk/release/app-release.apk $apk -Force
if ($tagExists) { Invoke-Native { git checkout -q - } } else {
    Invoke-Native { git tag -a $tag -m "BatteryLens $version" }
    Invoke-Native { git push origin $tag }
}
Invoke-Native { gh release create $tag $apk --title "BatteryLens $version" --notes $Notes }
Write-Host "Opublikowano $tag. Aplikacja zaproponuje aktualizację przy następnym sprawdzeniu."
