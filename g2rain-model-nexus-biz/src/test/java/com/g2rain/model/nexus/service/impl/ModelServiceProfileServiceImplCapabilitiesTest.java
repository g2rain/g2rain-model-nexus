package com.g2rain.model.nexus.service.impl;

import com.g2rain.model.nexus.dao.ModelServiceCatalogDao;
import com.g2rain.model.nexus.dao.ModelServiceProfileDao;
import com.g2rain.model.nexus.dao.po.ModelServiceDetailPo;
import com.g2rain.model.nexus.dto.ModelServiceProfileSelectDto;
import com.g2rain.model.nexus.enums.ModelStatus;
import com.g2rain.model.nexus.enums.ModelType;
import com.g2rain.model.nexus.service.ModelServiceCatalogService;
import com.g2rain.model.nexus.vo.ModelCapabilityVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelServiceProfileServiceImplCapabilitiesTest {

    private final ModelServiceProfileDao profileDao = mock(ModelServiceProfileDao.class);

    private final ModelServiceProfileServiceImpl service = new ModelServiceProfileServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "modelServiceProfileDao", profileDao);
        ReflectionTestUtils.setField(service, "modelServiceCatalogDao", mock(ModelServiceCatalogDao.class));
        ReflectionTestUtils.setField(service, "modelServiceCatalogService", mock(ModelServiceCatalogService.class));
    }

    @Test
    void capabilitiesQueriesActiveLlmAndReturnsMergedFields() {
        ModelServiceDetailPo row = new ModelServiceDetailPo();
        row.setModelName("m1");
        row.setDefaultFlag(Boolean.TRUE);
        row.setVision(Boolean.TRUE);
        row.setVideo(Boolean.FALSE);
        row.setToolCalling(Boolean.TRUE);
        row.setReasoning(Boolean.FALSE);
        row.setMaxTokens(128);
        row.setCatalogMaxTokens(256);
        row.setContextWindow(null);
        row.setCatalogContextWindow(8192);
        when(profileDao.selectList(any())).thenReturn(List.of(row));

        List<ModelCapabilityVo> list = service.selectCapabilities();

        ArgumentCaptor<ModelServiceProfileSelectDto> query = ArgumentCaptor.forClass(ModelServiceProfileSelectDto.class);
        verify(profileDao).selectList(query.capture());
        assertEquals(ModelType.LLM.name(), query.getValue().getModelType());
        assertEquals(ModelStatus.ACTIVE.name(), query.getValue().getStatus());
        assertEquals(ModelStatus.ACTIVE.name(), query.getValue().getCatalogStatus());

        assertEquals(1, list.size());
        ModelCapabilityVo vo = list.getFirst();
        assertEquals("m1", vo.getModelName());
        assertTrue(vo.getDefaultFlag());
        assertEquals(Boolean.TRUE, vo.getVision());
        assertEquals(Boolean.FALSE, vo.getVideo());
        assertEquals(Boolean.TRUE, vo.getToolCalling());
        assertEquals(Boolean.FALSE, vo.getReasoning());
        assertEquals(128, vo.getMaxTokens());
        assertEquals(8192, vo.getContextWindow());
    }
}
