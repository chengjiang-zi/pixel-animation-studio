package cn.pixelstudio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.sql.Connection;
import java.sql.DriverManager;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AnimationPageTest {
    private static final String URL = "/api/projects/10/animations";
    private Connection connection;
    private MockMvc mvc;

    @BeforeEach
    void setup() throws Exception {
        connection = DriverManager.getConnection("jdbc:h2:mem:;MODE=MySQL");
        var jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection,true));
        jdbc.execute("CREATE TABLE users(id BIGINT,username VARCHAR(30))");
        jdbc.execute("CREATE TABLE projects(id BIGINT,owner_id BIGINT,name VARCHAR(120),description VARCHAR(500))");
        jdbc.execute("CREATE TABLE animations(id BIGINT,project_id BIGINT,name VARCHAR(120),revision INT,frame_count INT,fps INT,status VARCHAR(20),reviewer_id BIGINT,review_note VARCHAR(500))");
        jdbc.update("INSERT INTO users VALUES (1,'alice'),(2,'bob')");
        jdbc.update("INSERT INTO projects VALUES (10,1,'A',''),(20,2,'B','')");
        jdbc.update("INSERT INTO animations(id,project_id,name) VALUES (1,10,'Run%_A'),(2,10,'RunXY'),(3,10,'RUN%_B'),(4,20,'Run%_C')");
        var projects = new ProjectService(new ProjectRepository(jdbc));
        var service = new AnimationService(new AnimationRepository(jdbc),projects);
        mvc = MockMvcBuilders.standaloneSetup(new AnimationController(service))
            .setControllerAdvice(new ApiResponses(),new ApiErrors()).build();
    }

    @AfterEach
    void close() throws Exception {
        if (connection!=null) connection.close();
    }

    @Test
    void defaultsAndLegacyList() throws Exception {
        mvc.perform(get(URL+"/page").principal(() -> "alice"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
            .andExpect(jsonPath("$.data.page").value(0)).andExpect(jsonPath("$.data.size").value(12))
            .andExpect(jsonPath("$.data.items[0].id").value(3));
        mvc.perform(get(URL).principal(() -> "alice"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(3));
    }

    @Test
    void literalSearchAndOffset() throws Exception {
        mvc.perform(get(URL+"/page").principal(() -> "alice")
                .param("q"," run%_ ").param("page","1").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].id").value(1));
    }

    @Test
    void hidesOtherOwnersProjects() throws Exception {
        mvc.perform(get(URL+"/page").principal(() -> "bob")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidParameters() throws Exception {
        for (String[] pair : new String[][]{{"page","-1"},{"page","2147483647"},{"page","abc"},
                {"size","0"},{"size","51"},{"q","x".repeat(121)}}) {
            mvc.perform(get(URL+"/page").principal(() -> "alice").param(pair[0],pair[1]))
                .andExpect(status().isBadRequest());
        }
    }
}
