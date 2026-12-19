$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
Push-Location $root
try {
    $agent = 'app_pojavlauncher/src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar'
    $output = 'build/audio-provider-probe'
    & javac -cp $agent -d $output tools/tests/fixtures/audio/org/lwjgl/glfw/CallbackBridge.java tools/AudioCaptureProviderProbe.java tools/VoiceChatSelectionProbe.java
    if ($LASTEXITCODE) { throw 'Probe compilation failed' }
    & java "-javaagent:$agent" -cp "$output;$agent;build/voicechat-2.6.11.jar" AudioCaptureProviderProbe voicechat
    if ($LASTEXITCODE) { throw 'PCM capture regression' }
    $previous = $env:POJAV_NATIVEDIR
    try {
        Remove-Item Env:POJAV_NATIVEDIR -ErrorAction SilentlyContinue
        & java -cp "$output;$agent" VoiceChatSelectionProbe build/voicechat-2.6.11.jar
        if ($LASTEXITCODE) { throw 'Desktop isolation regression' }
        $env:POJAV_NATIVEDIR = 'host-test-only'
        & java -cp "$output;$agent" VoiceChatSelectionProbe build/voicechat-2.6.11.jar
        if ($LASTEXITCODE) { throw 'Voice Chat backend regression' }
    } finally { $env:POJAV_NATIVEDIR = $previous }
} finally { Pop-Location }
