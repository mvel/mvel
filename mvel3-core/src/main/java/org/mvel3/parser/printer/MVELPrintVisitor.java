/*
 * Copyright 2019 Red Hat, Inc. and/or its affiliates.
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
 *
 *
 */

package org.mvel3.parser.printer;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.comments.Comment;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.printer.DefaultPrettyPrinterVisitor;
import com.github.javaparser.printer.SourcePrinter;
import com.github.javaparser.printer.configuration.DefaultPrinterConfiguration.ConfigOption;
import com.github.javaparser.printer.configuration.PrinterConfiguration;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.parser.ast.expr.AbstractContextStatement;
import org.mvel3.parser.ast.expr.BareSuffixExpr;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.CompactWithExpression;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.DrlxExpression;
import org.mvel3.parser.ast.expr.FullyQualifiedInlineCastExpr;
import org.mvel3.parser.ast.expr.HalfBinaryExpr;
import org.mvel3.parser.ast.expr.HalfPointFreeExpr;
import org.mvel3.parser.ast.expr.HashTagExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.InlineCastExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
import org.mvel3.parser.ast.expr.ModifyStatement;
import org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr;
import org.mvel3.parser.ast.expr.NullSafeMethodCallExpr;
import org.mvel3.parser.ast.expr.OOPathChunk;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.PointFreeExpr;
import org.mvel3.parser.ast.expr.RuleBody;
import org.mvel3.parser.ast.expr.RuleConsequence;
import org.mvel3.parser.ast.expr.RuleDeclaration;
import org.mvel3.parser.ast.expr.RuleJoinedPatterns;
import org.mvel3.parser.ast.expr.RulePattern;
import org.mvel3.parser.ast.expr.WithStatement;
import org.mvel3.parser.ast.visitor.DrlVoidVisitor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.github.javaparser.utils.PositionUtils.sortByBeginPosition;

public class MVELPrintVisitor extends DefaultPrettyPrinterVisitor implements DrlVoidVisitor<Void> {


    public MVELPrintVisitor(PrinterConfiguration prettyPrinterConfiguration) {
        super(prettyPrinterConfiguration);
    }

    public MVELPrintVisitor(PrinterConfiguration prettyPrinterConfiguration, SourcePrinter printer) {
        super(prettyPrinterConfiguration, printer);
    }


