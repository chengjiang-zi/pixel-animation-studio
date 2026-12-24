package cn.pixelstudio;

import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuditService {
    private final AuditRepository repository;
    AuditService(AuditRepository repository){this.repository=repository;}

    @EventListener
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordEvent(AuditEvent event){
        repository.insert(event);
    }

    @Transactional(readOnly=true)
    public AuditRepository.Page page(String action,int page,int size){
        if(page<0 || size<1 || size>50 || (long)page*size>Integer.MAX_VALUE || action.length()>80)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page, size or action");
        return repository.page(action.trim(),page,size);
    }
}
