package com.sele906.chaekeodi.book.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 정보나루 도서 정보의 목록 기호(KORMARC)를 화면용으로 정리한다.
 * DB에는 원본을 저장하고 응답을 만들 때만 쓴다. 모르는 형식은 자르지 않고 그대로 둔다.
 *
 * 제목 기호:  " :" 부제   " =" 대등표제(다른 언어 제목)   "=한글 부제 /영문 제목" 형태도 있음
 */
public final class BookTextCleaner {

    private BookTextCleaner() {}

    /** subtitle, parallelTitle은 없으면 null. parallelTitle이 항상 영어인 것은 아니다 (로마자 일본어, 프랑스어 등) */
    public record TitleParts(String title, String subtitle, String parallelTitle) {}

    // 한글 또는 한자가 있으면 국내 독자용 문구로 본다
    private static final Pattern KOREAN = Pattern.compile("[\\p{IsHangul}\\p{IsHan}]");

    // 뒤에 공백이 있는 " : "는 서점식 표기("인문고전 60선 06 : 루소 사회계약론")라 자르지 않는다. 12:30 같은 숫자 사이도 제외
    private static final Pattern COLON = Pattern.compile("(?<!^)(?<!\\d(?=:\\d)):(?!\\s|$)");

    // 붙여 쓴 '='는 한글·한자·닫는 괄호 뒤일 때만 (E=mc² 보호)
    private static final Pattern EQUALS = Pattern.compile("(?:(?<=\\s)|(?<=[\\p{IsHangul}\\p{IsHan})]))=(?!\\s*$)");

    private static final Pattern LEADING_ARTICLE = Pattern.compile("^\\((\\p{L}+)\\)\\s*");

    public static TitleParts splitTitle(String raw) {
        String text = normalize(raw);
        if (text == null) return new TitleParts(null, null, null);

        String left = text;
        String right = null;

        Matcher eq = EQUALS.matcher(text);
        if (eq.find() && !text.substring(0, eq.start()).isBlank()) {
            left = text.substring(0, eq.start()).trim();
            right = text.substring(eq.end()).trim();
        }

        String[] main = splitColon(left);
        String title = main[0];
        String subtitle = main[1];
        String parallel = right;

        if (right != null && subtitle == null) {
            int slash = right.indexOf('/');
            String[] byColon = splitColon(right);

            if (slash > 0 && hasKorean(right.substring(0, slash)) && !hasKorean(right.substring(slash + 1))) {
                // "=부를 끌어오는 유대인의 지혜 /The rich Talmud"
                subtitle = right.substring(0, slash).trim();
                parallel = right.substring(slash + 1).trim();
            } else if (byColon[1] != null && hasKorean(byColon[1]) && !hasKorean(byColon[0])) {
                // "=English title :한글 부제"
                parallel = byColon[0];
                subtitle = byColon[1];
            }
        }

        return new TitleParts(title, tidy(subtitle), tidyParallel(parallel));
    }

    private static String[] splitColon(String text) {
        Matcher m = COLON.matcher(text);
        if (!m.find() || text.substring(0, m.start()).isBlank()) return new String[]{text, null};
        return new String[]{text.substring(0, m.start()).trim(), text.substring(m.end()).trim()};
    }

    private static String tidy(String text) {
        if (text == null || text.isBlank()) return null;
        return text.replaceAll("\\s+:(?=\\S)", ": ").trim();
    }

    // "(The) phantom of the opera" → "The phantom of the opera"
    private static String tidyParallel(String text) {
        String tidied = tidy(text);
        return tidied == null ? null : LEADING_ARTICLE.matcher(tidied).replaceFirst("$1 ");
    }

    // 역할 표기를 이름 뒤에 붙는 말로 통일
    private static final Map<String, String> ROLES = Map.ofEntries(
            Map.entry("지은이", "지음"), Map.entry("저자", "지음"), Map.entry("지음", "지음"),
            Map.entry("글쓴이", "글"), Map.entry("글", "글"),
            Map.entry("그린이", "그림"), Map.entry("그림", "그림"),
            Map.entry("글·그림", "글·그림"),
            Map.entry("옮긴이", "옮김"), Map.entry("옮김", "옮김"), Map.entry("번역", "옮김"),
            Map.entry("엮은이", "엮음"), Map.entry("엮음", "엮음"),
            Map.entry("편저", "편저"), Map.entry("원작", "원작"),
            Map.entry("캐릭터 원작", "캐릭터 원작"), Map.entry("정보 글", "정보 글")
    );

    // 긴 이름부터 맞춰야 "정보 글"이 "글"로 잘리지 않는다
    private static final String ROLE = String.join("|", ROLES.keySet().stream()
            .sorted((a, b) -> b.length() - a.length()).toList());

    private static final Pattern ROLE_FIRST = Pattern.compile("^(" + ROLE + ")\\s*:\\s*(.+)$");
    private static final Pattern ROLE_LAST = Pattern.compile("^(.+?)\\s*\\((" + ROLE + ")\\)$");
    private static final Pattern HAS_ROLE = Pattern.compile(".*\\s(저|지음|글|그림|옮김|엮음)$");

    // ';' 이거나, 뒤에 "그림:"이 오는 ',' 이거나, "(지은이)," 뒤의 ','
    private static final Pattern AUTHOR_SEPARATOR = Pattern.compile(
            "\\s*;\\s*|\\s*,\\s*(?=(?:" + ROLE + ")\\s*:)|(?<=\\((?:" + ROLE + ")\\))\\s*,\\s*");

    public static String cleanAuthors(String raw) {
        String text = normalize(raw);
        if (text == null) return null;

        // [지음], [편]: 책에 없어 사서가 보충했다는 표시
        text = text.replaceAll("[\\[\\]]", "").replaceAll("\\s*\\|\\s*", ", ");

        List<String> people = new ArrayList<>();
        for (String part : AUTHOR_SEPARATOR.split(text)) {
            if (!part.isBlank()) people.add(cleanPerson(part.trim()));
        }
        return people.isEmpty() ? null : String.join(" · ", people);
    }

    private static String cleanPerson(String part) {
        Matcher first = ROLE_FIRST.matcher(part);
        if (first.matches()) return withRole(first.group(2), first.group(1));

        Matcher last = ROLE_LAST.matcher(part);
        if (last.matches()) return withRole(last.group(1), last.group(2));

        return part;
    }

    private static String withRole(String name, String role) {
        // "지은이: 요나스 요나손 저"처럼 역할이 이미 붙어 있으면 그대로
        return HAS_ROLE.matcher(name).matches() ? name : name + " " + ROLES.get(role);
    }

    private static final Pattern PUBLISHER_NOTE = Pattern.compile("^(.+?)\\s*\\([^()]*\\)$");

    // "아울북(북이십일 아울북)" → "아울북". 앞이 영문뿐이면 괄호 속 한글 이름이 필요하므로 유지
    public static String cleanPublisher(String raw) {
        String text = normalize(raw);
        if (text == null) return null;
        Matcher m = PUBLISHER_NOTE.matcher(text);
        return m.matches() && hasKorean(m.group(1)) ? m.group(1) : text;
    }

    private static boolean hasKorean(String text) {
        return KOREAN.matcher(text).find();
    }

    private static String normalize(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return raw.trim().replaceAll("\\s+", " ");
    }
}
