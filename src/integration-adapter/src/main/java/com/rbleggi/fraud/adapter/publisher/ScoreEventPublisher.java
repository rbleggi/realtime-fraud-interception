package com.rbleggi.fraud.adapter.publisher;

import com.rbleggi.fraud.common.event.ScoreEvent;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class ScoreEventPublisher {

    private final KafkaTemplate<String, ScoreEvent> kafkaTemplate;

    public ScoreEventPublisher(KafkaTemplate<String, ScoreEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publish(ScoreEvent event) {
        kafkaTemplate.send("fraud.scores", event.correlationId(), event);
    }
}
