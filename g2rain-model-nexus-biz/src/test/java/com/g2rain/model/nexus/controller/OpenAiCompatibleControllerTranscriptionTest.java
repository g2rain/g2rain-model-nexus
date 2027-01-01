package com.g2rain.model.nexus.controller;

import com.g2rain.model.nexus.service.OpenAiCompatibleService;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("OpenAiCompatibleController 语音识别")
class OpenAiCompatibleControllerTranscriptionTest {

    @Test
    @DisplayName("multipart 只带 file 时可绑定，model 为空")
    void bindsMultipart() throws Exception {
        OpenAiCompatibleService service = mock(OpenAiCompatibleService.class);
        OpenAiCompatibleController controller = new OpenAiCompatibleController();
        ReflectionTestUtils.setField(controller, "openAiCompatibleService", service);
        TranscriptionResponse response = new TranscriptionResponse();
        response.setText("你好");
        when(service.transcribe(any(), isNull())).thenReturn(response);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(multipart("/v1/audio/transcriptions")
                .file(new MockMultipartFile("file", "voice.wav", "audio/wav", new byte[]{1, 2})))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.text").value("你好"));

        ArgumentCaptor<MultipartFile> captor = ArgumentCaptor.forClass(MultipartFile.class);
        verify(service).transcribe(captor.capture(), isNull());
        assertArrayEquals(new byte[]{1, 2}, captor.getValue().getBytes());
    }
}
