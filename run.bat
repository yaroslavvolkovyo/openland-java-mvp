@echo off
rem Сборка и запуск без Maven: нужен только JDK 17+.
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -d out src\main\java\openland\*.java || exit /b 1
if exist src\main\resources (
  xcopy /e /i /y src\main\resources\* out\ >nul
  if errorlevel 1 exit /b 1
)
java -cp out openland.Main
