"""Exercise the author/reviewer workflow in real Chromium and a disposable H2 DB.
Requires Java 21, direct-test compilation, frontend npm ci, and Python Playwright.
Run playwright install chromium, or set PIXEL_CHROMIUM to an existing executable.
"""
import argparse
import contextlib
import io
import json
import os
from pathlib import Path
import secrets
import socket
import struct
import subprocess
import tempfile
import time
from urllib.request import build_opener, ProxyHandler
import zipfile
import zlib

from playwright.sync_api import expect, sync_playwright

ROOT = Path(__file__).resolve().parent.parent
def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]

@contextlib.contextmanager
def server(command, cwd, env, url, log):
    with log.open("wb") as output:
        process = subprocess.Popen(command, cwd=cwd, env=env, stdout=output, stderr=output)
    try:
        local = build_opener(ProxyHandler({}))
        for _ in range(120):
            if process.poll() is not None: break
            try:
                with local.open(url, timeout=1) as response:
                    if url.endswith("/api/health"):
                        assert json.load(response)["data"]["status"] == "UP"
                    break
            except OSError: time.sleep(.25)
        else: raise RuntimeError(f"Startup timed out: {log.read_text()[-3000:]}")
        if process.poll() is not None: raise RuntimeError(log.read_text()[-3000:])
        yield
    finally:
        if process.poll() is None:
            process.terminate()
            try: process.wait(timeout=10)
            except subprocess.TimeoutExpired: process.kill(); process.wait()

def sprite(rgb):
    def chunk(tag, data):
        return struct.pack(">I", len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data)&0xffffffff)
    rows=[]
    for y in range(144):
        row=bytearray([0])
        for x in range(576):
            local=x%144
            frame=x//144
            alpha=255 if 24+frame*12<=local<48+frame*12 and 32<=y<108 else 96 if 108<=y<115 else 0
            row.extend((*rgb,alpha))
        rows.append(row)
    return (b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",576,144,8,6,0,0,0))+
            chunk(b"IDAT",zlib.compress(b"".join(rows)))+chunk(b"IEND",b""))

def credentials(page, name, password, button):
    page.get_by_label("用户名",exact=True).fill(name)
    page.get_by_label("密码",exact=True).fill(password)
    page.get_by_role("button",name=button,exact=True).click()

def upload(card, png):
    card.get_by_label("PNG 精灵表").set_input_files({"name":"fixture.png","mimeType":"image/png","buffer":png})
    card.get_by_label("单帧宽度").fill("144")
    card.get_by_label("单帧高度").fill("144")
    card.get_by_label("帧时长（毫秒，逗号分隔）").fill("80,160,100,60")
    with card.page.expect_response(lambda r:r.url.endswith("/asset") and r.request.method=="POST") as response:
        card.get_by_role("button",name="保存精灵表").click()
    assert response.value.ok, response.value.text()

def download(page, link):
    with page.expect_download() as transfer: link.click()
    return Path(transfer.value.path()).read_bytes()

