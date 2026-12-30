package org.mvel3.compiler;

import com.github.javaparser.ast.CompilationUnit;

import java.nio.file.Path;
import java.util.Set;

public record MvelCompilationUnit(
        Path mvelFile,
        String packageName,
        CompilationUnit ast,
        Set<String> referencedSchemaTypes,
        Set<String> referencedMvelSourceTypes,
        String abiHash
) {}
