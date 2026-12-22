/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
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
package org.mvel3.parser.antlr4;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.ClassExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import org.antlr.v4.runtime.tree.TerminalNode;

import java.util.ArrayList;
import java.util.List;

final class OOPathCodeGenerator {

    private static final String OOPATH_RUNTIME = "org.mvel3.oopath.OOPathRuntime";
    private static final String OOPATH_PREDICATE = "org.mvel3.oopath.OOPathPredicate";
    private static final String PATTERN_STEP = "org.mvel3.oopath.PatternStep";
    private static final String PATTERN_NFA = "org.mvel3.oopath.PatternNFA";
    private static final String FINDER = "org.mvel3.oopath.Finder";

    private OOPathCodeGenerator() {}

    static Node generate(Mvel3Parser.OoPathNavigationExpressionContext ctx, Mvel3ToJavaParserVisitor visitor) {
        Expression root = (Expression) visitor.visit(ctx.expression());
        List<Mvel3Parser.OoPathSegmentContext> segments = ctx.ooPathSegment();

        Expression currentExpr = root;
        boolean currentIsCollection = false;

        int i = 0;
        while (i < segments.size()) {
            Mvel3Parser.OoPathSegmentContext segment = segments.get(i);

            if (isGraphPatternSegment(segment)) {
                List<Mvel3Parser.OoPathSegmentContext> graphSegments = new ArrayList<>();
                while (i < segments.size() && isGraphPatternSegment(segments.get(i))) {
                    graphSegments.add(segments.get(i));
                    i++;
                }
                currentExpr = generateFinderExpression(currentExpr, graphSegments);
                currentIsCollection = true;
            } else {
                String property = segment.identifier() != null ? segment.identifier().getText() : null;
                boolean hasPredicate = segment.expression() != null;

                if (property == null) {
                    // predicate-only segment: [expr]
                    // For now, skip — not common in transpiler path
                    i++;
                    continue;
                }

                if (currentIsCollection) {
                    if (hasPredicate) {
                        currentExpr = runtimeCall("navigateAllAndFilter", currentExpr,
                                new StringLiteralExpr(property), predicateExpr(segment.expression()));
                    } else {
                        currentExpr = runtimeCall("navigateAll", currentExpr, new StringLiteralExpr(property));
                    }
                } else {
                    if (hasPredicate) {
                        currentExpr = runtimeCall("navigateAndFilter", currentExpr,
                                new StringLiteralExpr(property), predicateExpr(segment.expression()));
                    } else {
                        currentExpr = runtimeCall("navigate", currentExpr, new StringLiteralExpr(property));
                    }
                    currentIsCollection = true;
                }
                i++;
            }
        }

        return currentExpr;
    }

    private static boolean isGraphPatternSegment(Mvel3Parser.OoPathSegmentContext segment) {
        if (segment.LT() != null && segment.GT() != null) return true;
        if (segment.RANGE_EXCL() != null) return true;
        if (segment.MUL() != null && segment.identifier() == null) return true;
        if (segment.graphPatternAlternation() != null) return true;
        if (segment.graphPatternQuantifier() != null) return true;
        return false;
    }

    private static Expression generateFinderExpression(Expression root,
                                                       List<Mvel3Parser.OoPathSegmentContext> graphSegments) {
        List<Expression> stepExprs = new ArrayList<>();
        String selectionTypeName = null;

        for (Mvel3Parser.OoPathSegmentContext segment : graphSegments) {
            collectStepExpressions(segment, stepExprs);
            String sel = findSelectionTypeName(segment);
            if (sel != null) selectionTypeName = sel;
        }

        if (selectionTypeName == null) selectionTypeName = "Object";

        // PatternNFA.compile(java.util.List.of(step1, step2, ...))
        Expression listOfSteps = new MethodCallExpr(
                new NameExpr("java.util.List"), "of",
                NodeList.nodeList(stepExprs));

        Expression nfaCompile = new MethodCallExpr(
                new NameExpr(PATTERN_NFA), "compile",
                NodeList.nodeList(listOfSteps));

        // SelectionType.class
        Expression typeClass = new ClassExpr(new ClassOrInterfaceType(null, selectionTypeName));

        // new Finder<>(root, nfa, SelectionType.class)
        Expression finderNew = new ObjectCreationExpr(null,
                new ClassOrInterfaceType(null, FINDER),
                NodeList.nodeList(root, nfaCompile, typeClass));

        // .toList()
        return new MethodCallExpr(finderNew, "toList");
    }

