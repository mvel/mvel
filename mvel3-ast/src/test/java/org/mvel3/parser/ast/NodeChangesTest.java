package org.mvel3.parser.ast;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.observer.AstObserverAdapter;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.stmt.Statement;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.ast.expr.HashTagExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.RangeExpr;
import org.mvel3.parser.ast.expr.TupleExpr;
import org.mvel3.parser.ast.expr.WithStatement;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who observes a node of MVEL is told about each of its changes, like for the nodes of JavaParser.
 */
class NodeChangesTest {

    /** 1..10 becomes 1..&lt;10: no child changes, so only the notification tells it. */
    @Test
    void aRangeThatNoLongerIncludesItsEnd() {
        RangeExpr dosesPerDay = new RangeExpr(null, new IntegerLiteralExpr("1"), new IntegerLiteralExpr("10"), null, true);

        assertThat(changesOf(dosesPerDay, () -> dosesPerDay.setInclusive(false)))
                .containsExactly("OPERATOR: true -> false");
    }

    @Test
    void theElementsOfAList() {
        ListCreationLiteralExpression wards = new ListCreationLiteralExpression(null, new NodeList<>(new NameExpr("icu")));

        assertThat(changesOf(wards, () -> wards.setExpressions(new NodeList<>(new NameExpr("er")))))
                .containsExactly("ELEMENTS: [icu] -> [er]");
    }

    @Test
    void theRootOfAPath() {
        OOPathExpr patients = new OOPathExpr(new NameExpr("hospital"), new NodeList<>());

        assertThat(changesOf(patients, () -> patients.setRoot(new NameExpr("clinic"))))
                .containsExactly("SCOPE: hospital -> clinic");
    }

    @Test
    void theQualifierOfAHashTag() {
        HashTagExpr dose = new HashTagExpr(new IntegerLiteralExpr("5"), new SimpleName("mg"));

        assertThat(changesOf(dose, () -> dose.setQualifier("metric")))
                .containsExactly("QUALIFIER: null -> metric");
    }

    @Test
    void theTargetOfAWithStatement() {
        WithStatement update = new WithStatement(null, new NameExpr("patient"), new NodeList<Statement>());

        assertThat(changesOf(update, () -> update.setTarget(new NameExpr("doctor"))))
                .containsExactly("TARGET: patient -> doctor");
    }

    @Test
    void operandsCanBeRemoved() {
        Expression step = new IntegerLiteralExpr("2");
        RangeExpr everyOtherDay = new RangeExpr(null, new IntegerLiteralExpr("1"), new IntegerLiteralExpr("7"), step, true);
        assertThat(everyOtherDay.remove(step)).isTrue();
        assertThat(everyOtherDay.getStep()).isEmpty();

        Expression pulse = new NameExpr("pulse");
        TupleExpr vitals = new TupleExpr(new NodeList<>(new NameExpr("temperature"), pulse));
        assertThat(vitals.remove(pulse)).isTrue();
        assertThat(vitals.getElements()).hasSize(1);
    }

    private static List<String> changesOf(Node node, Runnable change) {
        List<String> changes = new ArrayList<>();
        node.register(new AstObserverAdapter() {
            @Override
            public void propertyChange(Node observed, ObservableProperty property, Object oldValue, Object newValue) {
                changes.add(property + ": " + text(oldValue) + " -> " + text(newValue));
            }
        });
        change.run();
        return changes;
    }

    /** Names are enough here, the nodes of MVEL cannot be printed without the printer of mvel3-core. */
    private static String text(Object value) {
        return value instanceof NodeList<?> list ? list.stream().map(NodeChangesTest::text).toList().toString()
                : value instanceof NameExpr name ? name.getNameAsString()
                : String.valueOf(value);
    }
}
