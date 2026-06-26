package com.rbleggi.fraud.interceptor.kafka;

import com.rbleggi.fraud.common.event.DecisionEvent;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class DecisionLogPublisher {

    private final KafkaTemplate<String, DecisionEvent> kafkaTemplate;

    public DecisionLogPublisher(@Qualifier("decisionKafkaTemplate") KafkaTemplate<String, DecisionEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Async
    public void log(DecisionEvent event) {
        kafkaTemplate.send("fraud.decisions", event.correlationId(), event);
    }
}
