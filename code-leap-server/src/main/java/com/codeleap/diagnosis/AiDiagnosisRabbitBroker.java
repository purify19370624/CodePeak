package com.codeleap.diagnosis;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DefaultConsumer;
import com.rabbitmq.client.Envelope;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 持久化队列、Publisher Confirm、手动 ACK；消息正文只有任务编号。 */
@Component
@ConditionalOnProperty(prefix = "ai.diagnosis", name = "rabbit-enabled", havingValue = "true",
    matchIfMissing = true)
public class AiDiagnosisRabbitBroker {
    private static final Logger log = LoggerFactory.getLogger(AiDiagnosisRabbitBroker.class);
    private static final String DEAD_ROUTING = "diagnosis.dead";

    private final AiDiagnosisProperties properties;
    private final AiDiagnosisDispatcher dispatcher;
    private final ConnectionFactory factory = new ConnectionFactory();
    private final AtomicBoolean running = new AtomicBoolean();
    private ExecutorService consumerExecutor;
    private Connection publisherConnection;
    private Channel publisherChannel;

    public AiDiagnosisRabbitBroker(AiDiagnosisProperties properties, AiDiagnosisDispatcher dispatcher,
                                   @Value("${spring.rabbitmq.host:localhost}") String host,
                                   @Value("${spring.rabbitmq.port:5672}") int port,
                                   @Value("${spring.rabbitmq.username:guest}") String username,
                                   @Value("${spring.rabbitmq.password:guest}") String password,
                                   @Value("${spring.rabbitmq.virtual-host:/}") String virtualHost) {
        this.properties = properties;
        this.dispatcher = dispatcher;
        factory.setHost(host);
        factory.setPort(port);
        factory.setUsername(username);
        factory.setPassword(password);
        factory.setVirtualHost(virtualHost);
        factory.setAutomaticRecoveryEnabled(true);
        factory.setNetworkRecoveryInterval(2000);
        factory.setTopologyRecoveryEnabled(true);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startConsumer() {
        if (!properties.isWorkerEnabled() || !running.compareAndSet(false, true)) return;
        consumerExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ai-diagnosis-rabbit-consumer");
            thread.setDaemon(true);
            return thread;
        });
        consumerExecutor.submit(this::consumerLoop);
    }

    public synchronized void publish(AiDiagnosisOutbox event)
        throws Exception {
        ensurePublisher();
        AMQP.BasicProperties props = new AMQP.BasicProperties.Builder()
            .deliveryMode(2)
            .contentType("text/plain")
            .contentEncoding(StandardCharsets.UTF_8.name())
            .messageId(event.getEventId())
            .correlationId(String.valueOf(event.getTaskId()))
            .build();
        try {
            publisherChannel.basicPublish(properties.getExchange(), properties.getRoutingKey(), false, props,
                String.valueOf(event.getTaskId()).getBytes(StandardCharsets.UTF_8));
            publisherChannel.waitForConfirmsOrDie(5000);
        } catch (Exception e) {
            closePublisher();
            throw e;
        }
    }

    private void ensurePublisher() throws Exception {
        if (publisherConnection != null && publisherConnection.isOpen()
            && publisherChannel != null && publisherChannel.isOpen()) return;
        closePublisher();
        publisherConnection = factory.newConnection("code-leap-ai-diagnosis-publisher");
        publisherChannel = publisherConnection.createChannel();
        publisherChannel.confirmSelect();
        declareTopology(publisherChannel);
    }

    private void consumerLoop() {
        while (running.get()) {
            try (Connection connection = factory.newConnection("code-leap-ai-diagnosis-worker")) {
                Channel channel = connection.createChannel();
                declareTopology(channel);
                channel.basicQos(1);
                channel.basicConsume(properties.getQueue(), false, new DefaultConsumer(channel) {
                    @Override
                    public void handleDelivery(String consumerTag, Envelope envelope,
                                               AMQP.BasicProperties rabbitProperties, byte[] body) throws java.io.IOException {
                        long tag = envelope.getDeliveryTag();
                        try {
                            long taskId = Long.parseLong(new String(body, StandardCharsets.UTF_8).strip());
                            dispatcher.wake(taskId);
                            channel.basicAck(tag, false);
                        } catch (RuntimeException e) {
                            channel.basicReject(tag, false);
                        }
                    }
                });
                log.info("AI diagnosis Rabbit consumer started: queue={}", properties.getQueue());
                while (running.get() && connection.isOpen()) Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("AI diagnosis Rabbit unavailable, retrying: {}", e.getMessage());
                try { Thread.sleep(2000); } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void declareTopology(Channel channel) throws java.io.IOException {
        channel.exchangeDeclare(properties.getExchange(), "direct", true, false, null);
        Map<String, Object> arguments = Map.of(
            "x-dead-letter-exchange", properties.getExchange(),
            "x-dead-letter-routing-key", DEAD_ROUTING);
        channel.queueDeclare(properties.getQueue(), true, false, false, arguments);
        channel.queueDeclare(properties.getQueue() + ".dead", true, false, false, null);
        channel.queueBind(properties.getQueue(), properties.getExchange(), properties.getRoutingKey());
        channel.queueBind(properties.getQueue() + ".dead", properties.getExchange(), DEAD_ROUTING);
    }

    @PreDestroy
    public void close() {
        running.set(false);
        if (consumerExecutor != null) consumerExecutor.shutdownNow();
        synchronized (this) { closePublisher(); }
    }

    private void closePublisher() {
        try { if (publisherChannel != null && publisherChannel.isOpen()) publisherChannel.close(); }
        catch (Exception ignored) { }
        try { if (publisherConnection != null && publisherConnection.isOpen()) publisherConnection.close(); }
        catch (Exception ignored) { }
        publisherChannel = null;
        publisherConnection = null;
    }
}
