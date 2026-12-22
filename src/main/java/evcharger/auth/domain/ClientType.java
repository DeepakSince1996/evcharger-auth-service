package evcharger.auth.domain;

public enum ClientType {
    /** Confidential back-end service; authenticates with a secret (client_credentials). */
    SERVICE,
    /** Public web or mobile application; users log in through it, it holds no secret. */
    WEB_APP
}
