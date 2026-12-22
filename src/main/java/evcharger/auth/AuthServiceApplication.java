package evcharger.auth;

import evcharger.auth.config.AuthProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// Only the auth slice of evcharger-model is mapped; hub/charger entities in the same jar are ignored.
@SpringBootApplication
@EnableConfigurationProperties(AuthProperties.class)
@EntityScan({"evcharger.auth.domain", "evcharger.model.auth"})
@EnableJpaRepositories("evcharger.auth.repository")
public class AuthServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
