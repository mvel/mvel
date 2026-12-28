package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import org.mvel3.parser.ast.metamodel.DrlMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

public class ExtensionGeneratorRunner {

    static final Set<String> MVEL_NODE_NAMES = Set.of(
            "InlineCastExpr", "FullyQualifiedInlineCastExpr", "BigDecimalLiteralExpr", "BigIntegerLiteralExpr",
            "DrlNameExpr", "DrlxExpression", "HalfBinaryExpr", "PointFreeExpr", "HalfPointFreeExpr",
            "InfixOperatorExpr", "CompactWithExpression",
            "ListCreationLiteralExpression", "ListCreationLiteralExpressionElement",
            "MapCreationLiteralExpression", "MapCreationLiteralExpressionKeyValuePair",
            "NullSafeFieldAccessExpr", "NullSafeMethodCallExpr",
            "BareSuffixExpr", "HashTagExpr", "RangeExpr", "FromEndExpr", "EndPositionExpr", "TupleExpr", "TupleType",
            "AbstractContextStatement", "ModifyStatement", "WithStatement", "LocalEnumDeclarationStmt",
            "OOPathChunk", "OOPathExpr");

    static final Set<String> DRL_NODE_NAMES = Set.of(
            "RuleItem", "RulePattern", "RuleJoinedPatterns", "RuleConsequence", "RuleBody", "RuleDeclaration");

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: ExtensionGeneratorRunner <output-source-root> [<node-source-root>]");
            System.err.println("  1 arg:  generate visitor classes and type casting utilities only (build-time)");
            System.err.println("  2 args: also regenerate node methods in-place (development)");
            System.exit(1);
        }
        Path outputDir = Path.of(args[0]);
        if (args.length >= 2) {
            run(new SourceRoot(Path.of(args[1])), new SourceRoot(outputDir));
        } else {
            generateVisitors(outputDir);
        }
    }

    public static void run(SourceRoot sourceRoot, SourceRoot outputSourceRoot) throws Exception {
        String outputPackage = "org.mvel3.parser.ast.visitor";

        List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(MvelMetaModel.getNodeMetaModels(), MVEL_NODE_NAMES);
        List<BaseNodeMetaModel> drlNodes  = resolveMetaModels(DrlMetaModel.getNodeMetaModels(), DRL_NODE_NAMES);

        // clone + getMetaModel
        new ExtensionNodeMethodsGenerator(sourceRoot, mvelNodes, "MvelMetaModel").generate();
        new ExtensionNodeMethodsGenerator(sourceRoot, drlNodes, "DrlMetaModel").generate();

        // accept
        new ExtensionAcceptGenerator(sourceRoot, mvelNodes).generate();
        new ExtensionAcceptGenerator(sourceRoot, drlNodes).generate();

        // property (getters/setters)
        new ExtensionPropertyGenerator(sourceRoot, mvelNodes).generate();
        new ExtensionPropertyGenerator(sourceRoot, drlNodes).generate();

        // remove
        new ExtensionRemoveMethodGenerator(sourceRoot, mvelNodes).generate();
        new ExtensionRemoveMethodGenerator(sourceRoot, drlNodes).generate();

        // replace
        new ExtensionReplaceMethodGenerator(sourceRoot, mvelNodes).generate();
        new ExtensionReplaceMethodGenerator(sourceRoot, drlNodes).generate();

        sourceRoot.saveAll();

        // visitor classes (output to separate source root)
        new ExtensionVisitorClassGenerator(sourceRoot, outputSourceRoot, outputPackage, "Mvel", "", mvelNodes).generate();
        new ExtensionVisitorClassGenerator(sourceRoot, outputSourceRoot, outputPackage, "Drl", "Mvel", drlNodes).generate();

        // type casting utilities
        new ExtensionTypeCastingGenerator(sourceRoot, outputSourceRoot, outputPackage, "MvelExpressions", mvelNodes).generate();
        new ExtensionTypeCastingGenerator(sourceRoot, outputSourceRoot, outputPackage, "DrlExpressions", drlNodes).generate();

        outputSourceRoot.saveAll();
    }

    public static void generateVisitors(Path outputDir) throws Exception {
        Files.createDirectories(outputDir);
        String     outputPackage    = "org.mvel3.parser.ast.visitor";
        SourceRoot outputSourceRoot = new SourceRoot(outputDir);

        List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(MvelMetaModel.getNodeMetaModels(), MVEL_NODE_NAMES);
        List<BaseNodeMetaModel> drlNodes  = resolveMetaModels(DrlMetaModel.getNodeMetaModels(), DRL_NODE_NAMES);

        SourceRoot dummyInput = outputSourceRoot;
        new ExtensionVisitorClassGenerator(dummyInput, outputSourceRoot, outputPackage, "Mvel", "", mvelNodes).generate();
        new ExtensionVisitorClassGenerator(dummyInput, outputSourceRoot, outputPackage, "Drl", "Mvel", drlNodes).generate();

        new ExtensionTypeCastingGenerator(dummyInput, outputSourceRoot, outputPackage, "MvelExpressions", mvelNodes).generate();
        new ExtensionTypeCastingGenerator(dummyInput, outputSourceRoot, outputPackage, "DrlExpressions", drlNodes).generate();

        outputSourceRoot.saveAll();
        System.out.println("Extension generators: generated " + outputDir);
    }


    static List<BaseNodeMetaModel> resolveMetaModels(List<BaseNodeMetaModel> metaModels, Set<String> names) {
        return metaModels.stream()
                .filter(m -> names.contains(m.getTypeName()))
                .toList();
    }
}
