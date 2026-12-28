package ma.enset.customerservice;

import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean SecurityFilterChain filter(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable()).authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll().anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                    List<SimpleGrantedAuthority> roles = new ArrayList<>();
                    Object access = jwt.getClaim("realm_access");
                    if (access instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> names)
                        for (Object name : names) if (name instanceof String s) roles.add(new SimpleGrantedAuthority("ROLE_" + s));
                    return new JwtAuthenticationToken(jwt, roles, jwt.getSubject());
                }))).build();
    }
}
