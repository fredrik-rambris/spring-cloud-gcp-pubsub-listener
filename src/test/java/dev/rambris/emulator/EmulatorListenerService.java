package dev.rambris.emulator;

import dev.rambris.cloud.pubsub.annotation.Header;
import dev.rambris.cloud.pubsub.annotation.Payload;
import dev.rambris.cloud.pubsub.annotation.PubSubListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Component
class EmulatorListenerService {

    // success scenario
    volatile CountDownLatch successLatch = new CountDownLatch(1);
    final AtomicReference<Order> capturedOrder = new AtomicReference<>();
    final AtomicReference<String> capturedSource = new AtomicReference<>();

    // retry scenario — throws on first delivery, succeeds on second
    volatile CountDownLatch retryLatch = new CountDownLatch(1);
    final AtomicBoolean shouldFail = new AtomicBoolean(true);

    // bad JSON — listener must never be called
    final AtomicBoolean badJsonCalled = new AtomicBoolean(false);

    // missing required header — listener must never be called
    final AtomicBoolean missingHeaderCalled = new AtomicBoolean(false);

    void reset() {
        successLatch = new CountDownLatch(1);
        capturedOrder.set(null);
        capturedSource.set(null);
        retryLatch = new CountDownLatch(1);
        shouldFail.set(true);
        badJsonCalled.set(false);
        missingHeaderCalled.set(false);
    }

    @PubSubListener(subscription = "success-sub")
    void onSuccess(@Payload Order order, @Header("x-source") String source) {
        capturedOrder.set(order);
        capturedSource.set(source);
        successLatch.countDown();
    }

    @PubSubListener(subscription = "retry-sub")
    void onRetry(@Payload Order order) {
        if (shouldFail.compareAndSet(true, false)) {
            throw new RuntimeException("simulated transient failure");
        }
        retryLatch.countDown();
    }

    @PubSubListener(subscription = "bad-json-sub")
    void onBadJson(@Payload Order order) {
        badJsonCalled.set(true);
    }

    @PubSubListener(subscription = "missing-header-sub")
    void onMissingHeader(@Header("x-required") String header) {
        missingHeaderCalled.set(true);
    }
}