    @Override
    public <N extends com.github.javaparser.ast.Node> void visitExtensionNode(N n, Void arg) {
        if (n instanceof InlineCastExpr) {
            visit((InlineCastExpr) n, arg);
            return;
        }
        if (n instanceof BigDecimalLiteralExpr) {
            visit((BigDecimalLiteralExpr) n, arg);
            return;
        }
        if (n instanceof BigIntegerLiteralExpr) {
            visit((BigIntegerLiteralExpr) n, arg);
            return;
        }
        if (n instanceof CompactWithExpression) {
            visit((CompactWithExpression) n, arg);
            return;
        }
        if (n instanceof DrlNameExpr) {
            visit((DrlNameExpr) n, arg);
            return;
        }
        if (n instanceof DrlxExpression) {
            visit((DrlxExpression) n, arg);
            return;
        }
        if (n instanceof FullyQualifiedInlineCastExpr) {
            visit((FullyQualifiedInlineCastExpr) n, arg);
            return;
        }
        if (n instanceof HalfBinaryExpr) {
            visit((HalfBinaryExpr) n, arg);
            return;
        }
        if (n instanceof HalfPointFreeExpr) {
            visit((HalfPointFreeExpr) n, arg);
            return;
        }
        if (n instanceof InfixOperatorExpr) {
            visit((InfixOperatorExpr) n, arg);
            return;
        }
        if (n instanceof ListCreationLiteralExpressionElement) {
            visit((ListCreationLiteralExpressionElement) n, arg);
            return;
        }
        if (n instanceof ListCreationLiteralExpression) {
            visit((ListCreationLiteralExpression) n, arg);
            return;
        }
        if (n instanceof MapCreationLiteralExpressionKeyValuePair) {
            visit((MapCreationLiteralExpressionKeyValuePair) n, arg);
            return;
        }
        if (n instanceof MapCreationLiteralExpression) {
            visit((MapCreationLiteralExpression) n, arg);
            return;
        }
        if (n instanceof ModifyStatement) {
            visit((ModifyStatement) n, arg);
            return;
        }
        if (n instanceof NullSafeFieldAccessExpr) {
            visit((NullSafeFieldAccessExpr) n, arg);
            return;
        }
        if (n instanceof NullSafeMethodCallExpr) {
            visit((NullSafeMethodCallExpr) n, arg);
            return;
        }
        if (n instanceof OOPathChunk) {
            visit((OOPathChunk) n, arg);
            return;
        }
        if (n instanceof OOPathExpr) {
            visit((OOPathExpr) n, arg);
            return;
        }
        if (n instanceof PointFreeExpr) {
            visit((PointFreeExpr) n, arg);
            return;
        }
        if (n instanceof BareSuffixExpr) {
            visit((BareSuffixExpr) n, arg);
            return;
        }
        if (n instanceof HashTagExpr) {
            visit((HashTagExpr) n, arg);
            return;
        }
        if (n instanceof org.mvel3.parser.ast.expr.RangeExpr) {
            visit((org.mvel3.parser.ast.expr.RangeExpr) n, arg);
            return;
        }
        if (n instanceof org.mvel3.parser.ast.expr.FromEndExpr) {
            visit((org.mvel3.parser.ast.expr.FromEndExpr) n, arg);
            return;
        }
        if (n instanceof org.mvel3.parser.ast.expr.EndPositionExpr) {
            visit((org.mvel3.parser.ast.expr.EndPositionExpr) n, arg);
            return;
        }
        if (n instanceof org.mvel3.parser.ast.expr.TupleExpr) {
            visit((org.mvel3.parser.ast.expr.TupleExpr) n, arg);
            return;
        }
        if (n instanceof org.mvel3.parser.ast.type.TupleType) {
            visit((org.mvel3.parser.ast.type.TupleType) n, arg);
            return;
        }

        if (n instanceof org.mvel3.parser.ast.expr.LocalEnumDeclarationStmt) {
            visit((org.mvel3.parser.ast.expr.LocalEnumDeclarationStmt) n, arg);
            return;
        }
        if (n instanceof WithStatement) {
            visit((WithStatement) n, arg);
            return;
        }
        if (n instanceof RuleBody) {
            visit((RuleBody) n, arg);
            return;
        }
        if (n instanceof RuleConsequence) {
            visit((RuleConsequence) n, arg);
            return;
        }
        if (n instanceof RuleDeclaration) {
            visit((RuleDeclaration) n, arg);
            return;
        }
        if (n instanceof RuleJoinedPatterns) {
            visit((RuleJoinedPatterns) n, arg);
            return;
        }
        if (n instanceof RulePattern) {
            visit((RulePattern) n, arg);
            return;
        }
    }


    @Override
    public void visit( RuleDeclaration n, Void arg ) {
        printComment(n.getComment(), arg);

        for (AnnotationExpr ae : n.getAnnotations()) {
            ae.accept(this, arg);
            printer.print(" ");
        }

        printer.print("rule ");
        n.getName().accept(this, arg);
        printer.println(" {");
        n.getRuleBody().accept(this, arg);
        printer.println("}");
    }

    @Override
    public void visit( RuleBody ruleBody, Void arg ) {
    }

    @Override
    public void visit(RulePattern n, Void arg) {

    }

    @Override
    public void visit(RuleJoinedPatterns n, Void arg) {

    }

    @Override
    public void visit(OOPathChunk n, Void arg) {

    }

    @Override
    public void visit(RuleConsequence n, Void arg) {

    }

    @Override
    public void visit( InlineCastExpr inlineCastExpr, Void arg ) {
        printComment(inlineCastExpr.getComment(), arg);
        inlineCastExpr.getExpression().accept( this, arg );
        printer.print( "#" );
        inlineCastExpr.getType().accept( this, arg );
        printer.print( "#" );
    }

    @Override
    public void visit( FullyQualifiedInlineCastExpr inlineCastExpr, Void arg ) {
    }

    @Override
    public void visit( NullSafeFieldAccessExpr nullSafeFieldAccessExpr, Void arg ) {
        printComment(nullSafeFieldAccessExpr.getComment(), arg);
        nullSafeFieldAccessExpr.getScope().accept( this, arg );
        printer.print( "?." );
        nullSafeFieldAccessExpr.getName().accept( this, arg );
    }

    @Override
    public void visit(NullSafeMethodCallExpr nullSafeMethodCallExpr, Void arg) {
        printComment(nullSafeMethodCallExpr.getComment(), arg);
        Optional<Expression> scopeExpression = nullSafeMethodCallExpr.getScope();
        if (scopeExpression.isPresent()) {
            scopeExpression.get().accept( this, arg );
            printer.print("?.");
        }
        printTypeArgs(nullSafeMethodCallExpr, arg);
        nullSafeMethodCallExpr.getName().accept( this, arg );
        printArguments(nullSafeMethodCallExpr.getArguments(), arg);
    }

