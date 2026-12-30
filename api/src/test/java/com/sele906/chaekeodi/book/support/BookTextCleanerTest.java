package com.sele906.chaekeodi.book.support;

import com.sele906.chaekeodi.book.support.BookTextCleaner.TitleParts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// 원본은 모두 정보나루에서 실제로 받은 값 (자르면 안 되는 기호 예시만 직접 만듦)
class BookTextCleanerTest {

    @ParameterizedTest
    @CsvSource(delimiter = '^', value = {
            "행복의 기원 :인간의 행복은 어디서 오는가 ^ 행복의 기원 ^ 인간의 행복은 어디서 오는가 ^",
            "채식주의자:한강 연작소설 ^ 채식주의자 ^ 한강 연작소설 ^",
            "(처음 읽는) 그리스 로마 신화 =First Greek mythology ^ (처음 읽는) 그리스 로마 신화 ^ ^ First Greek mythology",
            "오페라의 유령 =(The) phantom of the opera ^ 오페라의 유령 ^ ^ The phantom of the opera",
            "더 리치 탈무드 =부를 끌어오는 유대인의 지혜 /The rich Talmud ^ 더 리치 탈무드 ^ 부를 끌어오는 유대인의 지혜 ^ The rich Talmud",
            "빠삐용 군단=高士里 長篇小說/(The)papillon troop ^ 빠삐용 군단 ^ 高士里 長篇小說 ^ The papillon troop",
            "(초등 학생을 위한)탈무드 111가지=111 Talmud for elementary school students ^ (초등 학생을 위한)탈무드 111가지 ^ ^ 111 Talmud for elementary school students",
            // 자르지 않는 경우
            "NEW 서울대 선정 인문고전 60선 06 : 루소 사회계약론 ^ NEW 서울대 선정 인문고전 60선 06 : 루소 사회계약론 ^ ^",
            "아인슈타인과 E=mc² ^ 아인슈타인과 E=mc² ^ ^",
            "오후 12:30의 산책 ^ 오후 12:30의 산책 ^ ^",
    })
    void 제목을_나눈다(String raw, String title, String subtitle, String parallelTitle) {
        assertEquals(new TitleParts(title, subtitle, parallelTitle), BookTextCleaner.splitTitle(raw));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '^', value = {
            "에리히 프롬 지음 ;황문수 옮김 ^ 에리히 프롬 지음 · 황문수 옮김",
            "글: 최설희 ;그림: 한현동 ^ 최설희 글 · 한현동 그림",
            "글: 김민희,정보 글: 강대진 ^ 김민희 글 · 강대진 정보 글",
            "저자: 이미정,천년웃음치료연구소 ^ 이미정,천년웃음치료연구소 지음",
            "손영운 (지은이), 팽현준 (그림) ^ 손영운 지음 · 팽현준 그림",
            "지은이: 요나스 요나손 저 ;옮긴이: 임호경 ^ 요나스 요나손 저 · 임호경 옮김",
            "카를 융 외 [지음] ;김양순 옮김 ^ 카를 융 외 지음 · 김양순 옮김",
            "마빈 토케이어|홍자성 ^ 마빈 토케이어, 홍자성",
            "Jonas Jonasson ^ Jonas Jonasson",
    })
    void 저자_표기를_통일한다(String raw, String expected) {
        assertEquals(expected, BookTextCleaner.cleanAuthors(raw));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '^', value = {
            "아울북(북이십일 아울북) ^ 아울북",
            "Page2(페이지2북스) ^ Page2(페이지2북스)",
            "민음사 ^ 민음사",
    })
    void 출판사_괄호를_정리한다(String raw, String expected) {
        assertEquals(expected, BookTextCleaner.cleanPublisher(raw));
    }

    @Test
    void 값이_없으면_null() {
        assertEquals(new TitleParts(null, null, null), BookTextCleaner.splitTitle(null));
        assertNull(BookTextCleaner.cleanAuthors(" "));
        assertNull(BookTextCleaner.cleanPublisher(null));
    }
}
