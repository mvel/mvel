package org.mvel3.imperfect;

public interface FuzzySetProvider {
    MembershipFunction resolve(String setName);

    java.util.Set<String> setNames();
}
