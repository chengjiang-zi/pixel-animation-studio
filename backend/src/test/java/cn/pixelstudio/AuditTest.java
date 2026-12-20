package cn.pixelstudio;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:audit_test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class AuditTest {
    @Autowired MockMvc mvc;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transactions;
    @Autowired AuditService audit;
    @MockitoBean AccountService accounts;

    private RequestPostProcessor as(String authority){
        var principal=mock(PixelPrincipal.class);
        when(accounts.active(principal)).thenReturn(true);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,
            AuthorityUtils.createAuthorityList(authority)));
    }

    @Test void requiresBusinessTransaction(){
        var event=new AuditEvent("owner","SUBMIT",21);
        assertThrows(IllegalTransactionStateException.class,()->events.publishEvent(event));
        transactions.executeWithoutResult(status->{
            events.publishEvent(event);
            assertEquals(1,audit.page("",0,12).total());
            status.setRollbackOnly();
        });
        assertEquals(0,audit.page("",0,12).total());
    }

    @Test @Transactional void adminCanFilterAndPageNewestFirst() throws Exception {
        events.publishEvent(new AuditEvent("owner","SUBMIT",21));
        events.publishEvent(new AuditEvent("reviewer","APPROVE",21));
        events.publishEvent(new AuditEvent("owner","SUBMIT",22));
        String path="/api/admin/audit";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).with(as("ANIMATION_REVIEW"))).andExpect(status().isForbidden());
        var admin=as("RBAC_ADMIN");
        mvc.perform(get(path).with(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(3))
            .andExpect(jsonPath("$.data.items[0].animationId").value(22))
            .andExpect(jsonPath("$.data.items[0].createdAt").isNotEmpty());
        mvc.perform(get(path).with(admin).param("action","SUBMIT").param("page","1").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.actions.length()").value(2))
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].actor").value("owner"))
            .andExpect(jsonPath("$.data.items[0].action").value("SUBMIT"))
            .andExpect(jsonPath("$.data.items[0].animationId").value(21));
        mvc.perform(get(path).with(admin).param("size","51")).andExpect(status().isBadRequest());
        mvc.perform(get(path).with(admin).param("page","-1")).andExpect(status().isBadRequest());
    }
}
