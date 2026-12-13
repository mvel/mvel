package org.mvel3.imperfect;

import java.util.Set;

public interface FuzzySetProvider {
    MembershipFunction resolve(String setName);

    Set<String> setNames();
}
