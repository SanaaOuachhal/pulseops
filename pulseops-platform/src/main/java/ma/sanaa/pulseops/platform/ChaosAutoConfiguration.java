package ma.sanaa.pulseops.platform;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(ChaosProperties.class)
public class ChaosAutoConfiguration {

    @Bean
    ChaosState chaosState() {
        return new ChaosState();
    }

    @Bean
    ChaosController chaosController(ChaosState state) {
        return new ChaosController(state);
    }

    @Bean
    ChaosExceptionHandler chaosExceptionHandler() {
        return new ChaosExceptionHandler();
    }

    @Bean
    FilterRegistrationBean<ChaosFilter> chaosFilter(ChaosState state, ChaosProperties properties) {
        FilterRegistrationBean<ChaosFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new ChaosFilter(state, properties));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
