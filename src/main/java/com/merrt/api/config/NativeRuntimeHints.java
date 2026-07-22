package com.merrt.api.config;

import com.merrt.api.common.model.ResponseModel;
import com.merrt.api.security.auth.TokenRequest;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

/**
 * GraalVM Native Image hints to ensure reflection-based JSON serialization 
 * and dynamic resource loading work correctly in a static binary.
 */
@Configuration
@ImportRuntimeHints(NativeRuntimeHints.MerrtHintsRegistrar.class)
public class NativeRuntimeHints {

    static class MerrtHintsRegistrar implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            // Register models for reflection (Jackson serialization)
            hints.reflection().registerType(ResponseModel.class);
            hints.reflection().registerType(TokenRequest.class);
            
            // Register all mock JSON resources
            hints.resources().registerPattern("mocks/**/*.json");
            hints.resources().registerPattern("i18n/*.json");
            
            // Register standard security classes that might be missed
            hints.reflection().registerType(com.merrt.api.security.jwt.JwtService.class);
        }
    }
}
