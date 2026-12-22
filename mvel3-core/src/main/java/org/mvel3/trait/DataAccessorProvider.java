package org.mvel3.trait;

/**
 * SPI for pluggable data accessor discovery. Implementations are loaded via
 * {@link java.util.ServiceLoader} and called once during lazy initialization
 * of the auto-cast MetaModel. Register accessors for each supported backing
 * type (e.g. Jackson's JsonNode, Jakarta JSON-P's JsonObject).
 *
 * <p>Declare implementations in
 * {@code META-INF/services/org.mvel3.trait.DataAccessorProvider}.
 */
public interface DataAccessorProvider {

    /**
     * Register data accessors on the given MetaModel. Called once during
     * lazy initialization. Implementations should call
     * {@link MetaModel#registerAccessor(Class, DataAccessor)} for each
     * backing type they support.
     */
    void registerOn(MetaModel metaModel);
}