    @Override
    public void visit( PointFreeExpr pointFreeExpr, Void arg ) {
        printComment(pointFreeExpr.getComment(), arg);
        pointFreeExpr.getLeft().accept( this, arg );
        if(pointFreeExpr.isNegated()) {
            printer.print(" not");
        }
        printer.print(" ");
        pointFreeExpr.getOperator().accept( this, arg );
        if (pointFreeExpr.getArg1() != null) {
            printer.print("[");
            pointFreeExpr.getArg1().accept( this, arg );
            if (pointFreeExpr.getArg2() != null) {
                printer.print(",");
                pointFreeExpr.getArg2().accept( this, arg );
            }
            if (pointFreeExpr.getArg3() != null) {
                printer.print(",");
                pointFreeExpr.getArg3().accept( this, arg );
            }
            if (pointFreeExpr.getArg4() != null) {
                printer.print(",");
                pointFreeExpr.getArg4().accept( this, arg );
            }
            printer.print("]");
        }
        printer.print(" ");
        NodeList<Expression> rightExprs = pointFreeExpr.getRight();
        if (rightExprs.size() == 1) {
            rightExprs.get(0).accept( this, arg );
        } else {
            printer.print("(");
            if(rightExprs.isNonEmpty()) {
                rightExprs.get(0).accept(this, arg);
            }
            for (int i = 1; i < rightExprs.size(); i++) {
                printer.print(", ");
                rightExprs.get(i).accept( this, arg );
            }
            printer.print(")");
        }
    }


    public void visit(BareSuffixExpr bareSuffixExpr, Void arg) {
        printComment(bareSuffixExpr.getComment(), arg);
        bareSuffixExpr.getNumericLiteral().accept(this, arg);
        printer.print(bareSuffixExpr.getUnitName().asString());
    }

    public void visit(HashTagExpr hashTagExpr, Void arg) {
        printComment(hashTagExpr.getComment(), arg);
        hashTagExpr.getExpression().accept(this, arg);
        printer.print("#");
        if (hashTagExpr.getQualifier() != null) {
            printer.print(hashTagExpr.getQualifier());
            printer.print(".");
        }
        printer.print(hashTagExpr.getTag().asString());
        if (hashTagExpr.getArguments() != null && !hashTagExpr.getArguments().isEmpty()) {
            printer.print("(");
            for (int i = 0; i < hashTagExpr.getArguments().size(); i++) {
                if (i > 0) {printer.print(", ");}
                hashTagExpr.getArguments().get(i).accept(this, arg);
            }
            printer.print(")");
        }
    }

    public void visit(org.mvel3.parser.ast.expr.RangeExpr rangeExpr, Void arg) {
        printComment(rangeExpr.getComment(), arg);
        rangeExpr.getLeft().ifPresent(l -> l.accept(this, arg));
        printer.print(rangeExpr.isInclusive() ? ".." : "..<");
        rangeExpr.getRight().ifPresent(r -> r.accept(this, arg));
        rangeExpr.getStep().ifPresent(s -> {
            printer.print(" step ");
            s.accept(this, arg);
        });
    }

    public void visit(org.mvel3.parser.ast.expr.FromEndExpr fromEndExpr, Void arg) {
        printComment(fromEndExpr.getComment(), arg);
        printer.print("^");
        fromEndExpr.getOperand().accept(this, arg);
    }

    public void visit(org.mvel3.parser.ast.expr.EndPositionExpr endPositionExpr, Void arg) {
        printComment(endPositionExpr.getComment(), arg);
        printer.print("$");
    }

    public void visit(org.mvel3.parser.ast.expr.TupleExpr tupleExpr, Void arg) {
        printComment(tupleExpr.getComment(), arg);
        printer.print("(");
        for (int i = 0; i < tupleExpr.getElements().size(); i++) {
            if (i > 0) {
                printer.print(", ");
            }
            tupleExpr.getElements().get(i).accept(this, arg);
        }
        printer.print(")");
    }

    @Override
    public void visit(org.mvel3.parser.ast.type.TupleType tupleType, Void arg) {
        printComment(tupleType.getComment(), arg);
        printer.print("(");
        for (int i = 0; i < tupleType.getElementTypes().size(); i++) {
            if (i > 0) {
                printer.print(", ");
            }
            tupleType.getElementTypes().get(i).accept(this, arg);
        }
        printer.print(")");
    }


