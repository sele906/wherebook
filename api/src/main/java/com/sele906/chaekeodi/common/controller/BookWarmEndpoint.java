package com.sele906.chaekeodi.common.controller;

import com.sele906.chaekeodi.cache.warm.BookWarmService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.stereotype.Component;

@Component
@Endpoint(id = "bookwarm")
@RequiredArgsConstructor
public class BookWarmEndpoint {

    private final BookWarmService bookWarmService;

    // POST /actuator/bookwarm  {"perKdc": 30, "maxCalls": 20000}
    // 운영 서버(정보나루에 IP 등록된 곳)에서만 부를 것. 시작만 하고 바로 반환, 진행은 로그로 확인
    @WriteOperation
    public String warm(int perKdc, int maxCalls) {
        return bookWarmService.start(perKdc, maxCalls);
    }
}
