package org.mvel3.repl;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReplCommandTest {

    @Test
    void parseVarsCommand() {
        assertThat(ReplCommand.parse(":vars")).isEqualTo(ReplCommand.VARS);
    }

    @Test
    void parseResetCommand() {
        assertThat(ReplCommand.parse(":reset")).isEqualTo(ReplCommand.RESET);
    }

    @Test
    void parseHelpCommand() {
        assertThat(ReplCommand.parse(":help")).isEqualTo(ReplCommand.HELP);
    }

    @Test
    void parseExitCommand() {
        assertThat(ReplCommand.parse(":exit")).isEqualTo(ReplCommand.EXIT);
    }

    @Test
    void parseRemoveWithArg() {
        assertThat(ReplCommand.parse(":remove Point")).isEqualTo(ReplCommand.REMOVE);
        assertThat(ReplCommand.argumentOf(":remove Point")).isEqualTo("Point");
    }

    @Test
    void parseDepsWithArg() {
        assertThat(ReplCommand.parse(":deps x")).isEqualTo(ReplCommand.DEPS);
        assertThat(ReplCommand.argumentOf(":deps x")).isEqualTo("x");
    }

    @Test
    void parseLoadWithPath() {
        assertThat(ReplCommand.parse(":load data.json")).isEqualTo(ReplCommand.LOAD);
        assertThat(ReplCommand.argumentOf(":load data.json")).isEqualTo("data.json");
    }

    @Test
    void unknownCommandReturnsNull() {
        assertThat(ReplCommand.parse(":unknown")).isNull();
    }

    @Test
    void nonCommandReturnsNull() {
        assertThat(ReplCommand.parse("var x = 10")).isNull();
    }

    @Test
    void emptyStringReturnsNull() {
        assertThat(ReplCommand.parse("")).isNull();
    }

    @Test
    void nullReturnsNull() {
        assertThat(ReplCommand.parse(null)).isNull();
    }

    @Test
    void caseInsensitive() {
        assertThat(ReplCommand.parse(":VARS")).isEqualTo(ReplCommand.VARS);
        assertThat(ReplCommand.parse(":Vars")).isEqualTo(ReplCommand.VARS);
    }

    @Test
    void argumentOfNoArg() {
        assertThat(ReplCommand.argumentOf(":vars")).isNull();
    }

    @Test
    void parseContextCommand() {
        assertThat(ReplCommand.parse(":context")).isEqualTo(ReplCommand.CONTEXT);
        assertThat(ReplCommand.parse(":context customers")).isEqualTo(ReplCommand.CONTEXT);
        assertThat(ReplCommand.argumentOf(":context customers")).isEqualTo("customers");
    }

    @Test
    void parseContextsCommand() {
        assertThat(ReplCommand.parse(":contexts")).isEqualTo(ReplCommand.CONTEXTS);
    }

}
