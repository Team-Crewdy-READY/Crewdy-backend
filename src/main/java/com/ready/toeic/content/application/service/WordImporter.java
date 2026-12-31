package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.ImportKind;
import com.ready.toeic.content.domain.entity.Word;
import com.ready.toeic.content.domain.entity.WordRepository;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 어휘 파일의 칸을 검사하고 저장한다. 칸의 뜻은 기획안 6장과 같다. */
@Component
class WordImporter implements FileImporter {

    private static final Set<String> REQUIRED = Set.of("word", "meaning", "provider", "permission_status");
    private static final Set<String> OPTIONAL = Set.of("example", "example_meaning", "level");

    private final WordRepository words;

    WordImporter(WordRepository words) {
        this.words = words;
    }

    @Override
    public ImportKind kind() {
        return ImportKind.WORD;
    }

    @Override
    public CsvRows read(byte[] content) {
        CsvRows csv = CsvRows.read(content, REQUIRED, OPTIONAL);
        Set<String> seen = new HashSet<>();
        for (CsvRows.Row row : csv.rows) {
            if (!row.isBroken()) {
                check(row, seen);
            }
        }
        checkExisting(csv);
        csv.throwIfInvalid();
        return csv;
    }

    /** 파일의 순서대로 저장한다. 난이도가 없는 단어는 등록한 순서로 내기 때문이다 (기획안 5-6) */
    @Override
    public void save(CsvRows csv, long importFileId) {
        words.saveAllAndFlush(csv.rows.stream().map(row -> Word.imported(importFileId, row.get("word"), row.level(), row.get("provider"),
                row.get("meaning"), row.get("example"), row.get("example_meaning"))).toList());
    }

    private static void check(CsvRows.Row row, Set<String> seen) {
        String word = row.require("word", 100);
        if (word != null && !seen.add(key(word))) {
            row.error("word", "파일 안에 같은 단어가 있어요.");
        }
        row.require("meaning", 500);
        row.text("example");
        row.text("example_meaning");
        // 예문이 없으면 둘 다 null로 나간다 (API명세서 7-1)
        if (row.get("example") == null && row.get("example_meaning") != null) {
            row.error("example", "예문의 뜻을 적었으면 예문도 적어 주세요.");
        }
        row.level();
        row.require("provider", 100);
        row.requireAllowed();
    }

    /** 덮어쓰지 않는다 (D02) */
    private void checkExisting(CsvRows csv) {
        Set<String> names = csv.rows.stream().map(row -> row.get("word")).filter(Objects::nonNull).collect(Collectors.toSet());
        if (names.isEmpty()) {
            return;
        }
        Set<String> existing = words.findExisting(names).stream().map(WordImporter::key).collect(Collectors.toSet());
        for (CsvRows.Row row : csv.rows) {
            if (row.get("word") != null && existing.contains(key(row.get("word")))) {
                row.error("word", "이미 등록한 단어예요.");
            }
        }
    }

    /** DB의 UNIQUE처럼 대소문자가 다르면 다른 단어다. Polish와 polish는 뜻이 다르다 */
    private static String key(String word) {
        return CsvRows.withoutInvisible(Normalizer.normalize(word, Normalizer.Form.NFC));
    }
}