def workflow(base, password):
    with sync_playwright() as playwright:
        executable=os.environ.get("PIXEL_CHROMIUM")
        browser=playwright.chromium.launch(executable_path=executable)
        try:
            admin, creator, reviewer = [browser.new_context(accept_downloads=True).new_page() for _ in range(3)]
            for page in (admin,creator,reviewer):
                page.goto(base)
                page.on("dialog",lambda dialog:dialog.accept())
            credentials(admin,"smokeadmin",password,"登录")
            expect(admin.get_by_role("heading",name="权限管理")).to_be_visible()
            role=admin.locator("article").filter(has=admin.get_by_role("heading",name="CREATOR",exact=True))
            expect(role.get_by_label("新增和修改项目及动画")).to_be_checked()
            expect(role.get_by_label("删除项目及草稿动画")).to_be_checked()
            admin.get_by_label("用户名",exact=True).fill("smokereview")
            admin.get_by_label("初始密码").fill(password)
            admin.get_by_role("button",name="创建",exact=True).click()
            account=admin.locator("article").filter(has=admin.get_by_role("heading",name="smokereview · 启用"))
            account.get_by_label("创作者").uncheck()
            account.get_by_label("审核员").check()
            with admin.expect_response(lambda r:r.request.method=="PUT" and r.url.endswith("/roles")) as assignment:
                account.get_by_role("button",name="保存角色").click()
            assert assignment.value.status==204
            credentials(reviewer,"smokereview",password,"登录")
            expect(reviewer.get_by_role("heading",name="审核工作台")).to_be_visible()
            credentials(creator,"smokecreator","abcdef","注册")
            expect(creator.get_by_role("alert")).to_contain_text("英文字母和数字")
            with creator.expect_response(lambda r:r.request.method=="POST" and r.url.endswith("/api/login")) as attempt:
                creator.get_by_label("密码",exact=True).press("Enter")
            assert attempt.value.status==401
            credentials(creator,"smokecreator",password,"注册")
            creator.get_by_label("项目名称").fill("余因演示")
            creator.get_by_role("button",name="保存",exact=True).click()
            creator.get_by_role("button",name="动画",exact=True).click()
            creator.get_by_label("动画名称").fill("待机")
            creator.get_by_label("帧率 FPS").fill("10")
            creator.get_by_role("button",name="保存动画").click()
            def draft():
                return creator.locator("article").filter(has=creator.get_by_role("heading",name="待机",exact=True)).filter(has_text="DRAFT")
            card=draft()
            a,b=sprite((37,83,137)),sprite((151,57,213))
            upload(card,a)
            expect(card.get_by_text("透明",exact=False).first).to_be_visible()
            def create_run():
                card.get_by_role("button",name="创建任务").click()
                job=card.locator(".jobs article").first
                job.get_by_role("button",name="执行",exact=True).click()
                expect(job.get_by_role("button",name="应用到草稿")).to_be_visible()
                return job
            card.get_by_role("button",name="创建任务").click()
            cancelled=card.locator(".jobs article").first
            cancelled.get_by_role("button",name="取消任务").click()
            expect(cancelled.get_by_text("已取消",exact=False)).to_be_visible()
            expect(cancelled.get_by_role("button",name="执行",exact=True)).to_have_count(0)
            old=create_run()
            expect(old.get_by_alt_text("任务原始精灵表")).to_be_visible()
            upload(card,b)
            old.get_by_role("button",name="应用到草稿").click()
            expect(card.get_by_role("alert")).to_contain_text("Draft changed")
            assert download(creator,card.get_by_role("link",name="下载此版本 PNG"))==b
            fresh=create_run()
            quantized=download(creator,fresh.get_by_role("link",name="下载结果"))
            assert quantized!=b and quantized.startswith(b"\x89PNG")
            with creator.expect_response(lambda r:r.url.endswith("/apply")) as applied:
                fresh.get_by_role("button",name="应用到草稿").click()
            assert applied.value.status==204
            card.get_by_label("审核员").select_option(label="smokereview")
            with creator.expect_response(lambda r:r.url.endswith("/submit")) as submitted:
                card.get_by_role("button",name="提交审核").click()
            assert submitted.value.ok
            reviewer.get_by_role("button",name="刷新",exact=True).click()
            item=reviewer.locator("article").filter(has=reviewer.get_by_role("heading",name="余因演示 / 待机"))
            expect(item.get_by_text("IN_REVIEW",exact=False)).to_be_visible()
            item.get_by_role("button",name="通过",exact=True).click()
            expect(item.get_by_text("APPROVED",exact=False)).to_be_visible()
            creator.reload()
            creator.get_by_role("button",name="动画",exact=True).click()
            creator.get_by_role("button",name="创建下一版本").click()
            upload(draft(),a)
            assert download(reviewer,item.get_by_role("link",name="下载此版本 PNG"))==quantized
            approved=creator.locator("article").filter(has=creator.get_by_role("heading",name="待机",exact=True)).filter(has_text="APPROVED")
            bundle=download(creator,approved.get_by_role("link",name="导出帧 ZIP"))
            check_bundle(bundle,quantized)
            print("PASS: actual browser administration, upload, stale result refusal, review, revision and timed ZIP")
            return quantized
        finally:
            browser.close()

def check_bundle(bundle, expected_sheet):
    with zipfile.ZipFile(io.BytesIO(bundle)) as archive:
        manifest=json.loads(archive.read("animation.json"))
        assert [x["duration_ms"] for x in manifest["frames"]]==[80,160,100,60]
        assert [x["file"] for x in manifest["frames"]]==[f"frames/{i:03d}.png" for i in range(4)]
        assert archive.read("sheet.png")==expected_sheet
        for frame in manifest["frames"]:
            assert archive.read(frame["file"]).startswith(b"\x89PNG")

