package com.recapplease;

import com.recapplease.lineup.ProgramException;
import com.recapplease.share.InvalidImageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Every error leaves the API as {@code {"error": "..."}}, never with a stack trace. */
@RestControllerAdvice
class ApiErrorHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    record ApiError(String error) {
    }

    @ExceptionHandler(ProgramException.class)
    ResponseEntity<ApiError> invalidProgram(ProgramException e) {
        return ResponseEntity.badRequest().body(new ApiError(e.getMessage()));
    }

    @ExceptionHandler(MultipartException.class)
    ResponseEntity<ApiError> badUpload(MultipartException e) {
        return ResponseEntity.badRequest().body(new ApiError("Invalid file upload"));
    }

    /** Spring's default is 413; the contract says 400. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(new ApiError("The file is too large"));
    }

    @ExceptionHandler(InvalidImageException.class)
    ResponseEntity<ApiError> invalidImage(InvalidImageException e) {
        return ResponseEntity.badRequest().body(new ApiError(e.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception e) {
        log.error("Unhandled error", e);
        return ResponseEntity.internalServerError().body(new ApiError("Something went wrong"));
    }

    /** Standard Spring MVC errors (400, 404, 405, 415...) keep their status, in our body shape. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        // A failed @Valid says which field and why ("radiusMeters must be less than or equal to 500")
        String message = e instanceof MethodArgumentNotValidException invalid && invalid.getFieldError() != null
                ? invalid.getFieldError().getField() + " " + invalid.getFieldError().getDefaultMessage()
                : body instanceof ProblemDetail problem ? problem.getDetail()
                : e instanceof ErrorResponse response ? response.getBody().getDetail()
                : null;
        if (message == null) {
            HttpStatus known = HttpStatus.resolve(status.value());
            message = known != null ? known.getReasonPhrase() : "Request failed";
        }
        return new ResponseEntity<>(new ApiError(message), headers, status);
    }
}
