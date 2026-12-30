package com.codeleap.problem.job;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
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
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** RabbitMQ 官方 0-9-1 客户端：Publisher Confirm、手动 ACK、持久化拓扑和断线恢复。 */
@Component
public class ProblemJobRabbitBroker {

    private static final Logger log = LoggerFactory.getLogger(ProblemJobRabbitBroker.class);
    private static final String DEAD_ROUTING = "problem.job.dead.v1";

    private final ProblemJobProperties properties;
    private final ProblemImportJobProcessor importProcessor;
    private final ProblemPublishJobProcessor publishProcessor;
    private final ConnectionFactory factory = new ConnectionFactory();
    private final AtomicBoolean running = new AtomicBoolean();
    private ExecutorService consumerExecutor;
    private Connection publisherConnection;
    private Channel publisherChannel;

    public ProblemJobRabbitBroker(
        ProblemJobProperties properties,
        ProblemImportJobProcessor importProcessor,
        ProblemPublishJobProcessor publishProcessor,
        @Value("${spring.rabbitmq.host}") String host,
        @Value("${spring.rabbitmq.port:5672}") int port,
        @Value("${spring.rabbitmq.username}") String username,
        @Value("${spring.rabbitmq.password}") String password,
        @Value("${spring.rabbitmq.virtual-host:/}") String virtualHost) {
        this.properties = properties;
        this.importProcessor = importProcessor;
        this.publishProcessor = publishProcessor;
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
    public void startConsumers() {
        if (!properties.isEnabled() || !running.compareAndSet(false, true)) return;
        consumerExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "problem-job-rabbit-consumer");
            thread.setDaemon(true);
            return thread;
        });
        consumerExecutor.submit(this::consumerLoop);
    }

    public synchronized void publish(String routingKey, String payload, String messageId, String jobId)
        throws IOException, TimeoutException, InterruptedException {
        ensurePublisher();
        AMQP.BasicProperties props = new AMQP.BasicProperties.Builder()
            .deliveryMode(2)
            .contentType("text/plain")
            .contentEncoding(StandardCharsets.UTF_8.name())
            .messageId(messageId)
            .correlationId(jobId)
            .build();
        try {
            publisherChannel.basicPublish(properties.getExchange(), routingKey, false, props,
                payload.getBytes(StandardCharsets.UTF_8));
            publisherChannel.waitForConfirmsOrDie(5000);
        } catch (IOException | TimeoutException | InterruptedException | RuntimeException e) {
            // 自动恢复可能保留一个已不再处于 Confirm 模式的 Channel；重建后才能安全重试。
            closePublisher();
            throw e;
        }
    }

    private void ensurePublisher() throws IOException, TimeoutException {
        if (publisherConnection != null && publisherConnection.isOpen()
            && publisherChannel != null && publisherChannel.isOpen()) return;
        closePublisher();
        publisherConnection = factory.newConnection("code-leap-job-publisher");
        publisherChannel = publisherConnection.createChannel();
        publisherChannel.confirmSelect();
        declareTopology(publisherChannel);
    }

    private void consumerLoop() {
        while (running.get()) {
            try (Connection connection = factory.newConnection("code-leap-job-workers")) {
                Channel topologyChannel = connection.createChannel();
                declareTopology(topologyChannel);
                int importConsumers = Math.max(1, Math.min(16, properties.getImportConsumers()));
                for (int index = 0; index < importConsumers; index++) {
                    Channel importChannel = connection.createChannel();
                    importChannel.basicQos(1);
                    importChannel.basicConsume(properties.getImportQueue(), false,
                        consumer(importChannel, false));
                }
                int publishConsumers = Math.max(1, Math.min(32, properties.getPublishConsumers()));
                for (int index = 0; index < publishConsumers; index++) {
                    Channel workerChannel = connection.createChannel();
                    // 独立 Channel 才能独立派发；每条消息未 ACK 前预取下一条的数量固定为 1。
                    workerChannel.basicQos(1);
                    workerChannel.basicConsume(properties.getPublishQueue(), false,
                        consumer(workerChannel, true));
                }
                log.info("Problem job Rabbit consumers started: importQueue={}, importChannels={}, "
                        + "publishQueue={}, publishChannels={}",
                    properties.getImportQueue(), importConsumers, properties.getPublishQueue(), publishConsumers);
                while (running.get() && connection.isOpen()) Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Problem job Rabbit connection unavailable, retrying: {}", e.getMessage());
                try { Thread.sleep(2000); } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private DefaultConsumer consumer(Channel channel, boolean publish) {
        return new DefaultConsumer(channel) {
            @Override public void handleDelivery(String consumerTag, Envelope envelope,
                                                 AMQP.BasicProperties rabbitProperties, byte[] body)
                throws IOException {
                long tag = envelope.getDeliveryTag();
                String payload = new String(body, StandardCharsets.UTF_8).strip();
                try {
                    if (publish) {
                        String[] parts = payload.split("\\|", 2);
                        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                            channel.basicReject(tag, false);
                            return;
                        }
                        publishProcessor.process(parts[0], parts[1]);
                    } else {
                        if (payload.isBlank()) {
                            channel.basicReject(tag, false);
                            return;
                        }
                        importProcessor.process(payload);
                    }
                    channel.basicAck(tag, false);
                } catch (Exception e) {
                    log.error("Unexpected problem job delivery failure: publish={}, payload={}",
                        publish, payload, e);
                    channel.basicReject(tag, false);
                }
            }
        };
    }

    private void declareTopology(Channel channel) throws IOException {
        channel.exchangeDeclare(properties.getExchange(), "direct", true, false, null);
        Map<String, Object> mainArgs = Map.of(
            "x-dead-letter-exchange", properties.getExchange(),
            "x-dead-letter-routing-key", DEAD_ROUTING);
        channel.queueDeclare(properties.getImportQueue(), true, false, false, mainArgs);
        channel.queueDeclare(properties.getPublishQueue(), true, false, false, mainArgs);
        channel.queueDeclare(properties.getDeadQueue(), true, false, false, null);
        channel.queueBind(properties.getImportQueue(), properties.getExchange(),
            ProblemJobProperties.IMPORT_ROUTING);
        channel.queueBind(properties.getPublishQueue(), properties.getExchange(),
            ProblemJobProperties.PUBLISH_ROUTING);
        channel.queueBind(properties.getDeadQueue(), properties.getExchange(), DEAD_ROUTING);
    }

    @PreDestroy
    public void close() {
        running.set(false);
        if (consumerExecutor != null) consumerExecutor.shutdownNow();
        synchronized (this) {
            closePublisher();
        }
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
