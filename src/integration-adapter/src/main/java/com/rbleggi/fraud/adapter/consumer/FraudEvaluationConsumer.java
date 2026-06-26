package com.rbleggi.fraud.adapter.consumer;

import com.rbleggi.fraud.adapter.publisher.ScoreEventPublisher;
import com.rbleggi.fraud.adapter.service.FraudEvaluationService;
import com.rbleggi.fraud.common.event.ScoreEvent;
import com.rbleggi.fraud.common.event.TransactionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class FraudEvaluationConsumer {

    private static final Logger log = LoggerFactory.getLogger(FraudEvaluationConsumer.class);

    private final FraudEvaluationService evaluationService;
    private final ScoreEventPublisher scorePublisher;

    public FraudEvaluationConsumer(FraudEvaluationService evaluationService, ScoreEventPublisher scorePublisher) {
        this.evaluationService = evaluationService;
        this.scorePublisher = scorePublisher;
    }

    @KafkaListener(
            topics = "fraud.transactions",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "transactionKafkaListenerContainerFactory"
    )
    public void consume(TransactionEvent event) {
        try {
            ScoreEvent score = evaluationService.evaluate(event);
            scorePublisher.publish(score);
        } catch (Exception e) {
            log.error("Evaluation failed for correlationId={}", event.correlationId(), e);
            scorePublisher.publish(new ScoreEvent(event.correlationId(), 0, "APPROVE"));
        }
    }
}
