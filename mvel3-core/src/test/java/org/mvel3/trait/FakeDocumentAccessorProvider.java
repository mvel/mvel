package org.mvel3.trait;

public class FakeDocumentAccessorProvider implements DataAccessorProvider {

    @Override
    public void registerOn(MetaModel metaModel) {
        metaModel.registerAccessor(DataAccessorProviderTest.FakeDocument.class,
            new DataAccessorProviderTest.FakeDocumentAccessor());
    }
}