    private static void collectStepExpressions(Mvel3Parser.OoPathSegmentContext segment,
                                               List<Expression> steps) {
        // ..<Type>[pred] sugar → wildcard().star() + select(Type.class).where(pred)
        if (segment.RANGE_EXCL() != null) {
            steps.add(new MethodCallExpr(stepCall("wildcard"), "star"));
            Expression selStep = selectCall(segment.identifier().getText());
            if (segment.expression() != null) {
                selStep = applyWhereExpr(selStep, segment.expression());
            }
            steps.add(selStep);
            return;
        }

        // <Type>[pred] → select(Type.class).where(pred)
        if (segment.LT() != null && segment.GT() != null && segment.graphPatternAlternation() == null) {
            Expression selStep = selectCall(segment.identifier().getText());
            if (segment.expression() != null) {
                selStep = applyWhereExpr(selStep, segment.expression());
            }
            steps.add(selStep);
            return;
        }

        // * with quantifier → wildcard().quantifier()
        if (segment.MUL() != null && segment.identifier() == null) {
            Expression step = stepCall("wildcard");
            step = applyQuantifierExpr(step, segment.graphPatternQuantifier());
            steps.add(step);
            return;
        }

        // (alternation) with quantifier → group(...).quantifier()
        if (segment.graphPatternAlternation() != null) {
            Expression step = generateGroupExpr(segment.graphPatternAlternation());
            step = applyQuantifierExpr(step, segment.graphPatternQuantifier());
            steps.add(step);
            return;
        }

        // Type with quantifier[pred] → type(Type.class).quantifier().where(pred)
        if (segment.graphPatternQuantifier() != null && segment.identifier() != null) {
            Expression step = typeCall(segment.identifier().getText());
            step = applyQuantifierExpr(step, segment.graphPatternQuantifier());
            if (segment.expression() != null) {
                step = applyWhereExpr(step, segment.expression());
            }
            steps.add(step);
        }
    }

    private static Expression generateGroupExpr(Mvel3Parser.GraphPatternAlternationContext altCtx) {
        List<Expression> alternativeListExprs = new ArrayList<>();
        for (Mvel3Parser.GraphPatternSequenceContext seqCtx : altCtx.graphPatternSequence()) {
            List<Expression> seqStepExprs = new ArrayList<>();
            for (Mvel3Parser.GraphPatternStepContext stepCtx : seqCtx.graphPatternStep()) {
                Expression step = generateAtomExpr(stepCtx.graphPatternAtom());
                step = applyQuantifierExpr(step, stepCtx.graphPatternQuantifier());
                if (stepCtx.expression() != null) {
                    step = applyWhereExpr(step, stepCtx.expression());
                }
                seqStepExprs.add(step);
            }
            alternativeListExprs.add(new MethodCallExpr(
                    new NameExpr("java.util.List"), "of",
                    NodeList.nodeList(seqStepExprs)));
        }
        return new MethodCallExpr(new NameExpr(PATTERN_STEP), "group",
                NodeList.nodeList(alternativeListExprs));
    }

    private static Expression generateAtomExpr(Mvel3Parser.GraphPatternAtomContext atomCtx) {
        if (atomCtx.MUL() != null) {
            return stepCall("wildcard");
        }
        if (atomCtx.LT() != null) {
            return selectCall(atomCtx.identifier().getText());
        }
        if (atomCtx.graphPatternAlternation() != null) {
            return generateGroupExpr(atomCtx.graphPatternAlternation());
        }
        return typeCall(atomCtx.identifier().getText());
    }

