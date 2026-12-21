"""离线核对 prepare-compose.py 的输出、原始构建产物和仓库配置。不会启动容器。"""
import argparse
from email.parser import BytesHeaderParser
import hashlib
from html.parser import HTMLParser
import io
from pathlib import Path
import re
import stat
import sys
import zipfile
import zlib

try:
    import yaml
except ImportError:
    sys.exit("缺少可用的 PyYAML。请改用已装有 PyYAML 的 Python 环境，预检不会下载依赖。")

ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "deploy/compose"
RESOURCES = ROOT / "backend/src/main/resources"
CONFIG_FILES = ("compose.yaml", "default.conf", "Ready.java")
CLASSES = "BOOT-INF/classes/"
APP = "cn/pixelstudio/"
USAGE = "用法：python tools/verify-compose.py --jar 原始后端包 --dist 前端构建目录 --out 装配目录"


class CheckError(Exception):
    """只向终端输出预先定义的错误，不回显输入内容。"""


def check(ok, message):
    if not ok:
        raise CheckError(message)


class Parser(argparse.ArgumentParser):
    def error(self, message):
        self.exit(2, USAGE + "\n参数无效，请核对三个路径参数。\n")


class UniqueLoader(yaml.SafeLoader):
    def compose_node(self, parent, index):
        check(not self.check_event(yaml.AliasEvent), "项目配置不应包含 YAML 别名。")
        return super().compose_node(parent, index)

    def construct_mapping(self, node, deep=False):
        result = super().construct_mapping(node, deep)
        check(len(result) == len(node.value), "YAML 映射中存在重复键。")
        return result


