package org.mvel3.interpreter;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ParserBaseVisitor;

import java.math.BigDecimal;
import java.math.BigInteger;

public class Mvel3InterpreterVisitor extends Mvel3ParserBaseVisitor<Object> {

    private final String expression;
    private EvalContext evalContext;

    public Mvel3InterpreterVisitor(String expression) {
        this.expression = expression;
    }

    public Object evaluate(ParseTree tree, EvalContext ctx) {
        this.evalContext = ctx;
        return visit(tree);
    }

    @Override
    public Object visitMvelStart(Mvel3Parser.MvelStartContext ctx) {
        if (ctx.mvelExpression() != null) {
            return visit(ctx.mvelExpression());
        }
        if (ctx.block() != null) {
            try {
                return visit(ctx.block());
            } catch (ReturnValue rv) {
                return rv.getValue();
            }
        }
        return null;
    }

    @Override
    public Object visitMvelExpression(Mvel3Parser.MvelExpressionContext ctx) {
        return visit(ctx.expression());
    }

    @Override
    public Object visitPrimaryExpression(Mvel3Parser.PrimaryExpressionContext ctx) {
        return visit(ctx.primary());
    }

    @Override
    public Object visitPrimary(Mvel3Parser.PrimaryContext ctx) {
        if (ctx.literal() != null) {
            return visit(ctx.literal());
        }
        if (ctx.identifier() != null) {
            String name = ctx.identifier().getText();
            if (!evalContext.hasVariable(name)) {
                throw createException("Undefined variable: " + name, ctx);
            }
            return evalContext.getVariable(name);
        }
        if (ctx.LPAREN() != null) {
            return visit(ctx.expression());
        }
        throw createException("Unsupported primary expression: " + ctx.getText(), ctx);
    }

