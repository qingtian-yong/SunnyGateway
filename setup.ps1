param([string]$Tools="D:\AurumBuild")
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Force $Tools | Out-Null
function Install-Archive([string]$url,[string]$sha,[string]$target,[string]$part=''){
    if(Test-Path (Join-Path $Tools $target)){return}
    $file=Join-Path $Tools (Split-Path $url -Leaf)
    curl.exe -fLsS --retry 3 --retry-all-errors $url -o $file
    if($LASTEXITCODE -or (Get-FileHash $file).Hash -ne $sha){throw "Archive check failed: $url"}
    $tarArgs=@('-xf',$file,'-C',$Tools)
    if($part){$tarArgs+=$part}
    tar.exe @tarArgs
    if($LASTEXITCODE){throw "Cannot unpack $file"}
}
$repo='https://dl.google.com/android/repository'
Install-Archive "$repo/platform-35_r02.zip" '0988CACAD01B38A18A47BAC14A0695F246BC76C1B06C0EEB8EB0DC825AB0C8E0' 'android-35\android.jar'
Install-Archive "$repo/build-tools_r35_windows.zip" '5753C679A1B90BCF6FBC9945A2CE39DFB9E74F1DF0831A1E1866AE5B594326F0' 'android-15\aapt2.exe'
Install-Archive "$repo/android-ndk-r28c-windows.zip" '6BEC98AC2354D8A919760889A1A41D020132E5E8CFA1B1FE51610A72C36A466B' 'android-ndk-r28c\toolchains\llvm\prebuilt\windows-x86_64\bin\clang.exe' 'android-ndk-r28c/toolchains/llvm/prebuilt/windows-x86_64'
Install-Archive 'https://dl.google.com/go/go1.26.10.windows-amd64.zip' '7ECD2D7260E82C59BCBD7F1077A07CEE2DEA607295B858DF67195A1E4E09629B' 'go\bin\go.exe'
