package com.lingying.digitalhuman.web.tmpfeaturelimit;

import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitResultSupport;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TmpFeatureLimitResultSupportTest {

    @Test
    void isBusinessSuccess_shouldBeTrueForOk() {
        assertTrue(TmpFeatureLimitResultSupport.isBusinessSuccess(R.ok("x")));
    }

    @Test
    void isBusinessSuccess_shouldBeFalseForFail() {
        assertFalse(TmpFeatureLimitResultSupport.isBusinessSuccess(R.fail("err")));
    }

    @Test
    void wrapFlux_shouldConsumeOnlyOnComplete() {
        AtomicInteger consumed = new AtomicInteger();
        Flux<String> flux = TmpFeatureLimitResultSupport.wrapFlux(
                Flux.just("a", "b"),
                consumed::incrementAndGet
        );

        flux.blockLast();
        assertEquals(1, consumed.get());
    }

    @Test
    void wrapFlux_shouldNotConsumeOnError() {
        AtomicInteger consumed = new AtomicInteger();
        Flux<String> flux = TmpFeatureLimitResultSupport.wrapFlux(
                Flux.error(new RuntimeException("boom")),
                consumed::incrementAndGet
        );

        assertThrows(RuntimeException.class, flux::blockLast);
        assertEquals(0, consumed.get());
    }

    @Test
    void wrapMono_shouldConsumeOnSuccess() {
        AtomicInteger consumed = new AtomicInteger();
        Mono<String> mono = TmpFeatureLimitResultSupport.wrapMono(
                Mono.just("ok"),
                consumed::incrementAndGet
        );

        assertEquals("ok", mono.block());
        assertEquals(1, consumed.get());
    }

    @Test
    void isBusinessSuccess_shouldTreatVoidLikeAsSuccess() {
        assertTrue(TmpFeatureLimitResultSupport.isBusinessSuccess(null));
        assertTrue(TmpFeatureLimitResultSupport.isBusinessSuccess("task-id"));
    }
}
