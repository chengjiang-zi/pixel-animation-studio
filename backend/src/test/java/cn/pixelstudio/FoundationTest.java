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

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:pixeltest;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class FoundationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    private void register(String name) throws Exception {
        mvc.perform(post("/api/register").with(csrf()).contentType("application/json")
            .content(json.writeValueAsString(java.util.Map.of("username",name,"password","test1234")))).andExpect(status().isCreated());
    }
    private MockHttpSession login(String name) throws Exception {
        var result=mvc.perform(post("/api/login").with(csrf()).param("username",name).param("password","test1234"))
            .andExpect(status().isNoContent()).andReturn();
        return (MockHttpSession)result.getRequest().getSession(false);
    }
    @Test void healthIsPublic() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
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
        long id=json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/projects/"+id).session(alice)).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Idle"));
        mvc.perform(get("/api/projects/"+id).session(bob)).andExpect(status().isNotFound());
        mvc.perform(put("/api/projects/"+id).session(alice).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Run\",\"description\":\"Updated\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Run"));
        mvc.perform(delete("/api/projects/"+id).session(bob).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/projects/"+id).session(alice).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/projects/"+id).session(alice)).andExpect(status().isNotFound());
    }
    @Test void logoutInvalidatesSession() throws Exception {
        register("logoutuser"); var session=login("logoutuser");
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.username").value("logoutuser"));
        mvc.perform(post("/api/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }
    @Test void animationCrudAndOwnerIsolation() throws Exception {
        register("animationowner"); register("animationother");
        var owner=login("animationowner"); var other=login("animationother");
        var project=mvc.perform(post("/api/projects").session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Sprite project\",\"description\":\"Test\"}")).andExpect(status().isCreated()).andReturn();
        long pid=json.readTree(project.getResponse().getContentAsString()).get("id").asLong();
        String route="/api/projects/"+pid+"/animations";
        var animation=mvc.perform(post(route).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Idle\",\"frameCount\":8,\"fps\":12}")).andExpect(status().isCreated()).andReturn();
        long aid=json.readTree(animation.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get(route).session(owner)).andExpect(status().isOk()).andExpect(jsonPath("$[0].frameCount").value(8));
        mvc.perform(get(route+"/"+aid).session(other)).andExpect(status().isNotFound());
        mvc.perform(put(route+"/"+aid).session(owner).with(csrf()).contentType("application/json")
            .content("{\"name\":\"Run\",\"frameCount\":10,\"fps\":20}")).andExpect(status().isOk()).andExpect(jsonPath("$.fps").value(20));
        mvc.perform(delete("/api/projects/"+pid).session(owner).with(csrf())).andExpect(status().isConflict());
        mvc.perform(delete(route+"/"+aid).session(other).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete(route+"/"+aid).session(owner).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/projects/"+pid).session(owner).with(csrf())).andExpect(status().isNoContent());
    }
}

