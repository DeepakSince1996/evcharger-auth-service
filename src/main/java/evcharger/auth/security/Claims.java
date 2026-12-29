package evcharger.auth.security;

/** Names of the custom claims placed in access tokens. */
public final class Claims {
    public static final String TOKEN_USE = "token_use";
    public static final String TOKEN_USE_ACCESS = "access";
    public static final String TOKEN_TYPE = "token_type";
    public static final String CLIENT_ID = "client_id";
    public static final String ORG_ID = "org_id";
    public static final String ORG_CODE = "org_code";
    public static final String PLATFORM_ID = "platform_id";
    public static final String PLATFORM_CODE = "platform_code";
    public static final String ROLES = "roles";
    public static final String EMAIL = "email";
    public static final String NAME = "name";
    public static final String SCOPE = "scope";

    private Claims() {
    }
}
