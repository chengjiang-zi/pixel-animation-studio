package cn.pixelstudio;

import org.springframework.web.bind.annotation.*;

@RestController
class AuditController {
    private final AuditService service;
    AuditController(AuditService service){this.service=service;}

    @GetMapping("/api/admin/audit")
    AuditRepository.Page page(@RequestParam(defaultValue="") String action,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size){
        return service.page(action,page,size);
    }
}
