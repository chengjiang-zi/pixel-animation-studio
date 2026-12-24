package cn.pixelstudio;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class ProjectService {
    private final ProjectRepository repository;
    ProjectService(ProjectRepository repository) { this.repository = repository; }

    public record Project(long id,String name,String description) {}
    public record ProjectPage(List<Project> items,long total,int page,int size) {}

    public List<Project> list(String username) {
        return repository.list(repository.ownerId(username));
    }

    public ProjectPage page(String username,String query,int page,int size) {
        if (page<0 || size<1 || size>50 || query.length()>120 || (long)page*size>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page, size or search query");
        long ownerId = repository.ownerId(username);
        String q = query.trim();
        long total = repository.count(ownerId,q);
        var items = repository.page(ownerId,q,size,page*size);
        return new ProjectPage(items,total,page,size);
    }

    @Transactional
    public Project create(String username,String name,String description) {
        return new Project(repository.insert(repository.ownerId(username),name,description),name,description);
    }

    public Project get(String username,long id) {
        return repository.find(repository.ownerId(username),id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Project update(String username,long id,String name,String description) {
        if (!repository.update(repository.ownerId(username),id,name,description))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new Project(id,name,description);
    }

    public void delete(String username,long id) {
        try {
            if (!repository.delete(repository.ownerId(username),id))
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Delete animations before deleting the project");
        }
    }
}
