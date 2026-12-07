package ma.sanaa.pulseops.fraud;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FraudConfig {

    @Bean
    FraudPolicy fraudPolicy() {
        return new FraudPolicy();
    }
}