def verify_restart(base, password, expected_sheet):
    with sync_playwright() as playwright:
        browser=playwright.chromium.launch(executable_path=os.environ.get("PIXEL_CHROMIUM"))
        try:
            reviewer, creator = [browser.new_context(accept_downloads=True).new_page() for _ in range(2)]
            reviewer.goto(base)
            credentials(reviewer,"smokereview",password,"登录")
            expect(reviewer.get_by_role("heading",name="审核工作台")).to_be_visible()
            current = reviewer.request.get(base+"/api/me")
            assert current.status == 200 and current.json()["data"]["username"] == "smokereview"
            assert reviewer.request.get(base+"/api/admin/users").status == 403
            with reviewer.expect_response(lambda r:r.request.method=="POST" and r.url.endswith("/api/logout")) as logout:
                reviewer.get_by_role("button", name="退出", exact=True).click()
            assert logout.value.status == 204
            assert reviewer.request.get(base+"/api/me").status == 401
            credentials(reviewer,"smokereview",password,"登录")
            expect(reviewer.get_by_role("heading",name="审核工作台")).to_be_visible()
            print("PASS: same reviewer session 200 → 403 → UI logout 204 → 401 → relogin")
            item=reviewer.locator("article").filter(has=reviewer.get_by_role("heading",name="余因演示 / 待机"))
            expect(item.get_by_text("APPROVED",exact=False)).to_be_visible()
            assert download(reviewer,item.get_by_role("link",name="下载此版本 PNG"))==expected_sheet
            creator.goto(base)
            credentials(creator,"smokecreator",password,"登录")
            creator.get_by_role("button",name="动画",exact=True).click()
            approved=creator.locator("article").filter(has=creator.get_by_role("heading",name="待机",exact=True)).filter(has_text="APPROVED")
            check_bundle(download(creator,approved.get_by_role("link",name="导出帧 ZIP")),expected_sheet)
            print("PASS: new packaged JVM retains reviewer role, approved PNG bytes and ordered ZIP timings")
        finally:
            browser.close()

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar",type=Path,help="test an already built -Pdemo JAR instead of Vite + direct-test classes")
    parser.add_argument("--restart",action="store_true",help="restart the packaged JAR against disposable file-backed H2")
    args=parser.parse_args()
    if args.restart and not args.jar:
        parser.error("--restart requires --jar")
    with tempfile.TemporaryDirectory(prefix="pixel-browser-") as folder:
        tmp=Path(folder); backend,frontend=free_port(),free_port()
        base=f"http://127.0.0.1:{frontend}"; api=f"http://127.0.0.1:{backend}"
        password="Smoke"+secrets.token_hex(10)+"1"
        env=dict(os.environ,DB_URL="jdbc:h2:mem:browser;MODE=MySQL;DB_CLOSE_DELAY=-1",DB_USER="sa",DB_PASSWORD="",
                 PIXEL_ADMIN_USERNAME="smokeadmin",PIXEL_ADMIN_PASSWORD=password,PIXEL_BACKEND_URL=api)
        if args.restart:
            env["DB_URL"]=f"jdbc:h2:file:{(tmp / 'demo').as_posix()};MODE=MySQL;WRITE_DELAY=0"
        listen=[f"--server.port={backend}","--server.address=127.0.0.1"]
        if args.jar:
            java=["java","-jar",str(args.jar.resolve()),*listen]
            with server(java,tmp,env,api+"/api/health",tmp/"backend.log"):
                expected_sheet=workflow(api,password)
            if args.restart:
                assert (tmp/"demo.mv.db").is_file()
                # Do not reseed a replacement user in the second process.
                second_env={k:v for k,v in env.items() if k not in ("PIXEL_ADMIN_USERNAME","PIXEL_ADMIN_PASSWORD")}
                with server(java,tmp,second_env,api+"/api/health",tmp/"backend-restart.log"):
                    verify_restart(api,password,expected_sheet)
        else:
            java=["java","-cp",os.pathsep.join(["backend/target/direct-test/main","backend/src/main/resources",".local-deps/*"]),
                  "cn.pixelstudio.PixelStudioApplication",*listen]
            vite=["node","node_modules/vite/bin/vite.js","--host","127.0.0.1","--port",str(frontend),"--strictPort"]
            with server(java,ROOT,env,api+"/api/health",tmp/"backend.log"),server(vite,ROOT/"frontend",env,base,tmp/"frontend.log"):
                workflow(base,password)
