package cn.pixelstudio;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

@RestControllerAdvice
class ApiErrors {
    record ErrorBody(int status, String code, String message, Map<String,String> fields, Object data) {}
    static ErrorBody body(int status, String code, String message) {
        return new ErrorBody(status,code,message,Map.of(),null);
    }
    static void security(HttpServletResponse response,ObjectMapper mapper,HttpStatus status,String code,String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getOutputStream(),body(status.value(),code,message));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> validation(MethodArgumentNotValidException ex) {
        var fields=new TreeMap<String,String>();
        // Never expose rejected values, validation arguments, or exception text (may contain credentials).
        ex.getBindingResult().getFieldErrors().forEach(e->fields.put(e.getField(),"Invalid value"));
        return ResponseEntity.badRequest().body(new ErrorBody(400,"VALIDATION_ERROR","Check the highlighted fields",fields,null));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MissingServletRequestParameterException.class,MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorBody> malformed(Exception ex) {
        return ResponseEntity.badRequest().body(body(400,"INVALID_REQUEST","Request format or parameter is invalid"));
    }
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorBody> uploadSize(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(413).body(body(413,"FILE_TOO_LARGE","Upload exceeds the allowed size"));
    }
    @ExceptionHandler(cn.pixelstudio.review.ReviewWorkflow.Refused.class)
    ResponseEntity<ErrorBody> review(cn.pixelstudio.review.ReviewWorkflow.Refused ex) {
        var status = switch (ex.reason) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case UNASSIGNED -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return business(new ResponseStatusException(status, ex.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ErrorBody> business(ResponseStatusException ex) {
        int status=ex.getStatusCode().value();
        HttpStatus known=HttpStatus.resolve(status);
        String code=known==null?"REQUEST_FAILED":known.name();
        String message=status>=500?"Internal service error":ex.getReason();
        if(message==null)message=known==null?"Request failed":known.getReasonPhrase();
        return ResponseEntity.status(status).body(body(status,code,message));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception ex) {
        // Preserve framework status codes without echoing submitted input, stack traces or SQL.
        if (ex instanceof org.springframework.web.ErrorResponse error) {
            int status = error.getStatusCode().value();
            HttpStatus known = HttpStatus.resolve(status);
            if (known != null && known.is4xxClientError())
                return ResponseEntity.status(status).body(body(status, known.name(), known.getReasonPhrase()));
        }
        org.slf4j.LoggerFactory.getLogger(ApiErrors.class).error("Request failed: {}", ex.getClass().getName());
        return ResponseEntity.internalServerError()
            .body(body(500, "INTERNAL_SERVER_ERROR", "Internal service error"));
    }
}
