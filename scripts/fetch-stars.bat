@echo off
setlocal EnableDelayedExpansion
REM Get the picture of the stars from NASA and make fetched\stars.bin of it. Once on each computer.
REM Edit LWJGL_DIR if your jars live elsewhere (must match .vscode/settings.json).

set "ROOT=%~dp0.."
set "OUT=%ROOT%\out\production\Graphicsv3"
set "LWJGL_DIR=C:\winbin\lwjgl-opengl-new"
set "NATIVES=%ROOT%\natives"

set "CP=%OUT%"
for %%f in ("%LWJGL_DIR%\*.jar") do set "CP=!CP!;%%f"
for %%f in ("%ROOT%\lib\*.jar") do set "CP=!CP!;%%f"

if not exist "%OUT%\Ross\Instance\FetchStars.class" (
  echo ERROR: No compiled classes in "%OUT%".
  echo Build in VS Code ^(Java: Force Java Compilation^) or IntelliJ first.
  exit /b 1
)

cd /d "%ROOT%"
java -Djava.library.path="%NATIVES%" -cp "%CP%" Ross.Instance.FetchStars %*
