package io.github.novitanurmalasari.erp;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
class TestMailConfiguration {

    @Bean
    @Primary
    RecordingMailDelivery recordingMailDelivery() {
        return new RecordingMailDelivery();
    }
}
