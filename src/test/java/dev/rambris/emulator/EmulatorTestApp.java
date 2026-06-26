package dev.rambris.emulator;

import dev.rambris.cloud.pubsub.EnablePubSubListeners;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnablePubSubListeners
class EmulatorTestApp {}
