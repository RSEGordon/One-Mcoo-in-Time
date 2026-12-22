$ErrorActionPreference='Stop'
$env:JAVA_HOME="$env:APPDATA\.minecraft\runtime\java-runtime-epsilon"
.\gradlew.bat -g '../Mcoo Light Iris Addon/.gradle-user' --offline '-PmodsDir=run/mods' '-PflashbackJar=run/stableLab/Flashback.jar' build
if($LASTEXITCODE){throw 'build failed'}
Copy-Item run/stableLab/Flashback.jar run/stableLab/mods/
try {
    $env:LABTEST='flashbackTest'
    powershell -ExecutionPolicy Bypass -File run/smoke100.ps1
    if($LASTEXITCODE){
        Select-String -Path run/stableLab/log.txt -Pattern 'Unreported exception|Reported exception|Exception in thread|AssertionError|Mixin apply failed' -Context 0,6 | Select-Object -First 3
        throw 'Flashback test failed'
    }
} finally {
    Remove-Item run/stableLab/mods/Flashback.jar
}