def regular(path, directory=False):
    info = path.lstat()
    check(not (getattr(info, "st_file_attributes", 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT),
          "不接受重解析点或目录联接。")
    if directory:
        check(stat.S_ISDIR(info.st_mode), "应为普通目录，不能使用链接。")
    else:
        check(stat.S_ISREG(info.st_mode) and info.st_size, "应为非空普通文件，不能使用链接。")
    return path


def digest(path):
    with path.open("rb") as stream:
        result = hashlib.sha256()
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(block)
        return result.hexdigest()


class EntryPage(HTMLParser):
    def __init__(self):
        super().__init__()
        self.mounts = 0
        self.assets = set()

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        check(len(values) == len(attrs), "前端入口含重复属性。")
        if values.get("id") == "app":
            self.mounts += 1
        if tag == "script" and values.get("type") == "module":
            key, ext = "src", ".js"
        elif tag == "link" and values.get("rel") == "stylesheet":
            key, ext = "href", ".css"
        else:
            check(tag not in ("base", "script", "link") and not {"href", "src", "srcset"} & values.keys(),
                  "前端入口含未装配的资源或不支持的标签。")
            return
        ref = values.get(key) or ""
        check(re.fullmatch(r"/assets/[\w.-]+", ref, re.ASCII) and ref.endswith(ext)
              and ref not in self.assets and not ({"src", "href", "srcset"} - {key}) & values.keys(),
              "入口资源必须是唯一的本地 /assets/ 模块或样式表。")
        self.assets.add(ref)


def sources(jar, dist):
    regular(CONFIG, directory=True)
    files = {name: regular(CONFIG / name) for name in CONFIG_FILES}
    files["runtime/pixel.jar"] = regular(jar)
    regular(dist, directory=True)
    regular(dist / "assets", directory=True)
    index = regular(dist / "index.html")
    files["runtime/www/index.html"] = index
    page = EntryPage()
    page.feed(index.read_text(encoding="utf-8"))
    page.close()
    check(page.mounts == 1 and {Path(ref).suffix for ref in page.assets} == {".js", ".css"},
          "前端入口缺少唯一的 #app、模块脚本或样式表。")
    for filename in ("four.png", "flying-cat.png"):
        asset = regular(dist / "assets" / filename)
        source = regular(CONFIG.parents[1] / "frontend/public/assets" / filename)
        check(asset.read_bytes() == source.read_bytes(), "四帧样图与仓库原图不一致。")
        files["runtime/www/assets/" + filename] = asset
    for ref in sorted(page.assets):
        files["runtime/www" + ref] = regular(dist / ref[1:])
    return files


def check_package(out, files):
    # 只进入固定目录，不按清单里的路径访问文件。
    for folder in ("", "runtime", "runtime/www", "runtime/www/assets"):
        parent = regular(out / folder, directory=True)
        prefix = folder + "/" if folder else ""
        expected = {name[len(prefix):].split("/", 1)[0] for name in files if name.startswith(prefix)}
        if not folder:
            expected.add("SHA256SUMS")
        check({item.name for item in parent.iterdir()} == expected,
              "装配目录有缺项或额外文件，请使用装配脚本的原始输出。")

    manifest = regular(out / "SHA256SUMS")
    sums = {}
    for line in manifest.read_text(encoding="ascii").splitlines():
        match = re.fullmatch(r"([0-9a-f]{64})  (.+)", line)
        check(match and match[2] in files and match[2] not in sums, "校验清单格式、文件名或唯一性错误。")
        sums[match[2]] = match[1]
    check(sums.keys() == files.keys(), "校验清单未覆盖全部文件。")
    for name, source in files.items():
        target = regular(out / name)
        label = name if name in CONFIG_FILES else ("后端 JAR" if name.endswith(".jar") else "前端资源")
        check(not source.samefile(target), f"{label} 不能使用待检文件自身作为原件。")
        actual = digest(target)
        check(actual == sums[name], f"{label} 与清单中的 SHA-256 不一致。")
        check(actual == digest(source), f"{label} 与仓库配置或原始构建产物不一致。")


def check_jar(jar):
    with zipfile.ZipFile(jar) as archive:
        names = set(archive.namelist())
        check(len(names) == len(archive.infolist()) and archive.testzip() is None,
              "后端 JAR 存在重复条目或校验失败。")
        main = "org.springframework.boot.loader.launch.JarLauncher"
        headers = BytesHeaderParser().parsebytes(archive.read("META-INF/MANIFEST.MF"))
        check(headers.get("Main-Class") == main and headers.get("Start-Class") == "cn.pixelstudio.PixelStudioApplication"
              and main.replace(".", "/") + ".class" in names, "需要可执行的 Spring Boot 后端 JAR。")
        check(not any(name.startswith(CLASSES + "static/") for name in names),
              "JAR 中含静态前端，请使用未启用 demo 的独立后端包。")
        for cls in ("PixelStudioApplication", "LiveController", "AssetRepository"):
            path = CLASSES + APP + cls + ".class"
            check(path in names and archive.read(path).startswith(b"\xca\xfe\xba\xbe"),
                  f"后端 JAR 缺少有效的 {cls} 类。")
        drivers = [name for name in names if re.fullmatch(r"BOOT-INF/lib/mysql-connector-j-[\w.-]+\.jar", name)]
        check(len(drivers) == 1, "后端 JAR 应包含一个 MySQL Connector/J 驱动。")
        with zipfile.ZipFile(io.BytesIO(archive.read(drivers[0]))) as driver:
            check("com/mysql/cj/jdbc/Driver.class" in driver.namelist(), "Connector/J 缺少驱动入口。")

        resources = ("application.yml", "schema.sql", "data.sql")
        metadata = {
            "META-INF/MANIFEST.MF", "META-INF/services/java.nio.file.spi.FileSystemProvider",
            "META-INF/maven/cn.pixelstudio/pixel-studio/pom.xml",
            "META-INF/maven/cn.pixelstudio/pixel-studio/pom.properties",
            "BOOT-INF/classpath.idx", "BOOT-INF/layers.idx",
        }
        for name in names:
            if name.endswith("/") or name in metadata:
                continue
            check(name in {CLASSES + item for item in resources}
                  or re.fullmatch(CLASSES + APP + r"[\w$/]+\.class", name)
                  or re.fullmatch(r"org/springframework/boot/loader/[\w$/]+\.class", name)
                  or re.fullmatch(r"BOOT-INF/lib/[\w.+-]+\.jar", name),
                  "后端 JAR 含项目之外的资源或本地配置。")
        for item in resources:
            check(CLASSES + item in names and archive.read(CLASSES + item) == regular(RESOURCES / item).read_bytes(),
                  f"后端 JAR 缺少 {item} 或与当前仓库不一致。")
        config = yaml.load(archive.read(CLASSES + "application.yml"), Loader=UniqueLoader)
        db = config["spring"]["datasource"]
        check(db["password"] == "${DB_PASSWORD:}" and db["username"] == "${DB_USER:sa}"
              and db["url"].startswith("${DB_URL:jdbc:h2:"), "数据源配置不符合项目的外部注入约定。")


def check_vue(www):
    scripts = [p.read_text(encoding="utf-8") for p in (www / "assets").glob("*.js")]
    check(any("__vue_app__" in js and "#app" in js for js in scripts),
          "前端模块缺少当前 Vue 构建的运行时或挂载点标记。")
    samples = {"/assets/four.png", "/assets/flying-cat.png"}
    check(all(any(name in js for js in scripts) for name in samples), "Vue 未包含两份下载样图。")
    referenced = set()
    for css in (www / "assets").glob("*.css"):
        text = css.read_text(encoding="utf-8")
        # Only the local, verified sample URLs are expected in this project's CSS.
        def known(match):
            path = match.group(2)
            if path not in samples:
                return match.group(0)
            referenced.add(path)
            return ""
        remaining = re.sub(r"""url\(\s*(['"]?)(/assets/[\w.-]+)\1\s*\)""", known, text)
        check(text.strip() and not re.search(r"@import\b|url\s*\(", remaining, re.I),
              "样式表为空或引用了当前装配脚本未收集的资源。")
    check("/assets/flying-cat.png" in referenced, "登录页缺少飞行猫样图。")


def check_mounts(service, expected):
    mounts = service["volumes"]
    check(len(mounts) == len(expected) and {mount["source"] for mount in mounts} == expected.keys(),
          "只读卷数量或来源不符。")
    for mount in mounts:
        check(set(mount) == {"type", "source", "target", "read_only", "bind"}
              and mount["type"] == "bind" and mount["target"] == expected[mount["source"]]
              and mount["read_only"] is True and set(mount["bind"]) == {"create_host_path"}
              and mount["bind"]["create_host_path"] is False, "只读卷的目标或禁止自动建路径的设置不符。")


def check_compose(path):
    config = yaml.load(path.read_text(encoding="utf-8"), Loader=UniqueLoader)
    check(set(config) == {"name", "services", "networks", "volumes", "secrets"}
          and config["name"] == "pixel-course-local", "Compose 顶层字段不符合项目约定。")
    services = config["services"]
    images = {"db": "mysql:8.4", "backend": "eclipse-temurin:21-jdk", "frontend": "nginx:alpine"}
    check(services.keys() == images.keys(), "仅允许 db、backend、frontend 三个服务。")
    db, backend, frontend = services["db"], services["backend"], services["frontend"]
    common = {"image", "pull_policy", "networks", "volumes", "healthcheck"}
    extra = {"db": {"command", "environment", "secrets"},
             "backend": {"working_dir", "entrypoint", "environment", "secrets", "depends_on"},
             "frontend": {"ports", "depends_on"}}
    for name, service in services.items():
        check(set(service) == common | extra[name], f"{name} 存在额外或缺失的服务字段。")
        check(service["image"] == images[name] and service["pull_policy"] == "never",
              f"{name} 的镜像或禁止拉取设置不符。")
    check(frontend["ports"] == ["127.0.0.1:18769:80"], "前端只能绑定 127.0.0.1:18769 到 80。")
    check(config["networks"] == {"api": {}, "data": {"internal": True}}
          and config["networks"]["data"]["internal"] is True
          and db["networks"] == ["data"] and frontend["networks"] == ["api"]
          and backend["networks"] == ["api", "data"], "内部数据网络或前后端隔离不符。")
    check(config["volumes"] == {"mysql_data": {}} and db["volumes"] == ["mysql_data:/var/lib/mysql"],
          "MySQL 应使用独立的 mysql_data 命名卷。")
    check_mounts(backend, {"./runtime/pixel.jar": "/app/pixel.jar", "./Ready.java": "/app/Ready.java"})
    check_mounts(frontend, {"./runtime/www": "/usr/share/nginx/html",
                            "./default.conf": "/etc/nginx/conf.d/default.conf"})
    check(backend["working_dir"] == "/app" and backend["entrypoint"] == ["java", "-jar", "/app/pixel.jar"],
          "后端启动命令与挂载路径不一致。")
    check(db["command"] == ["--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_as_cs",
                            "--max-allowed-packet=64M"], "MySQL 启动参数不符。")

    user = "${COURSE_DB_USER:?external database user required}"
    check(config["secrets"] == {
        "app_db": {"file": "${COURSE_APP_SECRET_PATH:?external file required}"},
        "db_root": {"file": "${COURSE_ROOT_SECRET_PATH:?separate external file required}"},
    }, "数据库凭据必须来自两个独立的必填外部文件引用。")
    check(db["secrets"] == ["app_db", "db_root"] and db["environment"] == {
        "MYSQL_DATABASE": "pixel_course", "MYSQL_USER": user,
        "MYSQL_PASSWORD_FILE": "/run/secrets/app_db", "MYSQL_ROOT_PASSWORD_FILE": "/run/secrets/db_root",
    }, "数据库环境或凭据引用不符合约定。")
    check(backend["secrets"] == [{"source": "app_db", "target": "spring.datasource.password"}]
          and backend["environment"] == {
              "DB_URL": "jdbc:mysql://db:3306/pixel_course?connectionTimeZone=UTC&characterEncoding=UTF-8",
              "DB_USER": user, "SPRING_CONFIG_IMPORT": "configtree:/run/secrets/", "SERVER_PORT": "8080",
          }, "后端数据库地址、端口或凭据引用不符合约定。")

    check(backend["depends_on"] == {"db": {"condition": "service_healthy"}}
          and frontend["depends_on"] == {"backend": {"condition": "service_healthy"}},
          "启动依赖必须等待数据库和后端健康。")
    probes = {
        "db": ["CMD", "mysqladmin", "ping", "--protocol=tcp", "--host=127.0.0.1", "--silent"],
        "backend": ["CMD", "java", "/app/Ready.java"],
        "frontend": ["CMD", "wget", "-q", "-O", "/dev/null", "http://127.0.0.1/api/health"],
    }
    for name, probe in probes.items():
        health = services[name]["healthcheck"]
        times = {"interval", "timeout"} if name == "frontend" else {"interval", "timeout", "start_period"}
        check(set(health) == times | {"test", "retries"} and health["test"] == probe
              and type(health["retries"]) is int and health["retries"] > 0
              and all(re.fullmatch(r"[1-9]\d*s", health[key]) for key in times),
              f"{name} 的健康检查命令、时间或重试次数无效。")


def check_routes(out):
    nginx = {line.strip() for line in (out / "default.conf").read_text(encoding="utf-8").splitlines()}
    check({"listen 80;", "root /usr/share/nginx/html;", "index index.html;", "location /api/ {",
           "proxy_pass http://backend:8080;", "proxy_http_version 1.1;", "proxy_set_header Host $http_host;",
           "map $http_upgrade $connection_upgrade {", "proxy_set_header Upgrade $http_upgrade;",
           "proxy_set_header Connection $connection_upgrade;", "try_files $uri $uri/ /index.html;"} <= nginx,
          "Nginx 缺少入口、接口转发、WebSocket 或页面回退指令。")
    ready = (out / "Ready.java").read_text(encoding="utf-8")
    check(all(part in ready for part in ('URI.create("http://127.0.0.1:8080/api/health")',
                                         "response.statusCode() != 200", r'\"code\":\"OK\"',
                                         r'\"status\":\"UP\"', "System.exit(1)")),
          "Ready.java 缺少预期的健康地址、响应判断或失败退出标记。")


def main():
    parser = Parser(add_help=False, allow_abbrev=False, usage=argparse.SUPPRESS, description=USAGE,
                    epilog=__doc__)
    parser.add_argument("-h", "--help", action="help", help=argparse.SUPPRESS)
    parser.add_argument("--jar", type=Path, required=True, help=argparse.SUPPRESS)
    parser.add_argument("--dist", type=Path, required=True, help=argparse.SUPPRESS)
    parser.add_argument("--out", type=Path, required=True, help=argparse.SUPPRESS)
    args = parser.parse_args()
    stage = "读取原始文件和前端入口"
    try:
        files = sources(args.jar, args.dist)
        stage = "核对装配目录、清单和原件"
        check_package(args.out, files)
        print(f"通过：{len(files)} 个文件的 SHA-256 与清单及原件一致。")
        stage = "核对三服务配置"
        check_compose(args.out / "compose.yaml")
        check_routes(args.out)
        print("通过：三服务端口、网络、卷、外部凭据引用、健康依赖和转发配置。")
        stage = "核对独立后端 JAR"
        check_jar(args.out / "runtime/pixel.jar")
        stage = "核对前端构建产物"
        check_vue(args.out / "runtime/www")
        print("通过：独立 Spring Boot JAR、Connector/J、项目资源及 Vue 入口。")
    except CheckError as exc:
        sys.exit(f"预检失败（{stage}）：{exc}")
    except (OSError, ValueError, TypeError, LookupError, AttributeError, RuntimeError, EOFError, AssertionError,
            zipfile.BadZipFile, zlib.error, yaml.YAMLError):
        sys.exit(f"预检失败（{stage}）：文件缺失、不可读、已损坏或结构不符。")
    print("离线预检通过。未启动容器，未验证服务运行状态。")


if __name__ == "__main__":
    main()
