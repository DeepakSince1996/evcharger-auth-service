package evcharger.auth.web.dto;

import code.document.annotation.Doc;
import evcharger.auth.domain.ClientType;
import evcharger.auth.web.ApiResponse;
import evcharger.auth.domain.RegisteredClient;
import evcharger.enums.common.RecordStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ClientDto {
    private ClientDto() {
    }

    /** Literal example for "List clients"; see UserDto.VEHICLE_LIST_EXAMPLE for why this bypasses schema reflection. */
    public static final String CLIENT_LIST_EXAMPLE = """
            {
              "payload": {
                "client": [
                  {
                    "clientId": "hub-service",
                    "name": "Hub Service",
                    "description": "Back-end service for hub operations.",
                    "clientType": "SERVICE",
                    "scopes": ["hub.read"],
                    "status": "ACTIVE",
                    "clientSecret": null
                  }
                ],
                "totalCount": 1
              },
              "responseStatus": {
                "statusCode": "200",
                "statusDesc": "Success",
                "statusDetails": []
              }
            }""";

    @Doc(name = "RegisterClientRequest", description = "Application to register with the auth server.")
    public record RegisterClientRequest(
            @Doc(required = true, nullable = false, lengthMin = 3, lengthMax = 99,
                    description = "Unique client id: lowercase letters, digits, '.', '_' or '-'.", example = "hub-service")
            @NotBlank @Pattern(regexp = "^[a-z0-9][a-z0-9._-]{2,98}$",
                    message = "3-99 lowercase letters, digits, '.', '_' or '-'") String clientId,
            @Doc(required = true, nullable = false, lengthMax = 150, description = "Display name.", example = "Hub Service")
            @NotBlank @Size(max = 150) String name,
            @Doc(lengthMax = 500, description = "What the application is used for.")
            @Size(max = 500) String description,
            @Doc(required = true, nullable = false, enumClass = ClientType.class,
                    description = "SERVICE (back-end, has a secret) or WEB_APP (public UI).")
            @NotNull ClientType clientType,
            @Doc(description = "Scopes granted to a SERVICE client; no whitespace inside a scope.", example = "hub.read")
            List<@NotBlank @Pattern(regexp = "^\\S+$", message = "must not contain whitespace") String> scopes) {
    }

    @Doc(name = "ClientStatusRequest", description = "New status of a client.")
    public record ClientStatusRequest(
            @Doc(required = true, nullable = false, enumClass = RecordStatus.class, description = "New status.")
            @NotNull RecordStatus status) {
    }

    /** clientSecret is only populated when a secret was just generated; it cannot be retrieved later. */
    @Doc(name = "ClientResponse", description = "Registered application.")
    public record ClientResponse(
            @Doc(description = "Client id.")
            String clientId,
            @Doc(description = "Display name.")
            String name,
            @Doc(description = "What the application is used for.")
            String description,
            @Doc(enumClass = ClientType.class, description = "SERVICE or WEB_APP.")
            ClientType clientType,
            @Doc(description = "Scopes granted to the client.")
            List<String> scopes,
            @Doc(enumClass = RecordStatus.class, description = "Client status.")
            RecordStatus status,
            @Doc(description = "Client secret; only returned once, when it is generated.")
            String clientSecret) {

        public static ClientResponse from(RegisteredClient c, String clientSecret) {
            List<String> scopes = c.getScopes() == null || c.getScopes().isBlank()
                    ? List.of() : List.of(c.getScopes().split(" "));
            return new ClientResponse(c.getClientId(), c.getName(), c.getDescription(), c.getClientType(),
                    scopes, c.getStatus(), clientSecret);
        }
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for single-client endpoints; never constructed. */
    @Doc(name = "ClientResponseEnvelope", description = "Envelope wrapping a ClientResponse.")
    public record ClientResponseEnvelope(
            @Doc(description = "The client.")
            ClientResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }

    /** Documents the envelope the response advice builds for {@code List<ClientResponse>}; never constructed. */
    @Doc(name = "ClientListResponse", description = "Registered applications.")
    public record ClientListResponse(
            @Doc(description = "Clients.")
            List<ClientResponse> client,
            @Doc(description = "Total number of clients.")
            long totalCount) {
    }

    /** Documents the full {@code {payload, responseStatus}} envelope for the client list endpoint; never constructed. */
    @Doc(name = "ClientListEnvelope", description = "Envelope wrapping registered applications.")
    public record ClientListEnvelope(
            @Doc(description = "Clients and the total count.")
            ClientListResponse payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {
    }
}
