package evcharger.auth.config;

import code.document.fw.ResponseModel;
import code.document.fw.ThemeColor;
import code.document.impl.DocumentBuilder;
import code.document.impl.DocumentResource;
import evcharger.auth.web.AuthController;
import evcharger.auth.web.ClientController;
import evcharger.auth.web.JwksController;
import evcharger.auth.web.ApiResponse;
import evcharger.auth.web.OrganizationController;
import evcharger.auth.web.PlatformController;
import evcharger.auth.web.UserController;
import evcharger.auth.web.dto.AuthDto;
import evcharger.auth.web.dto.ClientDto;
import evcharger.auth.web.dto.HubScopeDto;
import evcharger.auth.web.dto.OrgDto;
import evcharger.auth.web.dto.PlatformDto;
import evcharger.auth.web.dto.UserDto;
import evcharger.documentation.AuthModelDocumentation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Publishes the API reference and the auth data model with the CODE-APIDoc library
 * (UI at {@code /docs}, data model at {@code /docs/model}).
 */
@Configuration
@ConditionalOnProperty(name = "api.document.enabled", havingValue = "true", matchIfMissing = true)
public class ApiDocConfig {
    private final String appName;
    private final String appVersion;

    public ApiDocConfig(@Value("${spring.application.name}") String appName,
                        @Value("${api.document.app-version:0.1.0}") String appVersion) {
        this.appName = appName;
        this.appVersion = appVersion;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void buildDocumentation() {
        DocumentBuilder builder = DocumentBuilder.getInstance();
        // The builder is a JVM-wide singleton and rejects a second build (e.g. a second Spring context in tests).
        if (builder.documentResource != null) {
            return;
        }
        builder.build(resource());
    }

    private DocumentResource resource() {
        LinkedHashMap<Class, String> controllers = new LinkedHashMap<>();
        controllers.put(AuthController.class, "Authentication");
        controllers.put(PlatformController.class, "Platforms");
        controllers.put(OrganizationController.class, "Organizations");
        controllers.put(UserController.class, "Users");
        controllers.put(ClientController.class, "Clients");
        controllers.put(JwksController.class, "Keys");

        DocumentResource resource = DocumentResource.getInstance()
                .appName(appName)
                .appVersion(appVersion)
                .themeColor(ThemeColor.EMERALD)
                .controllers(controllers)
                .dtoClasses(dtoClasses())
                .defaultResponses(List.of(
                        ResponseModel.create(400, "Request validation failed or the body is malformed."),
                        ResponseModel.create(401, "Missing, expired or invalid access token."),
                        ResponseModel.create(403, "The caller is not allowed to perform this operation."),
                        ResponseModel.create(404, "The requested resource does not exist."),
                        ResponseModel.create(409, "The request conflicts with the current state of the resource.")));
        return AuthModelDocumentation.configure(resource);
    }

    private static List<Class> dtoClasses() {
        List<Class> classes = new ArrayList<>();
        for (Class<?> holder : List.of(AuthDto.class, ClientDto.class, HubScopeDto.class, OrgDto.class,
                PlatformDto.class, UserDto.class)) {
            classes.addAll(List.of(holder.getDeclaredClasses()));
        }
        classes.add(ApiResponse.Status.class);
        classes.add(ApiResponse.Detail.class);
        return classes;
    }
}
