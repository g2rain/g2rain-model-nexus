package com.g2rain.model.nexus.converter;

import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.model.nexus.dao.po.ModelServiceDetailPo;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ModelServiceProfileConverterTest {

    private final ModelServiceProfileConverter converter = ModelServiceProfileConverter.INSTANCE;

    @Test
    void mergePrefersProfileNumericOverCatalog() {
        ModelServiceDetailPo po = base();
        po.setMaxTokens(100);
        po.setCatalogMaxTokens(200);
        po.setContextWindow(null);
        po.setCatalogContextWindow(4096);

        ModelEndpoint endpoint = converter.po2endpoint(po);
        assertEquals(100, endpoint.maxTokens());
        assertEquals(4096, endpoint.contextWindow());
    }

    @Test
    void mergeExtraBodyProfileOverridesCatalogTopLevelKeys() {
        ModelServiceDetailPo po = base();
        po.setCatalogExtraBody(JsonCodecFactory.instance().obj2str(Map.of(
            "a", 1,
            "b", 2
        )));
        po.setExtraBody(JsonCodecFactory.instance().obj2str(Map.of(
            "b", 9,
            "c", 3
        )));

        ModelEndpoint endpoint = converter.po2endpoint(po);
        assertEquals(1, endpoint.extraBody().get("a"));
        assertEquals(9, endpoint.extraBody().get("b"));
        assertEquals(3, endpoint.extraBody().get("c"));
    }

    @Test
    void mergeAllEmptyLeavesNull() {
        ModelServiceDetailPo po = base();
        ModelEndpoint endpoint = converter.po2endpoint(po);
        assertNull(endpoint.contextWindow());
        assertNull(endpoint.maxTokens());
        assertNull(endpoint.extraBody());
        assertNull(endpoint.vision());
        assertNull(endpoint.video());
    }

    @Test
    void po2endpointCopiesVisionAndVideo() {
        ModelServiceDetailPo po = base();
        po.setVision(Boolean.TRUE);
        po.setVideo(Boolean.FALSE);

        ModelEndpoint endpoint = converter.po2endpoint(po);
        assertEquals(Boolean.TRUE, endpoint.vision());
        assertEquals(Boolean.FALSE, endpoint.video());
    }

    private static ModelServiceDetailPo base() {
        ModelServiceDetailPo po = new ModelServiceDetailPo();
        po.setId(1L);
        po.setCatalogId(2L);
        po.setProtocol("OPENAI");
        po.setProvider("p");
        po.setBaseUrl("https://example.com");
        po.setApiKey("sk");
        po.setModelName("m");
        po.setDefaultFlag(Boolean.TRUE);
        po.setCatalogVersion(3);
        return po;
    }
}
