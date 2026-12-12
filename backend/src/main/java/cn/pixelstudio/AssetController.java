package cn.pixelstudio;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AssetController {
    private final AssetService service;
    AssetController(AssetService service){this.service=service;}
    @PostMapping(value="/api/projects/{project}/animations/{id}/asset",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    AssetService.Asset upload(Principal user,@PathVariable long project,@PathVariable long id,@RequestParam MultipartFile file,@RequestParam int width,@RequestParam int height,@RequestParam String durations)throws java.io.IOException{
        List<Integer> timing;
        try{timing=Arrays.stream(durations.split(",",-1)).map(String::trim).map(Integer::valueOf).toList();}
        catch(NumberFormatException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid durations");}
        return service.upload(user.getName(),project,id,file.getBytes(),width,height,timing);
    }
    @GetMapping("/api/projects/{project}/animations/{id}/asset")
    AssetService.Asset metadata(Principal user,@PathVariable long project,@PathVariable long id){return service.metadata(user.getName(),project,id);}
    @GetMapping(value="/api/projects/{project}/animations/{id}/asset.png",produces=MediaType.IMAGE_PNG_VALUE)
    byte[] png(Principal user,@PathVariable long project,@PathVariable long id){return service.png(user.getName(),project,id);}
    @GetMapping("/api/reviews/{id}/asset")
    AssetService.Asset reviewMetadata(Principal user,@PathVariable long id){return service.reviewMetadata(user.getName(),id);}
    @GetMapping(value="/api/reviews/{id}/asset.png",produces=MediaType.IMAGE_PNG_VALUE)
    byte[] reviewPng(Principal user,@PathVariable long id){return service.reviewPng(user.getName(),id);}

    @GetMapping(value="/api/projects/{project}/animations/{id}/export",produces="application/zip")
    ResponseEntity<byte[]> export(Principal user,@PathVariable long project,@PathVariable long id){
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=animation-"+id+".zip").body(service.export(user.getName(),project,id));
    }

    @GetMapping(value="/api/projects/{project}/animations/{id}/export/godot",produces="application/zip")
    ResponseEntity<byte[]> exportGodot(Principal user,@PathVariable long project,@PathVariable long id){
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=godot-animation-"+id+".zip").body(service.exportGodot(user.getName(),project,id));
    }
}
