$ErrorActionPreference='Stop'
$vector='C:/Users/RSEGordon/AppData/Local/Temp/opencode/vector3'
$props=Get-Content "$vector/gradle.properties" -Raw
$mc=[regex]::Match($props,'minecraft_version=(.+)').Groups[1].Value.Trim()
$loader=[regex]::Match($props,'loader_version=(.+)').Groups[1].Value.Trim()
$fb=[regex]::Match($props,'flashback_version=(.+)').Groups[1].Value.Trim()
$source=[IO.File]::ReadAllText("$vector/src/main/java/ml/mypals/vectorthree/fb/custom/CustomKeyframeType.java")
$channels=[IO.File]::ReadAllText("$vector/src/main/java/ml/mypals/vectorthree/fb/channel/Channels.java")
if(!$source.Contains('class CustomKeyframeType') -or !$channels.Contains('public static void register')){throw 'Vector3 API source hooks missing'}
Write-Output "Vector3 source: MC $mc, Loader $loader, Flashback artifact $fb"
Write-Output 'CustomKeyframeType and Channels.register source hooks: present'
if($mc -ne '26.2' -or $loader -ne '0.19.3'){
    Write-Output 'RESULT: blocked for this client; Vector3 targets a different Minecraft/Loader line.'
    exit 0
}
Write-Output 'RESULT: version line matches; continue with runtime bridge test'
