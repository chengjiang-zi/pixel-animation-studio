"""Start a legacy JAR once and its replacement twice on a disposable H2 file."""
import argparse
import json
import os
from pathlib import Path
import socket
import subprocess
import tempfile
import time
import urllib.request

parser = argparse.ArgumentParser(description=__doc__)
for flag in ("legacy", "current", "h2"):
    parser.add_argument("--" + flag, required=True, type=lambda p: Path(p).resolve(strict=True))
args = parser.parse_args()

with tempfile.TemporaryDirectory(prefix="pixel-timestamp-upgrade-") as td:
    db = "jdbc:h2:file:" + (Path(td) / "pixel").as_posix() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;WRITE_DELAY=0"
    env = dict(os.environ, DB_URL=db, DB_USER="sa", DB_PASSWORD="",
               PIXEL_ADMIN_USERNAME="", PIXEL_ADMIN_PASSWORD="")
    http = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def boot(jar, current=False):
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        log_path = Path(td) / "server.log"
        with log_path.open("wb") as log:
            proc = subprocess.Popen(["java", "-jar", str(jar), "--server.address=127.0.0.1",
                                     "--logging.level.org.springframework.boot.availability=DEBUG",
                                     f"--server.port={port}"], cwd=td, env=env, stdout=log, stderr=log)
            try:
                for _ in range(140):
                    if proc.poll() is not None:
                        break
                    try:
                        with http.open(f"http://127.0.0.1:{port}/api/health", timeout=1) as response:
                            if response.status == 200:
                                payload = json.load(response)
                                if current:
                                    assert set(payload) == {"code", "message", "data"}, payload
                                    assert payload["data"]["status"] == "UP", payload
                                if "ACCEPTING_TRAFFIC" in log_path.read_text(errors="replace"):
                                    break
                                time.sleep(.2)
                    except OSError:
                        time.sleep(.2)
                else:
                    raise AssertionError("Application startup timed out")
                assert proc.poll() is None, log_path.read_text(errors="replace")
            finally:
                if proc.poll() is None:
                    proc.terminate()
                    proc.wait(timeout=15)

    def sql(query):
        output = subprocess.check_output(["java", "-cp", str(args.h2), "org.h2.tools.Shell",
                                        "-url", db, "-user", "sa", "-password", "", "-sql", query],
                                       text=True, stderr=subprocess.STDOUT, timeout=15)
        assert "Error:" not in output, output
        return output

    def check(cond):
        rows = [line.strip() for line in sql("SELECT CASE WHEN " + cond +
                " THEN 'VERIFY_OK' ELSE 'VERIFY_FAIL' END AS verdict").splitlines()]
        assert "VERIFY_OK" in rows, rows

    old = "TIMESTAMP '2001-01-01 00:00:00'"
    marker = "TIMESTAMP '2002-01-01 00:00:00'"
    tables = ("projects", "animations", "generation_jobs")
    boot(args.legacy)
    # Recreate the legacy shape even if the baseline already has updated_at.
    for table in tables:
        sql(f"ALTER TABLE {table} DROP COLUMN IF EXISTS updated_at")
    sql("INSERT INTO users(id,username,password_hash) VALUES(9001,'fixture','synthetic');"
        f"INSERT INTO projects(id,owner_id,name,created_at) VALUES(9001,9001,'Before upgrade',{old});"
        f"INSERT INTO animations(id,project_id,name,created_at) VALUES(9001,9001,'Idle',{old});"
        f"INSERT INTO generation_jobs(id,animation_id,status,created_at) VALUES(9001,9001,'QUEUED',{old});")
    boot(args.current, current=True)
    business = tables + ("users", "roles", "permissions", "user_roles", "role_permissions",
                         "animation_assets", "generation_job_assets", "animation_revision_links")
    names = ",".join(f"'{table}'" for table in business)
    print(sql(f"SELECT table_name,column_name,is_nullable,column_default,column_on_update FROM information_schema.columns WHERE table_schema=CURRENT_SCHEMA AND lower(table_name) IN ({names}) AND lower(column_name) IN ('created_at','updated_at')"))
    check(f"(SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=CURRENT_SCHEMA AND lower(table_name) IN ({names})"
          " AND is_nullable='NO' AND column_default IS NOT NULL AND (lower(column_name)='created_at'"
          f" OR (lower(column_name)='updated_at' AND column_on_update IS NOT NULL)))={2 * len(business)}")
    check("(SELECT COUNT(*) FROM users WHERE id=9001 AND created_at=updated_at)=1")
    for table in tables:
        check(f"(SELECT COUNT(*) FROM {table} WHERE id=9001 AND created_at={old} AND updated_at={old})=1")
    sql(f"UPDATE animations SET updated_at={marker} WHERE id=9001")
    boot(args.current, current=True)
    check(f"(SELECT COUNT(*) FROM projects WHERE id=9001 AND name='Before upgrade' AND updated_at={old})=1")
    check(f"(SELECT COUNT(*) FROM animations WHERE id=9001 AND project_id=9001 AND created_at={old} AND updated_at={marker})=1")
    check(f"(SELECT COUNT(*) FROM generation_jobs WHERE id=9001 AND status='QUEUED' AND updated_at={old})=1")
    sql("INSERT INTO projects(id,owner_id,name) VALUES(9002,9001,'After upgrade')")
    check("(SELECT COUNT(*) FROM projects WHERE id=9002 AND created_at IS NOT NULL AND updated_at IS NOT NULL)=1")
    sql(f"UPDATE users SET created_at={old}, updated_at={marker} WHERE id=9001;"
        "UPDATE users SET enabled=FALSE WHERE id=9001")
    check(f"(SELECT COUNT(*) FROM users WHERE id=9001 AND created_at={old} AND updated_at>{marker})=1")
    print("PASS: all business timestamp columns verified, legacy rows preserved, defaults and automatic updates work")
