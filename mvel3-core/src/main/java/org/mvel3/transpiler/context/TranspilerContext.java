/*
 * Copyright 2021 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.transpiler.context;

import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.resolution.Solver;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFactory;
import com.github.javaparser.symbolsolver.javaparsermodel.contexts.CompilationUnitContext;
import org.mvel3.CompilerParameters;
import org.mvel3.parser.MvelParser;
import org.mvel3.transpiler.CoerceRewriter;
import org.mvel3.transpiler.OverloadRewriter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TranspilerContext<T, K, R> {
    private Set<String> inputs;

    private CompilerParameters<T, K, R> evaluatorInfo;

    private final MvelParser parser;

    private TypeSolver typeSolver;

    private JavaSymbolSolver symbolResolver;

    private ParserConfiguration parserConfiguration;

    private JavaParserFacade facade;

    private CompilationUnit unit;

    private com.github.javaparser.ast.stmt.BlockStmt resultBody;

    private ClassOrInterfaceDeclaration classDeclaration;

    private CoerceRewriter coercer;

    private OverloadRewriter overloader;

    private Map<String, Set<ResolvedMethodDeclaration>> resolvedStaticMethods;

    private org.mvel3.operator.OperatorRegistry operatorRegistry;
    private String                              exchangeRateProviderVar;
    private boolean                             exchangeRateProviderScanned;
    private String                              fuzzySetProviderVar;
    private boolean                             fuzzySetProviderScanned;
    private Set<String>                         modifiedContextVars = java.util.Collections.emptySet();
    private final Map<String, String>           shadowFingerprints  = new java.util.LinkedHashMap<>();


    public TranspilerContext(MvelParser parser, TypeSolver typeSolver, CompilerParameters<T, K, R> evaluatorInfo) {
        this.parser = parser;
        this.typeSolver = typeSolver;
        this.parserConfiguration = parser.getParserConfiguration();
        this.symbolResolver = (JavaSymbolSolver) parserConfiguration.getSymbolResolver().get();
        this.facade = JavaParserFacade.get(typeSolver);
        this.coercer = new CoerceRewriter(this);
        this.overloader = new OverloadRewriter(this);
        this.evaluatorInfo = evaluatorInfo;
        this.inputs = new HashSet<>();
        if (evaluatorInfo.operatorRegistry() != null) {
            this.operatorRegistry = evaluatorInfo.operatorRegistry();
        } else {
            this.operatorRegistry = new org.mvel3.operator.OperatorRegistry();
            if (evaluatorInfo.operatorClasses() != null) {
                evaluatorInfo.operatorClasses().forEach(operatorRegistry::register);
            }
        }
        parser.setOperators(name -> operatorRegistry.get(name) != null);
    }

    public CompilerParameters<T, K, R> getEvaluatorInfo() {
        return evaluatorInfo;
    }

    public MvelParser getParser() {
        return parser;
    }

    public TypeSolver getTypeSolver() {
        return typeSolver;
    }

    public JavaParserFacade getFacade() {
        return facade;
    }

    public ParserConfiguration getParserConfiguration() {
        return parserConfiguration;
    }

    public JavaSymbolSolver getSymbolResolver() {
        return symbolResolver;
    }
    public Declaration findDeclarations(String name) {
        return evaluatorInfo.allVars().get(name);
    }

    public TranspilerContext addInput(String name) {
        this.inputs.add(name);
        return this;
    }

    public Set<String> getInputs() {
        return inputs;
    }

    public Set<String> getModifiedContextVars() {
        return modifiedContextVars;
    }

    public void setModifiedContextVars(Set<String> modifiedContextVars) {
        this.modifiedContextVars = modifiedContextVars;
    }

    public CompilationUnit getUnit() {
        return unit;
    }

    public void setUnit(CompilationUnit unit) {
        this.unit = unit;
    }

    public CoerceRewriter getCoercer() {
        return coercer;
    }

    public OverloadRewriter getOverloader() {
        return overloader;
    }

    public ClassOrInterfaceDeclaration getClassDeclaration() {
        return classDeclaration;
    }

    public void setClassDeclaration(ClassOrInterfaceDeclaration classDeclaration) {
        this.classDeclaration = classDeclaration;
    }

    public Map<String, Set<ResolvedMethodDeclaration>> getResolvedStaticMethods() {
        if (resolvedStaticMethods == null) {
            resolvedStaticMethods = new HashMap<>();
            CompilationUnitContext unitContext = (CompilationUnitContext) JavaParserFactory.getContext(getUnit(), getTypeSolver());
            Solver                 solver      = getFacade().getSymbolSolver();
            Set<String>            imports     = getEvaluatorInfo().staticImports();

            for (String importStr : imports) {
                int indexOfStar = importStr.indexOf('*');
                if (indexOfStar >= 0) {
                    String                          clsName      = importStr.substring(0, indexOfStar - 1);
                    ResolvedType                    resolvedType = solver.solveTypeUsage(clsName, unitContext);
                    List<ResolvedMethodDeclaration> methods      = resolvedType.asReferenceType().getAllMethods();
                    methods.stream().forEach(m -> resolvedStaticMethods.computeIfAbsent(m.getName(), (k) -> new HashSet<>()).add(m));
                } else {
                    int    lastDotIndex = importStr.lastIndexOf('.');
                    String clsName      = importStr.substring(0, lastDotIndex);
                    String methodName   = importStr.substring(lastDotIndex + 1, importStr.length());

                    ResolvedType                    resolvedType = solver.solveTypeUsage(clsName, unitContext);

                    List<ResolvedMethodDeclaration> methods      = resolvedType.asReferenceType().getAllMethods();
                    methods.stream().filter(m -> m.getName().equals(methodName)).forEach(m -> resolvedStaticMethods.computeIfAbsent(methodName, (k) -> new HashSet<>()).add(m));
                }
            }
        }

        for( ClassOrInterfaceType cl : classDeclaration.getExtendedTypes()) {
            List<ResolvedMethodDeclaration> methods = cl.resolve().asReferenceType().getAllMethods();
            methods.stream().forEach(m -> resolvedStaticMethods.computeIfAbsent(m.getName(), (k) -> new HashSet<>()).add(m));
        }

        return resolvedStaticMethods;
    }

    public org.mvel3.operator.OperatorRegistry getOperatorRegistry() {
        return operatorRegistry;
    }

    public org.mvel3.shadow.ShadowRegistry getShadowRegistry() {
        return evaluatorInfo.shadowRegistry();
    }

    public void recordShadowFingerprint(String className, String fingerprint) {
        shadowFingerprints.put(className, fingerprint);
    }

    public Map<String, String> getShadowFingerprints() {
        return shadowFingerprints;
    }

    public boolean hasShadowFingerprints() {
        return !shadowFingerprints.isEmpty();
    }


    public java.util.Optional<String> getExchangeRateProviderVar() {
        if (!exchangeRateProviderScanned) {
            discoverExchangeRateProvider();
        }
        return java.util.Optional.ofNullable(exchangeRateProviderVar);
    }

    private void discoverExchangeRateProvider() {
        exchangeRateProviderScanned = true;
        if (evaluatorInfo == null || evaluatorInfo.variableDeclarations() == null) {return;}
        String found = null;
        for (Declaration<?> decl : evaluatorInfo.variableDeclarations()) {
            if (decl.type() != null && decl.type().getClazz() != null
                && org.mvel3.units.currency.ExchangeRateProvider.class.isAssignableFrom(decl.type().getClazz())) {
                if (found != null) {
                    throw new RuntimeException("Ambiguous exchange rate provider — found '" + found + "' and '" + decl.name() + "', only one allowed");
                }
                found = decl.name();
            }
        }
        if (evaluatorInfo.contextDeclaration() != null && evaluatorInfo.contextDeclaration().type() != null) {
            Class<?> ctxClass = evaluatorInfo.contextDeclaration().type().getClazz();
            if (ctxClass != null) {
                for (java.lang.reflect.Method m : ctxClass.getMethods()) {
                    if (org.mvel3.units.currency.ExchangeRateProvider.class.isAssignableFrom(m.getReturnType())) {
                        String getterName = m.getName();
                        if (found != null) {
                            throw new RuntimeException("Ambiguous exchange rate provider — found '" + found + "' and '" + getterName + "', only one allowed");
                        }
                        found = getterName + "()";
                    }
                }
            }
        }
        if (found != null) {
            exchangeRateProviderVar = found;
        }
    }

    public java.util.Optional<String> getFuzzySetProviderVar() {
        if (!fuzzySetProviderScanned) {
            discoverFuzzySetProvider();
        }
        return java.util.Optional.ofNullable(fuzzySetProviderVar);
    }

    private void discoverFuzzySetProvider() {
        fuzzySetProviderScanned = true;
        if (evaluatorInfo == null || evaluatorInfo.variableDeclarations() == null) {return;}
        String found = null;
        for (Declaration<?> decl : evaluatorInfo.variableDeclarations()) {
            if (decl.type() != null && decl.type().getClazz() != null
                && org.mvel3.imperfect.fuzzy.FuzzySetProvider.class.isAssignableFrom(decl.type().getClazz())) {
                if (found != null) {
                    throw new RuntimeException("Ambiguous fuzzy set provider — found '" + found + "' and '" + decl.name() + "', only one allowed");
                }
                found = decl.name();
            }
        }
        if (evaluatorInfo.contextDeclaration() != null && evaluatorInfo.contextDeclaration().type() != null) {
            Class<?> ctxClass = evaluatorInfo.contextDeclaration().type().getClazz();
            if (ctxClass != null) {
                for (java.lang.reflect.Method m : ctxClass.getMethods()) {
                    if (org.mvel3.imperfect.fuzzy.FuzzySetProvider.class.isAssignableFrom(m.getReturnType())) {
                        String getterName = m.getName();
                        if (found != null) {
                            throw new RuntimeException("Ambiguous fuzzy set provider — found '" + found + "' and '" + getterName + "', only one allowed");
                        }
                        found = getterName + "()";
                    }
                }
            }
        }
        if (found != null) {
            fuzzySetProviderVar = found;
        }
    }

    public String getGeneratedPackageName() {
        return evaluatorInfo.classManager().getLookupSupplier().getClass().getPackage().getName();
    }

    /** @return the code whose last statement gives the result, or null if the result is not used */
    public com.github.javaparser.ast.stmt.BlockStmt getResultBody() {
        return resultBody;
    }

    public void setResultBody(com.github.javaparser.ast.stmt.BlockStmt resultBody) {
        this.resultBody = resultBody;
    }
}
