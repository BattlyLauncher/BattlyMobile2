$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$output = Join-Path $root 'build/patch-agent-classes'
$agent = Join-Path $root 'app_pojavlauncher/src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar'
New-Item -ItemType Directory -Force -Path $output | Out-Null
$sources = @('LwjglPatchAgent.java', 'TouchLayoutCompat.java', 'CodecNativeTransformer.java', 'VoiceChatMicrophoneTransformer.java', 'ChlorideJeiTransformer.java', 'BattlySkinTransformer.java', 'GameFpsTransformer.java') | ForEach-Object {
    Join-Path $root "jre_lwjgl3glfw/agent/net/kdt/patch/$_"
}
$sources += Get-ChildItem (Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/audio') -Filter '*.java' | ForEach-Object FullName
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/TextInputBridge.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/ForgeResourcePackTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/ForgeLoadingStateTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/ControlifySdlTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/GraphicsCrashTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/AtlasUploadTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/PhysXNativeTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/ChatHeadsTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/EpicSiegeTransformer.java'
$sources += Join-Path $root 'jre_lwjgl3glfw/agent/net/kdt/patch/ImGuiNativeTransformer.java'
# Physics Mod 3.0.x needs the scene flags matching the Android 2.3.2 binding.
$binding = Join-Path $root 'build/physx-deps/physx-jni-2.3.2.jar'
if (!(Test-Path -LiteralPath $binding)) {
    New-Item -ItemType Directory -Force -Path (Split-Path $binding) | Out-Null
    Invoke-WebRequest 'https://repo.maven.apache.org/maven2/de/fabmax/physx-jni/2.3.2/physx-jni-2.3.2.jar' -OutFile $binding
}
if ((Get-FileHash $binding).Hash -ne 'D3E3B9F6B956FE2C982210783CF179BE30EA1EFC5415D5209CBA49C9C4C4AEBD') {
    throw 'Unexpected physx-jni 2.3.2 archive'
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($binding)
try {
    $dest = Join-Path $output 'net/kdt/patch'
    New-Item -ItemType Directory -Force -Path $dest | Out-Null
    [IO.Compression.ZipFileExtensions]::ExtractToFile($archive.GetEntry('physx/physics/PxSceneFlagEnum.class'),
        (Join-Path $dest 'PxSceneFlagEnum.bin'), $true)
} finally {
    $archive.Dispose()
}
$glfw = Join-Path $root 'app_pojavlauncher/src/main/assets/components/lwjgl3/lwjgl-glfw-classes.jar'
$lwjgl = Join-Path $root 'app_pojavlauncher/src/main/assets/components/lwjgl3/3.3.3'
& javac -source 8 -target 8 -encoding UTF-8 -cp "$agent;$glfw;$lwjgl/lwjgl.jar;$lwjgl/lwjgl-3.3.3-merged-modules.jar" -d $output $sources
if ($LASTEXITCODE) { throw 'Patch agent compilation failed' }
& jar uf $agent -C $output .
if ($LASTEXITCODE) { throw 'Patch agent packaging failed' }
$resources = Join-Path $root 'jre_lwjgl3glfw/agent-resources'
if (Test-Path -LiteralPath $resources) {
    & jar uf $agent -C $resources .
    if ($LASTEXITCODE) { throw 'Patch agent resources failed' }
}
