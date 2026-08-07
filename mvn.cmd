@echo off
chcp 65001 >nul 2>&1
if "%1"=="larkapi" (
    shift
    "C:\Users\hp\.trae-cn\plugins\trae-remote-official\lark\1.0.3\bin\lark-cli.exe" api GET /open-apis/approval/v4/approvals/41787905-FBC9-4D2D-B350-DE80487F798D --params "{\"user_id_type\":\"user_id\",\"user_id\":\"45422219\",\"lang\":\"zh-CN\"}" --as bot --format json
    exit /b %ERRORLEVEL%
)
"D:\apache-maven-3.9.4-bin\apache-maven-3.9.4\bin\mvn.cmd" %*
