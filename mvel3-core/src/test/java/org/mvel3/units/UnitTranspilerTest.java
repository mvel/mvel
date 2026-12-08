package org.mvel3.units;

import org.junit.jupiter.api.Test;
import org.mvel3.TranspilerTest;

class UnitTranspilerTest implements TranspilerTest {

    @Test
    void bareSuffix_5s_transpilesToMethodCall() {
        test("var x = 5s;",
             "var x = s(\"5\");");
    }

    @Test
    void bareSuffix_5ms_transpilesToMethodCall() {
        test("var x = 5ms;",
             "var x = ms(\"5\");");
    }

    @Test
    void hashOnNumeric_transpilesToMethodCall() {
        test("var x = 5#s;",
             "var x = s(\"5\");");
    }

    @Test
    void hashOnString_transpilesToMethodCall() {
        test("var x = \"5\"#s;",
             "var x = s(\"5\");");
    }

    @Test
    void bareSuffix_floatLiteral_3point14s_transpilesToMethodCall() {
        test("var x = 3.14s;",
             "var x = s(\"3.14\");");
    }
}
