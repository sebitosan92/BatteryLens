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

if (-not (Test-Path "$HOME/.batterylens/keystore.properties")) { throw "Brak ~/.batterylens/keystore.properties (klucz wydań)." }
if (git status --porcelain) { throw "Drzewo git nie jest czyste. Zatwierdź zmiany przed wydaniem." }
$version = (Select-String -Path app/build.gradle.kts -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
$tag = "v$version"
if (git tag --list $tag) { throw "Tag $tag już istnieje. Podnieś versionName i versionCode." }
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }

.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
if ($LASTEXITCODE -ne 0) { throw "Build lub testy nie przeszły." }

$apk = "app/build/outputs/apk/release/BatteryLens-$version.apk"
Copy-Item app/build/outputs/apk/release/app-release.apk $apk -Force
git tag -a $tag -m "BatteryLens $version"
git push origin $tag
gh release create $tag $apk --title "BatteryLens $version" --notes $Notes
Write-Host "Opublikowano $tag. Aplikacja zaproponuje aktualizację przy następnym sprawdzeniu."
