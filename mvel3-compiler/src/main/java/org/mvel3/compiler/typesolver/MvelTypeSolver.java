package org.mvel3.compiler.typesolver;

import com.github.javaparser.symbolsolver.resolution.typesolvers.ClassLoaderTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import org.mvel3.trait.MetaModel;

public class MvelTypeSolver extends CombinedTypeSolver {

    public MvelTypeSolver(MetaModel metaModel, MvelSourceTypeSolver mvelSources,
                          ClassLoader classLoader) {
        super(new MetaModelTypeSolver(metaModel),
                mvelSources,
                new ReflectionTypeSolver(false),
                new ClassLoaderTypeSolver(classLoader));
    }
}
