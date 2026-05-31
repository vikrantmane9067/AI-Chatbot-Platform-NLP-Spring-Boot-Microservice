@REM ============================================================
@REM  Maven Wrapper Script (Windows)
@REM  Uses the bundled JDK from VS Code's Java extension.
@REM ============================================================
@echo off
setlocal enabledelayedexpansion

set "JAVA_HOME=%USERPROFILE%\.vscode\extensions\redhat.java-1.54.0-win32-x64\jre\21.0.10-win32-x86_64"
set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
set "WRAPPER_JAR=%~dp0.mvn\wrapper\maven-wrapper.jar"
set "WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain"
set "MAVEN_PROJECTBASEDIR=%~dp0"

"%JAVA_EXE%" "-Dmaven.multiModuleProjectDirectory=%MAVEN_PROJECTBASEDIR%" -cp "%WRAPPER_JAR%" %WRAPPER_LAUNCHER% %*
endlocal
