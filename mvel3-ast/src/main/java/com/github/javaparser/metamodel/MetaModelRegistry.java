package com.github.javaparser.metamodel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class MetaModelRegistry {

    private static final MetaModelRegistry INSTANCE = new MetaModelRegistry();

    private final Map<String, List<BaseNodeMetaModel>> extensions = new ConcurrentHashMap<>();

    private MetaModelRegistry() {}

    public static MetaModelRegistry getInstance() {
        return INSTANCE;
    }

    public void register(String extensionName, List<BaseNodeMetaModel> models) {
        extensions.put(extensionName, List.copyOf(models));
    }

    public void unregister(String extensionName) {
        extensions.remove(extensionName);
    }

    public List<BaseNodeMetaModel> getNodeMetaModels(String extensionName) {
        return extensions.getOrDefault(extensionName, List.of());
    }

    public List<BaseNodeMetaModel> getAllNodeMetaModels() {
        List<BaseNodeMetaModel> all = new ArrayList<>();
        extensions.values().forEach(all::addAll);
        return Collections.unmodifiableList(all);
    }
}
