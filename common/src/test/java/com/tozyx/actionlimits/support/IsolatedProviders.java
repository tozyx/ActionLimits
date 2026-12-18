package com.tozyx.actionlimits.support;

import com.tozyx.actionlimits.internal.rule.RuleRegistrationRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.MockedStatic;

import static org.mockito.Mockito.mockStatic;

/** Isolates provider registrations without reopening the production registry. */
public abstract class IsolatedProviders {
    private MockedStatic<RuleRegistrationRegistry> scope;

    @BeforeEach
    protected void isolateProviders() {
        var registry = new RuleRegistrationRegistry();
        scope = mockStatic(RuleRegistrationRegistry.class);
        scope.when(RuleRegistrationRegistry::global).thenReturn(registry);
    }

    @AfterEach
    protected void restoreProviders() {
        scope.close();
    }
}