    @Override
    public void visit(DrlxExpression expr, Void arg) {
        if (expr.getBind() != null) {
            expr.getBind().accept( this, arg );
            printer.print( " : " );
        }
        expr.getExpr().accept(this, arg);
    }

    @Override
    public void visit(OOPathExpr oopathExpr, Void arg) {
        printComment(oopathExpr.getComment(), arg);
        if (oopathExpr.getRoot() != null) {
            oopathExpr.getRoot().accept(this, arg);
            printer.print("./");
        }
        NodeList<OOPathChunk> chunks = oopathExpr.getChunks();
        for (int i = 0; i < chunks.size(); i++) {
            final OOPathChunk chunk = chunks.get(i);
            if (i > 0) {
                printer.print("/");
            }
            if (oopathExpr.getRoot() == null) {
                printer.print(chunk.isSingleValue() ? "." : "/");
            }
            chunk.accept(this, arg);
            printer.print(chunk.getField().toString());

            if (chunk.getInlineCast().isPresent()) {
                printer.print("#");
                chunk.getInlineCast().get().accept(this, arg);
            }

            List<Expression>           condition = chunk.getConditions();
            final Iterator<Expression> iterator  = condition.iterator();
            if (!condition.isEmpty()) {
                printer.print("[");
                Expression first = iterator.next();
                first.accept(this, arg);
                while (iterator.hasNext()) {
                    printer.print(",");
                    iterator.next().accept(this, arg);
                }
                printer.print("]");
            }
        }
    }

    @Override
    public void visit(HalfBinaryExpr n, Void arg) {
        printComment(n.getComment(), arg);
        printer.print(n.getOperator().asString());
        printer.print(" ");
        n.getRight().accept(this, arg);
    }

    @Override
    public void visit(HalfPointFreeExpr pointFreeExpr, Void arg) {
        printComment(pointFreeExpr.getComment(), arg);
        if(pointFreeExpr.isNegated()) {
            printer.print("not ");
        }
        pointFreeExpr.getOperator().accept( this, arg );
        if (pointFreeExpr.getArg1() != null) {
            printer.print("[");
            pointFreeExpr.getArg1().accept( this, arg );
            if (pointFreeExpr.getArg2() != null) {
                printer.print(",");
                pointFreeExpr.getArg2().accept( this, arg );
            }
            if (pointFreeExpr.getArg3() != null) {
                printer.print(",");
                pointFreeExpr.getArg3().accept( this, arg );
            }
            if (pointFreeExpr.getArg4() != null) {
                printer.print(",");
                pointFreeExpr.getArg4().accept( this, arg );
            }
            printer.print("]");
        }
        printer.print(" ");
        NodeList<Expression> rightExprs = pointFreeExpr.getRight();
        if (rightExprs.size() == 1) {
            rightExprs.get(0).accept( this, arg );
        } else {
            printer.print("(");
            rightExprs.get(0).accept( this, arg );
            for (int i = 1; i < rightExprs.size(); i++) {
                printer.print(", ");
                rightExprs.get(i).accept( this, arg );
            }
            printer.print(")");
        }
    }

    @Override
    public void visit(BigDecimalLiteralExpr bigDecimalLiteralExpr, Void arg) {
        printer.print(bigDecimalLiteralExpr.getValue() + "B");
    }

    @Override
    public void visit(BigIntegerLiteralExpr bigIntegerLiteralExpr, Void arg) {
        printer.print(bigIntegerLiteralExpr.getValue() + "I");
    }

    @Override
    public void visit(ModifyStatement modifyExpression, Void arg) {
        printer.print("modify (");
        visitContextStatement(modifyExpression, arg);
    }

    @Override
    public void visit(org.mvel3.parser.ast.expr.LocalEnumDeclarationStmt local, Void arg) {
        local.getEnumDeclaration().accept(this, arg);
    }

    @Override
    public void visit(WithStatement withExpression, Void arg) {
        printer.print("with (");
        visitContextStatement(withExpression, arg);
    }

    @Override
    public void visit(CompactWithExpression compactWith, Void arg) {
        compactWith.getTarget().accept(this, arg);
        printer.print("{");
        NodeList<AssignExpr> assignments = compactWith.getAssignments();
        for (int i = 0; i < assignments.size(); i++) {
            AssignExpr a = assignments.get(i);
            printer.print(PrintUtil.printNode(a.getTarget()));
            printer.print(" = ");
            printer.print(PrintUtil.printNode(a.getValue()));
            if (i < assignments.size() - 1) {
                printer.print(", ");
            }
        }
        printer.print("}");
    }

