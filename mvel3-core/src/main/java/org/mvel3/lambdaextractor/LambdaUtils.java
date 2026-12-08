package org.mvel3.lambdaextractor;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.type.Type;
import org.mvel3.methodutils.Murmur3F;
import org.mvel3.parser.printer.PrintUtil;

public class LambdaUtils {

    private static final Map<String, Class<?>> PRIMITIVES = Map.of(
            "boolean", boolean.class,
            "byte", byte.class,
            "short", short.class,
            "int", int.class,
            "long", long.class,
            "float", float.class,
            "double", double.class,
            "char", char.class,
            "void", void.class
    );

    private LambdaUtils() {
        // Prevent instantiation
    }

    /**
     * Helper method to create a LambdaKey from a full compilation unit string
     * Note: LambdaKey contains only the normalized method declaration. So the class name does not affect the equality.
     */
    public static LambdaKey createLambdaKeyFromCompilationUnit(String compilationUnitStr) {
        CompilationUnit compilationUnit = StaticJavaParser.parse(compilationUnitStr);
        MethodDeclaration methodDecl = compilationUnit.findFirst(MethodDeclaration.class).orElseThrow();
        return createLambdaKeyFromMethodDeclaration(methodDecl);
    }

    /**
     * Helper method to create a LambdaKey from a method declaration AST node
     */
    public static LambdaKey createLambdaKeyFromMethodDeclaration(MethodDeclaration methodDeclaration) {
        String imports = methodDeclaration.findCompilationUnit().map(LambdaUtils::importsOf).orElse("");
        return createLambdaKeyFromMethodDeclaration(methodDeclaration, imports);
    }

    /**
     * Canonical form of the imports of a compilation unit, independent of their order
     */
    static String importsOf(CompilationUnit compilationUnit) {
        return compilationUnit.getImports().stream()
                .map(i -> (i.isStatic() ? "static " : "") + i.getNameAsString() + (i.isAsterisk() ? ".*" : ""))
                .sorted()
                .collect(Collectors.joining(";"));
    }

    private static LambdaKey createLambdaKeyFromMethodDeclaration(MethodDeclaration methodDeclaration, String imports) {
        MethodDeclaration normalizedMethodDeclaration = VariableNameNormalizerVisitor.normalize(methodDeclaration);
        String methodSignature = normalizedMethodDeclaration.getDeclarationAsString(true, true, true);
        BlockStmt normalizedBody = normalizedMethodDeclaration.getBody().orElseThrow(() -> new IllegalStateException("MethodDeclaration has no body"));
        String normalizedStr = PrintUtil.printNode(normalizedBody);
        Type returnType = methodDeclaration.getType();
        Class<?> returnClass = resolveType(returnType);
        List<Class<?>> parameterTypes = methodDeclaration.getParameters().stream().<Class<?>>map(p -> resolveType(p.getType())).toList();
        LambdaKey.MethodSignatureInfo methodSignatureInfo =
                new LambdaKey.MethodSignatureInfo(
                        returnClass,
                        methodDeclaration.getNameAsString(),
                        parameterTypes
                );
        return new LambdaKey(methodSignature, normalizedStr, imports, methodSignatureInfo);
    }

    private static Class<?> resolveType(Type type) {
        // this resolution relies on the mvel implementation that FQCN is retained in source code
        // to be generic resolution, SymbolResolver will be required, but it would be slow
        // TODO: support generic types and arrays e.g. using Type.getCanonicalGenericsName()
        String fqcn = type.asString();
        if (PRIMITIVES.containsKey(fqcn)) {
            return PRIMITIVES.get(fqcn);
        }
        try {
            return Class.forName(fqcn);
        } catch (ClassNotFoundException e) {
            try {
                // replace the last `.` with `$` to handle inner class
                int lastDot = fqcn.lastIndexOf('.');
                String possibleInnerClassName = fqcn.substring(0, lastDot) + '$' + fqcn.substring(lastDot + 1);
                return Class.forName(possibleInnerClassName);
            } catch (ClassNotFoundException ex) {
                throw new RuntimeException(ex); // we may change this to a warning
            }
        }
    }

    /**
     * Helper method to create a LambdaKey from a method declaration string
     */
    public static LambdaKey createLambdaKeyFromMethodDeclarationString(String methodDeclarationString) {
        return createLambdaKeyFromMethodDeclarationString(methodDeclarationString, "");
    }

    /**
     * Helper method to create a LambdaKey from a method declaration string and the canonical imports
     * (see {@link #importsOf(CompilationUnit)}) of its compilation unit
     */
    public static LambdaKey createLambdaKeyFromMethodDeclarationString(String methodDeclarationString, String imports) {
        MethodDeclaration methodDeclaration = StaticJavaParser.parseMethodDeclaration(methodDeclarationString);
        return createLambdaKeyFromMethodDeclaration(methodDeclaration, imports);
    }

    /**
     * Calculate hash from normalized method string
     */
    public static int calculateHash(String normalizedMethod) {
        Murmur3F hasher = new Murmur3F();
        hasher.update(normalizedMethod.getBytes(StandardCharsets.UTF_8));
        return (int) hasher.getValue();
    }
}
