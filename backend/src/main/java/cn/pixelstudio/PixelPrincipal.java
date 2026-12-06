package cn.pixelstudio;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.authority.AuthorityUtils;

final class PixelPrincipal extends User {
    private static final long serialVersionUID=1L;
    private final long accountId;
    PixelPrincipal(long accountId,String username,String hash,boolean enabled,String[] authorities){
        super(username,hash,enabled,true,true,true,AuthorityUtils.createAuthorityList(authorities));this.accountId=accountId;
    }
    long accountId(){return accountId;}
}
