package cn.pixelstudio;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.websocket.*;
import jakarta.websocket.server.ServerContainer;
import jakarta.websocket.server.ServerEndpointConfig;
import java.net.URI;
import java.util.Collections;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class LiveController {
    private final LiveHub hub;
    LiveController(LiveHub hub){this.hub=hub;}

    static boolean sameOrigin(HttpServletRequest request){
        var headers=Collections.list(request.getHeaders("Origin"));
        if(headers.size()!=1)return false;
        try {
            URI origin=URI.create(headers.get(0));
            String scheme=request.isSecure()?"https":"http";
            int port=origin.getPort()<0?(request.isSecure()?443:80):origin.getPort();
            return scheme.equalsIgnoreCase(origin.getScheme()) && request.getServerName().equalsIgnoreCase(origin.getHost())
                && request.getServerPort()==port && origin.getRawUserInfo()==null && "".equals(origin.getRawPath())
                && origin.getRawQuery()==null && origin.getRawFragment()==null;
        } catch(IllegalArgumentException invalid){
            return false;
        }
    }

    // Upgrade only through Spring MVC, after the existing security filter chain.
    @GetMapping("/api/live")
    void open(HttpServletRequest request,HttpServletResponse response) throws Exception {
        var session=request.getSession(false);
        if(session==null || !(request.getUserPrincipal() instanceof Authentication auth)
                || !(auth.getPrincipal() instanceof PixelPrincipal user) || !sameOrigin(request)){
            response.setStatus(403);
            return;
        }
        var login=new LiveHub.Login(session,auth,user);
        if(!hub.allowed(login,null)){
            response.setStatus(403);
            return;
        }
        if(!"GET".equals(request.getMethod()) || !"websocket".equalsIgnoreCase(request.getHeader("Upgrade"))
                || !"13".equals(request.getHeader("Sec-WebSocket-Version")) || request.getHeader("Sec-WebSocket-Key")==null){
            response.setStatus(400);
            return;
        }
        if(!(request.getServletContext().getAttribute(ServerContainer.class.getName()) instanceof ServerContainer container)){
            response.setStatus(503);
            return;
        }
        var config=ServerEndpointConfig.Builder.create(LiveEndpoint.class,"/api/live")
            .configurator(new ServerEndpointConfig.Configurator(){
                @Override public <T> T getEndpointInstance(Class<T> type){
                    return type.cast(new LiveEndpoint(hub,login));
                }
            }).build();
        container.upgradeHttpToWebSocket(request,response,config,Map.of());
    }

    public static final class LiveEndpoint extends Endpoint {
        private final LiveHub hub;
        private final LiveHub.Login login;
        LiveEndpoint(LiveHub hub,LiveHub.Login login){this.hub=hub;this.login=login;}
        @Override public void onOpen(Session socket,EndpointConfig config){
            socket.getAsyncRemote().setSendTimeout(5000);
            hub.connect(socket,login);
        }
        @Override public void onClose(Session socket,CloseReason reason){hub.disconnect(socket);}
        @Override public void onError(Session socket,Throwable error){hub.disconnect(socket);}
    }
}
