"""Check opt-in accounts via real HTTP and a disposable file database."""
import argparse
import http.cookiejar
import json
import os
from pathlib import Path
import runpy
import secrets
import subprocess
import tempfile
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import build_opener, HTTPCookieProcessor, ProxyHandler, Request

support = runpy.run_path(str(Path(__file__).with_name("browser-smoke.py")))
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--jar", type=Path, required=True)
args = parser.parse_args()
jar = str(args.jar.resolve(strict=True))

def new_client():
    return build_opener(ProxyHandler({}), HTTPCookieProcessor(http.cookiejar.CookieJar()))

def request(client, path, expected=200, verb="GET", form=None, payload=None):
    headers, data = {}, None
    if verb != "GET":
        csrf = request(client, "/csrf")
        headers[csrf["headerName"]] = csrf["token"]
    if form is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded"
        data = urlencode(form).encode()
    elif payload is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(payload).encode()
    try:
        with client.open(Request(api + path, method=verb, data=data, headers=headers), timeout=8) as r:
            assert r.status == expected, (path, r.status, expected)
            body = r.read()
            return json.loads(body)["data"] if body else None
    except HTTPError as e:
        assert e.code == expected, (path, e.code, expected)
        error = json.load(e)
        assert error["code"] != "OK" and "message" in error and error["data"] is None

def login(name, password, expected=204):
    client = new_client()
    request(client, "/login", expected, "POST", form={"username": name, "password": password})
    return client

def password():
    return "Local1" + secrets.token_hex(16)

with tempfile.TemporaryDirectory(prefix="pixel-grading-smoke-") as td:
    tmp = Path(td)
    port = support["free_port"]()
    api = f"http://127.0.0.1:{port}/api"
    command = ["java", "-jar", jar, "--server.address=127.0.0.1", f"--server.port={port}"]
    grading = [*command, "--spring.profiles.active=grading-demo"]
    serve = support["server"]
    default = {k: v for k, v in os.environ.items()
               if not k.startswith(("PIXEL_GRADING_", "PIXEL_ADMIN_", "SPRING_PROFILES_"))}
    default.update(DB_URL=f"jdbc:h2:file:{(tmp / 'test').as_posix()};MODE=MySQL;WRITE_DELAY=0", DB_USER="sa", DB_PASSWORD="")
    roles = {name: password() for name in ("ADMIN", "CREATOR", "REVIEWER")}
    seeded = dict(default, PIXEL_GRADING_DISPOSABLE="true",
                  **{f"PIXEL_GRADING_{role}_PASSWORD": value for role, value in roles.items()})
    with serve(command, tmp, default, api + "/health", tmp / "normal.log"):
        for role in roles:
            login("demo_" + role.lower(), roles[role], 401)
    with serve(grading, tmp, seeded, api + "/health", tmp / "grading.log"):
        for role in roles:
            user = login("demo_" + role.lower(), roles[role])
            authorities = request(user, "/me")["authorities"]
            assert [x for x in authorities if x.startswith("ROLE_")] == ["ROLE_" + role], authorities
            request(user, "/admin/users", 200 if role == "ADMIN" else 403)
        admin = login("demo_admin", roles["ADMIN"])
        users = {row["username"]: row["id"] for row in request(admin, "/admin/users")}
        assert set(users) == {"demo_admin", "demo_creator", "demo_reviewer"}, users
        creator_role = next(row["id"] for row in request(admin, "/admin/roles") if row["code"] == "CREATOR")
        reviewer = users["demo_reviewer"]
        changed = password()
        request(admin, f"/admin/users/{reviewer}/password", 204, "PUT", payload={"password": changed})
        request(admin, f"/admin/users/{reviewer}/roles", 204, "PUT", payload={"ids": [creator_role]})
    with serve(grading, tmp, dict(default, PIXEL_GRADING_DISPOSABLE="true"), api + "/health", tmp / "restart.log"):
        admin = login("demo_admin", roles["ADMIN"])
        assert {row["username"]: row["id"] for row in request(admin, "/admin/users")} == users
        login("demo_reviewer", roles["REVIEWER"], 401)
        assert "ROLE_CREATOR" in request(login("demo_reviewer", changed), "/me")["authorities"]
    separate = dict(default, DB_URL=f"jdbc:h2:file:{(tmp / 'existing').as_posix()};MODE=MySQL;WRITE_DELAY=0",
                    PIXEL_ADMIN_USERNAME="existingadmin", PIXEL_ADMIN_PASSWORD=password())
    with serve(command, tmp, separate, api + "/health", tmp / "existing.log"):
        admin = login("existingadmin", separate["PIXEL_ADMIN_PASSWORD"])
        request(admin, "/admin/users", 201, "POST", payload={"username": "demo_creator", "password": password()})
    blocked = subprocess.run(grading, cwd=tmp, env=dict(seeded, DB_URL=separate["DB_URL"]),
                             capture_output=True, text=True, timeout=25)
    assert blocked.returncode != 0 and "requires an empty unseeded database" in blocked.stdout + blocked.stderr
    with serve(command, tmp, separate, api + "/health", tmp / "existing-after.log"):
        admin = login("existingadmin", separate["PIXEL_ADMIN_PASSWORD"])
        assert {row["username"] for row in request(admin, "/admin/users")} == {"existingadmin", "demo_creator"}
    print("PASS: default off; exactly one role per account; restart preserves edited roles/passwords; existing user not adopted")
