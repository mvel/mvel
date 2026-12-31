package org.mvel3.shell.builtin;

import org.mvel3.shell.spi.ExtensionEvent;
import org.mvel3.shell.spi.SessionSnapshot;
import org.mvel3.shell.spi.ShellEvent;
import org.mvel3.shell.spi.ShellEventType;
import org.mvel3.shell.spi.ShellExtension;
import org.mvel3.shell.spi.ShellExtensionHost;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class StaticAnalysisAdvisor implements ShellExtension {

    private static final Map<String, String> COMMON_IMPORTS = Map.ofEntries(
            Map.entry("HashMap", "java.util.HashMap"),
            Map.entry("LinkedHashMap", "java.util.LinkedHashMap"),
            Map.entry("TreeMap", "java.util.TreeMap"),
            Map.entry("HashSet", "java.util.HashSet"),
            Map.entry("TreeSet", "java.util.TreeSet"),
            Map.entry("ArrayList", "java.util.ArrayList"),
            Map.entry("LinkedList", "java.util.LinkedList"),
            Map.entry("Path", "java.nio.file.Path"),
            Map.entry("Paths", "java.nio.file.Paths"),
            Map.entry("Files", "java.nio.file.Files"),
            Map.entry("Pattern", "java.util.regex.Pattern"),
            Map.entry("Matcher", "java.util.regex.Matcher"),
            Map.entry("Stream", "java.util.stream.Stream"),
            Map.entry("Collectors", "java.util.stream.Collectors"),
            Map.entry("Optional", "java.util.Optional"),
            Map.entry("Instant", "java.time.Instant"),
            Map.entry("LocalDate", "java.time.LocalDate"),
            Map.entry("LocalDateTime", "java.time.LocalDateTime"),
            Map.entry("Duration", "java.time.Duration"),
            Map.entry("BigDecimal", "java.math.BigDecimal"),
            Map.entry("BigInteger", "java.math.BigInteger")
    );

    private ShellExtensionHost host;

    @Override public String id() { return "static-analysis"; }
    @Override public String displayName() { return "Static Analysis"; }

    @Override
    public void start(ShellExtensionHost host) {
        this.host = host;
        host.subscribe(ShellEventType.ERROR_OCCURRED, this::onError);
    }

    @Override
    public void stop() { this.host = null; }

    private void onError(ShellEvent event) {
        if (event instanceof ShellEvent.ErrorOccurred err) {
            suggestDidYouMean(err);
            suggestImport(err);
        }
    }

    private void suggestDidYouMean(ShellEvent.ErrorOccurred err) {
        SessionSnapshot snap = host.snapshot();
        Set<String> knownNames = new HashSet<>(snap.variables().keySet());
        knownNames.addAll(snap.methodNames());
        knownNames.addAll(snap.typeNames());

        String expression = err.expression();
        for (String token : extractIdentifiers(expression)) {
            if (knownNames.contains(token)) continue;
            String closest = findClosest(token, knownNames);
            if (closest != null) {
                String fixedExpr = expression.replace(token, closest);
                host.publish(new ExtensionEvent.Suggestion(
                        id(), null,
                        "Did you mean '" + closest + "'?",
                        fixedExpr, false, true));
                return;
            }
        }
    }

    private void suggestImport(ShellEvent.ErrorOccurred err) {
        String msg = err.errorMessage();
        if (msg == null) {return;}
        for (var entry : COMMON_IMPORTS.entrySet()) {
            String className = entry.getKey();
            if (msg.contains(className) && isWholeWord(msg, className)) {
                SessionSnapshot snap = host.snapshot();
                String          fqcn = entry.getValue();
                String          pkg  = fqcn.substring(0, fqcn.lastIndexOf('.')) + ".*";
                if (!snap.imports().contains(pkg)
                    && !snap.imports().contains(fqcn)) {
                    host.publish(new ExtensionEvent.Suggestion(
                            id(), null,
                            "Try: import " + fqcn,
                            "import " + fqcn,
                            false, true));
                    return;
                }
            }
        }
    }

    private boolean isWholeWord(String text, String word) {
        int idx = text.indexOf(word);
        while (idx >= 0) {
            boolean startOk = idx == 0 || !Character.isJavaIdentifierPart(text.charAt(idx - 1));
            int     end     = idx + word.length();
            boolean endOk   = end >= text.length() || !Character.isJavaIdentifierPart(text.charAt(end));
            if (startOk && endOk) {return true;}
            idx = text.indexOf(word, idx + 1);
        }
        return false;
    }


    private String[] extractIdentifiers(String expression) {
        String[]               tokens = expression.split("[^a-zA-Z0-9_]+");
        java.util.List<String> result = new java.util.ArrayList<>();
        for (String t : tokens) {
            if (t.length() >= 2) {result.add(t);}
        }
        return result.toArray(new String[0]);
    }

    private String findClosest(String target, Set<String> candidates) {
        String best = null;
        int bestDist = Integer.MAX_VALUE;
        for (String candidate : candidates) {
            int dist = levenshtein(target.toLowerCase(), candidate.toLowerCase());
            if (dist <= 2 && dist < bestDist) {
                bestDist = dist;
                best = candidate;
            }
        }
        return best;
    }

    private int levenshtein(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(
                        dp[i - 1][j] + 1,
                        dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }
}
