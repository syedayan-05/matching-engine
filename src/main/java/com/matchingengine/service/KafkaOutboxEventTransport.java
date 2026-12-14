package com.matchingengine.service;

import com.matchingengine.pertsistence.OutboxEventEntity;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Component
public class KafkaOutboxEventTransport implements OutboxEventTransport{
    private final KafkaTemplate<String,String > kafkaTemplate;

    public KafkaOutboxEventTransport(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(OutboxEventEntity event) throws Exception {
        ProducerRecord<String,String > record = new ProducerRecord<>(KafkaTopicConfig.ORDER_EVENTS_TOPIC,event.getAggregateId(),event.getPayload());
        record.headers().add(
                "eventId",
                event.getEventId().toString()
                        .getBytes(StandardCharsets.UTF_8)
        );

        record.headers().add(
                "eventType",
                event.getEventType()
                        .getBytes(StandardCharsets.UTF_8)
        );

        kafkaTemplate.send(record).get(10, TimeUnit.SECONDS);
    }
}
