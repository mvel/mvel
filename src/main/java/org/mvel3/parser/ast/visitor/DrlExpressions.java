package org.mvel3.parser.ast.visitor;

import java.util.Optional;
import java.util.function.Consumer;
import static com.github.javaparser.utils.CodeGenerationUtils.f;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.body.BodyDeclaration;

public final class DrlExpressions {

    private DrlExpressions() {
    }

    public static boolean isRuleDeclaration(BodyDeclaration e) {
        return e instanceof RuleDeclaration;
    }

    public static RuleDeclaration asRuleDeclaration(BodyDeclaration e) {
        if (!(e instanceof RuleDeclaration)) {
            throw new IllegalStateException(f("%s is not RuleDeclaration, it is %s", e, e.getClass().getSimpleName()));
        }
        return (RuleDeclaration) e;
    }

    public static Optional<RuleDeclaration> toRuleDeclaration(BodyDeclaration e) {
        return e instanceof RuleDeclaration ? Optional.of((RuleDeclaration) e) : Optional.empty();
    }

    public static void ifRuleDeclaration(BodyDeclaration e, Consumer<RuleDeclaration> action) {
        if (e instanceof RuleDeclaration)
            action.accept((RuleDeclaration) e);
    }
}
