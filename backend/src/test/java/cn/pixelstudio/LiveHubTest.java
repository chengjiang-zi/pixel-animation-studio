package cn.pixelstudio;

import jakarta.websocket.RemoteEndpoint;
import jakarta.websocket.SendHandler;
import jakarta.websocket.Session;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;

class LiveHubTest {
    private final AccountRepository accounts=mock(AccountRepository.class);
    private final LiveRepository repository=mock(LiveRepository.class);
    private final LiveHub hub=new LiveHub(accounts,repository);
    private final LiveHub.Changed review=new LiveHub.Changed(42,LiveHub.Change.REVIEW);

    private LiveHub.Login login(long id){
        var user=mock(PixelPrincipal.class);
        when(user.accountId()).thenReturn(id);
        when(user.getUsername()).thenReturn("user"+id);
        var auth=mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(user);
        when(auth.isAuthenticated()).thenReturn(true);
        doReturn(AuthorityUtils.createAuthorityList("ANIMATION_REVIEW","PROJECT_READ")).when(auth).getAuthorities();
        var session=new MockHttpSession();
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY,new SecurityContextImpl(auth));
        when(accounts.active(id,"user"+id)).thenReturn(true);
        when(accounts.permissions(id)).thenReturn(List.of("ANIMATION_REVIEW","PROJECT_READ"));
        return new LiveHub.Login(session,auth,user);
    }

    private RemoteEndpoint.Async connect(LiveHub.Login login){
        var socket=mock(Session.class);
        var remote=mock(RemoteEndpoint.Async.class);
        when(socket.getAsyncRemote()).thenReturn(remote);
        when(socket.isOpen()).thenReturn(true);
        hub.connect(socket,login);
        return remote;
    }

    @Test void originAndSessionRequired() throws Exception {
        var request=new MockHttpServletRequest("GET","/api/live");
        var response=new MockHttpServletResponse();
        var controller=new LiveController(hub);
        assertFalse(LiveController.sameOrigin(request));
        for(String origin:List.of("null","https://localhost","http://localhost:81","http://localhost.example")){
            request.removeHeader("Origin");
            request.addHeader("Origin",origin);
            assertFalse(LiveController.sameOrigin(request));
        }
        request.removeHeader("Origin");
        request.addHeader("Origin","http://localhost");
        assertTrue(LiveController.sameOrigin(request));
        controller.open(request,response);
        assertEquals(403,response.getStatus());
        var login=login(7);
        request.setSession(login.session());
        request.setUserPrincipal(login(8).auth());
        response.reset();
        controller.open(request,response);
        assertEquals(403,response.getStatus());
        request.setUserPrincipal(login.auth());
        request.addHeader("Origin","http://localhost");
        assertFalse(LiveController.sameOrigin(request));
    }

    @Test void logoutRevocationAndDisableStopDelivery(){
        when(repository.reviewerId(42)).thenReturn(Optional.of(7L));
        var expired=login(7);
        var first=connect(expired);
        expired.session().invalidate();
        hub.committed(review);
        var second=connect(login(7));
        when(accounts.permissions(7)).thenReturn(List.of("PROJECT_READ"));
        hub.committed(review);
        var third=connect(login(7));
        when(accounts.active(7,"user7")).thenReturn(false);
        hub.committed(review);
        verifyNoInteractions(first,second,third);
    }

    @Test void missingRecipientsSkipDelivery(){
        var remote=connect(login(7));
        when(repository.reviewerId(42)).thenReturn(Optional.empty());
        when(repository.ownerId(42)).thenReturn(Optional.empty());
        hub.committed(review);
        hub.committed(new LiveHub.Changed(42,LiveHub.Change.ANIMATION));
        verifyNoInteractions(remote);
    }

    @Test void onlyCommittedChangesReachTheirRecipient(){
        var reviewer=connect(login(7));
        var owner=connect(login(8));
        when(repository.reviewerId(42)).thenReturn(Optional.of(7L));
        when(repository.ownerId(42)).thenReturn(Optional.of(8L));
        try(var context=new AnnotationConfigApplicationContext()){
            context.registerBean(TransactionalEventListenerFactory.class);
            context.registerBean(LiveHub.class,()->hub);
            context.refresh();
            context.publishEvent(review);
            for(int status:List.of(TransactionSynchronization.STATUS_ROLLED_BACK,TransactionSynchronization.STATUS_COMMITTED)){
                TransactionSynchronizationManager.initSynchronization();
                TransactionSynchronizationManager.setActualTransactionActive(true);
                try {
                    context.publishEvent(review);
                    context.publishEvent(new LiveHub.Changed(42,LiveHub.Change.ANIMATION));
                    verifyNoInteractions(reviewer,owner);
                    TransactionSynchronizationManager.getSynchronizations().forEach(s->s.afterCompletion(status));
                } finally {
                    TransactionSynchronizationManager.clear();
                }
            }
        }
        verify(reviewer).sendText(eq("{\"type\":\"review\"}"),any(SendHandler.class));
        verify(owner).sendText(eq("{\"type\":\"animation\"}"),any(SendHandler.class));
        verifyNoMoreInteractions(reviewer,owner);
    }
}
