@echo off
setlocal
if not defined JAVA_HOME (
    if exist "C:\Program Files\Java\jdk-26.0.2.1" (
        set "JAVA_HOME=C:\Program Files\Java\jdk-26.0.2.1"
    )
)
if defined JAVA_HOME (
    set "PATH=%JAVA_HOME%\bin;%PATH%"
)

set "MVN_BIN="
for /f "delims=" %%i in ('where mvn.cmd 2^>nul') do (
    if /i not "%%~fi"=="%~f0" (
        if not defined MVN_BIN set "MVN_BIN=%%~fi"
    )
)
if not defined MVN_BIN (
    for /f "delims=" %%i in ('where mvn 2^>nul') do (
        if /i not "%%~fi"=="%~f0" (
            if not defined MVN_BIN set "MVN_BIN=%%~fi"
        )
    )
)
if not defined MVN_BIN (
    for /d %%d in ("C:\Program Files\JetBrains\IntelliJ IDEA*") do (
        if exist "%%~fd\plugins\maven-plugin\lib\maven3\bin\mvn.cmd" (
            set "MVN_BIN=%%~fd\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
        ) else if exist "%%~fd\plugins\maven\lib\maven3\bin\mvn.cmd" (
            set "MVN_BIN=%%~fd\plugins\maven\lib\maven3\bin\mvn.cmd"
        )
    )
)

if not defined MVN_BIN (
    echo ERROR: Apache Maven ^(mvn^) was not found on PATH or in JetBrains IntelliJ IDEA.
    echo Please install Apache Maven or add Maven's bin directory to your PATH.
    exit /b 1
)

call "%MVN_BIN%" %*
exit /b %ERRORLEVEL%