    @Override
    public Object visitLiteral(Mvel3Parser.LiteralContext ctx) {
        if (ctx.NULL_LITERAL() != null) return null;
        if (ctx.BOOL_LITERAL() != null) return Boolean.parseBoolean(ctx.getText());

        if (ctx.STRING_LITERAL() != null) {
            String text = ctx.getText();
            return text.substring(1, text.length() - 1);
        }

        if (ctx.CHAR_LITERAL() != null) {
            String text = ctx.getText();
            return text.charAt(1);
        }

        if (ctx.DECIMAL_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                return Long.parseLong(text.substring(0, text.length() - 1));
            }
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                return Long.parseLong(text);
            }
        }

        if (ctx.HEX_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                return Long.parseUnsignedLong(text.substring(2, text.length() - 1), 16);
            }
            return Integer.parseUnsignedInt(text.substring(2), 16);
        }

        if (ctx.OCT_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                return Long.parseLong(text.substring(1, text.length() - 1), 8);
            }
            return Integer.parseInt(text.substring(1), 8);
        }

        if (ctx.BINARY_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                return Long.parseLong(text.substring(2, text.length() - 1), 2);
            }
            return Integer.parseInt(text.substring(2), 2);
        }

        if (ctx.FLOAT_LITERAL() != null || ctx.HEX_FLOAT_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("f") || text.endsWith("F")) {
                return Float.parseFloat(text);
            }
            return Double.parseDouble(text);
        }

        if (ctx.BigDecimalLiteral() != null) {
            String text = ctx.getText();
            return new BigDecimal(text.substring(0, text.length() - 1));
        }

        if (ctx.BigIntegerLiteral() != null) {
            String text = ctx.getText();
            return new BigInteger(text.substring(0, text.length() - 1));
        }

        throw createException("Unsupported literal: " + ctx.getText(), ctx);
    }

    @Override
    public Object visitBinaryOperatorExpression(Mvel3Parser.BinaryOperatorExpressionContext ctx) {
        String op = ctx.bop != null ? ctx.bop.getText() : ctx.getChild(1).getText();
        try {
            if ("=".equals(op)) {
                return handleAssignment(ctx);
            }

            Object left = visit(ctx.expression(0));
            if ("&&".equals(op)) {return toBoolean(left) && toBoolean(visit(ctx.expression(1)));}
            if ("||".equals(op)) {return toBoolean(left) || toBoolean(visit(ctx.expression(1)));}

            Object right = visit(ctx.expression(1));
            return switch (op) {
                case "+" -> ArithmeticOps.add(left, right);
                case "-" -> ArithmeticOps.subtract(left, right);
                case "*" -> ArithmeticOps.multiply(left, right);
                case "/" -> ArithmeticOps.divide(left, right);
                case "%" -> ArithmeticOps.modulo(left, right);
                case "==" -> objectEquals(left, right);
                case "!=" -> !objectEquals(left, right);
                case "<" -> compareNumbers(left, right) < 0;
                case ">" -> compareNumbers(left, right) > 0;
                case "<=" -> compareNumbers(left, right) <= 0;
                case ">=" -> compareNumbers(left, right) >= 0;
                default -> throw createException("Unsupported operator: " + op, ctx);
            };
        } catch (InterpreterException e) {
            throw e;
        } catch (Exception e) {
            throw wrapException(e, ctx);
        }
    }

    private Object handleAssignment(Mvel3Parser.BinaryOperatorExpressionContext ctx) {
        Mvel3Parser.ExpressionContext leftExpr = ctx.expression(0);
        String                        varName  = extractAssignmentTarget(leftExpr);
        if (varName == null) {
            throw createException("Invalid assignment target: " + leftExpr.getText(), ctx);
        }
        Object value = visit(ctx.expression(1));
        evalContext.setVariable(varName, value);
        return value;
    }

    private String extractAssignmentTarget(Mvel3Parser.ExpressionContext expr) {
        if (expr instanceof Mvel3Parser.PrimaryExpressionContext primary) {
            Mvel3Parser.PrimaryContext pc = primary.primary();
            if (pc.identifier() != null) {
                return pc.identifier().getText();
            }
        }
        return null;
    }


    static boolean toBoolean(Object val) {
        if (val instanceof Boolean b) return b;
        if (val == null) return false;
        throw new IllegalArgumentException("Cannot convert to boolean: " + val);
    }

    private static boolean objectEquals(Object left, Object right) {
        if (left == null) return right == null;
        if (right == null) return false;
        if (left instanceof Number l && right instanceof Number r) {
            return Double.compare(l.doubleValue(), r.doubleValue()) == 0;
        }
        return left.equals(right);
    }

    @SuppressWarnings("unchecked")
    private static int compareNumbers(Object left, Object right) {
        if (left instanceof Number nl && right instanceof Number nr) {
            return Double.compare(nl.doubleValue(), nr.doubleValue());
        }
        if (left instanceof Comparable l && right instanceof Comparable r) {
            return l.compareTo(r);
        }
        throw new IllegalArgumentException(
                "Cannot compare " + ArithmeticOps.typeName(left) + " and " + ArithmeticOps.typeName(right));
    }

    @Override
    public Object visitUnaryOperatorExpression(Mvel3Parser.UnaryOperatorExpressionContext ctx) {
        String op = ctx.prefix.getText();
        Object value = visit(ctx.expression());
        try {
            return switch (op) {
                case "-" -> ArithmeticOps.negate(value);
                case "+" -> value;
                case "!" -> !toBoolean(value);
                case "~" -> {
                    if (value instanceof Integer i) yield ~i;
                    if (value instanceof Long l) yield ~l;
                    throw createException("Cannot bitwise complement: " + value, ctx);
                }
                default -> throw createException("Unsupported unary operator: " + op, ctx);
            };
        } catch (InterpreterException e) {
            throw e;
        } catch (Exception e) {
            throw wrapException(e, ctx);
        }
    }

    @Override
    public Object visitTernaryExpression(Mvel3Parser.TernaryExpressionContext ctx) {
        Object condition = visit(ctx.expression(0));
        if (toBoolean(condition)) {
            return visit(ctx.expression(1));
        } else {
            return visit(ctx.expression(2));
        }
    }

    @Override
    public Object visitMemberReferenceExpression(Mvel3Parser.MemberReferenceExpressionContext ctx) {
        Object target = visit(ctx.expression());
        if (target == null) {
            throw createException("Cannot access member on null", ctx);
        }

        if (ctx.methodCall() != null) {
            String methodName = ctx.methodCall().identifier().getText();
            Object[] args = evaluateArguments(ctx.methodCall().arguments());
            try {
                return MethodInvoker.invoke(target, methodName, args);
            } catch (Exception e) {
                throw wrapException(e, ctx);
            }
        }

        if (ctx.identifier() != null) {
            String propName = ctx.identifier().getText();
            return resolveProperty(target, propName, ctx);
        }

        throw createException("Unsupported member reference: " + ctx.getText(), ctx);
    }

    @Override
    public Object visitMethodCallExpression(Mvel3Parser.MethodCallExpressionContext ctx) {
        String methodName = ctx.methodCall().identifier().getText();
        Object[] args = evaluateArguments(ctx.methodCall().arguments());
        throw createException("Standalone method calls not yet supported: " + methodName, ctx);
    }

    @Override
    public Object visitExpressionLambda(Mvel3Parser.ExpressionLambdaContext ctx) {
        var lambdaCtx = ctx.lambdaExpression();
        var paramsCtx = lambdaCtx.lambdaParameters();

        java.util.List<String> paramNames = new java.util.ArrayList<>();
        for (var id : paramsCtx.identifier()) {
            paramNames.add(id.getText());
        }

        org.antlr.v4.runtime.tree.ParseTree body;
        if (lambdaCtx.lambdaBody().expression() != null) {
            body = lambdaCtx.lambdaBody().expression();
        } else {
            body = lambdaCtx.lambdaBody().block();
        }

        return new InterpretedLambda(paramNames, body, evalContext, expression);
    }

    @Override
    public Object visitMethodReferenceExpression(Mvel3Parser.MethodReferenceExpressionContext ctx) {
        String methodName = ctx.identifier() != null ? ctx.identifier().getText() : null;

        if (ctx.expression() != null) {
            if (ctx.expression() instanceof Mvel3Parser.PrimaryExpressionContext pec
                && pec.primary().identifier() != null) {
                String name = pec.primary().identifier().getText();
                if (evalContext.hasVariable(name)) {
                    Object target = evalContext.getVariable(name);
                    return new InterpretedMethodReference(target, methodName);
                }
                Class<?> type = evalContext.resolveClass(name);
                return new InterpretedMethodReference(type, methodName);
            }
            Object target = visit(ctx.expression());
            if (target == null) {
                throw createException("Cannot create method reference on null", ctx);
            }
            return new InterpretedMethodReference(target, methodName);
        }

        if (ctx.typeType() != null) {
            if (ctx.NEW() != null) {
                throw createException("Constructor references not yet supported", ctx);
            }
            String   typeName = ctx.typeType().getText();
            Class<?> type     = evalContext.resolveClass(typeName);
            return new InterpretedMethodReference(type, methodName);
        }

        if (ctx.classType() != null) {
            throw createException("Constructor references not yet supported", ctx);
        }

        throw createException("Unsupported method reference: " + ctx.getText(), ctx);
    }


    @Override
    public Object visitBlock(Mvel3Parser.BlockContext ctx) {
        Object result = null;
        for (Mvel3Parser.BlockStatementContext bs : ctx.blockStatement()) {
            result = visitBlockStatement(bs);
        }
        return result;
    }

    @Override
    public Object visitBlockStatement(Mvel3Parser.BlockStatementContext ctx) {
        if (ctx.localVariableDeclaration() != null) {
            return visitLocalVariableDeclaration(ctx.localVariableDeclaration());
        }
        if (ctx.statement() != null) {
            return visitStatement(ctx.statement());
        }
        return null;
    }

    @Override
    public Object visitStatement(Mvel3Parser.StatementContext ctx) {
        if (ctx.blockLabel != null) {
            return visit(ctx.blockLabel);
        }
        if (ctx.IF() != null) {
            return handleIfStatement(ctx);
        }
        if (ctx.RETURN() != null) {
            Object value = ctx.expression().isEmpty() ? null : visit(ctx.expression(0));
            throw new ReturnValue(value);
        }
        if (ctx.THROW() != null) {
            Object thrown = visit(ctx.expression(0));
            if (thrown instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(String.valueOf(thrown));
        }
        if (ctx.statementExpression != null) {
            return visit(ctx.statementExpression);
        }
        throw createException("Unsupported statement: " + ctx.getText(), ctx);
    }

    private Object handleIfStatement(Mvel3Parser.StatementContext ctx) {
        Object condition = visit(ctx.expression(0));
        if (toBoolean(condition)) {
            return visit(ctx.statement(0));
        } else if (ctx.ELSE() != null) {
            return visit(ctx.statement(1));
        }
        return null;
    }

    @Override
    public Object visitLocalVariableDeclaration(Mvel3Parser.LocalVariableDeclarationContext ctx) {
        if (ctx.VAR() != null) {
            String name  = ctx.identifier().getText();
            Object value = visit(ctx.expression());
            evalContext.setVariable(name, value);
            return value;
        }
        if (ctx.variableDeclarators() != null) {
            Object lastValue = null;
            for (Mvel3Parser.VariableDeclaratorContext decl : ctx.variableDeclarators().variableDeclarator()) {
                String name  = decl.variableDeclaratorId().identifier().getText();
                Object value = null;
                if (decl.variableInitializer() != null && decl.variableInitializer().expression() != null) {
                    value = visit(decl.variableInitializer().expression());
                }
                evalContext.setVariable(name, value);
                lastValue = value;
            }
            return lastValue;
        }
        return null;
    }


    private Object resolveProperty(Object target, String name, ParserRuleContext ctx) {
        for (PropertyResolver resolver : evalContext.getResolvers()) {
            if (resolver.canResolve(target, name)) {
                return resolver.resolve(target, name);
            }
        }
        throw createException(
                "Cannot resolve property '" + name + "' on " + target.getClass().getName(), ctx);
    }

    private Object[] evaluateArguments(Mvel3Parser.ArgumentsContext argsCtx) {
        if (argsCtx == null || argsCtx.expressionList() == null) {
            return new Object[0];
        }
        return argsCtx.expressionList().expression().stream()
                .map(this::visit)
                .toArray();
    }

    protected EvalContext getEvalContext() {
        return evalContext;
    }

    protected InterpreterException createException(String message, ParserRuleContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        return new InterpreterException(message, line, column, expression, ctx.getText(), null);
    }

    protected InterpreterException wrapException(Exception e, ParserRuleContext ctx) {
        if (e instanceof InterpreterException ie) return ie;
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        return new InterpreterException(e.getMessage(), line, column, expression, ctx.getText(), e);
    }
}
