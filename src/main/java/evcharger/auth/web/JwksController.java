package evcharger.auth.web;

import code.document.annotation.APIDoc;
import code.document.annotation.AuthType;
import evcharger.auth.security.JwtKeys;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Public keys that resource servers (hub service, ...) use to verify access tokens offline. */
@RestController
public class JwksController {
    private final JwtKeys keys;

    public JwksController(JwtKeys keys) {
        this.keys = keys;
    }

    @GetMapping("/.well-known/jwks.json")
    @APIDoc(reqCode = "KEYS-001", name = "JWKS",
            description = "Public signing keys (JSON Web Key Set) that resource servers use to verify access tokens offline.",
            authType = AuthType.NONE, since = "0.1.0")
    public Map<String, Object> jwks() {
        return keys.publicJwks().toJSONObject();
    }
}
