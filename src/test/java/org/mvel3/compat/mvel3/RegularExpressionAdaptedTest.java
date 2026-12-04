/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.compat.mvel3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Porting of RegularExpressionTests from MVEL2 adapted for MVEL3.
 *
 * <p>Adaptations:
 * <ul>
 *   <li><b>regex-operator</b>: {@code ~=} is replaced by {@code .matches(..)} method call.</li>
 *   <li><b>single-quote-string</b>: single-quoted string literals use double quotes.</li>
 *   <li><b>block-syntax</b>: variable declarations use {@code var}, blocks use {@code return}.</li>
 * </ul>
 */
public class RegularExpressionAdaptedTest {

    @Test
    public void testRegExpOK() {
        MVEL mvel = new MVEL();
        assertThat(mvel.executeExpression("\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\")", Set.of(), Map.of())).isEqualTo(true);
        assertThat(mvel.executeExpression("1 == 0 || (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", Set.of(), Map.of())).isEqualTo(true);
        assertThat(mvel.executeExpression("\"Hello\".matches(\"[a-zA-Z]{0,5}\")", Set.of(), Map.of())).isEqualTo(true);
    }

    @Test
    public void testRegExpPreCompiledBug() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "\"Hello\".toUpperCase().matches(\"[a-zA-Z]{0,5}\")", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    public void testRegExpOrBug() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "1 == 0 || (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    public void testRegExpAndBug() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "1 == 1 && (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    public void testRegExSurroundedByBrackets() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "x.matches(\"f.*\")", Boolean.class, Set.of(), Map.of("x", Type.type(String.class)));
        assertThat(eval.eval(Map.of("x", "foobie"))).isTrue();
    }

    @Test
    public void testMVEL231() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var Q8152405 = \"1\"; return Q8152405 != null && Q8152405.matches(\"^[0-9]$\");",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    public void testParsingStability4() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var vv = \"Edson\"; return !(vv.matches(\"Mark\"));",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    public void testRegExOR() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "os.matches(\"windows|unix\")", Boolean.class, Set.of(), Map.of("os", Type.type(String.class)));
        assertThat(eval.eval(Map.of("os", "windows"))).isTrue();
    }

    @Test
    public void testRegExOR2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "\"windows\".matches(\"windows|unix\")", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    public void testRegExMatch() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var test = \"foo\"; var ex = \"f.*\"; return test.matches(ex);",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }
}
