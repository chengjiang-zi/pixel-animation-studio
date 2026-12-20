# PowerShell 7.1+ and Java 21. Each invocation uses a fresh H2 file.
param([int]$Port=18766, [switch]$Build)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
if ($Port -lt 1024 -or $Port -gt 65535) {throw '端口超出范围'}
if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $Port) {
    throw "端口 $Port 正在使用。请检查已有服务，或指定 -Port 18767。"
}
if ($Build) {
    Push-Location "$root/frontend"
    try {
        npm.cmd ci --no-audit --no-fund
        if ($LASTEXITCODE) {throw 'npm ci 失败'}
        npm.cmd run build
        if ($LASTEXITCODE) {throw 'Vue 构建失败'}
    } finally {Pop-Location}
    mvn.cmd -B -ntp -f "$root/backend/pom.xml" -Pdemo clean verify
    if ($LASTEXITCODE) {throw 'Maven 构建或测试失败'}
}
$jar=Get-Item "$root/backend/target/pixel-studio-0.1.0-SNAPSHOT.jar"
$dir=Join-Path ([IO.Path]::GetTempPath()) ('pixel-course-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $dir | Out-Null
Copy-Item -LiteralPath $jar.FullName -Destination $dir
$start=[Diagnostics.ProcessStartInfo]::new()
$start.FileName=(Get-Command java.exe).Source
$start.WorkingDirectory=$dir
$start.UseShellExecute=$false
$start.Arguments="-jar $($jar.Name) --server.servlet.session.cookie.name=PIXEL_COURSE_$Port --server.address=127.0.0.1 --server.port=$Port --spring.profiles.active=grading-demo"
$start.Environment['DB_URL']='jdbc:h2:file:./storage/pixel-studio;MODE=MySQL;DATABASE_TO_LOWER=TRUE;WRITE_DELAY=0'
$start.Environment['DB_USER']='sa'
$start.Environment['DB_PASSWORD']=''
$start.Environment['PIXEL_GRADING_DISPOSABLE']='true'
$chosen=@()
foreach($role in 'ADMIN','CREATOR','REVIEWER'){
    do {
        $pw=Read-Host "demo_$($role.ToLower()) 首次密码，12–60 位含字母和数字的半角非空格字符，三者不同" -MaskInput
    } until ($pw -cmatch '^(?=.*[A-Za-z])(?=.*[0-9])[!-~]{12,60}$' -and $chosen -cnotcontains $pw)
    $chosen+=$pw
    $start.Environment["PIXEL_GRADING_$($role)_PASSWORD"]=$pw
}
Write-Host "本次独立库目录 $dir"
Write-Host "看到 Started PixelStudioApplication 后访问 http://127.0.0.1:$Port/ ，按 Ctrl+C 停止"
$proc=[Diagnostics.Process]::Start($start)
try {
    while(!$proc.WaitForExit(1000)){}
    if($proc.ExitCode){throw '服务已退出，请查看上方日志'}
} finally {
    if(!$proc.HasExited){$proc.Kill();$proc.WaitForExit()}
    $proc.Dispose()
}
