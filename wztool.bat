@echo off
rem Locate the built tool relative to this script, but run in the user's CWD
rem (so a bare name like "Character" resolves against .\wz\).
set "HERE=%~dp0"
if exist "%HERE%target\wztool.jar" (
  java -jar "%HERE%target\wztool.jar" %*
) else if exist "%HERE%out" (
  java -cp "%HERE%out" net.swordie.ms.cli.WzTool %*
) else (
  echo wztool: not built yet - run "mvn package" ^(or see README.md^) 1>&2
  exit /b 1
)