    public <T extends AbstractContextStatement, R extends Expression> void visitContextStatement(AbstractContextStatement<T, R> contextExpression, Void arg) {
        contextExpression.getTarget().accept(this, arg);
        printer.print(") { ");

        String expressionWithComma = contextExpression.getExpressions()
                                                   .stream()
                                                   .filter(Objects::nonNull)
                                                   .filter(Statement::isExpressionStmt)
                                                   .map(n -> PrintUtil.printNode(n.asExpressionStmt().getExpression()))
                                                   .collect(Collectors.joining("; "));

        printer.print(expressionWithComma);
        if (!contextExpression.getExpressions().isEmpty()) {
            printer.print(";");
        }
        printer.print(" }");
    }

    public void printComment(final Optional<Comment> comment, final Void arg) {
        comment.ifPresent(c -> c.accept(this, arg));
    }


    @Override
    public void visit(InfixOperatorExpr n, Void arg) {
        n.getLeft().accept(this, arg);
        printer.print(" ");
        if (n.isImperfect()) printer.print("~");
        printer.print(n.getOperator().asString());
        if (!n.getArguments().isEmpty()) {
            printer.print("(");
            for (int i = 0; i < n.getArguments().size(); i++) {
                if (i > 0) printer.print(", ");
                n.getArguments().get(i).accept(this, arg);
            }
            printer.print(")");
        }
        printer.print(" ");
        n.getRight().accept(this, arg);
    }

    @Override
    public void visit(DrlNameExpr n, Void arg) {
        printComment(n.getComment(), arg);
        java.util.stream.IntStream.range(0, n.getBackReferencesCount()).forEach(s -> printer.print("../"));
        n.getName().accept(this, arg);
    }

    @Override
    public void visit(final CharLiteralExpr n, final Void arg) {
        printOrphanCommentsBeforeThisChildNode(n);
        printComment(n.getComment(), arg);

        printString(n.getValue(), "'");
    }

    private void printString(String value, String quotes) {
        printer.print(quotes + value + quotes);
    }

    @Override
    public void visit(final DoubleLiteralExpr n, final Void arg) {
        printOrphanCommentsBeforeThisChildNode(n);
        printComment(n.getComment(), arg);
        printLiteral(n.getValue());
    }

    @Override
    public void visit(final StringLiteralExpr n, final Void arg) {
        printOrphanCommentsBeforeThisChildNode(n);
        printComment(n.getComment(), arg);

        printString(n.getValue(), "\"");
    }

    private void printLiteral(String value) {
        printer.print(value);
//        if (egressType == BigDecimal.class) {
//            printer.print("BigDecimal.valueOf(" + value+ ")");
//        } else if (targetType == BigInteger.class) {
//            printer.print("BigInteger.valueOf(" + value + ")");
//        } else {
//            printer.print(value);
//        }
    }

    @Override
    public void visit(final IntegerLiteralExpr n, final Void arg) {
        printOrphanCommentsBeforeThisChildNode(n);
        printComment(n.getComment(), arg);
        printLiteral(n.getValue());
    }

