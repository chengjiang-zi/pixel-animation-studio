package cn.pixelstudio;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class AnimationService {
    private final AnimationRepository repository;
    private final ProjectService projects;
    AnimationService(AnimationRepository repository,ProjectService projects) {
        this.repository = repository;
        this.projects = projects;
    }

    public record Animation(long id,long projectId,String name,int revision,int frameCount,int fps,String status,Long reviewerId,String reviewNote) {}

    public record AnimationPage(List<Animation> items,long total,int page,int size) {}

    public List<Animation> list(String user,long projectId) {
        projects.get(user,projectId);
        return repository.list(projectId);
    }

    @Transactional(readOnly=true)
    public AnimationPage page(String user,long projectId,String query,int page,int size) {
        if (page<0 || size<1 || size>50 || query.length()>120 || (long)page*size>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page, size or search query");
        projects.get(user,projectId);
        String q = query.trim();
        long total = repository.count(projectId,q);
        var items = repository.page(projectId,q,size,page*size);
        return new AnimationPage(items,total,page,size);
    }

    public Animation get(String user,long projectId,long id) {
        projects.get(user,projectId);
        return repository.find(projectId,id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    public Animation create(String user,long projectId,String name,int frameCount,int fps) {
        projects.get(user,projectId);
        return get(user,projectId,repository.insert(projectId,name,frameCount,fps));
    }

    @Transactional
    public Animation update(String user,long projectId,long id,String name,int frameCount,int fps) {
        get(user,projectId,id);
        repository.lock(projectId,id);
        if (repository.hasAsset(id)) frameCount = get(user,projectId,id).frameCount();
        if (!repository.updateDraft(projectId,id,name,frameCount,fps))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Only drafts can be edited");
        return get(user,projectId,id);
    }

    @Transactional
    public void delete(String user,long projectId,long id) {
        get(user,projectId,id);
        try {
            repository.lock(projectId,id);
            if (!repository.deleteDraft(projectId,id))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Only drafts can be deleted");
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Animation has generation records");
        }
    }
}
