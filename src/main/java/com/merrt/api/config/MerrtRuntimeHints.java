package com.merrt.api.config;

import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * GraalVM Native Image hints for the merrt mock engine.
 *
 * <p>Registers the {@code mocks/**} resource tree so JSON files are embedded
 * in the native image. Spring Boot 3.4's AOT engine handles reflective
 * binding for records and Jackson out of the box; this class focuses on
 * resource registration that the AOT engine cannot infer.</p>
 */
@Component
@ImportRuntimeHints(MerrtRuntimeHints.Registrar.class)
public class MerrtRuntimeHints {

    public static class Registrar implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(@NonNull RuntimeHints hints, @Nullable ClassLoader classLoader) {
            hints.resources().registerPattern("mocks/*");
            hints.resources().registerPattern("mocks/**/*.json");
            hints.resources().registerPattern("mocks/**/*");
        }
    }
}
