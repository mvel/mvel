package org.mvel3.trait.jackson;

import com.fasterxml.jackson.databind.JsonNode;
import org.mvel3.trait.DataAccessorProvider;
import org.mvel3.trait.MetaModel;

public class JacksonDataAccessorProvider implements DataAccessorProvider {

    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(JsonNode.class, new JacksonDataAccessor());
    }
}
