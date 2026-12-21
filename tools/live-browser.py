"""Opt-in UI assertions against the existing FoundationTest in-memory fixtures only."""
import subprocess, os, sys, json, zipfile, io
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

url = "http://127.0.0.1:" + str(int(sys.argv[1]))
fixture = sys.stdin.read()
assert fixture
sample = Path(__file__).resolve().parents[1] / "docs/evidence/four.png"

def trace_requests(page, role):
    # Record paths and transport outcomes, never headers, bodies or query strings.
    from urllib.parse import urlsplit
    def record(request, outcome):
        if request.url.startswith(url+"/api/"):
            print("HTTP",role,request.method,urlsplit(request.url).path,outcome,flush=True)
    page.on("crash",lambda _:print("CRASH",role,flush=True))
    page.on("requestfailed",lambda request:record(request,request.failure or "network error"))
    page.on("response",lambda response:record(response.request,response.status))

def button(page, name):
    return page.get_by_role("button", name=name, exact=True)

def reach(page, field):
    expect(field).to_be_visible()
    expect(field).to_be_enabled()
    for _ in range(120):
        if field.evaluate("e=>e===document.activeElement"):
            assert field.evaluate("e=>getComputedStyle(e).outlineStyle!='none'")
            return
        page.keyboard.press("Tab")
    raise AssertionError(f"Keyboard cannot reach {field}")

def activate(page, field):
    reach(page, field)
    page.keyboard.press("Enter")

def enter(page, field, value):
    reach(page, field)
    page.keyboard.press("Control+a")
    page.keyboard.insert_text(value)

