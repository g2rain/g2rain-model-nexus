package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.id.IdGenerator;
import com.g2rain.model.nexus.dao.ModelServiceCatalogDao;
import com.g2rain.model.nexus.dao.ModelServiceProfileDao;
import com.g2rain.model.nexus.dao.po.ModelServiceCatalogPo;
import com.g2rain.model.nexus.dao.po.ModelServiceDetailPo;
import com.g2rain.model.nexus.dao.po.ModelServiceProfilePo;
import com.g2rain.model.nexus.dto.ModelServiceProfileDto;
import com.g2rain.model.nexus.dto.UpdateStatusDto;
import com.g2rain.model.nexus.enums.ModelStatus;
import com.g2rain.model.nexus.enums.ModelType;
import com.g2rain.model.nexus.enums.ResourceType;
import com.g2rain.model.nexus.service.ModelServiceCatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelServiceProfileServiceImplClearDefaultsTest {

    private final ModelServiceProfileDao profileDao = mock(ModelServiceProfileDao.class);

    private final ModelServiceCatalogDao catalogDao = mock(ModelServiceCatalogDao.class);

    private final ModelServiceProfileServiceImpl service = new ModelServiceProfileServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "modelServiceProfileDao", profileDao);
        ReflectionTestUtils.setField(service, "modelServiceCatalogDao", catalogDao);
        ReflectionTestUtils.setField(service, "modelServiceCatalogService", mock(ModelServiceCatalogService.class));
        service.setIdGenerator(mock(IdGenerator.class));
        when(profileDao.update(any())).thenReturn(1);
        when(profileDao.updateTunable(any())).thenReturn(1);
    }

    @Test
    void saveUpdateClearsTunableDefaultsWhenSubmittedNull() {
        ModelServiceDetailPo existing = new ModelServiceDetailPo();
        existing.setId(6L);
        existing.setCatalogId(1L);
        existing.setModelType(ModelType.LLM.name());
        existing.setMaxTokens(8192);
        existing.setContextWindow(32768);
        existing.setExtraBody("{\"a\":1}");
        when(profileDao.selectById(6L)).thenReturn(existing);

        ModelServiceCatalogPo catalog = new ModelServiceCatalogPo();
        catalog.setId(1L);
        catalog.setResourceType(ResourceType.MARKET.name());
        when(catalogDao.selectById(1L)).thenReturn(catalog);

        ModelServiceProfileDto dto = new ModelServiceProfileDto();
        dto.setId(6L);
        dto.setDisplayName("DeepSeek");
        dto.setMaxTokens(null);
        dto.setContextWindow(null);
        dto.setExtraBody(null);

        service.save(dto);

        ArgumentCaptor<ModelServiceProfilePo> saved = ArgumentCaptor.forClass(ModelServiceProfilePo.class);
        verify(profileDao).updateTunable(saved.capture());
        assertNull(saved.getValue().getMaxTokens());
        assertNull(saved.getValue().getContextWindow());
        assertNull(saved.getValue().getExtraBody());
    }

    @Test
    void updateStatusDoesNotTouchTunableDefaults() {
        ModelServiceDetailPo existing = activeProfile();
        existing.setDefaultFlag(Boolean.FALSE);
        when(profileDao.selectById(6L)).thenReturn(existing);

        UpdateStatusDto dto = new UpdateStatusDto();
        dto.setStatus(ModelStatus.INACTIVE.name());
        service.updateStatus(6L, dto);

        verify(profileDao).update(any());
        verify(profileDao, never()).updateTunable(any());
    }

    @Test
    void updateDefaultDoesNotTouchTunableDefaults() {
        ModelServiceDetailPo existing = activeProfile();
        existing.setDefaultFlag(Boolean.FALSE);
        when(profileDao.selectById(6L)).thenReturn(existing);

        service.updateDefault(6L);

        verify(profileDao).update(any());
        verify(profileDao, never()).updateTunable(any());
    }

    private static ModelServiceDetailPo activeProfile() {
        ModelServiceDetailPo existing = new ModelServiceDetailPo();
        existing.setId(6L);
        existing.setOrganId(3L);
        existing.setCatalogId(1L);
        existing.setModelType(ModelType.LLM.name());
        existing.setStatus(ModelStatus.ACTIVE.name());
        existing.setDefaultFlag(Boolean.TRUE);
        existing.setMaxTokens(8192);
        existing.setContextWindow(32768);
        existing.setExtraBody("{\"a\":1}");
        return existing;
    }
}
