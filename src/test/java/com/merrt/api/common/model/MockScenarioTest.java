package com.merrt.api.common.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockScenarioTest {

    @Test
    void blankHeaderDefaultsToSuccess() {
        assertThat(MockScenario.fromHeader(null)).isEqualTo(MockScenario.SUCCESS);
        assertThat(MockScenario.fromHeader("")).isEqualTo(MockScenario.SUCCESS);
        assertThat(MockScenario.fromHeader("   ")).isEqualTo(MockScenario.SUCCESS);
    }

    @Test
    void kebabCaseHeaderIsResolved() {
        assertThat(MockScenario.fromHeader("not-found")).isEqualTo(MockScenario.NOT_FOUND);
        assertThat(MockScenario.fromHeader("payment-declined")).isEqualTo(MockScenario.PAYMENT_DECLINED);
    }

    @Test
    void enumNameHeaderIsResolved() {
        assertThat(MockScenario.fromHeader("TIMEOUT")).isEqualTo(MockScenario.TIMEOUT);
        assertThat(MockScenario.fromHeader("SERVER_ERROR")).isEqualTo(MockScenario.SERVER_ERROR);
    }

    @Test
    void unknownHeaderFallsBackToSuccess() {
        assertThat(MockScenario.fromHeader("nonsense-value")).isEqualTo(MockScenario.SUCCESS);
    }

    @Test
    void failureFlagIsCorrect() {
        assertThat(MockScenario.SUCCESS.isFailure()).isFalse();
        assertThat(MockScenario.TIMEOUT.isFailure()).isTrue();
        assertThat(MockScenario.NOT_FOUND.isFailure()).isTrue();
    }
}
