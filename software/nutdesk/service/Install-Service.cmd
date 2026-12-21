@echo off
PowerShell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\Control-NutService.ps1" -Root "%~dp0." -Action Install
