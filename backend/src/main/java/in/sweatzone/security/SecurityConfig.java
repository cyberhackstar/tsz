package in.sweatzone.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import in.sweatzone.repo.UserRepo;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecretKey jwtKey(@Value("${app.jwt-secret}") String secret, Environment env) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            if (!env.acceptsProfiles(Profiles.of("demo"))) {
                throw new IllegalStateException("Set JWT_SECRET to at least 32 characters");
            }
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        }
        return new SecretKeySpec(Arrays.copyOf(bytes, bytes.length), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http, UserRepo users) throws Exception {
        return http
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/public/**", "/api/auth/login", "/api/auth/otp/**", "/api/auth/otp", "/error").permitAll()
                .requestMatchers("/api/auth/password", "/api/me").authenticated()
                .requestMatchers("/api/**").hasAnyRole("ADMIN", "TRAINER", "MEMBER")
                .anyRequest().denyAll())
            // The role and status are read from the database on every request,
            // so deactivating someone or resetting a password takes effect at once.
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                var user = users.findById(Long.valueOf(jwt.getSubject()))
                    .filter(u -> u.isActive()
                        && ((Number) jwt.getClaim("ver")).intValue() == u.getTokenVersion())
                    .orElseThrow(() -> new InvalidBearerTokenException("Session ended"));
                var role = user.isMustChangePassword() ? "PENDING" : user.getRole().name();
                return new JwtAuthenticationToken(jwt,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role)), jwt.getSubject());
            })))
            .build();
    }
}
