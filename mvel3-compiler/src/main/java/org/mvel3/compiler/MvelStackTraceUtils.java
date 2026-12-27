package org.mvel3.compiler;

import java.nio.file.Path;
import java.util.Map;

public final class MvelStackTraceUtils {

    private MvelStackTraceUtils() {}

    public static void sanitize(Throwable t, Map<String, SourcePositionMap> sourceMaps) {
        StackTraceElement[] frames = t.getStackTrace();
        StackTraceElement[] sanitized = new StackTraceElement[frames.length];
        for (int i = 0; i < frames.length; i++) {
            StackTraceElement frame = frames[i];
            SourcePositionMap map = sourceMaps.get(frame.getClassName());
            if (map != null) {
                int mvelLine = map.mapJavaLineToMvel(frame.getLineNumber());
                String mvelFile = Path.of(map.mvelFile()).getFileName().toString();
                sanitized[i] = new StackTraceElement(
                        frame.getClassName(), frame.getMethodName(),
                        mvelFile, mvelLine >= 0 ? mvelLine : frame.getLineNumber());
            } else {
                sanitized[i] = frame;
            }
        }
        t.setStackTrace(sanitized);

        if (t.getCause() != null) {
            sanitize(t.getCause(), sourceMaps);
        }
        for (Throwable suppressed : t.getSuppressed()) {
            sanitize(suppressed, sourceMaps);
        }
    }
}
