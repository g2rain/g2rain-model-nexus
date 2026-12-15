package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.id.IdGenerator;
import com.g2rain.model.nexus.dao.ModelServiceCatalogDao;
import com.g2rain.model.nexus.dao.ModelServiceProfileDao;
import com.g2rain.model.nexus.dao.po.ModelServiceCatalogPo;
import com.g2rain.model.nexus.dto.ModelServiceCatalogDto;
import com.g2rain.model.nexus.enums.ModelType;
import com.g2rain.model.nexus.enums.ResourceType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelServiceCatalogServiceImplTest {

    private final ModelServiceCatalogDao catalogDao = mock(ModelServiceCatalogDao.class);

    private final ModelServiceCatalogServiceImpl service = new ModelServiceCatalogServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "modelServiceCatalogDao", catalogDao);
        ReflectionTestUtils.setField(service, "modelServiceProfileDao", mock(ModelServiceProfileDao.class));
        IdGenerator ids = mock(IdGenerator.class);
        when(ids.generateId()).thenReturn(11L);
        service.setIdGenerator(ids);
        when(catalogDao.insert(any())).thenReturn(1);
    }

    @Test
    void llmMissingVisionFailsWithParamName() {
        ModelServiceCatalogDto dto = baseLlm();
        dto.setVision(null);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(dto, ResourceType.MARKET));
        assertEquals(SystemErrorCode.PARAM_REQUIRED.code(), ex.getErrorCode());
        assertEquals("vision", ex.getIndexArgs()[0]);
    }

    @Test
    void llmMissingVideoFailsWithParamName() {
        ModelServiceCatalogDto dto = baseLlm();
        dto.setVideo(null);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(dto, ResourceType.MARKET));
        assertEquals(SystemErrorCode.PARAM_REQUIRED.code(), ex.getErrorCode());
        assertEquals("video", ex.getIndexArgs()[0]);
    }

    @Test
    void llmMissingToolCallingFailsWithParamName() {
        ModelServiceCatalogDto dto = baseLlm();
        dto.setToolCalling(null);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(dto, ResourceType.MARKET));
        assertEquals(SystemErrorCode.PARAM_REQUIRED.code(), ex.getErrorCode());
        assertEquals("toolCalling", ex.getIndexArgs()[0]);
    }

    @Test
    void llmMissingReasoningFailsWithParamName() {
        ModelServiceCatalogDto dto = baseLlm();
        dto.setReasoning(null);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(dto, ResourceType.MARKET));
        assertEquals(SystemErrorCode.PARAM_REQUIRED.code(), ex.getErrorCode());
        assertEquals("reasoning", ex.getIndexArgs()[0]);
    }

    @Test
    void nonLlmClearsFixedCapabilities() {
        ModelServiceCatalogDto dto = new ModelServiceCatalogDto();
        dto.setModelName("embed");
        dto.setModelType(ModelType.VECTOR.name());
        dto.setProvider("p");
        dto.setProtocol("OPENAI");
        dto.setBaseUrl("https://example.com");
        dto.setVision(Boolean.TRUE);
        dto.setVideo(Boolean.TRUE);
        dto.setToolCalling(Boolean.TRUE);
        dto.setReasoning(Boolean.TRUE);

        assertEquals(11L, service.save(dto, ResourceType.CUSTOM));

        ArgumentCaptor<ModelServiceCatalogPo> saved = ArgumentCaptor.forClass(ModelServiceCatalogPo.class);
        verify(catalogDao).insert(saved.capture());
        assertNull(saved.getValue().getVision());
        assertNull(saved.getValue().getVideo());
        assertNull(saved.getValue().getToolCalling());
        assertNull(saved.getValue().getReasoning());
    }

    private static ModelServiceCatalogDto baseLlm() {
        ModelServiceCatalogDto dto = new ModelServiceCatalogDto();
        dto.setModelName("m");
        dto.setModelType(ModelType.LLM.name());
        dto.setProvider("p");
        dto.setProtocol("OPENAI");
        dto.setBaseUrl("https://example.com");
        dto.setVision(Boolean.TRUE);
        dto.setVideo(Boolean.FALSE);
        dto.setToolCalling(Boolean.TRUE);
        dto.setReasoning(Boolean.FALSE);
        return dto;
    }
}
