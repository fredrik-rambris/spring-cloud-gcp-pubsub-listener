/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.myapp;

import dev.rambris.cloud.pubsub.EnablePubSubListeners;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnablePubSubListeners
public class Application {
    static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
