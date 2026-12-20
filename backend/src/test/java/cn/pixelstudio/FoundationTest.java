package cn.pixelstudio;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"server.address=127.0.0.1","spring.datasource.url=jdbc:h2:mem:pixeltest;MODE=MySQL;DB_CLOSE_DELAY=-1","pixel.timing.model="})
@AutoConfigureMockMvc
class FoundationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    private static final java.sql.Timestamp OLD = java.sql.Timestamp.valueOf("2001-01-01 00:00:00");
    private java.sql.Timestamp timestamp(String table,String column,long id) {
        return jdbc.queryForObject("SELECT "+column+" FROM "+table+" WHERE id=?",java.sql.Timestamp.class,id);
    }
    private void markOld(String table,long id) {
        jdbc.update("UPDATE "+table+" SET created_at=?,updated_at=? WHERE id=?",OLD,OLD,id);
    }
    private void assertUpdated(String table,long id) {
        assertEquals(OLD,timestamp(table,"created_at",id));
        assertTrue(timestamp(table,"updated_at",id).after(OLD));
    }
    private static final String TEST_INPUT = "test1234";

    @org.junit.jupiter.api.AfterAll
    static void browserCheck(@org.springframework.boot.test.web.server.LocalServerPort int port) throws Exception {
        if (!Boolean.getBoolean("pixel.browser")) return;
        java.nio.file.Files.deleteIfExists(java.nio.file.Path.of("target/live-browser.ok"));
        var process = new ProcessBuilder("python","-X","utf8","../tools/live-browser.py",String.valueOf(port))
            .redirectErrorStream(true).redirectOutput(new java.io.File("target/live-browser.log")).start();
        try {
            try (var input = process.getOutputStream()) {
                input.write(TEST_INPUT.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            assertTrue(process.waitFor(120, java.util.concurrent.TimeUnit.SECONDS), "Browser check timed out");
            assertEquals(0,process.exitValue(),"Browser check failed, see backend/target/live-browser.log");
            assertTrue(java.nio.file.Files.readString(java.nio.file.Path.of("target/live-browser.ok")).startsWith("PASS"));
            System.out.println("PASS real Chrome: WebSocket, timing, approval, ZIP, audit and logout");
        } finally { if(process.isAlive())process.destroyForcibly(); }
    }

    private void register(String name) throws Exception {
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json")
            .content(json.writeValueAsString(java.util.Map.of("username",name,"password",TEST_INPUT)))).andExpect(status().isCreated());
    }
    private MockHttpSession login(String name) throws Exception {
        var result=mvc.perform(post("/api/login").with(csrf()).param("username",name).param("password",TEST_INPUT))
            .andExpect(status().isNoContent()).andReturn();
        return (MockHttpSession)result.getRequest().getSession(false);
    }
    @Test void anonymousLiveAndTimingRequireAuthentication() throws Exception {
        for (String path : java.util.List.of("/api/live", "/api/projects/1/animations/1/timing", "/api/admin/audit")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        }
    }

    @Test void healthIsPublic() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("UP"));
    }
    @Test void loginRequired() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
    }
    @Test void duplicateUsernameRejected() throws Exception {
        register("duplicateuser");
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json")
            .content("{\"username\":\"duplicateuser\",\"password\":\"test1234\"}")).andExpect(status().isConflict());
    }
    @Test void ownerCrudAndIsolation() throws Exception {
        register("alice");register("bob");
        var alice=login("alice");var bob=login("bob");
        MvcResult result=mvc.perform(post("/api/projects").session(alice).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long id=json.readTree(result.getResponse().getContentAsString()).get("data").get("id").asLong();
        mvc.perform(get("/api/projects/"+id).session(alice)).andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Idle"));
        mvc.perform(get("/api/projects/"+id).session(bob)).andExpect(status().isNotFound());
        markOld("projects",id);
        mvc.perform(put("/api/projects/"+id).session(alice).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Run\",\"description\":\"Updated\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Run"));
        assertUpdated("projects",id);
        mvc.perform(delete("/api/projects/"+id).session(bob).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/projects/"+id).session(alice).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/projects/"+id).session(alice)).andExpect(status().isNotFound());
    }
    @Test void logoutInvalidatesSession() throws Exception {
        register("logoutuser"); var session=login("logoutuser");
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("logoutuser"));
        mvc.perform(post("/api/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }
    @Test void animationCrudAndOwnerIsolation() throws Exception {
        register("animationowner"); register("animationother");
        var owner=login("animationowner"); var other=login("animationother");
        var project=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Sprite project\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(project.getResponse().getContentAsString()).get("data").get("id").asLong();
        String route="/api/projects/"+pid+"/animations";
        var animation=mvc.perform(post(route).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"frameCount\":8,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(animation.getResponse().getContentAsString()).get("data").get("id").asLong();
        mvc.perform(get(route).session(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].frameCount").value(8));
        mvc.perform(get(route+"/"+aid).session(other)).andExpect(status().isNotFound());
        markOld("animations",aid);
        mvc.perform(put(route+"/"+aid).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Run\",\"frameCount\":10,\"fps\":20}")).andExpect(status().isOk()).andExpect(jsonPath("$.data.fps").value(20));
        assertUpdated("animations",aid);
        mvc.perform(delete("/api/projects/"+pid).session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(delete(route+"/"+aid).session(other).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete(route+"/"+aid).session(owner).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/projects/"+pid).session(owner).with(csrf())).andExpect(status().isNoContent());
    }
    @Test void ordinaryUserCannotManageRoles() throws Exception {
        register("ordinaryrbac");
        mvc.perform(get("/api/admin/roles").session(login("ordinaryrbac"))).andExpect(status().isForbidden());
    }
    private MockHttpSession pageAdministrator() throws Exception {
        register("page_manager");
        jdbc.update("""
            INSERT INTO user_roles(user_id,role_id)
            SELECT u.id,r.id FROM users u CROSS JOIN roles r
            WHERE u.username='page_manager' AND r.code='ADMIN'
            """);
        return login("page_manager");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void accountPagesKeepAllRolesAndIncludeUnassignedUsers() throws Exception {
        var admin = pageAdministrator();
        jdbc.update("""
            INSERT INTO users(username,password_hash,enabled)
            VALUES ('sample_one','not-a-login',FALSE),
                   ('samplextwo','not-a-login',FALSE),
                   ('sample_two','not-a-login',TRUE)
            """);
        jdbc.update("""
            INSERT INTO user_roles(user_id,role_id)
            SELECT u.id,r.id FROM users u CROSS JOIN roles r
            WHERE u.username='sample_two' AND r.code IN ('CREATOR','REVIEWER')
            """);
        String path = "/api/admin/users/page";
        mvc.perform(get(path).session(admin).param("q", " SAMPLE_ ").param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].username").value("sample_two"))
            .andExpect(jsonPath("$.data.items[0].roleIds.length()").value(2))
            .andExpect(jsonPath("$.data.items[0].password").doesNotExist())
            .andExpect(jsonPath("$.data.items[0].passwordHash").doesNotExist());
        mvc.perform(get(path).session(admin).param("q", "sample_").param("page","1").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.page").value(1))
            .andExpect(jsonPath("$.data.items[0].username").value("sample_one"))
            .andExpect(jsonPath("$.data.items[0].enabled").value(false))
            .andExpect(jsonPath("$.data.items[0].roleIds").isEmpty());
        mvc.perform(get(path).session(admin).param("q", "%"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void accountPageRequiresAdministrationAndBoundedArguments() throws Exception {
        String path = "/api/admin/users/page";
        register("page_reader");
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).session(login("page_reader"))).andExpect(status().isForbidden());
        var admin = pageAdministrator();
        for (String invalid : java.util.List.of("page=-1", "size=0", "size=51",
                "page=2147483647&size=2", "q=" + "a".repeat(51))) {
            mvc.perform(get(path + "?" + invalid).session(admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.data").isEmpty());
        }
    }

    @Test void adminPermissionsReflectAfterRelogin() throws Exception {
        jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)","admintest",encoder.encode("test1234"));
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username='admintest' AND r.code='ADMIN'");
        register("rbactarget");
        var admin=login("admintest");
        mvc.perform(get("/api/admin/users").session(admin)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/roles").session(admin).with(csrf()).contentType("application/json")
            .content("{\"code\":\"LIMITED\",\"name\":\"Limited\"}")).andExpect(status().isCreated());
        Long rid=jdbc.queryForObject("SELECT id FROM roles WHERE code='LIMITED'",Long.class);
        Long uid=jdbc.queryForObject("SELECT id FROM users WHERE username='rbactarget'",Long.class);
        Long permission=jdbc.queryForObject("SELECT id FROM permissions WHERE code='PROJECT_READ'",Long.class);
        mvc.perform(put("/api/admin/roles/"+rid+"/permissions").session(admin).with(csrf()).contentType("application/json")
            .content("{\"ids\":["+permission+"]}")).andExpect(status().isNoContent());
        mvc.perform(put("/api/admin/users/"+uid+"/roles").session(admin).with(csrf()).contentType("application/json")
            .content("{\"ids\":["+rid+"]}")).andExpect(status().isNoContent());
        var target=login("rbactarget");
        mvc.perform(get("/api/projects").session(target)).andExpect(status().isOk());
        mvc.perform(post("/api/projects").session(target).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Denied\",\"description\":\"\"}")).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/roles/"+rid+"/permissions").session(admin).with(csrf()).contentType("application/json")
            .content("{\"ids\":[]}")).andExpect(status().isNoContent());
        mvc.perform(post("/api/logout").session(target).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/projects").session(login("rbactarget"))).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/users/"+uid+"/enabled").session(admin).with(csrf()).contentType("application/json")
            .content("{\"enabled\":false}")).andExpect(status().isNoContent());
        mvc.perform(post("/api/login").with(csrf()).param("username","rbactarget").param("password","test1234")).andExpect(status().isUnauthorized());
    }
    @Test void adminUserLifecycle() throws Exception {
        jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)","lifeadmin",encoder.encode("test1234"));
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username='lifeadmin' AND r.code='ADMIN'");
        var admin=login("lifeadmin");
        mvc.perform(post("/api/admin/users").session(admin).with(csrf()).contentType("application/json")
            .content("{\"username\":\"manageduser\",\"password\":\"test1234\"}")).andExpect(status().isCreated());
        long uid=jdbc.queryForObject("SELECT id FROM users WHERE username='manageduser'",Long.class);
        var old=login("manageduser");
        mvc.perform(put("/api/admin/users/"+uid+"/enabled").session(admin).with(csrf()).contentType("application/json")
            .content("{\"enabled\":false}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").session(old)).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/admin/users/"+uid+"/enabled").session(admin).with(csrf()).contentType("application/json")
            .content("{\"enabled\":true}")).andExpect(status().isNoContent());
        mvc.perform(put("/api/admin/users/"+uid+"/password").session(admin).with(csrf()).contentType("application/json")
            .content("{\"password\":\"changed1234\"}")).andExpect(status().isNoContent());
        mvc.perform(post("/api/login").with(csrf()).param("username","manageduser").param("password","test1234")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/login").with(csrf()).param("username","manageduser").param("password","changed1234")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/users/"+uid).session(admin).with(csrf())).andExpect(status().isNoContent());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id=?",Integer.class,uid));
    }

    private MockHttpSession admin(String name) throws Exception {
        jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)",name,encoder.encode("test1234"));
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code='ADMIN'",name);
        return login(name);
    }
    @Test void registrationRejectsWeakPassword() throws Exception {
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json").content("{\"username\":\"weakpass\",\"password\":\"abcdef\"}")).andExpect(status().isBadRequest());
    }
    @Test void registrationRejectsInvalidUsername() throws Exception {
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json").content("{\"username\":\"a b\",\"password\":\"test1234\"}")).andExpect(status().isBadRequest());
    }
    @Test void passwordStoredAsHash() throws Exception {
        register("hashuser");
        String hash=jdbc.queryForObject("SELECT password_hash FROM users WHERE username='hashuser'",String.class);
        assertNotEquals("test1234",hash); assertTrue(encoder.matches("test1234",hash));
    }
    @Test void wrongPasswordRejected() throws Exception {
        register("wrongpassuser");
        mvc.perform(post("/api/login").with(csrf()).param("username","wrongpassuser").param("password","wrong1234")).andExpect(status().isUnauthorized());
    }
    @Test void profileSeparatesRolesAndOperations() throws Exception {
        register("profilecheck");
        mvc.perform(get("/api/me").session(login("profilecheck")))
            .andExpect(jsonPath("$.data.roles",org.hamcrest.Matchers.contains("CREATOR")))
            .andExpect(jsonPath("$.data.permissions",org.hamcrest.Matchers.hasItem("PROJECT_READ")))
            .andExpect(jsonPath("$.data.permissions",org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("ROLE_CREATOR"))))
            .andExpect(jsonPath("$.data.password").doesNotExist())
            .andExpect(jsonPath("$.data.hash").doesNotExist());
    }

    @Test void currentUserHasCreatorAuthorities() throws Exception {
        register("authorityuser");
        mvc.perform(get("/api/me").session(login("authorityuser"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.authorities",org.hamcrest.Matchers.hasItems("ROLE_CREATOR","PROJECT_READ","PROJECT_WRITE")));
    }
    @Test void invalidProjectNameRejected() throws Exception {
        register("invalidproject");
        mvc.perform(post("/api/projects").session(login("invalidproject")).with(csrf()).contentType("application/json")
            .content("{\"name\":\"\",\"description\":\"test\"}")).andExpect(status().isBadRequest());
    }
    @Test void missingProjectRejected() throws Exception {
        register("missingproject");
        mvc.perform(get("/api/projects/999999").session(login("missingproject"))).andExpect(status().isNotFound());
    }
    @Test void roleCrud() throws Exception {
        var admin=admin("rolecrudadmin");
        mvc.perform(post("/api/admin/roles").session(admin).with(csrf()).contentType("application/json")
            .content("{\"code\":\"TEST_ROLE\",\"name\":\"Test\"}")).andExpect(status().isCreated());
        long id=jdbc.queryForObject("SELECT id FROM roles WHERE code='TEST_ROLE'",Long.class);
        mvc.perform(put("/api/admin/roles/"+id).session(admin).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Renamed\"}")).andExpect(status().isNoContent());
        assertEquals("Renamed",jdbc.queryForObject("SELECT name FROM roles WHERE id=?",String.class,id));
        mvc.perform(delete("/api/admin/roles/"+id).session(admin).with(csrf())).andExpect(status().isNoContent());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM roles WHERE id=?",Integer.class,id));
    }
    @Test void builtInAdminRoleProtected() throws Exception {
        var admin=admin("protectedadmin");
        long id=jdbc.queryForObject("SELECT id FROM roles WHERE code='ADMIN'",Long.class);
        mvc.perform(delete("/api/admin/roles/"+id).session(admin).with(csrf())).andExpect(status().isConflict());
    }
    @Test void unknownPermissionRejected() throws Exception {
        var admin=admin("permissionadmin");
        long id=jdbc.queryForObject("SELECT id FROM roles WHERE code='REVIEWER'",Long.class);
        mvc.perform(put("/api/admin/roles/"+id+"/permissions").session(admin).with(csrf()).contentType("application/json")
            .content("{\"ids\":[999999]}")).andExpect(status().isBadRequest());
    }
    @Test void assignedRoleCannotBeDeleted() throws Exception {
        var admin=admin("assignedadmin");
        register("assigneduser");
        jdbc.update("INSERT INTO roles(code,name) VALUES ('ASSIGNED_TEST','Assigned')");
        long id=jdbc.queryForObject("SELECT id FROM roles WHERE code='ASSIGNED_TEST'",Long.class);
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT id,? FROM users WHERE username='assigneduser'",id);
        mvc.perform(delete("/api/admin/roles/"+id).session(admin).with(csrf())).andExpect(status().isConflict());
    }

    @Test void reviewAssignmentAndImmutableRevision() throws Exception {
        register("reviewowner"); register("reviewassigned"); register("reviewother");
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username IN ('reviewassigned','reviewother') AND r.code='REVIEWER'");
        var owner=login("reviewowner"); var reviewer=login("reviewassigned"); var other=login("reviewother");
        long rid=jdbc.queryForObject("SELECT id FROM users WHERE username='reviewassigned'",Long.class);
        var project=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Review project\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(project.getResponse().getContentAsString()).get("data").get("id").asLong();
        String base="/api/projects/"+pid+"/animations";
        var a=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"frameCount\":8,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(a.getResponse().getContentAsString()).get("data").get("id").asLong();
        String route=base+"/"+aid;
        uploadAsset(owner,route,8);
        mvc.perform(get(route+"/timing").session(other)).andExpect(status().isNotFound());
        mvc.perform(post(route+"/timing/advice").session(other).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/projects/reviewers").session(owner)).andExpect(status().isOk());
        mvc.perform(post(route+"/submit").session(owner).with(csrf()).contentType("application/json").content("{\"reviewerId\":"+rid+"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("IN_REVIEW"));
        mvc.perform(get("/api/reviews").session(owner)).andExpect(status().isForbidden());
        mvc.perform(get("/api/reviews").session(reviewer)).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value(aid));
        mvc.perform(get("/api/reviews?status=IN_REVIEW&size=1").session(reviewer))
            .andExpect(jsonPath("$.data[0].id").value(aid));
        for (String query : java.util.List.of("status=APPROVED","size=1&page=1"))
            mvc.perform(get("/api/reviews?"+query).session(reviewer)).andExpect(jsonPath("$.data.length()").value(0));
        for (String query : java.util.List.of("page=-1","size=101","status=DRAFT"))
            mvc.perform(get("/api/reviews?"+query).session(reviewer)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/reviews").session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/reviews/"+aid+"/asset.png").session(reviewer)).andExpect(status().isOk()).andExpect(content().bytes(samplePNG(8)));
        mvc.perform(get("/api/reviews/"+aid+"/asset.png").session(other)).andExpect(status().isNotFound());
        String decision="/api/reviews/"+aid+"/decision";
        mvc.perform(post(decision).session(other).with(csrf()).contentType("application/json").content("{\"approved\":true,\"note\":\"good\"}")).andExpect(status().isNotFound());
        mvc.perform(post(decision).session(reviewer).with(csrf()).contentType("application/json").content("{\"approved\":false,\"note\":\"\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(decision).session(reviewer).with(csrf()).contentType("application/json").content("{\"approved\":true,\"note\":\"good\"}")).andExpect(status().isNoContent());
        mvc.perform(post(decision).session(reviewer).with(csrf()).contentType("application/json").content("{\"approved\":true,\"note\":\"again\"}")).andExpect(status().isConflict());
        mvc.perform(put(route).session(owner).with(csrf()).contentType("application/json").content("{\"name\":\"Changed\",\"frameCount\":9,\"fps\":12}")).andExpect(status().isConflict());
        mvc.perform(delete(route).session(owner).with(csrf())).andExpect(status().isConflict());
        assertEquals(java.util.List.of("SUBMIT","APPROVE"),jdbc.queryForList(
            "SELECT event_action FROM audit_log WHERE animation_id=? ORDER BY id",String.class,aid));
        mvc.perform(get("/api/admin/audit").session(owner)).andExpect(status().isForbidden());
        var v2=mvc.perform(post(route+"/revision").session(owner).with(csrf())).andExpect(status().isCreated()).andExpect(jsonPath("$.data.revision").value(2)).andExpect(jsonPath("$.data.status").value("DRAFT")).andReturn();
        long newId=json.readTree(v2.getResponse().getContentAsString()).get("data").get("id").asLong();
        mvc.perform(get(base+"/"+newId+"/asset.png").session(owner)).andExpect(status().isOk()).andExpect(content().bytes(samplePNG(8)));
        uploadAsset(owner,base+"/"+newId,4);
        mvc.perform(get(route+"/asset.png").session(owner)).andExpect(status().isOk()).andExpect(content().bytes(samplePNG(8)));
        mvc.perform(multipart(route+"/asset").file(new org.springframework.mock.web.MockMultipartFile("file","sheet.png","image/png",samplePNG(4))).session(owner).with(csrf()).param("width","2").param("height","2").param("durations","80")).andExpect(status().isConflict());
        mvc.perform(post(route+"/revision").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(get(route).session(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("APPROVED")).andExpect(jsonPath("$.data.name").value("Idle"));
    }

    @Test void rejectedReviewCanBeRevisedAndDraftRemoved() throws Exception {
        register("rejectowner"); register("rejectreviewer");
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username='rejectreviewer' AND r.code='REVIEWER'");
        var owner=login("rejectowner"); var reviewer=login("rejectreviewer");
        long rid=jdbc.queryForObject("SELECT id FROM users WHERE username='rejectreviewer'",Long.class);
        var project=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Reject project\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(project.getResponse().getContentAsString()).get("data").get("id").asLong();
        String base="/api/projects/"+pid+"/animations";
        var a=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Run\",\"frameCount\":0,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(a.getResponse().getContentAsString()).get("data").get("id").asLong();
        String route=base+"/"+aid;
        mvc.perform(post(route+"/submit").session(owner).with(csrf()).contentType("application/json").content("{\"reviewerId\":"+rid+"}")).andExpect(status().isConflict());
        mvc.perform(put(route).session(owner).with(csrf()).contentType("application/json").content("{\"name\":\"Run\",\"frameCount\":8,\"fps\":12}")).andExpect(status().isOk());
        uploadAsset(owner,route,8);
        mvc.perform(post(route+"/submit").session(owner).with(csrf()).contentType("application/json").content("{\"reviewerId\":999999}")).andExpect(status().isBadRequest());
        mvc.perform(post(route+"/submit").session(owner).with(csrf()).contentType("application/json").content("{\"reviewerId\":"+rid+"}")).andExpect(status().isOk());
        mvc.perform(post("/api/reviews/"+aid+"/decision").session(reviewer).with(csrf()).contentType("application/json").content("{\"approved\":false,\"note\":\"Needs timing fix\"}")).andExpect(status().isNoContent());
        mvc.perform(get(route).session(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REJECTED")).andExpect(jsonPath("$.data.reviewNote").value("Needs timing fix"));
        var next=mvc.perform(post(route+"/revision").session(owner).with(csrf())).andExpect(status().isCreated()).andReturn();
        long newId=json.readTree(next.getResponse().getContentAsString()).get("data").get("id").asLong();
        mvc.perform(delete(base+"/"+newId).session(owner).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post(route+"/revision").session(owner).with(csrf())).andExpect(status().isCreated());
    }

    private byte[] samplePNG(int frames) throws Exception {
        var im=new java.awt.image.BufferedImage(2*frames,2,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for(int n=0;n<frames;n++){im.setRGB(2*n,0,0xff123456);im.setRGB(2*n+1,0,0x80123456);}
        var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(im,"png",out);return out.toByteArray();
    }
    private void uploadAsset(MockHttpSession owner,String route,int frames) throws Exception {
        var png=samplePNG(frames);
        mvc.perform(multipart(route+"/asset").file(new org.springframework.mock.web.MockMultipartFile("file","sheet.png","image/png",png))
            .session(owner).with(csrf()).param("width","2").param("height","2").param("durations",String.join(",",java.util.Collections.nCopies(frames,"80"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.transparent").value(frames*2)).andExpect(jsonPath("$.data.partial").value(frames)).andExpect(jsonPath("$.data.opaque").value(frames));
        mvc.perform(get(route+"/asset.png").session(owner)).andExpect(status().isOk()).andExpect(content().bytes(png));
    }

    @Test void spriteExportKeepsExactPixelsAndTiming() throws Exception {
        register("exportowner"); register("exportother");
        var owner=login("exportowner");var other=login("exportother");
        var p=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json").content("{\"name\":\"Export\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(p.getResponse().getContentAsString()).get("data").get("id").asLong();
        String base="/api/projects/"+pid+"/animations";
        var a=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json").content("{\"name\":\"Idle\",\"frameCount\":4,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(a.getResponse().getContentAsString()).get("data").get("id").asLong();
        String route=base+"/"+aid;
        byte[] png=samplePNG(4);
        mvc.perform(multipart(route+"/asset").file(new org.springframework.mock.web.MockMultipartFile("file","sheet.png","image/png",png)).session(owner).with(csrf()).param("width","2").param("height","2").param("durations","80,160,100,60")).andExpect(status().isOk());
        mvc.perform(get(route+"/export").session(other)).andExpect(status().isNotFound());
        byte[] zipped=mvc.perform(get(route+"/export").session(owner)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var entries=new java.util.HashMap<String,byte[]>();
        try(var zip=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zipped))){
            java.util.zip.ZipEntry entry;while((entry=zip.getNextEntry())!=null)entries.put(entry.getName(),zip.readAllBytes());
        }
        assertEquals(6,entries.size());assertArrayEquals(png,entries.get("sheet.png"));
        var manifest=json.readTree(entries.get("animation.json"));assertEquals(160,manifest.get("frames").get(1).get("duration_ms").asInt());
        var frame=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(entries.get("frames/001.png")));
        assertEquals(0xff123456,frame.getRGB(0,0));assertEquals(0x80123456,frame.getRGB(1,0));assertEquals(0,frame.getRGB(0,1)>>>24);
    }

    @Test void processingJobsPreserveAlphaAndRejectStaleApply() throws Exception {
        register("jobowner");register("jobother");var owner=login("jobowner");var other=login("jobother");
        var p=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json").content("{\"name\":\"Jobs\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(p.getResponse().getContentAsString()).get("data").get("id").asLong();
        String base="/api/projects/"+pid+"/animations";
        var a=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json").content("{\"name\":\"Idle\",\"frameCount\":4,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(a.getResponse().getContentAsString()).get("data").get("id").asLong();String route=base+"/"+aid;
        uploadAsset(owner,route,4);
        String jobs=route+"/jobs";
        var q=mvc.perform(post(jobs).session(owner).with(csrf()).contentType("application/json").content("{\"step\":32}")).andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("QUEUED")).andReturn();
        long jid=json.readTree(q.getResponse().getContentAsString()).get("data").get("id").asLong();String job=jobs+"/"+jid;
        mvc.perform(get(jobs).session(other)).andExpect(status().isNotFound());
        markOld("animations",aid);
        uploadAsset(owner,route,3);
        assertUpdated("animations",aid);
        markOld("animations",aid);
        markOld("generation_jobs",jid);
        mvc.perform(get(job+"/source.png").session(owner)).andExpect(content().bytes(samplePNG(4)));
        mvc.perform(get(job+"/source.png").session(other)).andExpect(status().isNotFound());
        mvc.perform(post(job+"/run").session(owner).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("SUCCEEDED"));
        assertUpdated("generation_jobs",jid);
        assertEquals(OLD,timestamp("animations","updated_at",aid));
        byte[] png=mvc.perform(get(job+"/result.png").session(owner)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var img=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        assertEquals(8,img.getWidth());assertEquals(0xff204060,img.getRGB(0,0));assertEquals(0x80204060,img.getRGB(1,0));assertEquals(0,img.getRGB(0,1)>>>24);
        mvc.perform(post(job+"/apply").session(owner).with(csrf())).andExpect(status().isConflict());
        assertEquals(OLD,timestamp("animations","updated_at",aid));
        mvc.perform(get(route+"/asset.png").session(owner)).andExpect(content().bytes(samplePNG(3)));
        mvc.perform(post(job+"/run").session(owner).with(csrf())).andExpect(status().isConflict());
        var q2=mvc.perform(post(jobs).session(owner).with(csrf()).contentType("application/json").content("{\"step\":32}")).andExpect(status().isCreated()).andReturn();
        long jid2=json.readTree(q2.getResponse().getContentAsString()).get("data").get("id").asLong();
        mvc.perform(post(jobs+"/"+jid2+"/run").session(owner).with(csrf())).andExpect(jsonPath("$.data.status").value("SUCCEEDED"));
        mvc.perform(post(jobs+"/"+jid2+"/apply").session(owner).with(csrf())).andExpect(status().isNoContent());
        assertUpdated("animations",aid);
        byte[] actual=mvc.perform(get(route+"/asset.png").session(owner)).andReturn().getResponse().getContentAsByteArray();
        assertEquals(0xff204060,javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(actual)).getRGB(0,0));
    }

    @Test void changedOrderedDurationsInvalidateJobEvenWhenImageAndTotalMatch() throws Exception {
        register("timingowner");
        var owner=login("timingowner");
        var p=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Timing\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(p.getResponse().getContentAsString()).get("data").get("id").asLong();
        String base="/api/projects/"+pid+"/animations";
        var a=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"frameCount\":4,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(a.getResponse().getContentAsString()).get("data").get("id").asLong();
        String route=base+"/"+aid;
        byte[] png=samplePNG(4);
        timingAsset(owner,route,png,"80,160,100,60");
        mvc.perform(get(route+"/timing").session(owner)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalMs").value(400))
            .andExpect(jsonPath("$.data.firstLongestFrame").value(2));
        mvc.perform(post(route+"/timing/advice").session(owner).with(csrf()))
            .andExpect(status().isServiceUnavailable());
        String oldJob=queueTimingJob(owner,route);
        jdbc.update("UPDATE animation_assets SET created_at=?,updated_at=? WHERE animation_id=?", OLD, OLD, aid);
        // Same PNG, layout and 400 ms total; only the order-specific durations change.
        timingAsset(owner,route,png,"80,120,140,60");
        assertEquals(1, jdbc.queryForObject("""
            SELECT COUNT(*) FROM animation_assets
            WHERE animation_id=? AND created_at=? AND updated_at>?
            """, Integer.class, aid, OLD, OLD));
        markOld("animations",aid);
        mvc.perform(post(oldJob+"/run").session(owner).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));
        mvc.perform(get(oldJob+"/source.png").session(owner)).andExpect(status().isOk()).andExpect(content().bytes(png));
        mvc.perform(get(oldJob+"/result.png").session(owner)).andExpect(status().isOk());
        mvc.perform(post(oldJob+"/apply").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(get(route+"/asset.png").session(owner)).andExpect(content().bytes(png));
        assertEquals(OLD,timestamp("animations","updated_at",aid));
        String freshJob=queueTimingJob(owner,route);
        mvc.perform(post(freshJob+"/run").session(owner).with(csrf())).andExpect(status().isOk());
        var processed=mvc.perform(get(freshJob+"/result.png").session(owner)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        mvc.perform(post(freshJob+"/apply").session(owner).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(route+"/asset.png").session(owner)).andExpect(content().bytes(processed));
        assertUpdated("animations",aid);
        assertEquals("80,120,140,60",jdbc.queryForObject(
            "SELECT durations FROM animation_assets WHERE animation_id=?",String.class,aid));
    }

    private void timingAsset(MockHttpSession owner,String route,byte[] png,String durations) throws Exception {
        mvc.perform(multipart(route+"/asset").file(new org.springframework.mock.web.MockMultipartFile("file","sheet.png","image/png",png))
            .session(owner).with(csrf()).param("width","2").param("height","2").param("durations",durations))
            .andExpect(status().isOk());
    }

    private String queueTimingJob(MockHttpSession owner,String route) throws Exception {
        String jobs=route+"/jobs";
        var result=mvc.perform(post(jobs).session(owner).with(csrf()).contentType("application/json")
            .content("{\"step\":32}")).andExpect(status().isCreated()).andReturn();
        return jobs+"/"+json.readTree(result.getResponse().getContentAsString()).get("data").get("id").asLong();
    }

    @Test void validationErrorsDoNotEchoCredentials() throws Exception {
        var invalid = mvc.perform(post("/api/register").with(csrf()).contentType("application/json")
            .content("{\"username\":\"errorcase\",\"password\":\"PrivateTestPhrase\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.fields.password").value("Invalid value")).andReturn();
        assertFalse(invalid.getResponse().getContentAsString().contains("PrivateTestPhrase"));
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json").content("{"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
    @Test void accessAndLoginFailuresHaveConsistentSafeResponses() throws Exception {
        register("errorlogin");
        var bad = mvc.perform(post("/api/login").with(csrf()).param("username","errorlogin").param("password","incorrect123"))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS")).andReturn();
        var missing = mvc.perform(post("/api/login").with(csrf()).param("username","nonexistent").param("password","incorrect123"))
            .andExpect(status().isUnauthorized()).andReturn();
        assertEquals(bad.getResponse().getContentAsString(),missing.getResponse().getContentAsString());
        mvc.perform(get("/api/projects")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        mvc.perform(get("/api/admin/users").session(login("errorlogin"))).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json")
            .content("{\"username\":\"errorlogin\",\"password\":\"test1234\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test void projectSearchAndPaginationAreOwnerScoped() throws Exception {
        register("pageowner"); register("pageother");
        var owner=login("pageowner"); var other=login("pageother");
        for(String name:java.util.List.of("Pixel A","Pixel B","Other","Pixel % literal")) {
            mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(java.util.Map.of("name",name,"description","动作")))).andExpect(status().isCreated());
        }
        mvc.perform(post("/api/projects").session(other).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Pixel private\",\"description\":\"secret\"}")).andExpect(status().isCreated());
        mvc.perform(get("/api/projects/page").session(owner).param("q","pixel").param("size","2"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
            .andExpect(jsonPath("$.data.items.length()").value(2)).andExpect(jsonPath("$.data.items[0].name").value("Pixel % literal"));
        mvc.perform(get("/api/projects/page").session(owner).param("q","pixel").param("size","2").param("page","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1)).andExpect(jsonPath("$.data.items[0].name").value("Pixel A"));
        mvc.perform(get("/api/projects/page").session(owner).param("q","%"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/api/projects/page").session(owner).param("q","动作"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(4));
        mvc.perform(get("/api/projects/page").session(other).param("q","动作"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/projects/page").session(owner).param("size","51")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/projects/page").session(owner).param("page","-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/projects/page").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(4));
    }

    @Test void godotExportPreservesAtlasAndNonUniformTiming() throws Exception {
        register("godotowner");register("godotother");
        var owner=login("godotowner");var other=login("godotother");
        var project=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Godot fixture\",\"description\":\"Synthetic PNG\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(project.getResponse().getContentAsString()).get("data").get("id").asLong();
        var base="/api/projects/"+pid+"/animations";
        var animation=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"frameCount\":4,\"fps\":10}")).andExpect(status().isCreated()).andReturn();
        var route=base+"/"+json.readTree(animation.getResponse().getContentAsString()).get("data").get("id").asLong();
        byte[] original=samplePNG(4);
        mvc.perform(multipart(route+"/asset").file(new org.springframework.mock.web.MockMultipartFile("file","sheet.png","image/png",original))
            .session(owner).with(csrf()).param("width","2").param("height","2").param("durations","80,160,100,60")).andExpect(status().isOk());
        mvc.perform(get(route+"/export/godot").session(other)).andExpect(status().isNotFound());
        byte[] zip=mvc.perform(get(route+"/export/godot").session(owner)).andExpect(status().isOk())
            .andExpect(content().contentType("application/zip")).andReturn().getResponse().getContentAsByteArray();
        try(var in=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))){
            assertEquals("sheet.png",in.getNextEntry().getName());
            assertArrayEquals(original,in.readAllBytes());
            assertEquals("sprite_frames.tres",in.getNextEntry().getName());
            var tres=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(tres.contains("region = Rect2(6, 0, 2, 2)"));
            assertTrue(tres.contains("\"speed\": 10.0"));
            assertTrue(tres.indexOf("0.800")<tres.indexOf("1.600"));
            for (String timing : java.util.List.of("0.800","1.600","1.000","0.600"))
                assertTrue(tres.contains("\"duration\": "+timing));
            assertNull(in.getNextEntry());
        }
        String output=System.getenv("PIXEL_GODOT_SMOKE_ZIP");
        if(output!=null)java.nio.file.Files.write(java.nio.file.Path.of(output),zip);
    }

    @Test void taskCancellationAndRetryPreserveSnapshotsAndAccess() throws Exception {
        register("cancelowner");register("cancelother");
        var owner=login("cancelowner");var other=login("cancelother");
        var p=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Job lifecycle\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(p.getResponse().getContentAsString()).get("data").get("id").asLong();
        String base="/api/projects/"+pid+"/animations";
        var a=mvc.perform(post(base).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"frameCount\":4,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        String route=base+"/"+json.readTree(a.getResponse().getContentAsString()).get("data").get("id").asLong();
        uploadAsset(owner,route,4);
        var queued=mvc.perform(post(route+"/jobs").session(owner).with(csrf()).contentType("application/json")
            .content("{\"step\":32}")).andExpect(status().isCreated()).andReturn();
        long id=json.readTree(queued.getResponse().getContentAsString()).get("data").get("id").asLong();
        String job=route+"/jobs/"+id;
        mvc.perform(post(job+"/cancel").session(other).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(job+"/retry").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post(job+"/cancel").session(owner).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mvc.perform(post(job+"/run").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post(job+"/retry").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(get(job+"/source.png").session(owner)).andExpect(content().bytes(samplePNG(4)));
        var failed=mvc.perform(post(route+"/jobs").session(owner).with(csrf()).contentType("application/json")
            .content("{\"step\":16}")).andExpect(status().isCreated()).andReturn();
        long failedId=json.readTree(failed.getResponse().getContentAsString()).get("data").get("id").asLong();
        String retry=route+"/jobs/"+failedId;
        // Simulate the persisted terminal state left by restart recovery.
        jdbc.update("UPDATE generation_jobs SET status='FAILED',error_summary='Processing interrupted' WHERE id=?",failedId);
        uploadAsset(owner,route,3);
        mvc.perform(post(retry+"/retry").session(other).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(retry+"/retry").session(owner).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("QUEUED")).andExpect(jsonPath("$.data.errorSummary").doesNotExist());
        mvc.perform(get(retry+"/source.png").session(owner)).andExpect(content().bytes(samplePNG(4)));
        mvc.perform(post(retry+"/run").session(owner).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("SUCCEEDED"));
        mvc.perform(post(retry+"/cancel").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post(retry+"/apply").session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(get(route+"/asset.png").session(owner)).andExpect(content().bytes(samplePNG(3)));
    }

    @Test void jsonEnvelopePreservesObjectsArraysAndErrors() throws Exception {
        register("envelopetest");
        var session = login("envelopetest");
        mvc.perform(get("/api/csrf")).andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("OK")).andExpect(jsonPath("$.message").value(""))
            .andExpect(jsonPath("$.data.token").isNotEmpty());
        mvc.perform(get("/api/projects").session(session)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isArray()).andExpect(jsonPath("$.code").value("OK"));
        mvc.perform(get("/api/admin/users").session(session)).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test void writeWithoutDeleteCannotRemoveOwnedProject() throws Exception {
        register("nodeleteuser");
        jdbc.update("INSERT INTO roles(code,name) VALUES ('EDITOR_ONLY','Editor only')");
        jdbc.update("""
            INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r
            CROSS JOIN permissions p WHERE r.code='EDITOR_ONLY' AND p.code IN ('PROJECT_READ','PROJECT_WRITE')
            """);
        jdbc.update("""
            UPDATE user_roles SET role_id=(SELECT id FROM roles WHERE code='EDITOR_ONLY')
            WHERE user_id=(SELECT id FROM users WHERE username='nodeleteuser')
            """);
        var editor = login("nodeleteuser");
        var response = mvc.perform(post("/api/projects").with(csrf()).session(editor)
            .contentType("application/json").content("{\"name\":\"Editable\",\"description\":\"\"}"))
            .andExpect(status().isCreated()).andReturn().getResponse();
        String url = "/api/projects/" + json.readTree(response.getContentAsString()).at("/data/id").asLong();
        mvc.perform(delete(url).session(editor).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(url).session(editor)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("Editable"));
        jdbc.update("""
            INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r
            CROSS JOIN permissions p WHERE r.code='EDITOR_ONLY' AND p.code='PROJECT_DELETE'
            """);
        mvc.perform(delete(url).session(login("nodeleteuser")).with(csrf()))
            .andExpect(status().isNoContent()).andExpect(content().string(""));
    }

    @Test void internalErrorsDoNotExposeTechnicalDetails() throws Exception {
        var response = new ApiErrors().unexpected(new IllegalStateException("sensitive diagnostic"));
        assertEquals(500, response.getStatusCode().value());
        assertEquals("INTERNAL_SERVER_ERROR", response.getBody().code());
        assertFalse(json.writeValueAsString(response.getBody()).contains("sensitive diagnostic"));
        assertNull(response.getBody().data());
    }
}
