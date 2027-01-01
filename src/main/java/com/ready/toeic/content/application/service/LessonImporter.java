package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.ImportKind;
import com.ready.toeic.content.domain.entity.Lesson;
import com.ready.toeic.content.domain.entity.LessonRepository;
import com.ready.toeic.content.domain.entity.QuestionTypeRepository;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 개념 자료 파일의 칸을 검사하고 저장한다. 칸의 뜻은 기획안 6장과 같다. */
@Component
class LessonImporter implements FileImporter {

    private static final Set<String> REQUIRED = Set.of("part", "type", "title", "body", "provider", "permission_status");

    private final LessonRepository lessons;
    private final QuestionTypeRepository types;

    LessonImporter(LessonRepository lessons, QuestionTypeRepository types) {
        this.lessons = lessons;
        this.types = types;
    }

    @Override
    public ImportKind kind() {
        return ImportKind.LESSON;
    }

    @Override
    public CsvRows read(byte[] content) {
        CsvRows csv = CsvRows.read(content, REQUIRED, Set.of());
        Map<TypeKey, Long> typeIds = typeIds();
        Set<LessonKey> seen = new HashSet<>();
        for (CsvRows.Row row : csv.rows) {
            if (!row.isBroken()) {
                check(row, typeIds, seen);
            }
        }
        checkExisting(csv, typeIds);
        csv.throwIfInvalid();
        return csv;
    }

    @Override
    public void save(CsvRows csv, long importFileId) {
        Map<TypeKey, Long> typeIds = typeIds();
        lessons.saveAllAndFlush(csv.rows.stream().map(row -> Lesson.imported(importFileId, Integer.parseInt(row.get("part")),
                typeIds.get(TypeKey.of(row)), row.get("title"), row.get("body"), row.get("provider"))).toList());
    }

    private static void check(CsvRows.Row row, Map<TypeKey, Long> typeIds, Set<LessonKey> seen) {
        String part = row.require("part");
        boolean knownPart = part != null && part.matches("[1-7]");
        if (part != null && !knownPart) {
            row.error("part", "파트는 1~7 가운데 하나여야 해요.");
        }
        String type = row.require("type");
        if (type != null && knownPart && !typeIds.containsKey(TypeKey.of(row))) {
            row.error("type", "그 파트의 유형 목록에 없는 이름이에요.");
        }
        row.tidy("title");
        row.require("title", 500);
        LessonKey key = LessonKey.of(row, typeIds);
        if (key != null && !seen.add(key)) {
            row.error("title", "파일 안에 같은 유형의 같은 제목이 있어요.");
        }
        row.requireText("body");
        row.require("provider", 100);
        row.requireAllowed();
    }

    /** 덮어쓰지 않는다 (D02) */
    private void checkExisting(CsvRows csv, Map<TypeKey, Long> typeIds) {
        Set<String> titles = csv.rows.stream().map(row -> row.get("title")).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<LessonKey> existing = lessons.findByTypeIdInAndTitleIn(typeIds.values(), titles).stream()
                .map(lesson -> new LessonKey(lesson.getTypeId(), CsvRows.key(lesson.getTitle()))).collect(Collectors.toSet());
        for (CsvRows.Row row : csv.rows) {
            if (existing.contains(LessonKey.of(row, typeIds))) {
                row.error("title", "이미 등록한 개념 자료예요.");
            }
        }
    }

    private Map<TypeKey, Long> typeIds() {
        return types.findAll().stream().collect(Collectors.toMap(t -> new TypeKey(String.valueOf(t.getPart()), t.getName()), t -> t.getId()));
    }

    private record TypeKey(String part, String name) {

        static TypeKey of(CsvRows.Row row) {
            return new TypeKey(row.get("part"), row.get("type"));
        }
    }

    /** 유형이 파트를 정하므로 DB의 (파트, 유형, 제목) UNIQUE와 같다 */
    private record LessonKey(long typeId, String title) {

        /** 유형이나 제목을 모르면 null */
        static LessonKey of(CsvRows.Row row, Map<TypeKey, Long> typeIds) {
            Long typeId = typeIds.get(TypeKey.of(row));
            return typeId == null || row.get("title") == null ? null : new LessonKey(typeId, CsvRows.key(row.get("title")));
        }
    }
}
