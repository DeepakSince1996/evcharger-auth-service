package evcharger.auth.security;

public final class Roles {
    /** Synthetic role: ADMIN of the configured platform organization. */
    public static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";
    /** Synthetic role carried by service (client_credentials) tokens. */
    public static final String SERVICE = "SERVICE";
    /** Synthetic role for end users that belong to no organization. */
    public static final String DRIVER = "DRIVER";

    private Roles() {
    }
}