def accessibility(page):
    session=page.context.new_cdp_session(page)
    nodes=session.send("Accessibility.getFullAXTree")["nodes"]
    session.detach()
    controls=[n for n in nodes if not n["ignored"] and n["role"]["value"] in
              {"button","textbox","spinbutton","link","combobox","checkbox","image"}]
    assert controls and all(n.get("name",{}).get("value","").strip() for n in controls), [
        n["role"] for n in controls if not n.get("name",{}).get("value")]
    contrast=page.evaluate("""() => {
        function lum(c) {
            const [r,g,b]=c.match(/[0-9.]+/g).slice(0,3).map(v=>v/255)
                .map(v=>v<=.04045?v/12.92:((v+.055)/1.055)**2.4)
            return .2126*r+.7152*g+.0722*b
        }
        const ratios=[]
        for(const e of document.querySelectorAll("main *")){
            if(!e.getClientRects().length || !(e.matches("input,select,textarea") ||
               [...e.childNodes].some(n=>n.nodeType===3 && n.textContent.trim())))continue
            let base=e
            while(base && getComputedStyle(base).backgroundColor==="rgba(0, 0, 0, 0)")base=base.parentElement
            if(!base)continue
            const a=lum(getComputedStyle(e).color), b=lum(getComputedStyle(base).backgroundColor)
            ratios.push((Math.max(a,b)+.05)/(Math.min(a,b)+.05))
        }
        return Math.min(...ratios)
    }""")
    assert contrast>=4.5,contrast
    print(f"PASS Chrome AX: {len(controls)} named controls/images, sampled text min {contrast:.2f}:1",flush=True)

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.environ.get("PIXEL_CHROMIUM"))
    try:
        expect.set_options(timeout=10000)
        for role, ordinal in [('admin','第一'),('creator','第二'),('reviewer','第三')]:
            hint=browser.new_page(viewport={"width":390,"height":844})
            hint.goto(url+'/#demo_'+role)
            expect(hint.get_by_label("用户名",exact=True)).to_have_value("demo_"+role)
            expect(hint.locator('.auth .hint')).to_contain_text(ordinal)
            assert hint.evaluate("document.documentElement.scrollWidth <= innerWidth")
            hint.close()
        print("PASS three demo hints and mobile login",flush=True)
        def login(name):
            page=browser.new_context(accept_downloads=True,reduced_motion="reduce").new_page()
            trace_requests(page,name)
            page.set_default_timeout(20000)
            page.goto(url)
            # Session restoration is asynchronous. Wait for the form, not just the HTML shell.
            expect(page.get_by_label("用户名", exact=True)).to_be_visible()
            if name == "reviewowner":
                accessibility(page)
                page.set_viewport_size({"width":390,"height":844})
                assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
                page.set_viewport_size({"width":1280,"height":720})
                sheet=page.request.get(url+"/assets/four.png")
                assert sheet.status==200 and sheet.body()==sample.read_bytes()
                page.screenshot(path="target/defense-login.png",full_page=True)
            enter(page, page.get_by_label("用户名", exact=True), name)
            enter(page, page.get_by_label("密码", exact=True), fixture)
            if name == "reviewowner":
                with page.expect_response(lambda r: r.url==url+"/api/register") as repeat:
                    activate(page,button(page,"注册"))
                assert repeat.value.status==409
                expect(page.get_by_role("alert")).to_contain_text("已被注册")
                print("PASS registration conflict explained before login",flush=True)
                activate(page,button(page,"登录"))
            else:
                page.keyboard.press("Enter")
            expect(button(page, "退出")).to_be_visible()
            if name != "admintest":
                expect(page.get_by_text("实时通知已连接", exact=True)).to_be_visible(timeout=9000)
            return page

        def logout(page, role):
            activate(page,button(page,"退出"))
            expect(page.get_by_role("heading",name="开始创作")).to_be_visible()
            assert page.request.get(url+"/api/me").status==401
            print("PASS logout",role,"GET /api/me 401",flush=True)
            page.context.close()

        creator=login("reviewowner")
        activate(creator,button(creator,"我的权限"))
        profile=creator.get_by_role("region",name="当前会话权限")
        expect(profile).to_contain_text("PROJECT_WRITE")
        expect(profile).not_to_contain_text("RBAC_ADMIN")
        activate(creator,button(creator,"我的权限"))
        reviewer=login("reviewassigned")
        print("PASS browser login; both WebSocket connections open",flush=True)
        enter(creator,creator.get_by_label("项目名称"),"课堂验收")
        with creator.expect_response(lambda r: r.url==url+"/api/projects" and r.request.method=="POST") as created:
            activate(creator,button(creator,"保存"))
        assert created.value.ok, f"Project creation HTTP {created.value.status}"
        print("PASS create project HTTP",created.value.status,flush=True)
        activate(creator,button(creator.locator("article.project").filter(has_text="课堂验收"),"动画"))
        enter(creator,creator.get_by_label("动画名称"),"像素位移")
        enter(creator,creator.get_by_label("帧数",exact=True),"4")
        enter(creator,creator.get_by_label("帧率 FPS"),"10")
        activate(creator,button(creator,"保存动画"))
        enter(creator,creator.get_by_label("搜索动画"),"位移")
        activate(creator,button(creator,"查找动画"))
        draft=creator.locator("article.panel").filter(has_text="像素位移")
        activate(creator,button(draft,"载入飞行猫四帧"))
        expect(draft).to_contain_text("原图 96 × 24")
        expect(draft.get_by_label("单帧宽度")).to_have_value("24")
        expect(draft.locator(".rhythm span")).to_have_count(4)
        expect(draft).to_contain_text("拟保存 4 帧，共 400 ms")
        print("PASS sample, frame width and rhythm", flush=True)
        with creator.expect_file_chooser() as chooser:
            activate(creator,draft.get_by_label("PNG 精灵表"))
        chooser.value.set_files(str(sample))
        expect(draft).to_contain_text("可切分 4 帧")
        enter(creator,draft.get_by_label("单帧宽度"),"17")
        activate(creator,button(draft,"保存精灵表"))
        expect(draft.get_by_role("alert")).to_contain_text("整除")
        enter(creator,draft.get_by_label("单帧宽度"),"16")
        enter(creator,draft.get_by_label("帧时长"),"80,0,100,60")
        activate(creator,button(draft,"保存精灵表"))
        expect(draft.get_by_role("alert")).to_contain_text("60000")
        enter(creator,draft.get_by_label("帧时长"),"80，160，100，60")
        activate(creator,button(draft,"保存精灵表"))
        activate(creator,button(draft,"分析帧节奏"))
        expect(draft).to_contain_text("400 ms")
        expect(draft).to_contain_text("第 2 帧")
        expect(draft.get_by_role("img")).to_have_accessible_name("动画已暂停，第1帧，共4帧")
        activate(creator,button(draft,"上一帧"))
        expect(draft.get_by_role("slider")).to_have_value("4")
        creator.keyboard.press("Tab")
        creator.keyboard.press("Tab")
        expect(button(draft,"下一帧")).to_be_focused()
        creator.keyboard.press("Enter")
        expect(draft.get_by_role("slider")).to_have_value("1")
        for _ in range(3):
            creator.keyboard.press("Shift+Tab")
        expect(draft.get_by_role("slider")).to_be_focused()
        creator.keyboard.press("ArrowRight")
        expect(draft.get_by_role("img")).to_have_accessible_name("动画已暂停，第2帧，共4帧")
        expect(draft.get_by_role("button", name="查看第 2 帧，160 毫秒")).to_have_attribute("aria-pressed","true")
        creator.set_viewport_size({"width":390,"height":844})
        assert creator.evaluate("document.documentElement.scrollWidth <= innerWidth"),"mobile workspace overflow"
        creator.set_viewport_size({"width":1280,"height":720})
        draft.locator(".viewer").screenshot(path="target/defense-viewer.png")
        print("PASS timing validation, Chinese commas, wraparound and keyboard seek",flush=True)
        creator.bring_to_front()
        activate(creator,button(draft,"创建任务"))
        activate(creator,button(draft,"执行"))
        expect(draft.get_by_text("应用到草稿",exact=True)).to_be_visible()
        draft.locator(".comparison").screenshot(path="target/defense-compare.png")
        print("PASS RGB job preview with unchanged source",flush=True)
        accessibility(creator)
        select=draft.get_by_label("审核员")
        reach(creator,select)
        creator.keyboard.press("Home")
        for _ in range(select.locator("option").count()):
            if select.evaluate("e=>e.selectedOptions[0].textContent")== "reviewassigned":
                break
            creator.keyboard.press("ArrowDown")
        assert select.evaluate("e=>e.selectedOptions[0].textContent")=="reviewassigned"
        activate(creator,button(draft,"提交审核"))
        item=reviewer.locator("article").filter(has_text="课堂验收 / 像素位移")
        expect(item).to_contain_text("IN_REVIEW")
        item.screenshot(path="target/defense-review.png")
        accessibility(reviewer)
        activate(reviewer,button(item,"通过"))
        expect(draft).to_contain_text("APPROVED")
        print("PASS live submission and approval without refresh; four-frame analysis",flush=True)
        with creator.expect_download() as dl:
            activate(creator,draft.get_by_role("link",name="导出帧 ZIP"))
        with zipfile.ZipFile(io.BytesIO(dl.value.path().read_bytes())) as z:
            frames=json.loads(z.read("animation.json"))["frames"]
            assert [x["duration_ms"] for x in frames]==[80,160,100,60]
            assert [x["file"] for x in frames]==[f"frames/{i:03d}.png" for i in range(4)]
            assert z.read("sheet.png")==sample.read_bytes()
        assert reviewer.request.get(url+"/api/admin/audit").status==403
        print("PASS reviewer GET /api/admin/audit 403",flush=True)
        if os.environ.get("PIXEL_GODOT"):
            archive=Path("target/approved-frames.zip").resolve()
            dl.value.save_as(str(archive))
        logout(reviewer,"reviewer")
        logout(creator,"creator")
        if os.environ.get("PIXEL_GODOT"):
            command=[os.environ["PIXEL_GODOT"],"--headless","--script",
                     str(Path(__file__).with_name("import_frames.gd").resolve()),"--",
                     str(archive),str(Path("target/walk.res").resolve())]
            result=subprocess.run(command,timeout=30,capture_output=True)
            print((result.stdout+result.stderr).decode("utf8","replace"),flush=True)
            assert result.returncode==0 and b"4 frames / 400 ms / lossless payloads matched" in result.stdout
        admin=login("admintest")
        search=admin.get_by_label("查找用户",exact=True)
        enter(admin,search,"reviewassigned")
        with admin.expect_response(lambda r:"/api/admin/users/page?q=reviewassigned" in r.url) as found:
            admin.keyboard.press("Enter")
        assert found.value.status==200
        expect(admin.get_by_role("heading",name="reviewassigned · 启用")).to_be_visible()
        account=admin.locator('article.entry').filter(has_text='reviewassigned')
        expect(account.locator('.access')).to_contain_text('审核')
        pick=account.get_by_role("checkbox").first
        pick.click()
        expect(account.locator("p.pending")).to_contain_text("保存后")
        pick.click()
        expect(account.locator("p.pending")).to_have_count(0)
        add=account.get_by_label('快速添加角色')
        creator_role=account.get_by_role('checkbox',name='创作者',exact=True)
        original=creator_role.is_checked()
        creator_role.uncheck()
        add.select_option(label='创作者（CREATOR）')
        expect(creator_role).to_be_checked()
        account.locator('summary').click()
        expect(account.locator('dd').filter(has_text='创作者').first).to_be_visible()
        if original:
            creator_role.uncheck()
        account.get_by_text('撤销角色更改').click()
        assert creator_role.is_checked()==original
        expect(account.locator('p.pending')).to_have_count(0)
        rolecard=admin.locator('article.entry').filter(has=admin.get_by_role('heading',name='CREATOR',exact=True))
        template=rolecard.get_by_label('权限模板')
        template.select_option(label='只读项目')
        expect(rolecard.locator('input:checked')).to_have_count(1)
        rolecard.get_by_text('撤销权限更改').click()
        expect(rolecard.locator('input:checked')).to_have_count(3)
        print('PASS add role, inspect permission sources, preset and undo',flush=True)
        print("PASS permission union preview and undo",flush=True)
        admin.set_viewport_size({"width":390,"height":844})
        assert admin.evaluate("document.documentElement.scrollWidth <= innerWidth"),"mobile admin overflow"
        admin.set_viewport_size({"width":1280,"height":720})
        print("PASS server-side account search and narrow-screen layout",flush=True)
        panel=admin.locator("section").filter(has=admin.get_by_role("heading",name="提审与审核日志")).last
        activate(admin,admin.get_by_role("link",name="跳到审核日志"))
        expect(admin.locator("#audit-log")).to_be_focused()
        activate(admin,button(panel,"刷新"))
        accessibility(admin)
        expect(panel.locator("tr").nth(1)).to_contain_text("reviewassigned")
        expect(panel.locator("tr").nth(2)).to_contain_text("reviewowner")
        panel.screenshot(path="target/defense-audit.png")
        logout(admin,"admin")
        print("PASS ZIP order, timing, audit UI, 403 and logout 401",flush=True)
        Path("target/live-browser.ok").write_text("PASS: login, WS submission + approval, timing, ZIP, audit, logout",encoding="utf8")
    finally:
        browser.close()
