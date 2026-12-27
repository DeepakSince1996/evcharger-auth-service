package evcharger.auth.web.dto;

import code.document.annotation.Doc;
import evcharger.auth.web.ApiResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public final class HubScopeDto {
    private HubScopeDto() {}

    @Doc(name = "HubScope", description = "Hub and hub-group identifiers assigned to a member.")
    public record HubScope(
            @Doc(required = true, description = "Assigned hub identifiers.")
            @NotNull @Size(max = 500) Set<@NotNull UUID> hubIds,
            @Doc(required = true, description = "Assigned hub-group identifiers.")
            @NotNull @Size(max = 500) Set<@NotNull UUID> hubGroupIds) {}

    /** Documents the full {@code {payload, responseStatus}} envelope for the hub-scope endpoints; never constructed. */
    @Doc(name = "HubScopeEnvelope", description = "Envelope wrapping a HubScope.")
    public record HubScopeEnvelope(
            @Doc(description = "The assigned scope.")
            HubScope payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {}

    @Doc(name = "HubAccessRequest", description = "Access token and organization to check.")
    public record HubAccessRequest(
            @Doc(required = true, description = "User access token.") @NotBlank String token,
            @Doc(required = true, description = "Organization identifier.") @NotNull UUID organizationId) {}

    @Doc(name = "HubAccess", description = "Live hub scope for a user in an organization.")
    public record HubAccess(boolean allHubs, Set<UUID> hubIds, Set<UUID> hubGroupIds) {}

    /** Documents the full {@code {payload, responseStatus}} envelope for the hub-access endpoint; never constructed. */
    @Doc(name = "HubAccessEnvelope", description = "Envelope wrapping a HubAccess.")
    public record HubAccessEnvelope(
            @Doc(description = "The live hub scope.")
            HubAccess payload,
            @Doc(description = "Outcome of the call.")
            ApiResponse.Status responseStatus) {}
}
