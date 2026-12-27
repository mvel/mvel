package org.mvel3.interpreter;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.ClassFilter;
import org.mvel3.ClassFilterException;
import org.mvel3.operator.OperatorRegistry;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks a parsed script before it runs, for what compiled mode reports when it compiles: operators that are not
 * registered, and classes that the {@link ClassFilter} rejects. All rejected classes are reported together.
 * <p>
 * The types of values are only known when the script runs, so {@link EvalContext#checkMember} checks those.
 */
final class InterpreterValidator {

    private static final String REASON = "is not permitted by the configured ClassFilter";

    private final EvalContext      types;
    private final Set<String>      variables;
    private final ClassFilter      filter;
    private final OperatorRegistry operators;

    private final Map<String, ClassFilterException.Violation> violations = new LinkedHashMap<>();

    /**
     * @param types resolves the type names, without a filter
     */
    InterpreterValidator(EvalContext types, Set<String> variables, ClassFilter filter, OperatorRegistry operators) {
        this.types     = types;
        this.variables = variables;
        this.filter    = filter;
        this.operators = operators;
    }

    void validate(ParseTree tree, Set<String> imports, Set<String> staticImports) {
        if (filter != null) {
            for (String name : imports) {
                if (!name.endsWith(".*")) {check(name, null);} // what a package import brings in is checked where it is used
            }
            for (String name : staticImports) {
                check(name.substring(0, Math.max(0, name.lastIndexOf('.'))), null);
            }
        }
        visit(tree);
        if (!violations.isEmpty()) {
            throw new ClassFilterException(new ArrayList<>(violations.values()));
        }
    }

    static ClassFilterException rejected(Class<?> type, ParserRuleContext ctx) {
        return new ClassFilterException(List.of(violation(type, ctx)));
    }

    private static ClassFilterException.Violation violation(Class<?> type, ParserRuleContext ctx) {
        return new ClassFilterException.Violation(type.getName(),
                                                  ctx == null ? -1 : ctx.getStart().getLine(),
                                                  ctx == null ? -1 : ctx.getStart().getCharPositionInLine() + 1,
                                                  REASON);
    }

    private void visit(ParseTree node) {
        if (node instanceof Mvel3Parser.InfixOperatorExpressionContext infix) {
            boolean imperfect = infix.TILDE() != null;
            String  name      = infix.infixIdentifier().getText();
            if (operator(operators, name, imperfect) == null && (imperfect || !isBuiltIn(infix))) {
                throw new IllegalStateException(unknownOperator(name, imperfect));
            }
        } else if (node instanceof Mvel3Parser.ImperfectOperatorExpressionContext symbolic) {
            if (operator(operators, symbolic.bop.getText(), true) == null) {
                throw new IllegalStateException(unknownOperator(symbolic.bop.getText(), true));
            }
        }
        if (filter != null) {
            checkNames(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            visit(node.getChild(i));
        }
    }

    static org.mvel3.operator.OperatorDescriptor operator(OperatorRegistry registry, String name, boolean imperfect) {
        if (registry == null) {return null;}
        return imperfect ? registry.getImperfect(name) : registry.get(name);
    }

    static String unknownOperator(String name, boolean imperfect) {
        return imperfect
               ? "Unknown imperfect operator '~" + name + "'. Register an imperfect variant via MVELBuilder.addOperator()."
               : "Unknown operator '" + name + "'. Register it via MVELBuilder.addOperator().";
    }

    /** Whether it is an 'in', or a cast before an index, such as (Foo) list[0], which parses as an operator. */
    static boolean isBuiltIn(Mvel3Parser.InfixOperatorExpressionContext ctx) {
        return "in".equals(ctx.infixIdentifier().getText()) || isCastOfIndex(ctx);
    }

    static boolean isCastOfIndex(Mvel3Parser.InfixOperatorExpressionContext ctx) {
        return ctx.expression(0) instanceof Mvel3Parser.PrimaryExpressionContext left
               && left.primary().LPAREN() != null
               && left.primary().expression() instanceof Mvel3Parser.PrimaryExpressionContext inner
               && inner.primary().identifier() != null
               && ctx.expression(1) instanceof Mvel3Parser.ListCreationLiteralExpressionContext list
               && list.listCreationLiteral().listElement().size() == 1;
    }

    private void checkNames(ParseTree node) {
        if (node instanceof Mvel3Parser.ClassOrInterfaceTypeContext type) {
            check(withoutGenerics(type.getText()), type);
        } else if (node instanceof Mvel3Parser.CreatedNameContext created) {
            check(withoutGenerics(created.getText()), created);
        } else if (node instanceof Mvel3Parser.QualifiedNameContext name) {
            check(name.getText(), name);
        } else if (node instanceof Mvel3Parser.PrimaryContext primary && primary.identifier() != null) {
            check(primary.getText(), primary);
        } else if (node instanceof Mvel3Parser.MemberReferenceExpressionContext member && member.identifier() != null
                   && member.getText().matches("[\\w$.]+")) {
            check(member.getText(), member);
        }
    }

    private static String withoutGenerics(String type) {
        StringBuilder result = new StringBuilder();
        int           depth  = 0;
        for (char c : type.toCharArray()) {
            if (c == '<') {depth++;} else if (c == '>') {depth--;} else if (depth == 0) {result.append(c);}
        }
        return result.toString();
    }

    private void check(String name, ParserRuleContext ctx) {
        String first = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
        if (variables.contains(first)) {return;}
        Class<?> type;
        try {
            type = types.resolveClass(name);
        } catch (IllegalArgumentException e) {
            return; // not a class
        }
        if (!type.isPrimitive() && !filter.accept(type)) {
            ClassFilterException.Violation violation = violation(type, ctx);
            violations.putIfAbsent(violation.toString(), violation);
        }
    }
}
