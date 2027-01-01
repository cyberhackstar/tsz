package in.sweatzone.config;

import in.sweatzone.domain.AuditEvent;
import in.sweatzone.repo.AuditEventRepo;
import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

/** Log authenticated write outcomes without storing request bodies, tokens, queries or biometrics. */
@Configuration
@RequiredArgsConstructor
@Slf4j
public class ActivityLog implements WebMvcConfigurer, HandlerInterceptor {
    private final AuditEventRepo events;
    private final Clock clock;

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/public/**","/api/auth/login");
    }

    @Override public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (request.getUserPrincipal()==null || !Set.of("POST","PUT","DELETE","PATCH").contains(request.getMethod())) return;
        try {
            var route=request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            if(route==null || !route.toString().startsWith("/api/")) return;
            var record = new AuditEvent();
            record.setOperation(request.getMethod()+" "+route.toString().substring(5));
            var variables=request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            if(variables instanceof Map<?,?> map && map.get("id") instanceof String id && id.matches("[0-9]{1,18}")) {
                record.setTarget(Long.valueOf(id));
            }
            record.setOccurredAt(LocalDateTime.now(clock));
            record.setStatus(ex!=null ? 500 : response.getStatus());
            record.setActorId(Long.valueOf(request.getUserPrincipal().getName()));
            events.save(record);
        } catch(RuntimeException failure) {
            log.error("Could not record an operation in the audit log",failure);
        }
    }
}
