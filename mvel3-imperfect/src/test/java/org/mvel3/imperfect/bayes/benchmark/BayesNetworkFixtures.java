package org.mvel3.imperfect.bayes.benchmark;

import org.mvel3.imperfect.bayes.BayesNetworkBuilder;
import org.mvel3.imperfect.bayes.BayesVariable;
import org.mvel3.imperfect.bayes.JunctionTree;
import org.mvel3.imperfect.bayes.graph.Graph;

public class BayesNetworkFixtures {

    public static JunctionTree buildChain(int n) {
        if (n < 2) {throw new IllegalArgumentException("Chain must have at least 2 variables");}
        var b = BayesNetworkBuilder.create();
        b.variable(varName(0), "false", "true").prior(0.5, 0.5);
        for (int i = 1; i < n; i++) {
            b.variable(varName(i), "false", "true")
             .given(varName(i - 1))
             .cpt(0.7, 0.3, 0.4, 0.6);
        }
        return b.buildJunctionTree();
    }

    public static String varName(int index) {
        return "var_" + index;
    }

    public static JunctionTree buildStar(int nLeaves) {
        if (nLeaves < 1) {throw new IllegalArgumentException("Star must have at least 1 leaf");}
        var b = BayesNetworkBuilder.create();
        b.variable(varName(0), "false", "true").prior(0.5, 0.5);
        for (int i = 1; i <= nLeaves; i++) {
            b.variable(varName(i), "false", "true")
             .given(varName(0))
             .cpt(0.7, 0.3, 0.4, 0.6);
        }
        return b.buildJunctionTree();
    }

    public static Graph<BayesVariable> buildDiamondGraph() {
        return BayesNetworkBuilder.create()
                                  .variable("A", "false", "true").prior(0.5, 0.5)
                                  .variable("B", "false", "true").prior(0.5, 0.5)
                                  .variable("C", "false", "true")
                                  .given("A", "B")
                                  .cpt(0.9, 0.1,
                                       0.6, 0.4,
                                       0.7, 0.3,
                                       0.2, 0.8)
                                  .variable("D", "false", "true")
                                  .given("C")
                                  .cpt(0.8, 0.2, 0.3, 0.7)
                                  .build();
    }

    public static JunctionTree buildPolyTree() {
        return BayesNetworkBuilder.create()
                                  .variable("A", "false", "true").prior(0.5, 0.5)
                                  .variable("B", "false", "true").given("A").cpt(0.7, 0.3, 0.4, 0.6)
                                  .variable("C", "false", "true").given("A").cpt(0.6, 0.4, 0.3, 0.7)
                                  .variable("D", "false", "true").given("B").cpt(0.8, 0.2, 0.2, 0.8)
                                  .variable("E", "false", "true").given("B").cpt(0.9, 0.1, 0.5, 0.5)
                                  .variable("F", "false", "true").given("C").cpt(0.7, 0.3, 0.4, 0.6)
                                  .variable("G", "false", "true").given("C").cpt(0.6, 0.4, 0.1, 0.9)
                                  .buildJunctionTree();
    }

    public static JunctionTree buildTernaryChain(int n) {
        if (n < 2) {throw new IllegalArgumentException("Chain must have at least 2 variables");}
        var b = BayesNetworkBuilder.create();
        b.variable(varName(0), "low", "med", "high").prior(0.5, 0.3, 0.2);
        for (int i = 1; i < n; i++) {
            b.variable(varName(i), "low", "med", "high")
             .given(varName(i - 1))
             .cpt(0.6, 0.3, 0.1,
                  0.2, 0.5, 0.3,
                  0.1, 0.2, 0.7);
        }
        return b.buildJunctionTree();
    }
}
