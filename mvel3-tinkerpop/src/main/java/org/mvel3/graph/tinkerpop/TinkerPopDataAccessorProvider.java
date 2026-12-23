package org.mvel3.graph.tinkerpop;

import org.apache.tinkerpop.gremlin.structure.Vertex;
import org.mvel3.trait.DataAccessorProvider;
import org.mvel3.trait.MetaModel;

public class TinkerPopDataAccessorProvider implements DataAccessorProvider {

    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(Vertex.class, new TinkerPopDataAccessor());
    }
}
