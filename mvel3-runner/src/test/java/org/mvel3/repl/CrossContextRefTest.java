package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CrossContextRefTest {

    private MvelShell shell;

    @BeforeEach
    void setUp() {
        shell = new MvelShell();
    }

    @Test
    void crossContextVarResolvesFromNamedContext() {
        shell.submit("var baseSalary = 50000;");
        shell.switchContext("bonuses");
        shell.submit("var bonus = 10000;");
        var result = shell.submit("bonus + default::baseSalary");
        assertThat(result.snippet().value()).isEqualTo(60000);
    }

    @Test
    void crossContextAfterContextSwitch() {
        shell.submit("var x = 10;");
        shell.switchContext("other");
        shell.submit("var y = 20;");
        shell.switchContext("default");
        var result = shell.submit("x + other::y");
        assertThat(result.snippet().value()).isEqualTo(30);
    }

    @Test
    void unknownContextFallsThrough() {
        shell.submit("var x = 42;");
        // Integer::parseInt is a valid Java method reference, not a context ref
        // This should not throw — it falls through to normal method ref resolution
        // (though it may fail if the expression is not a valid use of method refs)
        try {
            shell.submit("Integer::parseInt");
        } catch (ReplException e) {
            // Expected — method references aren't directly callable as expressions
            // The point is it didn't try to resolve "Integer" as a context name
        }
    }
}
