package evcharger.auth.security;

public final class Roles {
    /** Synthetic role: the application super user, above every platform and organization. */
    public static final String SUPER_ADMIN = "SUPER_ADMIN";
    /** Synthetic role: ADMIN member of a platform (OEM). */
    public static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";
    /** Synthetic role: USER member of a platform (OEM). */
    public static final String PLATFORM_USER = "PLATFORM_USER";
    /** Synthetic role carried by service (client_credentials) tokens. */
    public static final String SERVICE = "SERVICE";
    /** Synthetic role for end users that belong to no organization. */
    public static final String DRIVER = "DRIVER";

    private Roles() {
    }
}
