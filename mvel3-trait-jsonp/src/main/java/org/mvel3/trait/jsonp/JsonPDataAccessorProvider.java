package org.mvel3.trait.jsonp;

import jakarta.json.JsonObject;
import org.mvel3.trait.DataAccessorProvider;
import org.mvel3.trait.MetaModel;

public class JsonPDataAccessorProvider implements DataAccessorProvider {

    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(JsonObject.class, new JsonPDataAccessor());
    }
}
