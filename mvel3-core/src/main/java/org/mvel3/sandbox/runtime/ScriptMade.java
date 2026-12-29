package org.mvel3.sandbox.runtime;

/**
 * Marks what a script has made: its lambdas, its method references and the objects of its classes, and the functions that MVEL makes for it.
 *
 * <p>An object of the host can be a {@code Function} or a {@code Comparator} too, and calling it would run code that no policy has allowed. So only what has this marker is called. The compiler of MVEL adds it.
 */
public interface ScriptMade {}