    @Override
    public void visit(final LongLiteralExpr n, final Void arg) {
        printOrphanCommentsBeforeThisChildNode(n);
        printComment(n.getComment(), arg);
        printLiteral(n.getValue());
    }

//
//
//    public static class Holder {
//        static Holder instance = new Holder();
//        static Holder get() {
//            return instance;
//        }
//        public Node node;
//    }
//
//    public static class BinaryExprTypes {
//        private BinaryExpr binaryExpr;
//        ResolvedType leftType;
//        ResolvedType rightType;
//
//        Expression left;
//        Expression right;
//
//        public BinaryExprTypes(BinaryExpr binaryExpr) {
//            this.binaryExpr = binaryExpr;
//        }
//
//        public BinaryExpr getBinaryExpr() {
//            return binaryExpr;
//        }
//
//        public Expression getLeft() {
//            return left;
//        }
//
//        public void setLeft(Expression left) {
//            this.left = left;
//            this.leftType = left.calculateResolvedType();
//        }
//
//        public Expression getRight() {
//            return right;
//        }
//
//        public void setRight(Expression right) {
//            this.right = right;
//            this.rightType = right.calculateResolvedType();
//        }
//
//        public ResolvedType getLeftType() {
//            return leftType;
//        }
//
//        public ResolvedType getRightType() {
//            return rightType;
//        }
//    }
//
//    public List<Node> getLeafs(final Expression e) {
//        List<Node> leafs = new ArrayList<>();
//
//        e.walk( n -> {
//            if (n.getChildNodes().isEmpty()) {
//                leafs.add(n);
//            }
//        });
//
//        return leafs;
//    }

//
//
//    public void findAndRewriteBinExpr(final List<Node> nodes) {
//        findAndRewriteBinExpr(nodes, new IdentityHashMap<>());
//    }
//
//    public void findAndRewriteBinExpr(final List<Node> nodes, Map<BinaryExpr, BinaryExprTypes> nodeMap) {
//        List<BinaryExprTypes> rewriteQueue = new ArrayList<>();
//
//        // Find the BinExpr, then if it has a BigNumber on atleast one branch then rewrite it.
//        nodes.stream().forEach( n -> findBinExprToRewrite(n, nodeMap, rewriteQueue));
//        rewriteQueue.stream().forEach( b -> rewrite(b));
//
//        List<Node> nextNodes = rewriteQueue.stream().map(b -> b.binaryExpr.getParentNode())
//                                           .filter(Optional::isPresent)
//                                           .map(Optional::get)
//                                           .collect(Collectors.toList());
//
//        rewriteQueue.clear();
//
//        if (!nextNodes.isEmpty()) {
//            findAndRewriteBinExpr(nextNodes, nodeMap);
//        }
//    }
//
//    @Override
//    public void visit(final IfStmt n, final Void arg) {
//        Expression condition = n.getCondition();
//        List<Node> nodes = getLeafs(condition);
//        findAndRewriteBinExpr(nodes);
//        super.visit(n, arg);
//    }

//    private void findBinExprToRewrite(Node n, Map<BinaryExpr, BinaryExprTypes> nodeMap, List<BinaryExprTypes> rewriteQueue) {
//        Holder.get().node = n;
//        // This nodeMap of BinaryExprTypes keeps track of the left and right iteration. Only once both the left
//        // and the right meets the BinaryExpr will it be rewritten.
//        final Node startNode = n;
//        n.findFirst(TreeTraversal.PARENTS, n2 -> {
//            Node prev = Holder.get().node;
//
//            if (n2 instanceof  BinaryExpr) {
//                BinaryExpr binEpr = (BinaryExpr) n2;
//                BinaryExprTypes types = nodeMap.computeIfAbsent(binEpr, k -> new BinaryExprTypes(k));
//
//                if ( prev == binEpr.getLeft() ) {
//                    types.setLeft(binEpr.getLeft());
//                } else if ( prev == binEpr.getRight() ) {
//                    System.out.println(startNode);
//                    types.setRight(binEpr.getRight());
//                }
//
//                if (types.getLeftType() != null && types.getRightType() != null) {
//                    nodeMap.remove(binEpr);
//                    rewriteQueue.add(types);
//                }
//                return Optional.of(n2);
//            }
//
//            Holder.get().node = n2;
//
//            return Optional.empty();
//
//        });
//    }

//    public void rewrite(BinaryExprTypes binExprTypes) {
//        Expression e1 = null;
//        Expression e2 = null;
//        if (isBigNumber(binExprTypes.leftType)) {
//            e1 = binExprTypes.left;
//            e2 = binExprTypes.right;
//        } else if (isBigNumber(binExprTypes.rightType)) {
//            e1 = binExprTypes.right;
//            e2 = binExprTypes.left;
//        }
//
//        if (e1 != null && e2 != null) {
//            String op = null;
//            switch (binExprTypes.getBinaryExpr().getOperator()) {
//                case MULTIPLY : op = "multiply"; break;
//                case DIVIDE : op = "divide"; break;
//                case PLUS : op = "add"; break;
//                case MINUS : op = "subtract"; break;
//                case EQUALS : op = "compareTo"; break;
//            }
//
//            MethodCallExpr methodCallExpr;
//            if (!e2.isEnclosedExpr()) {
//                methodCallExpr = new MethodCallExpr(op, e2);
//            } else {
//                // unwrap unneeded ()
//                Expression[] children = e2.getChildNodes().stream().map(Expression.class::cast)
//                                          .collect(Collectors.toList())
//                                          .toArray( new Expression[0]);
//
//                methodCallExpr = new MethodCallExpr(op, children);
//            }
//            methodCallExpr.setScope(e1);
//            e1.setParentNode(methodCallExpr);
//
//            binExprTypes.binaryExpr.replace(methodCallExpr);
//        }
//    }

//    @Override
//    public void visit(final VariableDeclarationExpr n, final Void arg) {
//        System.out.println(n);
//        Expression init = n.getVariable(0).getInitializer().get();
//        List<Node> nodes = getLeafs(init);
//        findAndRewriteBinExpr(nodes);
//
//        //rewrite(types);
//
////        List<Expression> bigNodes = rewriteFromLeafs(init);
////
////        System.out.println("start");
////        if (!bigNodes.isEmpty()) {
////            // rewrite
////            Object o = null;
////            bigNodes.stream().forEach( b -> {
////
////                b.walk(TreeTraversal.PARENTS, p -> {
////                    Node previous = Holder.get().node;
////                    if ( p instanceof BinaryExpr ) {
////                        BinaryExpr binExpr = (BinaryExpr) p;
////
////                        // determine if we are walking up the left or right side
////                        if ( Holder.get().node == ((BinaryExpr) p).getLeft() ) {
////                            //previous;
////                            //binExpr.replace()
////                            switch( binExpr.getOperator() ) {
////                                case MULTIPLY:
////                                    break;
////                                case DIVIDE:
////                                    break;
////                                case MINUS:
////                                    break;
////                                case PLUS:
////                                    break;
////                            };
////
////                        } else if ( Holder.get().node == ((BinaryExpr) p).getRight() ) {
////
////                        }
////                    } else if ( p instanceof  Expression && ((Expression)p).isMethodCallExpr()) {
////                        // Path was already rewritten
////                    }
////                    Holder.get().node = p;
////                });
////                //b.findFirst(BinaryExpr.class, TreeTraversal.PARENTS));
////            });
////        }
//
//        System.out.println("done");
//
//        //ResolvedType resolvedType = init.calculateResolvedType();
//
//
////        ResolvedType declaredType = n.getVariable(0).getType().resolve();
////        System.out.println(declaredType);
//
//        //n.
//
//
//
//        //type.asPrimitive().
//
////        ResolvedReferenceTypeDeclaration refType = type.asReferenceType().getTypeDeclaration().get();
////        ResolvedReferenceTypeDeclaration bigDecimalType = typeSolver.solveType(BigDecimal.class.getCanonicalName().toString());
//
////        egressType = type.asReferenceType();
////
////        egressType.asReferenceType().as
//
//
//
//        //type.asReferenceType().as
//        //ResolvedTypeDeclaration = bigDecimalType.asClass().asType();
//
//
////        if (bigDecimalType.isAssignableBy(type)) {
////            targetType = BigDecimal.class;
////        } else if (bigDecimalType.isAssignableBy(type)) {
////            targetType = BigInteger.class;
////        }
//
//        super.visit(n, arg);
//    }


