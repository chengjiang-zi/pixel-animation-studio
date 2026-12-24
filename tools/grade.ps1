# PowerShell 7.1+ and Java 21. Each invocation uses a fresh H2 file.
param([int]$Port=18766, [switch]$Build, [switch]$CheckOnly)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
if ($PSVersionTable.PSVersion -lt [version]'7.1') {throw '需要 PowerShell 7.1 或更高版本。'}
if ($CheckOnly -and $Build) {throw '只读检查和重新构建不能同时运行。'}
$java=(Get-Command java.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (!$java) {throw '未找到 Java。请先确认本机 JDK 21 的 bin 目录已在当前进程 PATH 中。'}
$javaVersion=(& $java -version 2>&1 | Out-String)
if ($LASTEXITCODE -or $javaVersion -notmatch 'version "(\d+)' -or [int]$Matches[1] -lt 21) {
    throw '本次启动找不到可用的 Java 21 或更高版本。尚未创建演示库。'
}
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
$hashFile=Join-Path $root 'SHA256.txt'
if(Test-Path -LiteralPath $hashFile){
    $expected=((Get-Content -LiteralPath $hashFile -First 1) -split '\s+')[0]
    if($expected -notmatch '^[0-9a-f]{64}$' -or (Get-FileHash -LiteralPath $jar.FullName -Algorithm SHA256).Hash -ne $expected){
        throw '演示 JAR 与本地校验值不一致，请检查配套文件。'
    }
}
$archive=[IO.Compression.ZipFile]::OpenRead($jar.FullName)
try{
    foreach($file in 'static/index.html','static/assets/four.png','static/assets/flying-cat.png','schema.sql','data.sql'){
        if(!$archive.GetEntry('BOOT-INF/classes/'+$file)){throw "包内缺少 $file 。请检查是否使用了前端及 -Pdemo 的配套构建。"}
    }
}finally{$archive.Dispose()}
Write-Host "启动检查通过，Java $($javaVersion.Split("`n")[0].Trim())，端口 $Port 可用，前端、样图及建库脚本齐全。"
if($CheckOnly){return}
$dir=Join-Path ([IO.Path]::GetTempPath()) ('pixel-course-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $dir | Out-Null
Copy-Item -LiteralPath $jar.FullName -Destination $dir
$start=[Diagnostics.ProcessStartInfo]::new()
$start.FileName=$java
$start.WorkingDirectory=$dir
$start.UseShellExecute=$false
$start.Arguments="-Xms32m -Xmx384m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC -jar $($jar.Name) --server.servlet.session.cookie.name=PIXEL_COURSE_$Port --server.address=127.0.0.1 --server.port=$Port --spring.profiles.active=grading-demo"
$start.Environment['DB_URL']='jdbc:h2:file:./storage/pixel-studio;MODE=MySQL;DATABASE_TO_LOWER=TRUE;WRITE_DELAY=0'
$start.Environment['DB_USER']='sa'
$start.Environment['DB_PASSWORD']=''
$start.Environment['PIXEL_GRADING_DISPOSABLE']='true'
$chosen=@()
foreach($role in 'ADMIN','CREATOR','REVIEWER'){
    do {
        if([Console]::IsInputRedirected){throw '请在交互终端输入，不要使用管道或文件传递演示密码。'}
        $pw=Read-Host "demo_$($role.ToLower()) 首次密码，12–60 位含字母和数字的半角非空格字符，三者不同" -MaskInput
        $valid=$pw -cmatch '^(?=.*[A-Za-z])(?=.*[0-9])[!-~]{12,60}$' -and $chosen -cnotcontains $pw
        if(!$valid){Write-Host '需要 12–60 位半角字符，含字母和数字，不能有空格，也不能与前面的密码相同。请重新输入。'}
    } until ($valid)
    $chosen+=$pw
    $start.Environment["PIXEL_GRADING_$($role)_PASSWORD"]=$pw
}
Write-Host "本次独立库目录 $dir"
Write-Host "看到 Started PixelStudioApplication 后访问 http://127.0.0.1:$Port/ ，按 Ctrl+C 停止"
$proc=[Diagnostics.Process]::Start($start)
try {
    $announced=$false
    while(!$proc.WaitForExit(1000)){
        if(!$announced){
            try{
                $health=Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/health" -NoProxy -TimeoutSec 2 -MaximumRedirection 0
                if($health.data.status -eq 'UP'){
                    Write-Host "数据库健康检查通过。演示地址 http://127.0.0.1:$Port/ 。三个角色请用独立的浏览器会话。"
                    $announced=$true
                }
            }catch{
                # The embedded web server is still starting.
            }
        }
    }
    if($proc.ExitCode){throw '服务已退出，请查看上方日志'}
} finally {
    if(!$proc.HasExited){$proc.Kill();$proc.WaitForExit()}
    $proc.Dispose()
}
