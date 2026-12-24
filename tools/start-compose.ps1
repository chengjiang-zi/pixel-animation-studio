# 仅处理已经装配好的本机包。默认只校验文件，不启动容器。
param([switch]$Start,[string]$PackagePath=(Join-Path $PSScriptRoot 'package'))
$ErrorActionPreference='Stop'
$stage=(Resolve-Path -LiteralPath $PackagePath).Path
Push-Location -LiteralPath $stage
try {
    $manifest=Get-Content -LiteralPath 'SHA256SUMS' -Encoding UTF8
    if ($manifest.Count -lt 9) { throw '清单缺少必要文件。' }
    foreach ($line in $manifest) {
        if ($line -notmatch '^([0-9a-f]{64})  ([a-zA-Z0-9_./-]+)$') { throw '清单格式错误。' }
        $expected=$Matches[1]; $file=$Matches[2]
        if ($file.Contains('..') -or [IO.Path]::IsPathRooted($file)) {throw '清单路径无效。'}
        if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $expected) {throw "文件核对失败 $file"}
    }
    Write-Host "文件核对通过，共 $($manifest.Count) 项。"
    if (!$Start) {return}
    if (!(Get-Command docker.exe -ErrorAction SilentlyContinue)) {throw '未找到 Docker，已停止。不会安装软件或下载镜像。'}
    if ($env:DOCKER_HOST -or $env:DOCKER_CONTEXT) {throw '请先确认本地 Docker 上下文，不能使用覆盖的 Docker 地址。'}
    $endpoint=docker.exe context inspect --format '{{.Endpoints.docker.Host}}'
    if ($LASTEXITCODE -ne 0 -or $endpoint -notlike 'npipe://*') {throw '仅支持 Windows 本机 Docker 命名管道。'}
    foreach ($image in 'nginx:alpine','eclipse-temurin:21-jdk','mysql:8.4') {
        docker.exe image inspect $image *> $null
        if ($LASTEXITCODE -ne 0) {throw "Docker 不可用或缺少本地镜像 $image。未拉取。"}
    }
    if (!$env:COURSE_DB_USER -or $env:COURSE_DB_USER -eq 'root') {throw '需要独立的应用数据库用户名。'}
    $paths=foreach ($key in 'COURSE_APP_SECRET_PATH','COURSE_ROOT_SECRET_PATH'){
        $path=[Environment]::GetEnvironmentVariable($key)
        if (!$path -or ![IO.Path]::IsPathRooted($path) -or !(Test-Path -LiteralPath $path -PathType Leaf)) {throw "缺少外部密码文件 $key"}
        (Get-Item -LiteralPath $path).FullName
    }
    if ($paths[0] -eq $paths[1]) {throw '数据库管理员和应用必须使用不同的密码文件。'}
    if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains 18769) {throw '端口 18769 已占用。请先确认现有服务。'}
    docker.exe compose -f compose.yaml config --quiet
    if ($LASTEXITCODE -ne 0) {throw 'Compose 配置核验失败。'}
    docker.exe compose -f compose.yaml up -d --wait --pull never --no-build
    if ($LASTEXITCODE -ne 0) {throw '容器未全部就绪，请查看 docker compose ps。'}
    $health=Invoke-RestMethod 'http://127.0.0.1:18769/api/health' -TimeoutSec 8
    if ($health.data.status -ne 'UP') {throw '前端代理的健康检查没有返回 UP。'}
    Write-Host '三服务已就绪。仅限本机访问 http://127.0.0.1:18769/'
} finally {Pop-Location}