    private static Expression applyQuantifierExpr(Expression step,
                                                  Mvel3Parser.GraphPatternQuantifierContext qCtx) {
        if (qCtx == null) return step;
        if (qCtx.MUL() != null) return new MethodCallExpr(step, "star");
        if (qCtx.ADD() != null) return new MethodCallExpr(step, "plus");
        if (qCtx.QUESTION() != null) return new MethodCallExpr(step, "optional");
        List<TerminalNode> literals = qCtx.DECIMAL_LITERAL();
        if (literals.size() == 1) {
            return new MethodCallExpr(step, "times",
                    NodeList.nodeList(new IntegerLiteralExpr(literals.get(0).getText())));
        }
        if (literals.size() == 2) {
            return new MethodCallExpr(step, "range",
                    NodeList.nodeList(new IntegerLiteralExpr(literals.get(0).getText()),
                            new IntegerLiteralExpr(literals.get(1).getText())));
        }
        return step;
    }

    private static Expression applyWhereExpr(Expression step,
                                             Mvel3Parser.ExpressionContext predExpr) {
        String predicateText = predExpr.getText();
        Expression predicate = new MethodCallExpr(new NameExpr(OOPATH_PREDICATE), "create",
                NodeList.nodeList(new StringLiteralExpr(predicateText)));
        return new MethodCallExpr(step, "where", NodeList.nodeList(predicate));
    }

    private static String findSelectionTypeName(Mvel3Parser.OoPathSegmentContext segment) {
        if (segment.RANGE_EXCL() != null && segment.identifier() != null) {
            return segment.identifier().getText();
        }
        if (segment.LT() != null && segment.GT() != null && segment.identifier() != null
                && segment.graphPatternAlternation() == null) {
            return segment.identifier().getText();
        }
        // Check inside group for selection steps
        if (segment.graphPatternAlternation() != null) {
            return findSelectionInAlternation(segment.graphPatternAlternation());
        }
        return null;
    }

    private static String findSelectionInAlternation(Mvel3Parser.GraphPatternAlternationContext altCtx) {
        for (Mvel3Parser.GraphPatternSequenceContext seqCtx : altCtx.graphPatternSequence()) {
            for (Mvel3Parser.GraphPatternStepContext stepCtx : seqCtx.graphPatternStep()) {
                Mvel3Parser.GraphPatternAtomContext atom = stepCtx.graphPatternAtom();
                if (atom.LT() != null && atom.identifier() != null) {
                    return atom.identifier().getText();
                }
                if (atom.graphPatternAlternation() != null) {
                    String sel = findSelectionInAlternation(atom.graphPatternAlternation());
                    if (sel != null) return sel;
                }
            }
        }
        return null;
    }

    private static Expression stepCall(String method) {
        return new MethodCallExpr(new NameExpr(PATTERN_STEP), method);
    }

    private static Expression typeCall(String typeName) {
        Expression typeClass = new ClassExpr(new ClassOrInterfaceType(null, typeName));
        return new MethodCallExpr(new NameExpr(PATTERN_STEP), "type",
                NodeList.nodeList(typeClass));
    }

    private static Expression selectCall(String typeName) {
        Expression typeClass = new ClassExpr(new ClassOrInterfaceType(null, typeName));
        return new MethodCallExpr(new NameExpr(PATTERN_STEP), "select",
                NodeList.nodeList(typeClass));
    }

    private static Expression predicateExpr(Mvel3Parser.ExpressionContext predExpr) {
        String predicateText = predExpr.getText();
        return new MethodCallExpr(new NameExpr(OOPATH_PREDICATE), "create",
                NodeList.nodeList(new StringLiteralExpr(predicateText)));
    }

    private static Expression runtimeCall(String method, Expression... args) {
        return new MethodCallExpr(new NameExpr(OOPATH_RUNTIME), method,
                NodeList.nodeList(args));
    }
}