    @Override
    public void visit(final BinaryExpr n, final Void arg) {
//        Expression left = n.getLeft();
//        Expression right = n.getRight();
//
//
////        if (!left.isBinaryExpr() && left.isE) {
////
////        }
//
//        if (left.isNameExpr()) {
//            ResolvedType leftType = left.calculateResolvedType();
//            if (leftType.isNumericType()) {
//
//            }
//        } else if (left.isLiteralExpr()) {
//            ResolvedType leftType = left.calculateResolvedType();
//            if (leftType.isNumericType()) {
//
//            }
//        }
//
//
//        if ( left.isObjectCreationExpr() || left.isNameExpr()) {
//            ResolvedType leftType = left.calculateResolvedType();
//            if (leftType.equals(bigDecimalType)) {
//
//            }
//        }
//
////        if ( right.isObjectCreationExpr() || left.isNameExpr() ) {
////            ResolvedType leftType = left.calculateResolvedType();
////            if (leftType.equals(bigDecimalType)) {
////
////            }
////        }
//
//        // is leaf
//        if (left.isUnaryExpr()) {
//
//        } else if (left.isNameExpr()) {
//
//        } else if (left.isLiteralExpr()) {
//
//        }



//        left.isLit

//        boolean leftIsBig = false;
//        if (left.isNameExpr() || left.isFieldAccessExpr() || left.isMethodCallExpr() || left.isObjectCreationExpr()) {
//            ResolvedType leftType = left.calculateResolvedType();
//            if (leftType.equals(bigDecimalType) || leftType.equals(bigIntegerType)) {
//                leftIsBig = true;
//            }
//        }
//
//        boolean rightIsBig = false;
//        if (right.isNameExpr() || right.isFieldAccessExpr() || right.isMethodCallExpr() || right.isObjectCreationExpr()) {
//            ResolvedType rightType = right.calculateResolvedType();
//            if (right.equals(bigDecimalType) || right.equals(bigIntegerType)) {
//                rightIsBig = true;
//            }
//        }
//
//        ResolvedType leftType = left.calculateResolvedType();
//        ResolvedType rightType = right.calculateResolvedType();
//
//        BigDecimal b1 = new BigDecimal("1");
//        BigDecimal b2 = new BigDecimal("1");
//        long l1;
//
//        b1.multiply(b2);
//
//
//
//
//
//        if (leftType.equals(bigDecimalType) && !rightType.equals(bigDecimalType)) {
//            printer.print(left + ".multiply(" + 1 + ")");
//        } else {
//
//        }
//
//
//        ResolvedType type = n.calculateResolvedType();
//
//        System.out.println(leftType + " : " + rightType + " : " + type);

        super.visit(n, arg);
    }

