param([ValidateSet('arm64','amd64','host')][string]$Arch='arm64',[string]$Tools="D:\AurumBuild")
$ErrorActionPreference='Stop'
$env:PATH="$Tools\go\bin;$env:PATH"
$env:GOPATH="$Tools\gopath"
$env:GOCACHE="$Tools\gocache"
$env:GOOS='android'
$env:GOARCH=$Arch
$cpu=if($Arch -eq 'arm64'){'aarch64'}else{'x86_64'}
$env:CGO_ENABLED='1'
$env:CC="$Tools\android-ndk-r28c\toolchains\llvm\prebuilt\windows-x86_64\bin\clang.exe --target=$cpu-linux-android29"
$env:CGO_LDFLAGS='-Wl,-z,max-page-size=16384'
$upstream="$Tools\cli"
$revision="466d4c96b57575601b078317a09e5ee12a142f54"
if (!(Test-Path "$upstream\.git")) {
  git clone --no-checkout https://github.com/router-for-me/CLIProxyAPI.git $upstream
  git -C $upstream checkout $revision
}
if ((git -C $upstream rev-parse HEAD) -ne $revision -or (git -C $upstream status --porcelain)) { throw "Need clean CLIProxyAPI $revision" }
$callback="$upstream\internal\api\handlers\management\auth_files_oauth_callback.go"
$text=[IO.File]::ReadAllText($callback).Replace('0.0.0.0:%d','127.0.0.1:%d')
[IO.File]::WriteAllText("$Tools\callback.go",$text)
$changes=@{}
$changes[$callback]="$Tools\callback.go"
$api="$upstream\sdk\api\handlers\openai"
$changes["$api\sunny_search.go"]="$PSScriptRoot\search.go"
foreach ($name in 'openai_handlers.go','openai_responses_handlers.go') {
  $handler=if($name -eq 'openai_handlers.go'){'ChatCompletions'}else{'Responses'}
  $src=[IO.File]::ReadAllText("$api\$name")
  $needle="$handler(c *gin.Context) {"
  $idx=$src.IndexOf($needle,[StringComparison]::Ordinal)
  if($idx -lt 0){throw "Missing $handler"}
  $read=$src.IndexOf('handlers.ReadRequestBody(c)',$idx,[StringComparison]::Ordinal)
  if($read -lt 0){throw "Missing request reader"}
  $src=$src.Remove($read,'handlers.ReadRequestBody(c)'.Length).Insert($read,'sunnyRead(c)')
  if($handler -eq 'ChatCompletions'){$src=$src.Replace('allModels := h.Models()','allModels := sunnyModels(h.Models())')}
  [IO.File]::WriteAllText("$Tools\$name",$src)
  $changes["$api\$name"]="$Tools\$name"
}
$changes["$upstream\cmd\server\parent_android.go"]="$PSScriptRoot\parent_android.go"
[IO.File]::WriteAllText("$Tools\overlay.json",(@{Replace=$changes}|ConvertTo-Json))
Push-Location $upstream
try {
  if ($Arch -eq 'host'){
    $env:GOOS='windows'
    $env:GOARCH='amd64'
    $env:CGO_ENABLED='0'
    go build -overlay "$Tools\overlay.json" -tags nomsgpack -o "$Tools\sunny-test.exe" ./cmd/server
    if($LASTEXITCODE){throw 'Host build failed'}
    return
  }
  go build -overlay "$Tools\overlay.json" -tags nomsgpack -buildvcs=false -trimpath -ldflags '-s -w -checklinkname=0' -o "$Tools\libaurum-$Arch.so" ./cmd/server
  if($LASTEXITCODE){throw 'Go build failed'}
} finally { Pop-Location }
Copy-Item "$upstream\LICENSE" "$PSScriptRoot\Android\app\src\main\assets\CLIProxyAPI-LICENSE.txt"

