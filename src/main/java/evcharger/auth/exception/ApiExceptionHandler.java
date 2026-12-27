package evcharger.auth.exception;

import evcharger.auth.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiResponse.Failure> handleApi(ApiException ex) {
        return failure(ex.getStatus(), List.of(new ApiResponse.Detail(null, ex.getMessage(), ex.getCode())));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse.Failure> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiResponse.Detail> details = ex.getBindingResult().getAllErrors().stream()
                .map(e -> new ApiResponse.Detail(e instanceof FieldError field ? field.getField() : null,
                        e.getDefaultMessage(), null)).toList();
        return failure(HttpStatus.BAD_REQUEST, details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse.Failure> handleUnreadable(HttpMessageNotReadableException ex) {
        return failure(HttpStatus.BAD_REQUEST, List.of(
                new ApiResponse.Detail(null, "Request body is missing or malformed", "MALFORMED_REQUEST")));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiResponse.Failure> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return failure(HttpStatus.BAD_REQUEST, List.of(
                new ApiResponse.Detail(ex.getName(), "Invalid value", null)));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiResponse.Failure> handleMissingParameter(MissingServletRequestParameterException ex) {
        return failure(HttpStatus.BAD_REQUEST, List.of(
                new ApiResponse.Detail(ex.getParameterName(), "Required parameter is missing", null)));
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ObjectOptimisticLockingFailureException.class})
    ResponseEntity<ApiResponse.Failure> handleConflict(Exception ex) {
        log.warn("Data conflict: {}", ex.getMessage());
        return failure(HttpStatus.CONFLICT, List.of(new ApiResponse.Detail(null,
                "The request conflicts with the current state of the resource", "CONFLICT")));
    }

    @ExceptionHandler({ErrorResponseException.class, HttpRequestMethodNotSupportedException.class,
            HttpMediaTypeNotSupportedException.class, HttpMediaTypeNotAcceptableException.class,
            ServletRequestBindingException.class, NoResourceFoundException.class})
    ResponseEntity<ApiResponse.Failure> handleFrameworkError(Exception ex, HttpServletRequest request) throws Exception {
        if (!isApiRequest(request)) {
            throw ex;
        }
        ErrorResponse error = (ErrorResponse) ex;
        HttpStatusCode status = error.getStatusCode();
        HttpStatus resolved = HttpStatus.valueOf(status.value());
        String message = error.getBody().getDetail();
        if (message == null || message.isBlank()) {
            message = resolved.getReasonPhrase();
        }
        return ResponseEntity.status(status).headers(error.getHeaders())
                .body(ApiResponse.failure(resolved, List.of(new ApiResponse.Detail(null, message, null))));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse.Failure> handleUnexpected(Exception ex, HttpServletRequest request) throws Exception {
        if (!isApiRequest(request) || ex instanceof AuthenticationException || ex instanceof AccessDeniedException) {
            throw ex;
        }
        log.error("Unhandled API error", ex);
        return failure(HttpStatus.INTERNAL_SERVER_ERROR,
                List.of(new ApiResponse.Detail(null, "An unexpected error occurred", null)));
    }

    private static boolean isApiRequest(HttpServletRequest request) {
        return request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    private static ResponseEntity<ApiResponse.Failure> failure(HttpStatus status, List<ApiResponse.Detail> details) {
        return ResponseEntity.status(status).body(ApiResponse.failure(status, details));
    }
}
