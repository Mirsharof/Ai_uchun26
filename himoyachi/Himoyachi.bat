@echo off
rem Himoyachi: PowerShell skriptni ishga tushiradi (administrator ruxsati so'raladi)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Himoyachi.ps1" %*
