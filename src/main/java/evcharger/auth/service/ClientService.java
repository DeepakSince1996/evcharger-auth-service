package evcharger.auth.service;

import evcharger.auth.domain.ClientType;
import evcharger.auth.domain.RegisteredClient;
import evcharger.auth.exception.ApiException;
import evcharger.auth.repository.RegisteredClientRepository;
import evcharger.auth.security.CurrentUser;
import evcharger.auth.web.dto.ClientDto.ClientResponse;
import evcharger.auth.web.dto.ClientDto.RegisterClientRequest;
import evcharger.enums.common.RecordStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/** Registration of applications (hub service, web UI, ...) that use this auth server. */
@Service
public class ClientService {
    private final RegisteredClientRepository clients;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();

    public ClientService(RegisteredClientRepository clients, PasswordEncoder passwordEncoder) {
        this.clients = clients;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public ClientResponse register(RegisterClientRequest request, CurrentUser actor) {
        actor.requirePlatformAdmin();
        if (clients.existsByClientId(request.clientId())) {
            throw ApiException.conflict("CLIENT_ID_IN_USE", "A client with this id already exists");
        }
        RegisteredClient client = new RegisteredClient();
        client.setClientId(request.clientId());
        client.setName(request.name().trim());
        client.setDescription(request.description());
        client.setClientType(request.clientType());
        client.setScopes(request.scopes() == null || request.scopes().isEmpty() ? null : String.join(" ", request.scopes()));
        client.setStatus(RecordStatus.ACTIVE);
        client.setCreatedBy(actor.userId());
        String secret = null;
        if (request.clientType() == ClientType.SERVICE) {
            secret = generateSecret();
            client.setSecretHash(passwordEncoder.encode(secret));
        }
        return ClientResponse.from(clients.save(client), secret);
    }

    @Transactional(readOnly = true)
    public List<ClientResponse> list(CurrentUser actor) {
        actor.requirePlatformAdmin();
        return clients.findAll().stream().map(c -> ClientResponse.from(c, null)).toList();
    }

    @Transactional
    public ClientResponse rotateSecret(String clientId, CurrentUser actor) {
        actor.requirePlatformAdmin();
        RegisteredClient client = find(clientId);
        if (client.getClientType() != ClientType.SERVICE) {
            throw ApiException.badRequest("NO_SECRET", "Only SERVICE clients have a secret");
        }
        String secret = generateSecret();
        client.setSecretHash(passwordEncoder.encode(secret));
        client.setUpdatedBy(actor.userId());
        return ClientResponse.from(client, secret);
    }

    @Transactional
    public ClientResponse setStatus(String clientId, RecordStatus status, CurrentUser actor) {
        actor.requirePlatformAdmin();
        RegisteredClient client = find(clientId);
        client.setStatus(status);
        client.setUpdatedBy(actor.userId());
        return ClientResponse.from(client, null);
    }

    private RegisteredClient find(String clientId) {
        return clients.findByClientId(clientId).orElseThrow(() -> ApiException.notFound("Client"));
    }

    private String generateSecret() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }
}
