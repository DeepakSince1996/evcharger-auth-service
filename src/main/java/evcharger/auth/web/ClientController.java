package evcharger.auth.web;

import code.document.annotation.APIDoc;
import code.document.annotation.Response;
import code.document.annotation.RestProp;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.service.ClientService;
import evcharger.auth.web.dto.ClientDto.*;
import static evcharger.auth.web.dto.ClientDto.CLIENT_LIST_EXAMPLE;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Registration of hub service, web UI and other applications (platform admin only). */
@RestController
@RequestMapping("/api/v1/clients")
public class ClientController {
    private final ClientService clients;

    public ClientController(ClientService clients) {
        this.clients = clients;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @APIDoc(reqCode = "CLIENT-001", name = "Register client",
            description = "Registers an application with the auth server (platform admin only). "
                    + "A SERVICE client returns its clientSecret once; it cannot be retrieved later.",
            request = RegisterClientRequest.class, defaultResponses = {400, 401, 403, 409}, since = "0.1.0",
            responses = @Response(code = 201, description = "Client registered.", schema = ClientResponseEnvelope.class))
    public ClientResponse register(@Valid @RequestBody RegisterClientRequest request, @AuthenticationPrincipal Jwt jwt) {
        return clients.register(request, CurrentUser.from(jwt));
    }

    @GetMapping
    @APIDoc(reqCode = "CLIENT-002", name = "List clients",
            description = "Lists all registered applications (platform admin only).",
            defaultResponses = {401, 403}, since = "0.1.0",
            responses = @Response(code = 200, description = "Registered clients.", schema = ClientListEnvelope.class,
                    example = CLIENT_LIST_EXAMPLE))
    public List<ClientResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return clients.list(CurrentUser.from(jwt));
    }

    @PostMapping("/{clientId}/rotate-secret")
    @APIDoc(reqCode = "CLIENT-003", name = "Rotate client secret",
            description = "Generates a new secret for a SERVICE client (platform admin only). The new secret is returned once.",
            pathVariables = @RestProp(name = "clientId", type = "String", description = "Client id."),
            defaultResponses = {401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "Secret rotated.", schema = ClientResponseEnvelope.class))
    public ClientResponse rotateSecret(@PathVariable String clientId, @AuthenticationPrincipal Jwt jwt) {
        return clients.rotateSecret(clientId, CurrentUser.from(jwt));
    }

    @PutMapping("/{clientId}/status")
    @APIDoc(reqCode = "CLIENT-004", name = "Set client status",
            description = "Activates or deactivates a client (platform admin only).",
            request = ClientStatusRequest.class,
            pathVariables = @RestProp(name = "clientId", type = "String", description = "Client id."),
            defaultResponses = {400, 401, 403, 404}, since = "0.1.0",
            responses = @Response(code = 200, description = "Status updated.", schema = ClientResponseEnvelope.class))
    public ClientResponse setStatus(@PathVariable String clientId, @Valid @RequestBody ClientStatusRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        return clients.setStatus(clientId, request.status(), CurrentUser.from(jwt));
    }
}
