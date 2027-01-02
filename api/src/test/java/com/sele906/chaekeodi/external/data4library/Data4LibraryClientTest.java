package com.sele906.chaekeodi.external.data4library;

import com.sele906.chaekeodi.common.exception.ExternalApiException;
import com.sele906.chaekeodi.external.common.ApiMeter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// 정보나루를 실제로 부르지 않고 가짜 응답으로 확인 (호출 한도를 쓰지 않음)
class Data4LibraryClientTest {

    private MockRestServiceServer server;
    private Data4LibraryClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://data4library.test/api");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new Data4LibraryClient(mock(ApiMeter.class), builder.build());
        ReflectionTestUtils.setField(client, "authKey", "test-key");
    }

    private void respond(String json) {
        server.expect(requestTo(containsString("/srchDtlList")))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"isbnMpngErr", "isbnLengthErr"})
    void 없는_책이라는_오류_코드는_빈_결과로_바꾼다(String errCode) {
        respond("{\"response\":{\"errCode\":\"" + errCode + "\",\"error\":\"도서가 없습니다.\"}}");

        assertThat(client.fetchBookByIsbn13("9791199999992")).isEmpty();
    }

    @Test
    void 다른_오류_코드는_외부_API_오류로_던진다() {
        respond("{\"response\":{\"errCode\":\"otherErr\",\"error\":\"다른 오류\"}}");

        assertThatThrownBy(() -> client.fetchBookByIsbn13("9791199999992"))
                .isInstanceOf(ExternalApiException.class)
                .hasMessage("정보나루 API 오류: otherErr 다른 오류");
    }

    @Test
    void 있는_책은_그대로_돌려준다() {
        respond("{\"response\":{\"detail\":[{\"book\":{\"isbn13\":\"9788936434120\",\"bookname\":\"소년이 온다\"}}]}}");

        assertThat(client.fetchBookByIsbn13("9788936434120"))
                .hasValueSatisfying(book -> assertThat(book.getTitle()).isEqualTo("소년이 온다"));
    }
}