    /** Marks the access to an array that the solver does not know to be one. */
    public static final com.github.javaparser.ast.DataKey<Boolean> ARRAY_ELEMENT = new com.github.javaparser.ast.DataKey<>() { };

    @Override
    public void visit(final ArrayAccessExpr n, final Void arg) {
        printOrphanCommentsBeforeThisChildNode(n);
        printComment(n.getComment(), arg);
        n.getName().accept(this, arg);

        boolean useArraySyntax = true;
        try {
            useArraySyntax = n.containsData(ARRAY_ELEMENT) || n.getName().calculateResolvedType().isArray();
        } catch (IllegalStateException e) {
            if (e.getMessage() != null
                && (e.getMessage().contains("Symbol resolution not configured")
                    || e.getMessage().contains("not inserted in a CompilationUnit"))) {
                // Symbol resolver not configured yet — fall back to array syntax
            } else {
                throw e;
            }
        }

        if (useArraySyntax) {
            printer.print("[");
            n.getIndex().accept(this, arg);
            printer.print("]");
        } else {
            printer.print(".get(");
            n.getIndex().accept(this, arg);
            printer.print(")");
        }
    }

    @Override
    public void visit(MapCreationLiteralExpression n, Void arg) {
        printer.print("[");

        Iterator<Expression> expressions = n.getExpressions().iterator();
        while(expressions.hasNext()) {
            expressions.next().accept(this, arg);
            if(expressions.hasNext()) {
                printer.print(", ");
            }
        }
        printer.print("]");
    }

    @Override
    public void visit(MapCreationLiteralExpressionKeyValuePair n, Void arg) {
        n.getKey().accept(this, arg);
        printer.print(" : ");
        n.getValue().accept(this, arg);
    }

    @Override
    public void visit(ListCreationLiteralExpression n, Void arg) {
        printer.print("[");

        Iterator<Expression> expressions = n.getExpressions().iterator();
        while(expressions.hasNext()) {
            expressions.next().accept(this, arg);
            if(expressions.hasNext()) {
                printer.print(", ");
            }
        }
        printer.print("]");
    }

    @Override
    public void visit(ListCreationLiteralExpressionElement n, Void arg) {
        n.getValue().accept(this, arg);
    }



    protected void printOrphanCommentsBeforeThisChildNode(final Node node) {
        if (!getOption(ConfigOption.PRINT_COMMENTS).isPresent()) return;
        if (node instanceof Comment) return;

        Node parent = node.getParentNode().orElse(null);
        if (parent == null) return;
        List<Node> everything = new ArrayList<>(parent.getChildNodes());
        sortByBeginPosition(everything);
        int positionOfTheChild = -1;
        for (int i = 0; i < everything.size(); ++i) { // indexOf is by equality, so this is used to index by identity
            if (everything.get(i) == node) {
                positionOfTheChild = i;
                break;
            }
        }
        if (positionOfTheChild == -1) {
            throw new AssertionError("I am not a child of my parent.");
        }
        int positionOfPreviousChild = -1;
        for (int i = positionOfTheChild - 1; i >= 0 && positionOfPreviousChild == -1; i--) {
            if (!(everything.get(i) instanceof Comment)) positionOfPreviousChild = i;
        }
        for (int i = positionOfPreviousChild + 1; i < positionOfTheChild; i++) {
            Node nodeToPrint = everything.get(i);
            if (!(nodeToPrint instanceof Comment))
                throw new RuntimeException(
                        "Expected comment, instead " + nodeToPrint.getClass() + ". Position of previous child: "
                        + positionOfPreviousChild + ", position of child " + positionOfTheChild);
            nodeToPrint.accept(this, null);
        }
    }

}
