package org.mvel3.parser.antlr4.mveltojavaparser;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.ComponentPatternExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.ThrowStmt;
import com.github.javaparser.ast.type.ReferenceType;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;

import java.util.ArrayList;
import java.util.List;

public final class SwitchConverter {

    private SwitchConverter() {
    }

    public static Node convertSwitchExpression(
            final Mvel3Parser.SwitchExpressionContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // switchExpression: SWITCH '(' expression ')' '{' switchLabeledRule* '}'
        Expression selector = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression());

        NodeList<SwitchEntry> entries = new NodeList<>();
        if (ctx.switchLabeledRule() != null) {
            for (Mvel3Parser.SwitchLabeledRuleContext ruleCtx : ctx.switchLabeledRule()) {
                entries.add(processSwitchLabeledRule(ruleCtx, mvel3toJavaParserVisitor));
            }
        }

        SwitchExpr switchExpr = new SwitchExpr(selector, entries);
        switchExpr.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
        return switchExpr;
    }

    public static Node convertSwitchStatementExpression(
            final Mvel3Parser.StatementContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // Handle switch statement: SWITCH '(' expression ')' '{' switchBlockStatementGroup* switchLabel* '}'
        Expression selector = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression(0));

        SwitchStmt switchStmt = new SwitchStmt();
        switchStmt.setSelector(selector);
        switchStmt.setTokenRange(TokenRangeConverter.createTokenRange(ctx));

        NodeList<SwitchEntry> entries = new NodeList<>();

        // Process switchBlockStatementGroups
        if (ctx.switchBlockStatementGroup() != null) {
            for (Mvel3Parser.SwitchBlockStatementGroupContext groupCtx : ctx.switchBlockStatementGroup()) {
                entries.addAll(processSwitchBlockStatementGroup(groupCtx, mvel3toJavaParserVisitor));
            }
        }

        // Process standalone switchLabels (if any)
        if (ctx.switchLabel() != null) {
            for (Mvel3Parser.SwitchLabelContext labelCtx : ctx.switchLabel()) {
                SwitchEntry entry = processSwitchLabel(labelCtx, mvel3toJavaParserVisitor);
                if (entry != null) {
                    entries.add(entry);
                }
            }
        }

        switchStmt.setEntries(entries);
        return switchStmt;
    }

    private static SwitchEntry processSwitchLabeledRule(
            final Mvel3Parser.SwitchLabeledRuleContext ruleCtx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // switchLabeledRule: CASE (expressionList | NULL_LITERAL (',' DEFAULT)? | casePattern (',' casePattern)* guard?) (ARROW | COLON) switchRuleOutcome
        //                 | DEFAULT (ARROW | COLON) switchRuleOutcome

        NodeList<Expression> labels = new NodeList<>();
        boolean isArrow = ruleCtx.ARROW() != null;

        if (ruleCtx.CASE() != null) {
            if (ruleCtx.expressionList() != null) {
                // case expr1, expr2, ... ->
                for (Mvel3Parser.ExpressionContext exprCtx : ruleCtx.expressionList().expression()) {
                    labels.add((Expression) mvel3toJavaParserVisitor.visit(exprCtx));
                }
            } else if (ruleCtx.NULL_LITERAL() != null) {
                labels.add(new NullLiteralExpr());
            } else if (ruleCtx.casePattern() != null && !ruleCtx.casePattern().isEmpty()) {
                for (Mvel3Parser.CasePatternContext casePatternCtx : ruleCtx.casePattern()) {
                    labels.add(processCasePattern(casePatternCtx, mvel3toJavaParserVisitor));
                }
            }
        }
        // DEFAULT has empty labels

        // Determine entry type and process switchRuleOutcome
        Mvel3Parser.SwitchRuleOutcomeContext outcomeCtx = ruleCtx.switchRuleOutcome();
        NodeList<Statement> statements = new NodeList<>();
        SwitchEntry.Type entryType;

        if (outcomeCtx.block() != null) {
            entryType = isArrow ? SwitchEntry.Type.BLOCK : SwitchEntry.Type.STATEMENT_GROUP;
            BlockStmt block = (BlockStmt) BlockConverter.convertBlock(outcomeCtx.block(), mvel3toJavaParserVisitor);
            if (isArrow) {
                statements.add(block); // "case 1 -> { ... }" is not Java without its braces
            } else {
                statements.addAll(block.getStatements());
            }
        } else {
            // blockStatement*
            if (isArrow) {
                // For arrow cases with a single expression, determine the type
                if (outcomeCtx.blockStatement() != null && outcomeCtx.blockStatement().size() == 1) {
                    Node node = BlockConverter.convertBlockStatement(outcomeCtx.blockStatement(0), mvel3toJavaParserVisitor);
                    if (node instanceof Statement stmt) {
                        if (stmt instanceof ThrowStmt) {
                            entryType = SwitchEntry.Type.THROWS_STATEMENT;
                        } else if (stmt instanceof ExpressionStmt) {
                            entryType = SwitchEntry.Type.EXPRESSION;
                        } else {
                            entryType = SwitchEntry.Type.STATEMENT_GROUP;
                        }
                        statements.add(stmt);
                    } else {
                        entryType = SwitchEntry.Type.STATEMENT_GROUP;
                    }
                } else {
                    entryType = SwitchEntry.Type.STATEMENT_GROUP;
                    processStatementGroup(outcomeCtx, statements, mvel3toJavaParserVisitor);
                }
            } else {
                entryType = SwitchEntry.Type.STATEMENT_GROUP;
                processStatementGroup(outcomeCtx, statements, mvel3toJavaParserVisitor);
            }
        }

        SwitchEntry entry = new SwitchEntry(labels, entryType, statements);
        entry.setDefault(ruleCtx.NULL_LITERAL() != null && ruleCtx.DEFAULT() != null); // case null, default ->
        if (ruleCtx.guard() != null) {
            entry.setGuard((Expression) mvel3toJavaParserVisitor.visit(ruleCtx.guard().expression()));
        }
        entry.setTokenRange(TokenRangeConverter.createTokenRange(ruleCtx));
        return entry;
    }

    private static void processStatementGroup(
            final Mvel3Parser.SwitchRuleOutcomeContext outcomeCtx,
            final NodeList<Statement> statements,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        if (outcomeCtx.blockStatement() != null) {
            for (Mvel3Parser.BlockStatementContext blockStmtCtx : outcomeCtx.blockStatement()) {
                Node node = BlockConverter.convertBlockStatement(blockStmtCtx, mvel3toJavaParserVisitor);
                if (node instanceof Statement) {
                    statements.add((Statement) node);
                }
            }
        }
    }

    /** Each label is an entry. As in Java, those before the last one have no statements and fall through to it. */
    private static List<SwitchEntry> processSwitchBlockStatementGroup(
            final Mvel3Parser.SwitchBlockStatementGroupContext groupCtx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // switchBlockStatementGroup: (switchLabel ':')+ blockStatement+
        List<SwitchEntry> entries = new ArrayList<>();
        for (Mvel3Parser.SwitchLabelContext labelCtx : groupCtx.switchLabel()) {
            entries.add(processSwitchLabel(labelCtx, mvel3toJavaParserVisitor));
        }

        NodeList<Statement> statements = new NodeList<>();
        for (Mvel3Parser.BlockStatementContext blockStmtCtx : groupCtx.blockStatement()) {
            if (BlockConverter.convertBlockStatement(blockStmtCtx, mvel3toJavaParserVisitor) instanceof Statement statement) {
                statements.add(statement);
            }
        }
        entries.get(entries.size() - 1).setStatements(statements);
        return entries;
    }

    private static SwitchEntry processSwitchLabel(
            final Mvel3Parser.SwitchLabelContext labelCtx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // switchLabel: CASE (constantExpression | enumConstantName | typeType varName=IDENTIFIER) ':'
        //            | DEFAULT ':'

        if (labelCtx.CASE() != null) {
            // Case label
            NodeList<Expression> labels = new NodeList<>();

            if (labelCtx.constantExpression != null) {
                // case constantExpression:
                Expression caseExpr = (Expression) mvel3toJavaParserVisitor.visit(labelCtx.constantExpression);
                if (caseExpr != null) {
                    labels.add(caseExpr);
                }
            } else if (labelCtx.enumConstantName != null) {
                // case enumConstantName:
                String enumName = labelCtx.enumConstantName.getText();
                labels.add(new NameExpr(enumName));
            } else if (labelCtx.varName != null) {
                // case typeType varName:
                ReferenceType type = (ReferenceType) TypeConverter.convertTypeType(labelCtx.typeType(), mvel3toJavaParserVisitor);
                SimpleName name = new SimpleName(labelCtx.varName.getText());
                TypePatternExpr patternExpr = new TypePatternExpr(new NodeList<>(), type, name);
                patternExpr.setTokenRange(TokenRangeConverter.createTokenRange(labelCtx));
                labels.add(patternExpr);
            }

            SwitchEntry entry = new SwitchEntry(labels, SwitchEntry.Type.STATEMENT_GROUP, new NodeList<>());
            entry.setTokenRange(TokenRangeConverter.createTokenRange(labelCtx));
            return entry;

        } else if (labelCtx.DEFAULT() != null) {
            // Default label
            SwitchEntry entry = new SwitchEntry(new NodeList<>(), SwitchEntry.Type.STATEMENT_GROUP, new NodeList<>());
            entry.setTokenRange(TokenRangeConverter.createTokenRange(labelCtx));
            return entry;
        }

        return null;
    }

    private static Expression processCasePattern(
            final Mvel3Parser.CasePatternContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        // casePattern: pattern
        // pattern: variableModifier* typeType annotation* variableDeclarators
        //        | typeType '(' componentPatternList? ')'
        return processPattern(ctx.pattern(), mvel3toJavaParserVisitor);
    }

    private static Expression processPattern(
            final Mvel3Parser.PatternContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        return PatternConverter.convertPattern(ctx, mvel3toJavaParserVisitor);
    }

    private static ComponentPatternExpr processComponentPattern(
            final Mvel3Parser.ComponentPatternContext ctx,
            final Mvel3ToJavaParserVisitor mvel3toJavaParserVisitor) {
        return PatternConverter.convertComponentPattern(ctx, mvel3toJavaParserVisitor);
    }

}
