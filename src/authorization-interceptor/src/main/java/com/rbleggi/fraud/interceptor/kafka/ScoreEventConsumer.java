package com.rbleggi.fraud.interceptor.kafka;

import com.rbleggi.fraud.common.event.ScoreEvent;
import com.rbleggi.fraud.interceptor.registry.PendingAuthorizationRegistry;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ScoreEventConsumer {

    private final PendingAuthorizationRegistry registry;

    public ScoreEventConsumer(PendingAuthorizationRegistry registry) {
        this.registry = registry;
    }

    @KafkaListener(
            topics = "fraud.scores",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "scoreKafkaListenerContainerFactory"
    )
    public void consume(ScoreEvent scoreEvent) {
        registry.complete(scoreEvent);
    }
}
