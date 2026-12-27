package evcharger.auth.web;

import code.document.annotation.Doc;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;

import java.util.List;

public final class ApiResponse {
    private ApiResponse() {}

    public record Success(Object payload, Status responseStatus) {}

    public record Failure(Status responseStatus) {}

    @Doc(name = "ResponseStatus", description = "Outcome of the call, alongside the payload.")
    public record Status(
            @Doc(description = "HTTP status code, as a string.")
            String statusCode,
            @Doc(description = "Human-readable status.", example = "Success")
            String statusDesc,
            @Doc(description = "Validation or error details; empty on success.")
            List<Detail> statusDetails) {}

    @Doc(name = "StatusDetail", description = "One validation or error detail.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detail(
            @Doc(description = "Field the detail applies to; absent when not field-specific.")
            String field,
            @Doc(description = "Detail message.")
            String message,
            @Doc(description = "Machine-readable error code; absent when not applicable.")
            String code) {}

    public static Success success(Object payload, HttpStatus status) {
        return new Success(payload, status(status, List.of()));
    }

    public static Failure failure(HttpStatus status, List<Detail> details) {
        return new Failure(status(status, details));
    }

    private static Status status(HttpStatus status, List<Detail> details) {
        String description = switch (status) {
            case OK -> "Success";
            case BAD_REQUEST -> "Bad request";
            case NOT_FOUND -> "Not found";
            default -> status.getReasonPhrase();
        };
        return new Status(Integer.toString(status.value()), description, details);
    }
}
