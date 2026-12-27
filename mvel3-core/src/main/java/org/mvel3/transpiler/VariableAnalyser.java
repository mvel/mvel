package org.mvel3.transpiler;

import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.NameExpr;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.visitor.DrlVoidVisitorAdapter;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

public class VariableAnalyser extends DrlVoidVisitorAdapter<Void> {

    private Set<String> available;
    private Set<String> used = new HashSet<>();

    private Set<String> found = new HashSet<>();

    // Names of identifiers read by the expression (every NameExpr / DrlNameExpr).
    // Iteration order preserved so generated arrays are deterministic across builds.
    // Consumers filter against the actual settable-property set of the context type.
    private Set<String> readProperties = new LinkedHashSet<>();

    private Set<String> lambdaParams = new HashSet<>();

    public VariableAnalyser(Set<String> available) {
        this.available = available;
    }

    public void visit(LambdaExpr n, Void arg) {
        Set<String> newParams = new HashSet<>();
        for (com.github.javaparser.ast.body.Parameter param : n.getParameters()) {
            String paramName = param.getNameAsString();
            if (lambdaParams.add(paramName)) {
                newParams.add(paramName);
            }
        }
        super.visit(n, arg);
        lambdaParams.removeAll(newParams);
    }

    // The parameters of a method hide the variables of the same name, as those of a lambda do.

    public void visit(MethodDeclaration n, Void arg) {
        withParameters(n, () -> super.visit(n, arg));
    }

    public void visit(ConstructorDeclaration n, Void arg) {
        withParameters(n, () -> super.visit(n, arg));
    }

    private void withParameters(CallableDeclaration<?> n, Runnable visit) {
        Set<String> outer = lambdaParams;
        lambdaParams = new HashSet<>(outer);
        n.getParameters().forEach(parameter -> lambdaParams.add(parameter.getNameAsString()));
        visit.run();
        lambdaParams = outer;
    }

    public void visit(NameExpr n, Void arg) {
        String name = n.getNameAsString();
        if (lambdaParams.contains(name)) {
            return;
        }
        if (available.contains(name)) {
            used.add(name);
        }
        readProperties.add(name);
    }

    public void visit(DrlNameExpr n, Void arg) {
        String name = n.getNameAsString();
        if (lambdaParams.contains(name)) {
            return;
        }
        if (available.contains(name)) {
            used.add(name);
        } else {
            found.add(name);
        }
        readProperties.add(name);
    }

    public Set<String> getUsed() {
        return used;
    }

    public Set<String> getFound() {
        return found;
    }

    public Set<String> getReadProperties() {
        return readProperties;
    }
}
