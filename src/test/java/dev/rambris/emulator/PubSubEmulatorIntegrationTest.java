package dev.rambris.emulator;

import com.google.cloud.spring.pubsub.PubSubAdmin;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.cloud.spring.pubsub.support.converter.JacksonPubSubMessageConverter;
import com.google.cloud.spring.pubsub.support.converter.PubSubMessageConverter;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.gcloud.PubSubEmulatorContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = {EmulatorTestApp.class, PubSubEmulatorIntegrationTest.TopicSetup.class})
@Testcontainers
class PubSubEmulatorIntegrationTest {

    @Container
    static PubSubEmulatorContainer emulator = new PubSubEmulatorContainer(
            DockerImageName.parse("gcr.io/google.com/cloudsdktool/google-cloud-cli:441.0.0-emulators")
    );

    @DynamicPropertySource
    static void emulatorProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.gcp.pubsub.emulator-host", emulator::getEmulatorEndpoint);
        registry.add("spring.cloud.gcp.project-id", () -> "test-project");
    }

    @Autowired PubSubTemplate pubSubTemplate;
    @Autowired EmulatorListenerService listenerService;

    @BeforeEach
    void reset() {
        listenerService.reset();
    }

    @Test
    void successfulDeliveryDeserializesPayloadAndExtractsHeader() throws Exception {
        pubSubTemplate.publish("success-topic", new Order("ord-1", 99), Map.of("x-source", "web")).get();

        assertThat(listenerService.successLatch.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(listenerService.capturedOrder.get()).isEqualTo(new Order("ord-1", 99));
        assertThat(listenerService.capturedSource.get()).isEqualTo("web");
    }

    @Test
    void listenerExceptionNacksMessageAndRedeliverySucceeds() throws Exception {
        pubSubTemplate.publish("retry-topic", new Order("ord-2", 10)).get();

        // latch counts down only when the second delivery (after nack) completes successfully
        assertThat(listenerService.retryLatch.await(15, TimeUnit.SECONDS)).isTrue();
        // shouldFail was flipped on first delivery, confirming the message was delivered twice
        assertThat(listenerService.shouldFail.get()).isFalse();
    }

    @Test
    void malformedJsonIsAckedWithoutCallingListenerAndIsNotRedelivered() throws Exception {
        pubSubTemplate.publish("bad-json-topic", PubsubMessage.newBuilder()
                .setData(ByteString.copyFromUtf8("{ this is not json "))
                .build()).get();

        // give the emulator time to deliver and the subscriber time to process
        Thread.sleep(3_000);
        assertThat(listenerService.badJsonCalled.get())
                .as("listener must not be called for unparseable payload")
                .isFalse();
    }

    @Test
    void missingRequiredHeaderIsAckedWithoutCallingListenerAndIsNotRedelivered() throws Exception {
        // publish without the x-required header
        pubSubTemplate.publish("missing-header-topic", PubsubMessage.newBuilder()
                .setData(ByteString.copyFromUtf8("irrelevant"))
                .build()).get();

        Thread.sleep(3_000);
        assertThat(listenerService.missingHeaderCalled.get())
                .as("listener must not be called when a required header is absent")
                .isFalse();
    }

    // Creates topics and subscriptions at phase MAX_VALUE-1, before PubSubListenerRegistry (MAX_VALUE) subscribes
    @TestConfiguration
    static class TopicSetup {

        @Bean
        PubSubMessageConverter pubSubMessageConverter() {
            return new JacksonPubSubMessageConverter(new ObjectMapper());
        }

        @Autowired
        PubSubAdmin admin;

        @Bean
        SmartLifecycle topicCreator() {
            return new SmartLifecycle() {
                private boolean running = false;

                @Override
                public void start() {
                    for (String[] pair : new String[][]{
                            {"success-topic",        "success-sub"},
                            {"retry-topic",          "retry-sub"},
                            {"bad-json-topic",       "bad-json-sub"},
                            {"missing-header-topic", "missing-header-sub"},
                    }) {
                        admin.createTopic(pair[0]);
                        admin.createSubscription(pair[1], pair[0]);
                    }
                    running = true;
                }

                @Override public void stop() { running = false; }
                @Override public boolean isRunning() { return running; }
                @Override public int getPhase() { return Integer.MAX_VALUE - 1; }
            };
        }
    }
}
