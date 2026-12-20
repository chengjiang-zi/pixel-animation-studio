package cn.pixelstudio;

import jakarta.servlet.http.HttpSession;
import jakarta.websocket.Session;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;

@Component
class LiveHub {
    enum Change {
        REVIEW("ANIMATION_REVIEW","{\"type\":\"review\"}"),
        ANIMATION("PROJECT_READ","{\"type\":\"animation\"}");

        final String permission;
        final String json;
        Change(String permission,String json){this.permission=permission;this.json=json;}
    }
    record Changed(long animationId,Change type){}
    record Login(HttpSession session,Authentication auth,PixelPrincipal user){
        boolean current(){
            try {
                return session.getAttribute(SPRING_SECURITY_CONTEXT_KEY) instanceof SecurityContext context
                    && context.getAuthentication()==auth && auth.isAuthenticated() && auth.getPrincipal()==user;
            } catch(IllegalStateException expired){
                return false;
            }
        }
    }

    private final ConcurrentHashMap<Session,Login> clients=new ConcurrentHashMap<>();
    private final AccountRepository accounts;
    private final LiveRepository repository;

    LiveHub(AccountRepository accounts,LiveRepository repository){this.accounts=accounts;this.repository=repository;}

    boolean allowed(Login login,Change type){
        if(!login.current())return false;
        var user=login.user();
        if(!accounts.active(user.accountId(),user.getUsername()))return false;
        var permissions=accounts.permissions(user.accountId());
        return login.auth().getAuthorities().stream().anyMatch(a->
            (type==null ? Change.REVIEW.permission.equals(a.getAuthority()) || Change.ANIMATION.permission.equals(a.getAuthority())
                        : type.permission.equals(a.getAuthority())) && permissions.contains(a.getAuthority()))
            && login.current();
    }

    void connect(Session socket,Login login){
        clients.put(socket,login);
        if(!socket.isOpen()||!login.current())disconnect(socket);
    }

    void disconnect(Session socket){
        clients.remove(socket);
        try {
            if(socket.isOpen())socket.close();
        } catch(IOException|IllegalStateException ignored){}
    }

    @TransactionalEventListener
    public void committed(Changed event){
        if(clients.isEmpty())return;
        var target=event.type()==Change.REVIEW
            ? repository.reviewerId(event.animationId())
            : repository.ownerId(event.animationId());
        target.ifPresent(recipient->{
            clients.forEach((socket,login)->{
                if(login.user().accountId()!=recipient)return;
                try {
                    if(!socket.isOpen()||!allowed(login,event.type())){
                        disconnect(socket);
                        return;
                    }
                    socket.getAsyncRemote().sendText(event.type().json,result->{
                        if(!result.isOK())disconnect(socket);
                    });
                } catch(RuntimeException failure){
                    disconnect(socket);
                }
            });
        });
    }
}
